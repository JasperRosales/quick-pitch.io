@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalWasmJsInterop::class)

package io.quickpitch.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.coroutines.MainScope

fun main() {
    val app = AppState(webPlatform(), MainScope())
    onBrowserBack {
        val stepped = app.canGoBack
        if (stepped) app.back()
        stepped
    }
    ComposeViewport(document.body!!) {
        App(app)
        LaunchedEffect(app.ready) { if (app.ready) started() }
    }
}
