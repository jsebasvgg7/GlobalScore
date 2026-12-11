package me.globalscore.app.features.logbook

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun LogbookTeamDialog(
    team: LogbookTeam?, avatar: String?, busy: Boolean, error: String?,
    onDismiss: () -> Unit, onSave: (String, String, String) -> Unit,
) {
    var name by rememberSaveable(team?.id) { mutableStateOf(team?.name.orEmpty()) }
    var game by rememberSaveable(team?.id) { mutableStateOf(team?.game ?: logbookGames.first()) }
    var formation by rememberSaveable(team?.id) { mutableStateOf(team?.formation ?: logbookFormations.first()) }
    val colors = MaterialTheme.colorScheme
    val valid = name.isNotBlank() && !busy
    fun save() { if (valid) onSave(name.trim(), game, formation) }
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = colors.surface, contentColor = colors.primary,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
            ) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 30.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).width(56.dp).height(4.dp).background(colors.primary.copy(alpha = 0.45f), CircleShape))
                    Spacer(Modifier.height(28.dp))
                    Text(if (team == null) "Nuevo equipo" else "Editar equipo", style = MaterialTheme.typography.titleLarge)
                    Text("Nombre, juego y formación", style = MaterialTheme.typography.bodyMedium, color = colors.primary.copy(alpha = 0.65f))
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(40.dp))
                        TextField(
                            value = name, onValueChange = { if (it.length <= 30) name = it },
                            modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                            placeholder = { Text("Nombre del equipo", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold) },
                            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, color = colors.primary),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { save() }),
                            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent, unfocusedIndicatorColor = colors.primary.copy(alpha = 0.45f)),
                        )
                        Text("${name.length}/30", Modifier.fillMaxWidth().padding(top = 3.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(16.dp))
                        LogbookCycleSelector("Videojuego", game, (logbookGames + game).distinct(), !busy) { game = it }
                        Spacer(Modifier.height(12.dp))
                        LogbookCycleSelector("Formación", formation, (logbookFormations + formation).distinct(), !busy) { formation = it }
                        error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                        Spacer(Modifier.height(28.dp))
                    }
                    Row(Modifier.padding(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.width(74.dp).heightIn(min = 44.dp), shape = CircleShape) {
                            Canvas(Modifier.size(20.dp).semantics { contentDescription = "Cerrar formulario" }) {
                                drawLine(colors.primary, Offset(3.dp.toPx(), 3.dp.toPx()), Offset(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
                                drawLine(colors.primary, Offset(size.width - 3.dp.toPx(), 3.dp.toPx()), Offset(3.dp.toPx(), size.height - 3.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
                            }
                        }
                        Button(onClick = ::save, enabled = valid, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = CircleShape) {
                            if (busy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                            Text(if (busy) "Guardando…" else if (team == null) "Crear equipo" else "Guardar cambios")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogbookCycleSelector(label: String, selected: String, options: List<String>, enabled: Boolean, onSelect: (String) -> Unit) {
    val index = options.indexOf(selected).coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = colors.primary)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onSelect(options[(index - 1 + options.size) % options.size]) }, enabled = enabled, modifier = Modifier.semantics { contentDescription = "$label anterior" }) {
                Text("«", color = colors.primary.copy(alpha = 0.65f), fontSize = 28.sp)
            }
            Text(selected, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = colors.primary.copy(alpha = 0.65f))
            IconButton(onClick = { onSelect(options[(index + 1) % options.size]) }, enabled = enabled, modifier = Modifier.semantics { contentDescription = "$label siguiente" }) {
                Text("»", color = colors.primary.copy(alpha = 0.65f), fontSize = 28.sp)
            }
        }
    }
}

@Composable
internal fun LogbookTeamPicker(
    teams: List<LogbookTeam>, selectedId: String?, onDismiss: () -> Unit,
    onSelect: (LogbookTeam) -> Unit, onAdd: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(24.dp).widthIn(max = 480.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = colors.surface) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mis equipos", Modifier.weight(1f), color = colors.primary, style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss, modifier = Modifier.semantics { contentDescription = "Cerrar selector" }) { Text("×", color = colors.primary, fontSize = 26.sp) }
                }
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    teams.forEach { team ->
                        Surface(
                            Modifier.fillMaxWidth().clickable(role = Role.Button) { onSelect(team) },
                            shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, if (team.id == selectedId) colors.primary else colors.outline),
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LogbookGlyph(LogbookSymbol.Pitch, Modifier.size(24.dp))
                                Column {
                                    Text(team.name, color = colors.primary, fontWeight = FontWeight.Bold)
                                    Text("${team.formation} · ${team.game}", color = colors.primary.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("+ Crear equipo") }
            }
        }
    }
}
