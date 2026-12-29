package me.globalscore.game.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import globalscore.game.generated.resources.Res
import globalscore.game.generated.resources.kopa_kiryx
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun KopaMatchAssistant(seed: Int, goalsFor: Int, goalsAgainst: Int, scale: Float) {
    Row(
        Modifier.width((362 * scale).dp).heightIn(min = (64 * scale).dp)
            .clip(CareerTicketShape(9 * scale, 7 * scale)).background(FlowPale)
            .padding(horizontal = (17 * scale).dp, vertical = (7 * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((12 * scale).dp)
    ) {
        Image(painterResource(Res.drawable.kopa_kiryx), null, Modifier.size((36 * scale).dp, (38 * scale).dp))
        Column(Modifier.weight(1f)) {
            Text("Kiryx · asistente", color = FlowPurple, fontSize = (17 * scale).sp,
                lineHeight = (21 * scale).sp, fontWeight = FontWeight.Bold)
            Text(kiryxMatchPhrase(seed, goalsFor, goalsAgainst), color = FlowPurple,
                fontSize = (14 * scale).sp, lineHeight = (18 * scale).sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal fun kiryxMatchPhrase(seed: Int, goalsFor: Int, goalsAgainst: Int): String {
    val phrases = when {
        goalsFor > goalsAgainst -> leadingPhrases
        goalsFor < goalsAgainst -> trailingPhrases
        else -> levelPhrases
    }
    val index = (seed.mod(phrases.size) + goalsFor + goalsAgainst).mod(phrases.size)
    return phrases[index]
}

private val leadingPhrases = listOf(
    "Vamos arriba. Cuida la salida.",
    "La ventaja es nuestra. Mantén el orden.",
    "El marcador nos sonríe. Sigue creando.",
    "Tenemos ventaja. Haz correr el balón.",
    "Protege la ventaja con posesiones largas.",
    "Vamos ganando. Cierra el carril central.",
    "Arriba en el marcador. Presiona en bloque.",
    "Con ventaja, elige cuándo acelerar.",
    "Vamos por delante. Que no nos partan.",
    "La ventaja nos da margen para tocar.",
    "Nos favorece el resultado. Ofrece apoyos.",
    "Si vamos arriba, no regales la segunda jugada.",
    "Con ventaja, guarda a alguien detrás del balón.",
    "Estamos arriba. Cambia de lado si te cierran.",
    "El marcador ayuda. Sigue ganando los duelos.",
    "Tenemos ventaja. Vigila la espalda de los defensas.",
    "Vamos por delante. Sal con pases sencillos.",
    "Con el marcador a favor, cabeza fría en el área.",
    "La ventaja se cuida desde el primer pase.",
    "Estamos arriba. Orden antes de salir rápido.",
    "Nos toca gestionar la ventaja con calma.",
    "Vamos ganando. Lleva el juego hacia las bandas.",
    "El resultado es nuestro. Mantén las líneas juntas.",
    "Con ventaja, busca el siguiente gol cuando haya espacio."
)

private val levelPhrases = listOf(
    "Está parejo. Busca espacios.",
    "Seguimos empatados. Mueve el balón.",
    "Con el empate, prueba por la otra banda.",
    "Todo igual. Un pase entre líneas puede abrirlo.",
    "Nadie manda aún. Gana la segunda jugada.",
    "El empate sigue. Intenta atraer antes de soltar.",
    "Está igualado. Ataca el espacio, no al rival.",
    "Nadie tiene ventaja. Prueba una pared.",
    "Seguimos igual. Que el balón viaje más rápido.",
    "Con el marcador igualado, busca un apoyo de cara.",
    "Empate. Una llegada desde atrás puede abrirlo.",
    "Sigue parejo. Alterna pases cortos y largos.",
    "Todo igual. Dale amplitud a la jugada.",
    "Hay empate. Prueba un cambio de ritmo.",
    "Estamos a la par. Anticipa el rebote.",
    "El marcador sigue igual. Pide un desmarque.",
    "Empatados. Recupera y juega hacia delante.",
    "Está parejo. Un robo en campo rival suma.",
    "Seguimos a la par. Evita forzar el último pase.",
    "Sin ventaja. No pierdas el centro al atacar.",
    "El empate deja todo abierto. Busca al jugador libre.",
    "A igualdad de goles, vale una buena transición.",
    "Está igualado. Abre el juego con dos apoyos.",
    "Empatamos. Pisa el área con gente llegando."
)

private val trailingPhrases = listOf(
    "Vamos por detrás. Hay que generar más.",
    "Toca remontar. Busca un pase vertical.",
    "Perdemos. Presiona con un compañero cerca.",
    "Estamos abajo. Abre el campo para entrar.",
    "Por detrás, mete más llegadas al área.",
    "Hay que recortar. Busca un remate claro.",
    "El marcador aprieta. Ataca con apoyos.",
    "Abajo en el marcador. Sorprende por fuera.",
    "Necesitamos gol. Busca al que llega de cara.",
    "Vamos perdiendo. Evita rifar la posesión.",
    "Toca reaccionar. Recupera más arriba.",
    "Nos falta gol. Prueba un cambio de frente.",
    "Vamos detrás. Acelera al recuperar.",
    "El resultado exige más profundidad.",
    "Hay que recortar. Prueba el pase atrás en el área.",
    "Por detrás, combina rápido cerca del área.",
    "Toca buscar el gol. Ataca el segundo palo.",
    "Estamos abajo. Un desmarque puede romper la línea.",
    "Vamos perdiendo. Ve por el próximo gol.",
    "Nos toca perseguir el marcador. Anticipa el despeje.",
    "Hay que descontar. Pon a prueba al portero.",
    "Nos falta una llegada limpia para reaccionar.",
    "Con el marcador en contra, prueba una presión corta.",
    "Toca remontar. Atrévete a probar desde media distancia."
)
