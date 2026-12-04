package me.globalscore.app.features.plus

import me.globalscore.app.ui.RefreshNoticeHost

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val PlusViolet = Color(0xFF664AF8)

/** Decorative, original verification mark shared by the entry button and the plans page. */
@Composable
internal fun PlusSeal(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary,
                      checkColor: Color = MaterialTheme.colorScheme.surface) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val side = size.minDimension
        val center = Offset(size.width / 2, size.height / 2)
        val seal = Path().apply {
            repeat(24) { index ->
                val angle = -PI / 2 + index * PI / 12
                val radius = side * if (index % 2 == 0) 0.5f else 0.40f
                val x = center.x + cos(angle).toFloat() * radius
                val y = center.y + sin(angle).toFloat() * radius
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(seal, color)
        val check = Path().apply {
            moveTo(center.x - side * 0.20f, center.y)
            lineTo(center.x - side * 0.055f, center.y + side * 0.14f)
            lineTo(center.x + side * 0.22f, center.y - side * 0.15f)
        }
        drawPath(check, checkColor, style = Stroke(side * 0.075f, cap = StrokeCap.Round))
    }
}

@Composable
internal fun PlusAction(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(44.dp).semantics { contentDescription = "Ver planes de GlobalScore Plus" },
            shape = CircleShape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.24f)),
            shadowElevation = 3.dp,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PlusSeal(Modifier.size(26.dp))
            }
        }
        // The badge belongs to the button visually; it is not a second accessibility target.
        Text(
            "plus",
            Modifier.align(Alignment.TopEnd).background(PlusViolet, RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp, vertical = 1.dp).clearAndSetSemantics { },
            color = Color.White, fontSize = 8.sp, lineHeight = 9.sp,
            letterSpacing = 0.sp, fontWeight = FontWeight.Normal,
        )
    }
}

private enum class PlusPlan(val title: String, val amount: String, val period: String) {
    Monthly("Mensual", "4.99", "/mes"),
    Annual("Anual", "49.99", "/año"),
}

private val PlusLime = Color(0xFFD9FF78)
private val PlansBackground = Brush.verticalGradient(listOf(Color(0xFF3D22DD), Color(0xFF704AFF)))
private val DarkPlansBackground = Brush.verticalGradient(listOf(Color(0xFF151024), Color(0xFF2A1C48)))

internal fun plusBackgroundColor(dark: Boolean): Color = if (dark) Color(0xFF151024) else Color(0xFF3D22DD)

