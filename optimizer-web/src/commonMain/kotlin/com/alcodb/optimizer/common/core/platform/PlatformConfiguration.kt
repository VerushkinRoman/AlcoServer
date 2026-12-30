package com.alcodb.optimizer.common.core.platform

/**
 * Платформенные возможности веб-интерфейса.
 */
data class PlatformConfiguration(
    val apiBaseUrl: String = "",
) {
    val isDesktop: Boolean get() = true

    fun logout() {
        logoutAndRedirect()
    }
}

expect fun logoutAndRedirect()

expect fun downloadUrl(url: String)

expect fun currentOrigin(): String
