package me.globalscore.app.features.matches

import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal data class LocalMatchTime(val date: String, val time: String, val zone: String) {
    val label: String get() = "$date · $time · $zone"
}

internal fun localInstant(instant: Instant?, zone: TimeZone = TimeZone.currentSystemDefault()): LocalMatchTime {
    if (instant == null) return LocalMatchTime("—", "—", "")
    val local = instant.toLocalDateTime(zone)
    val offset = zone.offsetAt(instant).toString()
    return LocalMatchTime(local.date.toString(), local.time.toString().take(5), if (offset == "Z") "UTC" else "UTC$offset")
}

internal fun Match.localTime(zone: TimeZone = TimeZone.currentSystemDefault()): LocalMatchTime {
    val instant = kickoff?.let { runCatching { Instant.parse(it) }.getOrNull() }
        ?: runCatching { Instant.parse("${date}T${time}:00-05:00") }.getOrNull()
    return localInstant(instant, zone)
}
