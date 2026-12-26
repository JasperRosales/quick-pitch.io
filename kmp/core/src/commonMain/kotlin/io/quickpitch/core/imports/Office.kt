package io.quickpitch.core.imports

import io.quickpitch.core.Segment

internal object Pptx {
    fun read(zip: Zip): List<Segment> {
        val targets = relations(zip, "ppt/presentation.xml")
        val order = mutableListOf<String>()
        parseXml(zip.text("ppt/presentation.xml") ?: throw BadFileException("No slides found"), object : XmlHandler {
            override fun start(name: String, attributes: Map<String, String>) {
                if (name == "p:sldId") attributes["r:id"]?.let { targets[it] }?.let { order += it.path }
            }
        })
        return order.mapNotNull { path -> slide(zip, path) }
    }

    private fun slide(zip: Zip, path: String): Segment? {
        val shapes = Shapes()
        parseXml(zip.text(path) ?: return null, shapes)
        if (shapes.hidden) return null
        val title = shapes.found.firstOrNull { it.role == "title" || it.role == "ctrTitle" }
        val body = shapes.found.filter { it !== title && it.role !in chrome }.flatMap { it.lines }
        val notes = relations(zip, path).values.firstOrNull { it.type.endsWith("/notesSlide") }?.let { notes ->
            Shapes().also { parseXml(zip.text(notes.path).orEmpty(), it) }.found.filter { it.role == "body" }.flatMap { it.lines }
        }.orEmpty()
        return Segment(title?.lines.orEmpty().joinToString(" "), body.joinToString("\n"), notes.joinToString("\n"))
    }

    /** Placeholders that repeat on every slide and are never spoken. */
    private val chrome = setOf("sldNum", "dt", "ftr", "hdr")

    private class Shape(var role: String = "") { val lines = mutableListOf<String>() }

    private class Shapes : XmlHandler {
        val found = mutableListOf<Shape>()
        var hidden = false
        private var shape = Shape().also { found += it }
        private var line: StringBuilder? = null
        private var inText = false

        override fun start(name: String, attributes: Map<String, String>) {
            when (name) {
                "p:sld" -> hidden = attributes["show"] == "0"
                "p:sp", "p:graphicFrame" -> shape = Shape().also { found += it }
                "p:ph" -> shape.role = attributes["type"] ?: "body"
                "a:p" -> line = StringBuilder()
                "a:br" -> line?.append(' ')
                "a:t" -> inText = true
            }
        }

        override fun end(name: String) {
            when (name) {
                "a:t" -> inText = false
                "a:p" -> {
                    line?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { shape.lines += it }
                    line = null
                }
            }
        }

        override fun text(text: String) {
            if (inText) line?.append(text)
        }
    }
}

internal object Docx {
    fun read(zip: Zip): List<Segment> {
        val parts = Parts()
        val xml = object : XmlHandler {
            var line = StringBuilder()
            var heading = false
            var inText = false

            override fun start(name: String, attributes: Map<String, String>) {
                when (name) {
                    "w:p" -> { line = StringBuilder(); heading = false }
                    "w:pStyle" -> heading = attributes["w:val"].orEmpty().lowercase().let { it.startsWith("heading") || it == "title" }
                    "w:t" -> inText = true
                    "w:tab" -> line.append(' ')
                    "w:br" -> line.append('\n')
                }
            }

            override fun end(name: String) {
                if (name == "w:t") inText = false
                if (name == "w:p") if (heading) parts.heading(line.toString()) else parts.line(line.toString())
            }

            override fun text(text: String) {
                if (inText) line.append(text)
            }
        }
        parseXml(zip.text("word/document.xml") ?: throw BadFileException("No document found"), xml)
        return parts.finish()
    }
}

/** Groups lines under the heading above them. */
internal class Parts {
    private val result = mutableListOf<Segment>()
    private var title = ""
    private val body = mutableListOf<String>()

    fun heading(text: String) {
        flush()
        title = text.trim()
    }

    fun line(text: String) { body += text.trimEnd() }

    fun finish(): List<Segment> {
        flush()
        return result
    }

    private fun flush() {
        val text = body.joinToString("\n").trim().replace(Regex("\n{3,}"), "\n\n")
        if (title.isNotEmpty() || text.isNotEmpty()) result += Segment(title, text)
        title = ""
        body.clear()
    }
}

private class Relation(val type: String, val path: String)

private fun relations(zip: Zip, part: String): Map<String, Relation> {
    val folder = part.substringBeforeLast('/')
    val result = mutableMapOf<String, Relation>()
    parseXml(zip.text("$folder/_rels/${part.substringAfterLast('/')}.rels").orEmpty(), object : XmlHandler {
        override fun start(name: String, attributes: Map<String, String>) {
            if (name != "Relationship" || attributes["TargetMode"] == "External") return
            val target = attributes["Target"] ?: return
            result[attributes["Id"].orEmpty()] = Relation(attributes["Type"].orEmpty(), resolve(folder, target))
        }
    })
    return result
}

private fun resolve(folder: String, target: String): String {
    if (target.startsWith("/")) return target.drop(1)
    val path = folder.split('/').toMutableList()
    target.split('/').forEach { if (it == "..") path.removeLastOrNull() else if (it != ".") path += it }
    return path.joinToString("/")
}
