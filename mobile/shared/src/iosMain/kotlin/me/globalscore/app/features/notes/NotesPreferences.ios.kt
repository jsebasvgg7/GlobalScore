package me.globalscore.app.features.notes

import androidx.compose.runtime.*
import platform.Foundation.NSUserDefaults

@Composable
internal actual fun rememberNotesPreferences(authId: String): MutableState<String?> {
    val preferences = remember { NSUserDefaults.standardUserDefaults }
    val key = "notes_view_$authId"
    val state = remember(preferences, key) { mutableStateOf(preferences.stringForKey(key)) }
    return remember(preferences, key, state) {
        object : MutableState<String?> {
            override var value: String?
                get() = state.value
                set(value) {
                    preferences.setObject(value, forKey = key)
                    state.value = value
                }
            override fun component1(): String? = value
            override fun component2(): (String?) -> Unit = { value = it }
        }
    }
}