/** Visual preview only; selecting a plan does not activate a subscription. */
@Composable
internal fun PlusScreen(modifier: Modifier = Modifier, dark: Boolean, bottomPadding: androidx.compose.ui.unit.Dp, onClose: () -> Unit) {
    var selectedName by rememberSaveable { mutableStateOf(PlusPlan.Monthly.name) }
    val selected = PlusPlan.valueOf(selectedName)
    val controlBackground = if (dark) Color(0xFF292039) else Color.White
    val controlForeground = if (dark) Color(0xFFCEBFFF) else PlusViolet
    val density = LocalDensity.current
    val notchWidth = with(density) { 128.dp.toPx() * fontScale }
    val notchDepth = with(density) { 36.dp.toPx() * fontScale }
    val cardRadius = with(density) { 31.dp.toPx() }
    val notchRadius = with(density) { 16.dp.toPx() }
    val cardShape = remember(notchWidth, notchDepth, cardRadius, notchRadius) {
        GenericShape { size, _ ->
            val radius = cardRadius.coerceAtMost(size.width / 5)
            val shoulder = (size.width - notchWidth).coerceAtLeast(size.width * 0.35f)
            val curve = notchRadius.coerceAtMost(notchDepth / 2)
            moveTo(radius, 0f)
            lineTo(shoulder - curve, 0f)
            quadraticTo(shoulder, 0f, shoulder, curve)
            lineTo(shoulder, notchDepth - curve)
            quadraticTo(shoulder, notchDepth, shoulder + curve, notchDepth)
            lineTo(size.width - radius, notchDepth)
            quadraticTo(size.width, notchDepth, size.width, notchDepth + radius)
            lineTo(size.width, size.height - radius)
            quadraticTo(size.width, size.height, size.width - radius, size.height)
            lineTo(radius, size.height)
            quadraticTo(0f, size.height, 0f, size.height - radius)
            lineTo(0f, radius)
            quadraticTo(0f, 0f, radius, 0f)
            close()
        }
    }
    Column(
        modifier.fillMaxSize().background(if (dark) DarkPlansBackground else PlansBackground).verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = bottomPadding + 20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Surface(onClick = onClose, shape = CircleShape, color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver" }) {
                Canvas(Modifier.padding(14.dp)) {
                    val arrow = Path().apply {
                        moveTo(size.width * 0.45f, size.height * 0.15f)
                        lineTo(size.width * 0.10f, size.height * 0.50f)
                        lineTo(size.width * 0.45f, size.height * 0.85f)
                        moveTo(size.width * 0.10f, size.height * 0.50f)
                        lineTo(size.width * 0.95f, size.height * 0.50f)
                    }
                    drawPath(arrow, Color.White, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Row(Modifier.clip(RoundedCornerShape(28.dp)).background(controlBackground).selectableGroup().padding(4.dp)) {
                PlusPlan.entries.forEach { plan ->
                    Box(
                        Modifier.clip(RoundedCornerShape(24.dp))
                            .background(if (selected == plan) Color(0xFF704AFF) else Color.Transparent)
                            .selectable(selected = selected == plan, role = Role.Tab, onClick = { selectedName = plan.name })
                            .heightIn(min = 40.dp).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(plan.title, color = if (selected == plan) Color.White else controlForeground, fontSize = 14.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("GlobalScore", color = Color.White, fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("plus", Modifier.offset(y = 3.dp).background(controlBackground, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                color = controlForeground, fontSize = 12.sp, lineHeight = 15.sp)
        }
        RefreshNoticeHost()
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(), shape = cardShape,
            color = Color.White.copy(alpha = if (dark) 0.04f else 0.10f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = if (dark) 0.30f else 0.9f)),
        ) {
            Column(Modifier.fillMaxWidth().heightIn(min = 460.dp).padding(18.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp * density.fontScale), verticalAlignment = Alignment.CenterVertically) {
                    Text("Precio", color = Color.White, fontSize = 20.sp)
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$" + selected.amount, color = Color.White, fontSize = 42.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold)
                    Text(selected.period, Modifier.padding(bottom = 5.dp), color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                }
                if (selected == PlusPlan.Annual) {
                    Text("Equivale a US$4.17 al mes · Ahorra 16.5%", color = PlusLime, fontSize = 12.sp, lineHeight = 17.sp,
                        modifier = Modifier.padding(top = 5.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text("Predice hasta el inicio y sigue cada jornada con análisis y probabilidades. Dale tu estilo a tu nombre y perfil con GlobalScore Plus.",
                    color = Color.White, fontSize = 14.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(25.dp))
                Canvas(Modifier.fillMaxWidth().height(1.dp)) {
                    drawLine(Color.White.copy(alpha = 0.5f), Offset.Zero, Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
                }
                Spacer(Modifier.height(25.dp))
                PlusBenefit("Predice hasta el inicio · Gratis cierra 30 minutos antes")
                Spacer(Modifier.height(18.dp))
                PlusBenefit("Desbloqueo total de pronósticos de los partidos")
                Spacer(Modifier.height(18.dp))
                PlusBenefit("Nombre personalizado y borde exclusivo de perfil")
                Spacer(Modifier.height(40.dp))
                Text("Precios previstos en US$. Suscripciones disponibles próximamente.",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(25.dp))
                Button(onClick = onClose, modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 44.dp),
                    shape = RoundedCornerShape(25.dp), colors = ButtonDefaults.buttonColors(containerColor = controlBackground, contentColor = controlForeground)) {
                    Text("Volver", fontSize = 14.sp)
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("Próximamente", color = Color.White, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.size(7.dp).background(PlusLime, CircleShape))
        }
        }
    }
}

@Composable
private fun PlusBenefit(text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.padding(top = 2.dp).size(16.dp).clearAndSetSemantics { }) {
            drawCircle(PlusLime)
            val check = Path().apply {
                moveTo(size.width * 0.25f, size.height * 0.50f)
                lineTo(size.width * 0.43f, size.height * 0.68f)
                lineTo(size.width * 0.76f, size.height * 0.30f)
            }
            drawPath(check, PlusViolet, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round))
        }
        Text(text, Modifier.weight(1f), color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
