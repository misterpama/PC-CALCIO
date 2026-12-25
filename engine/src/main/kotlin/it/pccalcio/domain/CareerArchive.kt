package it.pccalcio.domain

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path

sealed interface CareerArchiveEntry {
    data object Empty : CareerArchiveEntry
    data object Damaged : CareerArchiveEntry
    data object Incompatible : CareerArchiveEntry
    data class Saved(val manager: CareerManager, val matchday: Int) : CareerArchiveEntry
}

sealed interface CareerArchiveLoad {
    data object Empty : CareerArchiveLoad
    data object Damaged : CareerArchiveLoad
    data object Incompatible : CareerArchiveLoad
    class Loaded internal constructor(val hub: CareerTurn.Hub, internal val savedManager: CareerManager) : CareerArchiveLoad
}

enum class CareerArchiveWrite { SAVED, CONFIRM_OVERWRITE }

class CareerArchive(private val directory: Path, private val career: ManagerCareer) {
    val slots: IntRange get() = 0..9

    fun entries(): List<CareerArchiveEntry> = slots.map { slot ->
        when (val saved = load(slot)) {
            is CareerArchiveLoad.Loaded -> CareerArchiveEntry.Saved(saved.savedManager, saved.hub.fixture.matchday)
            CareerArchiveLoad.Empty -> CareerArchiveEntry.Empty
            CareerArchiveLoad.Damaged -> CareerArchiveEntry.Damaged
            CareerArchiveLoad.Incompatible -> CareerArchiveEntry.Incompatible
        }
    }

    fun load(slot: Int): CareerArchiveLoad {
        val target = file(slot)
        return try {
            ArchiveFiles.read(target, MAX_BYTES).use(::decode)
        } catch (_: NoSuchFileException) {
            CareerArchiveLoad.Empty
        } catch (_: IncompatibleArchive) {
            CareerArchiveLoad.Incompatible
        } catch (_: IOException) {
            CareerArchiveLoad.Damaged
        } catch (_: IllegalArgumentException) {
            CareerArchiveLoad.Damaged
        }
    }

    fun save(slot: Int, hub: CareerTurn.Hub, overwrite: Boolean = false): CareerArchiveWrite = synchronized(ArchiveFiles.writeLock) {
        val target = file(slot)
        require(hub.owner === career) { "Cannot save a turn from another career engine instance" }
        if (!overwrite && !Files.notExists(target)) return@synchronized CareerArchiveWrite.CONFIRM_OVERWRITE
        ArchiveFiles.replace(target, encode(hub), MAX_BYTES)
        CareerArchiveWrite.SAVED
    }

    private fun file(slot: Int): Path {
        require(slot in slots) { "Invalid career slot $slot" }
        return directory.resolve("career-$slot.pcc")
    }

    private fun encode(hub: CareerTurn.Hub): ByteArray {
        val payload = ByteArrayOutputStream()
        DataOutputStream(payload).use { output ->
            output.writeInt(MAGIC)
            output.writeInt(FORMAT)
            output.writeUTF(career.leagueVersion)
            output.writeUTF(career.matchRulesVersion)
            output.writeInt(hub.participants.size)
            hub.participants.forEach { participant ->
                output.writeUTF(participant.manager.name)
                output.writeInt(participant.manager.clubId)
                output.writeTactic(participant.tactic)
                output.writeByte(participant.training.defence)
                output.writeByte(participant.training.midfield)
                output.writeByte(participant.training.attack)
            }
            output.writeInt(hub.manager.clubId)
            output.writeInt(hub.turn.seed.toInt())
            val scores = hub.progress.playedScores
            output.writeInt(scores.size)
            scores.forEach { score ->
                output.writeInt(score.home)
                output.writeInt(score.away)
            }
            for (club in career.season.clubNames.keys.sorted()) {
                val roster = hub.squads.roster(club)
                require(roster.size in 1..MAX_ROSTER)
                output.writeInt(roster.size)
                roster.forEach { player -> output.writePlayer(player) }
            }
            output.writeInt(hub.squads.worldXi.size)
            hub.squads.worldXi.forEach { player -> output.writePlayer(player) }
            output.writeMarket(hub.state.market)
            output.writeInt(hub.state.statements.size)
            hub.state.statements.forEach { (club, cash) ->
                output.writeInt(club)
                output.writeStatement(cash)
            }
            val news = hub.state.news.records
            output.writeInt(news.size)
            news.forEach { output.writeNews(it) }
        }
        return payload.toByteArray()
    }

