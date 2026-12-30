package ru.alcoserver.optimizer.common.core.platform

/**
 * Параметры запуска оптимизатора на сервере: пути к каталогу данных и каталогу бэкапов.
 * Каталог данных задаётся в `application.conf` (`optimizer.data-dir`).
 */
data class PlatformConfiguration(
    val isDebug: Boolean = false,
    val firebaseConfigPath: String = "",
    val databasePath: String,
    val databaseBackupDir: String,
    val isDesktop: Boolean = false,
)
