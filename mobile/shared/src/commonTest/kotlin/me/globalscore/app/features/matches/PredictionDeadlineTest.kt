package me.globalscore.app.features.matches

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class PredictionDeadlineTest {
    private val kickoff = Instant.parse("2026-12-04T05:10:00Z")
    private val match = Match("test", "Liga", "AAA", "BBB", "00:10", "2026-12-04",
        null, null, null, null, null, null, null, false, kickoff.toString())

    @Test
    fun freeClosesExactlyThirtyMinutesBeforeKickoff() {
        val boundary = kickoff - 30.minutes
        assertEquals(boundary, match.deadlineInstant(boundary))
        assertFalse(match.isClosed(boundary - 1.milliseconds))
        assertTrue(match.isClosed(boundary))
    }

    @Test
    fun plusClosesAtKickoffAndExpiryRestoresFreeDeadline() {
        val plus = match.copy(plusUntil = kickoff + 60.minutes)
        assertEquals(kickoff, plus.deadlineInstant(kickoff - 1.milliseconds))
        assertFalse(plus.isClosed(kickoff - 1.milliseconds))
        assertTrue(plus.isClosed(kickoff))
        val expiring = match.copy(plusUntil = kickoff - 10.minutes)
        assertFalse(expiring.isClosed(kickoff - 11.minutes))
        assertTrue(expiring.isClosed(kickoff - 10.minutes))
    }

    @Test
    fun missingOrMalformedKickoffIsClosed() {
        assertTrue(match.copy(kickoff = null).isClosed(kickoff - 60.minutes))
        assertTrue(match.copy(kickoff = "invalid").isClosed(kickoff - 60.minutes))
    }
    @Test
    fun colombiaFixedOffsetFormatsClosureAcrossMidnight() {
        val zone = TimeZone.of("UTC-05:00")
        assertEquals("2026-12-03T23:40", (kickoff - 30.minutes).toLocalDateTime(zone).toString())
        assertEquals("2026-12-04T00:10", kickoff.toLocalDateTime(zone).toString())
    }

}
