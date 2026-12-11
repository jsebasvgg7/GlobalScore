package me.globalscore.app.features.notes

import androidx.compose.runtime.*
import kotlinx.browser.window

@Composable
internal actual fun rememberNotesPreferences(authId: String): MutableState<String?> {
    val key = "globalscore.native.notes_view.$authId"
    val state = remember(key) { mutableStateOf(runCatching { window.localStorage.getItem(key) }.getOrNull()) }
    return remember(key, state) {
        object : MutableState<String?> {
            override var value: String?
                get() = state.value
                set(value) {
                    runCatching { window.localStorage.setItem(key, value.orEmpty()) }
                    state.value = value
                }
            override fun component1(): String? = value
            override fun component2(): (String?) -> Unit = { value = it }
        }
    }
}
