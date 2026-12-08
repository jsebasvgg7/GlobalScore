package me.globalscore.app.features.plus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import globalscore.shared.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun PlusActivationDialog(dark: Boolean, onClose: () -> Unit, onExplore: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurface.copy(alpha = 0.7f)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            val compact = maxWidth < 600.dp
            Surface(
                modifier = Modifier.align(if (compact) Alignment.BottomCenter else Alignment.Center)
                    .widthIn(max = 440.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                contentColor = colors.onSurface,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.22f)),
                shadowElevation = 12.dp,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterEnd) {
                        IconButton(onClick = onClose) {
                            Icon(painterResource(Res.drawable.stats_x), "Cerrar bienvenida Plus", Modifier.size(18.dp).offset(x = 3.dp, y = (-3).dp), tint = muted)
                        }
                    }
                    Column(
                        Modifier.padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "BIENVENIDO A GLOBALSCORE PLUS", color = colors.primary,
                            style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Tu Plus ya está activo.", modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Una nueva forma de vivir GlobalScore.", style = MaterialTheme.typography.bodyMedium, color = muted, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(24.dp))
                        Image(
                            painterResource(Res.drawable.plus_activation_ticket), contentDescription = null,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1200f / 520f), contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.height(24.dp))
                        PlusActivationBenefit(Res.drawable.huge_chart_bar_line, "Pronósticos de los partidos")
                        PlusActivationBenefit(Res.drawable.profile_pencil, "Personaliza tu perfil")
                        PlusActivationBenefit(Res.drawable.home_calendar, "Edita hasta el inicio del partido")
                        Spacer(Modifier.height(16.dp))
                        Text("Consulta la vigencia en tu cuenta", style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onExplore, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = if (dark) Color(0xFF151024) else Color.White,
                            ),
                        ) {
                            Text("Explorar mi Plus", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Volver al inicio", style = MaterialTheme.typography.labelLarge, color = muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlusActivationBenefit(icon: DrawableResource, label: String) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(8.dp), color = colors.primary.copy(alpha = 0.08f)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(10.dp).size(20.dp), tint = colors.primary)
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
