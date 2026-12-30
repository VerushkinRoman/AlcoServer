package ru.alcoserver.optimizer.common.data.datasource

/**
 * Полный контракт Firestore. Композиция узких интерфейсов: потребители
 * зависят только от нужной им части.
 */
interface FirestoreDataSource :
    FirestoreDocumentDataSource,
    FirestoreFieldDataSource,
    FirebaseAuthDataSource,
    RegistryDataSource
