package studio.retype.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OcrTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        root = File(ctx.cacheDir, "ocr-test").apply { deleteRecursively(); mkdirs() }
    }

    /** A "photo" of a printed page. */
    private fun page(): Bitmap {
        val b = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.rgb(246, 244, 238))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 30, 30); textSize = 46f; typeface = Typeface.SERIF }
        listOf("Quarterly Report 2026", "Revenue grew to 4,280 dollars", "Contact hello@example.com today").forEachIndexed { i, t ->
            c.drawText(t, 110f, 220f + i * 110f, p)
        }
        return b
    }

    private fun text(f: File) = PDDocument.load(f).use { PDFTextStripper().getText(it) }

    @Test fun recognizerReadsLines() {
        val lines = Ocr.lines(page())
        val all = lines.joinToString(" ") { it.text }
        assertTrue(all, all.contains("Quarterly Report"))
        assertTrue(all, all.contains("4,280"))
        lines.forEach { assertTrue(it.bounds.left in 0f..1f && it.bounds.bottom in 0f..1f) }
    }

    @Test fun scanToPdfIsSearchable() {
        val out = File(root, "scan.pdf")
        PdfSession.imagesToPdf(listOf({ page() }, { page() }), out, Ocr::lines)
        val t = text(out)
        assertTrue(t, t.contains("Revenue grew"))
        PdfSession.open(File(root, "scan-ws")) { out.inputStream() }.use { s ->
            assertEquals(2, s.findAll("Quarterly", false).size)
            val run = s.page(0).runs.first { it.text.contains("Quarterly") }
            assertTrue(run.ocr); assertFalse(run.editable)
            // the recognised box sits where the words are drawn (top ~ 220px of 1754)
            assertEquals(220f / 1754f, run.bounds.bottom, .03f)
            assertTrue(s.pagesWithoutText().isEmpty())
            // redaction works on scans: removes the hidden text too
            s.redactMatches("example.com", false, true)
            assertFalse(text(s.currentFile).contains("example.com"))
            PageRenderer(s.currentFile).use { r -> r.render(0, 400) }
        }
    }

    @Test fun recognizeExistingImagePdf() {
        val img = File(root, "photo.pdf")
        PdfSession.imagesToPdf(listOf({ page() }), img)
        PdfSession.open(File(root, "photo-ws")) { img.inputStream() }.use { s ->
            assertEquals(listOf(0), s.pagesWithoutText())
            val bmp = PageRenderer(s.currentFile).use { it.render(0, 2000) }
            s.addOcrLayers(mapOf(0 to Ocr.lines(bmp)))
            assertEquals(1, s.findAll("Revenue", false).size)
            s.undo()
            assertEquals(0, s.findAll("Revenue", false).size)
        }
    }
}
