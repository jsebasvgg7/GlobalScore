package me.globalscore.app.features.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import globalscore.shared.generated.resources.*
import me.globalscore.app.LocalDarkTheme
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteColorsSheet(color: String, busy: Boolean, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    val dark = LocalDarkTheme.current
    val chrome = notesChromePalette(dark)
    var selected by remember(color) { mutableStateOf(color) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = chrome.paper,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 8.dp).size(34.dp, 4.dp).background(chrome.accent.copy(alpha = 0.2f), CircleShape)) },
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(chrome.accent.copy(alpha = 0.08f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.note_palette), null, Modifier.size(25.dp), tint = chrome.accent)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Color de la nota", color = chrome.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Elige el color de esta tarjeta", color = chrome.muted, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(Res.drawable.note_cancel), "Cerrar colores", Modifier.size(19.dp), tint = chrome.muted)
                }
            }
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                noteColors.entries.toList().chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (key, label) ->
                            val paper = notePalette(key, dark)
                            val checked = selected == key
                            Surface(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                    .selectable(checked, enabled = !busy, role = Role.RadioButton) { selected = key },
                                color = paper.paper, shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(if (checked) 2.dp else 1.dp, if (checked) chrome.accent else paper.ink.copy(alpha = 0.07f)),
                                shadowElevation = if (checked) 3.dp else 1.dp,
                            ) {
                                Box(Modifier.fillMaxWidth().height(106.dp)) {
                                    Canvas(Modifier.fillMaxWidth().height(58.dp).padding(start = 14.dp, top = 17.dp, end = 24.dp)) {
                                        drawRoundRect(paper.ink.copy(alpha = 0.32f), Offset.Zero, Size(size.width * 0.7f, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
                                        drawRoundRect(paper.ink.copy(alpha = 0.16f), Offset(0f, 11.dp.toPx()), Size(size.width, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                                        drawRoundRect(paper.ink.copy(alpha = 0.16f), Offset(0f, 20.dp.toPx()), Size(size.width * 0.78f, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                                    }
                                    if (checked) {
                                        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(19.dp).background(paper.accent, CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(painterResource(Res.drawable.note_check), null, Modifier.size(12.dp), tint = Color.White)
                                        }
                                    }
                                    Text(label, color = paper.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 15.dp))
                                    Canvas(Modifier.align(Alignment.BottomEnd).size(14.dp)) {
                                        drawPath(Path().apply { moveTo(0f, size.height); lineTo(0f, 4.dp.toPx()); quadraticTo(0f, 0f, 4.dp.toPx(), 0f); lineTo(size.width, 0f); close() }, paper.ink.copy(alpha = 0.1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onApply(selected) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NotesViolet, contentColor = Color.White),
            ) { Text("Aplicar color", fontWeight = FontWeight.SemiBold) }
        }
    }
}
