package it.pccalcio.domain

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.zip.CRC32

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
    class Loaded internal constructor(val hub: CareerTurn.Hub) : CareerArchiveLoad
}

enum class CareerArchiveWrite { SAVED, CONFIRM_OVERWRITE }

class CareerArchive(private val directory: Path, private val career: ManagerCareer) {
    val slots: IntRange get() = 0..9

    fun entries(): List<CareerArchiveEntry> = slots.map { slot ->
        when (val saved = load(slot)) {
            is CareerArchiveLoad.Loaded -> CareerArchiveEntry.Saved(saved.hub.manager, saved.hub.fixture.matchday)
            CareerArchiveLoad.Empty -> CareerArchiveEntry.Empty
            CareerArchiveLoad.Damaged -> CareerArchiveEntry.Damaged
            CareerArchiveLoad.Incompatible -> CareerArchiveEntry.Incompatible
        }
    }

    fun load(slot: Int): CareerArchiveLoad {
        val target = file(slot)
        return try {
            val data = Files.newByteChannel(target).use { channel ->
                val size = channel.size()
                require(size in 1..MAX_BYTES.toLong())
                ByteArray(size.toInt()).also { bytes ->
                    val input = DataInputStream(Channels.newInputStream(channel))
                    input.readFully(bytes)
                    require(input.read() == -1)
                }
            }
            CareerArchiveLoad.Loaded(decode(data))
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

    fun save(slot: Int, hub: CareerTurn.Hub, overwrite: Boolean = false): CareerArchiveWrite = synchronized(writeLock) {
        val target = file(slot)
        require(hub.owner === career) { "Cannot save a turn from another career engine instance" }
        if (!overwrite && !Files.notExists(target)) return@synchronized CareerArchiveWrite.CONFIRM_OVERWRITE
        val data = encode(hub)
        require(data.size <= MAX_BYTES)
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, ".career-", ".tmp")
        try {
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { output ->
                val buffer = ByteBuffer.wrap(data)
                while (buffer.hasRemaining()) output.write(buffer)
                output.force(true)
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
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
            }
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
        val body = payload.toByteArray()
        return ByteBuffer.allocate(body.size + Int.SIZE_BYTES)
            .put(body).putInt(checksum(body, body.size)).array()
    }

    private fun decode(data: ByteArray): CareerTurn.Hub {
        require(data.size >= 3 * Int.SIZE_BYTES) { "Truncated career archive" }
        val size = data.size - Int.SIZE_BYTES
        require(ByteBuffer.wrap(data, size, Int.SIZE_BYTES).int == checksum(data, size)) { "Damaged career archive" }
        return DataInputStream(ByteArrayInputStream(data, 0, size)).use { input ->
            require(input.readInt() == MAGIC) { "Not a career archive" }
            val version = input.readInt()
            if (version !in 1..FORMAT) throw IncompatibleArchive()
            val league = input.readUTF()
            val rules = input.readUTF()
            if (league != career.leagueVersion || rules != career.matchRulesVersion) throw IncompatibleArchive()
            val seed: UInt
            val participants = if (version == 1) {
                val manager = CareerManager(input.readUTF(), input.readInt())
                seed = input.readInt().toUInt()
                listOf(CareerParticipant(manager, input.readTactic()))
            } else {
                List(input.count(1..career.season.clubNames.size)) {
                    CareerParticipant(CareerManager(input.readUTF(), input.readInt()), input.readTactic())
                }.also { seed = input.readInt().toUInt() }
            }
            val scores = List(input.count(0..career.season.fixtures.size)) { Score(input.readInt(), input.readInt()) }
            val rosters = career.season.clubNames.keys.sorted().associateWith {
                List(input.count(1..MAX_ROSTER)) { input.readPlayer(version) }
            }
            val market = if (version == 1) null else input.readMarket(participants.map { it.manager.clubId }.toSet())
            val cash = if (version == 1) emptyMap() else
                List(input.count(0..participants.size)) { input.readInt() to input.readStatement() }.toMap()
            require(cash.keys.all { club -> participants.any { it.manager.clubId == club } })
            val news = if (version == 1) NewsFeed() else
                NewsFeed(List(input.count(0..NewsFeed.MAX_RECORDS)) { input.readNews() })
            require(input.read() == -1) { "Unexpected career archive data" }
            career.restore(CareerState(participants, SeasonSquads(rosters), market, news, cash), seed, scores)
        }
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
        return SeasonPlayer(id, position, rating, absence, cards, goalkeeper, foreign, name, origin, basePosition)
    }

    private fun DataOutputStream.writeMarket(market: PlayerMarket?) {
        writeBoolean(market != null)
        if (market == null) return
        career.season.clubNames.keys.sorted().forEach { club ->
            writeFinance(market.accounts.getValue(club))
            writeByte(market.purchasedOn[club] ?: 0)
        }
    }

    private fun DataInputStream.readMarket(clubs: Set<Int>): PlayerMarket? {
        if (!readBoolean()) return null
        val counters = mutableMapOf<Int, Int>()
        val accounts = career.season.clubNames.keys.sorted().associateWith { club ->
            readFinance().also {
                val day = readUnsignedByte()
                if (day > 0) counters[club] = day
            }
        }
        return PlayerMarket(accounts, clubs, counters)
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
    }

    private fun DataInputStream.readFinance(): ClubFinance =
        ClubFinance(readDouble(), readDouble(), readDouble(), readInt(), VenuePrices(readInt(), readInt(), readInt()),
            readDouble(), readDouble(), readLong(), readLong(), readNullableInt(), readDouble())

    private fun DataOutputStream.writeStatement(cash: WeeklyCash) {
        writeFinance(cash.previous)
        writeFinance(cash.current)
        writeLong(cash.ticketRevenue)
        writeLong(cash.advertisingRevenue)
        writeDouble(cash.operatingExpense)
        writeDouble(cash.resultBonus)
        writeDouble(cash.interest)
        writeDouble(cash.installment)
    }

    private fun DataInputStream.readStatement(): WeeklyCash =
        WeeklyCash(readFinance(), readFinance(), readLong(), readLong(), readDouble(), readDouble(), readDouble(), readDouble())

    private fun DataOutputStream.writeNews(news: CareerNews) {
        writeByte(news.category.ordinal)
        writeInt(news.matchday)
        writeInt(news.clubId)
        writeName(news.playerName)
        writeNullableInt(news.relatedClubId)
        writeLong(news.amount ?: -1)
        writeNullableInt(news.absence?.ordinal)
        writeNullableInt(news.duration)
    }

    private fun DataInputStream.readNews(): CareerNews {
        val index = countByte(NewsCategory.entries.lastIndex)
        return CareerNews(NewsCategory.entries[index], readInt(), readInt(), readName(), readNullableInt(),
            readLong().takeUnless { it == -1L }, readNullableInt()?.let {
                require(it in AbsenceCause.entries.indices)
                AbsenceCause.entries[it]
            }, readNullableInt())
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

    private fun checksum(data: ByteArray, size: Int): Int = CRC32().apply { update(data, 0, size) }.value.toInt()

    private class IncompatibleArchive : IOException()

    private companion object {
        const val MAGIC = 0x50434341
        const val FORMAT = 2
        const val MAX_BYTES = 1_048_576
        const val MAX_ROSTER = 128
        val writeLock = Any()
    }
}
