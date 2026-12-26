package io.quickpitch.core.imports

import io.quickpitch.core.MaterialKind
import io.quickpitch.core.Segment
import kotlin.math.abs
import kotlin.math.hypot

/** Pulls readable text out of a PDF, one segment a page. Landscape pages are treated as slides. */
internal object Pdf {
    fun read(bytes: ByteArray): Pair<MaterialKind, List<Segment>> {
        val file = PdfFile(bytes)
        val pages = mutableListOf<Page>()
        collect(file, file.catalog?.get("Pages"), Page(emptyMap(), null, null), pages, 0)
        if (pages.isEmpty()) throw BadFileException("This file looks damaged. Export it again and retry.")
        val slides = pages.count { it.landscape } * 2 > pages.size
        val segments = pages.map { page ->
            val lines = PageText(file).read(page)
            if (slides) slide(lines) else Segment(body = paragraphs(lines, page.width))
        }.filter { it.spoken.isNotBlank() }
        return (if (slides) MaterialKind.Slides else MaterialKind.Script) to segments
    }

    class Page(val resources: Map<String, Any?>, val contents: Any?, val box: List<Double>?) {
        val width get() = if (box?.size == 4) abs(box[2] - box[0]) else 0.0
        val landscape get() = box != null && box.size == 4 && abs(box[2] - box[0]) > abs(box[3] - box[1])
    }

    private fun collect(file: PdfFile, node: Any?, inherited: Page, into: MutableList<Page>, depth: Int) {
        val dict = file.dict(node) ?: return
        if (depth > 40) return
        val page = Page(
            file.dict(dict["Resources"]) ?: inherited.resources,
            dict["Contents"],
            file.list(dict["MediaBox"]).mapNotNull(file::number).takeIf { it.size == 4 } ?: inherited.box,
        )
        if (dict["Kids"] != null) file.list(dict["Kids"]).forEach { collect(file, it, page, into, depth + 1) } else into += page
    }

    private fun slide(lines: List<Line>): Segment {
        val kept = withoutPageNumber(lines)
        val typical = kept.map { it.size }.sorted().getOrNull(kept.size / 2) ?: return Segment()
        val biggest = kept.take(3).maxBy { it.size }
        val title = biggest.takeIf { it.size > typical * 1.15 || kept.size <= 2 }
        return Segment(title?.text.orEmpty(), kept.filter { it !== title }.joinToString("\n") { it.text })
    }

    /** Rejoins lines that only broke because the page was too narrow. */
    private fun paragraphs(lines: List<Line>, pageWidth: Double): String {
        val kept = withoutPageNumber(lines)
        val left = kept.minOfOrNull { it.left } ?: return ""
        // On a page of short lines the longest one isn't wrapped, so the page itself sets the minimum.
        val edge = maxOf(kept.maxOf { it.right }, left + pageWidth * .65)
        val out = StringBuilder()
        kept.forEachIndexed { i, line ->
            val previous = kept.getOrNull(i - 1)
            if (previous != null) {
                val gap = abs(previous.y - line.y)
                val full = previous.right - left > (edge - left) * .8
                out.append(if (gap > previous.size * 1.9) "\n\n" else if (full) " " else "\n")
            }
            out.append(line.text)
        }
        return out.toString()
    }

    private fun withoutPageNumber(lines: List<Line>) = if (lines.size > 1 && lines.last().text.all(Char::isDigit)) lines.dropLast(1) else lines
}

internal class Line(val text: String, val size: Double, val left: Double, val right: Double, val y: Double)

private typealias Matrix = DoubleArray

private fun matrix(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double) = doubleArrayOf(a, b, c, d, e, f)
private operator fun Matrix.times(o: Matrix): Matrix = matrix(
    this[0] * o[0] + this[1] * o[2], this[0] * o[1] + this[1] * o[3],
    this[2] * o[0] + this[3] * o[2], this[2] * o[1] + this[3] * o[3],
    this[4] * o[0] + this[5] * o[2] + o[4], this[4] * o[1] + this[5] * o[3] + o[5],
)

/** Replays a page's drawing commands, keeping only where text lands. */
internal class PageText(private val file: PdfFile) {
    private val lines = mutableListOf<Line>()
    private val current = StringBuilder()
    private var left = 0.0
    private var right = 0.0
    private var y = 0.0
    private var size = 0.0

    private val fonts = mutableMapOf<Any?, PdfFont>()
    private var ctm = identity()
    private var text = identity()
    private var line = identity()
    private var font: PdfFont? = null
    private var fontSize = 1.0
    private var charSpace = 0.0
    private var wordSpace = 0.0
    private var leading = 0.0

