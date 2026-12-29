package me.globalscore.game.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import me.globalscore.game.presentation.*

@Composable
fun CloudPanel(cloud: CareerCloudController, controller: MatchController) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var importConfirmation by remember { mutableStateOf(false) }
    var showCopies by remember { mutableStateOf(false) }
    val available = !cloud.busy && controller.scopeAvailable && !controller.externalBusy
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Cuenta de pruebas", style = MaterialTheme.typography.titleMedium)
            Text(cloud.status.label)
            cloud.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (cloud.busy) KopaLoadingStatus("Actualizando la nube…")
            if (!cloud.initialized) {
                Button(enabled = !cloud.busy, onClick = cloud::retryInitialization) { Text("Reintentar sesión") }
            } else if (cloud.identity == null) {
                Text("Usa una cuenta de GlobalScore test. La carrera de invitado permanece separada.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(email, { email = it }, label = { Text("Correo de test") }, singleLine = true, enabled = available)
                OutlinedTextField(password, { password = it }, label = { Text("Contraseña") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), enabled = available)
                Button(enabled = available && email.isNotBlank() && password.isNotBlank(), onClick = {
                    val credential = password
                    password = ""
                    cloud.signIn(email, credential)
                }) { Text("Iniciar sesión") }
            } else {
                Text(cloud.identity?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = available, onClick = cloud::synchronize) { Text(if (cloud.recoveryPending) "Revisar nube" else "Sincronizar") }
                    TextButton(enabled = available, onClick = cloud::signOut) { Text("Salir") }
                }
                if (cloud.hasConflict) {
                    Text("Este teléfono: ${controller.book.careers.size} carreras. Nube: ${cloud.remoteCareerCount}. Elige qué versión conservar; las versiones con carreras se copian antes de reemplazar.")
                    OutlinedButton(enabled = available, onClick = { cloud.resolve(true) }) { Text("Mantener la de este teléfono") }
                    OutlinedButton(enabled = available && cloud.canUseRemote, onClick = { cloud.resolve(false) }) { Text("Usar la de la nube") }
                }
                TextButton(enabled = available, onClick = { importConfirmation = true }) { Text("Vincular carreras de invitado") }
                if (cloud.copies.isNotEmpty()) {
                    TextButton(onClick = { showCopies = !showCopies }) { Text("Versiones recuperables (${cloud.copies.size})") }
                    if (showCopies) cloud.copies.forEach { copy -> key(copy.key) {
                        OutlinedButton(enabled = available && copy.readable, onClick = { cloud.previewCopy(copy) }, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("Ver copia · ${copy.date} · ${copy.key.take(8)}")
                                Text(copy.summary, style = MaterialTheme.typography.bodySmall)
                                if (copy.fileCount > 1) Text("${copy.fileCount} archivos iguales conservados", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    }
                }
            }
        }
    }
    if (importConfirmation) AlertDialog(onDismissRequest = { importConfirmation = false }, title = { Text("Vincular invitado a esta cuenta") },
        text = { Text("Las carreras de invitado se copiarán a ${cloud.identity?.email}. El original local se conserva. Si ya existe la misma carrera, no se sobrescribe.") },
        confirmButton = { TextButton(enabled = available, onClick = { importConfirmation = false; cloud.importGuest() }) { Text("Vincular") } },
        dismissButton = { TextButton(onClick = { importConfirmation = false }) { Text("Cancelar") } })
    CareerCopyPreviewDialog(cloud, available)
}

@Composable
internal fun CareerCopyPreviewDialog(cloud: CareerCloudController, available: Boolean) {
    cloud.preview?.let { preview -> AlertDialog(onDismissRequest = cloud::dismissPreview, title = { Text("Revisar respaldo") },
        text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(preview.copy.date)
            Text("Copia: ${preview.copy.summary}")
            Text("Actual: ${preview.currentSummary}")
            Text(if (!preview.hasCareers) "Esta copia no contiene carreras. El archivo se conserva, pero no se puede recuperar para vaciar el progreso." else if (preview.sameAsCurrent) "Esta versión ya está activa. No se creará otra copia." else
                "Recuperar reemplazará las carreras locales. La versión actual se conserva y la sincronización automática queda pausada, también al reiniciar. La nube no se modifica hasta revisar y elegir una versión.")
        } },
        confirmButton = { TextButton(enabled = available && !preview.sameAsCurrent && preview.hasCareers, onClick = cloud::restorePreview) { Text("Recuperar solo aquí") } },
        dismissButton = { TextButton(enabled = !cloud.busy, onClick = cloud::dismissPreview) { Text("Cerrar") } }) }
}
