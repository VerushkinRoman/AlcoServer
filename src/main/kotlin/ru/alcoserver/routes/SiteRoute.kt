package ru.alcoserver.routes

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.config.AppConfig
import ru.alcoserver.config.FirebaseWebConfig
import ru.alcoserver.admin.adminSession

/** Статика сайта AlcoSite: главная, privacy, terms и их английские версии. */
fun Route.siteRoute() {
    get("/") { call.respondResource("site/index.html") }
    get("/index.html") { call.respondResource("site/index.html") }
    get("/index.html.en") { call.respondResource("site/index.html.en") }
    get("/privacy.html") { call.respondResource("site/privacy.html") }
    get("/terms.html") { call.respondResource("site/terms.html") }
    get("/privacy.html.en") { call.respondResource("site/privacy.html.en") }
    get("/terms.html.en") { call.respondResource("site/terms.html.en") }
    get("/app-ads.txt") { call.respondResource("site/app-ads.txt") }
    get("/js/config.js") { call.respondWebConfig() }
    staticResources("/css", "site/css")
    staticResources("/js", "site/js")
    staticResources("/img", "site/img")
    staticResources("/.well-known", "site/.well-known")
}

/**
 * Страница входа `/admin` и wasm-интерфейс `/admin/app/`.
 * Интерфейс и его файлы доступны только администратору с действующей cookie-сессией;
 * без сессии сервер перенаправляет на страницу входа `/admin`.
 */
fun Route.adminStaticRoutes(sessions: AdminSessionStore) {
    get("/admin") { call.respondResource("admin/index.html") }
    get("/admin/") { call.respondResource("admin/index.html") }
    get("/admin/icon.svg") { call.respondResource("admin/app/icon.svg") }
    get("/admin/app") { call.respondAppFile("index.html", sessions) }
    get("/admin/app/") { call.respondAppFile("index.html", sessions) }
    get("/admin/app/{path...}") {
        val path = call.parameters.getAll("path")?.joinToString("/").orEmpty()
        call.respondAppFile(path.ifBlank { "index.html" }, sessions)
    }
}

private suspend fun ApplicationCall.respondAppFile(path: String, sessions: AdminSessionStore) {
    if (adminSession(sessions) == null) {
        respondRedirect("/admin", permanent = false)
        return
    }
    respondResource("admin/app/$path")
}

suspend fun ApplicationCall.respondResource(resourcePath: String) {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream(resourcePath)
    if (stream == null) {
        respond(HttpStatusCode.NotFound)
        return
    }
    val bytes = stream.use { it.readBytes() }
    respondBytes(bytes, contentTypeFor(resourcePath))
}

private fun contentTypeFor(path: String): ContentType {
    val extension = path.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "html" -> ContentType.Text.Html
        "css" -> ContentType.Text.CSS
        "js", "mjs" -> ContentType.Application.JavaScript
        "json" -> ContentType.Application.Json
        "svg" -> ContentType.Image.SVG
        "png" -> ContentType.Image.PNG
        "ico" -> ContentType.Image.XIcon
        "wasm" -> ContentType("application", "wasm")
        "txt" -> ContentType.Text.Plain
        "map" -> ContentType.Application.Json
        else -> ContentType.Application.OctetStream
    }
}

private suspend fun ApplicationCall.respondWebConfig() {
    val config = AppConfig.firebaseWeb
    val js = buildWebConfigScript(config)
    respondText(js, ContentType.Application.JavaScript)
}

private fun buildWebConfigScript(config: FirebaseWebConfig): String = buildString {
    appendLine("const firebaseConfig = {")
    appendLine("  apiKey: \"${config.apiKey.escapeForJs()}\",")
    appendLine("  authDomain: \"${config.authDomain.escapeForJs()}\",")
    appendLine("  projectId: \"${config.projectId.escapeForJs()}\",")
    appendLine("  storageBucket: \"${config.storageBucket.escapeForJs()}\",")
    appendLine("  messagingSenderId: \"${config.messagingSenderId.escapeForJs()}\",")
    appendLine("  appId: \"${config.appId.escapeForJs()}\",")
    appendLine("  measurementId: \"${config.measurementId.escapeForJs()}\",")
    appendLine("  appCheckSiteKey: \"${config.appCheckSiteKey.escapeForJs()}\"")
    appendLine("};")
}

private fun String.escapeForJs(): String = replace("\\", "\\\\").replace("\"", "\\\"")
