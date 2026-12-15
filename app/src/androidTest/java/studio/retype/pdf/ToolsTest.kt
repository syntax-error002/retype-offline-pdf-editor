package studio.retype.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/** Exercises every tool end-to-end on a real device and checks the result still renders. */
@RunWith(AndroidJUnit4::class)
class ToolsTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        root = File(ctx.cacheDir, "tools-test").apply { deleteRecursively(); mkdirs() }
    }

    // ───────────── fixtures ─────────────

    private fun photo(w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val p = Paint()
        val r = Random(7)
        for (y in 0 until h step 8) for (x in 0 until w step 8) {
            p.color = Color.rgb((x * 255 / w + r.nextInt(40)) % 256, (y * 255 / h + r.nextInt(40)) % 256, r.nextInt(256))
            c.drawRect(x.toFloat(), y.toFloat(), x + 8f, y + 8f, p)
        }
        b.setHasAlpha(false)
        return b
    }

    /** 3 pages: text on each (T* style), a large photo on page 1, a form, bookmarks, metadata. */
    private fun fixture(out: File, password: String? = null) {
        PDDocument().use { d ->
            val font = PDType1Font.HELVETICA
            repeat(3) { i ->
                val page = PDPage(PDRectangle.A4)
                d.addPage(page)
                page.resources = PDResources().apply { put(COSName.getPDFName("F1"), font) }
                PDPageContentStream(d, page).use { cs ->
                    cs.beginText(); cs.setFont(font, 12f); cs.setLeading(16f); cs.newLineAtOffset(60f, 780f)
                    cs.showText("Page ${i + 1} heading"); cs.newLine()
                    cs.showText("Invoice total 1,250.00 due 12/01/2026"); cs.newLine()
                    cs.showText("Contact hello@example.com for questions"); cs.newLine()
                    cs.endText()
                    if (i == 0) {
                        val img = LosslessFactory.createFromImage(d, photo(1600, 1000))
                        cs.drawImage(img, 60f, 420f, 400f, 250f)
                    }
                }
            }
            // form on page 2
            val form = PDAcroForm(d)
            d.documentCatalog.acroForm = form
            val dr = PDResources(); dr.put(COSName.getPDFName("Helv"), font)
            form.defaultResources = dr
            form.defaultAppearance = "/Helv 0 Tf 0 g"
            val p2 = d.getPage(1)
            val tf = PDTextField(form).apply { partialName = "full_name"; defaultAppearance = "/Helv 12 Tf 0 g" }
            tf.widgets[0].apply { rectangle = PDRectangle(60f, 600f, 240f, 22f); page = p2 }
            val cb = PDComboBox(form).apply { partialName = "country"; defaultAppearance = "/Helv 12 Tf 0 g"; setOptions(listOf("India", "Portugal", "Japan")) }
            cb.widgets[0].apply { rectangle = PDRectangle(60f, 560f, 160f, 22f); page = p2 }
            p2.annotations = listOf(tf.widgets[0], cb.widgets[0])
            form.fields.addAll(listOf(tf, cb))
            // bookmarks
            val outline = PDDocumentOutline()
            d.documentCatalog.documentOutline = outline
            listOf("Intro" to 0, "Form" to 1, "End" to 2).forEach { (t, p) ->
                outline.addLast(PDOutlineItem().apply { title = t; destination = PDPageFitDestination().apply { page = d.getPage(p) } })
            }
            d.documentInformation.title = "Fixture"
            if (password != null) d.protect(StandardProtectionPolicy("owner-x", password, AccessPermission()).apply { encryptionKeyLength = 128 })
            d.save(out)
        }
    }

    private fun open(name: String, password: String? = null, pw: String? = null): PdfSession {
        val src = File(root, "$name-src.pdf").also { fixture(it, pw) }
        return PdfSession.open(File(root, name), password) { src.inputStream() }
    }

    private fun text(f: File, page: Int? = null) = PDDocument.load(f).use { d ->
        PDFTextStripper().apply { if (page != null) { startPage = page + 1; endPage = page + 1 } }.getText(d)
    }

    private fun assertRenders(f: File) {
        PageRenderer(f).use { r -> for (i in 0 until r.pageCount) assertNotNull(r.render(i, 400)) }
        PDDocument.load(f).use { d -> assertTrue(d.numberOfPages > 0) }
    }

    private fun PdfSession.runWith(p: Int, s: String) = page(p).runs.first { it.text.contains(s) }

    // ───────────── text ─────────────

    @Test fun replaceDeleteAddMove() {
        open("text").use { s ->
            val r = s.runWith(0, "Invoice total")
            s.replaceText(0, r.id, "Invoice total 9,999.00 due 12/01/2026", false)
            assertTrue(text(s.currentFile, 0).contains("9,999.00"))
            assertFalse(text(s.currentFile, 0).contains("1,250.00 due"))
            s.deleteText(0, s.runWith(0, "Contact").id)
            assertFalse(text(s.currentFile, 0).contains("hello@example.com"))
            s.addText(0, .1f, .9f, "Added line", NewTextStyle())
            assertTrue(text(s.currentFile).contains("Added line"))
            val h = s.runWith(1, "heading")
            s.moveText(1, h.id, .1f, .05f)
            assertEquals(h.bounds.left + .1f, s.runWith(1, "heading").bounds.left, .004f)
            assertRenders(s.currentFile)
            s.undo(); s.undo(); s.redo()
            assertTrue(text(s.currentFile).contains("Added line"))
        }
    }

    @Test fun findReplaceRedactSmart() {
        open("find").use { s ->
            assertEquals(3, s.findAll("heading", false).size)
            assertTrue(s.replaceAll("heading", "title", false) >= 3)
            assertEquals(0, s.findAll("heading", false).size)
            assertEquals(3, s.findAll("title", false).size)
            s.redactMatches("hello@example.com", false, true)
            assertFalse(text(s.currentFile).contains("hello@example.com"))
            val smart = s.smartFields()
            assertTrue(smart.any { it.kind == SmartKind.Date })
            assertTrue(smart.any { it.kind == SmartKind.Amount })
            s.redactArea(0, NRect(.1f, .2f, .5f, .4f), true)  // covers the photo
            assertRenders(s.currentFile)
        }
    }

    // ───────────── markup & ink ─────────────

    @Test fun markupAndInk() {
        open("markup").use { s ->
            val r = s.runWith(0, "Invoice total").bounds
            MarkupKind.entries.forEach { s.markup(0, listOf(r), it, 0xFFE45C) }
            s.ink(0, listOf(InkStroke(floatArrayOf(.1f, .1f, .2f, .15f, .3f, .1f, .4f, .2f), 0x2E4BFF, .004f, 1f),
                InkStroke(floatArrayOf(.5f, .5f), 0xFF0000, .02f, .45f)))
            assertEquals(4, s.version)
            // text is still selectable/editable after markup
            assertTrue(text(s.currentFile).contains("Invoice total"))
            s.replaceText(0, s.runWith(0, "Invoice total").id, "Invoice total changed", false)
            assertTrue(text(s.currentFile).contains("Invoice total changed"))
            assertRenders(s.currentFile)
        }
    }

    // ───────────── forms ─────────────

    @Test fun fillAndFlattenForm() {
        open("form").use { s ->
            assertTrue(s.hasForm)
            val f = s.formFields()
            assertEquals(2, f.size)
            val name = f.first { it.kind == FieldKind.Text }
            assertEquals(1, name.pageIndex)
            assertNotNull(name.bounds)
            val country = f.first { it.kind == FieldKind.Choice }
            assertEquals(listOf("India", "Portugal", "Japan"), country.options)
            s.fillForm(mapOf(name.name to "Asha Rao", country.name to "Japan"), flatten = false)
            val again = s.formFields()
            assertEquals("Asha Rao", again.first { it.kind == FieldKind.Text }.value)
            assertEquals("Japan", again.first { it.kind == FieldKind.Choice }.value)
            s.fillForm(emptyMap(), flatten = true)
            assertFalse(s.hasForm)
            assertTrue(text(s.currentFile).contains("Asha Rao"))
            assertRenders(s.currentFile)
        }
    }

    // ───────────── pages ─────────────

    @Test fun organisePages() {
        open("pages").use { s ->
            s.insertBlankPage(0); assertEquals(4, s.pageCount)
            s.duplicatePage(0); assertEquals(5, s.pageCount)
            assertTrue(s.page(1).runs.any { it.text.contains("Page 1 heading") })
            s.rotatePage(2); s.movePage(4, 0); s.deletePage(1)
            assertEquals(4, s.pageCount)
            val out = File(root, "extract.pdf")
            out.outputStream().use { s.extractPages(listOf(0, 2), it) }
            PDDocument.load(out).use { assertEquals(2, it.numberOfPages) }
            assertRenders(out)
            val before = s.currentFile.length()
            s.appendPdf(s.originalFile.inputStream(), "self.pdf")
            assertEquals(7, s.pageCount)
            assertTrue("append bloated the file", s.currentFile.length() < before + s.originalFile.length() * 1.3)
            assertRenders(s.currentFile)
        }
    }

    @Test fun compressShrinks() {
        open("compress").use { s ->
            val before = s.currentFile.length()
            assertTrue(s.compress(CompressLevel.Balanced) > 0)
            assertTrue("not smaller: $before -> ${s.currentFile.length()}", s.currentFile.length() < before)
            assertRenders(s.currentFile)
            try { s.compress(CompressLevel.Balanced); fail("second compress should find nothing") } catch (_: PdfEditException) {}
        }
    }

    @Test fun watermarkAndNumbers() {
        open("stamp").use { s ->
            s.watermark("CONFIDENTIAL", 0x8A8A8A, .2f, false, 1f)
            s.watermark("DRAFT", 0xE5484D, .15f, true, .8f)
            s.pageNumbers("Page {n} of {total}", NumberPosition.BottomCenter, 10f, 1, false)
            val t = text(s.currentFile)
            assertTrue(t.contains("CONFIDENTIAL"))
            assertTrue(t.contains("Page 3 of 3"))
            // the original text is still editable
            s.replaceText(0, s.runWith(0, "Page 1 heading").id, "Front heading", false)
            assertTrue(text(s.currentFile).contains("Front heading"))
            // non-Latin text falls back to a system font
            s.watermark("गोपनीय", 0xE5484D, .2f, false, 1f)
            assertRenders(s.currentFile)
        }
    }

    // ───────────── navigation, properties, security ─────────────

    @Test fun outlineAndInfo() {
        open("info").use { s ->
            assertEquals(listOf("Intro" to 0, "Form" to 1, "End" to 2), s.outline().map { it.title to it.pageIndex })
            assertEquals("Fixture", s.info().title)
            s.setInfo("New title", "Me", "Sub", "a, b")
            val i = s.info()
            assertEquals("New title", i.title); assertEquals("Me", i.author)
            assertTrue(i.hasForm)
        }
    }

    @Test fun protectedCopy() {
        open("protect").use { s ->
            val out = File(root, "locked.pdf")
            out.outputStream().use { s.exportProtected(it, "s3cret", true, false) }
            try { PDDocument.load(out).close(); fail("opened without password") } catch (_: Exception) {}
            PDDocument.load(out, "s3cret").use { assertEquals(3, it.numberOfPages) }
        }
    }

    @Test fun unlockOnOpen() {
        try { open("locked-a", pw = "pass1"); fail("expected password prompt") } catch (_: PasswordRequiredException) {}
        val src = File(root, "locked-b-src.pdf").also { fixture(it, "pass1") }
        val dir = File(root, "locked-b")
        try { PdfSession.open(dir, "wrong") { src.inputStream() }; fail("wrong password accepted") } catch (_: PasswordRequiredException) {}
        PdfSession.open(dir, "pass1") { src.inputStream() }.use { s ->
            assertEquals(3, s.pageCount)
            s.replaceText(0, s.runWith(0, "heading").id, "Unlocked heading", false)
            assertRenders(s.currentFile)
        }
        // reopening needs no password any more
        PdfSession.open(dir) { null }.use { assertEquals(3, it.pageCount) }
    }

    @Test fun combineAndImages() {
        val a = File(root, "a.pdf").also { fixture(it) }
        val b = File(root, "b.pdf").also { fixture(it) }
        val out = File(root, "combined.pdf")
        PdfSession.combine(listOf("a.pdf" to { a.inputStream() }, "b.pdf" to { b.inputStream() }), out)
        PDDocument.load(out).use { assertEquals(6, it.numberOfPages) }
        assertTrue("combined is bloated", out.length() < (a.length() + b.length()) * 1.3)
        assertRenders(out)
        val img = File(root, "images.pdf")
        PdfSession.imagesToPdf(listOf({ photo(800, 1200) }, { photo(1200, 800) }), img)
        PDDocument.load(img).use { assertEquals(2, it.numberOfPages) }
        assertRenders(img)
    }

    @Test fun images() {
        open("img").use { s ->
            val m = s.page(0)
            assertEquals(1, m.images.size)
            val im = m.images[0]
            assertNotNull(s.extractImage(0, im.id))
            s.replaceImage(0, im.id, photo(300, 300), ImageFit.Fill)
            s.placeImage(0, NRect(.6f, .8f, .9f, .9f), photo(200, 80), "Stamp")
            s.removeImage(0, s.page(0).images.first().id)
            assertRenders(s.currentFile)
        }
    }
}
