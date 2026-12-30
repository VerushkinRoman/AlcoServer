package ru.alcoserver.optimizer

import app.cash.sqldelight.db.SqlDriver
import ru.alcoserver.optimizer.common.core.platform.PlatformConfiguration
import ru.alcoserver.optimizer.common.data.database.createDatabaseDriver
import ru.alcoserver.optimizer.common.data.datasource.FirestoreDataSourceImpl
import ru.alcoserver.optimizer.common.data.datasource.LocalStorageDataSource
import ru.alcoserver.optimizer.common.data.datasource.LocalStorageDataSourceImpl
import ru.alcoserver.optimizer.common.data.datasource.OptimizerSettings
import ru.alcoserver.optimizer.common.domain.utils.Dispatchers
import ru.alcoserver.optimizer.common.domain.utils.DispatchersImpl
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.utils.OptimizerPaths
import ru.alcoserver.optimizer.db.OptimizerDatabase
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanCacheDataSourceImpl
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSourceImpl
import ru.alcoserver.optimizer.feature_scan.data.repository.DatabaseBackupService
import ru.alcoserver.optimizer.feature_scan.data.repository.DocumentLoader
import ru.alcoserver.optimizer.feature_scan.data.repository.ManifestBuilder
import ru.alcoserver.optimizer.feature_scan.data.repository.ScanCacheRepositoryImpl
import ru.alcoserver.optimizer.feature_scan.data.repository.ScanRepositoryImpl
import ru.alcoserver.optimizer.feature_scan.domain.repository.LocalDatabaseBackupRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanCacheRepository
import ru.alcoserver.optimizer.feature_scan.domain.repository.ScanRepository
import java.io.File

/**
 * Хранит все компоненты оптимизатора на сервере: SQLite-кэш, Firebase Admin,
 * репозитории и файловые сервисы. Создаётся один раз при старте сервера.
 */
class OptimizerEngine(
    dataDir: File,
    firebaseConfigPath: String,
) {
    val dataDir: File = dataDir.absoluteFile
    val uploadsDir: File = File(this.dataDir, "uploads").apply { mkdirs() }
    val backupDir: File = File(this.dataDir, "backups").apply { mkdirs() }

    val configuration: PlatformConfiguration
    val dispatchers: Dispatchers = DispatchersImpl()
    val driver: SqlDriver
    val database: OptimizerDatabase
    val settings: OptimizerSettings
    val firestore: FirestoreDataSourceImpl
    val localStorage: LocalStorageDataSource
    val scanDataSource: ScanDataSource
    val scanCache: ScanCacheRepository
    val scanRepository: ScanRepository
    val databaseBackup: LocalDatabaseBackupRepository

    init {
        OptimizerPaths.dataDir = this.dataDir.absolutePath
        OptimizerPaths.backupDir = backupDir.absolutePath
        OptimizerPaths.downloadsDir = uploadsDir.absolutePath

        configuration = PlatformConfiguration(
            isDebug = false,
            firebaseConfigPath = firebaseConfigPath,
            databasePath = File(this.dataDir, "optimizer.db").absolutePath,
            databaseBackupDir = this.dataDir.absolutePath,
        )
        driver = createDatabaseDriver(this.dataDir)
        database = OptimizerDatabase(driver)
        settings = OptimizerSettings(File(this.dataDir, "optimizer.properties"))
        firestore = FirestoreDataSourceImpl()
        val init = firestore.initialize(firebaseConfigPath)
        localStorage = LocalStorageDataSourceImpl(settings)
        scanDataSource = ScanDataSourceImpl(firestore)
        val cacheDataSource = ScanCacheDataSourceImpl(database = database, dispatchers = dispatchers)
        scanCache = ScanCacheRepositoryImpl(cacheDataSource)
        val manifest = ManifestBuilder(firestore = firestore, cache = scanCache, dispatchers = dispatchers)
        val loader = DocumentLoader(firestore = firestore, cache = scanCache, dispatchers = dispatchers)
        scanRepository = ScanRepositoryImpl(
            scanDataSource = scanDataSource,
            firestoreDataSource = firestore,
            localStorageDataSource = localStorage,
            cacheRepository = scanCache,
            dispatchers = dispatchers,
            manifest = manifest,
            loader = loader,
        )
        databaseBackup = DatabaseBackupService(
            driver = driver,
            settings = settings,
            configuration = configuration,
            cache = scanCache,
            dispatchers = dispatchers,
            firestore = firestore,
        )

        if (init is Result.Error) {
            System.err.println("[Optimizer] Firebase unavailable, operations with database are disabled")
        }
    }

    fun close() {
        driver.close()
    }
}