    private fun decode(input: DataInputStream): CareerArchiveLoad.Loaded {
        require(input.readInt() == MAGIC) { "Not a career archive" }
        val version = input.readInt()
        if (version !in 1..FORMAT) throw IncompatibleArchive()
        val league = input.readUTF()
        val rules = input.readUTF()
        if (league != career.leagueVersion || rules != career.matchRulesVersion) throw IncompatibleArchive()
        val legacySeed: UInt?
        val participants = if (version == 1) {
            val manager = CareerManager(input.readUTF(), input.readInt())
            legacySeed = input.readInt().toUInt()
            listOf(CareerParticipant(manager, input.readTactic()))
        } else {
            List(input.count(1..career.season.clubNames.size)) {
                val manager = CareerManager(input.readUTF(), input.readInt())
                val tactic = input.readTactic()
                val training = if (version < 3) TrainingFocus() else
                    TrainingFocus(input.readUnsignedByte(), input.readUnsignedByte(), input.readUnsignedByte())
                CareerParticipant(manager, tactic, training)
            }.also { legacySeed = null }
        }
        val savedClub = if (version >= 4) input.readInt() else null
        val seed = legacySeed ?: input.readInt().toUInt()
        val scores = List(input.count(0..career.season.fixtures.size)) { Score(input.readInt(), input.readInt()) }
        val leagueRosters = career.season.clubNames.keys.sorted().associateWith {
            List(input.count(1..MAX_ROSTER)) { input.readPlayer(version) }
        }
        val worldXi = if (version >= 8) List(input.count(0..MAX_ROSTER)) { input.readPlayer(version) } else emptyList()
        val rosters = if (worldXi.isEmpty()) leagueRosters else leagueRosters + (WORLD_XI_CLUB to worldXi)
        val market = if (version == 1) null else input.readMarket(participants.map { it.manager.clubId }.toSet(), version)
        val cash = if (version == 1) emptyMap() else
            List(input.count(0..participants.size)) { input.readInt() to input.readStatement(version) }.toMap()
        val news = if (version == 1) NewsFeed() else
            NewsFeed(List(input.count(0..NewsFeed.MAX_RECORDS)) { input.readNews(version) })
        require(input.read() == -1) { "Unexpected career archive data" }
        val hub = career.restore(CareerState(participants, SeasonSquads(rosters), market, news, cash), seed, scores)
        val savedManager = if (savedClub == null) hub.manager else {
            require(hub.fixture.involves(savedClub))
            requireNotNull(participants.firstOrNull { it.manager.clubId == savedClub }).manager
        }
        return CareerArchiveLoad.Loaded(hub, savedManager)
    }

    private fun DataInputStream.count(range: IntRange): Int = readInt().also { require(it in range) }

    private fun DataOutputStream.writeTactic(tactic: Tactic) {
        writeUTF(tactic.name)
        tactic.matrix.words().forEach(::writeByte)
    }

    private fun DataInputStream.readTactic(): Tactic =
        Tactic(readUTF(), TacticMatrix(List(TacticMatrix.WORD_COUNT) { readUnsignedByte() }))

