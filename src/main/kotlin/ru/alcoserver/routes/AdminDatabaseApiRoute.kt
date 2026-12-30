package ru.alcoserver.routes

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.toByteArray
import ru.alcoserver.admin.AdminSessionStore
import ru.alcoserver.optimizer.OptimizerEngine
import ru.alcoserver.optimizer.api.BoolResponse
import ru.alcoserver.optimizer.api.DatabaseBackupInfoResponse
import ru.alcoserver.optimizer.api.MessageResponse
import ru.alcoserver.optimizer.api.RestoreBackupRequest
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.domain.utils.ScanError
import java.io.File

/** Маршруты локальной базы сервера: бэкапы, скачивание, загрузка и восстановление. */
fun Route.adminDatabaseApiRoutes(engine: OptimizerEngine, sessions: AdminSessionStore) {
    val backup = engine.databaseBackup

    get("/database/manual-backup-info") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(backup.getManualBackupInfo()) { info ->
            call.respond(DatabaseBackupInfoResponse(info.toDto()))
        }
    }
    get("/database/auto-backup-info") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(backup.getAutomaticBackupInfo()) { info ->
            call.respond(DatabaseBackupInfoResponse(info.toDto()))
        }
    }
    post("/database/manual-backup") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondResult(backup.createManualBackup()) { info ->
            call.respond(DatabaseBackupInfoResponse(info.toDto()))
        }
    }
    post("/database/ensure-auto-backup") {
        if (!call.requireAdmin(sessions)) return@post
        call.respondResult(backup.ensureAutomaticBackup()) { info ->
            call.respond(DatabaseBackupInfoResponse(info.toDto()))
        }
    }
    get("/database/auto-backup-due") {
        if (!call.requireAdmin(sessions)) return@get
        call.respondResult(backup.isAutomaticBackupDue()) { due ->
            call.respond(BoolResponse(due))
        }
    }
    post("/database/restore") {
        if (!call.requireAdmin(sessions)) return@post
        val request = call.receive<RestoreBackupRequest>()
        call.respondEmptyResult(backup.restoreBackup(request.type.toModel(), request.syncToFirebase))
    }

    // Скачивание копии базы: браузер сохраняет файл optimizer_backup_<timestamp>.db.
    get("/database/backup/download") {
        if (!call.requireAdmin(sessions)) return@get
        val saved = backup.saveBackupToDownloads()
        if (saved is Result.Error) {
            call.respondError(saved.error)
            return@get
        }
        val file = engine.uploadsDir.listFiles { f ->
            f.isFile && f.name.startsWith("optimizer_backup_") && f.name.endsWith(".db")
        }?.maxByOrNull { it.lastModified() }
        if (file == null) {
            call.respondError(ScanError.FailedToBackupDatabase)
            return@get
        }
        val bytes = file.readBytes()
        val fileName = file.name
        file.delete()
        call.response.header(
            HttpHeaders.ContentDisposition,
            "attachment; filename=\"$fileName\"",
        )
        call.respondBytes(bytes, ContentType.Application.OctetStream)
    }

    // Проверка загруженного файла: SQLite-заголовок и таблица кэша. Временный файл удаляется всегда.
    post("/database/validate-upload") {
        if (!call.requireAdmin(sessions)) return@post
        val temp = call.receiveUploadedFile(engine.uploadsDir)
        if (temp == null) {
            call.respondError(ScanError.FailedToRestoreDatabase)
            return@post
        }
        try {
            call.respondEmptyResult(backup.validateBackupFile(temp))
        } finally {
            temp.delete()
        }
    }

    // Восстановление из загруженного файла с опциональной синхронизацией в Firebase.
    post("/database/restore-upload") {
        if (!call.requireAdmin(sessions)) return@post
        val sync = call.request.queryParameters["syncToFirebase"]?.equals("true", ignoreCase = true) == true
        val temp = call.receiveUploadedFile(engine.uploadsDir)
        if (temp == null) {
            call.respondError(ScanError.FailedToRestoreDatabase)
            return@post
        }
        try {
            val valid = backup.validateBackupFile(temp)
            if (valid is Result.Error) {
                call.respondError(valid.error)
                return@post
            }
            call.respondEmptyResult(backup.restoreBackupFromFile(temp, sync))
        } finally {
            temp.delete()
        }
    }
}

private suspend fun ApplicationCall.receiveUploadedFile(uploadsDir: File): File? {
    uploadsDir.mkdirs()
    var saved: File? = null
    return try {
        receiveMultipart(formFieldLimit = 200_000_000L).forEachPart { part ->
            try {
                if (part is PartData.FileItem && saved == null) {
                    val bytes = part.provider().toByteArray()
                    val temp = File(uploadsDir, "upload_${System.nanoTime()}.db")
                    temp.writeBytes(bytes)
                    saved = temp
                }
            } finally {
                part.release()
            }
        }
        saved
    } catch (_: Exception) {
        saved?.delete()
        null
    }
}
