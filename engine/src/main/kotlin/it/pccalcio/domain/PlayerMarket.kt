package it.pccalcio.domain

data class MarketListing(val sellingClub: Int, val playerId: Int, val askingPrice: Long) {
    init {
        require(askingPrice > 0)
    }
}

data class TransferRecord(
    val matchday: Int,
    val sellingClub: Int,
    val buyingClub: Int,
    val player: SeasonPlayer,
    val price: Long,
)

enum class TransferIssue { SAME_CLUB, NO_PLAYER, BELOW_ASKING_PRICE, INSUFFICIENT_FUNDS, SQUAD_LIMIT, ALREADY_PURCHASED }

sealed interface TransferResult {
    data class Accepted(val market: PlayerMarket, val squads: SeasonSquads, val transfer: TransferRecord) : TransferResult
    data class Rejected(val issue: TransferIssue) : TransferResult
    data object Declined : TransferResult
}

class PlayerMarket(
    accounts: Map<Int, ClubFinance>,
    managedClubs: Set<Int>,
    purchasedOn: Map<Int, Int> = emptyMap(),
) {
    val accounts: Map<Int, ClubFinance> = accounts.toMap()
    internal val managedClubs = managedClubs.toSet()
    internal val purchasedOn = purchasedOn.toMap()

    init {
        require(this.accounts.keys.containsAll(this.managedClubs))
        require(this.purchasedOn.keys.all { it in this.managedClubs })
        require(this.purchasedOn.values.all { it in 1..34 })
    }

    internal fun withAccounts(changes: Map<Int, ClubFinance>): PlayerMarket {
        require(accounts.keys.containsAll(changes.keys))
        return PlayerMarket(accounts + changes, managedClubs, purchasedOn)
    }

    internal fun nextSeason(standings: List<LeagueStanding>): PlayerMarket = PlayerMarket(
        accounts + standings.associate { row ->
            row.clubId to accounts.getValue(row.clubId).copy(openingRankIndex = row.rank - 1)
        },
        managedClubs,
    )

    fun purchase(
        squads: SeasonSquads,
        matchday: Int,
        buyingClub: Int,
        listing: MarketListing,
        offer: Long,
    ): TransferResult {
        require(buyingClub in managedClubs && matchday in 1..34)
        val issue = when {
            purchasedOn[buyingClub] == matchday -> TransferIssue.ALREADY_PURCHASED
            squads.roster(buyingClub).size >= 37 -> TransferIssue.SQUAD_LIMIT
            offer < listing.askingPrice -> TransferIssue.BELOW_ASKING_PRICE
            else -> null
        }
        if (issue != null) return TransferResult.Rejected(issue)
        return execute(squads, matchday, listing.sellingClub, listing.playerId, buyingClub, offer, trackPurchase = true)
    }

    fun resolveSale(
        squads: SeasonSquads,
        matchday: Int,
        sellingClub: Int,
        playerId: Int,
        buyingClub: Int,
        offer: Long,
        accepted: Boolean,
    ): TransferResult {
        require(sellingClub in managedClubs && matchday in 1..34 && offer > 0)
        return if (!accepted) TransferResult.Declined
        else execute(squads, matchday, sellingClub, playerId, buyingClub, offer, trackPurchase = false)
    }

    private fun execute(
        squads: SeasonSquads,
        matchday: Int,
        seller: Int,
        playerId: Int,
        buyer: Int,
        price: Long,
        trackPurchase: Boolean,
    ): TransferResult {
        if (buyer == seller) return TransferResult.Rejected(TransferIssue.SAME_CLUB)
        val player = squads.roster(seller).firstOrNull { it.id == playerId }
            ?: return TransferResult.Rejected(TransferIssue.NO_PLAYER)
        if (squads.roster(buyer).size >= 38) return TransferResult.Rejected(TransferIssue.SQUAD_LIMIT)
        if (accounts.getValue(buyer).cash < price) return TransferResult.Rejected(TransferIssue.INSUFFICIENT_FUNDS)
        val updated = accounts.toMutableMap()
        if (buyer in managedClubs) {
            val account = accounts.getValue(buyer)
            updated[buyer] = account.copy(cash = account.cash - price, purchased = account.purchased + price)
        }
        if (seller in managedClubs) {
            val account = accounts.getValue(seller)
            updated[seller] = account.copy(cash = account.cash + price, sold = account.sold + price)
        }
        val counters = if (trackPurchase) purchasedOn + (buyer to matchday) else purchasedOn
        return TransferResult.Accepted(
            PlayerMarket(updated, managedClubs, counters),
            squads.transfer(seller, playerId, buyer),
            TransferRecord(matchday, seller, buyer, player, price),
        )
    }
}
