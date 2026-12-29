package me.globalscore.app.features.plus

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import globalscore.shared.generated.resources.*
import org.jetbrains.compose.resources.Font

@Composable
fun PlusActivationPreviewDialog(dark: Boolean, onDismiss: () -> Unit) {
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFB9AAFF), surface = Color(0xFF201A34), background = Color(0xFF151024),
        onSurface = Color(0xFFEDE7FF), tertiary = Color(0xFF8061DB), onTertiary = Color.White,
    ) else lightColorScheme(
        primary = Color(0xFF664AF8), surface = Color.White, background = Color.White,
        onSurface = Color(0xFF664AF8), tertiary = Color(0xFF664AF8), onTertiary = Color.White,
    )
    val font = FontFamily(Font(Res.font.elms_regular, FontWeight.Normal), Font(Res.font.elms_bold, FontWeight.Bold))
    val defaults = MaterialTheme.typography
    MaterialTheme(colorScheme = colors, typography = defaults.copy(
        labelSmall = defaults.labelSmall.copy(fontFamily = font),
        labelLarge = defaults.labelLarge.copy(fontFamily = font),
        bodySmall = defaults.bodySmall.copy(fontFamily = font),
        bodyMedium = defaults.bodyMedium.copy(fontFamily = font),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = font),
    )) {
        PlusActivationDialog(dark = dark, onClose = onDismiss, onExplore = onDismiss)
    }
}
