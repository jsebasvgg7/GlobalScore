package me.globalscore.app.features.plus

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberPlusWelcomeReference(authId: String, slot: String): MutableState<String?> {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) { context.getSharedPreferences("globalscore_preferences", 0) }
    val key = "plus_${slot}_$authId"
    val state = remember(preferences, key) { mutableStateOf(preferences.getString(key, null)) }
    return remember(state) {
        object : MutableState<String?> {
            override var value: String?
                get() = state.value
                set(value) {
                    preferences.edit().putString(key, value).apply()
                    state.value = value
                }
            override fun component1(): String? = value
            override fun component2(): (String?) -> Unit = { value = it }
        }
    }
}
