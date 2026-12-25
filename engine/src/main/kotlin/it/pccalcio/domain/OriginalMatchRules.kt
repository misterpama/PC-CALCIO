package it.pccalcio.domain

import kotlin.math.abs

object OriginalMatchRules : MatchRules {
    override val version = "pc-calcio-1994-95/match-v1"

    override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
        val random = GameRandom(seed)
        val home = EligiblePlayers(match.home)
        val away = EligiblePlayers(match.away)
        val score = score(home, away, random)
        val goals = goals(home, Side.HOME, score.home, random) + goals(away, Side.AWAY, score.away, random)
        val bookings = bookings(home, random) + bookings(away, random)
        val injuries = injuries(home, match.roundIndex, random) + injuries(away, match.roundIndex, random)
        return MatchOutcome(score, goals, bookings, injuries, random.seed)
    }

    private fun score(home: EligiblePlayers, away: EligiblePlayers, random: GameRandom): Score {
        val homeBase = random.bounded(3) / 2 + random.bounded(22) / 8
        val awayBase = random.bounded(3) / 2 + random.bounded(18) / 8
        val teamGap = away.teamId - home.teamId
        val seedBonus = bonus(abs(teamGap), teamThresholds, random)
        val ratingGap = home.rating - away.rating
        // The DOS rating bonus draws occur only when the home lineup is stronger.
        val homeRatingBonus = bonus(ratingGap, ratingThresholds, random) + (ratingGap > 30).unit()
        return Score(
            homeBase + homeRatingBonus + (teamGap > 0).unit() * seedBonus,
            awayBase + (teamGap < 0).unit() * seedBonus,
        )
    }

    private fun bonus(gap: Int, thresholds: List<Pair<Int, Int>>, random: GameRandom): Int =
        thresholds.filter { (minimum, _) -> gap > minimum }
            .count { (_, cutoff) -> random.bounded(50) > cutoff }

    private fun goals(team: EligiblePlayers, side: Side, count: Int, random: GameRandom): List<Goal> {
        var minute = 25
        return (0 until count).mapNotNull {
            // An exhausted 5..11 band can have fit defenders, but must never credit an absent player.
            val player = team.pick(5..11, random) ?: team.pick(2..4, random)
            minute += random.bounded(60) / (count + 2) + 5
            player?.let { Goal(side, it.id, minute) }
        }
    }

    private fun bookings(team: EligiblePlayers, random: GameRandom): List<Booking> {
        val count = random.bounded(5) + 2 * (random.bounded(20) == 0).unit()
        var minute = 10
        var sendOffs = 0
        return (0 until count).mapNotNull {
            val player = team.pick(1..11, random) ?: return@mapNotNull null
            minute += random.bounded(9) + 1
            val card = when {
                sendOffs == 3 || random.bounded(10) != 0 -> Card.YELLOW
                else -> {
                    sendOffs++
                    if (random.bounded(3) == 0) Card.DOUBLE_YELLOW else Card.RED
                }
            }
            Booking(team.teamId, player.id, card, minute)
        }
    }

    private fun injuries(team: EligiblePlayers, roundIndex: Int, random: GameRandom): List<Injury> {
        val count = injuryBounds.count { random.bounded(it) == 0 }
        val injured = mutableSetOf<Int>()
        return (0 until count).mapNotNull {
            val player = team.pick(1..11, random, injured) ?: return@mapNotNull null
            injured += player.id
            random.bounded(19) // The original consumes a separate value roll before drawing duration.
            Injury(team.teamId, player.id, roundIndex, random.bounded(6) + 1)
        }
    }

    private val teamThresholds = listOf(0 to 45, 5 to 40, 10 to 35, 15 to 30)
    private val ratingThresholds = listOf(0 to 45, 10 to 40, 20 to 30)
    private val injuryBounds = listOf(7, 14, 21, 21)
}

private fun Boolean.unit(): Int = if (this) 1 else 0

private class EligiblePlayers(lineup: MatchLineup) {
    val teamId = lineup.teamId
    private val available = lineup.players.filter { it.available }
    private val playersByPosition = available.groupBy { it.position }
    val rating = available.filter { it.position < 12 }.sumOf { it.rating }

    fun pick(positions: IntRange, random: GameRandom, excluded: Set<Int> = emptySet()): LineupPlayer? {
        val eligible = playersByPosition.mapNotNull { (position, players) ->
            players.firstOrNull { it.id !in excluded && position in positions }?.let { position to it }
        }.toMap()
        if (eligible.isEmpty()) return null
        repeat(1_000) {
            // Rejection consumes the same draws as the DOS slot lookup.
            val position = positions.first + random.bounded(positions.last - positions.first + 1)
            eligible[position]?.let { return it }
        }
        error("Original slot selection did not converge for team $teamId")
    }
}

internal class GameRandom(seed: UInt) {
    var seed = seed
        private set

    fun bounded(bound: Int): Int {
        seed = seed * 0x015A4E35u + 1u
        val draw = ((seed shr 16) and 0x7fffu).toInt()
        return draw * bound / 0x8000
    }
}
