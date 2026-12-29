package me.globalscore.game.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import globalscore.game.generated.resources.*
import me.globalscore.game.career.*
import me.globalscore.game.presentation.*
import org.jetbrains.compose.resources.DrawableResource

@Composable
internal fun KopaSettingsDialog(cloud: CareerCloudController, controller: MatchController, titleFont: FontFamily, onDismiss: () -> Unit) {
    val owner = cloud.identity?.id
    val available = owner != null && cloud.initialized && !cloud.busy && controller.cloudOperationsAvailable && !controller.externalBusy
    var copiesToDelete by remember(owner) { mutableStateOf<List<CareerCopy>?>(null) }
    var importConfirmation by remember(owner) { mutableStateOf(false) }
    var logoutConfirmation by remember(owner) { mutableStateOf(false) }
    var expanded by rememberSaveable(owner) { mutableStateOf<SettingsGroup?>(null) }
    val canDismiss = !cloud.busy && !controller.busy && !controller.externalBusy
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(surface = Color.White, onSurface = FlowPurple, onSurfaceVariant = FlowPurple, error = FlowPurple)) {
        Dialog(
            onDismissRequest = { if (canDismiss) onDismiss() },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = canDismiss, dismissOnBackPress = canDismiss)
        ) {
            Surface(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp).widthIn(max = 440.dp).fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                border = BorderStroke(1.dp, FlowBorder),
                shadowElevation = 14.dp
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().background(FlowPurple).padding(start = 20.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowIcon(Res.drawable.kopa_settings, null, Modifier.size(24.dp), Color.White)
                        Spacer(Modifier.width(10.dp))
                        Text("AJUSTES", Modifier.weight(1f), color = Color.White, fontFamily = titleFont, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                        IconButton(
                            onClick = onDismiss,
                            enabled = canDismiss,
                            modifier = Modifier.semantics { contentDescription = "Cerrar ajustes" }
                        ) {
                            Text("×", Modifier.clearAndSetSemantics {}, color = Color.White.copy(alpha = if (canDismiss) 1f else .5f), fontSize = 30.sp)
                        }
                    }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (cloud.busy || controller.busy) {
                            KopaLoadingStatus(if (cloud.busy) "Actualizando la nube…" else "Guardando cambios…")
                        }
                        cloud.message?.let { Text(it, color = FlowPurple, fontSize = 14.sp) }
                        if (controller.error != null) SaveStatus(controller)
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowIcon(Res.drawable.kopa_strategy, null, Modifier.size(22.dp))
                            Text("Velocidad", Modifier.weight(1f), color = FlowPurple, fontWeight = FontWeight.Bold)
                            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 2).forEach { speed ->
                                    MatchSpeedButton(speed, cloud.preferences.matchSpeed == speed, available) {
                                        cloud.updatePreferences(cloud.preferences.copy(matchSpeed = speed))
                                    }
                                }
                            }
                        }
                        cloud.preferencesMessage?.let { Text(it, color = FlowPurple, fontSize = 14.sp) }
                        SettingsGroupPanel(Res.drawable.kopa_user, "Cuenta", expanded == SettingsGroup.ACCOUNT,
                            { expanded = if (expanded == SettingsGroup.ACCOUNT) null else SettingsGroup.ACCOUNT }
                        ) {
                            Text(cloud.identity?.email ?: "Cuenta no disponible", color = FlowPurple, fontWeight = FontWeight.Bold)
                            Text(cloud.status.label, color = FlowPurple, fontSize = 14.sp)
                            if (!cloud.initialized) OutlinedButton(cloud::retryInitialization, enabled = !cloud.busy, modifier = Modifier.fillMaxWidth()) { Text("Reintentar sesión") }
                            else if (!cloud.accountManagedByHost) OutlinedButton({ logoutConfirmation = true }, enabled = available, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
                        }
                        SettingsGroupPanel(Res.drawable.kopa_calendar, "Respaldos · ${cloud.copies.size}", expanded == SettingsGroup.BACKUPS,
                            { expanded = if (expanded == SettingsGroup.BACKUPS) null else SettingsGroup.BACKUPS }
                        ) {
                            Text("Copias guardadas en este teléfono. Borrarlas conserva tus carreras actuales.", color = FlowPurple, fontSize = 14.sp)
                            if (cloud.copies.isEmpty()) Text("No hay copias recuperables en esta cuenta.", color = FlowPurple, fontSize = 14.sp)
                            cloud.copies.forEach { copy -> key(copy.key) {
                                Text(copy.date, color = FlowPurple, fontWeight = FontWeight.Bold)
                                Text(copy.summary, color = FlowPurple, fontSize = 14.sp)
                                if (copy.fileCount > 1) Text("${copy.fileCount} copias iguales", color = FlowPurple, fontSize = 12.sp)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton({ cloud.previewCopy(copy) }, enabled = available && copy.readable, modifier = Modifier.weight(1f)) { Text("Revisar") }
                                    OutlinedButton({ copiesToDelete = listOf(copy) }, enabled = available, modifier = Modifier.weight(1f)) { Text("Borrar") }
                                }
                                HorizontalDivider(color = FlowBorder.copy(alpha = .5f))
                            } }
                            if (cloud.copies.isNotEmpty()) OutlinedButton({ copiesToDelete = cloud.copies.toList() }, enabled = available, modifier = Modifier.fillMaxWidth()) { Text("Borrar todos los respaldos") }
                        }
                        if (cloud.syncEnabled) SettingsGroupPanel(Res.drawable.kopa_strategy, "Sincronización", expanded == SettingsGroup.SYNC,
                            { expanded = if (expanded == SettingsGroup.SYNC) null else SettingsGroup.SYNC }
                        ) {
                            Text(if (cloud.recoveryPending) "La sincronización automática está pausada. Revisa la nube y elige qué versión conservar." else "Puedes jugar sin conexión con tu sesión guardada. Los cambios pendientes se sincronizan al recuperar la conexión.", color = FlowPurple, fontSize = 14.sp)
                            Button(cloud::synchronize, enabled = available, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(if (cloud.recoveryPending || cloud.hasConflict) "Revisar nube" else "Sincronizar ahora") }
                            if (cloud.hasConflict) {
                                Text("Hay dos versiones: ${controller.book.careers.size} carreras aquí y ${cloud.remoteCareerCount} en la nube.", color = FlowPurple, fontSize = 14.sp)
                                Text("La versión que elijas reemplazará la otra. Las versiones con carreras se respaldan antes de reemplazarlas.", color = FlowPurple, fontSize = 13.sp)
                                OutlinedButton({ cloud.resolve(true) }, enabled = available, modifier = Modifier.fillMaxWidth()) { Text("Conservar este teléfono") }
                                OutlinedButton({ cloud.resolve(false) }, enabled = available && cloud.canUseRemote, modifier = Modifier.fillMaxWidth()) { Text("Conservar la nube") }
                            }
                            if (!cloud.accountManagedByHost) OutlinedButton({ importConfirmation = true }, enabled = available, modifier = Modifier.fillMaxWidth()) { Text("Vincular carreras de invitado") }
                        }
                    }
                }
            }
        }
        copiesToDelete?.let { expected ->
            val detail = if (expected.size == 1) "${expected.first().date}\n${expected.first().summary}" else "${expected.size} respaldos de la lista actual"
            SettingsConfirmation("Borrar respaldos", "$detail\n\nSe borrarán estas copias de este teléfono. Esta acción no se puede deshacer. Tu carrera actual y los datos de la nube se conservan.", "Borrar", available,
                { if (owner != null) cloud.deleteCopies(owner, expected); copiesToDelete = null }, { copiesToDelete = null })
        }
        if (importConfirmation) SettingsConfirmation("Vincular carreras", "Las carreras de invitado se copiarán a ${cloud.identity?.email}. Los originales se conservan.", "Vincular", available,
            { cloud.importGuest(); importConfirmation = false }, { importConfirmation = false })
        if (logoutConfirmation) SettingsConfirmation("Cerrar sesión", "Tus carreras y respaldos locales se conservan en esta cuenta. Los cambios pendientes necesitarán sincronización.", "Cerrar sesión", available,
            { cloud.signOut(); logoutConfirmation = false }, { logoutConfirmation = false })
        CareerCopyPreviewDialog(cloud, available)
    }
}

