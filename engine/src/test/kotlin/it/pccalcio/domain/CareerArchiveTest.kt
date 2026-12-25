package it.pccalcio.domain

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CareerArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    private val league = RegularSeason(
        mapOf(0 to "Home", 1 to "Away"), listOf(LeagueFixture(1, 0, 1), LeagueFixture(2, 1, 0)),
    )
    private val neutralFormation = ComputerFormation { _, _, _ -> emptyMap() }
    private val initialTactic = Tactic("Original", TacticMatrix(List(TacticMatrix.WORD_COUNT) { 0 }))
    private val customTactic = initialTactic.copy(name = "Edited",
        matrix = initialTactic.matrix.move(2, TacticalPhase.ATTACK, TacticalPosition(4, 3)))
    private val manager = CareerManager("Manager", 0)
    private val squads = SeasonSquads((0..1).associateWith {
        (1..14).map { slot -> SeasonPlayer(slot, slot, 65, goalkeeper = slot == 1) }
    })

    @Test
    fun `explicit confirmed overwrite retains the edited formation and tactic on a fresh instance`() {
        val dir = folder.newFolder().toPath()
        val career = ManagerCareer(league, "test-v1", neutralFormation)
        val archive = CareerArchive(dir, career)
        val source = career.start(manager, 42u, squads, initialTactic)
        val swapped = career.swapPositions(source, 11, 14) as CareerSwap.Accepted
        val edited = career.chooseTactic(swapped.hub, customTactic)
        assertEquals(List(10) { CareerArchiveEntry.Empty }, archive.entries())
        assertEquals(CareerArchiveWrite.SAVED, archive.save(3, source))
        val path = dir.resolve("career-3.pcc")
        val originalBytes = Files.readAllBytes(path)

        assertEquals(CareerArchiveWrite.CONFIRM_OVERWRITE, archive.save(3, edited))
        assertArrayEquals(originalBytes, Files.readAllBytes(path))
        assertEquals(CareerArchiveWrite.SAVED, archive.save(3, edited, overwrite = true))

        val restartedCareer = ManagerCareer(RegularSeason(league.clubNames, league.fixtures), "test-v1", neutralFormation)
        val restartedArchive = CareerArchive(dir, restartedCareer)
        val newSetup = restartedCareer.start(CareerManager("New", 1), 81u, squads, initialTactic)
        assertEquals(1, newSetup.manager.clubId)
        assertEquals(initialTactic, newSetup.tactic)
        assertEquals(CareerArchiveEntry.Saved(manager, 1), restartedArchive.entries()[3])
        val loaded = (restartedArchive.load(3) as CareerArchiveLoad.Loaded).hub
        assertEquals(manager, loaded.manager)
        assertEquals(42u, loaded.turn.seed)
        assertEquals(source.fixture, loaded.fixture)
        assertEquals(edited.squads.roster(0), loaded.squads.roster(0))
        assertEquals(14, loaded.squads.roster(0).first { it.id == 11 }.position)
        assertEquals(customTactic, loaded.tactic)
    }

    @Test
    fun `load distinguishes missing incompatible and damaged slots without changing them`() {
        val dir = folder.newFolder().toPath()
        val career = ManagerCareer(league, "v1", neutralFormation)
        val archive = CareerArchive(dir, career)
        assertEquals(CareerArchiveLoad.Empty, archive.load(9))
        assertFalse(Files.exists(dir.resolve("career-9.pcc")))
        assertThrows(IllegalArgumentException::class.java) { archive.load(10) }
        val hub = career.start(manager, 1u, squads, initialTactic)
        archive.save(0, hub)
        val path = dir.resolve("career-0.pcc")
        val bytes = Files.readAllBytes(path)
        val updated = CareerArchive(dir, ManagerCareer(league, "v2", neutralFormation))
        assertEquals(CareerArchiveLoad.Incompatible, updated.load(0))
        assertThrows(IllegalArgumentException::class.java) { updated.save(0, hub, overwrite = true) }
        assertArrayEquals(bytes, Files.readAllBytes(path))
        val corrupted = bytes.copyOf().apply { this[lastIndex] = (last().toInt() xor 1).toByte() }
        Files.write(path, corrupted)
        assertEquals(CareerArchiveLoad.Damaged, archive.load(0))
        assertEquals(CareerArchiveEntry.Damaged, archive.entries()[0])
        assertArrayEquals(corrupted, Files.readAllBytes(path))
    }

    @Test
    fun `a loaded starter suspension still requires explicit confirmation before simulation`() {
        val dir = folder.newFolder().toPath()
        var simulations = 0
        val career = ManagerCareer(league, "test-v1", neutralFormation, object : MatchRules {
            override val version = "red-card-test"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                val events = if (simulations++ == 0) listOf(Booking(0, 2, Card.RED, 25)) else emptyList()
                return MatchOutcome(Score(1, 0), emptyList(), events, emptyList(), seed + 1u)
            }
        })
        val first = career.play(career.start(manager, 40u, squads, initialTactic)) as CareerPlay.Report
        val flow = flow(career, dir)
        val arrival = flow.continueAfter(first) as ManagerFlow.DefectionsNotice
        assertEquals(LeagueFixture(2, 1, 0), arrival.turn.fixture)
        assertEquals(listOf(2), arrival.players)
        assertEquals(41u, arrival.turn.turn.seed)
        val hub = arrival.acknowledge()
        assertEquals(1, simulations)
        val save = hub.openSaveArchive()
        val request = save.requestSave(0)
        val emptyListing = request.cancel()
        assertEquals(CareerArchiveEntry.Empty, emptyListing.entries()[0])
        val savedListing = request.confirm() as ManagerFlow.SaveArchive
        assertEquals(CareerArchiveEntry.Saved(manager, 2), savedListing.entries()[0])
        assertEquals(true, savedListing.requestSave(0).overwrite)
        assertEquals(hub, savedListing.returnToHub().requestExit().cancel())

        val setup = hub.requestExit().confirm().enterManager()
        assertEquals(emptyList<CareerManager>(), setup.registration.managers)
        assertFalse(setup.registration.canContinue)
        val load = setup.openLoadArchive()
        val empty = load.select(1).requestLoad().confirm() as ManagerFlow.LoadArchive
        assertEquals(ManagerFlow.LoadFailure.EMPTY, empty.failure)
        assertEquals(setup, empty.returnToSetup())
        val candidate = load.select(0)
        assertEquals(candidate, candidate.requestLoad().cancel())
        val acknowledgement = candidate.requestLoad().confirm() as ManagerFlow.LoadAcknowledgement
        assertEquals(1, simulations)
        val opened = acknowledgement.acknowledge()
        assertEquals(listOf(2), opened.restoredDefections)
        val loaded = opened.turn
        val warning = career.play(loaded) as CareerPlay.ConfirmDefections
        assertEquals(listOf(2), warning.playerIds)
        assertEquals(1, simulations)
        val report = career.confirmDefections(warning) as CareerPlay.Report
        assertEquals(LeagueFixture(2, 1, 0), report.fixture)
        assertFalse(report.lineups.away.players.first { it.id == 2 }.available)
        assertEquals(42u, report.outcome.nextSeed)
        assertEquals(2, simulations)
    }

    private fun flow(career: ManagerCareer, directory: Path): ManagerFlow {
        val account = ClubFinance(100_000.0, 100_000.0, 0.0, 1, VenuePrices(10_000, 25_000, 1_000_000),
            openingRankIndex = 0)
        val opening = CareerOpening(career, squads, league.clubNames.mapValues {
            OpeningClub(initialTactic, TrainingFocus(), account)
        })
        return ManagerFlow(opening, directory)
    }

    @Test
    fun `legacy career archives reopen with their saved tactic and default training`() {
        val directory = folder.newFolder().toPath()
        val career = ManagerCareer(league, "test-v1", neutralFormation)
        val archive = CareerArchive(directory, career)
        for (version in listOf(1, 2, 5)) {
            Files.write(directory.resolve("career-$version.pcc"), legacyPayload(version))
            val loaded = (archive.load(version) as CareerArchiveLoad.Loaded).hub
            assertEquals(listOf(CareerParticipant(manager, customTactic)), loaded.participants)
            assertEquals(42u, loaded.turn.seed)
            val expected = squads.roster(0).map {
                if (version < 5) it else it.copy(coaching = PlayerCoaching(PlayerRole.DEFENDER, 99))
            }
            assertEquals(expected, loaded.squads.roster(0))
            assertEquals(null, loaded.finance)
        }
    }

    @Test
    fun `match and training news preserve their origins on a fresh career load`() {
        val directory = folder.newFolder().toPath()
        val career = ManagerCareer(league, "test-v1", neutralFormation)
        val valued = SeasonSquads(league.clubNames.mapValues { (club, _) ->
            squads.roster(club).map { it.copy(name = "Player $club-${it.id}", transferValue = 3_000_000_000L) }
        })
        val score = Score(1, 0)
        val progress = league.progress().record(score)
        val match = PlayedLeagueMatch(league.fixtures.first(),
            MatchOutcome(score, emptyList(), emptyList(), listOf(Injury(0, 2, 0, 3)), 0u), progress)
        val news = NewsFeed().afterMatch(match, valued)
        val (available, combined) = WeeklyAvailability.apply(1, valued.afterMatch(match), news, GameRandom(0u))
        val turn = career.restore(CareerState(listOf(CareerParticipant(manager, initialTactic)), available, null, combined),
            42u, progress.playedScores)
        CareerArchive(directory, career).save(0, turn)

        val restarted = CareerArchive(directory, ManagerCareer(league, "test-v1", neutralFormation))
        val injuries = (restarted.load(0) as CareerArchiveLoad.Loaded).hub.news(NewsCategory.INJURIES)
        assertEquals(CareerNews(NewsCategory.INJURIES, 1, 0, "Player 0-2", absence = AbsenceCause.INJURY,
            duration = 3, injuryContext = InjuryContext.MATCH), injuries.first())
        assertEquals(setOf(InjuryContext.TRAINING), injuries.drop(1).map { it.injuryContext }.toSet())
        assertEquals(combined.records, injuries)
    }

    @Test
    fun `version ten injury news stays neutral after loading and resaving`() {
        val directory = folder.newFolder().toPath()
        val career = ManagerCareer(league, "test-v1", neutralFormation)
        val archive = CareerArchive(directory, career)
        val records = listOf(
            CareerNews(NewsCategory.INJURIES, 1, 0, "Injured", absence = AbsenceCause.INJURY, duration = 2),
            CareerNews(NewsCategory.SUSPENSIONS, 1, 1, "Suspended", absence = AbsenceCause.RED_CARD, duration = 1),
        )
        val path = directory.resolve("career-0.pcc")
        val original = legacyPayload(10, records)
        Files.write(path, original)

        val loaded = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        assertEquals(records, loaded.state.news.records)
        assertArrayEquals(original, Files.readAllBytes(path))
        archive.save(1, loaded)
        assertEquals(records, (archive.load(1) as CareerArchiveLoad.Loaded).hub.state.news.records)
    }

    private fun legacyPayload(version: Int, news: List<CareerNews> = emptyList()): ByteArray {
        val payload = ByteArrayOutputStream()
        DataOutputStream(payload).use { output ->
            output.writeInt(0x50434341)
            output.writeInt(version)
            output.writeUTF("test-v1")
            output.writeUTF(OriginalMatchRules.version)
            if (version >= 2) output.writeInt(1)
            output.writeUTF(manager.name)
            output.writeInt(manager.clubId)
            if (version == 1) output.writeInt(42)
            output.writeUTF(customTactic.name)
            customTactic.matrix.words().forEach(output::writeByte)
            if (version >= 3) repeat(3) { output.writeByte(25) }
            if (version >= 4) output.writeInt(manager.clubId)
            if (version >= 2) output.writeInt(42)
            output.writeInt(0)
            repeat(2) { club ->
                output.writeInt(squads.roster(club).size)
                for (player in squads.roster(club)) {
                    output.writeInt(player.id)
                    output.writeInt(player.position)
                    output.writeInt(player.rating)
                    output.writeBoolean(player.goalkeeper)
                    output.writeBoolean(player.foreign)
                    output.writeByte(0)
                    output.writeByte(0)
                    if (version >= 2) repeat(3) { output.writeBoolean(false) }
                    if (version >= 5) {
                        output.writeByte(PlayerRole.DEFENDER.ordinal)
                        output.writeByte(99)
                    }
                    if (version >= 6) output.writeBoolean(false)
                    if (version >= 7) output.writeLong(0)
                }
            }
            if (version >= 8) output.writeInt(0)
            if (version >= 2) {
                output.writeBoolean(false)
                output.writeInt(0)
                output.writeInt(news.size)
                for (item in news) {
                    output.writeByte(item.category.ordinal)
                    output.writeInt(item.matchday)
                    output.writeInt(item.clubId)
                    output.writeBoolean(true)
                    output.writeUTF(checkNotNull(item.playerName))
                    output.writeBoolean(false)
                    output.writeLong(-1)
                    output.writeBoolean(true)
                    output.writeInt(checkNotNull(item.absence).ordinal)
                    output.writeBoolean(true)
                    output.writeInt(checkNotNull(item.duration))
                    output.writeBoolean(false)
                }
            }
            val checksum = CRC32().apply { update(payload.toByteArray()) }.value
            output.writeInt(checksum.toInt())
        }
        return payload.toByteArray()
    }

}
