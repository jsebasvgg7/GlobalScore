package me.globalscore.game.career

data class CareerDate(val year: Int, val month: Int, val day: Int) {
    init { require(year in 1..9999 && month in 1..12 && day in 1..CareerCalendar.daysInMonth(year, month)) }
    val shortLabel: String get() = "${day.toString().padStart(2, '0')}/${month.toString().padStart(2, '0')}/${(year % 100).toString().padStart(2, '0')}"
    val label: String get() = "${day.toString().padStart(2, '0')} ${CareerCalendar.monthNames[month - 1].take(3)}, $year"
    fun ageOn(date: CareerDate): Int = date.year - year - if (
        date.month < month || (date.month == month && date.day < day)
    ) 1 else 0

    companion object {
        private val isoPattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

        fun parseIso(value: String): CareerDate {
            require(isoPattern.matches(value))
            return CareerDate(value.substring(0, 4).toInt(), value.substring(5, 7).toInt(), value.substring(8).toInt())
        }
    }
}

data class CareerMonth(val year: Int, val month: Int) {
    init { require(year in 1..9999 && month in 1..12) }
    val title: String get() = CareerCalendar.monthNames[month - 1].uppercase()
    val firstWeekday: Int get() {
        val previousYear = year - 1
        val days = 365L * previousYear + previousYear / 4 - previousYear / 100 + previousYear / 400 +
            (1 until month).sumOf { CareerCalendar.daysInMonth(year, it) }
        return ((days + 1) % 7).toInt()
    }
    val cells: List<Int?> get() {
        val count = CareerCalendar.daysInMonth(year, month)
        return List(((firstWeekday + count + 6) / 7) * 7) { index ->
            (index - firstWeekday + 1).takeIf { it in 1..count }
        }
    }
    fun shifted(delta: Int): CareerMonth {
        val index = (year - 1) * 12 + month - 1 + delta
        require(index in 0 until 9999 * 12)
        return CareerMonth(index / 12 + 1, index % 12 + 1)
    }
}

object CareerCalendar {
    val monthNames = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    fun daysInMonth(year: Int, month: Int): Int {
        require(year in 1..9999 && month in 1..12)
        return when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }
    const val firstSeasonYear = 2026

    private fun weekday(date: CareerDate): Int =
        (CareerMonth(date.year, date.month).firstWeekday + date.day - 1) % 7

    fun leagueOpening(year: Int): CareerDate {
        val august20 = CareerDate(year, 8, 20)
        return august20.shift((6 - weekday(august20) + 7) % 7)
    }

    fun leagueClosing(year: Int): CareerDate {
        val earliest = CareerDate(year + 1, 5, 14)
        return (0..4).map { earliest.shift(it) }.first { weekday(it) in listOf(5, 6, 0) }
    }

    fun kopaFinal(year: Int): CareerDate {
        val may31 = CareerDate(year + 1, 5, 31)
        return may31.shift(-((weekday(may31) + 1) % 7))
    }

    fun leagueDate(round: Int, totalRounds: Int, year: Int = firstSeasonYear): CareerDate {
        require(totalRounds in setOf(13, 26) && round in 0 until totalRounds)
        val closing = leagueClosing(year)
        if (round == totalRounds - 1) return closing
        val opening = leagueOpening(year)
        val spanWeeks = (opening.daysUntil(closing) + 3) / 7
        val extraWeeks = listOf(3, 6, 9).count { it <= round }
        val week = ((spanWeeks - 3) * round + (totalRounds - 1) / 2) / (totalRounds - 1) + extraWeeks
        val weekendOffset = when (round % 3) {
            1 -> 1
            2 -> -1
            else -> 0
        }
        return opening.shift(week * 7 + weekendOffset)
    }

    fun kopaDate(stage: Int, year: Int = firstSeasonYear): CareerDate {
        require(stage in 0..9)
        val closing = CareerDate(year + 1, 5, 14)
        val span = closing.daysUntil(kopaFinal(year))
        return closing.shift(1 + stage * (span - 1) / 9)
    }

    internal fun order(date: CareerDate): Int = date.year * 10000 + date.month * 100 + date.day

    private val continentalDates by lazy {
        (firstSeasonYear until firstSeasonYear + CareerRules.maxSeasons).flatMap { year ->
            listOf(13, 26).map { rounds -> (year to rounds) to computeParallelKopaDates(year, rounds) }
        }.toMap()
    }

