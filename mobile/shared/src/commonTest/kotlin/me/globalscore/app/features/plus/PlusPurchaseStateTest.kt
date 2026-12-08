package me.globalscore.app.features.plus

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class PlusPurchaseStateTest {
    @Test
    fun blocksPurchaseForActiveOrUnverifiedAccessAndAllowsExpiredAccess() {
        assertEquals("Plus activo", plusPurchaseAccessLabel(true, true, false))
        assertEquals("Verificando Plus…", plusPurchaseAccessLabel(false, false, false))
        assertEquals("Acceso sin verificar", plusPurchaseAccessLabel(false, true, true))
        assertNull(plusPurchaseAccessLabel(false, true, false))
    }

    @Test
    fun requiresApprovedFulfilledProductionPayment() {
        fun payment(status: String, environment: String, fulfilled: String?) = buildJsonObject {
            put("status", status)
            put("environment", environment)
            put("fulfilled_at", fulfilled)
        }
        assertFalse(isFulfilledPlusPurchase(payment("PENDING", "prod", "date")))
        assertFalse(isFulfilledPlusPurchase(payment("APPROVED", "prod", null)))
        assertFalse(isFulfilledPlusPurchase(payment("APPROVED", "test", "date")))
        for (status in listOf("DECLINED", "VOIDED", "ERROR")) {
            assertFalse(isFulfilledPlusPurchase(payment(status, "prod", "date")))
        }
        assertTrue(isFulfilledPlusPurchase(payment("APPROVED", "prod", "date")))
    }

    @Test
    fun waitsForRefreshedBenefitsOfTheConfirmedPurchase() {
        assertFalse(canWelcomePlusPurchase(null, "a", false, "a"))
        assertFalse(canWelcomePlusPurchase(null, "a", true, null))
        assertFalse(canWelcomePlusPurchase(null, "a", true, "b"))
        assertFalse(canWelcomePlusPurchase("a|b", "a", true, "a"))
        assertTrue(canWelcomePlusPurchase(null, "a", true, "a"))
    }

    @Test
    fun retainsEveryHandledReferenceAcrossNewPurchases() {
        val first = recordWelcomedPlusPurchase(null, "purchase-a")
        val second = recordWelcomedPlusPurchase(first, "purchase-b")
        assertTrue(hasWelcomedPlusPurchase(second, "purchase-a"))
        assertTrue(hasWelcomedPlusPurchase(second, "purchase-b"))
        assertFalse(hasWelcomedPlusPurchase(second, "purchase-c"))
        assertFalse(hasWelcomedPlusPurchase(null, "purchase-a"))
    }
}
