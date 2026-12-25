package it.pccalcio.domain

enum class NewsCategory { MARKET, SUSPENSIONS, INJURIES }

enum class MarketNewsAction { PURCHASED, BID_PLACED, BID_ACCEPTED, LISTED, BID_REJECTED }

enum class InjuryContext { MATCH, TRAINING }

data class CareerNews(
    val category: NewsCategory,
    val matchday: Int,
    val clubId: Int,
    val playerName: String?,
    val relatedClubId: Int? = null,
    val amount: Long? = null,
    val absence: AbsenceCause? = null,
    val duration: Int? = null,
    val marketAction: MarketNewsAction? = null,
    val injuryContext: InjuryContext? = null,
) {
    init {
        require(injuryContext == null || category == NewsCategory.INJURIES)
    }
}

internal class NewsFeed(records: List<CareerNews> = emptyList()) {
    val records = records.toList()

    init {
        require(records.size <= MAX_RECORDS)
    }

    fun view(category: NewsCategory): List<CareerNews> = records.filter { it.category == category }

    fun transfer(record: TransferRecord, action: MarketNewsAction): NewsFeed {
        val sellerFirst = action == MarketNewsAction.BID_ACCEPTED || action == MarketNewsAction.BID_REJECTED
        val club = if (sellerFirst) record.sellingClub else record.buyingClub
        val other = if (sellerFirst) record.buyingClub else record.sellingClub
        val item = CareerNews(NewsCategory.MARKET, record.matchday, club, record.player.name,
            other, record.price, marketAction = action)
        return append(listOf(item))
    }

    fun listing(day: Int, listing: MarketListing, player: SeasonPlayer, action: MarketNewsAction): NewsFeed =
        append(listOf(CareerNews(NewsCategory.MARKET, day, listing.sellingClub, player.name,
            amount = listing.askingPrice, marketAction = action)))

    fun afterMatch(match: PlayedLeagueMatch, squads: SeasonSquads): NewsFeed {
        val day = match.fixture.matchday
        val items = buildList {
            for (booking in match.outcome.bookings) {
                val cause = when (booking.card) {
                    Card.YELLOW -> continue
                    Card.RED -> AbsenceCause.RED_CARD
                    Card.DOUBLE_YELLOW -> AbsenceCause.DOUBLE_YELLOW
                }
                val player = squads.roster(booking.teamId).first { it.id == booking.playerId }
                add(CareerNews(NewsCategory.SUSPENSIONS, day, booking.teamId, player.name, absence = cause, duration = 1))
            }
            for (injury in match.outcome.injuries) {
                val player = squads.roster(injury.teamId).first { it.id == injury.playerId }
                if (player.transferValue?.let { it > NEWS_VALUATION } == true) {
                    add(CareerNews(NewsCategory.INJURIES, day, injury.teamId, player.name,
                        absence = AbsenceCause.INJURY, duration = injury.duration, injuryContext = InjuryContext.MATCH))
                }
            }
        }
        return append(items)
    }

    fun suspensions(day: Int, squads: SeasonSquads): NewsFeed = append(buildList {
        for (club in squads.clubIds.sorted()) {
            for (player in squads.roster(club)) {
                val absence = player.absence ?: continue
                if (absence.cause == AbsenceCause.ACCUMULATED_YELLOWS && absence.startRound == day - 1) {
                    add(CareerNews(NewsCategory.SUSPENSIONS, day, club, player.name,
                        absence = absence.cause, duration = absence.duration))
                }
            }
        }
    })

    fun afterMatchday(day: Int): NewsFeed = NewsFeed(records.filter { it.matchday + 1 >= day })

    internal fun append(items: List<CareerNews>): NewsFeed = NewsFeed((records + items).take(MAX_RECORDS))

    companion object {
        const val MAX_RECORDS = 79
        const val NEWS_VALUATION = 2_352_941_176.470588
    }
}
