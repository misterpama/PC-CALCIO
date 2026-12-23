package it.pccalcio.domain

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.time.Clock
import java.time.Instant

sealed interface TacticArchiveEntry {
    data class Saved(val tactic: ArchivedTactic, val savedAt: Instant) : TacticArchiveEntry
    data object Empty : TacticArchiveEntry
    data object Damaged : TacticArchiveEntry
    data object Incompatible : TacticArchiveEntry
}

sealed interface TacticArchiveWrite {
    data class Saved(val slot: Int) : TacticArchiveWrite
    data class ConfirmOverwrite(val slot: Int) : TacticArchiveWrite
    data object Full : TacticArchiveWrite
}

class TacticArchive(private val directory: Path, private val clock: Clock = Clock.systemUTC()) {
    val slots: IntRange get() = 0..199

    fun entries(): List<TacticArchiveEntry> = slots.map { slot ->
        if (Files.notExists(file(slot))) TacticArchiveEntry.Empty else load(slot)
    }

    fun load(slot: Int): TacticArchiveEntry {
        val path = file(slot)
        return try {
            ArchiveFiles.read(path, MAX_BYTES).use { input ->
                require(input.readInt() == MAGIC)
                if (input.readInt() != FORMAT) return TacticArchiveEntry.Incompatible
                val savedAt = Instant.ofEpochMilli(input.readLong())
                val name = input.readUTF()
                val manager = input.readUTF()
                require(name.isNotBlank() && manager.isNotBlank())
                val tactic = Tactic(name, TacticMatrix(List(TacticMatrix.WORD_COUNT) { input.readUnsignedByte() }))
                require(input.read() == -1)
                TacticArchiveEntry.Saved(ArchivedTactic(tactic, manager), savedAt)
            }
        } catch (_: NoSuchFileException) {
            TacticArchiveEntry.Empty
        } catch (_: IOException) {
            TacticArchiveEntry.Damaged
        } catch (_: IllegalArgumentException) {
            TacticArchiveEntry.Damaged
        }
    }

    fun save(tactic: ArchivedTactic, overwrite: Boolean = false): TacticArchiveWrite =
        synchronized(ArchiveFiles.writeLock) {
            require(tactic.tactic.name.isNotBlank() && tactic.managerName.isNotBlank())
            val entries = entries()
            val existing = entries.indexOfFirst { it is TacticArchiveEntry.Saved && it.tactic.tactic.name == tactic.tactic.name }
            if (existing >= 0 && !overwrite) return@synchronized TacticArchiveWrite.ConfirmOverwrite(existing)
            val slot = existing.takeIf { it >= 0 } ?: entries.indexOf(TacticArchiveEntry.Empty)
            if (slot < 0) return@synchronized TacticArchiveWrite.Full
            val buffer = ByteArrayOutputStream()
            DataOutputStream(buffer).use { output ->
                output.writeInt(MAGIC)
                output.writeInt(FORMAT)
                output.writeLong(clock.millis())
                output.writeUTF(tactic.tactic.name)
                output.writeUTF(tactic.managerName)
                tactic.tactic.matrix.words().forEach(output::writeByte)
            }
            ArchiveFiles.replace(file(slot), buffer.toByteArray(), MAX_BYTES)
            TacticArchiveWrite.Saved(slot)
        }

    private fun file(slot: Int): Path {
        require(slot in slots) { "Invalid tactic slot $slot" }
        return directory.resolve("tactic-$slot.pct")
    }

    private companion object {
        const val MAGIC = 0x50434354
        const val FORMAT = 1
        const val MAX_BYTES = 4096
    }
}
