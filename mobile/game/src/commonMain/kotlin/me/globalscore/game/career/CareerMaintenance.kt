package me.globalscore.game.career

object CareerMaintenanceRules {
    fun withoutCareer(book: CareerBook, expected: List<Season>): CareerBook {
        val careerId = expected.first().careerId
        require(book.careers[careerId] == expected) { "La carrera cambió. Revisa sus datos antes de eliminarla." }
        val remaining = book.seasons.filterNot { it.careerId == careerId }
        return book.copy(seasons = remaining, markets = book.markets - careerId, selectedId = if (book.selected?.careerId == careerId) remaining.lastOrNull()?.id else book.selectedId)
    }
}

class CareerMaintenance(private val workspace: CareerWorkspace) {
    suspend fun deleteCareer(owner: String, current: CareerBook, expected: List<Season>, install: suspend (CareerBook) -> Unit): Boolean {
        val next = CareerMaintenanceRules.withoutCareer(current, expected)
        val needsReview = workspace.checkpoint(owner) == null
        if (needsReview) workspace.recoveryPending(owner, true)
        install(next)
        return needsReview
    }
}
