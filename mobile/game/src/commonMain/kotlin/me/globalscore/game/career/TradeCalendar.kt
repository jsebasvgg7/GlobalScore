package me.globalscore.game.career

import me.globalscore.game.data.KopaCatalog

data class TradeWindow(val start: CareerDate, val end: CareerDate, val label: String) {
    operator fun contains(date: CareerDate) = CareerCalendar.order(date) in CareerCalendar.order(start)..CareerCalendar.order(end)
}

object TradeCalendar {
    fun windows(season: Season): List<TradeWindow> {
        val year = season.startYear
        return listOf(
            TradeWindow(CareerDate(year, 7, 1), CareerDate(year, 8, 31), "Verano"),
            TradeWindow(CareerDate(year + 1, 1, 1), CareerDate(year + 1, 2, 1), "Invierno")
        )
    }

    fun date(book: CareerBook, season: Season): CareerDate {
        val results = CareerCalendar.results(season)
        val fixtures = season.fixtures + season.cupRounds.flatMap { it.fixtures } + season.kopa?.rounds().orEmpty().flatMap { it.fixtures }
        val completed = fixtures.asSequence().filter { it.involvesUser && it.id in results }
            .map { CareerCalendar.date(season, it) }.maxByOrNull(CareerCalendar::order)
        val summer = windows(season).first().start
        val end = CareerDate(season.startYear + 1, 6, 30)
        val stored = book.markets[season.careerId]?.calendarDate?.takeIf {
            CareerCalendar.order(it) in CareerCalendar.order(summer)..CareerCalendar.order(end)
        }
        return listOfNotNull(summer, completed, stored).maxBy(CareerCalendar::order)
    }

    fun window(season: Season, date: CareerDate): TradeWindow? = windows(season).firstOrNull { date in it }

    internal fun saleWindow(book: CareerBook, season: Season): TradeWindow? {
        if (season.userClub.teamId == null || season.finished || season.active != null || !book.isLatestSeason(season)) return null
        return window(season, date(book, season))
    }

    fun checkpoint(book: CareerBook, season: Season): CareerDate? {
        val fixture = season.next ?: return null
        val winter = windows(season).last().start
        val current = date(book, season)
        val target = CareerCalendar.date(season, fixture)
        return winter.takeIf {
            CareerCalendar.order(current) < CareerCalendar.order(winter) &&
                CareerCalendar.order(target) >= CareerCalendar.order(winter)
        }
    }

    fun open(book: CareerBook, catalog: KopaCatalog, date: CareerDate): CareerBook {
        val season = requireNotNull(book.selected)
        require(!season.finished && season.active == null && book.isLatestSeason(season))
        val window = requireNotNull(window(season, date))
        val current = book.markets[season.careerId]
        if (current?.windowStart == window.start && current.offersGenerated && current.rivalsProcessed) return book
        val market = (if (current?.windowStart == window.start) current else
            CareerMarket.prepare(season, catalog, current, window.start, betweenSeasons = false)
                .copy(calendarDate = date, windowStart = window.start))
        return finishOpening(book, season, market, window.start)
    }

    fun nextSeason(book: CareerBook, catalog: KopaCatalog): CareerBook {
        val previous = requireNotNull(book.selected)
        val opening = CareerDate(previous.startYear + 1, 7, 1)
        val next = CareerRules.nextSeason(CareerMarket.open(book, catalog, opening), catalog)
        val market = next.markets.getValue(previous.careerId).copy(calendarDate = opening, windowStart = opening)
        return finishOpening(next, requireNotNull(next.selected), market, opening)
    }

    private fun finishOpening(book: CareerBook, season: Season, market: CareerMarket, window: CareerDate): CareerBook {
        val (renewed, updatedSeason) = market.renewRivals(season, window)
        val ready = renewed.generateOffers(requireNotNull(season.userClub.teamId), window, season.seed)
        return book.copy(
            seasons = book.seasons.map { if (it.id == updatedSeason.id) updatedSeason else it },
            markets = book.markets + (season.careerId to ready), marketFormat = true, calendarMarketFormat = true
        )
    }
}
