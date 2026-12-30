package ru.alcoserver.optimizer.feature_scan.domain.models

data class DeleteAllResult(
    val deleted: Int,
    val total: Int,
    val failedUsers: List<InactiveUser>,
    val stopped: Boolean = false,
) {
    val failed: Int get() = failedUsers.size
}
