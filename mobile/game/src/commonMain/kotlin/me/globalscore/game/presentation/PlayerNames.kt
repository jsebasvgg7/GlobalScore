package me.globalscore.game.presentation

fun playerDisplayName(name: String): String {
    val normalized = name.trim().replace(Regex("\\s+"), " ")
    val alias = when (normalized) {
        "Vinícius Júnior" -> "Vinícius"
        "Luiz Júnior" -> "Luiz Júnior"
        "Ruiz de Galarreta" -> "Galarreta"
        "Raúl García de Haro" -> "García de Haro"
        "Iñaki Williams" -> "I. Williams"
        "Nico Williams" -> "N. Williams"
        else -> null
    }
    if (alias != null) return alias
    val parts = normalized.split(' ')
    var first = parts.lastIndex
    val particles = setOf("de", "del", "da", "dos", "van", "von", "el", "lo")
    while (first > 0 && parts[first - 1].lowercase() in particles) first--
    return parts.drop(first).joinToString(" ")
}
