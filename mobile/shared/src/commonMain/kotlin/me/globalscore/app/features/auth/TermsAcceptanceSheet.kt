package me.globalscore.app.features.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.shared.generated.resources.Res
import globalscore.shared.generated.resources.zyrix
import me.globalscore.app.features.profile.LegalDate
import me.globalscore.app.features.profile.LegalLinks
import me.globalscore.app.features.profile.LegalTermsParagraphs
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun TermsAcceptanceSheet(
    dark: Boolean,
    accepted: Boolean,
    busy: Boolean,
    error: String?,
    onAcceptedChange: (Boolean) -> Unit,
    onContinue: () -> Unit,
    onSignOut: () -> Unit,
) {
    val background = if (dark) Color(0xFF151024) else Color(0xFFE6E0EC)
    val sheet = if (dark) Color(0xFF201A34) else Color(0xFFFAF7FE)
    val container = if (dark) Color(0xFF2D2443) else Color(0xFFF0E9F8)
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val fontScale = LocalDensity.current.fontScale

    Box(
        Modifier.fillMaxSize().background(background).safeDrawingPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().padding(top = 12.dp),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = sheet,
            contentColor = ink,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val compact = maxHeight < 680.dp || fontScale > 1.2f
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = if (compact) 10.dp else 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.width(64.dp).height(4.dp).background(muted.copy(alpha = 0.25f), CircleShape))
                        Spacer(Modifier.height(if (compact) 8.dp else 20.dp))
                        Image(
                            painterResource(Res.drawable.zyrix),
                            contentDescription = null,
                            modifier = Modifier.size(if (compact) 64.dp else 100.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Términos y condiciones",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium,
                            fontSize = if (compact) 26.sp else 32.sp,
                            lineHeight = if (compact) 30.sp else 36.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Última actualización: $LegalDate",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = muted,
                            textAlign = TextAlign.Center,
                        )
                    }

                    val scroll = rememberScrollState()
                    Box(
                        Modifier.padding(horizontal = 16.dp).weight(1f).fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp)).background(container),
                    ) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            LegalTermsParagraphs.forEach { paragraph ->
                                Text(paragraph, style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, lineHeight = 22.sp)
                            }
                            LegalLinks(contentColor = accent)
                        }
                        Canvas(Modifier.align(Alignment.CenterEnd).padding(vertical = 20.dp, horizontal = 6.dp).width(3.dp).fillMaxHeight()) {
                            if (scroll.maxValue > 0) {
                                val track = size.height
                                val viewport = scroll.viewportSize.toFloat()
                                val thumb = (track * viewport / (viewport + scroll.maxValue)).coerceIn(24.dp.toPx().coerceAtMost(track), track)
                                val top = (track - thumb) * scroll.value / scroll.maxValue
                                drawRoundRect(accent.copy(alpha = 0.12f), cornerRadius = CornerRadius(size.width), size = size)
                                drawRoundRect(accent.copy(alpha = 0.65f), topLeft = Offset(0f, top), size = Size(size.width, thumb), cornerRadius = CornerRadius(size.width))
                            }
                        }
                    }

                    Column(
                        Modifier.padding(top = 12.dp).fillMaxWidth()
                            .background(container, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .padding(horizontal = 20.dp, vertical = if (compact) 8.dp else 16.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .toggleable(value = accepted, enabled = !busy, role = Role.Checkbox, onValueChange = onAcceptedChange)
                                .heightIn(min = 48.dp).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Canvas(
                                Modifier.size(28.dp).border(2.dp, accent, CircleShape)
                                    .background(if (accepted) accent else Color.Transparent, CircleShape),
                            ) {
                                if (accepted) {
                                    val check = if (dark) Color(0xFF201A34) else Color.White
                                    drawLine(check, Offset(size.width * 0.25f, size.height * 0.5f), Offset(size.width * 0.43f, size.height * 0.68f), 2.dp.toPx(), StrokeCap.Round)
                                    drawLine(check, Offset(size.width * 0.43f, size.height * 0.68f), Offset(size.width * 0.76f, size.height * 0.32f), 2.dp.toPx(), StrokeCap.Round)
                                }
                            }
                            Text(
                                "He leído y acepto los términos y condiciones",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        error?.let {
                            Text(
                                it,
                                modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onContinue,
                            enabled = accepted && !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = RoundedCornerShape(28.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = muted, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(if (busy) "Procesando…" else "Continuar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(48.dp)
                        .semantics { contentDescription = "Cerrar sesión" }
                        .clickable(
                            enabled = !busy,
                            role = Role.Button,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSignOut,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(18.dp)) {
                        val color = if (busy) muted.copy(alpha = 0.45f) else muted
                        val inset = 2.dp.toPx()
                        drawLine(color, Offset(inset, inset), Offset(size.width - inset, size.height - inset), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(color, Offset(size.width - inset, inset), Offset(inset, size.height - inset), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
    }
}
