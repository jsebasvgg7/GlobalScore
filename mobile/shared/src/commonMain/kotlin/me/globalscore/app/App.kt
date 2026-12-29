package me.globalscore.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import io.github.jan.supabase.SupabaseClient
import me.globalscore.app.features.auth.AuthScreen

@Composable
internal expect fun rememberThemePreference(): MutableState<Boolean>

@Composable
internal expect fun ApplyStatusBarTheme(dark: Boolean)

class NativePushSupport(
    val settings: @Composable (PushDeviceRegistration, Boolean) -> Unit,
    val showInvitation: @Composable (PushDeviceRegistration) -> Boolean,
    val pause: suspend (PushDeviceRegistration) -> Unit,
    val sync: suspend (PushDeviceRegistration) -> Unit,
)

internal val LocalPushSettings = staticCompositionLocalOf<(@Composable (Boolean) -> Unit)?> { null }
internal val LocalPushInvitation = compositionLocalOf { false }
internal val LocalDarkTheme = compositionLocalOf { false }

class KopaHostActions(
    val exit: () -> Unit,
    val header: @Composable (() -> Unit) -> Unit,
    val avatar: @Composable (Modifier, @Composable () -> Unit) -> Unit,
    val navigation: @Composable () -> Unit,
    val darkTheme: Boolean,
    val statusBar: @Composable (Boolean) -> Unit,
)

typealias KopaEntry = @Composable (SupabaseClient, String, KopaHostActions) -> Unit

internal val LocalKopaEntry = staticCompositionLocalOf<KopaEntry?> { null }

@Composable
fun App() = AppWithPushSettings(null)

@Composable
fun AppWithPushSettings(
    pushSupport: NativePushSupport?,
    pushDestination: String? = null,
    onPushOpened: () -> Unit = {},
    kopaEntry: KopaEntry? = null,
) {
    var dark by rememberThemePreference()
    ApplyStatusBarTheme(dark)
    CompositionLocalProvider(LocalDarkTheme provides dark, LocalKopaEntry provides kopaEntry) {
        MaterialTheme {
            AuthScreen(
                dark = dark, onToggleTheme = { dark = !dark }, pushSupport = pushSupport,
                pushDestination = pushDestination, onPushOpened = onPushOpened,
            )
        }
    }
}
