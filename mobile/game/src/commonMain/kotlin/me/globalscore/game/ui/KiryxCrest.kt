package me.globalscore.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import globalscore.game.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun KiryxCrest(primary: Int, secondary: Int, label: String?, modifier: Modifier = Modifier, outlineWidth: Dp = 0.dp, eyeOutlineWidth: Dp = .7.dp, outlineColor: Color = Color.White) {
    val body = painterResource(Res.drawable.kopa_crest_body)
    val eyes = painterResource(Res.drawable.kopa_crest_eyes)
    val edge = painterResource(Res.drawable.kopa_crest_edge)
    val first = Color(primary)
    val second = Color(secondary)
    Canvas(modifier.semantics { if (label != null) contentDescription = label }) {
        val outline = outlineWidth.toPx().coerceIn(0f, size.minDimension / 4f)
        inset(outline) {
            if (outline > 0f) {
                repeat(24) { step ->
                    val angle = step * 2 * PI / 24
                    translate((cos(angle) * outline).toFloat(), (sin(angle) * outline).toFloat()) {
                        with(body) { draw(size = size, colorFilter = ColorFilter.tint(outlineColor)) }
                    }
                }
            } else {
                with(edge) { draw(size = size, colorFilter = ColorFilter.tint(Color(0xFFD4C9E7))) }
            }
            with(body) { draw(size = size, colorFilter = ColorFilter.tint(first)) }
            clipRect(left = size.width / 2) { with(body) { draw(size = size, colorFilter = ColorFilter.tint(second)) } }
            val eyeOutline = eyeOutlineWidth.toPx().coerceAtLeast(0f)
            repeat(if (eyeOutline > 0f) 16 else 0) { step ->
                val angle = step * 2 * PI / 16
                translate((cos(angle) * eyeOutline).toFloat(), (sin(angle) * eyeOutline).toFloat()) {
                    with(eyes) { draw(size = size, colorFilter = ColorFilter.tint(Color.White)) }
                }
            }
            with(eyes) { draw(size = size, colorFilter = ColorFilter.tint(Color.Black)) }
        }
    }
}
