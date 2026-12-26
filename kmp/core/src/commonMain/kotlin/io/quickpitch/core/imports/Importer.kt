package io.quickpitch.core.imports

import io.quickpitch.core.Material
import io.quickpitch.core.MaterialKind
import io.quickpitch.core.Segment

/** Turns a picked file into something you can rehearse with. */
object Importer {
    val extensions = listOf("pptx", "docx", "pdf", "txt", "md")

    /** Throws [BadFileException] with a message meant for the user. */
    fun import(fileName: String, bytes: ByteArray, id: String, now: Long): Material {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        val (kind, segments) = when {
            extension == "ppt" || extension == "doc" -> throw BadFileException("This is an older Office format. Save it as .${extension}x and try again.")
            extension == "key" || extension == "pages" || extension == "odp" || extension == "odt" ->
                throw BadFileException("Export this file as PDF first, then import the PDF.")
            isPdf(bytes) -> readable { Pdf.read(bytes) }
            bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> readable {
                val zip = Zip(bytes)
                when {
                    "ppt/presentation.xml" in zip.names -> MaterialKind.Slides to Pptx.read(zip)
                    "word/document.xml" in zip.names -> MaterialKind.Script to Docx.read(zip)
                    else -> throw BadFileException(UNSUPPORTED)
                }
            }
            extension in setOf("txt", "md", "markdown", "text", "") -> MaterialKind.Script to script(decode(bytes))
            else -> throw BadFileException(UNSUPPORTED)
        }
        if (segments.none { it.spoken.any(Char::isLetterOrDigit) }) {
            throw BadFileException("No text found. If this is a scan or a set of images, paste the script instead.")
        }
        return Material(id, fileName.substringBeforeLast('.').ifBlank { "Untitled" }, kind, now, segments, extension)
    }

    /** Markdown headings start a new part. Everything else is spoken text. */
    fun script(text: String): List<Segment> {
        val parts = Parts()
        text.replace("\r\n", "\n").replace('\r', '\n').lines().forEach { line ->
            val heading = heading.matchEntire(line)
            if (heading != null) parts.heading(heading.groupValues[1]) else parts.line(line)
        }
        return parts.finish()
    }

    /** The reverse of [script], for editing. */
    fun asText(segments: List<Segment>): String = segments.joinToString("\n\n") { segment ->
        listOf(if (segment.title.isBlank()) "" else "# ${segment.title}", segment.body).filter { it.isNotBlank() }.joinToString("\n")
    }

    private val heading = Regex("#{1,6}\\s+(.+?)\\s*#*")
    private const val UNSUPPORTED = "This file type isn't supported. Use a PowerPoint, Word, PDF or text file."

    private fun isPdf(bytes: ByteArray) = bytes.decodeToString(0, minOf(bytes.size, 1024)).contains("%PDF-")

    /** A damaged file can fail anywhere inside a parser, so anything unexpected gets one plain message. */
    private fun <T> readable(block: () -> T): T = try {
        block()
    } catch (e: BadFileException) {
        throw e
    } catch (e: RuntimeException) {
        throw BadFileException("This file looks damaged. Export it again and retry.")
    }

    private fun decode(bytes: ByteArray): String {
        fun utf16(high: Int, low: Int) = CharArray((bytes.size - 2) / 2) { i ->
            (((bytes[2 + i * 2 + high].toInt() and 0xff) shl 8) or (bytes[2 + i * 2 + low].toInt() and 0xff)).toChar()
        }.concatToString()
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return utf16(1, 0)
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return utf16(0, 1)
        }
        val text = bytes.decodeToString().removePrefix("\uFEFF")
        // Not valid UTF-8 means an older Windows editor wrote it.
        return if ('\uFFFD' in text) bytes.map { windows1252(it.toInt() and 0xff) }.toCharArray().concatToString() else text
    }
}

private const val CP1252_HIGH = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008DŽ\u008F\u0090‘’“”•–—˜™š›œ\u009DžŸ"

internal fun windows1252(code: Int): Char = if (code in 0x80..0x9F) CP1252_HIGH[code - 0x80] else code.toChar()
