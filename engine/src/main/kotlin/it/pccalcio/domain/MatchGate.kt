package it.pccalcio.domain

data class VenuePrices(val capacity: Int, val ticketPrice: Int, val advertisingPrice: Int) {
    init {
        require(capacity > 0 && ticketPrice >= 0 && advertisingPrice >= 0)
    }
}

data class MatchGate(
    val spectators: Int,
    val ticketPercentage: Int,
    val ticketRevenue: Long,
    val advertisingPercentage: Int,
    val advertisingRevenue: Long,
)

object MatchGateRules {
    fun calculate(fixture: LeagueFixture, homeRankIndex: Int, venue: VenuePrices): MatchGate {
        require(homeRankIndex >= 0)
        val tickets = demand(75 + fixture.homeId - homeRankIndex - fixture.awayId, venue.ticketPrice, ticketPrices)
        val advertising = demand(85 - homeRankIndex - fixture.awayId, venue.advertisingPrice, advertisingPrices)
        val weightedCapacity = venue.capacity.toLong() * tickets
        return MatchGate(
            (weightedCapacity / 100).toInt(),
            tickets,
            weightedCapacity * venue.ticketPrice / 100,
            advertising,
            venue.advertisingPrice.toLong() * advertising * 30 / 100,
        )
    }

    private val ticketPrices = listOf(45_000, 40_000, 35_000, 30_000, 25_000, 20_000, 0)
    private val advertisingPrices = listOf(4_000_000, 3_500_000, 3_000_000, 2_500_000, 2_000_000, 1_500_000, 0)
    private val adjustments = listOf(-30, -20, -10, 0, 12, 29, 55)

    private fun demand(appeal: Int, price: Int, thresholds: List<Int>): Int {
        val modifier = adjustments[thresholds.indexOfFirst { price >= it }]
        val bonus = when {
            appeal < 60 -> 0
            price >= thresholds[3] -> (appeal - 60) * 3
            price <= thresholds[4] -> (appeal - 60) * 3 + modifier
            else -> 0
        }
        return (appeal + modifier + bonus).coerceIn(0, 100)
    }
}
