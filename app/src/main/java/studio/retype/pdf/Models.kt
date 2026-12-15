package studio.retype.pdf

import androidx.compose.runtime.Immutable

/** A rectangle in page *display* space, normalised to 0..1 (top-left origin, page rotation applied). */
@Immutable
data class NRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    fun contains(x: Float, y: Float, slop: Float = 0f) =
        x >= left - slop && x <= right + slop && y >= top - slop && y <= bottom + slop

    fun union(o: NRect) = NRect(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))
}

/** One editable line of text, as the user sees it. */
@Immutable
data class TextRun(
    val id: Int,
    val pageIndex: Int,
    val text: String,
    val bounds: NRect,
    val fontName: String,       // cleaned, human readable ("Inter Bold")
    val rawFontName: String,    // as stored ("ABCDEF+Inter-Bold")
    val fontSizePt: Float,      // visual size on the page
    val color: Int,             // 0xRRGGBB
    val editable: Boolean,
    val lockedReason: String? = null,
    val bold: Boolean,
    val italic: Boolean,
    val serif: Boolean,
    val mono: Boolean,
    /** Invisible text laid over a scan by OCR: searchable and selectable, not retypeable. */
    val ocr: Boolean = false,
)

@Immutable
data class ImageBox(
    val id: Int,
    val pageIndex: Int,
    val bounds: NRect,
    val pixelWidth: Int,
    val pixelHeight: Int,
)

@Immutable
data class PageModel(
    val pageIndex: Int,
    val runs: List<TextRun>,
    val images: List<ImageBox>,
)

/** How a replacement image fills the original frame. */
enum class ImageFit { Fill, Fit }

enum class FontStyleChoice(val label: String) { Sans("Sans"), Serif("Serif"), Mono("Mono") }

/** What the engine will do with a proposed text edit, before it does it. */
@Immutable
data class FontReport(
    val usesOriginalFont: Boolean,
    val fontLabel: String,          // font that will actually be written
    val matchPercent: Int,          // 100 = byte-identical font program
    val missingChars: String,       // characters no available font can draw
    val widthRatio: Float,          // new width / original width
    val issues: List<FormatIssue> = emptyList(),
) {
    val breaksFormat: Boolean get() = issues.any { it.blocking }
}

/** Thrown when Strict format refuses an edit; carries what would have gone wrong. */
class FormatException(val issues: List<FormatIssue>) :
    PdfEditException("Strict format: " + issues.joinToString(" · ") { it.message })

/** Something about an edit that would make the page look different from the original's formatting. */
data class FormatIssue(val kind: Kind, val message: String, val blocking: Boolean = true) {
    enum class Kind { FontChanged, MissingGlyphs, FakeBold, Squeezed, PastMargin, BreaksJustify, Longer, Overlaps, LineCount, Wraps }
}

@Immutable
data class NewTextStyle(
    val family: FontStyleChoice = FontStyleChoice.Sans,
    val bold: Boolean = false,
    val sizePt: Float = 14f,
    val color: Int = 0x1A1A1C,
)

/** Changes to an existing line's look or position. Null / 1 / 0 mean "keep as is". */
@Immutable
data class TextOverrides(
    val color: Int? = null,
    val sizeScale: Float = 1f,
    val moveX: Float = 0f,   // normalised display units
    val moveY: Float = 0f,
    /** Stretch the word gaps so the line spans this width (normalised display units) — justified text. */
    val justifyWidth: Float? = null,
) {
    val isIdentity get() = color == null && sizeScale == 1f && moveX == 0f && moveY == 0f && justifyWidth == null
}

@Immutable
data class FindMatch(val run: TextRun, val start: Int, val end: Int)

enum class SmartKind(val label: String) { Amount("Amounts"), Date("Dates"), Email("Emails"), Phone("Phone numbers"), Link("Links") }

@Immutable
data class SmartField(val kind: SmartKind, val value: String, val run: TextRun)

open class PdfEditException(message: String) : Exception(message)

