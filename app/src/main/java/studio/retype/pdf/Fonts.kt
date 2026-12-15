package studio.retype.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDSimpleFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDVectorFont
import java.io.ByteArrayInputStream
import java.io.File

internal data class FontInfo(
    val display: String, val family: String, val bold: Boolean, val italic: Boolean, val serif: Boolean, val mono: Boolean,
)

internal object FontNames {
    private val serifHints = listOf("times", "serif", "georgia", "garamond", "cambria", "book", "palatino", "minion", "baskerville", "caslon", "didot", "bodoni", "merriweather", "lora", "playfair", "charter", "roman")
    private val monoHints = listOf("courier", "mono", "consolas", "menlo", "code", "typewriter")

    fun describe(raw: String): FontInfo {
        val noSubset = raw.substringAfter('+', raw)
        val lower = noSubset.lowercase()
        val family = noSubset.split('-', ',', '_').first()
            .replace(Regex("(PS|MT|Std|Pro|LT)$"), "")
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        val bold = listOf("bold", "black", "heavy", "semibold", "demi", ",bd", "-bd").any { it in lower }
        val italic = "italic" in lower || "oblique" in lower || lower.endsWith("-it") || lower.endsWith(",it")
        val serif = serifHints.any { it in lower } && "sans" !in lower
        val mono = monoHints.any { it in lower }
        val weight = when {
            "black" in lower || "heavy" in lower -> "Black"
            "extrabold" in lower -> "ExtraBold"
            "semibold" in lower || "demi" in lower -> "SemiBold"
            bold -> "Bold"
            "medium" in lower -> "Medium"
            "light" in lower -> "Light"
            else -> "Regular"
        }
        val display = buildString {
            append(family.ifBlank { "Unknown" })
            if (weight != "Regular") append(' ').append(weight)
            if (italic) append(" Italic")
        }
        return FontInfo(display, family, bold, italic, serif, mono)
    }

    fun ascentDescent(font: PDFont): Pair<Float, Float> {
        val d = font.fontDescriptor
        var asc = (d?.ascent ?: 0f) / 1000f
        var desc = (d?.descent ?: 0f) / 1000f
        if (asc <= 0.3f || asc > 1.3f) asc = 0.78f
        if (desc >= 0f || desc < -0.6f) desc = -0.22f
        return asc to desc
    }
}

/** One piece of a string to write with a given font: real glyph bytes, or a positional gap (missing space). */
internal sealed class Piece {
    class Glyph(val bytes: ByteArray, val code: Int, val w0: Float, val isSingleByteSpace: Boolean) : Piece()
    class Gap(val em: Float) : Piece()
}

internal class Encoded(val pieces: List<Piece>, val missing: String)

/**
 * Encodes Unicode text into raw code bytes of an existing PDF font.
 * Subset fonts usually lack a usable Unicode cmap, so we first reuse code↔unicode pairs observed on
 * the pages, then the font's ToUnicode table, then PDFBox's own encoder. A glyph only counts as
 * available if the embedded program actually contains it.
 */
internal class FontEncoder(private val font: PDFont, observed: Map<String, ByteArray>) {
    private val map = HashMap(observed)
    private var swept = false

    fun encode(text: String): Encoded {
        val pieces = ArrayList<Piece>()
        val missing = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ch = String(Character.toChars(cp))
            i += Character.charCount(cp)
            val bytes = lookup(ch)
            if (bytes != null) {
                val code = readCode(bytes)
                pieces += Piece.Glyph(bytes, code, font.getWidth(code) / 1000f, bytes.size == 1 && code == 32)
            } else if (ch == " " || ch == " ") {
                pieces += Piece.Gap(spaceEm())
            } else {
                if (!missing.contains(ch)) missing.append(ch)
            }
        }
        return Encoded(pieces, missing.toString())
    }

    private fun lookup(ch: String): ByteArray? {
        map[ch]?.let { if (exists(it, ch)) return it }
        tryEncode(ch)?.let { if (exists(it, ch)) { map[ch] = it; return it } }
        if (!swept) { sweep(); swept = true; map[ch]?.let { if (exists(it, ch)) return it } }
        return null
    }

    private fun tryEncode(ch: String): ByteArray? = try {
        font.encode(ch).takeIf { it.isNotEmpty() }
    } catch (_: Throwable) { null }

    private fun exists(bytes: ByteArray, ch: String): Boolean {
        val code = readCode(bytes)
        if (font is PDVectorFont) {
            val has = try { (font as PDVectorFont).hasGlyph(code) } catch (_: Throwable) { true }
            if (!has) return false
        }
        val width = try { font.getWidth(code) } catch (_: Throwable) { 0f }
        // A space glyph with no width would collapse every word gap; let the caller draw the gap instead.
        return width > 0f
    }

    private fun readCode(bytes: ByteArray): Int = try {
        font.readCode(ByteArrayInputStream(bytes))
    } catch (_: Throwable) { bytes[0].toInt() and 0xFF }

    /** Reverse the ToUnicode map so characters that never appeared on the page can still be found. */
    private fun sweep() {
        try {
            when (font) {
                is PDSimpleFont -> for (c in 0..255) {
                    val u = font.toUnicode(c) ?: continue
                    map.putIfAbsent(u, byteArrayOf(c.toByte()))
                }
                is PDType0Font -> if (font.cMap?.name?.startsWith("Identity") == true) {
                    for (c in 0..0xFFFF) {
                        val u = font.toUnicode(c) ?: continue
                        map.putIfAbsent(u, byteArrayOf((c shr 8).toByte(), (c and 0xFF).toByte()))
                    }
                }
            }
        } catch (_: Throwable) { }
    }

    fun spaceEm(): Float {
        val sw = try { font.spaceWidth } catch (_: Throwable) { 0f }
        return if (sw in 100f..800f) sw / 1000f else 0.26f
    }
}

