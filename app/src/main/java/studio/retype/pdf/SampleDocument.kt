package studio.retype.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File

/** Builds a realistic two-page invoice so people can try Retype without hunting for a file. */
object SampleDocument {

    fun create(out: File) {
        PDDocument().use { doc ->
            val hero = JPEGFactory.createFromImage(doc, heroBitmap(), 0.9f)
            val logo = JPEGFactory.createFromImage(doc, logoBitmap(), 0.92f)

            // ── Page 1: invoice ──
            val p1 = PDPage(PDRectangle.A4); doc.addPage(p1)
            val w = p1.mediaBox.width; val h = p1.mediaBox.height
            PDPageContentStream(doc, p1).use { cs ->
                cs.drawImage(hero, 0f, h - 170f, w, 170f)
                cs.drawImage(logo, 48f, h - 122f, 56f, 56f)
                text(cs, PDType1Font.HELVETICA_BOLD, 22f, 118f, h - 92f, "Northwind Studio", 1f, 1f, 1f)
                text(cs, PDType1Font.HELVETICA, 10f, 118f, h - 110f, "Brand & product design  ·  Lisbon", .86f, .9f, 1f)

                text(cs, PDType1Font.TIMES_ROMAN, 34f, 48f, h - 230f, "Invoice", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA, 10f, 48f, h - 252f, "No. NW-2026-118   ·   Issued 12 December 2026   ·   Due in 14 days", .38f, .38f, .4f)

                text(cs, PDType1Font.HELVETICA_BOLD, 9f, 48f, h - 292f, "BILLED TO", .18f, .29f, 1f)
                text(cs, PDType1Font.HELVETICA, 11f, 48f, h - 310f, "Aurora Coffee Roasters Ltd.", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA, 11f, 48f, h - 325f, "14 Harbour Lane, Bristol BS1 4QA", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA_BOLD, 9f, 330f, h - 292f, "PROJECT", .18f, .29f, 1f)
                text(cs, PDType1Font.HELVETICA, 11f, 330f, h - 310f, "Packaging refresh, phase 2", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA, 11f, 330f, h - 325f, "Contact: Maya Fernandes", .1f, .1f, .12f)

                // table header
                cs.setNonStrokingColor(.95f, .94f, .92f)
                cs.addRect(40f, h - 385f, w - 80f, 26f); cs.fill()
                text(cs, PDType1Font.HELVETICA_BOLD, 9f, 52f, h - 375f, "DESCRIPTION", .35f, .35f, .37f)
                text(cs, PDType1Font.HELVETICA_BOLD, 9f, 360f, h - 375f, "HOURS", .35f, .35f, .37f)
                text(cs, PDType1Font.HELVETICA_BOLD, 9f, 430f, h - 375f, "RATE", .35f, .35f, .37f)
                text(cs, PDType1Font.HELVETICA_BOLD, 9f, 500f, h - 375f, "AMOUNT", .35f, .35f, .37f)

                val rows = listOf(
                    listOf("Discovery workshop & moodboards", "12", "$95", "$1,140.00"),
                    listOf("Label system — 6 SKUs", "18", "$95", "$1,710.00"),
                    listOf("Print-ready artwork & proofs", "10", "$95", "$950.00"),
                    listOf("Photography art direction", "5", "$96", "$480.00"),
                )
                rows.forEachIndexed { i, r ->
                    val y = h - 410f - i * 30f
                    text(cs, PDType1Font.HELVETICA, 11f, 52f, y, r[0], .1f, .1f, .12f)
                    text(cs, PDType1Font.HELVETICA, 11f, 360f, y, r[1], .1f, .1f, .12f)
                    text(cs, PDType1Font.HELVETICA, 11f, 430f, y, r[2], .1f, .1f, .12f)
                    text(cs, PDType1Font.HELVETICA, 11f, 500f, y, r[3], .1f, .1f, .12f)
                    cs.setStrokingColor(.9f, .89f, .87f); cs.setLineWidth(.6f)
                    cs.moveTo(40f, y - 11f); cs.lineTo(w - 40f, y - 11f); cs.stroke()
                }

                text(cs, PDType1Font.HELVETICA, 11f, 400f, h - 560f, "Subtotal", .38f, .38f, .4f)
                text(cs, PDType1Font.HELVETICA, 11f, 500f, h - 560f, "$4,280.00", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA, 11f, 400f, h - 578f, "VAT 0%", .38f, .38f, .4f)
                text(cs, PDType1Font.HELVETICA, 11f, 500f, h - 578f, "$0.00", .1f, .1f, .12f)
                cs.setNonStrokingColor(.18f, .29f, 1f)
                cs.addRect(390f, h - 625f, w - 430f, 34f); cs.fill()
                text(cs, PDType1Font.HELVETICA_BOLD, 12f, 400f, h - 612f, "Total due", 1f, 1f, 1f)
                text(cs, PDType1Font.HELVETICA_BOLD, 14f, 488f, h - 613f, "$4,280.00", 1f, 1f, 1f)

                text(cs, PDType1Font.TIMES_ITALIC, 12f, 48f, h - 690f, "Thank you — it was a joy to work on this.", .25f, .25f, .28f)
                text(cs, PDType1Font.HELVETICA, 9f, 48f, h - 760f, "Bank transfer: Northwind Studio Lda  ·  IBAN PT50 0000 0000 0000 0000 0000 0", .45f, .45f, .47f)
                text(cs, PDType1Font.HELVETICA, 9f, 48f, h - 774f, "Questions? hello@northwind.studio", .45f, .45f, .47f)
            }

            // ── Page 2: project note ──
            val p2 = PDPage(PDRectangle.A4); doc.addPage(p2)
            PDPageContentStream(doc, p2).use { cs ->
                text(cs, PDType1Font.TIMES_ROMAN, 28f, 48f, h - 90f, "Project notes", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA, 10f, 48f, h - 110f, "Phase 2 summary for Aurora Coffee Roasters", .38f, .38f, .4f)
                cs.drawImage(hero, 48f, h - 400f, w - 96f, 260f)
                val body = listOf(
                    "The refreshed system keeps the original sunrise mark but",
                    "gives each roast its own colour band, so shelves read",
                    "from a distance and every bag still feels like one family.",
                    "",
                    "Next steps: final colour proofs on kraft stock, then a",
                    "small press run of 500 bags for the January launch.",
                )
                body.forEachIndexed { i, line ->
                    if (line.isNotEmpty()) text(cs, PDType1Font.TIMES_ROMAN, 13f, 48f, h - 440f - i * 20f, line, .15f, .15f, .17f)
                }
                text(cs, PDType1Font.HELVETICA_BOLD, 11f, 48f, h - 600f, "Maya Fernandes", .1f, .1f, .12f)
                text(cs, PDType1Font.HELVETICA, 10f, 48f, h - 615f, "Creative Director, Northwind Studio", .38f, .38f, .4f)
            }
            doc.save(out)
        }
    }