// ───────────────────────── v3 tools ─────────────────────────

enum class MarkupKind(val label: String) { Highlight("Highlight"), Underline("Underline"), Strike("Strike") }

/** A freehand stroke in display space; [points] are x,y pairs (0..1), [width] is a fraction of page width. */
@Immutable
data class InkStroke(val points: FloatArray, val color: Int, val width: Float, val alpha: Float) {
    override fun equals(other: Any?) = this === other
    override fun hashCode() = System.identityHashCode(this)
}

enum class FieldKind { Text, Check, Radio, Choice, Signature, Other }

@Immutable
data class FormField(
    val name: String,
    val label: String,
    val kind: FieldKind,
    val value: String,
    val options: List<String>,
    val pageIndex: Int,
    val bounds: NRect?,
    val readOnly: Boolean,
    val multiline: Boolean,
)

@Immutable
data class OutlineItem(val title: String, val pageIndex: Int, val depth: Int)

@Immutable
data class DocInfo(
    val title: String, val author: String, val subject: String, val keywords: String,
    val creator: String, val producer: String, val pages: Int, val pdfVersion: Float,
    val created: Long?, val modified: Long?, val fileSize: Long, val hasForm: Boolean,
)

enum class CompressLevel(val label: String, val maxPx: Int, val quality: Float) {
    Light("Light", 2400, .85f), Balanced("Balanced", 1700, .72f), Strong("Strong", 1100, .55f)
}

enum class NumberPosition(val label: String) { BottomCenter("Bottom centre"), BottomRight("Bottom right"), BottomLeft("Bottom left"), TopRight("Top right") }

class PasswordRequiredException(message: String) : PdfEditException(message)

/** One recognised line of text, in normalised display coordinates of its page. */
data class OcrLine(val text: String, val bounds: NRect)


/** Runs grouped into visual lines, top to bottom; each line's runs left to right. */
fun linesOf(runs: List<TextRun>): List<List<TextRun>> {
    val lines = ArrayList<MutableList<TextRun>>()
    for (m in runs.sortedBy { it.bounds.top }) {
        val l = lines.lastOrNull()
        if (l != null && m.bounds.centerY > l.minOf { it.bounds.top } && m.bounds.centerY < l.maxOf { it.bounds.bottom }) l += m
        else lines += mutableListOf(m)
    }
    return lines.map { l -> l.sortedBy { it.bounds.left } }
}

/**
 * The text of a selected block, ready to edit: a paragraph (lines sharing a left edge and size) reads as one
 * flowing sentence; anything else (a list, a table, an address) keeps one line per row.
 */
fun blockText(runs: List<TextRun>): String {
    val lines = linesOf(runs)
    if (lines.isEmpty()) return ""
    val rows = lines.map { l -> l.joinToString(" ") { it.text } }
    val lefts = lines.map { it.first().bounds.left }
    val tol = .012f
    val right = lines.maxOf { l -> l.last().bounds.right }
    val measure = right - lefts.min()
    // Prose, not a form or list: one run per line, body lines share a left edge (the first may indent),
    // and every line but the last is long and reaches close to the right edge.
    val flowing = lines.size >= 2 && lines.all { it.size == 1 } &&
        lefts.drop(1).all { kotlin.math.abs(it - lefts[1]) < tol } && lefts[0] >= lefts[1] - tol &&
        lines.all { kotlin.math.abs(it.first().fontSizePt - lines[0].first().fontSizePt) < .6f } &&
        lines.dropLast(1).all { l -> l[0].text.length >= 25 && l[0].bounds.right >= right - measure * .15f }
    if (!flowing) return rows.joinToString("\n")
    return rows.fold("") { acc, r ->
        when {
            acc.isEmpty() -> r
            acc.endsWith("-") && acc.length > 1 && acc[acc.length - 2].isLetter() && r.firstOrNull()?.isLowerCase() == true -> acc.dropLast(1) + r
            else -> "$acc $r"
        }
    }
}
