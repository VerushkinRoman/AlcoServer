package com.alcodb.optimizer.feature_scan.di

import com.alcodb.optimizer.common.core.platform.PlatformConfiguration
import com.alcodb.optimizer.common.core.platform.currentOrigin
import com.alcodb.optimizer.common.data.datasource.FirestoreDataSource
import com.alcodb.optimizer.common.data.datasource.FirestoreDocumentDataSource
import com.alcodb.optimizer.common.data.datasource.FirestoreFieldDataSource
import com.alcodb.optimizer.common.data.datasource.HttpFirestoreDataSource
import com.alcodb.optimizer.common.data.network.ApiClient
import com.alcodb.optimizer.common.data.network.apiJson
import com.alcodb.optimizer.common.domain.utils.Result
import com.alcodb.optimizer.feature_scan.data.repository.HttpLocalDatabaseBackupRepository
import com.alcodb.optimizer.feature_scan.data.repository.HttpScanCacheRepository
import com.alcodb.optimizer.feature_scan.data.repository.HttpScanRepository
import com.alcodb.optimizer.feature_scan.domain.repository.BackupRepository
import com.alcodb.optimizer.feature_scan.domain.repository.LocalDatabaseBackupRepository
import com.alcodb.optimizer.feature_scan.domain.repository.ScanCacheRepository
import com.alcodb.optimizer.feature_scan.domain.repository.ScanRepository
import com.alcodb.optimizer.feature_scan.presentation.RestoreViewModel
import com.alcodb.optimizer.feature_scan.presentation.ScanViewModel
import com.alcodb.optimizer.feature_scan.presentation.coordinators.RemoteDocumentCopyCoordinator
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import org.kodein.di.DI
import org.kodein.di.bindProvider
import org.kodein.di.bindSingleton
import org.kodein.di.instance

val webModule = DI.Module("WebModule") {
    bindSingleton<PlatformConfiguration> {
        PlatformConfiguration(apiBaseUrl = currentOrigin())
    }
    bindSingleton<ApiClient> {
        ApiClient(
            baseUrl = currentOrigin(),
            http = HttpClient {
                install(ContentNegotiation) {
                    json(apiJson)
                }
            },
        )
    }
    bindSingleton<ScanRepository> {
        HttpScanRepository(instance())
    }
    bindSingleton<BackupRepository> {
        instance<ScanRepository>()
    }
    bindSingleton<ScanCacheRepository> {
        HttpScanCacheRepository(instance())
    }
    bindSingleton<LocalDatabaseBackupRepository> {
        HttpLocalDatabaseBackupRepository(instance())
    }
    bindSingleton<FirestoreDataSource> {
        HttpFirestoreDataSource(instance())
    }
    bindSingleton<FirestoreDocumentDataSource> {
        instance<FirestoreDataSource>()
    }
    bindSingleton<FirestoreFieldDataSource> {
        instance<FirestoreDataSource>()
    }
    bindProvider {
        RestoreViewModel(
            backupRepository = instance(),
            databaseBackup = instance(),
        )
    }
    bindProvider {
        val dataSource: FirestoreDataSource = instance()
        ScanViewModel(
            scanRepository = instance(),
            remoteCopy = RemoteDocumentCopyCoordinator(
                firestore = instance(),
                cache = instance(),
            ),
            databaseBackup = instance(),
            initFirebase = {
                val result = dataSource.initialize()
                when (result) {
                    is Result.Success -> Unit
                    is Result.Error -> throw IllegalStateException("Firebase initialization failed: ${result.error}")
                }
            },
        )
    }
}