    private fun DataOutputStream.writePlayer(player: SeasonPlayer) {
        writeInt(player.id)
        writeInt(player.position)
        writeInt(player.rating)
        writeBoolean(player.goalkeeper)
        writeBoolean(player.foreign)
        writeByte(player.accumulatedYellows)
        val absence = player.absence
        writeByte(absence?.let { it.cause.ordinal + 1 } ?: 0)
        if (absence != null) {
            writeInt(absence.startRound)
            writeInt(absence.duration)
        }
        writeName(player.name)
        writeNullableInt(player.originClubId)
        writeNullableInt(player.basePosition)
        writeByte(player.coaching?.role?.ordinal ?: -1)
        player.coaching?.let { writeByte(it.selectionFactor) }
        writeBoolean(player.skills != null)
        player.skills?.let {
            writeByte(it.speed)
            writeByte(it.endurance)
            writeByte(it.agility)
            writeByte(it.quality)
        }
        writeLong(player.transferValue ?: 0L)
    }

    private fun DataInputStream.readPlayer(version: Int): SeasonPlayer {
        val id = readInt()
        val position = readInt()
        val rating = readInt()
        val goalkeeper = readBoolean()
        val foreign = readBoolean()
        val cards = readUnsignedByte()
        val cause = readUnsignedByte()
        require(cause in 0..AbsenceCause.entries.size)
        val absence = if (cause == 0) null else PlayerAbsence(AbsenceCause.entries[cause - 1], readInt(), readInt())
        val name = if (version == 1) null else readName()
        val origin = if (version == 1) null else readNullableInt()
        val basePosition = if (version == 1) null else readNullableInt()
        val role = if (version < 5) -1 else readByte().toInt()
        require(role in -1..PlayerRole.entries.lastIndex)
        val coaching = if (role < 0) null else PlayerCoaching(PlayerRole.entries[role], readUnsignedByte())
        val skills = if (version >= 6 && readBoolean())
            PlayerSkills(readUnsignedByte(), readUnsignedByte(), readUnsignedByte(), readUnsignedByte()) else null
        val value = if (version >= 7) readLong().takeUnless { it == 0L } else null
        return SeasonPlayer(id, position, rating, absence, cards, goalkeeper, foreign, name, origin, basePosition, coaching, skills, value)
    }

    private fun DataOutputStream.writeMarket(market: PlayerMarket?) {
        writeBoolean(market != null)
        if (market == null) return
        career.season.clubNames.keys.sorted().forEach { club ->
            writeFinance(market.accounts.getValue(club))
            writeByte(market.negotiatedOn[club] ?: 0)
        }
        writeInt(market.listings.size)
        market.slots.forEach { (slot, listing) ->
            writeByte(slot)
            writeInt(listing.sellingClub)
            writeInt(listing.playerId)
            writeLong(listing.askingPrice)
            writeByte(listing.listedOn)
            writeNullableInt(listing.bestOffer?.buyer)
            listing.bestOffer?.let { writeLong(it.price) }
        }
    }

    private fun DataInputStream.readMarket(clubs: Set<Int>, version: Int): PlayerMarket? {
        if (!readBoolean()) return null
        val counters = mutableMapOf<Int, Int>()
        val accounts = career.season.clubNames.keys.sorted().associateWith { club ->
            readFinance(version).also {
                val day = readUnsignedByte()
                if (day > 0) counters[club] = day
            }
        }
        val listings = if (version < 7) emptyMap() else buildMap {
            repeat(count(0..PlayerMarket.MAX_LISTINGS)) { index ->
                val slot = if (version >= 9) countByte(PlayerMarket.MAX_LISTINGS - 1) else index
                require(slot !in this)
                put(slot, readListing())
            }
        }
        return PlayerMarket(accounts, clubs, counters, listings)
    }

    private fun DataInputStream.readListing(): MarketListing {
        val club = readInt()
        val player = readInt()
        val price = readLong()
        val day = readUnsignedByte()
        return MarketListing(club, player, price, day, readNullableInt()?.let { MarketOffer(it, readLong()) })
    }

