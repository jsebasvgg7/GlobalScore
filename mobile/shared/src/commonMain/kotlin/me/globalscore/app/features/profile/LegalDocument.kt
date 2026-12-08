package me.globalscore.app.features.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler

internal const val LegalVersion = "2026-12-07"

@Composable
internal fun LegalLinks(contentColor: Color = MaterialTheme.colorScheme.primary) {
    val uriHandler = LocalUriHandler.current
    Column {
        listOf(
            "terminos" to "Términos y condiciones",
            "privacidad" to "Política de privacidad",
            "pagos" to "Pagos, cancelaciones y reembolsos",
        ).forEach { (path, title) ->
            TextButton(onClick = { uriHandler.openUri("https://globalscore.me/legal/$path") }) {
                Text(title, color = contentColor)
            }
        }
    }
}
