package ru.alcoserver.optimizer.feature_scan.data.repository

import ru.alcoserver.optimizer.common.domain.utils.Error
import ru.alcoserver.optimizer.common.domain.utils.Result
import ru.alcoserver.optimizer.feature_scan.data.datasource.ScanDataSource

internal data class NewSchemeIdentifiers(
    val emails: Set<String>,
    val uids: Set<String>,
)

internal suspend fun ScanDataSource.readNewSchemeIdentifiers(): Result<NewSchemeIdentifiers, Error> {
    val emails = when (val result = listCollectionDocumentIds("email_index")) {
        is Result.Error -> return result
        is Result.Success -> result.data.map { it.lowercase() }.toSet()
    }
    val users = when (val result = listCollectionDocumentIds("users")) {
        is Result.Error -> return result
        is Result.Success -> result.data
    }
    val anonymous = when (val result = listCollectionDocumentIds("anonymous_user")) {
        is Result.Error -> return result
        is Result.Success -> result.data
    }
    return Result.Success(NewSchemeIdentifiers(emails = emails, uids = (users + anonymous).toSet()))
}
