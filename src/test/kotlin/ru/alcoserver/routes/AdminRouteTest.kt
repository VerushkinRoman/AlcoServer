package ru.alcoserver.routes

import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readBytes
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import ru.alcoserver.admin.AdminIdentity
import ru.alcoserver.admin.AdminRegistry
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.optimizer.OptimizerEngine
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdminRouteTest {
    private fun Application.testRoutes(
        engine: OptimizerEngine,
        sessions: AdminSessionStore,
        registry: AdminRegistry,
    ) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; encodeDefaults = true })
        }
        routing {
            siteRoute()
            adminStaticRoutes(sessions)
            adminRoute(
                engine = engine,
                sessions = sessions,
                registry = registry,
                verifyToken = { AdminIdentity("uid", "admin@example.com") },
            )
        }
    }

    private suspend fun withEngine(block: suspend (OptimizerEngine, AdminRegistry) -> Unit) {
        val dir = File(System.getProperty("java.io.tmpdir"), "optimizer-route-test-${System.nanoTime()}").apply { mkdirs() }
        val admins = File(dir, "admins.txt").apply { writeText("admin@example.com\n") }
        val engine = OptimizerEngine(dataDir = File(dir, "data"), firebaseConfigPath = File(dir, "missing.json").absolutePath)
        try {
            block(engine, AdminRegistry(admins))
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun siteAndLoginPagesAreServed() = testApplication {
        withEngine { engine, registry ->
            val sessions = AdminSessionStore(registry)
            application { testRoutes(engine, sessions, registry) }

            val home = client.get("/")
            assertEquals(HttpStatusCode.OK, home.status)
            assertTrue(home.bodyAsText().contains("Alco Calendar"))

            assertEquals(HttpStatusCode.OK, client.get("/privacy.html").status)
            assertEquals(HttpStatusCode.OK, client.get("/terms.html").status)
            assertEquals(HttpStatusCode.OK, client.get("/privacy.html.en").status)
            assertEquals(HttpStatusCode.OK, client.get("/terms.html.en").status)
            assertEquals(HttpStatusCode.OK, client.get("/css/style.css").status)
            assertEquals(HttpStatusCode.OK, client.get("/js/config.js").status)

            val admin = client.get("/admin")
            assertEquals(HttpStatusCode.OK, admin.status)
            assertTrue(admin.bodyAsText().contains("Войти через Google"))
            assertTrue(admin.bodyAsText().contains("/admin/icon.svg"))
            assertTrue(admin.bodyAsText().contains("/js/config.js"))
            assertTrue(!admin.bodyAsText().contains("AIzaSy"))

            val webConfig = client.get("/js/config.js")
            assertEquals(HttpStatusCode.OK, webConfig.status)
            assertTrue(webConfig.bodyAsText().contains("const firebaseConfig"))

            val icon = client.get("/admin/icon.svg")
            assertEquals(HttpStatusCode.OK, icon.status)
        }
    }

    @Test
    fun apiRequiresSessionAndAppRedirectsToLogin() = testApplication {
        withEngine { engine, registry ->
            val sessions = AdminSessionStore(registry)
            application { testRoutes(engine, sessions, registry) }
            val rawClient = createClient { followRedirects = false }

            val api = rawClient.get("/admin/api/scan/deletion-log")
            assertEquals(HttpStatusCode.Unauthorized, api.status)
            assertTrue(api.bodyAsText().contains("Unauthorized"))

            val app = rawClient.get("/admin/app/")
            assertEquals(HttpStatusCode.Found, app.status)
            assertEquals("/admin", app.headers[HttpHeaders.Location])

            val appAsset = rawClient.get("/admin/app/optimizer-web.js")
            assertEquals(HttpStatusCode.Found, appAsset.status)
        }
    }

    @Test
    fun authorizedRequestsWorkAndLogoutRevokesAccess() = testApplication {
        withEngine { engine, registry ->
            val sessions = AdminSessionStore(registry)
            application { testRoutes(engine, sessions, registry) }
            val session = sessions.create("admin@example.com")
            val cookie = "admin_session=${session.token}"

            val log = client.get("/admin/api/scan/deletion-log") {
                header(HttpHeaders.Cookie, cookie)
            }
            assertEquals(HttpStatusCode.OK, log.status)
            assertTrue(log.bodyAsText().contains("\"items\":[]"))

            val counts = client.get("/admin/api/cache/manifest/counts") {
                header(HttpHeaders.Cookie, cookie)
            }
            assertEquals(HttpStatusCode.OK, counts.status)

            val manualInfo = client.get("/admin/api/database/manual-backup-info") {
                header(HttpHeaders.Cookie, cookie)
            }
            assertEquals(HttpStatusCode.OK, manualInfo.status)
            assertTrue(manualInfo.bodyAsText().contains("\"exists\":false"))

            val logout = client.post("/admin/api/auth/logout") {
                header(HttpHeaders.Cookie, cookie)
            }
            assertEquals(HttpStatusCode.OK, logout.status)

            val afterLogout = client.get("/admin/api/scan/deletion-log") {
                header(HttpHeaders.Cookie, cookie)
            }
            assertEquals(HttpStatusCode.Unauthorized, afterLogout.status)
        }
    }

    @Test
    fun databaseUploadValidationRejectsInvalidFile() = testApplication {
        withEngine { engine, registry ->
            val sessions = AdminSessionStore(registry)
            application { testRoutes(engine, sessions, registry) }
            val cookie = "admin_session=${sessions.create("admin@example.com").token}"

            val response = client.post("/admin/api/database/validate-upload") {
                header(HttpHeaders.Cookie, cookie)
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append(
                                key = "file",
                                value = byteArrayOf(1, 2, 3, 4),
                                headers = Headers.build {
                                    append(HttpHeaders.ContentType, "application/octet-stream")
                                    append(HttpHeaders.ContentDisposition, "filename=\"bad.db\"")
                                },
                            )
                        },
                    ),
                )
            }
            assertTrue(response.status.value >= 400)
            assertTrue(response.bodyAsText().contains("FailedToRestoreDatabase"))
        }
    }

    @Test
    fun databaseBackupDownloadSendsAttachmentWithFileName() = testApplication {
        withEngine { engine, registry ->
            val sessions = AdminSessionStore(registry)
            application { testRoutes(engine, sessions, registry) }
            val cookie = "admin_session=${sessions.create("admin@example.com").token}"

            val response = client.get("/admin/api/database/backup/download") {
                header(HttpHeaders.Cookie, cookie)
            }
            assertEquals(HttpStatusCode.OK, response.status)
            val disposition = response.headers[HttpHeaders.ContentDisposition].orEmpty()
            assertTrue(disposition.startsWith("attachment; filename=\"optimizer_backup_"), disposition)
            assertTrue(disposition.endsWith(".db\""), disposition)
            assertTrue(response.readBytes().isNotEmpty())
        }
    }

    @Test
    fun databaseUploadValidationAcceptsValidCacheDatabase() = testApplication {
        withEngine { engine, registry ->
            val sessions = AdminSessionStore(registry)
            application { testRoutes(engine, sessions, registry) }
            val cookie = "admin_session=${sessions.create("admin@example.com").token}"
            engine.databaseBackup.createManualBackup()
            val validFile = File(System.getProperty("java.io.tmpdir"), "valid-cache-${System.nanoTime()}.db")
            File(engine.dataDir, "optimizer.db.manual.bak").copyTo(validFile, overwrite = true)
            try {
                val response = client.post("/admin/api/database/validate-upload") {
                    header(HttpHeaders.Cookie, cookie)
                    setBody(
                        MultiPartFormDataContent(
                            formData {
                                append(
                                    key = "file",
                                    value = validFile.readBytes(),
                                    headers = Headers.build {
                                        append(HttpHeaders.ContentType, "application/octet-stream")
                                        append(HttpHeaders.ContentDisposition, "filename=\"valid.db\"")
                                    },
                                )
                            },
                        ),
                    )
                }
                assertEquals(HttpStatusCode.OK, response.status)
            } finally {
                validFile.delete()
            }
        }
    }
}
