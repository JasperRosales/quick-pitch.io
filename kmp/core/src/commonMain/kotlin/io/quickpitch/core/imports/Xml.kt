package io.quickpitch.core.imports

/** Just enough of a streaming XML reader for Office files. Names keep their prefix, as in `a:t`. */
internal interface XmlHandler {
    fun start(name: String, attributes: Map<String, String>) {}
    fun end(name: String) {}
    fun text(text: String) {}
}

internal fun parseXml(xml: String, handler: XmlHandler) {
    var i = 0
    while (i < xml.length) {
        val open = xml.indexOf('<', i)
        if (open < 0) break
        if (open > i) handler.text(unescape(xml.substring(i, open)))
        i = when {
            xml.startsWith("<!--", open) -> after(xml, "-->", open)
            xml.startsWith("<![CDATA[", open) -> {
                val end = xml.indexOf("]]>", open).let { if (it < 0) xml.length else it }
                handler.text(xml.substring(open + 9, end))
                end + 3
            }
            xml.startsWith("<?", open) || xml.startsWith("<!", open) -> after(xml, ">", open)
            else -> {
                val close = tagEnd(xml, open)
                tag(xml.substring(open + 1, close), handler)
                close + 1
            }
        }
    }
}

private fun after(xml: String, marker: String, from: Int): Int = xml.indexOf(marker, from).let { if (it < 0) xml.length else it + marker.length }

/** A `>` inside a quoted attribute does not close the tag. */
private fun tagEnd(xml: String, open: Int): Int {
    var quote = '\u0000'
    for (i in open until xml.length) {
        val c = xml[i]
        when {
            quote != '\u0000' -> if (c == quote) quote = '\u0000'
            c == '"' || c == '\'' -> quote = c
            c == '>' -> return i
        }
    }
    throw BadFileException("Damaged file")
}

private fun tag(source: String, handler: XmlHandler) {
    if (source.startsWith("/")) {
        handler.end(source.substring(1).trim())
        return
    }
    val selfClosing = source.endsWith("/")
    val body = if (selfClosing) source.dropLast(1) else source
    val nameEnd = body.indexOfFirst(Char::isWhitespace).let { if (it < 0) body.length else it }
    val name = body.substring(0, nameEnd)
    val attributes = if (nameEnd == body.length) emptyMap() else {
        attribute.findAll(body, nameEnd).associate { it.groupValues[1] to unescape(it.groupValues[2] + it.groupValues[3]) }
    }
    handler.start(name, attributes)
    if (selfClosing) handler.end(name)
}

private val attribute = Regex("""([^\s=]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
private val entity = Regex("&(#x?[0-9a-fA-F]+|[a-z]+);")

private fun unescape(text: String): String = if ('&' !in text) text else entity.replace(text) { match ->
    val name = match.groupValues[1]
    when {
        name.startsWith("#x") -> codePoint(name.drop(2).toIntOrNull(16))
        name.startsWith("#") -> codePoint(name.drop(1).toIntOrNull())
        else -> mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")[name]
    } ?: match.value
}

internal fun codePoint(code: Int?): String? = when {
    code == null || code !in 1..0x10FFFF || code in 0xD800..0xDFFF -> null
    code < 0x10000 -> code.toChar().toString()
    else -> charArrayOf((0xD800 + ((code - 0x10000) shr 10)).toChar(), (0xDC00 + ((code - 0x10000) and 0x3FF)).toChar()).concatToString()
}
