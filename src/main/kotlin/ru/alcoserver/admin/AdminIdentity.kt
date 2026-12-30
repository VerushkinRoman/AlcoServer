package ru.alcoserver.admin

/** Подтверждённая личность из Firebase ID-токена. */
data class AdminIdentity(
    val uid: String,
    val email: String?,
)
