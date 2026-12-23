package it.pccalcio.domain

enum class PlayerRole { GOALKEEPER, DEFENDER, MIDFIELDER, FORWARD }

data class PlayerCoaching(val role: PlayerRole, val selectionFactor: Int) {
    init {
        require(selectionFactor in 0..255)
    }
}

class OriginalComputerFormation(tactics: Map<Int, TacticMatrix>) : ComputerFormation {
    private val tactics = tactics.toMap()

    override fun tactic(clubId: Int): TacticMatrix = tactics.getValue(clubId)

    override fun positions(squads: SeasonSquads, fixture: LeagueFixture, clubId: Int): Map<Int, Int> {
        require(fixture.involves(clubId))
        val tactic = tactics.getValue(clubId)
        val roster = squads.roster(clubId)
        val coaching = roster.map { requireNotNull(it.coaching) { "Missing CPU selection inputs" } }
        val positions = roster.map { player ->
            requireNotNull(player.basePosition).takeIf { it <= 11 && player.absence == null && player.originClubId == clubId }
                ?: UNASSIGNED
        }.toIntArray()

        fun candidate(role: PlayerRole, useUnavailable: Boolean): Int? {
            for (step in roles.indices) {
                val alternate = roles[(role.ordinal - step).mod(roles.size)]
                var best: Int? = null
                var bestRating = if (step == 0) 0 else 9_999
                for (index in roster.indices) {
                    if (positions[index] != UNASSIGNED || coaching[index].role != alternate) continue
                    if (!useUnavailable && roster[index].absence != null) continue
                    val score = (roster[index].rating * coaching[index].selectionFactor) and 0xFFFF
                    if (if (step == 0) score > bestRating else score < bestRating) {
                        best = index
                        bestRating = score
                    }
                }
                if (best != null) return best
            }
            return null
        }

        fun select(role: PlayerRole) = candidate(role, false) ?: candidate(role, true)

        var foreignReplacements = 0
        for (position in 1..11) {
            if (position in positions) continue
            val role = if (position == 1) PlayerRole.GOALKEEPER else {
                val x = tactic.position(position, TacticalPhase.DEFENCE).x
                roles[(1 + x / 4).coerceAtMost(3)]
            }
            while (true) {
                val next = select(role) ?: break
                if (position > 1 && roster[next].foreign) {
                    if (foreignReplacements == 3) {
                        positions[next] = DEFERRED_FOREIGN
                        continue
                    }
                    foreignReplacements++
                }
                positions[next] = position
                break
            }
        }
        for (index in positions.indices) if (positions[index] == DEFERRED_FOREIGN) positions[index] = UNASSIGNED

        reserves.forEachIndexed { index, role ->
            select(role)?.let { positions[it] = 12 + index }
        }
        var remaining = 17
        return roster.mapIndexed { index, player ->
            player.id to if (positions[index] == UNASSIGNED) remaining++ else positions[index]
        }.toMap()
    }

    private companion object {
        const val UNASSIGNED = 99
        const val DEFERRED_FOREIGN = 98
        val roles = PlayerRole.entries
        val reserves = listOf(PlayerRole.DEFENDER, PlayerRole.DEFENDER, PlayerRole.MIDFIELDER,
            PlayerRole.FORWARD, PlayerRole.FORWARD)
    }
}