    private fun DataOutputStream.writeFinance(finance: ClubFinance) {
        writeDouble(finance.operatingBase)
        writeDouble(finance.cash)
        writeDouble(finance.credit)
        writeInt(finance.repaymentWeeks)
        writeInt(finance.venue.capacity)
        writeInt(finance.venue.ticketPrice)
        writeInt(finance.venue.advertisingPrice)
        writeDouble(finance.winBonus)
        writeDouble(finance.drawBonus)
        writeLong(finance.purchased)
        writeLong(finance.sold)
        writeNullableInt(finance.openingRankIndex)
        writeDouble(finance.priorCash)
        writeByte(finance.televisionAwards)
        writeByte(finance.lastTelevisedMatchday ?: 0)
    }

    private fun DataInputStream.readFinance(version: Int): ClubFinance =
        ClubFinance(readDouble(), readDouble(), readDouble(), readInt(), VenuePrices(readInt(), readInt(), readInt()),
            readDouble(), readDouble(), readLong(), readLong(), readNullableInt(), readDouble(),
            if (version >= 9) readUnsignedByte() else 0,
            if (version >= 9) readUnsignedByte().takeUnless { it == 0 } else null)

    private fun DataOutputStream.writeStatement(cash: WeeklyCash) {
        writeFinance(cash.previous)
        writeFinance(cash.current)
        writeLong(cash.ticketRevenue)
        writeLong(cash.advertisingRevenue)
        writeDouble(cash.operatingExpense)
        writeDouble(cash.resultBonus)
        writeDouble(cash.interest)
        writeDouble(cash.installment)
        writeLong(cash.televisionRevenue)
        writeBoolean(cash.reconcileTelevisionOnArrival)
        writeBoolean(cash.previousSeason)
    }

    private fun DataInputStream.readStatement(version: Int): WeeklyCash =
        WeeklyCash(readFinance(version), readFinance(version), readLong(), readLong(), readDouble(), readDouble(),
            readDouble(), readDouble(), if (version >= 9) readLong() else 0, version >= 9 && readBoolean(),
            version >= 10 && readBoolean())

    private fun DataOutputStream.writeNews(news: CareerNews) {
        writeByte(news.category.ordinal)
        writeInt(news.matchday)
        writeInt(news.clubId)
        writeName(news.playerName)
        writeNullableInt(news.relatedClubId)
        writeLong(news.amount ?: -1)
        writeNullableInt(news.absence?.ordinal)
        writeNullableInt(news.duration)
        writeNullableInt(news.marketAction?.ordinal)
        if (news.category == NewsCategory.INJURIES) writeByte(news.injuryContext?.let { it.ordinal + 1 } ?: 0)
    }

    private fun DataInputStream.readNews(version: Int): CareerNews {
        val category = NewsCategory.entries[countByte(NewsCategory.entries.lastIndex)]
        return CareerNews(category, readInt(), readInt(), readName(), readNullableInt(),
            readLong().takeUnless { it == -1L }, readNullableInt()?.let {
                require(it in AbsenceCause.entries.indices)
                AbsenceCause.entries[it]
            }, readNullableInt(), if (version < 7) null else readNullableInt()?.let {
                require(it in MarketNewsAction.entries.indices)
                MarketNewsAction.entries[it]
            }, if (version >= 11 && category == NewsCategory.INJURIES) {
                InjuryContext.entries.getOrNull(countByte(InjuryContext.entries.size) - 1)
            } else null)
    }

    private fun DataInputStream.countByte(max: Int): Int = readUnsignedByte().also { require(it <= max) }

    private fun DataOutputStream.writeName(name: String?) {
        writeBoolean(name != null)
        name?.let(::writeUTF)
    }

    private fun DataInputStream.readName(): String? = if (readBoolean()) readUTF() else null

    private fun DataOutputStream.writeNullableInt(value: Int?) {
        writeBoolean(value != null)
        value?.let(::writeInt)
    }

    private fun DataInputStream.readNullableInt(): Int? = if (readBoolean()) readInt() else null

    private class IncompatibleArchive : IOException()

    private companion object {
        const val MAGIC = 0x50434341
        const val FORMAT = 11
        const val MAX_BYTES = 1_048_576
        const val MAX_ROSTER = 128
    }
}
