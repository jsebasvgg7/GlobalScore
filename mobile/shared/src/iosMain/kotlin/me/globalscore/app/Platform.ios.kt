package me.globalscore.app

import platform.UIKit.UIDevice

class IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
}

actual fun getPlatform(): Platform = IOSPlatform()

actual fun initialBoldPaymentReference(): String? = null

@androidx.compose.runtime.Composable
internal actual fun NativeBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