    internal fun parallelKopaDates(year: Int, totalRounds: Int): List<CareerDate> =
        continentalDates[year to totalRounds] ?: computeParallelKopaDates(year, totalRounds)

    private fun computeParallelKopaDates(year: Int, totalRounds: Int): List<CareerDate> {
        val opening = leagueOpening(year)
        val domestic = (0 until totalRounds).map { leagueDate(it, totalRounds, year) }.toMutableList()
        listOf(3, 6, 9, 12).forEach { round ->
            val league = leagueDate(round, totalRounds, year)
            domestic += league.shift(-3)
            if (round < 12) domestic += league.shift(-6)
        }
        fun distance(date: CareerDate) = opening.daysUntil(date)
        val reserved = domestic.map(::distance).toMutableList()
        val final = kopaFinal(year)
        reserved += distance(final)
        val windows = listOf(
            9 to 14, 10 to 5, 10 to 26, 11 to 16, 12 to 7, 1 to 18,
            2 to 22, 3 to 15, 4 to 19
        )
        return windows.map { (month, day) ->
            val yearOfRound = if (month < 8) year + 1 else year
            val nominal = CareerDate(yearOfRound, month, day)
            val candidates = (-9..9).map { nominal.shift(it) }
                .sortedWith(compareBy<CareerDate> { if (weekday(it) == 3) 0 else 1 }
                    .thenBy { kotlin.math.abs(distance(it) - distance(nominal)) })
            candidates.first { date -> reserved.all { kotlin.math.abs(it - distance(date)) >= 3 } }
                .also { reserved += distance(it) }
        } + final
    }

    private fun cupReturnDate(season: Season, round: Int): CareerDate {
        val league = leagueDate(round, season.totalRounds, season.startYear)
        val continental = if (season.kopa?.parallel == true) season.parallelKopaDates else emptyList()
        return listOf(-3, -2, -4).asSequence().map { league.shift(it) }.first { it !in continental }
    }

    private fun continentalReturnDate(season: Season, stage: Int): CareerDate {
        val dates = season.parallelKopaDates
        val first = dates[stage]
        val next = dates[stage + 1]
        val year = season.startYear
        val domestic = (0 until season.totalRounds).map { leagueDate(it, season.totalRounds, year) } +
            CareerCup.leagueRounds.flatMap { round ->
                val league = leagueDate(round, season.totalRounds, year)
                when {
                    round == CareerCup.leagueRounds.last() -> listOf(league.shift(-3))
                    season.cup?.interleaved == true -> listOf(league.shift(-6), cupReturnDate(season, round + 1))
                    else -> listOf(league.shift(-6), league.shift(-3))
                }
            }
        return (3 until first.daysUntil(next) - 2).map { first.shift(it) }
            .filter { it !in domestic }
            .minBy { kotlin.math.abs(first.daysUntil(it) - 14) }
    }

    internal fun previousDate(season: Season, fixture: Fixture): CareerDate = when {
        fixture.kopaStage != null -> when {
            season.kopa?.parallel == true && fixture.cupLeg == 2 -> continentalReturnDate(season, fixture.kopaStage)
            season.kopa?.parallel == true -> season.parallelKopaDates[fixture.kopaStage]
            else -> kopaDate(fixture.kopaStage, season.startYear)
        }
        fixture.cupStage != null && fixture.cupLeg == 2 && season.cup?.interleaved == true -> cupReturnDate(season, fixture.round)
        fixture.cupStage != null -> leagueDate(fixture.round, season.totalRounds, season.startYear).shift(if (fixture.cupLeg == 1) -6 else -3)
        season.kopa?.parallel == false && fixture.round == season.totalRounds - 1 ->
            CareerDate(season.startYear + 1, 5, 14)
        else -> leagueDate(fixture.round, season.totalRounds, season.startYear)
    }

    private fun slot(fixture: Fixture): String = when {
        fixture.kopaStage != null -> "kopa:${fixture.kopaStage}:${fixture.cupLeg ?: 0}"
        fixture.cupStage != null -> "cup:${fixture.cupStage}:${fixture.cupLeg ?: 0}"
        else -> "league:${fixture.round}"
    }

    internal fun datesToPreserve(season: Season, active: Boolean): Map<String, CareerDate> {
        val fixtures = season.fixtures.filter { it.involvesUser && it.round < season.round } +
            season.cupRounds.filter { it.results.isNotEmpty() }.map { it.fixtures.first() } +
            season.kopa?.rounds().orEmpty().filter { it.results.isNotEmpty() }.map { it.fixtures.first() } +
            listOfNotNull(if (active) season.nextBy(::previousDate) else null)
        return fixtures.associate { slot(it) to previousDate(season, it) }
    }

