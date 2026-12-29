package me.globalscore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import me.globalscore.app.features.plus.PlusActivationPreviewDialog

class PlusActivationPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var dark by rememberSaveable { mutableStateOf(false) }
            var open by rememberSaveable { mutableStateOf(false) }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val colors = if (dark) darkColorScheme(
                primary = Color(0xFFB9AAFF), background = Color(0xFF151024),
                surface = Color(0xFF201A34), onSurface = Color(0xFFEDE7FF),
            ) else lightColorScheme(primary = Color(0xFF664AF8))
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize(), color = colors.background) {
                    Column(
                        Modifier.safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Bienvenida Plus", style = MaterialTheme.typography.headlineMedium)
                        Text("Vista local de prueba. No activa Plus ni realiza pagos.")
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilterChip(selected = !dark, onClick = { dark = false }, label = { Text("Claro") })
                            FilterChip(selected = dark, onClick = { dark = true }, label = { Text("Oscuro") })
                        }
                        Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Abrir bienvenida Plus")
                        }
                    }
                    if (open) PlusActivationPreviewDialog(dark = dark, onDismiss = { open = false })
                }
            }
        }
    }
}
