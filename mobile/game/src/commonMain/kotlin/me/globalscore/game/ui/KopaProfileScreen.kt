package me.globalscore.game.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import globalscore.game.generated.resources.*
import me.globalscore.game.career.CareerAchievements
import me.globalscore.game.career.CareerRules
import me.globalscore.game.career.Season
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.presentation.CareerCloudController
import me.globalscore.game.presentation.CloudStatus
import me.globalscore.game.presentation.MatchController
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

private val ProfileViolet = Color(0xFF5C40ED)
private val ProfilePurple = Color(0xFF684FFF)
private val ProfilePale = Color(0xFFEFECFF)
private val ProfileLine = Color(0xFFB6A9FF)
private val ProfileDeleteRed = Color(0xFFA92C43)

@Composable
internal fun KopaProfileScreen(
    cloud: CareerCloudController,
    controller: MatchController,
    catalog: KopaCatalog?,
    titleFont: FontFamily,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (Season) -> Unit,
    onNew: () -> Unit
) {
    val owner = cloud.identity?.id ?: return
    val enabled = !cloud.busy && !controller.busy && !controller.externalBusy
    val available = enabled && cloud.initialized && controller.scopeAvailable
    val book = controller.book
    val careers = book.careers
    val orderedCareers = careers.values.sortedByDescending { it.first().careerId == book.selected?.careerId }
    val regions = orderedCareers.associate { history ->
        val season = history.first()
        val label = catalog?.leagues?.find { it.id == season.leagueId }?.country ?: season.leagueName ?: "Clásicas"
        season.leagueId.orEmpty() to label
    }
    var editing by rememberSaveable(owner) { mutableStateOf(false) }
    var regionFilter by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    val activeRegion = regionFilter?.takeIf { it in regions }
    val finishedCareers = orderedCareers.count { history ->
        val latest = history.first()
        latest.finished && latest.seasonNumber == CareerRules.maxSeasons
    }
    val titles = remember(book.seasons) {
        book.seasons.sumOf { season ->
            listOf(
                CareerAchievements.isLeagueChampion(season),
                season.cup?.champion(season.seed) == 0,
                season.kopa?.champion?.id == 0
            ).count { it }
        }
    }
    var revealedCareer by remember(owner, activeRegion) { mutableStateOf<String?>(null) }
    var historyId by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    var careerToDelete by remember(owner) { mutableStateOf<List<Season>?>(null) }

    Box(
        Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)
            .blur(if (careerToDelete != null || historyId != null) 4.dp else 0.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.widthIn(max = 402.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = 25.dp)
        ) {
            val busy = cloud.busy || controller.busy
            if (busy) {
                KopaLoadingStatus(
                    if (cloud.busy) "Actualizando datos de KOPA…" else "Guardando carrera…",
                    Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(12.dp))
            }
            TrainerCredential(
                cloud.trainerName, titleFont, available, enabled, careers.size, finishedCareers, titles,
                onBack, onSettings, { editing = true }, onNew
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 19.dp)) {
                val notice = cloud.message
                val showNotice = notice != null ||
                    cloud.status in setOf(CloudStatus.ERROR, CloudStatus.RESTORED, CloudStatus.CONFLICT)
                if (!busy && showNotice) {
                    Spacer(Modifier.height(12.dp))
                    ProfileCloudNotice(cloud.status, notice)
                }
                if (controller.error != null) {
                    Spacer(Modifier.height(12.dp))
                    SaveStatus(controller)
                }
                Spacer(Modifier.height(27.dp))
                Text(
                    "Mis carreras", Modifier.fillMaxWidth(), color = ProfilePurple,
                    fontWeight = FontWeight.SemiBold, fontSize = 27.sp, lineHeight = 32.sp,
                    letterSpacing = 0.sp, textAlign = TextAlign.Center
                )
                if (careers.isEmpty()) {
                    if (cloud.initialized && controller.scopeAvailable) {
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = 285.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            FlowIcon(Res.drawable.kopa_profile_shield_alert, null, Modifier.size(51.dp), ProfilePurple)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "No hay carreras aún.\nCrea una nueva",
                                color = ProfilePurple, fontSize = 18.sp, lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth().selectableGroup()
                    ) {
                        item {
                            ProfileRegionChip("Todas", activeRegion == null) { regionFilter = null }
                        }
                        regions.forEach { (id, label) ->
                            item(key = "region-$id") {
                                ProfileRegionChip(label, activeRegion == id) { regionFilter = id }
                            }
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val visible = orderedCareers.filter { activeRegion == null || it.first().leagueId.orEmpty() == activeRegion }
                        visible.forEach { history ->
                            val latest = history.first()
                            key(latest.careerId) {
                                ProfileCareerCard(
                                    latest = latest,
                                    enabled = available,
                                    titleFont = titleFont,
                                    revealed = revealedCareer == latest.careerId,
                                    onReveal = { reveal ->
                                        revealedCareer = if (reveal) latest.careerId else revealedCareer?.takeUnless { it == latest.careerId }
                                    },
                                    onOpen = { onOpen(latest) },
                                    onHistory = { historyId = latest.careerId },
                                    onDelete = { careerToDelete = history }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (editing) EditTrainerDialog(cloud, available, titleFont) { editing = false }
    historyId?.let { id ->
        careers[id]?.let { history ->
            KopaSeasonHistorySheet(
                "Historial", history, book.selected?.id, titleFont, available, allowSelected = true,
                onDismiss = { historyId = null },
                onOpen = { season -> historyId = null; onOpen(season) }
            )
        }
    }
    careerToDelete?.let { history ->
        DeleteCareerSheet(
            history, titleFont, available,
            onConfirm = { cloud.deleteCareer(owner, history); revealedCareer = null; careerToDelete = null },
            onDismiss = { revealedCareer = null; careerToDelete = null }
        )
    }
}

@Composable
private fun ProfileCloudNotice(status: CloudStatus, message: String?) {
    val error = status == CloudStatus.ERROR
    val tint = if (error) ProfileDeleteRed else ProfilePurple
    val title = when (status) {
        CloudStatus.ERROR, CloudStatus.CONFLICT -> status.label
        CloudStatus.RESTORED -> "Revisión de la nube pendiente"
        else -> "Cuenta de KOPA"
    }
    val shape = RoundedCornerShape(15.dp)
    Row(
        Modifier.fillMaxWidth().background(ProfilePale, shape).border(1.dp, FlowBorder, shape)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(32.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            FlowIcon(
                if (error || status == CloudStatus.CONFLICT) Res.drawable.huge_alert_circle else Res.drawable.huge_clock_alert,
                null, Modifier.size(19.dp), tint
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = tint, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
            if (message != null && message != title) {
                Text(message, color = ProfilePurple, fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.sp)
            }
        }
    }
}

@Composable
private fun DeleteCareerSheet(
    history: List<Season>,
    titleFont: FontFamily,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val club = history.first().userClub
    KopaHistoryPanel(onDismiss) {
        HistoryPanelHeader("¿Eliminar carrera?", titleFont, onDismiss, singleLine = true)
        Row(
            Modifier.fillMaxWidth().background(ProfilePale, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KiryxCrest(club.color, club.secondaryColor, null, Modifier.size(33.dp, 36.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(club.squad.team.name, color = ProfilePurple, fontSize = 15.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
                Text("${seasonCountLabel(history.size)} · ${history.joinToString { it.seasonLabel }}",
                    color = ProfilePurple, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp)
            }
        }
        Text(
            "Se eliminarán todas las temporadas de esta carrera.",
            Modifier.fillMaxWidth(), color = ProfilePurple, fontSize = 14.sp, lineHeight = 19.sp,
            letterSpacing = 0.sp
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, ProfileLine),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp)
            ) {
                Text("Cancelar", color = ProfilePurple, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Button(
                onClick = onConfirm, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = ProfileDeleteRed),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp)
            ) {
                Text("Eliminar", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KopaHistoryPanel(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        scrimColor = Color(0xFF211641).copy(alpha = .40f),
        dragHandle = null,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 450.dp).fillMaxWidth()
                .padding(horizontal = 12.dp).padding(bottom = 12.dp).shadow(8.dp, shape)
                .clip(shape).background(Color.White).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
private fun HistoryPanelHeader(title: String, titleFont: FontFamily, onDismiss: () -> Unit, singleLine: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, Modifier.weight(1f), color = ProfilePurple, fontFamily = titleFont,
            fontWeight = FontWeight.ExtraBold, fontSize = 23.sp, lineHeight = 28.sp, letterSpacing = 0.sp,
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
            autoSize = if (singleLine) TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 23.sp, stepSize = 1.sp) else null
        )
        IconButton(onDismiss) {
            FlowIcon(Res.drawable.huge_cancel_01, "Cerrar panel", Modifier.size(21.dp), ProfilePurple)
        }
    }
}

@Composable
private fun TrainerCredential(
    name: String,
    titleFont: FontFamily,
    available: Boolean,
    navigationEnabled: Boolean,
    careers: Int,
    finished: Int,
    titles: Int,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onEdit: () -> Unit,
    onNew: () -> Unit
) {
    var menuOpen by remember(navigationEnabled) { mutableStateOf(false) }
    val frameShape = RoundedCornerShape(27.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 19.dp)
            .border(1.dp, ProfileLine, frameShape).padding(9.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(187.dp)) {
            val bannerFontSize = (maxWidth.value * .082f).coerceIn(18f, 27f)
            val tacticsSize = minOf(147.dp, maxWidth * .47f)
            Box(Modifier.fillMaxWidth().height(158.dp).background(ProfileViolet, RoundedCornerShape(23.dp))) {
                Image(
                    painterResource(Res.drawable.kopa_profile_tactics), null,
                    Modifier.align(Alignment.CenterEnd).size(tacticsSize)
                )
                Text(
                    "THE\nSPECIAL\nONE",
                    Modifier.fillMaxWidth(.59f).align(Alignment.CenterStart).offset(x = (-8).dp)
                        .padding(start = 44.dp, end = 2.dp),
                    color = ProfilePale, fontFamily = titleFont, fontWeight = FontWeight.ExtraBold,
                    fontSize = bannerFontSize.sp, lineHeight = (bannerFontSize * 1.2f).sp,
                    letterSpacing = 0.sp, textAlign = TextAlign.End
                )
                Box(Modifier.padding(start = 5.dp, top = 4.dp)) {
                    IconButton(
                        onClick = { menuOpen = !menuOpen },
                        modifier = Modifier.semantics { contentDescription = "Opciones de perfil" },
                        enabled = navigationEnabled
                    ) {
                        Box(
                            Modifier.size(36.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(Modifier.size(19.dp)) {
                                for (index in -1..1) {
                                    drawCircle(ProfilePurple, radius = 1.6.dp.toPx(),
                                        center = Offset(center.x + index * 5.5.dp.toPx(), center.y))
                                }
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = menuOpen && navigationEnabled,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.widthIn(min = 172.dp, max = 208.dp),
                        offset = DpOffset(0.dp, 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = Color.White,
                        tonalElevation = 0.dp,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, FlowBorder)
                    ) {
                        ProfileMenuItem("Editar perfil", Res.drawable.huge_clipboard_pen_line, enabled = available) {
                            menuOpen = false
                            onEdit()
                        }
                        ProfileMenuItem("Ajustes", Res.drawable.kopa_settings) {
                            menuOpen = false
                            onSettings()
                        }
                        ProfileMenuItem("Volver", Res.drawable.kopa_double_left) {
                            menuOpen = false
                            onBack()
                        }
                    }
                }
            }
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 18.dp).size(76.dp)
                    .background(ProfilePale, CircleShape).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                KopaTrainerAvatar { FlowIcon(Res.drawable.kopa_user, null, Modifier.size(37.dp), ProfilePurple) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        name.ifBlank { "Entrenador" }, Modifier.weight(1f, fill = false), color = ProfilePurple,
                        fontFamily = titleFont, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp,
                        lineHeight = 27.sp, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Image(painterResource(Res.drawable.kopa_profile_credential), null, Modifier.size(14.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).background(Color(0xFF6CBE76), CircleShape))
                    Text("Activo", color = ProfilePurple, fontSize = 12.sp, lineHeight = 15.sp,
                        letterSpacing = 0.sp, maxLines = 1)
                }
            }
            Text("Director técnico", color = ProfilePurple, fontSize = 16.sp, lineHeight = 19.sp,
                letterSpacing = 0.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().background(ProfilePale, RoundedCornerShape(14.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileTotal(careers, "Carreras", titleFont, Modifier.weight(1f))
                Box(Modifier.height(34.dp).width(1.dp).background(FlowBorder))
                ProfileTotal(finished, "Finalizadas", titleFont, Modifier.weight(1f))
                Box(Modifier.height(34.dp).width(1.dp).background(FlowBorder))
                ProfileTotal(titles, "Total títulos", titleFont, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            val createPress = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .kopaPressFeedback(createPress)
                    .clickable(interactionSource = createPress, enabled = available, role = Role.Button, onClick = onNew),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 36.dp)
                        .background(if (available) ProfileViolet else ProfilePale, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Crear nueva carrera", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = if (available) Color.White else ProfilePurple, fontSize = 16.sp, lineHeight = 19.sp,
                        letterSpacing = 0.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileMenuItem(label: String, icon: DrawableResource, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) ProfilePurple else ProfilePurple.copy(alpha = .48f)
    DropdownMenuItem(
        text = {
            Text(label, color = tint, fontSize = 14.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
        },
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(11.dp)),
        leadingIcon = {
            Box(Modifier.size(31.dp).background(ProfilePale, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                FlowIcon(icon, null, Modifier.size(18.dp), tint)
            }
        },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp)
    )
}

@Composable
private fun ProfileTotal(value: Int, label: String, titleFont: FontFamily, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 51.dp).padding(horizontal = 3.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(value.toString(), color = ProfilePurple, fontFamily = titleFont, fontSize = 15.sp,
            lineHeight = 17.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
        Text(label, color = ProfilePurple, fontSize = 11.sp, lineHeight = 13.sp,
            letterSpacing = 0.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun EditTrainerDialog(cloud: CareerCloudController, enabled: Boolean, titleFont: FontFamily, onDismiss: () -> Unit) {
    val saved = cloud.preferences.trainerName
    var draft by rememberSaveable { mutableStateOf(saved) }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(saved, cloud.busy, submitted) {
        if (!cloud.busy && submitted == saved) onDismiss()
    }
    Dialog(onDismissRequest = { if (!cloud.busy) onDismiss() }) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color.White, border = BorderStroke(1.dp, FlowBorder)) {
            Column {
                Row(
                    Modifier.fillMaxWidth().background(FlowPurple).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowIcon(Res.drawable.kopa_user, null, Modifier.size(22.dp), Color.White)
                    Text("Editar perfil", Modifier.weight(1f), color = Color.White, fontFamily = titleFont, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    IconButton(onDismiss, enabled = !cloud.busy, modifier = Modifier.semantics { contentDescription = "Cerrar edición" }) {
                        Text("×", color = Color.White, fontSize = 26.sp)
                    }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(FlowPale).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.size(44.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                            FlowIcon(Res.drawable.kopa_user, null, Modifier.size(23.dp))
                        }
                        Text(
                            draft.trim().ifBlank { cloud.identity?.email?.substringBefore('@').orEmpty().ifBlank { "Entrenador" } },
                            color = FlowPurple, fontFamily = titleFont, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedTextField(
                        draft,
                        { value -> if (value.length <= 40 && value.none { it.isISOControl() }) draft = value },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nombre de entrenador") },
                        singleLine = true,
                        enabled = enabled,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = FlowPurple, unfocusedTextColor = FlowPurple,
                            unfocusedBorderColor = FlowBorder, unfocusedLabelColor = FlowPurple
                        )
                    )
                    cloud.preferencesMessage?.let { Text(it, color = FlowPurple, fontSize = 14.sp) }
                    ProfileAction("Guardar", enabled && draft.trim() != saved, {
                        val name = draft.trim()
                        submitted = name
                        cloud.updatePreferences(cloud.preferences.copy(trainerName = name))
                    }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ProfileRegionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            Modifier.clip(CircleShape).background(if (selected) ProfilePurple else ProfilePale)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            color = if (selected) Color.White else ProfilePurple,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 18.sp,
            letterSpacing = 0.sp
        )
    }
}

@Composable
private fun ProfileAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp, pressedElevation = 0.dp, disabledElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = FlowPurple,
            contentColor = Color.White,
            disabledContainerColor = FlowPale,
            disabledContentColor = FlowPurple.copy(alpha = .65f)
        )
    ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center) }
}

@Composable
private fun ProfileCareerCard(
    latest: Season,
    enabled: Boolean,
    titleFont: FontFamily,
    revealed: Boolean,
    onReveal: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onHistory: () -> Unit,
    onDelete: () -> Unit
) {
    val club = latest.userClub
    val clubName = club.squad.team.name
    val action = when {
        !latest.finished -> "Continuar"
        latest.seasonNumber < CareerRules.maxSeasons -> "Siguiente temporada"
        else -> "Ver carrera"
    }
    val revealWidth = 69.dp
    val revealPixels = with(LocalDensity.current) { revealWidth.toPx() }
    val animatedOffset = remember { Animatable(0f) }
    var dragOffset by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val offset = dragOffset ?: animatedOffset.value
    val swipe = rememberDraggableState { delta ->
        dragOffset = ((dragOffset ?: animatedOffset.value) + delta).coerceIn(-revealPixels, 0f)
    }
    LaunchedEffect(revealed, enabled, dragging, revealPixels) {
        if (!dragging) {
            dragOffset?.let { animatedOffset.snapTo(it) }
            dragOffset = null
            animatedOffset.animateTo(if (revealed && enabled) -revealPixels else 0f)
        }
    }
    val shape = RoundedCornerShape(13.dp)

    Box(Modifier.fillMaxWidth().clip(shape)) {
        if (offset < 0f) {
            Box(
                Modifier.matchParentSize().background(Color(0xFFC44747))
            )
        }
        if (revealed && enabled) {
            Box(Modifier.matchParentSize()) {
                IconButton(onDelete, Modifier.align(Alignment.CenterEnd).width(revealWidth).height(54.dp)) {
                    Box(
                        Modifier.size(32.dp).border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        FlowIcon(Res.drawable.kopa_profile_trash, "Eliminar carrera de $clubName", Modifier.size(21.dp), Color.White)
                    }
                }
            }
        }
        Row(
            Modifier.offset { IntOffset(offset.roundToInt(), 0) }
                .fillMaxWidth().heightIn(min = 67.dp).clip(shape).background(Color.White).border(1.dp, ProfileLine, shape)
                .draggable(
                    swipe, Orientation.Horizontal, enabled = enabled,
                    onDragStarted = {
                        dragOffset = animatedOffset.value
                        dragging = true
                    },
                    onDragStopped = { velocity ->
                        val open = when {
                            velocity < -revealPixels * 5 -> true
                            velocity > revealPixels * 5 -> false
                            else -> (dragOffset ?: animatedOffset.value) < -revealPixels / 2
                        }
                        onReveal(open)
                        dragging = false
                    }
                )
                .semantics {
                    if (enabled && !revealed) customActions = listOf(CustomAccessibilityAction("Eliminar carrera de $clubName") {
                        onDelete()
                        true
                    })
                }
                .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KiryxCrest(club.color, club.secondaryColor, null, Modifier.size(37.dp, 40.dp))
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = "Ver historial de $clubName", onClick = onHistory),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        clubName, Modifier.weight(1f, fill = false).fullClubName(clubName),
                        color = ProfilePurple, fontFamily = titleFont, fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp, lineHeight = 23.sp, letterSpacing = 0.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(latest.seasonLabel, color = ProfilePurple, fontSize = 10.sp, lineHeight = 14.sp,
                        letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                val progress = if (latest.leagueFinished) latest.progressLabel() else "J${latest.round + 1}"
                Text("Temporada ${latest.seasonNumber} · $progress", color = ProfilePurple, fontSize = 10.sp, lineHeight = 14.sp,
                    letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(
                onOpen, enabled = enabled, modifier = Modifier.semantics { contentDescription = "$action · $clubName" }
            ) {
                val tint = if (enabled) Color.White else ProfilePurple
                Box(
                    Modifier.size(33.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (enabled) ProfilePurple else ProfilePale),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(15.dp)) {
                        val triangle = Path().apply {
                            moveTo(size.width * .23f, size.height * .12f)
                            lineTo(size.width * .87f, center.y)
                            lineTo(size.width * .23f, size.height * .88f)
                            close()
                        }
                        drawPath(triangle, tint, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
                    }
                }
            }
        }
    }
}

@Composable
internal fun KopaSeasonHistorySheet(
    title: String,
    history: List<Season>,
    selectedId: String?,
    titleFont: FontFamily,
    enabled: Boolean,
    allowSelected: Boolean = false,
    onDismiss: () -> Unit,
    onOpen: (Season) -> Unit
) {
    val club = history.firstOrNull()?.userClub ?: return
    KopaHistoryPanel(onDismiss) {
        HistoryPanelHeader(title, titleFont, onDismiss)
        Row(
            Modifier.fillMaxWidth().background(ProfilePale, RoundedCornerShape(16.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KiryxCrest(club.color, club.secondaryColor, null, Modifier.size(33.dp, 36.dp))
            Column(Modifier.weight(1f)) {
                Text(club.squad.team.name, color = ProfilePurple, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, lineHeight = 20.sp)
                Text(seasonCountLabel(history.size), color = ProfilePurple, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            history.forEach { season ->
                val current = season.id == selectedId
                val rank = remember(season) {
                    if (season.leagueFinished) CareerRules.standings(season).first { it.club.id == 0 }.rank else null
                }
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape)
                        .background(if (current) ProfilePale else Color.White)
                        .border(1.dp, if (current) ProfileLine else FlowBorder, shape)
                        .semantics { selected = current }
                        .clickable(enabled = enabled && (!current || allowSelected), role = Role.Button,
                            onClick = { onOpen(season) })
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier.size(29.dp).background(if (current) ProfilePurple else ProfilePale, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("T${season.seasonNumber}", color = if (current) Color.White else ProfilePurple,
                            fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(season.seasonLabel, color = ProfilePurple, fontWeight = FontWeight.Bold,
                            fontSize = 16.sp, lineHeight = 20.sp)
                        Text(
                            listOfNotNull(season.progressLabel(), rank?.let { "Puesto $it en liga" }).joinToString(" · "),
                            color = ProfilePurple, fontSize = 12.sp, lineHeight = 16.sp
                        )
                    }
                    if (current) Text("Seleccionada", color = ProfilePurple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (!current || allowSelected) FlowIcon(Res.drawable.kopa_arrow, null, Modifier.size(15.dp))
                }
            }
        }
    }
}

private fun seasonCountLabel(count: Int) = if (count == 1) "1 temporada" else "$count temporadas"

private fun Season.progressLabel() = when {
    finished -> "Finalizada"
    leagueFinished -> "KOPA · $nextRoundLabel"
    else -> "J · ${round + 1}/$totalRounds"
}
