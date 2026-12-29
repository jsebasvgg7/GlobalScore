package me.globalscore.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import org.jetbrains.skiko.wasm.onWasmReady

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    onWasmReady {
        val container = document.getElementById("globalscore-app") ?: return@onWasmReady
        if (document.location?.pathname?.startsWith("/native/") == true) {
            kotlinx.browser.window.navigator.serviceWorker.register("/sw.js")
        }
        ComposeViewport(container) { AppWithPushSettings(
            null,
            pushDestination = if (kotlinx.browser.window.location.search == "?section=juegos") "games" else null,
            onPushOpened = {
                kotlinx.browser.window.history.replaceState(null, "", kotlinx.browser.window.location.pathname)
            },
            kopaEntry = { database, owner, host -> WebKopa(database, owner, host) },
        ) }
    }
}
