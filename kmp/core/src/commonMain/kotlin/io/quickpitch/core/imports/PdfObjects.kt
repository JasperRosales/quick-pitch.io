package io.quickpitch.core.imports

internal class Name(val value: String) {
    override fun equals(other: Any?) = other is Name && other.value == value
    override fun hashCode() = value.hashCode()
}

internal class Ref(val number: Int)
internal class Operator(val name: String)
internal class PdfStream(val dict: Map<String, Any?>, val raw: ByteArray)

/** Reads PDF syntax: numbers are Double, strings ByteArray, arrays List, dictionaries Map. */
internal class PdfLexer(val bytes: ByteArray, var pos: Int = 0) {
    fun skipSpace() {
        while (pos < bytes.size) {
            val c = bytes[pos].toInt()
            if (c == '%'.code) while (pos < bytes.size && bytes[pos].toInt() != 10 && bytes[pos].toInt() != 13) pos++
            else if (isSpace(c)) pos++
            else return
        }
    }

    /** The next object or operator, or null at the end. Closing brackets come back as operators. */
    fun next(): Any? {
        skipSpace()
        if (pos >= bytes.size) return null
        return when (val c = bytes[pos].toInt().toChar()) {
            '/' -> name()
            '(' -> literal()
            '[' -> { pos++; list("]") }
            '<' -> if (peek(1) == '<') { pos += 2; dictionary() } else hex()
            '>' -> { pos += if (peek(1) == '>') 2 else 1; Operator(">>") }
            ']', '{', '}', ')' -> { pos++; Operator(c.toString()) }
            else -> if (c.isDigit() || c == '-' || c == '+' || c == '.') number() else Operator(word())
        }
    }

    private fun peek(ahead: Int): Char = if (pos + ahead < bytes.size) bytes[pos + ahead].toInt().toChar() else '\u0000'

    private fun word(): String {
        val start = pos
        while (pos < bytes.size && !isSpace(bytes[pos].toInt()) && bytes[pos].toInt().toChar() !in DELIMITERS) pos++
        if (pos == start) pos++
        return bytes.decodeToString(start, pos)
    }

    private fun number(): Any = word().let { it.toDoubleOrNull() ?: 0.0 }

    private fun name(): Name {
        pos++
        val start = pos
        while (pos < bytes.size && !isSpace(bytes[pos].toInt()) && bytes[pos].toInt().toChar() !in DELIMITERS) pos++
        val raw = bytes.decodeToString(start, pos)
        return Name(if ('#' in raw) escape.replace(raw) { it.groupValues[1].toInt(16).toChar().toString() } else raw)
    }

    private fun list(close: String): List<Any?> {
        val items = mutableListOf<Any?>()
        while (true) {
            val item = next() ?: return items
            if (item is Operator) {
                when (item.name) {
                    close -> return items
                    "R" -> if (items.size >= 2) {
                        items.removeAt(items.lastIndex)
                        items += Ref((items.removeAt(items.lastIndex) as? Double)?.toInt() ?: -1)
                    }
                    "true" -> items += true
                    "false" -> items += false
                    "null" -> items += null
                }
            } else {
                items += item
            }
        }
    }

    private fun dictionary(): Map<String, Any?> {
        val items = list(">>")
        val result = mutableMapOf<String, Any?>()
        var i = 0
        while (i + 1 < items.size) {
            val key = items[i] as? Name
            if (key == null) { i++; continue }
            result[key.value] = items[i + 1]
            i += 2
        }
        return result
    }

    private fun literal(): ByteArray {
        val out = ByteList()
        var depth = 1
        pos++
        while (pos < bytes.size) {
            val b = bytes[pos++]
            when (b.toInt().toChar()) {
                '(' -> { depth++; out.add(b) }
                ')' -> if (--depth == 0) return out.toArray() else out.add(b)
                '\\' -> escaped(out)
                else -> out.add(b)
            }
        }
        return out.toArray()
    }

