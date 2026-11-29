package me.globalscore.app.features.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import me.globalscore.app.LocalDarkTheme
import me.globalscore.app.features.home.RemoteImage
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
internal fun PlusProfileCustomizer(repository:PlusProfileStyleRepository,name:String,avatar:String?) {
 var draft by remember(repository){mutableStateOf(PlusProfileStyle())}
 var loaded by remember(repository){mutableStateOf(false)}
 var active by remember(repository){mutableStateOf(false)}
 var expiry by remember(repository){mutableStateOf<Instant?>(null)}
 var retry by remember {mutableIntStateOf(0)}
 var saving by remember {mutableStateOf(false)}
 var message by remember {mutableStateOf<String?>(null)}
 var failed by remember {mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 LaunchedEffect(repository,retry) {
  loaded=false;message=null;failed=false;active=false
  try {
   expiry=repository.expiry();draft=repository.mine()
   active=expiry?.let{it>Clock.System.now()}==true;loaded=true
  }catch(e:CancellationException){throw e}
  catch(_:Exception){failed=true;message="No se pudo cargar el estilo Plus."}
 }
 LaunchedEffect(expiry) {
  val until=expiry ?: return@LaunchedEffect
  delay((until-Clock.System.now()).inWholeMilliseconds.coerceAtLeast(1L));active=false
 }
 val colors=MaterialTheme.colorScheme
 val preview=draft.takeIf{active}
 Column(Modifier.fillMaxWidth().padding(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
  Text("Tu estilo · PLUS",fontWeight=FontWeight.Bold,color=colors.primary)
  Text("Elige el color de tu aureola y el brillo de tu nombre.",fontSize=12.sp,color=colors.primary)
  Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)) {
   Box(Modifier.size(58.dp).plusHalo(preview).clip(CircleShape).background(colors.tertiary),contentAlignment=Alignment.Center) {
    RemoteImage(avatar,Modifier.fillMaxSize(),ContentScale.Crop) {Text(name.take(2).uppercase(),color=Color.White)}
   }
   Text(name.ifBlank{"Tu nombre"},Modifier.weight(1f),color=plusNameColor(preview,colors.primary),style=plusNameTextStyle(preview),fontWeight=FontWeight.Bold)
  }
  if(loaded&&!active) Text("Necesitas GlobalScore Plus activo para personalizar tu perfil.",fontSize=12.sp,color=colors.primary)
  val enabled=active&&loaded&&!saving
  StyleChoice("Aureola del perfil",draft.haloEnabled,draft.haloColor,enabled,
   {draft=draft.copy(haloEnabled=it)},{draft=draft.copy(haloColor=it)})
  StyleChoice("Brillo del nombre",draft.nameEnabled,draft.nameColor,enabled,
   {draft=draft.copy(nameEnabled=it)},{draft=draft.copy(nameColor=it)})
  message?.let{Text(it,fontSize=12.sp,color=if(failed)colors.error else colors.primary)}
  if(failed)TextButton(onClick={retry++}){Text("Reintentar")}
  Button(enabled=enabled,onClick={
   saving=true;message=null
   scope.launch {
    try{repository.save(draft);message="Estilo Plus guardado."}
    catch(e:CancellationException){throw e}
    catch(_:Exception){message="No se pudo guardar. Comprueba tu acceso Plus.";failed=true;active=false}
    finally{saving=false}
   }
  },modifier=Modifier.fillMaxWidth()) {Text(if(saving)"Guardando…" else "Guardar estilo Plus")}
 }
}
@Composable
private fun StyleChoice(label:String,checked:Boolean,color:PlusProfileColor,enabled:Boolean,onEnabled:(Boolean)->Unit,onColor:(PlusProfileColor)->Unit) {
 Column(Modifier.fillMaxWidth().selectableGroup()) {
  Row(verticalAlignment=Alignment.CenterVertically) {
   Text(label,Modifier.weight(1f),fontSize=13.sp,color=MaterialTheme.colorScheme.primary)
   Switch(checked=checked,onCheckedChange=onEnabled,enabled=enabled)
  }
  PlusProfileColor.entries.chunked(3).forEach { row->
   Row(Modifier.fillMaxWidth()) {
    row.forEach { option->
     Column(Modifier.weight(1f).selectable(selected=option==color,enabled=enabled,role=Role.RadioButton,onClick={onColor(option)})
      .padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
      Box(Modifier.size(28.dp).background(option.display().copy(alpha=if(enabled)1f else 0.35f),CircleShape)) {
       if(option==color)Text("✓",Modifier.align(Alignment.Center),color=if(LocalDarkTheme.current)Color.Black else Color.White,fontWeight=FontWeight.Bold)
      }
      Text(option.label,fontSize=10.sp,color=MaterialTheme.colorScheme.primary)
     }
    }
   }
  }
 }
}

@Composable
internal fun plusHaloColor(style: PlusProfileStyle?, fallback: Color): Color =
 if (style?.haloEnabled == true) { if(LocalDarkTheme.current) style.haloColor.dark else style.haloColor.light } else fallback
