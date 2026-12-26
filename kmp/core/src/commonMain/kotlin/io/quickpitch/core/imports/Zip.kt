package io.quickpitch.core.imports

/** Reads files out of a zip by its central directory. */
internal class Zip(private val bytes: ByteArray) {
    private class Entry(val method: Int, val compressed: Int, val offset: Int)

    private val entries: Map<String, Entry> = readDirectory()
    val names: Set<String> get() = entries.keys

    fun read(name: String): ByteArray? {
        val entry = entries[name] ?: return null
        if (u32(entry.offset) != 0x04034b50) throw BadFileException("Damaged file")
        val start = entry.offset + 30 + u16(entry.offset + 26) + u16(entry.offset + 28)
        val end = start + entry.compressed
        if (end > bytes.size || end < start) throw BadFileException("Damaged file")
        return when (entry.method) {
            0 -> bytes.copyOfRange(start, end)
            8 -> inflate(bytes, start, end)
            else -> throw BadFileException("Unsupported compression")
        }
    }

    fun text(name: String): String? = read(name)?.decodeToString()?.removePrefix("\uFEFF")

    private fun readDirectory(): Map<String, Entry> {
        val earliest = maxOf(0, bytes.size - 22 - 65535)
        val eocd = (bytes.size - 22 downTo earliest).firstOrNull { u32(it) == 0x06054b50 } ?: throw BadFileException("Damaged file")
        val result = mutableMapOf<String, Entry>()
        var at = u32(eocd + 16)
        repeat(u16(eocd + 10)) {
            if (u32(at) != 0x02014b50) throw BadFileException("Damaged file")
            val nameLength = u16(at + 28)
            if (at + 46 + nameLength > bytes.size) throw BadFileException("Damaged file")
            val name = bytes.decodeToString(at + 46, at + 46 + nameLength)
            result[name] = Entry(u16(at + 10), u32(at + 20), u32(at + 42))
            at += 46 + nameLength + u16(at + 30) + u16(at + 32)
        }
        return result
    }

    private fun u8(at: Int): Int = if (at in bytes.indices) bytes[at].toInt() and 0xff else throw BadFileException("Damaged file")
    private fun u16(at: Int): Int = u8(at) or (u8(at + 1) shl 8)
    private fun u32(at: Int): Int = u16(at) or (u16(at + 2) shl 16)
}
