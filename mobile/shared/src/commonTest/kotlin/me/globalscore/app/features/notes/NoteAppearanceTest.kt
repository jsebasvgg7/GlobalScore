package me.globalscore.app.features.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlinx.datetime.TimeZone
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue
import kotlin.time.Instant

class NoteAppearanceTest {
    @Test
    fun dateUsesTheRequestedSpanishMonthDayYearFormatInTheDeviceTimezone() {
        assertEquals("Diciembre 10, 2026", noteDate("2026-12-11T02:30:00Z", TimeZone.of("America/Bogota")))
        assertEquals("Enero 1, 2027", noteDate("2027-01-01T12:00:00Z", TimeZone.UTC))
        assertEquals("Diciembre 31, 2026", noteDate("", TimeZone.UTC, Instant.parse("2026-12-31T12:00:00Z")))
    }

    @Test
    fun allNoteColorsKeepReadableTextAndAccentsInBothThemes() {
        fun contrast(a: Color, b: Color): Float {
            val first = a.luminance()
            val second = b.luminance()
            return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
        }
        for (dark in listOf(false, true)) {
            for (color in noteColors.keys + "unknown") {
                val palette = notePalette(color, dark)
                for (foreground in listOf(palette.ink, palette.muted, palette.accent)) {
                    assertTrue(contrast(palette.paper, foreground) >= 4.5f, "$color / dark=$dark has insufficient contrast")
                }
            }
            val chrome = notesChromePalette(dark)
            for (foreground in listOf(chrome.ink, chrome.muted, chrome.accent)) {
                assertTrue(contrast(chrome.paper, foreground) >= 4.5f, "Panel contrast is insufficient for dark=$dark")
            }
        }
    }

    @Test
    fun categoriesPreserveUnicodeAndLegacyNotesRemainReadable() {
        val categories = listOf("Diseño", "Trabajo", "Personal")
        assertEquals(categories, decodeNoteCategories(Json.encodeToString(categories)))
        assertEquals(emptyList(), decodeNoteCategories(""))
        assertFails { decodeNoteCategories("invalid payload") }
    }

    @Test
    fun categoryEditingRemovesEmptyLabelsAndCaseInsensitiveDuplicates() {
        assertEquals(listOf("Diseño", "trabajo"), normalizedNoteCategories(" Diseño, trabajo, DISEÑO, , Trabajo,"))
        val note = Note(id = "1", title = "Pendientes", categories = listOf("Proyecto"))
        assertEquals(listOf(note), visibleNotes(listOf(note), "proyecto", NoteOrder.Recent))
    }
}