    internal fun schedule(season: Season): Map<String, CareerDate> {
        val domesticCup = season.cup?.let { cup ->
            CareerCup.leagueRounds.flatMapIndexed { stage, round ->
                if (cup.twoLegs && stage < CareerCup.leagueRounds.lastIndex) {
                    listOf(
                        Fixture(round, 0, 1, 0, cupStage = stage, cupLeg = 1),
                        Fixture(round + if (cup.interleaved) 1 else 0, 1, 0, 0, cupStage = stage, cupLeg = 2)
                    )
                } else listOf(Fixture(round, 0, 1, 0, cupStage = stage))
            }
        }.orEmpty()
        val continentalCup = season.kopa?.let { kopa ->
            (0..9).flatMap { stage ->
                val round = season.totalRounds + stage
                if (kopa.twoLegs && stage in 6..8) {
                    listOf(
                        Fixture(round, 0, 1, 0, kopaStage = stage, cupLeg = 1),
                        Fixture(round, 1, 0, 0, kopaStage = stage, cupLeg = 2)
                    )
                } else listOf(Fixture(round, 0, 1, 0, kopaStage = stage))
            }
        }.orEmpty()
        val fixtures = season.fixtures.filter { it.involvesUser } + domesticCup + continentalCup
        val pending = fixtures.filter { slot(it) !in season.previousMatchDates }.map { fixture ->
            val preferred = previousDate(season, fixture)
            val date = if (season.kopa?.parallel == false && fixture.kopaStage != null && fixture.cupLeg == 2)
                preferred.shift(1) else preferred
            slot(fixture) to date
        }.sortedBy { (_, date) -> order(date) }

        var earliest = season.previousMatchDates.values.maxByOrNull(::order)?.shift(4) ?: leagueOpening(season.startYear)
        return buildMap {
            putAll(season.previousMatchDates)
            pending.forEach { (key, preferred) ->
                val date = maxOf(earliest, preferred, compareBy(::order))
                put(key, date)
                earliest = date.shift(4)
            }
        }
    }

    fun date(season: Season, fixture: Fixture): CareerDate =
        season.matchDates[slot(fixture)] ?: previousDate(season, fixture)

    private fun CareerDate.shift(days: Int): CareerDate {
        var month = CareerMonth(year, this.month)
        var day = this.day + days
        while (day < 1) {
            month = month.shifted(-1)
            day += daysInMonth(month.year, month.month)
        }
        while (day > daysInMonth(month.year, month.month)) {
            day -= daysInMonth(month.year, month.month)
            month = month.shifted(1)
        }
        return CareerDate(month.year, month.month, day)
    }

    internal fun daysBetween(start: CareerDate, end: CareerDate): Int =
        if (order(end) >= order(start)) start.daysUntil(end) else 0

    private fun CareerDate.daysUntil(end: CareerDate): Int {
        var month = CareerMonth(year, this.month)
        var days = end.day - day
        while (month.year != end.year || month.month != end.month) {
            days += daysInMonth(month.year, month.month)
            month = month.shifted(1)
        }
        return days
    }

    fun currentMonth(season: Season): CareerMonth {
        val date = season.next?.let { date(season, it) }
            ?: season.matchDates.values.maxBy(::order)
        return CareerMonth(date.year, date.month)
    }
    fun results(season: Season): Map<String, CupResult> =
        (season.results.map { CupResult(it) } + season.cup?.results.orEmpty() + season.kopa?.results.orEmpty())
            .associateBy { it.score.fixtureId }

    fun fixtures(season: Season, month: CareerMonth, pendingOnly: Boolean = false): List<Fixture> {
        val kopaRounds = season.kopa?.rounds().orEmpty()
        val cupRounds = season.cupRounds
        val played = if (pendingOnly) results(season) else emptyMap()
        return (season.fixtures + cupRounds.flatMap { it.fixtures } + kopaRounds.flatMap { it.fixtures }).filter { fixture ->
            val date = date(season, fixture)
            (fixture.home == 0 || fixture.away == 0) && date.year == month.year && date.month == month.month &&
                (!pendingOnly || (fixture.id !in played && (fixture.kopaStage != null || fixture.round >= season.round)))
        }.sortedBy { order(date(season, it)) }
    }
}
