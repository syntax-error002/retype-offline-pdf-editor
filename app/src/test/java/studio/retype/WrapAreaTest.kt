package studio.retype

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import studio.retype.pdf.FormatIssue
import studio.retype.pdf.PdfSession
import java.io.File

/** Long edits wrap at the same width and push what's below down; area select replaces a block. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WrapAreaTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var root: File

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        root = File(ctx.cacheDir, "wrap").apply { deleteRecursively(); mkdirs() }
    }

    private val body = listOf(
        "The pendulum was released from a small angle and",
        "timed over twenty swings with a stopwatch to cut",
        "the reaction error in every reading we took.",
    )

    private fun fixture(): File {
        val f = File(root, "doc.pdf")
        PDDocument().use { d ->
            val page = PDPage(PDRectangle.A4); d.addPage(page)
            PDPageContentStream(d, page).use { cs ->
                fun line(t: String, x: Float, y: Float, font: PDType1Font = PDType1Font.HELVETICA, size: Float = 11f) {
                    cs.beginText(); cs.setFont(font, size); cs.newLineAtOffset(x, y); cs.showText(t); cs.endText()
                }
                line("Method", 72f, 720f, PDType1Font.HELVETICA_BOLD, 13f)
                body.forEachIndexed { i, t -> line(t, 72f, 700f - i * 14f) }
                line("Results", 72f, 640f, PDType1Font.HELVETICA_BOLD, 13f)
                line("The mean period was 1.42 s for a 0.5 m string.", 72f, 620f)
                line("Page 1", 290f, 40f, size = 9f)
            }
            d.save(f)
        }
        return f
    }

    private class Glyphs(val all: List<TextPosition>) {
        fun lines(): List<Pair<Float, String>> = all.groupBy { Math.round(it.yDirAdj) }.toSortedMap()
            .map { (y, g) -> y.toFloat() to g.sortedBy { it.xDirAdj }.joinToString("") { it.unicode } }
        fun maxRight(): Float = all.filter { it.yDirAdj < 780f }.maxOf { it.xDirAdj + it.widthDirAdj }
    }

    private fun glyphs(f: File): Glyphs {
        val out = ArrayList<TextPosition>()
        PDDocument.load(f).use { d -> object : PDFTextStripper() { override fun processTextPosition(t: TextPosition) { out += t } }.getText(d) }
        return Glyphs(out)
    }

    private fun session(name: String) = PdfSession.open(File(root, name)) { fixture().inputStream() }

    @Test fun longLineWrapsAtSameWidthAndPushesBelowDown() {
        val before = glyphs(fixture())
        val origRight = before.maxRight()
        val resultsY = before.lines().first { it.second.startsWith("Results") }.first
        session("ws1").use { s ->
            val run = s.page(0).runs.first { it.text.startsWith("The pendulum") }
            val longer = "The pendulum was released from a small angle of about five degrees and"
            val rep = s.previewReplace(0, run.id, longer, false)
            assertTrue(rep.issues.toString(), rep.issues.any { it.kind == FormatIssue.Kind.Wraps })
            assertTrue(rep.issues.toString(), !rep.breaksFormat)
            s.replaceText(0, run.id, longer, false)
            val g = glyphs(s.currentFile)
            val lines = g.lines().map { it.second }
            println(g.lines().joinToString("\n"))
            // nothing past the original measure, all words kept in order, paragraph is one line longer
            assertTrue("right ${g.maxRight()} > $origRight", g.maxRight() <= origRight + 1.5f)
            val text = lines.joinToString(" ")
            assertTrue(text, text.contains("small angle of about five degrees and"))
            assertTrue(text, text.replace(" ", "").contains("theanreactionerror".substring(0, 0) + "reactionerrorineveryreadingwetook."))
            // "Results" moved down exactly one line (14 pt); footer stayed
            val newResultsY = g.lines().first { it.second.startsWith("Results") }.first
            assertEquals(resultsY + 14f, newResultsY, 1.01f)
            assertTrue(lines.contains("Page 1"))
            // no two lines collide
            val ys = g.lines().map { it.first }
            ys.zipWithNext().forEach { (a, b) -> assertTrue("lines at $a and $b overlap", b - a >= 10f) }
        }
    }

    @Test fun listItemWrapsAloneAndPushesTheRest() {
        val f = File(root, "list.pdf")
        PDDocument().use { d ->
            val page = PDPage(PDRectangle.A4); d.addPage(page)
            PDPageContentStream(d, page).use { cs ->
                listOf("1. Bring the lab coat", "2. Print the data sheet", "3. Charge the stopwatch", "Signed: ______________").forEachIndexed { i, t ->
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 11f); cs.newLineAtOffset(72f, 700f - i * 16f); cs.showText(t); cs.endText()
                }
                cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 11f); cs.newLineAtOffset(72f, 400f)
                cs.showText("A much wider line further down the page sets the column margin for this test."); cs.endText()
            }
            d.save(f)
        }
        PdfSession.open(File(root, "wsl")) { f.inputStream() }.use { s ->
            val run = s.page(0).runs.first { it.text.startsWith("1.") }
            s.replaceText(0, run.id, "1. Bring the lab coat, safety goggles, gloves and the printed risk assessment form", false)
            val g = glyphs(s.currentFile)
            println(g.lines().joinToString("\n"))
            val lines = g.lines()
            val item2 = lines.first { it.second.startsWith("2.") }
            assertEquals("2. Print the data sheet", item2.second)
            assertEquals(142f + 2 * 16f, item2.first, 1.01f)                       // pushed down exactly one line
            assertTrue(lines.any { it.second == "3. Charge the stopwatch" })
            val bring = g.all.first { it.unicode == "B" && Math.round(it.yDirAdj) == 142 }.xDirAdj
            val form = g.all.first { it.unicode == "f" && Math.round(it.yDirAdj) == 158 }.xDirAdj
            assertEquals("continuation hangs under the first word", bring, form, 1f)
            val y1 = lines.first { it.second.startsWith("1.") }.first
            assertEquals(y1 + 16f, lines[lines.indexOfFirst { it.second.startsWith("1.") } + 1].first, 1.01f)
        }
    }

    @Test fun fittingEditDoesNotWrap() {
        session("ws2").use { s ->
            val run = s.page(0).runs.first { it.text.startsWith("The mean") }
            val rep = s.previewReplace(0, run.id, "The mean period was 1.43 s for a 0.5 m string.", false)
            assertTrue(rep.issues.none { it.kind == FormatIssue.Kind.Wraps })
        }
    }

    @Test fun areaReplaceWrapsToAreaWidth() {
        session("ws3").use { s ->
            val ids = s.page(0).runs.filter { r -> body.any { r.text == it } }.map { it.id }
            assertEquals(3, ids.size)
            assertTrue(s.areaText(0, ids).startsWith("The pendulum was released"))
            val text = "We timed twenty swings with a stopwatch. The mean of three trials was used, which cuts the human reaction error a lot."
            s.replaceArea(0, ids, text)
            val g = glyphs(s.currentFile)
            println(g.lines().joinToString("\n"))
            val all = g.lines().joinToString(" ") { it.second }
            assertTrue(all, all.replace(" ", "").contains(text.replace(" ", "")))
            assertTrue(all, !all.contains("pendulum"))
            assertTrue(g.lines().any { it.second.startsWith("Results") })
        }
    }

    @Test fun plainTextReadsInOrder() {
        session("ws5").use { s ->
            val t = s.plainText(0)
            assertTrue(t, t.indexOf("Method") < t.indexOf("The pendulum") && t.indexOf("The pendulum") < t.indexOf("Results"))
            assertEquals(t, s.plainText())
        }
    }

    @Test fun areaClearRemovesText() {
        session("ws4").use { s ->
            val ids = s.page(0).runs.filter { r -> body.any { r.text == it } }.map { it.id }
            s.replaceArea(0, ids, "")
            val all = s.page(0).runs.joinToString(" ") { it.text }
            assertTrue(all, !all.contains("pendulum") && all.contains("Results"))
        }
    }
}
