package it.pccalcio.domain

enum class AbsenceCause { INJURY, RED_CARD, DOUBLE_YELLOW, ACCUMULATED_YELLOWS }

data class PlayerAbsence(val cause: AbsenceCause, val startRound: Int, val duration: Int) {
    init {
        require(startRound >= 0 && duration > 0)
    }

    fun remainingMatchdays(completedMatchdays: Int): Int =
        (duration - (completedMatchdays - 1 - startRound).coerceAtLeast(0)).coerceAtLeast(0)
}

data class PlayerSkills(val speed: Int, val endurance: Int, val agility: Int, val quality: Int) {
    init {
        require(listOf(speed, endurance, agility, quality).all { it in 0..255 })
    }

    val average: Int get() = (speed + endurance + agility + quality) / 4
}

data class SeasonPlayer(
    val id: Int,
    val position: Int,
    val rating: Int,
    val absence: PlayerAbsence? = null,
    val accumulatedYellows: Int = 0,
    val goalkeeper: Boolean = false,
    val foreign: Boolean = false,
    val name: String? = null,
    val originClubId: Int? = null,
    val basePosition: Int? = null,
    val coaching: PlayerCoaching? = null,
    val skills: PlayerSkills? = null,
    val transferValue: Long? = null,
) {
    init {
        require(accumulatedYellows in 0..255)
        require(skills == null || skills.average == rating)
        require(transferValue == null || transferValue > 0)
    }

    val energy: Int? get() = coaching?.selectionFactor

    internal fun afterRound(round: Int): SeasonPlayer {
        val remaining = absence?.takeIf { it.remainingMatchdays(round + 1) > 0 }
        return if (remaining == null && accumulatedYellows >= 5) {
            copy(absence = PlayerAbsence(AbsenceCause.ACCUMULATED_YELLOWS, round, 1),
                accumulatedYellows = accumulatedYellows - 5)
        } else copy(absence = remaining)
    }
}

class SeasonSquads(rosters: Map<Int, List<SeasonPlayer>>) {
    private val rosters = rosters.mapValues { (_, roster) -> roster.toList() }
    internal val clubIds: Set<Int> = rosters.keys - WORLD_XI_CLUB
    internal val worldXi: List<SeasonPlayer> get() = rosters[WORLD_XI_CLUB].orEmpty()

    init {
        require(this.rosters.values.all { roster -> roster.map(SeasonPlayer::id).toSet().size == roster.size })
    }

    fun roster(clubId: Int): List<SeasonPlayer> = if (clubId == WORLD_XI_CLUB) worldXi else rosters.getValue(clubId)

    fun inspectFormation(clubId: Int): FormationInspection {
        require(clubId in clubIds)
        return FormationInspection(roster(clubId).sortedBy(SeasonPlayer::position))
    }

    internal fun withPositions(clubId: Int, positions: Map<Int, Int>): SeasonSquads {
        if (positions.isEmpty()) return this
        val roster = roster(clubId)
        require(positions.keys.all { id -> roster.any { it.id == id } }) { "Formation references an unknown player" }
        return SeasonSquads(rosters + (clubId to roster.map { it.copy(position = positions[it.id] ?: it.position) }))
    }

    internal fun transfer(seller: Int, playerId: Int, buyer: Int): SeasonSquads {
        val selling = roster(seller)
        val buying = roster(buyer)
        val player = selling.single { it.id == playerId }
        val remaining = selling.filterNot { it.id == playerId }.mapIndexed { index, teammate ->
            teammate.copy(id = index, position = teammate.position - if (teammate.position > player.position) 1 else 0)
        }
        val joiningId = buying.size.takeUnless { id -> buying.any { it.id == id } }
            ?: (buying.maxOf(SeasonPlayer::id) + 1)
        val joining = player.copy(id = joiningId, position = buying.size + 1)
        return SeasonSquads(rosters + (seller to remaining) + (buyer to buying + joining))
    }

    fun formation(clubId: Int): FormationReadiness {
        val starters = roster(clubId).filter { it.position in 1..11 }.sortedBy(SeasonPlayer::position)
        val issue = validateStarters(starters)
        if (issue != null) return FormationReadiness.Invalid(issue)
        val unavailable = starters.filter { it.absence != null }.map(SeasonPlayer::id)
        return if (unavailable.isEmpty()) FormationReadiness.Ready else FormationReadiness.Defections(unavailable)
    }

    fun swapPositions(clubId: Int, firstId: Int, secondId: Int): FormationSwap {
        val squad = roster(clubId)
        val first = squad.first { it.id == firstId }
        val second = squad.first { it.id == secondId }
        if ((first.absence != null || second.absence != null) &&
            !replacesUnavailableStarter(first, second) && !replacesUnavailableStarter(second, first)) {
            return FormationSwap.Rejected(FormationIssue.UNAVAILABLE_SELECTION)
        }
        if (first.position == second.position) return FormationSwap.Accepted(this)
        val updated = squad.map { player ->
            when (player.id) {
                firstId -> player.copy(position = second.position)
                secondId -> player.copy(position = first.position)
                else -> player
            }
        }
        val issue = validateStarters(updated.filter { it.position in 1..11 }.sortedBy(SeasonPlayer::position))
        return if (issue == null) FormationSwap.Accepted(SeasonSquads(rosters + (clubId to updated)))
        else FormationSwap.Rejected(issue)
    }

