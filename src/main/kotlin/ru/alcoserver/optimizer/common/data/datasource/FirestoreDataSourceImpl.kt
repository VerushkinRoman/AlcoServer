package ru.alcoserver.optimizer.common.data.datasource

import ru.alcoserver.optimizer.common.domain.utils.DataError
import ru.alcoserver.optimizer.common.domain.utils.EmptyResult
import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.EmptySuccessResult
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.common.utils.AppLog
import com.google.auth.oauth2.GoogleCredentials
import com.google.cloud.firestore.CollectionReference
import com.google.cloud.firestore.DocumentReference
import com.google.cloud.firestore.FieldValue
import com.google.cloud.firestore.Firestore
import com.google.cloud.firestore.FirestoreOptions
import com.google.cloud.firestore.SetOptions
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.AuthErrorCode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import io.grpc.ManagedChannelProvider
import io.grpc.ManagedChannelRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong

class FirestoreDataSourceImpl : FirestoreDataSource {
    private var db: Firestore? = null
    private var initialized = false
    private val readCount = AtomicLong(0)

    override fun initialize(firebaseConfigPath: String): EmptyResult<Error> {
        if (initialized) return EmptySuccessResult

        return try {
            try {
                val provider = Class.forName("io.grpc.okhttp.OkHttpChannelProvider")
                    .getDeclaredConstructor().newInstance() as ManagedChannelProvider
                ManagedChannelRegistry.getDefaultRegistry().register(provider)
            } catch (_: Exception) {
            }
            val serviceAccount = FileInputStream(firebaseConfigPath)

            val options = FirebaseOptions.builder()
                .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                .build()

            if (FirebaseApp.getApps().isEmpty()) {
                FirebaseApp.initializeApp(options)
            }

            val firestoreOptions = FirestoreOptions.newBuilder()
                .setProjectId(FirebaseApp.getInstance().options.projectId)
                .setCredentials(GoogleCredentials.fromStream(FileInputStream(firebaseConfigPath)))
                .build()

            db = firestoreOptions.service
            initialized = true
            readCount.set(0)
            EmptySuccessResult
        } catch (e: Exception) {
            AppLog.log("[Firestore] Failed to initialize Firebase: ${e.stackTraceToString()}")
            Result.Error(DataError.InitializationError)
        }
    }

    override fun isInitialized(): Boolean = initialized

    override fun getReadCount(): Long = readCount.get()

    override fun resetReadCount() {
        readCount.set(0)
    }

