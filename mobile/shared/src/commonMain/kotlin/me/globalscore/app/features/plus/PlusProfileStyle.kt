package me.globalscore.app.features.plus

import me.globalscore.app.ui.RefreshNotice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import me.globalscore.app.LocalDarkTheme
import coil3.compose.SubcomposeAsyncImage
import androidx.compose.ui.layout.ContentScale
import kotlin.time.Clock
import kotlin.time.Instant

internal enum class PlusProfileColor(val key: String, val label: String, val light: Color, val dark: Color) {
 Violet("violet","Violeta",Color(0xFF6545CE),Color(0xFFBBA6FF)),
 Blue("blue","Azul",Color(0xFF1763BD),Color(0xFF81BFFF)),
 Rose("rose","Rosa",Color(0xFFB32B71),Color(0xFFFF9DCE)),
 Gold("gold","Dorado",Color(0xFF886300),Color(0xFFF4D16C)),
 Green("green","Verde",Color(0xFF14734C),Color(0xFF75E5AF)),
 Coral("coral","Coral",Color(0xFFB3452D),Color(0xFFFFAD94));
 companion object { fun from(key: String?) = entries.firstOrNull { it.key==key } ?: Violet }
}
internal data class PlusProfileStyle(
 val haloColor: PlusProfileColor=PlusProfileColor.Violet,
 val nameColor: PlusProfileColor=PlusProfileColor.Violet,
 val haloEnabled: Boolean=true,
 val nameEnabled: Boolean=true,
)
private fun JsonObject.value(key:String)=(get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.style()=PlusProfileStyle(
 PlusProfileColor.from(value("halo_color")),PlusProfileColor.from(value("name_color")),
 (get("halo_enabled") as? JsonPrimitive)?.booleanOrNull ?: true,
 (get("name_enabled") as? JsonPrimitive)?.booleanOrNull ?: true,
)
internal class PlusProfileStyleRepository(private val client:SupabaseClient) {
 suspend fun load(ids:List<String>):Map<String,PlusProfileStyle> {
  val result=mutableMapOf<String,PlusProfileStyle>()
  for(batch in ids.distinct().chunked(100)) {
   val rows=client.postgrest.rpc("get_plus_profile_styles",buildJsonObject {
    put("p_user_ids",JsonArray(batch.map(::JsonPrimitive)))
   }).decodeList<JsonObject>()
   rows.forEach { row-> row.value("user_id")?.let { result[it]=row.style() } }
  }
  return result
 }
 suspend fun mine()=client.postgrest.rpc("get_my_plus_profile_style").decodeList<JsonObject>().first().style()
 suspend fun expiry():Instant?=client.postgrest.rpc("get_my_plus_access").decodeList<JsonObject>()
  .firstOrNull()?.value("expires_at")?.let(Instant::parse)
 suspend fun save(style:PlusProfileStyle) {
  client.postgrest.rpc("set_my_plus_profile_style",buildJsonObject {
   put("p_halo_color",style.haloColor.key);put("p_name_color",style.nameColor.key)
   put("p_halo_enabled",style.haloEnabled);put("p_name_enabled",style.nameEnabled)
  })
 }
}
@Composable
internal fun rememberPlusProfileStyle(repository:PlusProfileStyleRepository,userId:String,refreshKey:Any?=Unit):PlusProfileStyle? {
 val state=produceState<PlusProfileStyle?>(null,repository,userId,refreshKey) {
  value=null
  while(true) {
   try { value=repository.load(listOf(userId))[userId] }
   catch(e:CancellationException){throw e}
   catch(_:Exception){value=null}
   delay(60_000)
  }
 }
 return state.value
}
@Composable private fun PlusProfileColor.display()=if(LocalDarkTheme.current)dark else light
@Composable internal fun plusNameColor(style:PlusProfileStyle?,fallback:Color):Color =
 if(style?.nameEnabled==true)style.nameColor.display() else fallback
@Composable internal fun plusNameTextStyle(style:PlusProfileStyle?,base:TextStyle=LocalTextStyle.current):TextStyle {
 if(style?.nameEnabled!=true)return base
 val color=style.nameColor.display()
 return base.merge(TextStyle(color=color,shadow=Shadow(color.copy(alpha=0.4f),Offset.Zero,8f)))
}
internal fun Modifier.plusHalo(style:PlusProfileStyle?):Modifier=composed {
 if(style?.haloEnabled!=true)this else {
  val color=style.haloColor.display()
  drawBehind {
   val radius=size.minDimension/2+2.dp.toPx()
   drawCircle(color.copy(alpha=0.09f),radius+3.dp.toPx(),style=Stroke(7.dp.toPx()))
   drawCircle(color.copy(alpha=0.22f),radius+1.dp.toPx(),style=Stroke(4.dp.toPx()))
   drawCircle(color,radius,style=Stroke(1.8.dp.toPx()))
  }
 }
}
@Composable
internal fun PlusProfileCustomizer(
    repository: PlusProfileStyleRepository,
    name: String,
    avatar: Any?,
    profileSaving: Boolean = false,
) {
    var draft by remember(repository) { mutableStateOf(PlusProfileStyle()) }
    var saved by remember(repository) { mutableStateOf<PlusProfileStyle?>(null) }
    var loaded by remember(repository) { mutableStateOf(false) }
    var active by remember(repository) { mutableStateOf(false) }
    var expiry by remember(repository) { mutableStateOf<Instant?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var editingHalo by rememberSaveable { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository, retry) {
        loaded = false
        message = null
        failed = false
        active = false
        try {
            expiry = repository.expiry()
            val stored = repository.mine()
            if (saved == null || draft == saved) draft = stored
            saved = stored
            active = expiry?.let { it > Clock.System.now() } == true
            loaded = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
            message = "No se pudo cargar el estilo Plus."
        }
    }
    LaunchedEffect(expiry) {
        val until = expiry
        if (until != null) {
            delay((until - Clock.System.now()).inWholeMilliseconds.coerceAtLeast(1L))
            active = false
        }
    }
    val colors = MaterialTheme.colorScheme
    val preview = draft.takeIf { active && loaded }
    val enabled = active && loaded && !saving && !profileSaving
    val changed = saved != null && draft != saved
    val effectEnabled = if (editingHalo) draft.haloEnabled else draft.nameEnabled
    val selectedColor = if (editingHalo) draft.haloColor else draft.nameColor
    if (failed) RefreshNotice(message ?: "No se pudo cargar el estilo Plus.", saving) { retry++ }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.primary.copy(alpha = 0.035f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.18f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tu estilo", Modifier.weight(1f), color = colors.primary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Surface(shape = RoundedCornerShape(6.dp), color = colors.primary) {
                    Text("PLUS", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = colors.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                when {
                    failed -> "Tu acceso está pendiente de verificar."
                    !loaded -> "Verificando tu estilo Plus…"
                    !active -> "Necesitas GlobalScore Plus activo para aplicar estos efectos."
                    else -> "Dale tu color a la foto y al nombre de tu perfil."
                },
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
            if (!loaded && !failed) LinearProgressIndicator(Modifier.fillMaxWidth())
            Surface(shape = RoundedCornerShape(12.dp), color = colors.surface,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.08f))) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier.size(58.dp).plusHalo(preview).clip(CircleShape).background(colors.tertiary),
                        contentAlignment = Alignment.Center,
                    ) {
                        val initials: @Composable () -> Unit = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(name.ifBlank { "GS" }.take(2).uppercase(), color = colors.onTertiary,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        if (avatar == null) initials()
                        else SubcomposeAsyncImage(
                            model = avatar, contentDescription = "Vista previa de tu foto",
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                            loading = { initials() }, error = { initials() },
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("VISTA PREVIA", color = colors.onSurfaceVariant, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold)
                        Text(name.ifBlank { "Tu nombre" }, color = plusNameColor(preview, colors.primary),
                            style = plusNameTextStyle(preview, MaterialTheme.typography.titleMedium),
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to "Aureola", false to "Nombre").forEach { (halo, label) ->
                    FilterChip(
                        selected = editingHalo == halo, onClick = { editingHalo = halo },
                        label = { Text(label, Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.surface, labelColor = colors.primary,
                            selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary,
                        ),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.22f)),
                    )
                }
            }
            StyleChoice(
                label = if (editingHalo) "Aureola de la foto" else "Brillo del nombre",
                checked = effectEnabled, color = selectedColor, enabled = enabled,
                onEnabled = { value ->
                    draft = if (editingHalo) draft.copy(haloEnabled = value) else draft.copy(nameEnabled = value)
                    message = null
                },
                onColor = { value ->
                    draft = if (editingHalo) draft.copy(haloColor = value) else draft.copy(nameColor = value)
                    message = null
                },
            )
            if (!failed) message?.let {
                Text(it, color = colors.primary, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                enabled = enabled && changed,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                onClick = {
                    val submitted = draft
                    saving = true
                    message = null
                    scope.launch {
                        try {
                            repository.save(submitted)
                            saved = submitted
                            message = "Estilo Plus guardado."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            message = "No se pudo guardar. Comprueba tu acceso Plus."
                            failed = true
                            active = false
                        } finally {
                            saving = false
                        }
                    }
                },
            ) { Text(if (saving) "Guardando…" else "Guardar estilo", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun StyleChoice(
    label: String,
    checked: Boolean,
    color: PlusProfileColor,
    enabled: Boolean,
    onEnabled: (Boolean) -> Unit,
    onColor: (PlusProfileColor) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = colors.primary,
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Box(
                Modifier.size(48.dp).semantics { contentDescription = label }
                    .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onEnabled),
                contentAlignment = Alignment.Center,
            ) {
                Switch(
                    checked = checked, enabled = enabled, onCheckedChange = null,
                    modifier = Modifier.scale(0.72f),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF664AF8),
                        checkedBorderColor = Color(0xFF664AF8), uncheckedThumbColor = colors.primary,
                        uncheckedTrackColor = colors.primary.copy(alpha = 0.10f),
                        uncheckedBorderColor = colors.primary.copy(alpha = 0.30f),
                        disabledCheckedTrackColor = colors.primary.copy(alpha = 0.20f),
                        disabledUncheckedTrackColor = colors.primary.copy(alpha = 0.06f),
                        disabledCheckedThumbColor = colors.primary.copy(alpha = 0.45f),
                        disabledUncheckedThumbColor = colors.primary.copy(alpha = 0.30f),
                        disabledCheckedBorderColor = Color.Transparent,
                        disabledUncheckedBorderColor = colors.primary.copy(alpha = 0.15f),
                    ),
                )
            }
        }
        Text(if (checked) "Color · ${color.label}" else "Efecto desactivado",
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 300.dp) 6 else 3
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlusProfileColor.entries.forEach { option ->
                    val available = enabled && checked
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (option == color) colors.primary.copy(alpha = 0.08f) else Color.Transparent)
                            .selectable(selected = option == color, enabled = available,
                                role = Role.RadioButton, onClick = { onColor(option) })
                            .heightIn(min = 64.dp).padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            Modifier.size(32.dp)
                                .border(if (option == color) 2.dp else 0.dp,
                                    if (option == color) colors.primary else Color.Transparent, CircleShape)
                                .padding(3.dp).background(option.display().copy(alpha = if (available) 1f else 0.3f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (option == color) Text("✓", color = if (LocalDarkTheme.current) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Text(option.label, color = colors.primary.copy(alpha = if (available) 1f else 0.5f),
                            fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun plusHaloColor(style: PlusProfileStyle?, fallback: Color): Color =
 if (style?.haloEnabled == true) { if(LocalDarkTheme.current) style.haloColor.dark else style.haloColor.light } else fallback
