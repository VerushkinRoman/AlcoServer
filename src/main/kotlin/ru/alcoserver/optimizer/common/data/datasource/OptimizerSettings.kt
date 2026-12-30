package ru.alcoserver.optimizer.common.data.datasource

import java.io.File
import java.util.Properties

/**
 * Настройки прогресса сканирования и метаданные бэкапов в файле каталога данных
 * сервера (`optimizer.properties`), чтобы они переживали перезапуск сервера.
 */
class OptimizerSettings(
    private val file: File,
) {
    private val properties = Properties()

    init {
        load()
    }

    @Synchronized
    fun getLong(key: String, defaultValue: Long): Long =
        properties.getProperty(key)?.toLongOrNull() ?: defaultValue

    @Synchronized
    fun getInt(key: String, defaultValue: Int): Int =
        properties.getProperty(key)?.toIntOrNull() ?: defaultValue

    @Synchronized
    operator fun set(key: String, value: Long) {
        properties.setProperty(key, value.toString())
        save()
    }

    @Synchronized
    operator fun set(key: String, value: Int) {
        properties.setProperty(key, value.toString())
        save()
    }

    @Synchronized
    fun remove(key: String) {
        properties.remove(key)
        save()
    }

    private fun load() {
        try {
            if (file.exists()) {
                file.inputStream().use { properties.load(it) }
            }
        } catch (_: Exception) {
            properties.clear()
        }
    }

    private fun save() {
        try {
            file.parentFile?.mkdirs()
            file.outputStream().use {
                properties.store(it, "AlcoServer optimizer settings")
            }
        } catch (_: Exception) {
        }
    }
}
