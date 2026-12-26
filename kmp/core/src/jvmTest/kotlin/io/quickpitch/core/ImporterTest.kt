package io.quickpitch.core

import io.quickpitch.core.imports.BadFileException
import io.quickpitch.core.imports.Importer
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ImporterTest {
    private fun bytes(name: String) = javaClass.getResourceAsStream("/$name")!!.readBytes()
    private fun load(name: String, data: ByteArray = bytes(name)) = Importer.import(name, data, "id", 1L)

    @Test
    fun powerPointKeepsShowOrderNotesAndTablesAndSkipsHiddenSlides() {
        val deck = load("deck.pptx")
        assertEquals(MaterialKind.Slides, deck.kind)
        assertEquals("deck", deck.title)
        assertEquals(
            listOf(
                Segment("Lost & Found", "Phones, recovered", "Imagine you lose your phone tonight.\nWhat would you do first?"),
                Segment("The ask", "Join the pilot"),
                Segment("The problem", "Two million phones lost\nOnly 8% come back\nCost\n₱12,000"),
            ),
            deck.segments,
        )
    }

    @Test
    fun wordSplitsAtHeadingsAndJoinsRuns() {
        assertEquals(
            listOf(Segment("Opening", "Good ideas die in bad pitches.\nMine almost did."), Segment("Close", "Give me ten minutes.")),
            load("script.docx").segments,
        )
    }

    @Test
    fun pdfFromReportlab() {
        val pdf = load("reportlab.pdf")
        assertEquals(MaterialKind.Script, pdf.kind)
        assertEquals(listOf("Every year (yes, every year) we waste food.\nThat's a choice.", "Second page."), pdf.segments.map { it.body })
    }

    @Test
    fun pdfExportedFromSlidesIsStillSlides() {
        val pdf = load("deck-export.pdf")
        assertEquals(MaterialKind.Slides, pdf.kind)
        assertEquals(listOf("Lost & Found", "The ask", "The problem"), pdf.segments.map { it.title })
        assertTrue("Only 8% come back" in pdf.segments[2].body, pdf.segments[2].body)
    }

    @Test
    fun pdfFromWordProcessorAndBrowser() {
        val script = load("script-export.pdf").segments.joinToString("\n") { it.spoken }
        assertTrue("Good ideas die in bad pitches." in script && "Give me ten minutes." in script, script)
        val chrome = load("chrome.pdf").segments.joinToString("\n") { it.spoken }
        assertTrue("the paragraph is long enough that it has to wrap onto a second line somewhere in the middle of this very sentence." in chrome, chrome)
        assertTrue("Señor Peña said “yes”." in chrome, chrome)
    }

    @Test
    fun textAndMarkdown() {
        val text = "# Hook\r\nImagine this.\r\n\r\n## Ask\r\nJoin us."
        val expected = listOf(Segment("Hook", "Imagine this."), Segment("Ask", "Join us."))
        assertEquals(expected, load("a.md", text.encodeToByteArray()).segments)
        assertEquals(expected, load("a.txt", byteArrayOf(-1, -2) + text.toByteArray(Charsets.UTF_16LE)).segments)
        assertEquals("“Hi” café", load("a.txt", "“Hi” café".toByteArray(charset("windows-1252"))).segments.single().body)
        assertEquals(expected, Importer.script(Importer.asText(expected)))
    }

    @Test
    fun badFilesExplainThemselves() {
        fun message(name: String, data: ByteArray) = assertFailsWith<BadFileException> { load(name, data) }.message!!
        assertTrue(".pptx" in message("old.ppt", byteArrayOf(1)))
        assertTrue("PDF" in message("talk.key", byteArrayOf(1)))
        assertTrue("isn't supported" in message("cat.png", byteArrayOf(1)))
        assertTrue("No text" in message("empty.txt", "  \n".encodeToByteArray()))
        val random = Random(3)
        for (name in listOf("deck.pptx", "script.docx", "chrome.pdf", "deck-export.pdf", "reportlab.pdf")) {
            val good = bytes(name)
            runCatching { load(name, good.copyOf(good.size / 2)) }.exceptionOrNull()?.let { assertTrue(it is BadFileException, "$name: $it") }
            repeat(60) {
                val broken = good.copyOf().also { b -> repeat(12) { b[random.nextInt(b.size)] = random.nextInt().toByte() } }
                runCatching { load(name, broken) }.exceptionOrNull()?.let { assertTrue(it is BadFileException, "$name: $it") }
            }
        }
    }

    @Test
    fun inflateMatchesTheJdk() {
        val random = Random(1)
        val samples = listOf(ByteArray(0), ByteArray(100_000), random.nextBytes(70_000), ByteArray(200_000) { (random.nextInt(4) * (it % 7)).toByte() })
        for (sample in samples) for (level in listOf(0, 1, 6, 9)) for (strategy in listOf(Deflater.DEFAULT_STRATEGY, Deflater.HUFFMAN_ONLY)) {
            val packed = ByteArrayOutputStream().also { out ->
                DeflaterOutputStream(out, Deflater(level).apply { setStrategy(strategy) }).use { it.write(sample) }
            }.toByteArray()
            assertContentEquals(sample, io.quickpitch.core.imports.inflateZlib(packed))
        }
    }
}
