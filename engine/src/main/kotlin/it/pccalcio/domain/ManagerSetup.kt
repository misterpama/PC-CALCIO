package it.pccalcio.domain

data class OpeningClub(val tactic: Tactic, val training: TrainingFocus, val finance: ClubFinance)

class ManagerSetup private constructor(
    private val opening: CareerOpening,
    val managers: List<CareerManager>,
    val pendingName: String?,
) {
    val availableClubs: Set<Int> get() = opening.clubIds - managers.map(CareerManager::clubId).toSet()
    val canContinue: Boolean get() = managers.isNotEmpty() && pendingName == null

    fun enterName(name: String): ManagerSetup {
        require(pendingName == null && availableClubs.isNotEmpty() && name.isNotBlank())
        return ManagerSetup(opening, managers, name.trim())
    }

    fun selectClub(clubId: Int): ManagerSetup {
        val name = requireNotNull(pendingName) { "Enter a manager name before selecting a club" }
        require(clubId in availableClubs) { "Club is already managed or outside this league" }
        return ManagerSetup(opening, managers + CareerManager(name, clubId), null)
    }

    fun continueCareer(seed: UInt): CareerTurn {
        check(canContinue) { "Finish registering at least one manager before starting" }
        return opening.start(managers, seed)
    }

    internal companion object {
        fun blank(opening: CareerOpening) = ManagerSetup(opening, emptyList(), null)
    }
}

class CareerOpening(
    val career: ManagerCareer,
    private val squads: SeasonSquads,
    clubs: Map<Int, OpeningClub>,
    initialListings: List<MarketListing>? = emptyList(),
) {
    private val clubs = clubs.toMap()
    private val initialListings = initialListings?.toList()
    internal val clubIds: Set<Int> get() = clubs.keys

    init {
        require(this.clubs.keys == squads.clubIds && this.clubs.keys == career.season.clubNames.keys)
        require(this.clubs.values.all { it.finance.openingRankIndex != null })
    }

    fun setup(): ManagerSetup = ManagerSetup.blank(this)

    internal fun start(managers: List<CareerManager>, seed: UInt): CareerTurn {
        val participants = managers.map { manager ->
            val club = clubs.getValue(manager.clubId)
            CareerParticipant(manager, club.tactic, club.training)
        }
        val managedClubs = managers.map(CareerManager::clubId).toSet()
        val draw = initialListings?.let { OpeningMarket(it.filterNot { listing -> listing.sellingClub in managedClubs }, seed) }
            ?: OpeningMarket.generate(squads, managedClubs, seed)
        val market = PlayerMarket(clubs.mapValues { it.value.finance }, managedClubs, listings = draw.listings)
        val news = draw.listings.filter { it.sellingClub == WORLD_XI_CLUB || it.askingPrice > NewsFeed.NEWS_VALUATION }
            .fold(NewsFeed()) { feed, listing ->
                val player = squads.roster(listing.sellingClub).first { it.id == listing.playerId }
                feed.listing(1, listing, player, MarketNewsAction.LISTED)
            }
        return career.start(CareerState(participants, squads, market, news), draw.nextSeed)
    }

    companion object {
        fun original(
            season: RegularSeason,
            leagueVersion: String,
            squads: SeasonSquads,
            clubs: Map<Int, OpeningClub>,
            initialListings: List<MarketListing>? = null,
        ): CareerOpening {
            val career = ManagerCareer(season, leagueVersion, OriginalComputerFormation(clubs.mapValues { it.value.tactic.matrix }))
            return CareerOpening(career, squads, clubs, initialListings)
        }
    }
}
