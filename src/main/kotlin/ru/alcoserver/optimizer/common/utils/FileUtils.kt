package ru.alcoserver.optimizer.common.utils

import java.io.File

/**
 * Каталоги оптимизатора на диске сервера. Заполняются при старте сервера
 * из `optimizer.data-dir` (по умолчанию `optimizer` в рабочей папке).
 */
object OptimizerPaths {
    @Volatile
    var dataDir: String = "optimizer"

    @Volatile
    var backupDir: String = "optimizer/backups"

    @Volatile
    var downloadsDir: String = "optimizer/uploads"
}

fun writeToFile(path: String, content: String) {
    try {
        val file = File(path)
        file.parentFile?.mkdirs()
        file.writeText(content)
    } catch (e: Exception) {
        AppLog.log("[FileUtils] writeToFile error: ${e.message}")
    }
}

fun readFromFile(path: String): String? {
    return try {
        val file = File(path)
        if (file.exists()) file.readText() else null
    } catch (e: Exception) {
        AppLog.log("[FileUtils] readFromFile error: ${e.message}")
        null
    }
}

fun getBackupDir(): String = OptimizerPaths.backupDir

fun getDataDir(): String = OptimizerPaths.dataDir

fun getDownloadsDir(): String = OptimizerPaths.downloadsDir
