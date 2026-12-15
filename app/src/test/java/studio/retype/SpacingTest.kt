package studio.retype

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import studio.retype.pdf.PdfSession
import java.io.File

/** Retyping a line must keep its word spaces, even when the PDF's space glyph has no width (Word / Docs style). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpacingTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var root: File

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        root = File(ctx.cacheDir, "spacing").apply { deleteRecursively(); mkdirs() }
    }

    /** Helvetica with an explicit /Widths where the space is 0; words are separated by TJ gaps. */
    private fun fixture(zeroWidthSpace: Boolean): File {
        val f = File(root, "doc-$zeroWidthSpace.pdf")
        PDDocument().use { d ->
            val page = PDPage(PDRectangle.A4); d.addPage(page)
            val helv = PDType1Font.HELVETICA
            val widths = COSArray()
            for (c in 32..126) widths.add(COSFloat(if (c == 32 && zeroWidthSpace) 0f else helv.getWidth(c)))
            val font = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.FONT); setItem(COSName.SUBTYPE, COSName.TYPE1)
                setItem(COSName.BASE_FONT, COSName.getPDFName("Helvetica"))
                setItem(COSName.FIRST_CHAR, COSInteger.get(32)); setItem(COSName.LAST_CHAR, COSInteger.get(126))
                setItem(COSName.WIDTHS, widths); setItem(COSName.ENCODING, COSName.WIN_ANSI_ENCODING)
            }
            page.resources = PDResources().apply { cosObject.setItem(COSName.FONT, COSDictionary().apply { setItem(COSName.getPDFName("F1"), font) }) }
            val gap = if (zeroWidthSpace) -278 else 0   // the gap Word puts in place of the space width
            val content = "BT /F1 12 Tf 72 700 Td [(Total ) $gap (amount ) $gap (due: 1,250.00)] TJ ET\n" +
                "BT /F1 12 Tf 72 680 Td [(Paid ) $gap (by ) $gap (cheque)] TJ ET\n"
            page.setContents(PDStream(d, content.byteInputStream()))
            d.save(f)
        }
        return f
    }

    private fun text(f: File) = PDDocument.load(f).use { PDFTextStripper().getText(it) }

    /** Visible gap (pt) between the end of [before] and the start of [after] on the line containing them. */
    private fun visibleGap(f: File, before: String, after: String): Float {
        val glyphs = ArrayList<com.tom_roush.pdfbox.text.TextPosition>()
        PDDocument.load(f).use { d ->
            object : PDFTextStripper() {
                override fun processTextPosition(t: com.tom_roush.pdfbox.text.TextPosition) { glyphs += t }
            }.getText(d)
        }
        val line = glyphs.filter { it.unicode != " " }
        val s = line.joinToString("") { it.unicode }
        val i = s.indexOf(before + after)
        check(i >= 0) { "\"$before$after\" not found in $s" }
        val end = line[i + before.length - 1].let { it.xDirAdj + it.widthDirAdj }
        return line[i + before.length].xDirAdj - end
    }

    private fun retype(zero: Boolean): String {
        PdfSession.open(File(root, "ws-$zero")) { fixture(zero).inputStream() }.use { s ->
            val run = s.page(0).runs.first { it.text.startsWith("Total") }
            assertEquals("Total amount due: 1,250.00", run.text)
            println("RATIO zero=$zero " + s.previewReplace(0, run.id, "Total amount due: 1,350.00", false) + " runs=" + s.page(0).runs.map { it.text + it.bounds })
            s.replaceText(0, run.id, "Total amount due: 1,350.00", false)
            run {
                val gl = ArrayList<com.tom_roush.pdfbox.text.TextPosition>()
                PDDocument.load(s.currentFile).use { d -> object : PDFTextStripper() { override fun processTextPosition(t: com.tom_roush.pdfbox.text.TextPosition) { gl += t } }.getText(d) }
                println("GLYPHS " + gl.joinToString(" ") { it.unicode + "@" + it.xDirAdj.toInt() + "," + it.yDirAdj.toInt() })
                PDDocument.load(s.currentFile).use { d -> println("CONTENT " + d.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1).replace("\n", " | ")) }
            }
            val gap = visibleGap(s.currentFile, "Total", "amount")
            assertTrue("word gap collapsed to $gap pt", gap > 2f)
            return text(s.currentFile)
        }
    }

    @Test fun keepsSpacesWhenSpaceGlyphHasNoWidth() {
        val out = retype(zero = true)
        assertTrue(out, out.contains("Total amount due: 1,350.00"))
    }

    @Test fun keepsSpacesWithNormalSpaceGlyph() {
        val out = retype(zero = false)
        assertTrue(out, out.contains("Total amount due: 1,350.00"))
    }
}
