package ru.alcoserver.admin

import java.io.File

/**
 * Список разрешённых администраторов из внешнего файла рядом с jar.
 *
 * Файл перечитывается при каждой проверке, поэтому изменение применяется без
 * перезапуска и перепаковки jar. Формат: один email в строке, строки с `#` —
 * комментарии, пустые строки игнорируются. Сравнение без учёта регистра.
 * Если файла нет или в нём нет ни одного email — используется значение по умолчанию.
 */
class AdminRegistry(
    private val file: File,
    private val defaultEmail: String = DEFAULT_ADMIN_EMAIL,
) {
    fun isAdmin(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return false
        return normalized in loadAdmins()
    }

    fun loadAdmins(): Set<String> {
        val emails = try {
            if (file.exists()) {
                file.readLines(Charsets.UTF_8)
                    .map { it.substringBefore('#').trim() }
                    .filter { it.isNotEmpty() }
                    .map { it.lowercase() }
                    .toSet()
            } else {
                emptySet()
            }
        } catch (_: Exception) {
            emptySet()
        }
        return emails.ifEmpty { setOf(defaultEmail.trim().lowercase()) }
    }

    companion object {
        const val DEFAULT_ADMIN_EMAIL = "verushkinroman@gmail.com"
    }
}
