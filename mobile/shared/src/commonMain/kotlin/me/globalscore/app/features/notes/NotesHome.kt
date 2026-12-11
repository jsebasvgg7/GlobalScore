package me.globalscore.app.features.notes

import globalscore.shared.generated.resources.huge_settings_01
import globalscore.shared.generated.resources.note_pin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.globalscore.app.LocalDarkTheme
import me.globalscore.app.ui.EmptyContent
import me.globalscore.app.ui.RefreshNoticeHost
import kotlin.time.Clock
import kotlin.time.Instant

private enum class NotesIcon { Back, Search, Settings, Close, More, Pin, Plus }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotesHome(
    notes: List<Note>,
    busy: Boolean,
    canCreate: Boolean,
    query: String,
    searching: Boolean,
    preferences: NotesPreferences,
    bottomPadding: Dp,
    onQuery: (String) -> Unit,
    onSearch: (Boolean) -> Unit,
    onPreferences: (NotesPreferences) -> Unit,
    onBack: () -> Unit,
    onOpen: (Note) -> Unit,
    onCreate: () -> Unit,
    onPin: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onEdit: (Note) -> Unit = onOpen,
) {
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val dark = LocalDarkTheme.current
    val accent = if (dark) Color(0xFFB9A5FF) else NotesViolet
    val visible = remember(notes, query, preferences.order) { visibleNotes(notes, query, preferences.order) }
    val (pinned, others) = visible.partition { it.pinned }
    Column(Modifier.fillMaxSize()) {
        NotesHeader(query, searching, accent, onQuery, onSearch, onBack, { settingsOpen = true })
        RefreshNoticeHost()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (busy && notes.isEmpty()) {
                NotesSkeleton(preferences.grid, bottomPadding)
            } else if (visible.isEmpty() && !busy) {
                EmptyContent(
                    if (searching && query.isNotBlank()) "No hay notas que coincidan con la búsqueda" else "No hay notas para mostrar",
                    Modifier.fillMaxSize().padding(bottom = bottomPadding + if (searching) 0.dp else 88.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (preferences.grid) 2 else 1),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 16.dp, bottom = bottomPadding + if (searching) 20.dp else 100.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (searching) {
                        item(key = "results", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                if (visible.size == 1) "1 resultado" else "${visible.size} resultados",
                                color = if (dark) Color(0xFFBFB6D1) else Color(0xFF776D8C),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                    } else {
                        if (pinned.isNotEmpty()) {
                            item(key = "pinned-heading", span = { GridItemSpan(maxLineSpan) }) {
                                NotesSection("Fijadas", pinned.size, accent, pinned = true)
                            }
                            item(key = "pinned-stack", span = { GridItemSpan(maxLineSpan) }) {
                                PinnedNotes(pinned, busy, accent, onOpen, onPin, onDelete, onEdit)
                            }
                        }
                        if (others.isNotEmpty()) {
                            item(key = "all-heading", span = { GridItemSpan(maxLineSpan) }) {
                                NotesSection("Todas las notas", others.size, accent)
                            }
                        }
                    }
                    items(if (searching) visible else others, key = { requireNotNull(it.id) }) { note ->
                        PaperNote(
                            note, Modifier.fillMaxWidth(), enabled = !busy, query = query.takeIf { searching }.orEmpty(),
                            onOpen = { onOpen(note) }, onPin = { onPin(note) }, onDelete = { onDelete(note) }, onEdit = { onEdit(note) },
                        )
                    }
                }
            }
            if (!searching) {
                FloatingActionButton(
                    onClick = { if (canCreate) onCreate() },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = bottomPadding + 20.dp).size(56.dp).semantics { contentDescription = "Nueva nota" },
                    shape = CircleShape,
                    containerColor = if (canCreate) NotesViolet else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (canCreate) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    NotesGlyph(NotesIcon.Plus, Modifier.size(24.dp), if (canCreate) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (settingsOpen) {
        NotesSettings(preferences, onPreferences, onDismiss = { settingsOpen = false })
    }
}

@Composable
private fun NotesHeader(
    query: String, searching: Boolean, accent: Color,
    onQuery: (String) -> Unit, onSearch: (Boolean) -> Unit,
    onBack: () -> Unit, onSettings: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (searching) {
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                placeholder = { Text("Buscar en notas…", fontSize = 14.sp) },
                leadingIcon = { NotesGlyph(NotesIcon.Search, Modifier.size(21.dp), accent) },
                trailingIcon = {
                    IconButton(onClick = { keyboard?.hide(); onSearch(false) }, modifier = Modifier.semantics { contentDescription = "Cerrar búsqueda" }) {
                        NotesGlyph(NotesIcon.Close, Modifier.size(20.dp), accent)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = if (LocalDarkTheme.current) Color(0xFFF3EDF8) else Color(0xFF282331)),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent, unfocusedBorderColor = accent.copy(alpha = 0.35f),
                    focusedContainerColor = accent.copy(alpha = 0.035f), unfocusedContainerColor = accent.copy(alpha = 0.035f),
                    cursorColor = accent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
        } else {
            NotesHeaderButton(NotesIcon.Back, "Volver", accent, onBack)
            Text(
                "Mis notas", Modifier.weight(1f).padding(start = 10.dp, end = 4.dp), color = accent,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
            NotesHeaderButton(NotesIcon.Search, "Buscar en notas", accent) { onSearch(true) }
            Spacer(Modifier.width(6.dp))
            NotesHeaderButton(NotesIcon.Settings, "Ajustes de notas", accent, onSettings)
        }
    }
}

@Composable
private fun NotesHeaderButton(icon: NotesIcon, label: String, color: Color, onClick: () -> Unit) {
    NoteGlassButton(label, color, onClick = onClick, compact = true) {
        if (icon == NotesIcon.Settings) {
            Icon(org.jetbrains.compose.resources.painterResource(globalscore.shared.generated.resources.Res.drawable.huge_settings_01), null, Modifier.size(22.dp), tint = color)
        } else NotesGlyph(icon, Modifier.size(22.dp), color)
    }
}

@Composable
private fun NotesSection(title: String, count: Int, accent: Color, pinned: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (pinned) {
            NotesGlyph(NotesIcon.Pin, Modifier.size(21.dp), accent)
            Spacer(Modifier.width(7.dp))
        }
        Text(title, Modifier.weight(1f), color = accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(if (count == 1) "1 nota" else "$count notas", color = if (LocalDarkTheme.current) Color(0xFFBFB6D1) else Color(0xFF82788F), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PinnedNotes(notes: List<Note>, busy: Boolean, accent: Color, onOpen: (Note) -> Unit, onPin: (Note) -> Unit, onDelete: (Note) -> Unit, onEdit: (Note) -> Unit) {
    val pager = rememberPagerState(pageCount = { notes.size })
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pager, key = { notes[it].id.orEmpty() }, pageSpacing = 20.dp, modifier = Modifier.fillMaxWidth()) { page ->
            val note = notes[page]
            Box(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp, start = 10.dp, end = 10.dp)) {
                val shape = RoundedCornerShape(10.dp)
                if (notes.size > 1) {
                    Box(Modifier.matchParentSize().graphicsLayer { rotationZ = -3f; translationY = 2.dp.toPx() }
                        .shadow(4.dp, shape).background(notePaper(notes[(page + 1) % notes.size].color), shape))
                    if (notes.size > 2) {
                        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = 2f; translationY = 6.dp.toPx() }
                            .shadow(3.dp, shape).background(notePaper(notes[(page + 2) % notes.size].color), shape))
                    }
                }
                PaperNote(note, Modifier.fillMaxWidth(), !busy, featured = true, onOpen = { onOpen(note) }, onPin = { onPin(note) }, onDelete = { onDelete(note) }, onEdit = { onEdit(note) })
                PaperPin(Modifier.align(Alignment.TopCenter).offset(y = (-16).dp).size(25.dp, 36.dp))
            }
        }
        if (notes.size > 1) {
            val first = (pager.currentPage - 3).coerceIn(0, (notes.size - 7).coerceAtLeast(0))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)) {
                for (page in first until minOf(first + 7, notes.size)) {
                    Box(Modifier.size(if (page == pager.currentPage) 7.dp else 6.dp).background(if (page == pager.currentPage) accent else accent.copy(alpha = 0.18f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun notePaper(color: String): Color = notePalette(color, LocalDarkTheme.current).paper

@Composable
private fun PaperNote(
    note: Note, modifier: Modifier = Modifier, enabled: Boolean,
    query: String = "", featured: Boolean = false,
    onOpen: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit,
    onEdit: () -> Unit = onOpen,
) {
    val dark = LocalDarkTheme.current
    val palette = notePalette(note.color, dark)
    val background = palette.paper
    val ink = palette.ink
    val muted = palette.muted
    val accent = palette.accent
    val cornerSize = with(LocalDensity.current) { 12.dp.toPx() }
    val foldSize = with(LocalDensity.current) { 15.dp.toPx() }
    val shape = if (featured) RoundedCornerShape(10.dp) else GenericShape { size, _ ->
        val corner = minOf(cornerSize, size.width / 4)
        val fold = foldSize
        moveTo(corner, 0f)
        lineTo(size.width - corner, 0f)
        quadraticTo(size.width, 0f, size.width, corner)
        lineTo(size.width, size.height - fold)
        lineTo(size.width - fold, size.height)
        lineTo(corner, size.height)
        quadraticTo(0f, size.height, 0f, size.height - corner)
        lineTo(0f, corner)
        quadraticTo(0f, 0f, corner, 0f)
        close()
    }
    Box(modifier.shadow(if (featured) 7.dp else 3.dp, shape, ambientColor = Color(0xFF3A2D52), spotColor = Color(0xFF3A2D52))
        .clip(shape).background(background).clickable(enabled = enabled, role = Role.Button, onClick = onOpen)) {
        Column(Modifier.fillMaxWidth().heightIn(min = if (featured) 172.dp else 132.dp).padding(if (featured) 18.dp else 13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    highlightedNoteText(note.title.ifBlank { "Sin título" }, query, accent),
                    Modifier.weight(1f).padding(top = if (featured) 10.dp else 3.dp),
                    color = if (featured) accent else ink,
                    style = if (featured) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (!featured) NoteMenu(note, enabled, accent, onEdit, onPin, onDelete)
            }
            Spacer(Modifier.height(if (featured) 12.dp else 6.dp))
            Text(
                highlightedNoteText(if (note.readable) note.content else "Esta nota no se puede descifrar en este dispositivo.", query, accent),
                color = if (note.readable) ink else muted,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (featured) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(noteUpdatedLabel(note.updatedAt), Modifier.weight(1f), color = muted, style = MaterialTheme.typography.labelSmall)
                    NoteMenu(note, enabled, accent, onEdit, onPin, onDelete)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (!featured) {
            Canvas(Modifier.align(Alignment.BottomEnd).size(15.dp)) {
                drawPath(Path().apply { moveTo(0f, size.height); lineTo(0f, 4.dp.toPx()); quadraticTo(0f, 0f, 4.dp.toPx(), 0f); lineTo(size.width, 0f); close() }, color = if (dark) Color.White.copy(alpha = 0.08f) else accent.copy(alpha = 0.11f))
            }
        }
    }
}

@Composable
private fun NoteMenu(note: Note, enabled: Boolean, accent: Color, onOpen: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember(note.id) { mutableStateOf(false) }
    Box(Modifier.size(32.dp)) {
        IconButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.size(32.dp).semantics { contentDescription = "Acciones de ${note.title.ifBlank { "nota" }}" }) {
            NotesGlyph(NotesIcon.More, Modifier.size(20.dp), accent)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Editar") }, onClick = { expanded = false; onOpen() })
            if (note.readable) {
                DropdownMenuItem(text = { Text(if (note.pinned) "Desfijar" else "Fijar") }, onClick = { expanded = false; onPin() })
            }
            DropdownMenuItem(text = { Text("Eliminar", color = MaterialTheme.colorScheme.error) }, onClick = { expanded = false; onDelete() })
        }
    }
}

private fun highlightedNoteText(text: String, query: String, accent: Color): AnnotatedString {
    val search = query.trim()
    return buildAnnotatedString {
        append(text)
        if (search.isNotEmpty()) {
            var from = 0
            while (from < text.length) {
                val start = text.indexOf(search, from, ignoreCase = true)
                if (start < 0) break
                addStyle(SpanStyle(background = accent.copy(alpha = 0.16f)), start, start + search.length)
                from = start + search.length
            }
        }
    }
}

private fun noteUpdatedLabel(value: String): String {
    val instant = runCatching { Instant.parse(value) }.getOrNull() ?: return ""
    val zone = TimeZone.currentSystemDefault()
    val date = instant.toLocalDateTime(zone).date
    val today = Clock.System.now().toLocalDateTime(zone).date
    return when (today.toEpochDays() - date.toEpochDays()) {
        0L -> "Actualizada hoy"
        1L -> "Actualizada ayer"
        else -> "${date.day} ${listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")[date.month.ordinal]} ${date.year}"
    }
}

@Composable
private fun PaperPin(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawLine(Color(0xFF8F879D), Offset(w * 0.5f, h * 0.58f), Offset(w * 0.39f, h * 0.96f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawOval(Brush.linearGradient(listOf(Color(0xFFAA78FA), Color(0xFF6736C8))), Offset(w * 0.18f, h * 0.41f), Size(w * 0.67f, h * 0.3f))
        drawLine(Color(0xFF8B4DE0), Offset(w * 0.54f, h * 0.3f), Offset(w * 0.5f, h * 0.56f), strokeWidth = w * 0.29f, cap = StrokeCap.Round)
        drawOval(Brush.radialGradient(listOf(Color(0xFFD9B5FF), Color(0xFF9753EB), Color(0xFF7134C6)), center = Offset(w * 0.38f, h * 0.14f), radius = w * 0.65f), Offset(w * 0.12f, 0f), Size(w * 0.8f, h * 0.47f))
    }
}

@Composable
private fun NotesGlyph(icon: NotesIcon, modifier: Modifier, color: Color) {
    if (icon == NotesIcon.Pin) {
        Icon(org.jetbrains.compose.resources.painterResource(globalscore.shared.generated.resources.Res.drawable.note_pin), null, modifier, tint = color)
        return
    }
    Canvas(modifier) {
        withTransform({ scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) }) {
            val stroke = Stroke(1.6f, cap = StrokeCap.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 1.6f, cap = StrokeCap.Round)
            when (icon) {
                NotesIcon.Back -> { line(19f, 12f, 5f, 12f); line(5f, 12f, 11f, 6f); line(5f, 12f, 11f, 18f) }
                NotesIcon.Search -> { drawCircle(color, 7f, Offset(10.5f, 10.5f), style = stroke); line(16f, 16f, 21f, 21f) }
                NotesIcon.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
                NotesIcon.Plus -> { line(12f, 4f, 12f, 20f); line(4f, 12f, 20f, 12f) }
                NotesIcon.More -> listOf(4f, 12f, 20f).forEach { drawCircle(color, 1.7f, Offset(it, 12f)) }
                NotesIcon.Settings -> Unit
                NotesIcon.Pin -> Unit
            }
        }
    }
}
