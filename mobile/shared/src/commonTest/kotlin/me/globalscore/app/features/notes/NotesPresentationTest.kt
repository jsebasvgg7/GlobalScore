package me.globalscore.app.features.notes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class NotesPresentationTest {
    private val notes = listOf(
        Note(id = "linux", title = "Scripts de Linux", content = "ln -sf ~/Aplicaciones", pinned = true, updatedAt = "2026-12-11T09:00:00-05:00"),
        Note(id = "theme", title = "TEMA", content = "Zentryx Setup", updatedAt = "2026-12-11T13:30:00Z"),
        Note(id = "eww", title = "Scripts eww", content = "cat ~/.config/eww/", updatedAt = "2026-12-11T15:00:00Z"),
    )

    @Test
    fun searchesTitleAndContentWithoutCaseOrSurroundingWhitespace() {
        assertEquals(setOf("linux", "eww"), visibleNotes(notes, "  sCrIpTs ", NoteOrder.Recent).map { it.id }.toSet())
        assertEquals(listOf("theme"), visibleNotes(notes, "SETUP", NoteOrder.Recent).map { it.id })
        assertEquals(emptyList(), visibleNotes(notes, "no existe", NoteOrder.Recent))
    }

    @Test
    fun ordersInstantsCorrectlyAcrossDifferentTimezoneOffsets() {
        assertEquals(listOf("eww", "linux", "theme"), visibleNotes(notes, "", NoteOrder.Recent).map { it.id })
        assertEquals(listOf("theme", "linux", "eww"), visibleNotes(notes, "", NoteOrder.Oldest).map { it.id })
    }

    @Test
    fun searchPreservesPinnedStateAndOriginalNoteMetadata() {
        val matching = visibleNotes(notes, "Aplicaciones", NoteOrder.Title)
        assertSame(notes.first(), matching.single())
    }

    @Test
    fun handlesInvalidDatesAndUntitledNotesWithoutLosingThem() {
        val untitled = Note(id = "untitled", updatedAt = "not-a-date")
        assertEquals("untitled", visibleNotes(notes + untitled, "", NoteOrder.Oldest).first().id)
        assertEquals("untitled", visibleNotes(notes + untitled, "", NoteOrder.Title).first().id)
    }

    @Test
    fun viewAndOrderPreferencesSurviveEncodingAndUnknownValuesUseDefaults() {
        for (grid in listOf(true, false)) {
            for (order in NoteOrder.entries) {
                val preference = NotesPreferences(grid, order)
                assertEquals(preference, NotesPreferences.decode(preference.encode()))
            }
        }
        assertEquals(NotesPreferences(), NotesPreferences.decode(null))
        assertEquals(NotesPreferences(), NotesPreferences.decode("broken:unsupported"))
    }
}