    private fun escaped(out: ByteList) {
        if (pos >= bytes.size) return
        when (val c = bytes[pos++].toInt().toChar()) {
            'n' -> out.add(10)
            'r' -> out.add(13)
            't' -> out.add(9)
            'b' -> out.add(8)
            'f' -> out.add(12)
            '\r' -> if (peek(0) == '\n') pos++
            '\n' -> Unit
            in '0'..'7' -> {
                var value = c - '0'
                repeat(2) { if (peek(0) in '0'..'7') value = value * 8 + (bytes[pos++].toInt().toChar() - '0') }
                out.add(value.toByte())
            }
            else -> out.add(c.code.toByte())
        }
    }

    private fun hex(): ByteArray {
        pos++
        val digits = StringBuilder()
        while (pos < bytes.size) {
            val c = bytes[pos++].toInt().toChar()
            if (c == '>') break
            if (c.digitToIntOrNull(16) != null) digits.append(c)
        }
        if (digits.length % 2 == 1) digits.append('0')
        return ByteArray(digits.length / 2) { digits.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    companion object {
        private const val DELIMITERS = "()<>[]{}/%"
        private val escape = Regex("#([0-9a-fA-F]{2})")
        fun isSpace(c: Int) = c == 32 || c == 10 || c == 13 || c == 9 || c == 12 || c == 0
    }
}

internal class ByteList {
    private var data = ByteArray(64)
    private var size = 0

    fun add(b: Byte) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = b
    }

    fun toArray() = data.copyOf(size)
}

internal fun ByteArray.indexOf(marker: String, from: Int): Int {
    val first = marker[0].code.toByte()
    for (i in from..size - marker.length) {
        if (this[i] == first && marker.indices.all { this[i + it] == marker[it].code.toByte() }) return i
    }
    return -1
}

/**
 * Every object in the file, found by scanning for `N G obj` rather than trusting the cross-reference table.
 * That handles old, new and slightly broken files the same way.
 */
internal class PdfFile(bytes: ByteArray) {
    private val objects = mutableMapOf<Int, Any?>()
    private var root: Ref? = null

    init {
        scan(bytes)
        objects.values.filterIsInstance<PdfStream>().filter { it.dict["Type"] == Name("ObjStm") }.forEach(::unpack)
    }

    val catalog: Map<String, Any?>?
        get() = dict(root) ?: objects.values.mapNotNull { dict(it) }.lastOrNull { it["Type"] == Name("Catalog") }

    fun resolve(value: Any?): Any? {
        var current = value
        repeat(10) { current = objects[(current as? Ref ?: return current).number] }
        return null
    }

    fun dict(value: Any?): Map<String, Any?>? {
        val resolved = resolve(value)
        @Suppress("UNCHECKED_CAST")
        return (if (resolved is PdfStream) resolved.dict else resolved) as? Map<String, Any?>
    }

    fun list(value: Any?): List<Any?> = resolve(value) as? List<Any?> ?: emptyList()
    fun number(value: Any?): Double? = resolve(value) as? Double

    /** Unpacked bytes, or null when a filter such as an image codec isn't supported. */
    fun data(stream: PdfStream): ByteArray? {
        val filters = when (val filter = resolve(stream.dict["Filter"])) {
            null -> emptyList()
            is Name -> listOf(filter.value)
            is List<*> -> filter.map { (resolve(it) as? Name)?.value.orEmpty() }
            else -> return null
        }
        var data = stream.raw
        for (filter in filters) {
            data = when (filter) {
                "FlateDecode", "Fl" -> inflateZlib(data)
                "ASCII85Decode", "A85" -> ascii85(data)
                "ASCIIHexDecode", "AHx" -> PdfLexer("<".encodeToByteArray() + data).next() as ByteArray
                else -> return null
            }
        }
        return data
    }

