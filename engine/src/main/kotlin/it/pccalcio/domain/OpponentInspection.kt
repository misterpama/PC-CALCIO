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

data class OpponentPitchCell(val column: Int, val row: Int)

@ConsistentCopyVisibility
data class OpponentMarker internal constructor(
    val clubId: Int,
    val player: SeasonPlayer,
    val defence: TacticalPosition,
    val attack: TacticalPosition,
    private val isHome: Boolean,
) {
    val pitchDefence: OpponentPitchCell get() = pitchCell(defence)
    val pitchAttack: OpponentPitchCell get() = pitchCell(attack)

    private fun pitchCell(position: TacticalPosition): OpponentPitchCell = if (isHome) {
        OpponentPitchCell(14 - position.x, 8 - position.y)
    } else OpponentPitchCell(position.x, position.y)
}

class OpponentInspection private constructor(
    val home: OpponentSide,
    val away: OpponentSide,
    val marker: OpponentMarker?,
) {
    internal constructor(home: OpponentSide, away: OpponentSide) :
        this(home, away, home.starters.firstOrNull { it.position == 1 }?.let { marker(home, it, true) })

    fun select(clubId: Int, starter: Int): OpponentInspection {
        val side = listOf(home, away).single { it.clubId == clubId }
        val player = side.starters.single { it.position == starter }
        return OpponentInspection(home, away, marker(side, player, side === home))
    }

    private companion object {
        fun marker(side: OpponentSide, player: SeasonPlayer, isHome: Boolean) = OpponentMarker(side.clubId, player,
            side.tactic.position(player.position, TacticalPhase.DEFENCE),
            side.tactic.position(player.position, TacticalPhase.ATTACK), isHome)
    }
}
