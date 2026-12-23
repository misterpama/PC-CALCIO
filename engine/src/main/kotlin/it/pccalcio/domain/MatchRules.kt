package it.pccalcio.domain

data class LineupPlayer(val id: Int, val position: Int, val rating: Int, val available: Boolean)

data class MatchLineup(val teamId: Int, val players: List<LineupPlayer>)

data class MatchInput(val home: MatchLineup, val away: MatchLineup, val roundIndex: Int)

data class Score(val home: Int, val away: Int)

enum class Side { HOME, AWAY }

data class Goal(val side: Side, val playerId: Int, val minute: Int)

enum class Card(val originalCode: Int) { YELLOW(1), DOUBLE_YELLOW(2), RED(3) }

data class Booking(val teamId: Int, val playerId: Int, val card: Card, val minute: Int)

data class Injury(val teamId: Int, val playerId: Int, val roundIndex: Int, val duration: Int)

data class MatchOutcome(
    val score: Score,
    val goals: List<Goal>,
    val bookings: List<Booking>,
    val injuries: List<Injury>,
    val nextSeed: UInt,
)

interface MatchRules {
    val version: String
    fun simulate(match: MatchInput, seed: UInt): MatchOutcome
}
