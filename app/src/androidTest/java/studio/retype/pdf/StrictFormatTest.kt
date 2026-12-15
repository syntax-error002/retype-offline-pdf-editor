package studio.retype.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StrictFormatTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File
    private val K = FormatIssue.Kind.entries

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        root = File(ctx.cacheDir, "strict-test").apply { deleteRecursively(); mkdirs() }
    }

    /** A justified paragraph (every full line stretched to x = 535) plus a short last line and a total. */
    private fun fixture(): File {
        val f = File(root, "assignment.pdf")
        PDDocument().use { d ->
            val page = PDPage(PDRectangle.A4); d.addPage(page)
            val font = PDType1Font.TIMES_ROMAN
            val lines = listOf(
                "The experiment followed the method described in the lab manual and",
                "every reading was taken three times to reduce the random error in",
                "the final result, which is reported with its uncertainty below the",
                "table of observations.",
            )
            PDPageContentStream(d, page).use { cs ->
                cs.beginText(); cs.setFont(font, 12f)
                lines.forEachIndexed { i, l ->
                    val natural = font.getStringWidth(l) / 1000f * 12f
                    val tc = if (i < lines.lastIndex) (475f - natural) / (l.length - 1) else 0f
                    cs.setCharacterSpacing(tc)
                    cs.setTextMatrix(com.tom_roush.pdfbox.util.Matrix(1f, 0f, 0f, 1f, 60f, 760f - i * 16f))
                    cs.showText(l)
                }
                cs.setCharacterSpacing(0f)
                cs.setTextMatrix(com.tom_roush.pdfbox.util.Matrix(1f, 0f, 0f, 1f, 60f, 680f)); cs.showText("Total: 1,250.00")
                cs.endText()
            }
            d.save(f)
        }
        return f
    }

    private fun open(name: String, src: File) = PdfSession.open(File(root, name)) { src.inputStream() }
    private fun PdfSession.run(s: String) = page(0).runs.first { it.text.contains(s) }
    private fun kinds(r: FontReport) = r.issues.map { it.kind }.toSet()

    @Test fun cleanEditHasNoIssues() {
        open("clean", fixture()).use { s ->
            val r = s.run("Total")
            val rep = s.previewReplace(0, r.id, "Total: 1,350.00", false)
            assertTrue(rep.issues.toString(), rep.issues.isEmpty())
            s.replaceText(0, r.id, "Total: 1,350.00", false, strict = true)   // allowed
            assertTrue(PDDocument.load(s.currentFile).use { PDFTextStripper().getText(it) }.contains("1,350.00"))
        }
    }

    @Test fun justifiedLineIsProtected() {
        open("justify", fixture()).use { s ->
            val r = s.run("every reading")
            val shorter = r.text.replace("three", "two")
            val rep = s.previewReplace(0, r.id, shorter, false)
            assertTrue(kinds(rep).toString(), FormatIssue.Kind.BreaksJustify in kinds(rep))
            assertTrue(rep.breaksFormat)
            try { s.replaceText(0, r.id, shorter, false, strict = true); fail("strict let a justified line break") } catch (_: FormatException) {}
            assertEquals(0, s.version)
            s.replaceText(0, r.id, shorter, false, strict = false)                 // "Apply anyway"
            assertEquals(1, s.version)
            // the short last line of the paragraph is not justified: free to change
            val last = s.run("table of")
            assertTrue(s.previewReplace(0, last.id, "table of readings.", false).issues.none { it.kind == FormatIssue.Kind.BreaksJustify })
        }
    }

    @Test fun squeezeAndMarginAreFlagged() {
        open("squeeze", fixture()).use { s ->
            val r = s.run("The experiment")
            val longer = r.text.replace("lab manual", "laboratory manual")
            assertTrue(FormatIssue.Kind.Squeezed in kinds(s.previewReplace(0, r.id, longer, true)))
            val past = s.previewReplace(0, r.id, longer, false)
            assertTrue(kinds(past).toString(), FormatIssue.Kind.PastMargin in kinds(past))
        }
    }

    @Test fun strictReplaceAllSkipsOnlyBadMatches() {
        open("all", fixture()).use { s ->
            // "the" appears in justified lines (would change width) and in the free last line
            val n = s.replaceAll("observations", "data", false, strict = true)
            assertEquals(1, n); assertEquals(0, s.skippedForFormat)
            try { s.replaceAll("reading", "measurement", false, strict = true); fail() } catch (e: PdfEditException) {
                assertTrue(e.message!!, e.message!!.contains("break the formatting"))
            }
        }
    }

    @Test fun paragraphIsDetected() {
        open("para", fixture()).use { s ->
            val para = s.paragraphOf(0, s.run("every reading").id)
            assertEquals(para.joinToString { it.text }, 4, para.size)
            assertTrue(para.first().text.startsWith("The experiment"))
            assertEquals(1, s.paragraphOf(0, s.run("Total").id).size)
        }
    }

    @Test fun reflowKeepsJustification() {
        open("reflow", fixture()).use { s ->
            val para = s.paragraphOf(0, s.run("every reading").id)
            val text = para.joinToString(" ") { it.text }.replace("three times", "twice")
            val rep = s.previewReflow(0, para.map { it.id }, text)
            assertTrue(rep.issues.toString(), !rep.breaksFormat)
            s.reflowParagraph(0, para.map { it.id }, text, strict = true)
            val out = PDDocument.load(s.currentFile).use { PDFTextStripper().getText(it) }
            assertTrue(out, out.contains("twice"))
            // every line but the last still meets the right margin
            val lines = s.paragraphOf(0, s.page(0).runs.first { it.text.startsWith("The experiment") }.id)
            val right = lines.maxOf { it.bounds.right }
            lines.dropLast(1).forEach { assertEquals(it.text, right, it.bounds.right, 2.5f / 595f) }
        }
    }

    @Test fun reflowGrowsIntoFreeSpace() {
        open("grow", fixture()).use { s ->
            val para = s.paragraphOf(0, s.run("every reading").id)
            val text = para.joinToString(" ") { it.text } + " All values are in SI units."
            val rep = s.previewReflow(0, para.map { it.id }, text)
            assertTrue(rep.issues.toString(), rep.issues.any { it.kind == FormatIssue.Kind.LineCount || it.kind == FormatIssue.Kind.Overlaps })
            s.reflowParagraph(0, para.map { it.id }, text, strict = false)
            assertTrue(PDDocument.load(s.currentFile).use { PDFTextStripper().getText(it) }.contains("SI units"))
        }
    }

    /** The guide is a Chrome export: one font split over many subsets. New letters should come from siblings. */
    @Test fun type3GuideBorrowsFromSiblingSubsets() {
        val src = File(ctx.filesDir, "workspaces/049af871931b40fa/v0.pdf")
        assumeTrue("guide PDF not on this device", src.exists())
        open("guide", src).use { s ->
            val r = s.run("Token Master")
            val rep = s.previewReplace(0, r.id, r.text.replace("Master", "Pro"), false)
            assertTrue(rep.issues.toString(), rep.usesOriginalFont)
            assertFalse(s.canUndo)
        }
    }
}
