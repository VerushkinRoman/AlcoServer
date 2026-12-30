package com.alcodb.optimizer.common.compose.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

expect fun copyTextToClipboard(text: String)

/**
 * Returns a callback that copies [text] into the system clipboard.
 */
@Composable
fun rememberCopyTextToClipboard(): (String) -> Unit {
    return remember { { text -> copyTextToClipboard(text) } }
}
