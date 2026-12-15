package studio.retype.pdf

import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingColorN
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingColorSpace
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingDeviceCMYKColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingDeviceGrayColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingDeviceRGBColor
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType3Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDTransparencyGroup
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.util.Vector
import java.io.ByteArrayInputStream
import java.io.Writer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Everything we learn about one drawn glyph, including exactly which operator drew it. */
internal class GlyphRec(
    val opIndex: Int,            // index of the show-text operator in the page's top-level content
    val glyphInOp: Int,          // n-th glyph drawn by that operator
    val code: Int,
    val codeBytes: ByteArray,
    val unicode: String?,
    val font: PDFont,
    val fontResName: COSName?,
    val tfs: Float,
    val th: Float,               // horizontal scaling as a fraction (1 = 100%)
    val tc: Float,
    val tw: Float,
    val rise: Float,
    val renderMode: Int,
    val w0: Float,               // advance in glyph-text units (width / 1000)
    val textMatrix: Matrix,      // Tm at glyph start
    val ctm: Matrix,
    val trm: Matrix,             // text rendering matrix
    val color: Int,
    val depth: Int,              // 0 = page content, >0 = inside a form XObject
    val user: FloatArray,        // axis aligned bounds in user space: l, b, r, t
)

internal class ImageRec(
    val name: COSName,
    val resources: PDResources,
    val xobject: PDImageXObject,
    val ctm: Matrix,
)

internal class RunRec(val glyphs: List<GlyphRec>) {
    /** For each character of the run's text, the index of the glyph that produced it (-1 = inferred space). */
    var charMap: IntArray = IntArray(0)
}

internal class PageAnalysis(
    val model: PageModel,
    val runs: List<RunRec>,
    val images: List<ImageRec>,
    val topLevelOperatorCount: Int,
)

/**
 * Walks a page with PDFBox's text engine and records glyph geometry together with the operator
 * index that produced it, so an edit can surgically rewrite that operator later.
 */
internal class PageAnalyzer(private val doc: PDDocument) {

    fun analyze(pageIndex: Int): PageAnalysis {
        val page = doc.getPage(pageIndex)
        val engine = Engine()
        engine.sortByPosition = false
        engine.startPage = pageIndex + 1
        engine.endPage = pageIndex + 1
        engine.writeText(doc, NullWriter)

        val geo = PageGeometry(page)
        val runs = groupRuns(engine.glyphs)
        val built = runs.map { r -> r to toTextRun(0, pageIndex, r, geo) }.filter { it.second.text.isNotBlank() }
        val textRuns = built.mapIndexed { i, (_, t) -> t.copy(id = i) }
        val runRecs = built.map { it.first }
        val images = engine.images.mapIndexed { i, img ->
            ImageBox(i, pageIndex, geo.unitSquareBounds(img.ctm), img.xobject.width, img.xobject.height)
        }
        return PageAnalysis(PageModel(pageIndex, textRuns, images), runRecs, engine.images, engine.topOps)
    }

    // ───────────────────────── grouping ─────────────────────────

    private fun groupRuns(glyphs: List<GlyphRec>): List<RunRec> {
        val out = ArrayList<RunRec>()
        var cur = ArrayList<GlyphRec>()
        fun flush() { if (cur.isNotEmpty()) { out += RunRec(cur); cur = ArrayList() } }

        for (g in glyphs) {
            val p = cur.lastOrNull()
            if (p != null && !continues(p, g)) flush()
            cur.add(g)
        }
        flush()
        return out
    }

    private fun continues(p: GlyphRec, g: GlyphRec): Boolean {
        if ((p.renderMode == 3) != (g.renderMode == 3)) return false
        if (fontKey(p.font) != fontKey(g.font) || abs(p.tfs - g.tfs) > 0.01f || p.depth != g.depth) return false
        if (!sameMatrix(p.ctm, g.ctm)) return false
        val size = userSize(p.trm)
        if (size <= 0f) return false
        // baseline direction of the previous glyph
        val ax = p.trm.scaleX; val ay = p.trm.shearY
        val len = hypot(ax, ay).takeIf { it > 0f } ?: return false
        val dx = ax / len; val dy = ay / len
        // end of previous glyph
        val ex = p.trm.translateX + ax * p.w0
        val ey = p.trm.translateY + ay * p.w0
        val vx = g.trm.translateX - ex
        val vy = g.trm.translateY - ey
        val along = vx * dx + vy * dy
        val perp = -vx * dy + vy * dx
        return abs(perp) < size * 0.3f && along > -size * 0.35f && along < size * 1.1f
    }

