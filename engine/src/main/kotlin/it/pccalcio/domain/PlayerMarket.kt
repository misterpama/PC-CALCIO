package it.pccalcio.domain

internal const val WORLD_XI_CLUB = 18

data class MarketOffer(val buyer: Int, val price: Long) {
    init {
        require(price > 0)
    }
}

data class MarketListing(
    val sellingClub: Int,
    val playerId: Int,
    val askingPrice: Long,
    val listedOn: Int,
    val bestOffer: MarketOffer? = null,
) {
    init {
        require(playerId >= 0 && askingPrice > 0 && listedOn in 1..34)
        require(bestOffer?.buyer != sellingClub)
    }
}

data class TransferRecord(
    val matchday: Int,
    val sellingClub: Int,
    val buyingClub: Int,
    val player: SeasonPlayer,
    val price: Long,
)

enum class TransferIssue {
    SAME_CLUB, NO_PLAYER, NOT_LISTED, NO_OFFER, INSUFFICIENT_FUNDS, SQUAD_LIMIT, ALREADY_NEGOTIATED,
}

sealed interface TransferResult {
    data class Accepted(val market: PlayerMarket, val squads: SeasonSquads, val transfer: TransferRecord) : TransferResult
    data class Rejected(val issue: TransferIssue) : TransferResult
    data class Offered(val market: PlayerMarket, val proposal: TransferRecord) : TransferResult
    data class Declined(val market: PlayerMarket) : TransferResult
}

