package it.pccalcio.domain

internal object WeeklyAvailability {
    fun apply(day: Int, squads: SeasonSquads, news: NewsFeed, random: GameRandom): Pair<SeasonSquads, NewsFeed> {
        var updated = squads
        val injuries = buildList {
            for (club in squads.clubIds.sorted()) {
                val roster = squads.roster(club)
                if (roster.count { it.absence == null } <= roster.size / 2 + 2 || random.bounded(6) != 0) continue
                val starter = random.bounded(10) < 7
                val player = (1..10).firstNotNullOfOrNull {
                    val position = if (starter) 1 + random.bounded(11)
                    else 12 + random.bounded((roster.size - 11).coerceAtLeast(0))
                    roster.firstOrNull { it.position == position && it.absence == null && (!starter || it.accumulatedYellows < 5) }
                } ?: continue
                val duration = 1 + random.bounded(2) + (if (random.bounded(10) == 0) 1 else 0) +
                    (if (random.bounded(30) == 0) 3 else 0)
                updated = updated.addInjury(club, player.id, PlayerAbsence(AbsenceCause.INJURY, day - 1, duration))
                if (player.transferValue?.let { it > NewsFeed.NEWS_VALUATION } == true) {
                    add(CareerNews(NewsCategory.INJURIES, day, club, player.name,
                        absence = AbsenceCause.INJURY, duration = duration, injuryContext = InjuryContext.TRAINING))
                }
            }
        }
        val recovered = updated.recoverAfterMatchday(day)
        return recovered to news.append(injuries).suspensions(day, recovered)
    }
}