    private fun toTextRun(id: Int, pageIndex: Int, r: RunRec, geo: PageGeometry): TextRun {
        val first = r.glyphs.first()
        val sb = StringBuilder()
        val map = ArrayList<Int>()
        var prev: GlyphRec? = null
        r.glyphs.forEachIndexed { gi, g ->
            val u = g.unicode ?: "�"
            if (prev != null) {
                val gap = gapBetween(prev!!, g)
                val size = userSize(prev!!.trm)
                if (gap > size * 0.18f && !sb.endsWith(" ") && !u.startsWith(" ")) { sb.append(' '); map += -1 }
            }
            sb.append(u)
            repeat(u.length) { map += gi }
            prev = g
        }
        val lead = sb.length - sb.trimStart().length
        val trimmedLen = sb.trim().length
        r.charMap = map.drop(lead).take(trimmedLen).toIntArray()
        var l = Float.MAX_VALUE; var b = Float.MAX_VALUE; var rr = -Float.MAX_VALUE; var t = -Float.MAX_VALUE
        r.glyphs.forEach { l = min(l, it.user[0]); b = min(b, it.user[1]); rr = max(rr, it.user[2]); t = max(t, it.user[3]) }
        val bounds = geo.userRectToDisplay(l, b, rr, t)

        val raw = first.font.name ?: first.font.fontDescriptor?.fontName ?: "Unknown"
        val info = FontNames.describe(raw)
        val ocr = first.renderMode == RenderingMode.NEITHER.intValue()
        val (editable, reason) = when {
            ocr -> false to "This is recognised text over a scan."
            first.depth > 0 -> false to "This text lives inside a reusable form object."
            first.font is PDType0Font && (first.font as PDType0Font).isVertical -> false to "Vertical writing isn't supported yet."
            first.fontResName == null -> false to "Font reference couldn't be resolved."
            else -> true to null
        }
        return TextRun(
            id = id,
            pageIndex = pageIndex,
            text = sb.toString().trim(),
            bounds = bounds,
            fontName = info.display,
            rawFontName = raw,
            fontSizePt = (userSize(first.trm) * 10f).toInt() / 10f,
            color = first.color,
            editable = editable,
            lockedReason = reason,
            bold = info.bold, italic = info.italic, serif = info.serif, mono = info.mono,
            ocr = ocr,
        )
    }

    // ───────────────────────── engine ─────────────────────────

