package me.globalscore.app.features.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import globalscore.shared.generated.resources.*
import me.globalscore.app.LocalDarkTheme
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotesSettings(preferences: NotesPreferences, onChange: (NotesPreferences) -> Unit, onDismiss: () -> Unit) {
    val dark = LocalDarkTheme.current
    val palette = notesChromePalette(dark)
    val surface = if (dark) Color(0xFF211B2C) else Color.White
    val soft = if (dark) Color(0xFF2B2438) else Color(0xFFF8F5FE)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 8.dp).size(34.dp, 4.dp).background(palette.accent.copy(alpha = 0.2f), CircleShape))
        },
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(soft, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.huge_settings_01), null, Modifier.size(24.dp), tint = palette.accent)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Ajustes de notas", color = palette.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Organiza tu espacio", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(Res.drawable.note_cancel), "Cerrar ajustes", Modifier.size(19.dp), tint = palette.muted)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Vista", color = palette.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (grid in listOf(true, false)) {
                    val selected = preferences.grid == grid
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .selectable(selected, role = Role.RadioButton) { onChange(preferences.copy(grid = grid)) },
                        shape = RoundedCornerShape(16.dp), color = if (selected) soft else surface,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, palette.accent.copy(alpha = if (selected) 0.65f else 0.13f)),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                                val gap = 6.dp.toPx()
                                val width = if (grid) (size.width - gap) / 2 else size.width
                                val height = (size.height - gap) / 2
                                val tones = listOf("purple", "gold", "green", "blue").map { notePalette(it, dark).paper }
                                repeat(if (grid) 4 else 2) { index ->
                                    val x = if (grid) (index % 2) * (width + gap) else 0f
                                    val y = (if (grid) index / 2 else index) * (height + gap)
                                    drawRoundRect(tones[index], Offset(x, y), Size(width, height), CornerRadius(4.dp.toPx()))
                                    drawRoundRect(palette.accent.copy(alpha = 0.3f), Offset(x + 7.dp.toPx(), y + 7.dp.toPx()), Size(width * 0.48f, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (grid) "Cuadrícula" else "Lista", Modifier.weight(1f), color = palette.ink, style = MaterialTheme.typography.labelLarge)
                                NotesSelection(selected, palette.accent)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Ordenar por", color = palette.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = soft) {
                Column {
                    NoteOrder.entries.forEachIndexed { index, order ->
                        val selected = preferences.order == order
                        Row(
                            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) { onChange(preferences.copy(order = order)) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(36.dp).background(if (selected) palette.accent.copy(alpha = 0.1f) else surface, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Icon(painterResource(Res.drawable.logbook_sort), null, Modifier.size(18.dp), tint = palette.accent)
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(order.label, color = palette.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                Text(when (order) {
                                    NoteOrder.Recent -> "Últimas ediciones primero"
                                    NoteOrder.Oldest -> "Las primeras notas arriba"
                                    NoteOrder.Title -> "De la A a la Z"
                                }, color = palette.muted, style = MaterialTheme.typography.labelSmall)
                            }
                            NotesSelection(selected, palette.accent)
                        }
                        if (index < NoteOrder.entries.lastIndex) HorizontalDivider(Modifier.padding(start = 62.dp, end = 14.dp), color = palette.accent.copy(alpha = 0.08f))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = NotesViolet, contentColor = Color.White),
            ) { Text("Listo", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun NotesSelection(selected: Boolean, accent: Color) {
    Box(
        Modifier.size(20.dp).background(if (selected) accent else Color.Transparent, CircleShape)
            .border(1.dp, accent.copy(alpha = if (selected) 1f else 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(painterResource(Res.drawable.note_check), null, Modifier.size(13.dp), tint = Color.White)
    }
}
