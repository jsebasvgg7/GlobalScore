package me.globalscore.app

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

expect fun initialBoldPaymentReference(): String?

@androidx.compose.runtime.Composable
internal expect fun NativeBackHandler(enabled: Boolean = true, onBack: () -> Unit)