    private inner class Engine : PDFTextStripper() {
        val glyphs = ArrayList<GlyphRec>()
        val images = ArrayList<ImageRec>()
        var topOps = 0
        private var depth = 0
        private var currentOp = -1
        private var glyphInOp = 0
        private var fontResName: COSName? = null
        private var pendingCodes: ArrayDeque<ByteArray> = ArrayDeque()

        init {
            addOperator(SetNonStrokingColorSpace())
            addOperator(SetNonStrokingColor())
            addOperator(SetNonStrokingColorN())
            addOperator(SetNonStrokingDeviceRGBColor())
            addOperator(SetNonStrokingDeviceGrayColor())
            addOperator(SetNonStrokingDeviceCMYKColor())
        }

        /**
         * PDFBox runs some operators *through other operators* (T* → Td, ' → T* + Tj, " → Tw Tc ',
         * TD → TL Td). Those nested calls come back through here, but they are not in the content
         * stream — so only the outermost call may advance the operator index, or every later index
         * drifts and edits land on the wrong line.
         */
        private var nested = 0

        // PDFBox passes null operands for some nested calls (e.g. ' → T*), so this must accept null.
        override fun processOperator(operator: Operator, operands: MutableList<COSBase>?) {
            val name = operator.name
            val args: List<COSBase> = operands ?: emptyList()
            if (nested == 0) {
                if (depth == 0) {
                    currentOp = topOps
                    topOps++
                }
                glyphInOp = 0
                when (name) {
                    "Tf" -> fontResName = args.firstOrNull() as? COSName
                    "Tj", "'", "\"", "TJ" -> prepareCodes(name, args)
                    "Do" -> recordImage(args)
                }
            } else if (name == "Tf") {
                fontResName = args.firstOrNull() as? COSName
            }
            nested++
            try { super.processOperator(operator, operands) } finally { nested-- }
        }

        /** Pre-decode the string operands so each glyph knows its exact source bytes. */
        private fun prepareCodes(name: String, operands: List<COSBase>) {
            pendingCodes.clear()
            val font = graphicsState.textState.font ?: return
            val strings: List<COSString> = when (name) {
                "TJ" -> (operands.firstOrNull() as? COSArray)?.mapNotNull { it as? COSString } ?: emptyList()
                else -> listOfNotNull(operands.lastOrNull() as? COSString)
            }
            for (s in strings) pendingCodes.addAll(decodeCodes(font, s.bytes))
        }

        private fun recordImage(operands: List<COSBase>) {
            val n = operands.firstOrNull() as? COSName ?: return
            val res = resources ?: return
            try {
                val x = res.getXObject(n)
                if (x is PDImageXObject) {
                    images += ImageRec(n, res, x, graphicsState.currentTransformationMatrix.clone())
                }
            } catch (_: Exception) { }
        }

        override fun showForm(form: PDFormXObject) {
            val saved = nested; nested = 0; depth++
            try { super.showForm(form) } finally { depth--; nested = saved }
        }

        override fun showTransparencyGroup(form: PDTransparencyGroup) {
            val saved = nested; nested = 0; depth++
            try { super.showTransparencyGroup(form) } finally { depth--; nested = saved }
        }

        override fun showGlyph(
            textRenderingMatrix: Matrix, font: PDFont, code: Int, unicode: String?, displacement: Vector,
        ) {
            super.showGlyph(textRenderingMatrix, font, code, unicode, displacement)
            val bytes = pendingCodes.removeFirstOrNull() ?: byteArrayOf(code.toByte())
            val gs = graphicsState
            val ts = gs.textState
            val color = try { gs.nonStrokingColor.toRGB() } catch (_: Exception) { 0 }
            val w0 = displacement.x
            val (asc, desc) = FontNames.ascentDescent(font)
            val user = boxOf(textRenderingMatrix, w0, asc, desc)
            glyphs += GlyphRec(
                opIndex = if (depth == 0) currentOp else -1,
                glyphInOp = glyphInOp++,
                code = code,
                codeBytes = bytes,
                unicode = unicode,
                font = font,
                fontResName = if (depth == 0) fontResName else null,
                tfs = ts.fontSize,
                th = ts.horizontalScaling / 100f,
                tc = ts.characterSpacing,
                tw = ts.wordSpacing,
                rise = ts.rise,
                renderMode = ts.renderingMode.intValue(),
                w0 = w0,
                textMatrix = textMatrix.clone(),
                ctm = gs.currentTransformationMatrix.clone(),
                trm = textRenderingMatrix.clone(),
                color = color and 0xFFFFFF,
                depth = depth,
                user = user,
            )
        }

        // We only need the glyph callbacks; skip building the text output.
        override fun writeString(text: String?, textPositions: MutableList<com.tom_roush.pdfbox.text.TextPosition>?) {}
    }