/** Finds the closest installed system font when the original program lacks a glyph. */
internal object FontMatcher {
    private val dirs = listOf("/system/fonts", "/product/fonts")

    private val sansRegular = listOf("Roboto-Regular.ttf", "RobotoStatic-Regular.ttf", "NotoSans-Regular.ttf", "DroidSans.ttf")
    private val sansBold = listOf("Roboto-Bold.ttf", "RobotoStatic-Bold.ttf", "NotoSans-Bold.ttf", "DroidSans-Bold.ttf")
    private val sansItalic = listOf("Roboto-Italic.ttf", "RobotoStatic-Italic.ttf", "NotoSans-Italic.ttf")
    private val serifRegular = listOf("NotoSerif-Regular.ttf", "DroidSerif-Regular.ttf")
    private val serifBold = listOf("NotoSerif-Bold.ttf", "DroidSerif-Bold.ttf")
    private val serifItalic = listOf("NotoSerif-Italic.ttf", "DroidSerif-Italic.ttf")
    private val mono = listOf("DroidSansMono.ttf", "NotoSansMono-Regular.ttf", "CutiveMono.ttf")

    data class Candidate(val file: File, val label: String, val needsFakeBold: Boolean, val score: Int)

    fun find(serif: Boolean, monoWanted: Boolean, bold: Boolean, italic: Boolean): Candidate? {
        fun first(names: List<String>): File? =
            names.firstNotNullOfOrNull { n -> dirs.map { File(it, n) }.firstOrNull { it.canRead() && !isVariable(it) } }

        val familyLabel = when { monoWanted -> "Mono"; serif -> "Noto Serif"; else -> "Roboto" }
        val (list, boldList, italicList) = when {
            monoWanted -> Triple(mono, mono, mono)
            serif -> Triple(serifRegular, serifBold, serifItalic)
            else -> Triple(sansRegular, sansBold, sansItalic)
        }
        if (bold) first(boldList)?.let { return Candidate(it, "$familyLabel Bold", false, 90) }
        if (italic) first(italicList)?.let { return Candidate(it, "$familyLabel Italic", false, 88) }
        first(list)?.let { return Candidate(it, if (bold) "$familyLabel Bold" else familyLabel, bold, if (bold) 84 else 90) }
        // family not present on this device: any sans
        first(sansRegular)?.let { return Candidate(it, "Roboto", bold, 78) }
        return null
    }

    private val variable = HashMap<String, Boolean>()

    /** Variable fonts (an 'fvar' table) embed with the wrong glyphs, so they're never used. */
    fun isVariable(f: File): Boolean = variable.getOrPut(f.canonicalPath) {
        try {
            java.io.RandomAccessFile(f, "r").use { r ->
                r.seek(4); val n = r.readUnsignedShort()
                (0 until n).any { i ->
                    r.seek(12L + i * 16L)
                    val tag = ByteArray(4).also { r.readFully(it) }
                    String(tag, Charsets.ISO_8859_1) == "fvar"
                }
            }
        } catch (_: Exception) { true }
    }

    private val cache = HashMap<Pair<PDDocument, String>, PDType0Font>()

    fun load(doc: PDDocument, c: Candidate): PDType0Font =
        cache.getOrPut(doc to c.file.path) {
            // Full embed: PDFBox's subsetter renumbers glyphs wrongly for Android's system fonts.
            c.file.inputStream().use { PDType0Font.load(doc, it, false) }
        }

    fun forget(doc: PDDocument) { cache.keys.removeAll { it.first === doc } }
}
