package com.alcodb.optimizer.feature_scan.compose

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal fun formatBackupTimestamp(epochMillis: Long): String? {
    if (epochMillis <= 0L) return null
    return try {
        val dateTime = Instant.fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        val day = dateTime.day.toString().padStart(2, '0')
        val month = dateTime.month.number.toString().padStart(2, '0')
        val hour = dateTime.hour.toString().padStart(2, '0')
        val minute = dateTime.minute.toString().padStart(2, '0')
        "$day.$month.${dateTime.year} $hour:$minute"
    } catch (_: Exception) {
        null
    }
}