    fun matchInput(fixture: LeagueFixture): MatchInput =
        MatchInput(lineup(fixture.homeId), lineup(fixture.awayId), fixture.matchday - 1)

    fun afterMatch(match: PlayedLeagueMatch): SeasonSquads = afterMatch(match, recoverAtEnd = true)

    internal fun afterMatch(match: PlayedLeagueMatch, recoverAtEnd: Boolean): SeasonSquads {
        val updated = applyIncidents(match.fixture, match.outcome)
        val day = match.fixture.matchday
        return if (recoverAtEnd && match.progress.completedMatchdays == day) {
            updated.recoverAfterMatchday(day)
        } else updated
    }

    internal fun recoverAfterMatchday(day: Int): SeasonSquads = mapPlayers { it.afterRound(day - 1) }

    internal fun addInjury(club: Int, playerId: Int, absence: PlayerAbsence): SeasonSquads =
        SeasonSquads(rosters + (club to roster(club).map { if (it.id == playerId) it.copy(absence = absence) else it }))

    internal fun resetAbsences(): SeasonSquads = mapPlayers { it.copy(absence = null, accumulatedYellows = 0) }

    private fun lineup(clubId: Int): MatchLineup = MatchLineup(
        clubId, roster(clubId).map { LineupPlayer(it.id, it.position, it.rating, it.absence == null) },
    )

    private fun mapPlayers(update: (SeasonPlayer) -> SeasonPlayer): SeasonSquads =
        SeasonSquads(rosters.mapValues { (_, roster) -> roster.map(update) })

    private fun applyIncidents(fixture: LeagueFixture, outcome: MatchOutcome): SeasonSquads {
        val changed = mutableMapOf<Pair<Int, Int>, SeasonPlayer>()
        val round = fixture.matchday - 1
        fun update(teamId: Int, playerId: Int, apply: (SeasonPlayer) -> SeasonPlayer) {
            require(fixture.involves(teamId)) { "Player incident belongs to a different fixture" }
            val key = teamId to playerId
            val player = changed[key] ?: roster(teamId).firstOrNull { it.id == playerId }
            requireNotNull(player) { "Unknown player $playerId on team $teamId" }
            changed[key] = apply(player)
        }

        outcome.bookings.forEach { booking ->
            update(booking.teamId, booking.playerId) { player ->
                when (booking.card) {
                    Card.YELLOW -> player.copy(accumulatedYellows = (player.accumulatedYellows + 1) and 255)
                    Card.DOUBLE_YELLOW -> player.copy(absence = PlayerAbsence(AbsenceCause.DOUBLE_YELLOW, round, 1))
                    Card.RED -> player.copy(absence = PlayerAbsence(AbsenceCause.RED_CARD, round, 1))
                }
            }
        }
        outcome.injuries.forEach { injury ->
            require(injury.roundIndex == round) { "Injury belongs to a different round" }
            update(injury.teamId, injury.playerId) {
                it.copy(absence = PlayerAbsence(AbsenceCause.INJURY, round, injury.duration))
            }
        }
        return SeasonSquads(rosters.mapValues { (teamId, roster) ->
            roster.map { changed[teamId to it.id] ?: it }
        })
    }

    internal fun afterPlayoff(fixture: LeagueFixture, outcome: MatchOutcome): SeasonSquads = applyIncidents(fixture, outcome)

    private fun replacesUnavailableStarter(starter: SeasonPlayer, replacement: SeasonPlayer): Boolean =
        starter.position in 1..11 && starter.absence != null && replacement.position > 11 && replacement.absence == null

    private fun validateStarters(starters: List<SeasonPlayer>): FormationIssue? = when {
        starters.map(SeasonPlayer::position) != (1..11).toList() -> FormationIssue.STARTER_POSITIONS
        !starters.first().goalkeeper -> FormationIssue.GOALKEEPER_REQUIRED
        starters.count(SeasonPlayer::foreign) > 3 -> FormationIssue.FOREIGN_LIMIT
        else -> null
    }
}

class FormationInspection internal constructor(
    private val roster: List<SeasonPlayer>,
    val selected: SeasonPlayer? = null,
) {
    val starters: List<SeasonPlayer> get() = roster.filter { it.position in 1..11 }
    val reserves: List<SeasonPlayer> get() = roster.filter { it.position in 12..16 }
    val notCalledUp: List<SeasonPlayer> get() = roster.filter { it.position > 16 }
    val averageRating: Int? get() = starters.takeIf { it.isNotEmpty() }?.let { it.sumOf(SeasonPlayer::rating) / it.size }

    fun select(playerId: Int): FormationInspection = FormationInspection(roster, roster.single { it.id == playerId })
}

enum class FormationIssue { STARTER_POSITIONS, GOALKEEPER_REQUIRED, GOALKEEPER_UNAVAILABLE, FOREIGN_LIMIT, UNAVAILABLE_SELECTION }

sealed interface FormationReadiness {
    data object Ready : FormationReadiness
    data class Defections(val players: List<Int>) : FormationReadiness
    data class Invalid(val issue: FormationIssue) : FormationReadiness
}

sealed interface FormationSwap {
    data class Accepted(val squads: SeasonSquads) : FormationSwap
    data class Rejected(val issue: FormationIssue) : FormationSwap
}
