package it.pccalcio.domain

internal data class OpeningMarket(val slots: Map<Int, MarketListing>, val nextSeed: UInt) {
    fun news(squads: SeasonSquads): NewsFeed =
        slots.values.filter { it.sellingClub == WORLD_XI_CLUB || it.askingPrice > NewsFeed.NEWS_VALUATION }
            .fold(NewsFeed()) { feed, listing ->
                val player = squads.roster(listing.sellingClub).single { it.id == listing.playerId }
                feed.listing(1, listing, player, MarketNewsAction.LISTED)
            }

    companion object {
        fun recorded(listings: List<MarketListing>, seed: UInt) =
            OpeningMarket(listings.withIndex().associate { it.index to it.value }, seed)

        fun generate(squads: SeasonSquads, managedClubs: Set<Int>, seed: UInt): OpeningMarket {
            val random = GameRandom(seed)
            val slots = buildMap {
                for (club in squads.clubIds.sorted()) {
                    if (club in managedClubs || random.bounded(3) != 0) continue
                    val roster = squads.roster(club)
                    if (roster.isNotEmpty()) {
                        val player = roster[random.bounded(roster.size)]
                        if (player.transferValue != null) put(size, listing(club, player))
                    }
                }
                val pool = squads.worldXi
                if (pool.isNotEmpty()) {
                    val used = mutableSetOf<Int>()
                    var attemptedSlots = 0
                    for (slot in size until PlayerMarket.MAX_LISTINGS) {
                        if (attemptedSlots == 3) break
                        if (random.bounded(35) != 0) continue
                        attemptedSlots++
                        val player = (1..4).firstNotNullOfOrNull {
                            pool[random.bounded(pool.size)].takeIf { used.add(it.id) }
                        }
                        if (player != null) put(slot, listing(WORLD_XI_CLUB, player))
                    }
                }
            }
            return OpeningMarket(slots, random.seed)
        }

        private fun listing(club: Int, player: SeasonPlayer) =
            MarketListing(club, player.id, requireNotNull(player.transferValue), 1)
    }
}
