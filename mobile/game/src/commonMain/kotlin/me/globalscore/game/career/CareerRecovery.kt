package me.globalscore.game.career

object CareerCopyRules {
    fun sameContent(a: CareerBook, b: CareerBook): Boolean = a.seasons == b.seasons && a.markets == b.markets
    fun summary(book: CareerBook): String = if (book.seasons.isEmpty()) "Sin carreras" else
        book.seasons.joinToString(" · ") { season ->
            "${season.userClub.squad.team.name}: ${when { season.finished -> "finalizada"; season.leagueFinished -> "KOPA · ${season.nextRoundLabel}"; else -> "jornada ${season.round + 1}/${season.totalRounds}" }}" +
                (season.active?.let { ", partido ${it.tick * 5}′" } ?: "")
        }
}

class CareerRecovery(private val workspace: CareerWorkspace) {
    suspend fun restore(owner: String, current: CareerBook, recovered: CareerBook,
                        install: suspend (CareerBook) -> Unit): Boolean {
        if (CareerCopyRules.sameContent(current, recovered)) return false
        require(recovered.seasons.isNotEmpty()) { "La copia no contiene carreras." }
        workspace.archive(owner, current)
        workspace.recoveryPending(owner, true)
        install(recovered.copy(
            marketFormat = current.marketFormat || recovered.marketFormat,
            calendarMarketFormat = current.calendarMarketFormat || recovered.calendarMarketFormat
        ))
        return true
    }
}
