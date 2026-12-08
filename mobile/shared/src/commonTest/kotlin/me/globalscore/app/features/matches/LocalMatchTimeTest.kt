package me.globalscore.app.features.matches

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Instant

class LocalMatchTimeTest {
    private val kickoff = Instant.parse("2026-12-04T05:10:00Z")

    @Test
    fun sameInstantConvertsDateAndTimeAcrossCountries() {
        val colombia = localInstant(kickoff, TimeZone.of("America/Bogota"))
        assertEquals("2026-12-04", colombia.date)
        assertEquals("00:10", colombia.time)
        val pacific = localInstant(kickoff, TimeZone.of("America/Los_Angeles"))
        assertEquals("2026-12-03", pacific.date)
        assertEquals("21:10", pacific.time)
        assertEquals("14:10", localInstant(kickoff, TimeZone.of("Asia/Tokyo")).time)
    }

    @Test
    fun daylightSavingDistinguishesRepeatedHours() {
        val zone = TimeZone.of("America/New_York")
        val before = localInstant(Instant.parse("2026-11-01T05:30:00Z"), zone)
        val after = localInstant(Instant.parse("2026-11-01T06:30:00Z"), zone)
        assertEquals("01:30", before.time)
        assertEquals("01:30", after.time)
        assertNotEquals(before.zone, after.zone)
    }

    @Test
    fun missingInstantDoesNotInventATime() {
        assertEquals("—", localInstant(null).time)
        assertEquals(localInstant(kickoff, TimeZone.currentSystemDefault()), localInstant(kickoff))
    }
}
