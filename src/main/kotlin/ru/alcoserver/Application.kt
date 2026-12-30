package ru.alcoserver

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import io.ktor.server.routing.routing
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import ru.alcoserver.config.AppConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.serialization.json.Json
import ru.alcoserver.admin.AdminIdentity
import ru.alcoserver.admin.AdminRegistry
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.optimizer.OptimizerEngine
import ru.alcoserver.plugins.AppCheckPlugin
import ru.alcoserver.routes.adminRoute
import ru.alcoserver.routes.adminStaticRoutes
import ru.alcoserver.routes.avatarRoute
import ru.alcoserver.routes.siteRoute
import ru.alcoserver.routes.donateRoute
import ru.alcoserver.routes.healthRoute
import ru.alcoserver.routes.integrityRoute
import ru.alcoserver.routes.mediaRoute
import ru.alcoserver.routes.notificationRoute
import ru.alcoserver.routes.passkeyRoute
import ru.alcoserver.routes.verifiedEmailRoute
import ru.alcoserver.services.AppCheckService
import ru.alcoserver.services.DonateService
import ru.alcoserver.services.FirebaseService
import ru.alcoserver.services.FirebaseVerifiedEmailAccountStore
import ru.alcoserver.services.HttpIssuerKeyResolver
import ru.alcoserver.services.IntegrityService
import ru.alcoserver.services.FirebasePasskeyAccountStore
import ru.alcoserver.services.FirestorePasskeyStore
import ru.alcoserver.services.MediaStorageService
import ru.alcoserver.services.PasskeyChallengeStore
import ru.alcoserver.services.PasskeyService
import ru.alcoserver.services.RateLimiterService
import ru.alcoserver.services.RequestLoggerService
import ru.alcoserver.services.SdJwtVerifier
import ru.alcoserver.services.TrustedIssuerKeySource
import ru.alcoserver.services.VerifiedEmailChallengeStore
import ru.alcoserver.services.VerifiedEmailPolicy
import ru.alcoserver.services.VerifiedEmailService
import ru.alcoserver.services.WebAuthnVerifier
import java.time.Duration
import kotlin.time.Duration.Companion.seconds

fun main() {
    Runtime.getRuntime().addShutdownHook(Thread {
        println("Shutting down application...")
    })

    embeddedServer(Netty, port = AppConfig.serverPort, host = AppConfig.serverHost) {
        configureServer()
    }.start(wait = true)
}

fun Application.configureServer() {
    val logger = LoggerFactory.getLogger("Application")

    val firebaseService = FirebaseService()
    val adminRegistry = AdminRegistry(AppConfig.optimizerAdminsFile.toFile())
    val adminSessions = AdminSessionStore(adminRegistry)
    val optimizerEngine = OptimizerEngine(
        dataDir = AppConfig.optimizerDataDir.toFile(),
        firebaseConfigPath = AppConfig.firebaseConfigPath,
    )
    val appCheckService = AppCheckService()
    val integrityService = IntegrityService(appCheckService)
    val rateLimiterService = RateLimiterService(maxRequestsPerMinute = 20)
    val requestLogger = RequestLoggerService()
    val httpClient = HttpClient(CIO) {
        install(io.ktor.client.plugins.contentnegotiation.ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            })
        }
    }
    val donateService = DonateService(httpClient, firebaseService)
    val mediaStorage = MediaStorageService(
        root = AppConfig.mediaDir,
        baseUrl = AppConfig.mediaBaseUrl,
    )
    val verifiedEmailService = VerifiedEmailService(
        challengeStore = VerifiedEmailChallengeStore(
            ttl = AppConfig.verifiedEmailChallengeTtlSeconds.seconds,
        ),
        verifier = SdJwtVerifier(
            keyResolver = HttpIssuerKeyResolver(
                httpClient = httpClient,
                sources = listOf(
                    TrustedIssuerKeySource(
                        issuer = AppConfig.verifiedEmailIssuer,
                        jwksUrl = AppConfig.verifiedEmailJwksUrl,
                    )
                ),
            ),
            trustedIssuers = setOf(AppConfig.verifiedEmailIssuer),
            expectedCredentialType = AppConfig.verifiedEmailCredentialType,
        ),
        policy = VerifiedEmailPolicy(
            requireFreshEmail = AppConfig.verifiedEmailRequireFresh,
        ),
        accountStore = FirebaseVerifiedEmailAccountStore(),
        expectedAudiences = AppConfig.verifiedEmailAudiences,
        enabled = AppConfig.verifiedEmailEnabled,
    )

    val passkeyService = PasskeyService(
        challengeStore = PasskeyChallengeStore(
            ttl = Duration.ofSeconds(AppConfig.passkeyChallengeTtlSeconds),
        ),
        store = FirestorePasskeyStore(),
        verifier = WebAuthnVerifier(),
        accounts = FirebasePasskeyAccountStore(),
        rpId = AppConfig.passkeyRpId,
        rpName = AppConfig.passkeyRpName,
        allowedOrigins = AppConfig.passkeyAllowedOrigins,
        challengeTtlSeconds = AppConfig.passkeyChallengeTtlSeconds,
        enabled = AppConfig.passkeyEnabled,
    )

    install(io.ktor.server.plugins.contentnegotiation.ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        })
    }

    install(XForwardedHeaders)

    install(CallLogging) {
        level = Level.INFO
        filter { call -> call.request.path().startsWith("/api") }
    }

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            logger.error("Unhandled exception", cause)
            call.respondText(
                text = "Internal Server Error: ${cause.message}",
                status = HttpStatusCode.InternalServerError
            )
        }
    }

    routing {
        install(AppCheckPlugin) {
            service = appCheckService
            mode = AppConfig.appCheckMode
        }

        siteRoute()
        adminStaticRoutes(adminSessions)
        adminRoute(
            engine = optimizerEngine,
            sessions = adminSessions,
            registry = adminRegistry,
            verifyToken = { idToken ->
                firebaseService.verifyIdToken(idToken)?.let { token ->
                    AdminIdentity(token.uid, token.email)
                }
            },
        )

        // /media/** вне /api: App Check его не трогает, а картинку скачивает система.
        mediaRoute(mediaStorage)
        avatarRoute(mediaStorage, firebaseService::verifyIdTokenUid)
        healthRoute()
        integrityRoute(integrityService)
        notificationRoute(firebaseService)
        donateRoute(donateService)
        verifiedEmailRoute(verifiedEmailService)
        passkeyRoute(passkeyService, firebaseService::verifyIdTokenUid)
    }

    monitor.subscribe(ApplicationStopped) {
        logger.info("Application stopped")
        httpClient.close()
        requestLogger.shutdown()
        optimizerEngine.close()
    }
}
