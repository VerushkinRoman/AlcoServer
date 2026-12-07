package ru.alcoserver.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.slf4j.LoggerFactory
import ru.alcoserver.models.VerifiedEmailChallengeRequest
import ru.alcoserver.models.VerifiedEmailErrorResponse
import ru.alcoserver.models.VerifiedEmailFailureCode
import ru.alcoserver.models.VerifiedEmailVerifyRequest
import ru.alcoserver.models.VerifiedEmailVerifyResponse
import ru.alcoserver.routes.APIConstants.API_PATH
import ru.alcoserver.services.VerifiedEmailOutcome
import ru.alcoserver.services.VerifiedEmailService

private const val IDENTITY_PATH = "/identity/verified-email"
private const val CHALLENGE_PATH = "/challenge"
private const val VERIFY_PATH = "/verify"

internal fun Route.verifiedEmailRoute(service: VerifiedEmailService) {
    val logger = LoggerFactory.getLogger("VerifiedEmailRoute")

    route(API_PATH + IDENTITY_PATH) {
        post(CHALLENGE_PATH) {
            val request = runCatching { call.receive<VerifiedEmailChallengeRequest>() }.getOrDefault(
                VerifiedEmailChallengeRequest()
            )
            logger.info("Verified email challenge requested, platform={}", request.platform)
            val challenge = service.createChallenge()
            if (challenge == null) {
                call.respond(
                    HttpStatusCode.ServiceUnavailable,
                    VerifiedEmailErrorResponse(
                        error = "Verified email sign-in is disabled",
                        code = VerifiedEmailFailureCode.Disabled.value,
                    )
                )
                return@post
            }
            call.respond(HttpStatusCode.OK, challenge)
        }

        post(VERIFY_PATH) {
            val request = try {
                call.receive<VerifiedEmailVerifyRequest>()
            } catch (e: Exception) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    VerifiedEmailErrorResponse(
                        error = "Invalid request body",
                        code = VerifiedEmailFailureCode.InvalidRequest.value,
                    )
                )
                return@post
            }

            when (val outcome = service.verify(request)) {
                is VerifiedEmailOutcome.Verified -> {
                    logger.info("Verified email accepted for a {} address", outcome.address.email)
                    call.respond(
                        HttpStatusCode.OK,
                        VerifiedEmailVerifyResponse(
                            email = outcome.address.email,
                            displayName = outcome.address.displayName,
                            emailFresh = outcome.address.emailFresh,
                            customToken = outcome.customToken,
                        )
                    )
                }

                is VerifiedEmailOutcome.Failure -> {
                    logger.warn("Verified email rejected: code={}", outcome.code.value)
                    call.respond(
                        outcome.code.toHttpStatus(),
                        VerifiedEmailErrorResponse(
                            error = outcome.reason ?: outcome.code.value,
                            code = outcome.code.value,
                        )
                    )
                }
            }
        }
    }
}

private fun VerifiedEmailFailureCode.toHttpStatus(): HttpStatusCode = when (this) {
    VerifiedEmailFailureCode.Disabled -> HttpStatusCode.ServiceUnavailable
    VerifiedEmailFailureCode.AccountLookupFailed -> HttpStatusCode.InternalServerError
    VerifiedEmailFailureCode.ChallengeExpired -> HttpStatusCode.Gone
    VerifiedEmailFailureCode.ChallengeUnknown -> HttpStatusCode.Conflict
    else -> HttpStatusCode.BadRequest
}
