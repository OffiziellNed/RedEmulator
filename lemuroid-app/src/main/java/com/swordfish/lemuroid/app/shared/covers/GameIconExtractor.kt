package com.swordfish.lemuroid.app.shared.covers

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.Inflater

/**
 * Red Emulator: reads the icon a game carries inside its own file.
 *
 * - PBP (PSP EBOOT and PS1 "PSX EBOOT"): the header points straight at ICON0.PNG.
 * - ISO (PSP UMD image): ICON0.PNG lives at /PSP_GAME/ICON0.PNG in the ISO 9660 file system.
 * - CSO (compressed ISO, CISO v1): same as ISO, read block by block through raw deflate.
 *
 * PS1 BIN/CUE/CHD images have no icon inside, so they are not handled here.
 */
object GameIconExtractor {
    private const val SECTOR = 2048
    private const val MAX_ICON_BYTES = 2 * 1024 * 1024
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())

    fun supports(extension: String): Boolean = extension.lowercase() in setOf("pbp", "iso", "cso")

    fun extract(
        channel: FileChannel,
        extension: String,
    ): ByteArray? =
        runCatching {
            when (extension.lowercase()) {
                "pbp" -> fromPbp(channel)
                "iso" -> fromIso(PlainImage(channel))
                "cso" -> CsoImage.open(channel)?.let { fromIso(it) }
                else -> null
            }
        }.getOrNull()?.takeIf { isPng(it) }

    private fun isPng(bytes: ByteArray) = bytes.size > 8 && bytes.copyOfRange(0, 4).contentEquals(PNG_MAGIC)

    // ---------------------------------------------------------------- PBP

    private fun fromPbp(channel: FileChannel): ByteArray? {
        val header = readAt(channel, 0, 40) ?: return null
        if (header[0] != 0.toByte() || header[1] != 'P'.code.toByte() ||
            header[2] != 'B'.code.toByte() || header[3] != 'P'.code.toByte()
        ) {
            return null
        }
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val iconOffset = buffer.getInt(12).toLong() and 0xFFFFFFFFL
        val nextOffset = buffer.getInt(16).toLong() and 0xFFFFFFFFL
        val size = nextOffset - iconOffset
        if (size <= 0 || size > MAX_ICON_BYTES) return null
        return readAt(channel, iconOffset, size.toInt())
    }

    // ---------------------------------------------------------------- ISO 9660

    private interface SectorImage {
        fun read(
            offset: Long,
            length: Int,
        ): ByteArray?
    }

    private class PlainImage(private val channel: FileChannel) : SectorImage {
        override fun read(
            offset: Long,
            length: Int,
        ) = readAt(channel, offset, length)
    }

    private fun fromIso(image: SectorImage): ByteArray? {
        val pvd = image.read(16L * SECTOR, SECTOR) ?: return null
        // Primary volume descriptor: type 1, "CD001"
        if (pvd[0] != 1.toByte() || String(pvd, 1, 5, Charsets.US_ASCII) != "CD001") return null
        val root = DirRecord.parse(pvd, 156) ?: return null
        val pspGame = findEntry(image, root, "PSP_GAME") ?: return null
        val icon = findEntry(image, pspGame, "ICON0.PNG") ?: return null
        if (icon.isDirectory || icon.size <= 0 || icon.size > MAX_ICON_BYTES) return null
        return image.read(icon.extent * SECTOR, icon.size.toInt())
    }

    private class DirRecord(val extent: Long, val size: Long, val isDirectory: Boolean, val name: String) {
        companion object {
            fun parse(
                data: ByteArray,
                offset: Int,
            ): DirRecord? {
                if (offset >= data.size) return null
                val length = data[offset].toInt() and 0xFF
                if (length < 34 || offset + length > data.size) return null
                val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                val extent = buffer.getInt(offset + 2).toLong() and 0xFFFFFFFFL
                val size = buffer.getInt(offset + 10).toLong() and 0xFFFFFFFFL
                val flags = data[offset + 25].toInt()
                val nameLength = data[offset + 32].toInt() and 0xFF
                val name = String(data, offset + 33, nameLength, Charsets.US_ASCII).substringBefore(';')
                return DirRecord(extent, size, flags and 0x02 != 0, name)
            }
        }
    }

    private fun findEntry(
        image: SectorImage,
        directory: DirRecord,
        name: String,
    ): DirRecord? {
        val size = directory.size.coerceAtMost(64L * SECTOR).toInt()
        val data = image.read(directory.extent * SECTOR, size) ?: return null
        var offset = 0
        while (offset < data.size) {
            val length = data[offset].toInt() and 0xFF
            if (length == 0) {
                // Records never cross a sector boundary: jump to the next sector.
                offset = (offset / SECTOR + 1) * SECTOR
                continue
            }
            val record = DirRecord.parse(data, offset) ?: break
            if (record.name.equals(name, ignoreCase = true)) return record
            offset += length
        }
        return null
    }

    // ---------------------------------------------------------------- CSO (CISO v1)

    private class CsoImage(
        private val channel: FileChannel,
        private val blockSize: Int,
        private val align: Int,
        private val index: LongArray,
    ) : SectorImage {
        companion object {
            fun open(channel: FileChannel): CsoImage? {
                val header = readAt(channel, 0, 24) ?: return null
                if (String(header, 0, 4, Charsets.US_ASCII) != "CISO") return null
                val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val totalBytes = buffer.getLong(8)
                val blockSize = buffer.getInt(16)
                val align = header[21].toInt() and 0xFF
                if (blockSize <= 0 || totalBytes <= 0) return null
                val blocks = ((totalBytes + blockSize - 1) / blockSize).toInt()
                // Only the first blocks are needed to reach the PSP_GAME folder and its icon,
                // but the index is small (4 bytes per block), so read it all.
                val indexBytes = readAt(channel, 24, (blocks + 1) * 4) ?: return null
                val indexBuffer = ByteBuffer.wrap(indexBytes).order(ByteOrder.LITTLE_ENDIAN)
                val index = LongArray(blocks + 1) { indexBuffer.getInt(it * 4).toLong() and 0xFFFFFFFFL }
                return CsoImage(channel, blockSize, align, index)
            }
        }

        private fun readBlock(block: Int): ByteArray? {
            if (block < 0 || block + 1 >= index.size) return null
            val raw = index[block]
            val plain = raw and 0x80000000L != 0L
            val start = (raw and 0x7FFFFFFFL) shl align
            val end = (index[block + 1] and 0x7FFFFFFFL) shl align
            val length = (end - start).toInt()
            if (length <= 0) return null
            val data = readAt(channel, start, length) ?: return null
            if (plain) return data.copyOf(blockSize)
            val inflater = Inflater(true)
            return try {
                inflater.setInput(data)
                val out = ByteArray(blockSize)
                var produced = 0
                while (produced < blockSize && !inflater.finished()) {
                    val n = inflater.inflate(out, produced, blockSize - produced)
                    if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                    produced += n
                }
                out
            } finally {
                inflater.end()
            }
        }

        override fun read(
            offset: Long,
            length: Int,
        ): ByteArray? {
            val out = ByteArrayOutputStream(length)
            var position = offset
            var remaining = length
            while (remaining > 0) {
                val block = (position / blockSize).toInt()
                val within = (position % blockSize).toInt()
                val data = readBlock(block) ?: return null
                val take = minOf(remaining, blockSize - within)
                out.write(data, within, take)
                position += take
                remaining -= take
            }
            return out.toByteArray()
        }
    }

    // ---------------------------------------------------------------- IO

    private fun readAt(
        channel: FileChannel,
        offset: Long,
        length: Int,
    ): ByteArray? {
        if (length <= 0 || offset < 0) return null
        val buffer = ByteBuffer.allocate(length)
        var position = offset
        while (buffer.hasRemaining()) {
            val n = channel.read(buffer, position)
            if (n <= 0) break
            position += n
        }
        return if (buffer.position() == length) buffer.array() else null
    }
}
