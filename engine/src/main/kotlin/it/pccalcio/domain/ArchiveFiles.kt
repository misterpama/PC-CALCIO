package it.pccalcio.domain

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.zip.CRC32

internal object ArchiveFiles {
    val writeLock = Any()

    fun read(path: Path, maxBytes: Int): DataInputStream {
        val data = Files.newByteChannel(path).use { channel ->
            val size = channel.size()
            require(size in (Int.SIZE_BYTES + 1).toLong()..maxBytes.toLong())
            ByteArray(size.toInt()).also { bytes ->
                val input = DataInputStream(Channels.newInputStream(channel))
                input.readFully(bytes)
                require(input.read() == -1)
            }
        }
        val size = data.size - Int.SIZE_BYTES
        require(ByteBuffer.wrap(data, size, Int.SIZE_BYTES).int == checksum(data, size)) { "Damaged archive" }
        return DataInputStream(ByteArrayInputStream(data, 0, size))
    }

    fun replace(path: Path, payload: ByteArray, maxBytes: Int) {
        require(payload.size <= maxBytes - Int.SIZE_BYTES)
        val bytes = ByteBuffer.allocate(payload.size + Int.SIZE_BYTES)
            .put(payload).putInt(checksum(payload, payload.size)).array()
        val directory = path.toAbsolutePath().parent
        Files.createDirectories(directory)
        val temporary = Files.createTempFile(directory, ".archive-", ".tmp")
        try {
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { output ->
                val data = ByteBuffer.wrap(bytes)
                while (data.hasRemaining()) output.write(data)
                output.force(true)
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun checksum(data: ByteArray, size: Int): Int = CRC32().apply { update(data, 0, size) }.value.toInt()
}
