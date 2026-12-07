package ru.alcoserver.models

enum class AppLocale(val value: String) {
    Rus("Ru"),
    Eng("En");

    companion object {
        fun fromValue(value: String): AppLocale {
            return entries.find { it.value.equals(value, ignoreCase = true) } ?: Rus
        }
    }
}