    private fun scan(bytes: ByteArray) {
        var at = 0
        while (true) {
            val found = bytes.indexOf("obj", at)
            if (found < 0) break
            at = found + 3
            val number = objectNumber(bytes, found) ?: continue
            val lexer = PdfLexer(bytes, at)
            var value = lexer.next()
            if (value is Map<*, *>) {
                @Suppress("UNCHECKED_CAST")
                val dict = value as Map<String, Any?>
                lexer.skipSpace()
                if (bytes.startsWith("stream", lexer.pos)) {
                    var start = lexer.pos + 6
                    if (bytes.getOrNull(start)?.toInt() == 13) start++
                    if (bytes.getOrNull(start)?.toInt() == 10) start++
                    val end = streamEnd(bytes, start, dict["Length"])
                    value = PdfStream(dict, bytes.copyOfRange(start, end))
                    lexer.pos = end
                    if (dict["Type"] == Name("XRef")) trailer(dict)
                }
            }
            objects[number] = value
            at = lexer.pos
        }
        var trailer = bytes.indexOf("trailer", 0)
        while (trailer >= 0) {
            @Suppress("UNCHECKED_CAST")
            (PdfLexer(bytes, trailer + 7).next() as? Map<String, Any?>)?.let(::trailer)
            trailer = bytes.indexOf("trailer", trailer + 7)
        }
    }

    private fun trailer(dict: Map<String, Any?>) {
        if (dict["Encrypt"] != null) throw BadFileException("This PDF is locked. Save an unlocked copy and try again.")
        (dict["Root"] as? Ref)?.let { root = it }
    }

    /** Reads backwards over `12 0 ` in front of `obj`. */
    private fun objectNumber(bytes: ByteArray, at: Int): Int? {
        var i = at - 1
        fun spaces(): Boolean { val from = i; while (i >= 0 && PdfLexer.isSpace(bytes[i].toInt())) i--; return i < from }
        fun digits(): String? { val end = i; while (i >= 0 && bytes[i] in 48..57) i--; return if (i < end) bytes.decodeToString(i + 1, end + 1) else null }
        spaces()
        digits() ?: return null
        if (!spaces()) return null
        return digits()?.toIntOrNull()
    }

    private fun streamEnd(bytes: ByteArray, start: Int, length: Any?): Int {
        val declared = (length as? Double)?.toInt()
        if (declared != null && declared >= 0 && start + declared <= bytes.size) {
            val marker = bytes.indexOf("endstream", start + declared)
            if (marker in 0..start + declared + 2) return start + declared
        }
        return bytes.indexOf("endstream", start).let { if (it < 0) bytes.size else it }
    }

    private fun unpack(stream: PdfStream) {
        val data = data(stream) ?: return
        val first = number(stream.dict["First"])?.toInt() ?: return
        val header = PdfLexer(data)
        repeat(number(stream.dict["N"])?.toInt() ?: 0) {
            val number = (header.next() as? Double)?.toInt() ?: return
            val offset = (header.next() as? Double)?.toInt() ?: return
            if (number !in objects) objects[number] = PdfLexer(data, first + offset).next()
        }
    }

    private fun ByteArray.startsWith(marker: String, at: Int) = at + marker.length <= size && marker.indices.all { this[at + it] == marker[it].code.toByte() }

    private fun ascii85(data: ByteArray): ByteArray {
        val out = ByteList()
        var value = 0L
        var count = 0
        for (b in data) {
            val c = b.toInt().toChar()
            if (c == '~') break
            if (c == 'z' && count == 0) { repeat(4) { out.add(0) }; continue }
            if (c !in '!'..'u') continue
            value = value * 85 + (c - '!')
            if (++count == 5) {
                for (shift in 24 downTo 0 step 8) out.add((value shr shift).toByte())
                value = 0
                count = 0
            }
        }
        if (count > 1) {
            repeat(5 - count) { value = value * 85 + 84 }
            for (i in 0 until count - 1) out.add((value shr (24 - i * 8)).toByte())
        }
        return out.toArray()
    }
}
