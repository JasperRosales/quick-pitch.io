package io.quickpitch.core

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Vosk needs its model as a real folder, so the bundled archive is unpacked once per install. */
class SpeechModel(private val target: File, private val open: () -> InputStream) {
    fun install(): File {
        val done = File(target, ".complete")
        if (!done.exists()) {
            target.deleteRecursively()
            GZIPInputStream(open().buffered(1 shl 16), 1 shl 16).use { untar(it, target) }
            done.createNewFile()
        }
        return target.listFiles { file -> File(file, "am").isDirectory }?.firstOrNull() ?: throw IOException("Speech model is incomplete")
    }

    private fun untar(input: InputStream, into: File) {
        val data = DataInputStream(input)
        val header = ByteArray(512)
        val root = into.canonicalFile
        while (true) {
            try { data.readFully(header) } catch (_: EOFException) { return }
            val name = text(header, 0, 100)
            if (name.isEmpty()) return
            val size = text(header, 124, 12).trim().ifEmpty { "0" }.toLong(8)
            val file = File(root, name).canonicalFile
            if (!file.path.startsWith(root.path)) throw IOException("Bad path in archive")
            when (header[156].toInt().toChar()) {
                '5' -> file.mkdirs()
                '0', '\u0000' -> {
                    file.parentFile?.mkdirs()
                    file.outputStream().use { out -> copy(data, out, size) }
                    skip(data, (512 - size % 512) % 512)
                }
                else -> skip(data, (size + 511) / 512 * 512)
            }
        }
    }

    private fun copy(from: DataInputStream, to: java.io.OutputStream, size: Long) {
        val buffer = ByteArray(1 shl 16)
        var left = size
        while (left > 0) {
            val count = minOf(left, buffer.size.toLong()).toInt()
            from.readFully(buffer, 0, count)
            to.write(buffer, 0, count)
            left -= count
        }
    }

    private fun skip(from: DataInputStream, size: Long) = from.readFully(ByteArray(size.toInt()))

    private fun text(bytes: ByteArray, at: Int, length: Int): String {
        var end = at
        while (end < at + length && bytes[end] != 0.toByte()) end++
        return String(bytes, at, end - at, Charsets.UTF_8)
    }
}
