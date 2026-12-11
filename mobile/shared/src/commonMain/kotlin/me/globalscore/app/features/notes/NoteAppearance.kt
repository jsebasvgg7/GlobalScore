package me.globalscore.app.features.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

internal val NotesViolet = Color(0xFF664AFF)
internal val noteColors = linkedMapOf(
    "purple" to "Morado", "green" to "Verde", "gold" to "Amarillo",
    "red" to "Rosa", "blue" to "Azul", "gray" to "Gris",
)

internal data class NotePalette(val paper: Color, val ink: Color, val muted: Color, val accent: Color)

internal fun notePalette(color: String, dark: Boolean): NotePalette {
    val paper = if (dark) when (color) {
        "gold" -> Color(0xFFECD79E)
        "blue" -> Color(0xFFB9C8E8)
        "green" -> Color(0xFFB5DAC5)
        "red" -> Color(0xFFE8B8C4)
        "gray" -> Color(0xFFC9C3D4)
        else -> Color(0xFFCDB9F2)
    } else when (color) {
        "gold" -> Color(0xFFFFF4CF)
        "blue" -> Color(0xFFE5E9FF)
        "green" -> Color(0xFFDFF6E6)
        "red" -> Color(0xFFFFE4E7)
        "gray" -> Color(0xFFECE8F1)
        else -> Color(0xFFF0E5FF)
    }
    val lightPaper = paper.luminance() > 0.5f
    return NotePalette(
        paper = paper,
        ink = if (lightPaper) Color(0xFF282331) else Color(0xFFF4EFF9),
        muted = if (lightPaper) if (dark) Color(0xFF514759) else Color(0xFF62586F) else Color(0xFFCEC3DB),
        accent = if (lightPaper) if (dark) Color(0xFF42239F) else Color(0xFF5938E8) else Color(0xFFB9A5FF),
    )
}

internal fun notesChromePalette(dark: Boolean): NotePalette = if (dark) {
    NotePalette(Color(0xFF211B2C), Color(0xFFF4EFF9), Color(0xFFCEC3DB), Color(0xFFB9A5FF))
} else {
    NotePalette(Color.White, Color(0xFF282331), Color(0xFF62586F), Color(0xFF5938E8))
}

internal fun noteDate(value: String, zone: TimeZone = TimeZone.currentSystemDefault(), fallback: Instant = Clock.System.now()): String {
    val date = (runCatching { Instant.parse(value) }.getOrNull() ?: fallback).toLocalDateTime(zone).date
    val month = listOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre")[date.month.ordinal]
    return "$month ${date.day}, ${date.year}"
}

internal fun normalizedNoteCategories(value: String): List<String> =
    value.split(',').map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
