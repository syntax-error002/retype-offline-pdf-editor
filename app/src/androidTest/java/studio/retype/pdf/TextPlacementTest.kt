package studio.retype.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Edits must land exactly where the original line was — including in PDFs that use T*, ' and "
 * (ReportLab, many report generators), whose operators PDFBox executes through nested operators.
 */
@RunWith(AndroidJUnit4::class)
class TextPlacementTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        root = File(ctx.cacheDir, "placement-test").apply { deleteRecursively(); mkdirs() }
    }

    /** ReportLab-style page: every line is its own q/cm block and every text object uses T*. */
    private fun reportLabStyle(out: File) {
        PDDocument().use { d ->
            val page = PDPage(PDRectangle.A4)
            page.resources = PDResources().apply { put(COSName.getPDFName("F1"), PDType1Font.HELVETICA) }
            val sb = StringBuilder()
            for (i in 0 until 30) {
                val y = 780 - i * 24
                sb.append("q 1 0 0 1 57 $y cm q 0 0 0 rg BT 1 0 0 1 18 3.5 Tm /F1 10.5 Tf 14 TL (Block $i first line) Tj T* (Block $i second line) Tj T* ET Q Q\n")
                if (i % 5 == 0) sb.append("BT /F1 9 Tf 14 TL 60 ${y - 10} Td (Quote $i) ' ET\n")
            }
            val s = PDStream(d)
            s.createOutputStream().use { it.write(sb.toString().toByteArray()) }
            page.setContents(s)
            d.addPage(page)
            d.save(out)
        }
    }

    private fun session(name: String, src: File): PdfSession {
        val dir = File(root, name)
        return PdfSession.open(dir) { src.inputStream() }
    }

    private fun PdfSession.run(text: String) = page(0).runs.firstOrNull { it.text.trim() == text }

    @Test fun replaceLandsOnTheSameLine_TStar() {
        val pdf = File(root, "tstar.pdf").also(::reportLabStyle)
        session("replace", pdf).use { s ->
            val before = s.run("Block 21 first line")!!
            s.replaceText(0, before.id, "Block 21 EDITED", false)
            val after = s.run("Block 21 EDITED")
            assertNotNull("edited text not found", after)
            assertTrue("original text still present", s.page(0).runs.none { it.text.contains("Block 21 first line") })
            assertEquals(before.bounds.top, after!!.bounds.top, 0.002f)
            assertEquals(before.bounds.left, after.bounds.left, 0.002f)
            // neighbours untouched
            assertNotNull(s.run("Block 21 second line"))
            assertNotNull(s.run("Block 22 first line"))
        }
    }

    @Test fun moveShiftsByTheDraggedAmount_TStar() {
        val pdf = File(root, "tstar2.pdf").also(::reportLabStyle)
        session("move", pdf).use { s ->
            val before = s.run("Block 14 second line")!!
            s.moveText(0, before.id, .05f, -.01f)
            val after = s.run("Block 14 second line")
            assertNotNull(after)
            assertEquals(before.bounds.left + .05f, after!!.bounds.left, 0.003f)
            assertEquals(before.bounds.top - .01f, after.bounds.top, 0.003f)
            assertEquals(1, s.page(0).runs.count { it.text.contains("Block 14 second line") })
        }
    }

    @Test fun quoteOperatorLinesAreEditable() {
        val pdf = File(root, "tstar3.pdf").also(::reportLabStyle)
        session("quote", pdf).use { s ->
            val before = s.run("Quote 10")!!
            s.replaceText(0, before.id, "Quote X", false)
            val after = s.run("Quote X")
            assertNotNull(after)
            assertEquals(before.bounds.top, after!!.bounds.top, 0.002f)
            assertTrue(s.page(0).runs.none { it.text.contains("Quote 10") })
        }
    }

    /** Runs against the document that showed the bug, if it's on this device (never modifies it). */
    @Test fun realDocument_restyleAndMove() {
        val ws = File(ctx.filesDir, "workspaces").listFiles()?.map { File(it, "v0.pdf") }
            ?.firstOrNull { f -> f.exists() && runCatching { PDDocument.load(f).use { d -> com.tom_roush.pdfbox.text.PDFTextStripper().getText(d).contains("She follows method") } }.getOrDefault(false) }
        assumeTrue("real document not on device", ws != null)
        val copy = File(root, "real.pdf"); ws!!.copyTo(copy, overwrite = true)
        session("real", copy).use { s ->
            val b = s.run("(b) She follows method used by senior teachers.")!!
            s.replaceText(0, b.id, b.text, false, TextOverrides(color = 0xF2A93B))
            val b2 = s.run("(b) She follows method used by senior teachers.")!!
            assertEquals(b.bounds.top, b2.bounds.top, 0.002f)
            assertEquals(1, s.page(0).runs.count { it.text.contains("She follows method") })

            val a = s.page(0).runs.first { it.text.startsWith("(a) She takes feedback") }
            s.moveText(0, a.id, 0f, .02f)
            val a2 = s.page(0).runs.first { it.text.startsWith("(a) She takes feedback") }
            assertEquals(a.bounds.left, a2.bounds.left, 0.003f)
            assertEquals(a.bounds.top + .02f, a2.bounds.top, 0.003f)
            assertTrue(abs(a2.bounds.top - b2.bounds.top) > 0.005f)
            s.currentFile.copyTo(File(ctx.filesDir, "placement-test-real.pdf"), overwrite = true)
        }
    }
}
