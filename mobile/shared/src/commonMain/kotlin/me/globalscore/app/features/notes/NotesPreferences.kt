package me.globalscore.app.features.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import kotlin.time.Instant

internal enum class NoteOrder(val label: String) {
    Recent("Más recientes"), Oldest("Más antiguas"), Title("Título"),
}

internal data class NotesPreferences(val grid: Boolean = true, val order: NoteOrder = NoteOrder.Recent) {
    fun encode(): String = "${if (grid) "grid" else "list"}:${order.name}"

    companion object {
        fun decode(value: String?): NotesPreferences {
            val parts = value?.split(':').orEmpty()
            return NotesPreferences(
                grid = parts.firstOrNull() != "list",
                order = NoteOrder.entries.firstOrNull { it.name == parts.getOrNull(1) } ?: NoteOrder.Recent,
            )
        }
    }
}

@Composable
internal expect fun rememberNotesPreferences(authId: String): MutableState<String?>

internal fun visibleNotes(notes: List<Note>, query: String, order: NoteOrder): List<Note> {
    val search = query.trim()
    val matching = notes.filter {
        it.title.contains(search, ignoreCase = true) || it.content.contains(search, ignoreCase = true) ||
            it.categories.any { category -> category.contains(search, ignoreCase = true) }
    }
    val byDate = compareBy<Note> { runCatching { Instant.parse(it.updatedAt) }.getOrDefault(Instant.fromEpochMilliseconds(0)) }
    val comparator = when (order) {
        NoteOrder.Recent -> byDate.reversed()
        NoteOrder.Oldest -> byDate
        NoteOrder.Title -> compareBy { it.title.lowercase() }
    }
    return matching.sortedWith(comparator.thenBy { it.id.orEmpty() })
}