@Composable
private fun MatchSpeedButton(speed: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.width(52.dp).heightIn(min = 48.dp).alpha(if (enabled) 1f else .55f)
            .clip(shape).background(if (selected) FlowPurple.copy(alpha = .85f) else FlowBorder)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(bottom = 4.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape)
                .background(if (selected) FlowPurple else FlowPale)
                .border(1.dp, if (selected) FlowPurple else FlowBorder, shape),
            contentAlignment = Alignment.Center
        ) {
            Text("×$speed", color = if (selected) Color.White else FlowPurple, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private enum class SettingsGroup { ACCOUNT, BACKUPS, SYNC }

@Composable
private fun SettingsGroupPanel(
    icon: DrawableResource,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(FlowPale.copy(alpha = .65f)).border(1.dp, FlowBorder, shape)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (expanded) "Expandido" else "Contraído" }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowIcon(icon, null, Modifier.size(22.dp))
            Text(title, Modifier.weight(1f), color = FlowPurple, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            FlowIcon(Res.drawable.kopa_arrow, null, Modifier.size(15.dp).rotate(if (expanded) 90f else 0f))
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
internal fun KopaSettingsSection(icon: DrawableResource, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(CareerTicketShape(14f, 8f)).background(FlowPale.copy(alpha = .65f)).border(1.dp, FlowBorder, CareerTicketShape(14f, 8f)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlowIcon(icon, null, Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, color = FlowPurple, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
internal fun SettingsConfirmation(title: String, description: String, action: String, enabled: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(title, color = FlowPurple, fontWeight = FontWeight.Bold) },
        text = { Text(description, color = FlowPurple) },
        confirmButton = { TextButton(onConfirm, enabled = enabled) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } })
}


@Composable
internal fun KopaPreferencesHeader(title: String, subtitle: String, titleFont: FontFamily, enabled: Boolean, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(onBack, enabled = enabled) {
                FlowIcon(Res.drawable.kopa_double_left, "Volver", Modifier.size(23.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("KOPA", color = FlowPurple, fontFamily = titleFont, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = FlowPurple, fontSize = 14.sp)
            }
        }
        Text(title, color = FlowPurple, fontFamily = titleFont, fontWeight = FontWeight.ExtraBold, fontSize = 48.sp, lineHeight = 52.sp)
    }
}