    fun read(page: Pdf.Page): List<Line> {
        val contents = file.resolve(page.contents)
        val streams = if (contents is List<*>) contents.map(file::resolve) else listOf(contents)
        val data = streams.filterIsInstance<PdfStream>().mapNotNull(file::data)
        // A command may be split across streams, so they are joined first.
        val joined = ByteArray(data.sumOf { it.size + 1 }) { 32 }
        var at = 0
        data.forEach { it.copyInto(joined, at); at += it.size + 1 }
        run(joined, page.resources, 0)
        endLine()
        return lines
    }

    private fun run(data: ByteArray, resources: Map<String, Any?>, depth: Int) {
        val lexer = PdfLexer(data)
        val args = mutableListOf<Any?>()
        val saved = mutableListOf<Matrix>()
        fun n(i: Int) = args.getOrNull(i) as? Double ?: 0.0
        while (true) {
            val token = lexer.next() ?: return
            if (token !is Operator) { args += token; continue }
            when (token.name) {
                "q" -> saved += ctm
                "Q" -> saved.removeLastOrNull()?.let { ctm = it }
                "cm" -> ctm = matrix(n(0), n(1), n(2), n(3), n(4), n(5)) * ctm
                "BT" -> { text = identity(); line = identity() }
                "Tf" -> {
                    val name = (args.getOrNull(0) as? Name)?.value
                    val reference = file.dict(resources["Font"])?.get(name)
                    font = file.dict(reference)?.let { dict -> fonts.getOrPut((reference as? Ref)?.number ?: name) { PdfFont(file, dict) } }
                    fontSize = n(1)
                }
                "Tc" -> charSpace = n(0)
                "Tw" -> wordSpace = n(0)
                "TL" -> leading = n(0)
                "Td" -> move(n(0), n(1))
                "TD" -> { leading = -n(1); move(n(0), n(1)) }
                "T*" -> move(0.0, -leading)
                "Tm" -> { line = matrix(n(0), n(1), n(2), n(3), n(4), n(5)); text = line }
                "Tj" -> show(args.getOrNull(0))
                "'" -> { move(0.0, -leading); show(args.getOrNull(0)) }
                "\"" -> { wordSpace = n(0); charSpace = n(1); move(0.0, -leading); show(args.getOrNull(2)) }
                "TJ" -> (args.getOrNull(0) as? List<*>)?.forEach { if (it is Double) advance(-it / 1000 * fontSize) else show(it) }
                "Do" -> form(file.resolve(file.dict(resources["XObject"])?.get((args.getOrNull(0) as? Name)?.value)), resources, depth)
                "BI" -> lexer.pos = data.indexOf("EI", lexer.pos).let { if (it < 0) data.size else it + 2 }
            }
            args.clear()
        }
    }

    private fun form(stream: Any?, resources: Map<String, Any?>, depth: Int) {
        if (stream !is PdfStream || stream.dict["Subtype"] != Name("Form") || depth > 6) return
        val before = ctm
        val m = file.list(stream.dict["Matrix"]).mapNotNull(file::number)
        if (m.size == 6) ctm = m.toDoubleArray() * ctm
        run(file.data(stream) ?: return, file.dict(stream.dict["Resources"]) ?: resources, depth + 1)
        ctm = before
    }

    private fun move(x: Double, y: Double) {
        line = matrix(1.0, 0.0, 0.0, 1.0, x, y) * line
        text = line
    }

    private fun advance(x: Double) { text = matrix(1.0, 0.0, 0.0, 1.0, x, 0.0) * text }

    private fun show(bytes: Any?) {
        val font = font ?: return
        if (bytes !is ByteArray) return
        for (glyph in font.decode(bytes)) {
            val at = text * ctm
            val height = abs(fontSize) * hypot(at[2], at[3])
            place(glyph.text, at[4], at[5], height)
            advance(glyph.width * fontSize + charSpace + if (glyph.text == " ") wordSpace else 0.0)
            right = (text * ctm)[4]
        }
    }

    private fun place(glyph: String, x: Double, atY: Double, height: Double) {
        if (current.isNotEmpty()) {
            val step = maxOf(size, height)
            if (abs(atY - y) > step * .5 || x < right - step * 2) endLine()
            else if (x - right > step * .14 && !current.endsWith(' ')) current.append(' ')
        }
        if (current.isEmpty()) {
            if (glyph.isBlank()) return
            left = x
            y = atY
            size = height
        }
        current.append(glyph)
    }

    private fun endLine() {
        val text = current.toString().replace('\u00A0', ' ').replace(Regex(" {2,}"), " ").trim()
        if (text.isNotEmpty()) lines += Line(text, size, left, right, y)
        current.clear()
    }

    private fun identity() = matrix(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
}

internal class Glyph(val text: String, val width: Double)

internal class PdfFont(private val file: PdfFile, dict: Map<String, Any?>) {
    private val composite = dict["Subtype"] == Name("Type0")
    private val unicode = mutableMapOf<Int, String>()
    private var codeBytes = if (composite) 2 else 1
    private val widths = mutableMapOf<Int, Double>()
    private var defaultWidth = .5
    private val differences = mutableMapOf<Int, String>()

