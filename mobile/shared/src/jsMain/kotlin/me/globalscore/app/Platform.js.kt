package me.globalscore.app

import kotlinx.browser.window

actual fun getPlatform(): Platform = object : Platform {
    override val name = "Web"
}

@androidx.compose.runtime.Composable
internal actual fun NativeBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

actual fun initialBoldPaymentReference(): String? = window.location.search
    .removePrefix("?").split('&')
    .firstOrNull { it.startsWith("payment_reference=") }
    ?.substringAfter('=')
    ?.takeIf { Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}").matches(it) }
