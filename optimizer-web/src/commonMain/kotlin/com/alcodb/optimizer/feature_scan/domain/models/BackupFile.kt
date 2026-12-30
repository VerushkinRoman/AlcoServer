package com.alcodb.optimizer.feature_scan.domain.models

/** Выбранный в браузере файл бэкапа базы данных. */
data class BackupFile(
    val name: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is BackupFile && name == other.name && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * name.hashCode() + bytes.contentHashCode()
}