    init {
        (file.resolve(dict["ToUnicode"]) as? PdfStream)?.let(file::data)?.let(::readUnicodeMap)
        if (composite) {
            val child = file.dict(file.list(dict["DescendantFonts"]).firstOrNull()).orEmpty()
            defaultWidth = (file.number(child["DW"]) ?: 1000.0) / 1000
            readCompositeWidths(file.list(child["W"]))
        } else {
            val first = file.number(dict["FirstChar"])?.toInt() ?: 0
            // Type 3 fonts measure in their own units.
            val unit = file.list(dict["FontMatrix"]).firstOrNull()?.let(file::number) ?: .001
            file.list(dict["Widths"]).forEachIndexed { i, w -> file.number(w)?.let { widths[first + i] = it * unit } }
            var code = 0
            file.list(file.dict(dict["Encoding"])?.get("Differences")).forEach { item ->
                if (item is Double) code = item.toInt() else if (item is Name) differences[code++] = glyphText(item.value)
            }
        }
    }

    fun decode(bytes: ByteArray): List<Glyph> = List(bytes.size / codeBytes) { i ->
        var code = 0
        repeat(codeBytes) { code = (code shl 8) or (bytes[i * codeBytes + it].toInt() and 0xff) }
        val text = unicode[code] ?: if (composite) "" else differences[code] ?: windows1252(code).toString()
        Glyph(text, widths[code] ?: defaultWidth)
    }

    private fun readCompositeWidths(items: List<Any?>) {
        var i = 0
        while (i + 1 < items.size) {
            val first = file.number(items[i])?.toInt() ?: return
            val second = file.resolve(items[i + 1])
            if (second is List<*>) {
                second.forEachIndexed { k, w -> file.number(w)?.let { widths[first + k] = it / 1000 } }
                i += 2
            } else {
                val last = (second as? Double)?.toInt() ?: return
                val width = file.number(items.getOrNull(i + 2)) ?: return
                for (code in first..minOf(last, first + 65535)) widths[code] = width / 1000
                i += 3
            }
        }
    }

    private fun readUnicodeMap(data: ByteArray) {
        val lexer = PdfLexer(data)
        val args = mutableListOf<Any?>()
        while (true) {
            val token = lexer.next() ?: return
            if (token !is Operator) { args += token; continue }
            when (token.name) {
                "endcodespacerange" -> (args.firstOrNull { it is ByteArray } as? ByteArray)?.let { if (it.isNotEmpty()) codeBytes = it.size }
                "endbfchar" -> args.filterIsInstance<ByteArray>().chunked(2).forEach { if (it.size == 2) unicode[code(it[0])] = utf16(it[1]) }
                "endbfrange" -> args.dropWhile { it !is ByteArray }.chunked(3).forEach { (from, to, target) -> range(from, to, target) }
            }
            args.clear()
        }
    }

    private fun range(from: Any?, to: Any?, target: Any?) {
        val first = code(from as? ByteArray ?: return)
        val last = code(to as? ByteArray ?: return)
        for (code in first..minOf(last, first + 65535)) {
            val offset = code - first
            unicode[code] = when (target) {
                is List<*> -> (target.getOrNull(offset) as? ByteArray)?.let(::utf16) ?: continue
                is ByteArray -> utf16(target).let { if (it.isEmpty()) it else it.dropLast(1) + (it.last() + offset) }
                else -> return
            }
        }
    }

    private fun code(bytes: ByteArray) = bytes.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xff) }
    private fun utf16(bytes: ByteArray) = CharArray(bytes.size / 2) { ((bytes[it * 2].toInt() and 0xff) shl 8 or (bytes[it * 2 + 1].toInt() and 0xff)).toChar() }.concatToString()

    private fun glyphText(name: String): String = when {
        name.length == 1 -> name
        name in named -> named.getValue(name)
        name.startsWith("uni") && name.length >= 7 -> codePoint(name.substring(3, 7).toIntOrNull(16)).orEmpty()
        else -> ""
    }

    private companion object {
        val named = (
            "space=  period=. comma=, hyphen=- colon=: semicolon=; question=? exclam=! quotesingle=' quotedbl=\" quoteright=’ quoteleft=‘ " +
                "quotedblleft=“ quotedblright=” endash=– emdash=— bullet=• ellipsis=… parenleft=( parenright=) slash=/ percent=% dollar=$ ampersand=& " +
                "at=@ numbersign=# plus=+ equal== asterisk=* underscore=_ zero=0 one=1 two=2 three=3 four=4 five=5 six=6 seven=7 eight=8 nine=9 " +
                "fi=fi fl=fl ff=ff ffi=ffi ffl=ffl eacute=é egrave=è ntilde=ñ Ntilde=Ñ aacute=á iacute=í oacute=ó uacute=ú"
            ).split(' ').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').ifEmpty { " " } }
    }
}
