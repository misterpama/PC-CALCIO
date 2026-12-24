package it.pccalcio.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object CareerOpeningLoader {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(data: String): CareerOpening {
        val source = json.decodeFromString<SeasonData>(data)
        require(source.format == "pc-calcio-android-season" && source.version == 1 && source.season == "1994/95") {
            "Expected the PC Calcio 1994/95 league data, version 1"
        }
        val leagueClubs = source.teams.filter { it.id != WORLD_XI_CLUB }
        require(leagueClubs.size == WORLD_XI_CLUB &&
            leagueClubs.map(ClubData::id).toSet() == (0 until WORLD_XI_CLUB).toSet())
        require(source.teams.count { it.id == WORLD_XI_CLUB } == 1)
        val fixtures = source.fixtures.filter { it.round <= 34 }.sortedBy(FixtureData::index)
        require(fixtures.map(FixtureData::index) == (0 until 34 * 9).toList())
        val league = RegularSeason(leagueClubs.associate { it.id to it.name },
            fixtures.map { LeagueFixture(it.round, it.teamA, it.teamB) })
        val squads = SeasonSquads(source.teams.associate { club -> club.id to club.players.map(PlayerData::fresh) })
        return CareerOpening.original(league, "1994-95/manager-opening-v1", squads,
            leagueClubs.associate { it.id to it.fresh() })
    }

    @Serializable
    private data class SeasonData(
        val format: String,
        val version: Int,
        val season: String,
        val teams: List<ClubData>,
        val fixtures: List<FixtureData>,
    )

    @Serializable
    private data class FixtureData(val index: Int, val round: Int, val teamA: Int, val teamB: Int)

    @Serializable
    private data class ClubData(
        val id: Int,
        val name: String,
        val stadiumCapacity: Int,
        val previousRank: Int,
        val clubValue: Double,
        val ticketPrice: Double,
        val seasonTicketPrice: Double,
        val tactic: List<Int>,
        val trainingFocus: List<Int>,
        val players: List<PlayerData>,
    ) {
        fun fresh(): OpeningClub {
            require(trainingFocus.size == 3 && previousRank in 0 until WORLD_XI_CLUB)
            val (defence, midfield, attack) = trainingFocus
            return OpeningClub(Tactic(name, TacticMatrix(tactic)), TrainingFocus(defence, midfield, attack),
                ClubFinance(clubValue, clubValue, 0.0, 1, VenuePrices(stadiumCapacity,
                    ticketPrice.toInt(), seasonTicketPrice.toInt()), openingRankIndex = previousRank))
        }
    }

    @Serializable
    private data class PlayerData(
        val id: Int,
        val fullName: String,
        val role: Int,
        val nationality: Int,
        val ownerTeamId: Int,
        val basePosition: Int,
        val attributes: List<Int>,
        val value: Double,
    ) {
        fun fresh(): SeasonPlayer {
            require(role in PlayerRole.entries.indices && attributes.size == 9)
            require(value > 0 && value == value.toLong().toDouble())
            val (speed, endurance, agility, quality) = attributes
            val skills = PlayerSkills(speed, endurance, agility, quality)
            val position = PlayerRole.entries[role]
            return SeasonPlayer(id, basePosition, skills.average, goalkeeper = position == PlayerRole.GOALKEEPER,
                foreign = nationality and 0x0F != 0, name = fullName, originClubId = ownerTeamId, basePosition = basePosition,
                coaching = PlayerCoaching(position, attributes.last()), skills = skills, transferValue = value.toLong())
        }
    }
}
