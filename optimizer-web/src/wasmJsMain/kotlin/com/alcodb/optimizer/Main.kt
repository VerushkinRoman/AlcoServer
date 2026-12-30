package com.alcodb.optimizer

import androidx.compose.ui.window.ComposeViewport
import com.alcodb.optimizer.common.compose.AlcoDbOptimizerApp
import com.alcodb.optimizer.common.core.di.Inject
import com.alcodb.optimizer.feature_scan.di.webModule
import kotlinx.browser.document
import org.kodein.di.DI
import org.kodein.di.direct

fun main() {
    Inject.createDependencies(DI { import(webModule, allowOverride = true) }.direct)
    ComposeViewport(document.body!!) {
        AlcoDbOptimizerApp()
    }
}
