package it.pccalcio.domain

internal data class OpeningMarket(val listings: List<MarketListing>, val nextSeed: UInt) {
    companion object {
        fun generate(squads: SeasonSquads, managedClubs: Set<Int>, seed: UInt): OpeningMarket {
            val random = GameRandom(seed)
            val listings = buildList {
                for (club in squads.clubIds.sorted()) {
                    if (club in managedClubs || random.bounded(3) != 0) continue
                    val roster = squads.roster(club)
                    if (roster.isNotEmpty()) add(listing(club, roster[random.bounded(roster.size)]))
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
                        if (player != null) add(listing(WORLD_XI_CLUB, player))
                    }
                }
            }
            return OpeningMarket(listings, random.seed)
        }

        private fun listing(club: Int, player: SeasonPlayer) =
            MarketListing(club, player.id, requireNotNull(player.transferValue), 1)
    }
}
