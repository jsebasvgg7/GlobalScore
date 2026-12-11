package me.globalscore.app.features.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler

internal const val LegalVersion = "2026-12-07"

internal const val LegalDate = "7 de diciembre de 2026"

internal val LegalTermsParagraphs = listOf(
    "GlobalScore es una plataforma de entretenimiento que permite registrar pronósticos deportivos, consultar resultados y participar en clasificaciones. Estos términos explican las condiciones de uso, las responsabilidades sobre tu cuenta y el funcionamiento de GlobalScore Plus. También puedes utilizar las funciones de perfil, logros y Libreta Futbolera. Actualmente no se ofrecen premios ni recompensas económicas. Los puntos y logros no representan dinero, no pueden retirarse y no constituyen una promesa de premios futuros.",
    "Para crear una cuenta debes tener 18 años o más, proporcionar información veraz y utilizar únicamente tu propia cuenta. Protege tus credenciales y comunica cualquier acceso no autorizado al correo de contacto indicado al final de este documento. No compartas contraseñas ni códigos de acceso con soporte.",
    "Con el acceso gratuito puedes crear y editar predicciones hasta 30 minutos antes del inicio del partido. Con Plus activo, puedes hacerlo hasta el inicio. El cierre se determina mediante la hora del servidor y el horario registrado del partido. Los puntos se calculan según las reglas de cada modalidad y los resultados registrados; si un resultado se corrige, la clasificación puede actualizarse. Las probabilidades son orientativas y no garantizan aciertos.",
    "GlobalScore ofrece funciones gratuitas y un plan opcional Plus. Mientras esté activo, Plus permite editar predicciones hasta el inicio del partido, consultar probabilidades y personalizar el nombre y el borde del perfil. Comprar Plus no garantiza puntos, posiciones ni resultados deportivos. Antes de iniciar el pago se muestran el precio, la duración y la disponibilidad del plan. Los detalles de la compra se describen en las condiciones de pagos, cancelaciones y reembolsos.",
    "Comparte únicamente contenido que tengas derecho a utilizar y respeta a los demás participantes. No suplantes personas, publiques contenido ilícito, acoses, automatices predicciones para manipular la competencia ni intentes alterar resultados o acceder sin permiso a datos o sistemas. Otros participantes pueden consultar la información visible en perfiles, clasificaciones y salas según cada función.",
    "Ante un incumplimiento podemos investigar lo ocurrido, restringir acciones o suspender una cuenta mediante medidas proporcionales al caso. Puedes solicitar una revisión por correo. Estas medidas no eliminan los derechos derivados de una compra ni permiten retener un pago en contra de la ley.",
    "El servicio puede verse afectado por mantenimiento, fallos o cambios en los horarios deportivos. Si una incidencia afecta una compra o el acceso contratado, comunícala para su revisión y solución conforme a tus derechos. Informaremos en el servicio los cambios materiales de estas condiciones y, cuando corresponda, solicitaremos una nueva aceptación. Los cambios no modificarán retroactivamente las condiciones de una compra ya realizada.",
    "Estas condiciones se interpretan conforme a la legislación colombiana y no limitan los derechos irrenunciables del consumidor. Puedes enviar consultas y reclamaciones al correo de contacto o acudir a la Superintendencia de Industria y Comercio por los canales y procedimientos aplicables.",
    "GlobalScore es administrado por John Sebastian Vega Gonzalez, en Turbaco, Bolívar, Colombia. Para consultas, solicitudes o reclamaciones relacionadas con el servicio, escribe a globalscore.oficial@gmail.com.",
)


@Composable
internal fun LegalLinks(contentColor: Color = MaterialTheme.colorScheme.primary) {
    val uriHandler = LocalUriHandler.current
    Column {
        listOf(
            "terminos" to "Términos y condiciones",
            "privacidad" to "Política de privacidad",
            "pagos" to "Pagos, cancelaciones y reembolsos",
        ).forEach { (path, title) ->
            TextButton(onClick = { uriHandler.openUri("https://globalscore.me/legal/$path") }) {
                Text(title, color = contentColor)
            }
        }
    }
}