    companion object {
        /** Exporters split one Type 3 font into many 256-glyph subsets; treat siblings as one font. */
        fun fontKey(f: PDFont): Any =
            if (f is PDType3Font) (f.fontDescriptor?.fontName ?: f.cosObject) else f

        fun userSize(trm: Matrix): Float = hypot(trm.shearX, trm.scaleY)

        fun sameMatrix(a: Matrix, b: Matrix): Boolean =
            abs(a.scaleX - b.scaleX) < 1e-3f && abs(a.scaleY - b.scaleY) < 1e-3f &&
                abs(a.shearX - b.shearX) < 1e-3f && abs(a.shearY - b.shearY) < 1e-3f &&
                abs(a.translateX - b.translateX) < 0.05f && abs(a.translateY - b.translateY) < 0.05f

        fun gapBetween(p: GlyphRec, g: GlyphRec): Float {
            val ax = p.trm.scaleX; val ay = p.trm.shearY
            val len = hypot(ax, ay).takeIf { it > 0f } ?: return 0f
            val ex = p.trm.translateX + ax * p.w0
            val ey = p.trm.translateY + ay * p.w0
            return ((g.trm.translateX - ex) * ax + (g.trm.translateY - ey) * ay) / len
        }

        /** Axis-aligned user-space box of a glyph from its text rendering matrix. */
        fun boxOf(trm: Matrix, w0: Float, asc: Float, desc: Float): FloatArray {
            val xs = floatArrayOf(0f, w0, w0, 0f)
            val ys = floatArrayOf(desc, desc, asc, asc)
            var l = Float.MAX_VALUE; var b = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var t = -Float.MAX_VALUE
            for (i in 0..3) {
                val x = trm.scaleX * xs[i] + trm.shearX * ys[i] + trm.translateX
                val y = trm.shearY * xs[i] + trm.scaleY * ys[i] + trm.translateY
                l = min(l, x); r = max(r, x); b = min(b, y); t = max(t, y)
            }
            return floatArrayOf(l, b, r, t)
        }

        /** Split raw string bytes into per-glyph code byte sequences using the font's own CMap. */
        fun decodeCodes(font: PDFont, bytes: ByteArray): List<ByteArray> {
            val out = ArrayList<ByteArray>()
            val input = ByteArrayInputStream(bytes)
            var pos = 0
            while (input.available() > 0) {
                val before = input.available()
                try { font.readCode(input) } catch (_: Exception) { break }
                val used = before - input.available()
                if (used <= 0) break
                out += bytes.copyOfRange(pos, pos + used)
                pos += used
            }
            return out
        }
    }
}

internal object NullWriter : Writer() {
    override fun write(cbuf: CharArray, off: Int, len: Int) {}
    override fun flush() {}
    override fun close() {}
}

/** Maps PDF user space ⇄ normalised display space, honouring CropBox and /Rotate. */
internal class PageGeometry(page: PDPage) {
    private val box = page.cropBox
    val rotation = ((page.rotation % 360) + 360) % 360
    private val w = box.width
    private val h = box.height
    val displayWidth = if (rotation % 180 == 0) w else h
    val displayHeight = if (rotation % 180 == 0) h else w

    /** User point → normalised display point. */
    fun toDisplay(x: Float, y: Float): Pair<Float, Float> {
        val dx = x - box.lowerLeftX
        val dy = box.upperRightY - y
        val (rx, ry) = when (rotation) {
            90 -> (h - dy) to dx
            180 -> (w - dx) to (h - dy)
            270 -> dy to (w - dx)
            else -> dx to dy
        }
        return (rx / displayWidth) to (ry / displayHeight)
    }

    /** Normalised display point → user point. */
    fun toUser(nx: Float, ny: Float): Pair<Float, Float> {
        val rx = nx * displayWidth
        val ry = ny * displayHeight
        val (dx, dy) = when (rotation) {
            90 -> ry to (h - rx)
            180 -> (w - rx) to (h - ry)
            270 -> (w - ry) to rx
            else -> rx to ry
        }
        return (dx + box.lowerLeftX) to (box.upperRightY - dy)
    }

    fun userRectToDisplay(l: Float, b: Float, r: Float, t: Float): NRect {
        val pts = listOf(toDisplay(l, b), toDisplay(r, b), toDisplay(r, t), toDisplay(l, t))
        return NRect(pts.minOf { it.first }, pts.minOf { it.second }, pts.maxOf { it.first }, pts.maxOf { it.second })
    }

    fun unitSquareBounds(ctm: Matrix): NRect {
        val pts = listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f).map { (u, v) ->
            toDisplay(ctm.scaleX * u + ctm.shearX * v + ctm.translateX, ctm.shearY * u + ctm.scaleY * v + ctm.translateY)
        }
        return NRect(pts.minOf { it.first }, pts.minOf { it.second }, pts.maxOf { it.first }, pts.maxOf { it.second })
    }

    /** Display position (absolute points) of an image-unit-square point. */
    fun unitPointDisplayAbs(ctm: Matrix, u: Float, v: Float): Pair<Float, Float> {
        val (nx, ny) = toDisplay(ctm.scaleX * u + ctm.shearX * v + ctm.translateX, ctm.shearY * u + ctm.scaleY * v + ctm.translateY)
        return (nx * displayWidth) to (ny * displayHeight)
    }
}
