package com.alcodb.optimizer.common.core.platform

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.JsFun

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    "() => { fetch('/admin/api/auth/logout', { method: 'POST', credentials: 'same-origin' })" +
        ".finally(() => { window.location.href = '/admin'; }); }",
)
private external fun jsLogout()

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    "(url) => { const a = document.createElement('a'); a.href = url; a.rel = 'noopener'; " +
        "document.body.appendChild(a); a.click(); document.body.removeChild(a); }",
)
private external fun jsDownloadUrl(url: String)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("() => window.location.origin")
private external fun jsOrigin(): String

actual fun logoutAndRedirect() {
    jsLogout()
}

actual fun downloadUrl(url: String) {
    jsDownloadUrl(url)
}

actual fun currentOrigin(): String = jsOrigin()
