package me.globalscore.app.features.plus

import androidx.compose.runtime.*
import platform.Foundation.NSUserDefaults

@Composable
internal actual fun rememberPlusWelcomeReference(authId: String, slot: String): MutableState<String?> {
    val preferences = remember { NSUserDefaults.standardUserDefaults }
    val key = "plus_${slot}_$authId"
    val state = remember(preferences, key) { mutableStateOf(preferences.stringForKey(key)) }
    return remember(state) {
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
