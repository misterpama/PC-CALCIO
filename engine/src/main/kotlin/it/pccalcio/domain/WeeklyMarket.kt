package it.pccalcio.domain

internal class WeeklyMarket(
    private val day: Int,
    private val random: GameRandom,
    market: PlayerMarket,
    squads: SeasonSquads,
    news: NewsFeed,
) {
    var market = market
        private set
    var squads = squads
        private set
    var news = news
        private set
    private val slots = 0 until PlayerMarket.MAX_LISTINGS

    fun run() {
        resolveComputerSales()
        refreshComputerListings()
        makeComputerOffers()
        refreshWorldXi()
    }

    internal fun resolveComputerSales() {
        for (slot in slots) {
            val listing = market.slots[slot] ?: continue
            val offer = listing.bestOffer ?: continue
            if (listing.sellingClub in market.managedClubs) continue
            val score = (10.0 * offer.price / listing.askingPrice).toInt().minus(4).coerceAtLeast(0)
            if (random.bounded(10) < score && execute(slot, offer.buyer, offer.price, MarketNewsAction.BID_ACCEPTED)) continue
            addTransferNews(listing, offer, MarketNewsAction.BID_REJECTED)
            market = market.withSlot(slot, listing.copy(bestOffer = null))
        }
    }

    internal fun refreshComputerListings() {
        for ((slot, listing) in market.slots) {
            if (listing.sellingClub == WORLD_XI_CLUB || listing.sellingClub in market.managedClubs) continue
            if (random.bounded(5) < day - listing.listedOn) market = market.withSlot(slot, null)
        }
        for (club in squads.clubIds.sorted()) {
            if (club in market.managedClubs || random.bounded(4) != 0 || market.listing(club) != null) continue
            val roster = squads.roster(club)
            if (roster.size <= 16) continue
            val position = if (random.bounded(15) == 0) 1 + random.bounded(11) else 12 + random.bounded(roster.size - 11)
            val player = roster.firstOrNull { it.position == position && it.absence == null } ?: continue
            val price = player.transferValue ?: continue
            val slot = slots.firstOrNull { it !in market.slots } ?: continue
            val listing = MarketListing(club, player.id, price, day)
            market = market.withSlot(slot, listing)
            if (price > NewsFeed.NEWS_VALUATION) news = news.listing(day, listing, player, MarketNewsAction.LISTED)
        }
    }

    internal fun makeComputerOffers() {
        for (club in squads.clubIds.sortedDescending()) {
            if (club in market.managedClubs || squads.roster(club).size >= 28) continue
            val cash = market.accounts.getValue(club).cash
            for (slot in slots) {
                val listing = market.slots[slot] ?: continue
                if (listing.sellingClub == club) continue
                val value = player(listing).transferValue ?: continue
                val ask = listing.askingPrice
                val price = if (listing.sellingClub in market.managedClubs && ask < value && ask * 1.2 < cash) {
                    if (10.0 * ask / value < random.bounded(8)) {
                        if (execute(slot, club, ask, MarketNewsAction.PURCHASED)) break
                        continue
                    }
                    if (random.bounded(14) <= 10) continue
                    val divisor = random.bounded(7) + 2
                    if (listing.bestOffer != null) continue
                    ask.toDouble() * (divisor - 1) / divisor
                } else {
                    if (listing.sellingClub !in market.managedClubs || ask >= value + 200_000_000L ||
                        ask * 0.4 >= cash || random.bounded(30) <= 27 || listing.bestOffer != null
                    ) continue
                    val divisor = random.bounded(7) + 2
                    val bid = cash * (divisor - 1) / divisor
                    if (bid > ask) (ask - 100_000_000L).toDouble() else bid
                }
                val rounded = (price / MILLION).toLong() * MILLION
                if (rounded < MILLION) continue
                val offer = MarketOffer(club, rounded)
                market = market.withSlot(slot, listing.copy(bestOffer = offer))
                addTransferNews(listing, offer, MarketNewsAction.BID_PLACED)
                break
            }
        }
    }

    internal fun refreshWorldXi() {
        var occupied = 0
        for ((slot, listing) in market.slots) {
            if (listing.sellingClub != WORLD_XI_CLUB) continue
            occupied++
            if (listing.bestOffer == null) {
                if (listing.listedOn + 2 < day) market = market.withSlot(slot, null) else occupied++
            }
        }
        if (squads.worldXi.isEmpty()) return
        for (slot in slots) {
            if (occupied >= 3) break
            if (slot in market.slots || random.bounded(35) != 0) continue
            occupied++
            val player = (1..4).firstNotNullOfOrNull {
                squads.worldXi[random.bounded(squads.worldXi.size)].takeUnless { candidate ->
                    market.listings.any { it.sellingClub == WORLD_XI_CLUB && it.playerId == candidate.id }
                }
            } ?: continue
            val listing = MarketListing(WORLD_XI_CLUB, player.id, requireNotNull(player.transferValue), day)
            market = market.withSlot(slot, listing)
            news = news.listing(day, listing, player, MarketNewsAction.LISTED)
        }
    }

    private fun execute(slot: Int, buyer: Int, price: Long, action: MarketNewsAction): Boolean {
        val result = market.execute(squads, day, slot, buyer, price) as? TransferResult.Accepted ?: return false
        market = result.market
        squads = result.squads
        news = news.transfer(result.transfer, action)
        return true
    }

    private fun addTransferNews(listing: MarketListing, offer: MarketOffer, action: MarketNewsAction) {
        val record = TransferRecord(day, listing.sellingClub, offer.buyer, player(listing), offer.price)
        news = news.transfer(record, action)
    }

    private fun player(listing: MarketListing) =
        squads.roster(listing.sellingClub).first { it.id == listing.playerId }

    companion object {
        private const val MILLION = 1_000_000L
    }
}
