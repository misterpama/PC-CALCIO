package it.pccalcio.domain

data class OpponentSide(
    val clubId: Int,
    val manager: CareerManager?,
    val starters: List<SeasonPlayer>,
    val tactic: TacticMatrix,
) {
    val averageRating: Int? get() = starters.takeIf { it.isNotEmpty() }?.let { players ->
        players.sumOf(SeasonPlayer::rating) / players.size
    }
}

data class OpponentMarker(
    val clubId: Int,
    val player: SeasonPlayer,
    val defence: TacticalPosition,
    val attack: TacticalPosition,
)

class OpponentInspection internal constructor(
    val home: OpponentSide,
    val away: OpponentSide,
    val marker: OpponentMarker? = null,
) {
    fun select(clubId: Int, starter: Int): OpponentInspection {
        val side = listOf(home, away).single { it.clubId == clubId }
        val player = side.starters.single { it.position == starter }
        return OpponentInspection(home, away, OpponentMarker(clubId, player,
            side.tactic.position(starter, TacticalPhase.DEFENCE), side.tactic.position(starter, TacticalPhase.ATTACK)))
    }
}
