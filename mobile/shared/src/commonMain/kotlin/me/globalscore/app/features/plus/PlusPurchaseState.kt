package me.globalscore.app.features.plus

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun isFulfilledPlusPurchase(payment: JsonObject): Boolean =
    payment["status"]?.jsonPrimitive?.contentOrNull == "APPROVED" &&
        payment["environment"]?.jsonPrimitive?.contentOrNull == "prod" &&
        !payment["fulfilled_at"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()

internal fun hasWelcomedPlusPurchase(history: String?, reference: String): Boolean =
    reference in history.orEmpty().split("|")

internal fun recordWelcomedPlusPurchase(history: String?, reference: String): String =
    (history.orEmpty().split("|").filter { it.isNotBlank() } + reference).distinct().joinToString("|")

internal fun canWelcomePlusPurchase(history: String?, reference: String, active: Boolean, refreshedReference: String?): Boolean =
    active && refreshedReference == reference && !hasWelcomedPlusPurchase(history, reference)

internal fun plusPurchaseAccessLabel(active: Boolean, loaded: Boolean, error: Boolean): String? = when {
    active -> "Plus activo"
    error -> "Acceso sin verificar"
    !loaded -> "Verificando Plus…"
    else -> null
}
