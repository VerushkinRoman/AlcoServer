package com.alcodb.optimizer.common.compose.utils

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.JsFun

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(text) => { navigator.clipboard.writeText(text); }")
private external fun jsCopyText(text: String)

actual fun copyTextToClipboard(text: String) {
    jsCopyText(text)
}
