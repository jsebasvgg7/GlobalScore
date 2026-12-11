package me.globalscore.app.features.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.shared.generated.resources.*
import me.globalscore.app.ui.RefreshNoticeHost
import me.globalscore.app.LocalDarkTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun NoteDetail(
    note: Note, editing: Boolean, busy: Boolean, error: String?, bottomPadding: Dp,
    onChange: (Note) -> Unit, onBack: () -> Unit, onEdit: () -> Unit,
    onSave: () -> Unit, onCancel: () -> Unit, onColor: (String) -> Unit,
    onPin: () -> Unit, onDelete: () -> Unit,
) {
    val dark = LocalDarkTheme.current
    val palette = notesChromePalette(dark)
    var showColors by remember { mutableStateOf(false) }
    val fieldColor = if (dark) Color(0xFFF4EFF9) else Color(0xFF282331)
    val dateColor = if (dark) palette.muted else Color(0xFF80654E)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                NoteCircleAction(Res.drawable.logbook_back, "Volver", palette.accent, !busy, onBack, compact = true)
                if (editing) {
                    Spacer(Modifier.weight(1f))
                    Surface(shape = CircleShape, color = palette.accent.copy(alpha = 0.07f)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.size(5.dp).background(palette.accent, CircleShape))
                            Text("Editando", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            RefreshNoticeHost()
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = palette.accent)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(top = 18.dp, bottom = bottomPadding + 100.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
                }
                Text(noteDate(note.updatedAt), color = dateColor, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                if (editing && note.readable) {
                    BasicTextField(
                        value = note.title, onValueChange = { onChange(note.copy(title = it)) }, enabled = !busy,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(color = fieldColor, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = 26.sp, lineHeight = 32.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Título de la nota" },
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                if (note.title.isEmpty()) Text("Dale un título", color = palette.muted.copy(alpha = 0.7f), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp), textAlign = TextAlign.Center)
                                inner()
                            }
                        },
                    )
                } else {
                    Text(note.title.ifBlank { "Sin título" }, color = fieldColor, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(18.dp))
                if (editing && note.readable) {
                    NoteCategoryEditor(note.categories, !busy, onChange = { onChange(note.copy(categories = it)) })
                } else if (note.categories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth(),
                    ) {
                        note.categories.forEach { category ->
                            Surface(
                                shape = CircleShape, color = if (dark) Color(0xFF2A2434) else Color.White,
                                shadowElevation = 1.dp,
                            ) {
                                Text(category, color = palette.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
                if (editing) {
                    Spacer(Modifier.height(22.dp))
                    HorizontalDivider(color = palette.accent.copy(alpha = 0.13f))
                    Spacer(Modifier.height(22.dp))
                } else Spacer(Modifier.height(28.dp))
                if (editing && note.readable) {
                    BasicTextField(
                        value = note.content, onValueChange = { onChange(note.copy(content = it)) }, enabled = !busy,
                        minLines = 12,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = fieldColor, fontSize = 16.sp, lineHeight = 26.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Contenido de la nota" },
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth()) {
                                if (note.content.isEmpty()) Text("Escribe tu nota…", color = palette.muted, style = MaterialTheme.typography.bodyLarge)
                                inner()
                            }
                        },
                    )
                } else {
                    SelectionContainer {
                        Text(
                            if (!note.readable) "Esta nota no se puede descifrar en este dispositivo." else note.content.ifBlank { "Esta nota no tiene contenido." },
                            color = if (note.readable) fieldColor else palette.muted,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 26.sp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPadding + 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editing) {
                NoteCircleAction(Res.drawable.note_cancel, "Cancelar edición", palette.accent, !busy, onCancel)
                NoteCircleAction(Res.drawable.note_palette, "Cambiar color", palette.accent, !busy && note.readable, onClick = { showColors = true })
                NoteCircleAction(Res.drawable.note_check, "Guardar nota", palette.accent, !busy && note.readable && (note.title.isNotBlank() || note.content.isNotBlank()), onSave, selected = note.title.isNotBlank() || note.content.isNotBlank())
            } else {
                NoteCircleAction(Res.drawable.profile_pencil, "Editar nota", palette.accent, !busy && note.readable, onEdit)
                NoteCircleAction(Res.drawable.note_palette, "Cambiar color", palette.accent, !busy && note.readable, onClick = { showColors = true })
                NoteCircleAction(Res.drawable.note_pin, if (note.pinned) "Desfijar nota" else "Fijar nota", palette.accent, !busy && note.readable, onPin, selected = note.pinned)
                NoteCircleAction(Res.drawable.logbook_trash, "Eliminar nota", if (dark) Color(0xFFFF9DA8) else Color(0xFFC34458), !busy && note.id != null, onDelete)
            }
        }
    }
    if (showColors) {
        NoteColorsSheet(note.color, busy, onDismiss = { showColors = false }) { color ->
            showColors = false
            onColor(color)
        }
    }
}

@Composable
private fun NoteCircleAction(icon: DrawableResource, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit, selected: Boolean = false, compact: Boolean = false) {
    NoteGlassButton(label, tint, enabled, selected, onClick, compact) {
        Icon(painterResource(icon), null, Modifier.size(if (compact) 22.dp else 24.dp), tint = tint.copy(alpha = if (enabled) 1f else 0.35f))
    }
}
