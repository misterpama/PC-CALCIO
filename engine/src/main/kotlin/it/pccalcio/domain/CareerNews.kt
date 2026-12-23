package it.pccalcio.domain

enum class NewsCategory { MARKET, SUSPENSIONS, INJURIES }

enum class MarketNewsAction { PURCHASED, BID_PLACED, BID_ACCEPTED }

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
)

internal class NewsFeed(records: List<CareerNews> = emptyList()) {
    val records = records.toList()

    init {
        require(records.size <= MAX_RECORDS)
    }

    fun view(category: NewsCategory): List<CareerNews> = records.filter { it.category == category }

    fun transfer(record: TransferRecord, action: MarketNewsAction): NewsFeed {
        val sellerFirst = action == MarketNewsAction.BID_ACCEPTED
        val club = if (sellerFirst) record.sellingClub else record.buyingClub
        val other = if (sellerFirst) record.buyingClub else record.sellingClub
        val item = CareerNews(NewsCategory.MARKET, record.matchday, club, record.player.name,
            other, record.price, marketAction = action)
        return append(record.matchday, listOf(item))
    }

    fun afterMatch(match: PlayedLeagueMatch, before: SeasonSquads, after: SeasonSquads): NewsFeed {
        val day = match.fixture.matchday
        val items = buildList {
            for (club in after.clubIds) {
                val old = before.roster(club).associateBy(SeasonPlayer::id)
                for (player in after.roster(club)) {
                    val absence = player.absence ?: continue
                    if (old.getValue(player.id).absence == absence) continue
                    val category = if (absence.cause == AbsenceCause.INJURY) NewsCategory.INJURIES else NewsCategory.SUSPENSIONS
                    add(CareerNews(category, day, club, player.name, absence = absence.cause, duration = absence.duration))
                }
            }
        }
        return append(day, items)
    }

    private fun append(day: Int, items: List<CareerNews>): NewsFeed =
        NewsFeed((records.filter { it.matchday + 2 >= day } + items).take(MAX_RECORDS))

    companion object {
        const val MAX_RECORDS = 79
    }
}
