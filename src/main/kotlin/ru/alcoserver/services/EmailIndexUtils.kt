package ru.alcoserver.services

internal fun uidFromEmailIndex(data: Map<String, Any?>?): String? =
    (data?.get("uid") as? String)?.trim()?.takeIf { it.isNotBlank() }