class PlayerMarket internal constructor(
    accounts: Map<Int, ClubFinance>,
    managedClubs: Set<Int>,
    negotiatedOn: Map<Int, Int>,
    slots: Map<Int, MarketListing>,
) {
    constructor(
        accounts: Map<Int, ClubFinance>,
        managedClubs: Set<Int>,
        negotiatedOn: Map<Int, Int> = emptyMap(),
        listings: List<MarketListing> = emptyList(),
    ) : this(accounts, managedClubs, negotiatedOn, listings.withIndex().associate { it.index to it.value })

    val accounts: Map<Int, ClubFinance> = accounts.toMap()
    internal val managedClubs = managedClubs.toSet()
    internal val negotiatedOn = negotiatedOn.toMap()
    internal val slots = slots.toSortedMap().toMap()
    val listings = this.slots.values.toList()

    init {
        require(this.accounts.keys.containsAll(this.managedClubs))
        require(this.negotiatedOn.keys.all { it in this.managedClubs })
        require(this.negotiatedOn.values.all { it in 1..34 })
        require(this.slots.keys.all { it in 0 until MAX_LISTINGS })
        require(this.listings.map { it.sellingClub to it.playerId }.toSet().size == this.listings.size)
        val leagueListings = this.listings.filterNot { it.sellingClub == WORLD_XI_CLUB }
        require(leagueListings.map(MarketListing::sellingClub).toSet().size == leagueListings.size)
        require(this.listings.all {
            (it.sellingClub in this.accounts || it.sellingClub == WORLD_XI_CLUB) &&
                (it.bestOffer?.buyer?.let(this.accounts::containsKey) ?: true)
        })
    }

    internal fun withAccounts(changes: Map<Int, ClubFinance>): PlayerMarket {
        require(accounts.keys.containsAll(changes.keys))
        return PlayerMarket(accounts + changes, managedClubs, negotiatedOn, slots)
    }

    internal fun listing(club: Int): MarketListing? = listings.firstOrNull { it.sellingClub == club }

    internal fun withSlot(slot: Int, listing: MarketListing?): PlayerMarket =
        PlayerMarket(accounts, managedClubs, negotiatedOn, if (listing == null) slots - slot else slots + (slot to listing))

    internal fun toggleListing(squads: SeasonSquads, matchday: Int, club: Int, playerId: Int): PlayerMarket {
        require(club in managedClubs)
        val slot = slots.entries.firstOrNull { it.value.sellingClub == club }?.key
            ?: (0 until MAX_LISTINGS).firstOrNull { it !in slots } ?: return this
        if (slots[slot]?.playerId == playerId) return withSlot(slot, null)
        val player = squads.roster(club).single { it.id == playerId }
        val value = requireNotNull(player.transferValue) { "Missing transfer valuation" }
        return withSlot(slot, MarketListing(club, playerId, value, matchday))
    }

    internal fun adjustAskingPrice(squads: SeasonSquads, club: Int, direction: Adjustment): PlayerMarket {
        require(club in managedClubs)
        val (slot, listing) = slots.entries.firstOrNull { it.value.sellingClub == club } ?: return this
        val value = requireNotNull(squads.roster(club).single { it.id == listing.playerId }.transferValue)
        val price = listing.askingPrice
        val updated = when (direction) {
            Adjustment.DECREASE -> if (price > PRICE_STEP) price - PRICE_STEP else price
            Adjustment.INCREASE -> if (price < value * 3) price + PRICE_STEP else price
        }
        return withSlot(slot, listing.copy(askingPrice = updated))
    }

    internal fun nextSeason(standings: List<FinalStanding>, opening: OpeningMarket): PlayerMarket = PlayerMarket(
        accounts + standings.associate { row ->
            row.league.clubId to accounts.getValue(row.league.clubId).copy(openingRankIndex = row.rank - 1,
                televisionAwards = 0, lastTelevisedMatchday = null)
        },
        managedClubs, emptyMap(), opening.slots,
    )

    fun purchase(
        squads: SeasonSquads,
        matchday: Int,
        buyingClub: Int,
        sellingClub: Int,
        offer: Long,
        playerId: Int? = null,
    ): TransferResult {
        require(buyingClub in managedClubs && matchday in 1..34 && offer > 0)
        if (negotiatedOn[buyingClub] == matchday) return TransferResult.Rejected(TransferIssue.ALREADY_NEGOTIATED)
        if (buyingClub == sellingClub) return TransferResult.Rejected(TransferIssue.SAME_CLUB)
        val (slot, listing) = slots.entries.singleOrNull { (_, entry) ->
            entry.sellingClub == sellingClub && (playerId == null || entry.playerId == playerId)
        } ?: return TransferResult.Rejected(TransferIssue.NOT_LISTED)
        if (squads.roster(buyingClub).size >= 37) return TransferResult.Rejected(TransferIssue.SQUAD_LIMIT)
        if (accounts.getValue(buyingClub).cash < offer) return TransferResult.Rejected(TransferIssue.INSUFFICIENT_FUNDS)
        val counters = negotiatedOn + (buyingClub to matchday)
        if (offer >= listing.askingPrice) {
            return execute(squads, matchday, slot, buyingClub, offer, counters)
        }
        val player = squads.roster(sellingClub).single { it.id == listing.playerId }
        val bid = MarketOffer(buyingClub, offer)
        val updated = if (offer > (listing.bestOffer?.price ?: 0)) listing.copy(bestOffer = bid) else listing
        val proposal = TransferRecord(matchday, sellingClub, buyingClub, player, offer)
        return TransferResult.Offered(PlayerMarket(accounts, managedClubs, counters, slots + (slot to updated)), proposal)
    }

    fun resolveSale(
        squads: SeasonSquads,
        matchday: Int,
        sellingClub: Int,
        accepted: Boolean,
    ): TransferResult {
        require(sellingClub in managedClubs && matchday in 1..34)
        val (slot, listing) = slots.entries.firstOrNull { it.value.sellingClub == sellingClub }
            ?: return TransferResult.Rejected(TransferIssue.NOT_LISTED)
        val offer = listing.bestOffer ?: return TransferResult.Rejected(TransferIssue.NO_OFFER)
        return if (!accepted) TransferResult.Declined(withSlot(slot, listing.copy(bestOffer = null)))
        else execute(squads, matchday, slot, offer.buyer, offer.price)
    }

    internal fun execute(
        squads: SeasonSquads,
        matchday: Int,
        slot: Int,
        buyer: Int,
        price: Long,
        counters: Map<Int, Int> = negotiatedOn,
    ): TransferResult {
        val (seller, playerId) = slots.getValue(slot)
        if (buyer == seller) return TransferResult.Rejected(TransferIssue.SAME_CLUB)
        val player = squads.roster(seller).firstOrNull { it.id == playerId }
            ?: return TransferResult.Rejected(TransferIssue.NO_PLAYER)
        if (squads.roster(buyer).size >= 38) return TransferResult.Rejected(TransferIssue.SQUAD_LIMIT)
        val updated = accounts.toMutableMap()
        if (buyer in managedClubs) {
            val account = accounts.getValue(buyer)
            updated[buyer] = account.copy(cash = account.cash - price, purchased = account.purchased + price)
        }
        if (seller in managedClubs) {
            val account = accounts.getValue(seller)
            updated[seller] = account.copy(cash = account.cash + price, sold = account.sold + price)
        }
        val renumbered = squads.roster(seller).filterNot { it.id == playerId }.mapIndexed { index, teammate ->
            teammate.id to index
        }.toMap()
        val remaining = (slots - slot).mapValues { (_, listing) ->
            if (listing.sellingClub != seller) listing else listing.copy(playerId = renumbered.getValue(listing.playerId))
        }
        return TransferResult.Accepted(
            PlayerMarket(updated, managedClubs, counters, remaining),
            squads.transfer(seller, playerId, buyer),
            TransferRecord(matchday, seller, buyer, player, price),
        )
    }

    companion object {
        internal const val MAX_LISTINGS = 20
        private const val PRICE_STEP = 54_000_000L
    }
}
