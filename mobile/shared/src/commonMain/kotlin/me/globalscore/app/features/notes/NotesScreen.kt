package me.globalscore.app.features.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import me.globalscore.app.ui.RefreshNotice

@Composable
internal fun NotesScreen(
    modifier: Modifier,
    database: SupabaseClient,
    userId: String,
    authId: String,
    bottomPadding: Dp,
    onBack: () -> Unit,
) {
    key(userId, authId) {
        val scope = rememberCoroutineScope()
        var repository by remember { mutableStateOf<NotesRepository?>(null) }
        var notes by remember { mutableStateOf(emptyList<Note>()) }
        var draft by remember { mutableStateOf<Note?>(null) }
        var baseline by remember { mutableStateOf<Note?>(null) }
        var editMode by remember { mutableStateOf(false) }
        var discardChanges by remember { mutableStateOf(false) }
        var query by rememberSaveable { mutableStateOf("") }
        var searching by rememberSaveable { mutableStateOf(false) }
        var storedPreferences by rememberNotesPreferences(authId)
        val preferences = NotesPreferences.decode(storedPreferences)
        val keyboard = LocalSoftwareKeyboardController.current
        var busy by remember { mutableStateOf(true) }
        var error by remember { mutableStateOf<String?>(null) }
        var retry by remember { mutableIntStateOf(0) }
        var deletion by remember { mutableStateOf<Note?>(null) }

        LaunchedEffect(retry) {
            busy = true
            error = null
            try {
                val source = repository ?: NotesRepository(database, userId, createNotesCipher(authId))
                notes = source.list()
                repository = source
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "No se pudieron cargar tus notas."
            } finally {
                busy = false
            }
        }

        fun write(message: String, action: suspend (NotesRepository) -> Unit) {
            val source = repository ?: return
            if (busy) return
            busy = true
            error = null
            scope.launch {
                try {
                    action(source)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = if (failure is NotesCategoriesUnavailable) "Para guardar categorías hace falta aplicar la migración de Notas en Supabase." else message
                } finally {
                    busy = false
                }
            }
        }

        fun cancelEditing() {
            if (draft != (baseline ?: Note())) discardChanges = true
            else { draft = baseline; editMode = false; keyboard?.hide() }
        }
        val back: () -> Unit = {
            if (!busy || draft == null) {
                if (draft == null && searching) {
                    searching = false
                    query = ""
                    keyboard?.hide()
                } else if (draft == null) onBack()
                else if (editMode) cancelEditing()
                else { draft = null; baseline = null; error = null }
            }
        }
        me.globalscore.app.NativeBackHandler(onBack = back)
        Column(modifier.fillMaxWidth()) {
            val editing = draft
            if (editing == null) {
                error?.let { RefreshNotice(it, busy) { retry++ } }
                NotesHome(
                    notes = notes, busy = busy, canCreate = repository != null && !busy,
                    query = query, searching = searching, preferences = preferences, bottomPadding = bottomPadding,
                    onQuery = { query = it },
                    onSearch = { searching = it; if (!it) query = "" },
                    onPreferences = { storedPreferences = it.encode() },
                    onBack = back,
                    onOpen = { error = null; keyboard?.hide(); draft = it; baseline = it; editMode = false },
                    onEdit = { error = null; draft = it; baseline = it; editMode = true },
                    onCreate = { error = null; draft = Note(); baseline = null; editMode = true },
                    onPin = { note ->
                        write("No se pudo cambiar la nota fijada. Inténtalo de nuevo.") { source ->
                            val saved = source.setPinned(note)
                            notes = notes.map { if (it.id == saved.id) saved else it }
                        }
                    },
                    onDelete = { deletion = it },
                )
            } else {
                NoteDetail(
                    note = editing, editing = editMode, busy = busy, error = error, bottomPadding = bottomPadding,
                    onChange = { draft = it }, onBack = back,
                    onEdit = { baseline = editing; editMode = true; error = null },
                    onCancel = { if (!busy) cancelEditing() },
                    onSave = {
                        write("No se pudo guardar la nota. Inténtalo de nuevo.") { source ->
                            val saved = source.save(editing)
                            notes = notes.filterNot { it.id == saved.id } + saved
                            draft = saved
                            baseline = saved
                            editMode = false
                            keyboard?.hide()
                        }
                    },
                    onColor = { color ->
                        if (editMode) draft = editing.copy(color = color)
                        else write("No se pudo cambiar el color. Inténtalo de nuevo.") { source ->
                            val saved = source.setColor(editing, color)
                            notes = notes.map { if (it.id == saved.id) saved else it }
                            draft = saved
                            baseline = saved
                        }
                    },
                    onPin = {
                        write("No se pudo cambiar la nota fijada. Inténtalo de nuevo.") { source ->
                            val saved = source.setPinned(editing)
                            notes = notes.map { if (it.id == saved.id) saved else it }
                            draft = saved
                            baseline = saved
                        }
                    },
                    onDelete = { deletion = editing },
                )
            }
        }
        if (discardChanges) {
            AlertDialog(
                onDismissRequest = { discardChanges = false }, title = { Text("¿Descartar los cambios?") },
                text = { Text("Los cambios que no hayas guardado se perderán.") },
                confirmButton = {
                    TextButton(onClick = { discardChanges = false; draft = baseline; editMode = false; error = null; keyboard?.hide() }) { Text("Descartar") }
                },
                dismissButton = { TextButton(onClick = { discardChanges = false }) { Text("Seguir editando") } },
            )
        }
        if (deletion != null) {
            AlertDialog(
                onDismissRequest = { deletion = null },
                title = { Text("Eliminar nota") },
                text = { Text("La nota se quitará de GlobalScore en todos tus dispositivos.") },
                confirmButton = {
                    TextButton(onClick = {
                        val id = deletion?.id ?: return@TextButton
                        deletion = null
                        write("No se pudo eliminar la nota. Inténtalo de nuevo.") { source ->
                            source.delete(id)
                            notes = notes.filterNot { it.id == id }
                            if (draft?.id == id) { draft = null; baseline = null; editMode = false }
                        }
                    }) { Text("Eliminar") }
                },
                dismissButton = {
                    TextButton(onClick = { deletion = null }) { Text("Cancelar") }
                },
            )
        }
    }
}
