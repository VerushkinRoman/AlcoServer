package ru.alcoserver.routes

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import ru.alcoserver.admin.AdminIdentity
import ru.alcoserver.admin.AdminRegistry
import ru.alcoserver.admin.AdminSessionStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdminAuthRouteTest {
    private fun Application.authApp(
        registry: AdminRegistry,
        sessions: AdminSessionStore,
        verifyToken: (String?) -> AdminIdentity?,
    ) {
        install(ContentNegotiation) { json() }
        routing {
            adminAuthRoutes(sessions = sessions, registry = registry, verifyToken = verifyToken)
        }
    }

    private fun registry(vararg emails: String): AdminRegistry {
        val file = File.createTempFile("admins", ".txt").apply { writeText(emails.joinToString("\n")) }
        file.deleteOnExit()
        return AdminRegistry(file)
    }

    @Test
    fun adminTokenCreatesSessionAndCookie() = testApplication {
        val sessions = AdminSessionStore(registry("admin@example.com"))
        application {
            authApp(
                registry = registry("admin@example.com"),
                sessions = sessions,
                verifyToken = { AdminIdentity("uid", "admin@example.com") },
            )
        }
        val response = client.post("/admin/api/auth/session") {
            contentType(ContentType.Application.Json)
            setBody("""{"idToken":"good"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("/admin/app/"))
        val cookie = response.headers.getAll(HttpHeaders.SetCookie).orEmpty().joinToString(" ")
        assertTrue(cookie.contains("admin_session="))
        assertTrue(cookie.contains("HttpOnly"))
        assertTrue(cookie.contains("SameSite=Lax"))
        assertTrue(cookie.contains("Path=/admin"))
        assertTrue(cookie.contains("Max-Age=604800"))
    }

    @Test
    fun nonAdminGets403AndNoSession() = testApplication {
        val registry = registry("admin@example.com")
        val sessions = AdminSessionStore(registry)
        application {
            authApp(registry, sessions) { AdminIdentity("uid", "stranger@example.com") }
        }
        val response = client.post("/admin/api/auth/session") {
            contentType(ContentType.Application.Json)
            setBody("""{"idToken":"good"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertNull(response.headers[HttpHeaders.SetCookie])
    }

    @Test
    fun invalidTokenGets401() = testApplication {
        val registry = registry("admin@example.com")
        val sessions = AdminSessionStore(registry)
        application {
            authApp(registry, sessions) { null }
        }
        val response = client.post("/admin/api/auth/session") {
            contentType(ContentType.Application.Json)
            setBody("""{"idToken":"bad"}""")
        }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertNull(response.headers[HttpHeaders.SetCookie])
    }

    @Test
    fun logoutRevokesSessionAndClearsCookie() = testApplication {
        val registry = registry("admin@example.com")
        val sessions = AdminSessionStore(registry)
        val session = sessions.create("admin@example.com")
        application {
            authApp(registry, sessions) { AdminIdentity("uid", "admin@example.com") }
        }
        val response = client.post("/admin/api/auth/logout") {
            header(HttpHeaders.Cookie, "admin_session=${session.token}")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        assertNull(sessions.resolve(session.token))
        val cookie = response.headers.getAll(HttpHeaders.SetCookie).orEmpty().joinToString(" ")
        assertTrue(cookie.contains("Max-Age=0"))
    }

    @Test
    fun sessionIsRevokedWhenAdminRemovedFromFile() {
        val file = File.createTempFile("admins", ".txt").apply { writeText("admin@example.com\n") }
        try {
            val registry = AdminRegistry(file)
            val sessions = AdminSessionStore(registry)
            val session = sessions.create("admin@example.com")
            assertNotNull(sessions.resolve(session.token))
            file.writeText("other@example.com\n")
            assertNull(sessions.resolve(session.token))
        } finally {
            file.delete()
        }
    }
}