    private fun text(cs: PDPageContentStream, f: PDFont, size: Float, x: Float, y: Float, s: String, r: Float, g: Float, b: Float) {
        cs.beginText()
        cs.setFont(f, size)
        cs.setNonStrokingColor(r, g, b)
        cs.newLineAtOffset(x, y)
        cs.showText(s)
        cs.endText()
    }

    private fun heroBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(1200, 340, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 1200f, 340f, intArrayOf(0xFF1B2A8F.toInt(), 0xFF2E4BFF.toInt(), 0xFF7B5CFF.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 1200f, 340f, p)
        p.shader = RadialGradient(980f, 60f, 420f, 0x66FFC27A, 0x00FFC27A, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 1200f, 340f, p)
        p.shader = null
        p.color = 0x22FFFFFF
        for (i in 0 until 9) c.drawCircle(1050f - i * 40f, 300f, 60f + i * 26f, p.apply { style = Paint.Style.STROKE; strokeWidth = 2f })
        return bmp
    }

    private fun logoBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFF2440E0.toInt())
        p.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(30f, 30f, 210f, 210f, 48f, 48f, p)
        p.color = 0xFFFFB35C.toInt()
        c.drawCircle(120f, 140f, 52f, p)
        p.color = 0xFF2440E0.toInt()
        c.drawRect(52f, 140f, 188f, 196f, p)
        return bmp
    }
}