    override suspend fun listCollections(): Result<List<String>, Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                val collections = firestore.listCollections().map { it.id }
                readCount.incrementAndGet()
                Result.Success(collections)
            } catch (e: Exception) {
                AppLog.log("[Firestore] listCollections failed: ${e.message}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun listDocuments(collection: String): Result<List<String>, Error> =
        listDocumentsByPath(collection)

    override suspend fun listDocumentsByPath(collectionPath: String): Result<List<String>, Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                val documents = firestore.collection(collectionPath).listDocuments().map { it.id }
                readCount.incrementAndGet()
                Result.Success(documents)
            } catch (e: Exception) {
                AppLog.log("[Firestore] listDocuments('$collectionPath') failed: ${e.message}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun listSubcollections(documentPath: String): Result<List<String>, Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                val subcollections = firestore.document(documentPath).listCollections().map { it.path }
                readCount.incrementAndGet()
                Result.Success(subcollections)
            } catch (e: Exception) {
                AppLog.log("[Firestore] listSubcollections('$documentPath') failed: ${e.message}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun getDocumentByPath(path: String): Result<Map<String, Any>?, Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                val snapshot = firestore.document(path).get().get(30, TimeUnit.SECONDS)
                readCount.incrementAndGet()
                Result.Success(if (snapshot.exists()) snapshot.data else null)
            } catch (_: TimeoutException) {
                Result.Success(null)
            } catch (e: Exception) {
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun deleteDocumentByPath(path: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                firestore.document(path).delete().get(30, TimeUnit.SECONDS)
                EmptySuccessResult
            } catch (_: TimeoutException) {
                EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Firestore] deleteDocument('$path') failed: ${e.stackTraceToString()}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun deleteField(path: String, field: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                firestore.document(path)
                    .set(mapOf(field to FieldValue.delete()), SetOptions.merge())
                    .get(30, TimeUnit.SECONDS)
                EmptySuccessResult
            } catch (_: TimeoutException) {
                EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Firestore] deleteField('$path.$field') failed: ${e.stackTraceToString()}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun deleteDocumentSubtree(path: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                deleteDocumentSubtreeInternal(firestore, firestore.document(path))
                EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Firestore] deleteDocumentSubtree('$path') failed: ${e.stackTraceToString()}")
                Result.Error(mapReadError(e))
            }
        }

    private fun isUserNotFoundException(error: Throwable): Boolean {
        if (error is FirebaseAuthException && error.authErrorCode == AuthErrorCode.USER_NOT_FOUND) {
            return true
        }
        val message = error.message.orEmpty()
        return message.contains("USER_NOT_FOUND") ||
            message.contains("No user record found", ignoreCase = true)
    }

    private fun mapReadError(error: Exception): Error {
        val message = error.message.orEmpty().uppercase()
        return when {
            message.contains("RESOURCE_EXHAUSTED") || message.contains("QUOTA") -> DataError.QuotaExceeded
            message.contains("UNAVAILABLE") -> DataError.Unavailable
            message.contains("PERMISSION_DENIED") || message.contains("UNAUTHENTICATED") ->
                DataError.PermissionDenied
            else -> DataError.ReadError
        }
    }

    override suspend fun getDocument(
        collection: String,
        document: String,
    ): Result<Map<String, Any>?, Error> = getDocumentByPath("$collection/$document")

    override suspend fun deleteDocument(
        collection: String,
        document: String,
    ): EmptyResult<Error> = deleteDocumentByPath("$collection/$document")

    override suspend fun deleteCollectionRecursive(collection: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            if (ServiceCollections.isService(collection)) {
                AppLog.log("[Firestore] Refusing to delete service collection: $collection")
                return@withContext EmptySuccessResult
            }
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                deleteCollectionRecursiveInternal(firestore, firestore.collection(collection))
                EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Firestore] deleteCollectionRecursive('$collection') failed: ${e.stackTraceToString()}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun setDocumentMerge(
        collection: String,
        document: String,
        data: Map<String, Any?>,
    ): EmptyResult<Error> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
        try {
            firestore.collection(collection).document(document)
                .set(data, SetOptions.merge())
                .get(30, TimeUnit.SECONDS)
            EmptySuccessResult
        } catch (_: TimeoutException) {
            EmptySuccessResult
        } catch (_: Exception) {
            Result.Error(DataError.WriteError)
        }
    }

    override suspend fun deleteAuthUser(uid: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            try {
                FirebaseAuth.getInstance().deleteUser(uid)
                AppLog.log("[FirebaseAuth] Deleted auth user: $uid")
                EmptySuccessResult
            } catch (e: Throwable) {
                if (isUserNotFoundException(e)) {
                    AppLog.log("[FirebaseAuth] Auth user $uid already deleted (orphaned collection)")
                    EmptySuccessResult
                } else {
                    AppLog.log("[FirebaseAuth] Failed to delete auth user $uid: ${e.stackTraceToString()}")
                    Result.Error(DataError.DeleteError)
                }
            }
        }

    override suspend fun deleteAuthUserByEmail(email: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            try {
                val auth = FirebaseAuth.getInstance()
                val userRecord = auth.getUserByEmail(email)
                auth.deleteUser(userRecord.uid)
                AppLog.log("[FirebaseAuth] Deleted auth user: $email (uid=${userRecord.uid})")
                EmptySuccessResult
            } catch (e: Throwable) {
                if (isUserNotFoundException(e)) {
                    AppLog.log("[FirebaseAuth] Auth user $email already deleted (orphaned collection)")
                    EmptySuccessResult
                } else {
                    AppLog.log("[FirebaseAuth] Failed to delete auth user $email: ${e.stackTraceToString()}")
                    Result.Error(DataError.DeleteError)
                }
            }
        }

    override suspend fun getRegistryEmails(): Result<List<String>, Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                val snapshot = firestore.collection(COLLECTION_USERS).document(DOCUMENT_USERS)
                    .get().get(30, TimeUnit.SECONDS)
                readCount.incrementAndGet()
                Result.Success(
                    if (snapshot.exists()) snapshot.data?.keys?.toList() ?: emptyList() else emptyList(),
                )
            } catch (_: TimeoutException) {
                AppLog.log("[Registry] Timeout reading registry emails")
                Result.Success(emptyList())
            } catch (_: Exception) {
                Result.Error(DataError.ReadError)
            }
        }

    override suspend fun getRegistryUserData(email: String): Result<Map<String, Any>?, Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                val snapshot = firestore.collection(COLLECTION_USERS).document(DOCUMENT_USERS)
                    .get().get(30, TimeUnit.SECONDS)
                readCount.incrementAndGet()
                @Suppress("UNCHECKED_CAST")
                val data = if (snapshot.exists()) {
                    snapshot.data?.get(email) as? Map<String, Any>
                } else {
                    null
                }
                Result.Success(data)
            } catch (_: TimeoutException) {
                AppLog.log("[Registry] Timeout reading registry data for $email")
                Result.Success(null)
            } catch (_: Exception) {
                Result.Error(DataError.ReadError)
            }
        }

    override suspend fun setRegistryUserData(
        email: String,
        data: Map<String, Any?>,
    ): EmptyResult<Error> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
        try {
            firestore.collection(COLLECTION_USERS).document(DOCUMENT_USERS)
                .set(mapOf(email to data), SetOptions.merge())
                .get(30, TimeUnit.SECONDS)
            EmptySuccessResult
        } catch (_: TimeoutException) {
            EmptySuccessResult
        } catch (_: Exception) {
            Result.Error(DataError.WriteError)
        }
    }

    override suspend fun deleteRegistryEmail(email: String): EmptyResult<Error> =
        withContext(Dispatchers.IO) {
            val firestore = db ?: return@withContext Result.Error(DataError.NotInitialized)
            try {
                firestore.collection(COLLECTION_USERS).document(DOCUMENT_USERS)
                    .set(mapOf(email to FieldValue.delete()), SetOptions.merge())
                    .get(30, TimeUnit.SECONDS)
                EmptySuccessResult
            } catch (_: TimeoutException) {
                EmptySuccessResult
            } catch (e: Exception) {
                AppLog.log("[Firestore] deleteRegistryEmail('$email') failed: ${e.stackTraceToString()}")
                Result.Error(mapReadError(e))
            }
        }

    override suspend fun listAllAuthUsers(): Result<List<String>, Error> =
        withContext(Dispatchers.IO) {
            try {
                val auth = FirebaseAuth.getInstance()
                val users = mutableListOf<String>()
                var page = auth.listUsers(null)
                while (true) {
                    for (user in page.values) {
                        user.email?.let(users::add)
                    }
                    if (page.hasNextPage()) {
                        page = auth.listUsers(page.nextPageToken)
                    } else {
                        break
                    }
                }
                AppLog.log("[FirebaseAuth] Listed auth users: ${users.size}")
                Result.Success(users)
            } catch (e: Exception) {
                AppLog.log("[FirebaseAuth] Failed to list auth users: ${e.message}")
                Result.Error(DataError.ReadError)
            }
        }

    override suspend fun listAllAuthUserRecords(): Result<List<AuthUserRecord>, Error> =
        withContext(Dispatchers.IO) {
            try {
                val auth = FirebaseAuth.getInstance()
                val records = mutableListOf<AuthUserRecord>()
                var page = auth.listUsers(null)
                while (true) {
                    for (user in page.values) {
                        records += AuthUserRecord(uid = user.uid, email = user.email)
                    }
                    if (page.hasNextPage()) {
                        page = auth.listUsers(page.nextPageToken)
                    } else {
                        break
                    }
                }
                AppLog.log("[FirebaseAuth] Listed auth user records: ${records.size}")
                Result.Success(records)
            } catch (e: Exception) {
                AppLog.log("[FirebaseAuth] Failed to list auth user records: ${e.message}")
                Result.Error(DataError.ReadError)
            }
        }

    companion object {
        private const val COLLECTION_USERS = "Collection_of_all_users"
        private const val DOCUMENT_USERS = "Users"
    }

    private fun deleteDocumentSubtreeInternal(
        firestore: Firestore,
        document: DocumentReference,
    ) {
        for (subcollection in document.listCollections()) {
            deleteCollectionRecursiveInternal(firestore, subcollection)
        }
        document.delete().get(30, TimeUnit.SECONDS)
    }

    private fun deleteCollectionRecursiveInternal(
        firestore: Firestore,
        collectionRef: CollectionReference,
    ) {
        var batch = firestore.batch()
        var batchCount = 0

        for (doc in collectionRef.listDocuments()) {
            val subcollections = doc.listCollections()
            for (subcollection in subcollections) {
                deleteCollectionRecursiveInternal(firestore, subcollection)
            }

            batch.delete(doc)
            batchCount++

            if (batchCount % 500 == 0) {
                batch.commit()
                batch = firestore.batch()
            }
        }

        if (batchCount % 500 != 0) {
            batch.commit()
        }
    }
}
