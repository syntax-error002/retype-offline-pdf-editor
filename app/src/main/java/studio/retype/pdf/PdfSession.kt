package studio.retype.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix as AMatrix
import android.graphics.Paint
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.PDType3Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDPushButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTerminalField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * One open document. Every edit is applied to the in-memory PDF, written as a new immutable
 * snapshot (v0 = untouched original), and reloaded — so undo/redo and "compare with original"
 * are exact, and the original bytes are never touched.
 *
 * Not thread-safe: callers serialise access (EditorViewModel uses a single-thread dispatcher).
 */
class PdfSession private constructor(val workDir: File) : Closeable {

    private lateinit var doc: PDDocument
    private var current = 0
    private var max = 0
    private val labels = ArrayList<String>()   // labels[i] describes v(i+1)
    private val analyses = HashMap<Int, PageAnalysis>()
    private val observed = HashMap<Any, HashMap<String, ByteArray>>()
    private val encoders = HashMap<Any, FontEncoder>()

    val version get() = current
    val canUndo get() = current > 0
    val canRedo get() = current < max
    val pageCount get() = doc.numberOfPages
    val history: List<String> get() = labels.take(current)
    val currentFile: File get() = file(current)
    val originalFile: File get() = file(0)

    fun file(v: Int) = File(workDir, "v$v.pdf")

    // ───────────────────────── lifecycle ─────────────────────────

    companion object {
        /** Opens (or resumes) a workspace. [source] is only read when no workspace exists yet. */
        fun open(workDir: File, password: String? = null, source: () -> InputStream?): PdfSession {
            workDir.mkdirs()
            val s = PdfSession(workDir)
            val meta = File(workDir, "meta.json")
            if (!s.file(0).exists()) {
                val input = source() ?: throw PdfEditException("Couldn't read this file.")
                input.use { inp -> s.file(0).outputStream().use { inp.copyTo(it) } }
                meta.delete()
            }
            if (meta.exists()) runCatching {
                val j = JSONObject(meta.readText())
                s.current = j.getInt("current")
                s.max = j.getInt("max")
                val arr = j.getJSONArray("labels")
                for (i in 0 until arr.length()) s.labels += arr.getString(i)
                if (!s.file(s.current).exists()) { s.current = 0; s.max = 0; s.labels.clear() }
            }
            if (password != null) s.unlockOriginal(password)
            s.load()
            return s
        }

        /** Merges several PDFs (in order) into [out]. */
        /** Invisible (render mode 3) Helvetica text, each line stretched to its recognised box. */
        internal fun ocrTokens(geo: PageGeometry, font: COSName, lines: List<OcrLine>): List<Any> {
            fun op(n: String) = Operator.getOperator(n)
            fun num(v: Float): COSBase = COSFloat(if (abs(v) < 1e-6f) 0f else v)
            val t = ArrayList<Any>()
            t.add(op("q")); t.add(op("BT")); t.add(COSInteger.get(3)); t.add(op("Tr"))
            val theta = Math.toRadians(geo.rotation.toDouble())
            val cs = cos(theta).toFloat(); val sn = sin(theta).toFloat()
            val helv = PDType1Font.HELVETICA
            for (l in lines) {
                val text = l.text.filter { ch -> runCatching { helv.encode(ch.toString()) }.isSuccess }.trim()
                if (text.isEmpty()) continue
                val hPt = l.bounds.height * geo.displayHeight
                val wPt = l.bounds.width * geo.displayWidth
                if (hPt < 1f || wPt < 1f) continue
                val size = hPt * .8f
                val natural = helv.getStringWidth(text) / 1000f * size
                val tz = if (natural > 0f) (wPt / natural * 100f).coerceIn(10f, 500f) else 100f
                val (ux, uy) = geo.toUser(l.bounds.left, l.bounds.bottom - l.bounds.height * .2f)
                t.add(font); t.add(num(size)); t.add(op("Tf"))
                t.add(num(tz)); t.add(op("Tz"))
                t.add(num(cs)); t.add(num(sn)); t.add(num(-sn)); t.add(num(cs)); t.add(num(ux)); t.add(num(uy)); t.add(op("Tm"))
                t.add(COSString(helv.encode(text))); t.add(op("Tj"))
            }
            t.add(op("ET")); t.add(op("Q"))
            return t
        }

        fun combine(sources: List<Pair<String, () -> InputStream?>>, out: File) {
            val opened = ArrayList<PDDocument>()
            try {
                PDDocument().use { target ->
                    for ((name, open) in sources) {
                        val bytes = open()?.use { it.readBytes() } ?: throw PdfEditException("Couldn't read “$name”.")
                        val d = try { PDDocument.load(bytes) } catch (e: InvalidPasswordException) {
                            throw PdfEditException("“$name” is password-protected.")
                        } catch (e: Exception) { throw PdfEditException("“$name” isn't a valid PDF.") }
                        opened.add(d)
                        if (d.isEncrypted) d.isAllSecurityToBeRemoved = true
                        for (p in d.pages) detachAnnotations(target.importPage(p))
                    }
                    target.save(out)
                }
            } finally { opened.forEach { runCatching { it.close() } } }
        }

        /** One page per picture, A4-wide, at each picture's own aspect ratio. */
        fun imagesToPdf(images: List<() -> Bitmap?>, out: File, ocr: ((Bitmap) -> List<OcrLine>)? = null) {
            PDDocument().use { d ->
                val helv = COSName.getPDFName("Hv")
                for (load in images) {
                    val src = load() ?: continue
                    val flat = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                    Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(src, 0f, 0f, null) }
                    flat.setHasAlpha(false)
                    src.recycle()
                    val w = 595f; val h = w * flat.height / flat.width
                    val page = PDPage(PDRectangle(w, h))
                    d.addPage(page)
                    val img = JPEGFactory.createFromImage(d, flat, .86f)
                    val lines = ocr?.let { runCatching { it(flat) }.getOrNull() }.orEmpty()
                    flat.recycle()
                    PDPageContentStream(d, page).use { it.drawImage(img, 0f, 0f, w, h) }
                    if (lines.isNotEmpty()) {
                        if (page.resources == null) page.resources = PDResources()
                        page.resources.put(helv, PDType1Font.HELVETICA)
                        val tokens = ocrTokens(PageGeometry(page), helv, lines)
                        val existing = page.contents.readBytes()
                        val bos = ByteArrayOutputStream(); bos.write(existing); bos.write('\n'.code)
                        ContentStreamWriter(bos).writeTokens(tokens)
                        val stream = PDStream(d, java.io.ByteArrayInputStream(bos.toByteArray()), COSName.FLATE_DECODE)
                        page.setContents(stream)
                    }
                }
                if (d.numberOfPages == 0) throw PdfEditException("None of those images could be read.")
                d.save(out)
            }
        }
    }

    private fun load() {
        if (this::doc.isInitialized) { FontMatcher.forget(doc); doc.close() }
        doc = try {
            PDDocument.load(file(current), MemoryUsageSetting.setupMainMemoryOnly())
        } catch (e: InvalidPasswordException) {
            throw PasswordRequiredException("This PDF is password-protected.")
        } catch (e: Exception) {
            throw PdfEditException("This file doesn't look like a valid PDF.")
        }
        if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
        analyses.clear(); observed.clear(); encoders.clear(); families = null
    }

    private fun saveMeta() {
        val j = JSONObject().put("current", current).put("max", max).put("labels", JSONArray(labels))
        File(workDir, "meta.json").writeText(j.toString())
    }

    private fun commit(label: String) {
        val next = current + 1
        for (v in next..max) file(v).delete()
        while (labels.size > current) labels.removeAt(labels.size - 1)
        doc.save(file(next))
        labels += label
        current = next; max = next
        saveMeta()
        load()
    }

    fun undo() { if (canUndo) { current--; saveMeta(); load() } }
    fun redo() { if (canRedo) { current++; saveMeta(); load() } }

    /** Throw away every edit and return to the original file. */
    fun revertAll() { current = 0; saveMeta(); load() }

    fun exportTo(out: OutputStream) = currentFile.inputStream().use { it.copyTo(out) }

    override fun close() { if (this::doc.isInitialized) { FontMatcher.forget(doc); doc.close() } }

    // ───────────────────────── analysis ─────────────────────────

    fun page(pageIndex: Int): PageModel = analysis(pageIndex).model

    private fun analysis(pageIndex: Int): PageAnalysis = analyses.getOrPut(pageIndex) {
        val a = PageAnalyzer(doc).analyze(pageIndex)
        for (r in a.runs) for (g in r.glyphs) {
            val u = g.unicode ?: continue
            observed.getOrPut(g.font.cosObject) { HashMap() }.putIfAbsent(u, g.codeBytes)
        }
        a
    }

    private class FPiece(val font: PDFont, val piece: Piece, val space: Boolean)

    /** Encodes [text] letter by letter with the first font in [fonts] that really has each glyph. */
    private fun encodeFamily(fonts: List<PDFont>, text: String, wordGapEm: Float? = null): Pair<List<FPiece>, String> {
        val out = ArrayList<FPiece>()
        val missing = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ch = String(Character.toChars(cp))
            i += Character.charCount(cp)
            val space = ch.isBlank()
            var done = false
            for (f in fonts) {
                val e = encoderFor(f).encode(ch)
                if (e.missing.isEmpty() && e.pieces.isNotEmpty()) {
                    e.pieces.forEach { p -> out += FPiece(f, if (p is Piece.Gap && wordGapEm != null) Piece.Gap(wordGapEm) else p, space) }
                    done = true; break
                }
            }
            if (!done) {
                if (space) out += FPiece(fonts.first(), Piece.Gap(wordGapEm ?: encoderFor(fonts.first()).spaceEm()), true)
                else if (!missing.contains(ch)) missing.append(ch)
            }
        }
        return out to missing.toString()
    }

    /**
     * How wide a word space is on this line, in em of the line's font size: read from real space glyphs,
     * or from the gaps between words when the PDF positions words without drawing a space (Word, Docs).
     */
    private fun wordGapEm(run: RunRec, ax: Float, ay: Float, axisLen: Float, tmScale: Float): Float? {
        val gs = run.glyphs
        val first = gs.firstOrNull() ?: return null
        val unit = first.tfs * (first.th.takeIf { it > 0f } ?: 1f)
        if (unit == 0f || axisLen <= 0f || tmScale <= 0f) return null
        val gaps = ArrayList<Float>()
        for (i in 0 until gs.size - 1) {
            val g = gs[i]; val n = gs[i + 1]
            val isSpace = g.unicode == " "
            val adv = (g.w0 * g.tfs + g.tc) * g.th          // advance without word spacing
            val actual = ((n.trm.translateX - g.trm.translateX) * ax + (n.trm.translateY - g.trm.translateY) * ay) / axisLen / tmScale
            if (isSpace) {
                if (actual > 0f) gaps += actual / unit                      // whole space glyph advance incl. Tw / kerning
            } else {
                val extra = actual - adv
                if (extra > .15f * unit) gaps += extra / unit                // a word gap made by positioning
            }
        }
        if (gaps.isEmpty()) return null
        gaps.sort()
        return gaps[gaps.size / 2].coerceIn(.1f, 1.2f)                      // median: ignores one odd tab or justify stretch
    }

    private var families: Map<String, List<PDFont>>? = null

    /** Other subsets of the same font in this file (exporters often embed one subset per page or per 256 glyphs). */
    private fun siblingsOf(font: PDFont): List<PDFont> {
        val key = familyKey(font) ?: return emptyList()
        val all = families ?: HashMap<String, MutableList<PDFont>>().also { map ->
            val seen = HashSet<Any>()
            for (pg in doc.pages) {
                val res = pg.resources ?: continue
                for (n in res.fontNames) {
                    val f = runCatching { res.getFont(n) }.getOrNull() ?: continue
                    if (!seen.add(f.cosObject)) continue
                    familyKey(f)?.let { map.getOrPut(it) { ArrayList() } += f }
                }
            }
            families = map
        }
        return all[key].orEmpty().filter { it.cosObject !== font.cosObject }
    }

    private fun familyKey(f: PDFont): String? {
        val raw = (if (f is PDType3Font) f.fontDescriptor?.fontName else f.name ?: f.fontDescriptor?.fontName) ?: return null
        return raw.substringAfter('+') + "|" + f.javaClass.simpleName
    }

    private fun encoderFor(font: PDFont): FontEncoder =
        encoders.getOrPut(font.cosObject) { FontEncoder(font, observed[font.cosObject] ?: emptyMap()) }

    // ───────────────────────── text ─────────────────────────

    private class TextPlan(val report: FontReport, val insertion: List<Any>, val lastOp: Int, val squeeze: Float = 1f, val fakeBold: Boolean = false)

    private fun runOf(pageIndex: Int, runId: Int): Pair<RunRec, TextRun> {
        val a = analysis(pageIndex)
        val run = a.runs.getOrNull(runId) ?: throw PdfEditException("That text moved. Try again.")
        val model = a.model.runs.getOrNull(runId) ?: throw PdfEditException("That text moved. Try again.")
        if (!model.editable || run.glyphs.any { it.opIndex < 0 }) throw PdfEditException(model.lockedReason ?: "This text can't be edited yet.")
        return run to model
    }

    /** What would happen if [runId] were replaced by [newText] — without changing anything. */
    fun previewReplace(pageIndex: Int, runId: Int, newText: String, fitWidth: Boolean, ov: TextOverrides = TextOverrides()): FontReport {
        val (run, model) = runOf(pageIndex, runId)
        if (canWrap(newText, model, fitWidth, ov)) planWrap(pageIndex, runId, newText, ov.color)?.let { return it.report }
        return checked(pageIndex, run, model, newText, planText(doc.getPage(pageIndex), run, model, newText, fitWidth, ov)).report
    }

    /**
     * Strict-format check: everything about this edit that a reviewer could see differs from how the
     * document was set — another font, invented characters, faked bold, squeezed letters, a line that
     * now crosses the margin, or a justified line that no longer meets the right edge.
     */
    private fun checked(pageIndex: Int, run: RunRec, model: TextRun, newText: String, plan: TextPlan): TextPlan {
        if (newText == model.text) return plan   // move / restyle only: the user chose that look
        val r = plan.report
        val issues = ArrayList<FormatIssue>()
        if (!r.usesOriginalFont) issues += FormatIssue(FormatIssue.Kind.FontChanged, "Font changes: ${model.fontName} → ${r.fontLabel}")
        if (r.missingChars.isNotBlank()) issues += FormatIssue(FormatIssue.Kind.MissingGlyphs, "Can't draw: ${r.missingChars}")
        if (plan.fakeBold) issues += FormatIssue(FormatIssue.Kind.FakeBold, "Bold is imitated by outlining the letters")
        if (plan.squeeze < .995f) issues += FormatIssue(FormatIssue.Kind.Squeezed, "Letters squeezed to ${(plan.squeeze * 100).roundToInt()}% width")

        val runs = analysis(pageIndex).model.runs.filter { !it.ocr && it.id != model.id }
        val geo = PageGeometry(doc.getPage(pageIndex))
        val tol = 1.5f / geo.displayWidth
        val newRight = model.bounds.left + model.bounds.width * r.widthRatio
        val margin = (runs.map { it.bounds.right } + model.bounds.right).max()
        val sameSize = runs.filter { kotlin.math.abs(it.fontSizePt - model.fontSizePt) < .6f }
        val justified = model.text.length > 20 &&
            sameSize.count { kotlin.math.abs(it.bounds.right - model.bounds.right) < tol && it.text.length > 20 } >= 2
        when {
            newRight > margin + tol -> issues += FormatIssue(FormatIssue.Kind.PastMargin,
                "Runs ${((newRight - margin) * geo.displayWidth).roundToInt()} pt past the right margin")
            justified && kotlin.math.abs(r.widthRatio - 1f) > .004f -> issues += FormatIssue(FormatIssue.Kind.BreaksJustify,
                if (r.widthRatio < 1f) "Justified line now stops short of the right edge" else "Justified line now overshoots the right edge")
            r.widthRatio > 1.03f -> issues += FormatIssue(FormatIssue.Kind.Longer,
                "Line is ${((r.widthRatio - 1f) * 100).roundToInt()}% longer — check it doesn't touch the next column", blocking = false)
        }
        return TextPlan(r.copy(issues = issues), plan.insertion, plan.lastOp, plan.squeeze, plan.fakeBold)
    }

    fun replaceText(pageIndex: Int, runId: Int, newText: String, fitWidth: Boolean, ov: TextOverrides = TextOverrides(), strict: Boolean = false): FontReport {
        val page = doc.getPage(pageIndex)
        val (run, model) = runOf(pageIndex, runId)
        if (newText == model.text && ov.isIdentity) throw PdfEditException("Nothing changed.")
        if (canWrap(newText, model, fitWidth, ov)) planWrap(pageIndex, runId, newText, ov.color)?.let { wrap ->
            if (strict && wrap.report.breaksFormat) throw FormatException(wrap.report.issues.filter { it.blocking })
            rewritePage(page, wrap.removed, wrap.inserts)
            commit("“${model.text.take(18)}” → “${newText.take(18)}” · wrapped")
            return wrap.report
        }
        val plan = if (newText.isBlank()) null else checked(pageIndex, run, model, newText, planText(page, run, model, newText, fitWidth, ov))
        if (strict && plan != null && plan.report.breaksFormat) throw FormatException(plan.report.issues.filter { it.blocking })
        if (plan != null && plan.report.missingChars.isNotEmpty() &&
            plan.report.missingChars.length >= newText.filterNot { it.isWhitespace() }.toSet().size) {
            throw PdfEditException("None of these characters exist in any available font.")
        }
        rewritePage(page, run.glyphs, listOfNotNull(plan?.let { it.lastOp to it.insertion }))
        val old = model.text
        commit(
            when {
                newText.isBlank() -> "Deleted “${old.take(24)}”"
                newText == old && (ov.moveX != 0f || ov.moveY != 0f) && ov.color == null && ov.sizeScale == 1f -> "Moved “${old.take(24)}”"
                newText == old -> "Restyled “${old.take(24)}”"
                else -> "“${old.take(18)}” → “${newText.take(18)}”"
            }
        )
        return plan?.report ?: FontReport(true, "", 100, "", 0f)
    }

    // ───────────────────────── paragraphs ─────────────────────────

    /**
     * The lines of the paragraph containing [runId], top to bottom: same font and size, one column,
     * evenly spaced, and nothing else sharing those baselines (a bold word inside a line stops it).
     */
    fun paragraphOf(pageIndex: Int, runId: Int): List<TextRun> {
        val all = analysis(pageIndex).model.runs.filter { !it.ocr }
        val t = all.firstOrNull { it.id == runId } ?: return emptyList()
        if (!t.editable) return listOf(t)
        val geo = PageGeometry(doc.getPage(pageIndex))
        val tolX = 2.5f * t.fontSizePt / geo.displayWidth
        fun alone(r: TextRun) = all.none { o ->
            o.id != r.id && o.bounds.centerY > r.bounds.top && o.bounds.centerY < r.bounds.bottom &&
                o.bounds.right > r.bounds.left - tolX * 4 && o.bounds.left < r.bounds.right + tolX * 4
        }
        if (!alone(t)) return listOf(t)
        val col = all.filter {
            it.editable && it.fontName == t.fontName && abs(it.fontSizePt - t.fontSizePt) < .3f &&
                abs(it.bounds.left - t.bounds.left) < tolX
        }.sortedBy { it.bounds.top }
        val i = col.indexOfFirst { it.id == t.id }
        val h = t.bounds.height
        val gaps = listOfNotNull(col.getOrNull(i - 1)?.let { t.bounds.top - it.bounds.top }, col.getOrNull(i + 1)?.let { it.bounds.top - t.bounds.top })
            .filter { it > h * .8f && it < h * 2.4f }
        val gap = gaps.minOrNull() ?: return listOf(t)
        fun fits(a: TextRun, b: TextRun) = abs((b.bounds.top - a.bounds.top) - gap) < gap * .18f && alone(b)
        val out = ArrayDeque<TextRun>().apply { add(t) }
        var k = i
        while (k - 1 >= 0 && fits(col[k - 1], col[k])) { out.addFirst(col[k - 1]); k-- }
        k = i
        while (k + 1 < col.size && fits(col[k], col[k + 1])) { out.addLast(col[k + 1]); k++ }
        return out.toList()
    }

    private class ReflowPlan(val report: FontReport, val removed: List<GlyphRec>, val inserts: List<Pair<Int, List<Any>>>, val lines: Int)

    fun previewReflow(pageIndex: Int, runIds: List<Int>, newText: String): FontReport =
        planBlock(pageIndex, runIds, runIds, newText, null).report

    /** Rewrites a whole paragraph: wraps [newText] to the original measure, baselines and justification. */
    fun reflowParagraph(pageIndex: Int, runIds: List<Int>, newText: String, strict: Boolean = false): FontReport {
        val plan = planBlock(pageIndex, runIds, runIds, newText, null)
        if (strict && plan.report.breaksFormat) throw FormatException(plan.report.issues.filter { it.blocking })
        rewritePage(doc.getPage(pageIndex), plan.removed, plan.inserts)
        commit("Reflowed paragraph “${newText.take(20)}”")
        return plan.report
    }

    // ───────────────────────── area (box / lasso) ─────────────────────────

    /** Preview of replacing every line in a dragged area with [newText], wrapped to the area's width. */
    fun previewArea(pageIndex: Int, runIds: List<Int>, newText: String): FontReport =
        if (newText.isBlank()) FontReport(true, "", 100, "", 0f) else planArea(pageIndex, runIds, newText).report

    /** Replaces all text in the area with [newText] in the area's own font, width and line spacing. Blank clears it. */
    fun replaceArea(pageIndex: Int, runIds: List<Int>, newText: String, strict: Boolean = false): FontReport {
        if (runIds.isEmpty()) throw PdfEditException("No editable text in that area.")
        val page = doc.getPage(pageIndex)
        if (newText.isBlank()) {
            rewritePage(page, runIds.flatMap { runOf(pageIndex, it).first.glyphs }, emptyList())
            commit("Cleared ${runIds.size} line${if (runIds.size == 1) "" else "s"}")
            return FontReport(true, "", 100, "", 0f)
        }
        val plan = planArea(pageIndex, runIds, newText)
        if (strict && plan.report.breaksFormat) throw FormatException(plan.report.issues.filter { it.blocking })
        rewritePage(page, plan.removed, plan.inserts)
        commit("Replaced area with “${newText.take(20)}”")
        return plan.report
    }

    /** All text of an area as the user would read it: lines top to bottom, runs left to right. */
    fun areaText(pageIndex: Int, runIds: List<Int>): String = blockText(analysis(pageIndex).model.runs.filter { it.id in runIds })

    /** Reading-order text of one page (null = whole document), for read-aloud and plain-text export. */
    fun plainText(pageIndex: Int? = null): String = com.tom_roush.pdfbox.text.PDFTextStripper().run {
        sortByPosition = true
        if (pageIndex != null) { startPage = pageIndex + 1; endPage = pageIndex + 1 }
        getText(doc)
    }

    private fun planArea(pageIndex: Int, runIds: List<Int>, newText: String): ReflowPlan {
        val models = runIds.map { runOf(pageIndex, it).second }
        val leaders = linesOf(models).map { l -> l.first().id }
        return planBlock(pageIndex, leaders, runIds, newText, models.maxOf { it.bounds.right })
    }

    // ───────────────────────── wrap a line that got too long ─────────────────────────

    private fun canWrap(newText: String, model: TextRun, fitWidth: Boolean, ov: TextOverrides) =
        !fitWidth && newText.isNotBlank() && newText != model.text &&
            ov.moveX == 0f && ov.moveY == 0f && ov.sizeScale == 1f && ov.justifyWidth == null

    /**
     * The edited line no longer fits its measure: carry the overflow onto the next lines at exactly the
     * same width (re-wrapping the rest of its paragraph), and push whatever sits below down to make room.
     * Null when the new text still fits on its own line.
     */
    private fun planWrap(pageIndex: Int, runId: Int, newText: String, color: Int?): ReflowPlan? {
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val (run, m) = runOf(pageIndex, runId)
        val para = paragraphOf(pageIndex, runId).ifEmpty { listOf(m) }
        val measure = para.maxOf { it.bounds.right }
        val measureW = measure - para.minOf { it.bounds.left }
        // Prose: 3+ lines whose ends (bar the last) reach the measure. Its remaining lines re-flow; a list or a
        // lone line keeps its other lines as they are and only the edited line wraps.
        val prose = para.size >= 3 && para.dropLast(1).count { it.bounds.right >= measure - measureW * .12f } >= (para.size - 1) * .7f
        val tol = 1.5f / geo.displayWidth
        val justified = prose && para.dropLast(1).all { abs(it.bounds.right - measure) < tol * 2 }
        val right = if (prose) measure else columnRight(pageIndex, m)
        val slack = if (justified) tol else maxOf(tol, .5f * m.fontSizePt / geo.displayWidth)
        val w = planText(page, run, m, newText, false, TextOverrides()).report.widthRatio * m.bounds.width
        if (m.bounds.left + w <= right + slack) return null
        val i = para.indexOfFirst { it.id == runId }.coerceAtLeast(0)
        val gap = if (para.size >= 2) (para.last().bounds.top - para.first().bounds.top) / (para.size - 1) else null
        if (!prose) {
            // List item ("1.", "a)", "•", "–"): continuation lines hang under the first word, not the marker.
            val marker = Regex("^\\s*(\\(?[0-9]{1,3}[.)]|\\(?[a-zA-Z][.)]|[•\\-–*·])\\s+").find(newText)?.value
            val hang = marker?.let { m.bounds.left + planText(page, run, m, it.trimEnd() + " ", false, TextOverrides()).report.widthRatio * m.bounds.width }
            return planBlock(pageIndex, listOf(runId), listOf(runId), newText, right, color, gap, justifiedOverride = false, bodyLeftOverride = hang)
        }
        val tail = para.drop(i)
        val text = tail.drop(1).fold(newText) { acc, l -> joinLine(acc, l.text) }
        return planBlock(pageIndex, tail.map { it.id }, tail.map { it.id }, text, right, color, gap, justified)
    }

    private fun joinLine(acc: String, next: String): String = when {
        acc.isEmpty() -> next
        acc.endsWith("-") && acc.length > 1 && acc[acc.length - 2].isLetter() && next.firstOrNull()?.isLowerCase() == true -> acc.dropLast(1) + next
        else -> "$acc $next"
    }

    /** How far right a single line may run: its column's right margin, stopping before anything beside it. */
    private fun columnRight(pageIndex: Int, m: TextRun): Float {
        val runs = analysis(pageIndex).model.runs.filter { !it.ocr && it.id != m.id }
        val tolX = 2f * m.fontSizePt / PageGeometry(doc.getPage(pageIndex)).displayWidth
        val margin = (runs.filter { it.bounds.left <= m.bounds.left + tolX }.map { it.bounds.right } + m.bounds.right).max()
        val beside = runs.filter {
            it.bounds.left >= m.bounds.right - tolX && it.bounds.centerY > m.bounds.top && it.bounds.centerY < m.bounds.bottom
        }.minOfOrNull { it.bounds.left - tolX * 1.5f }
        return minOf(margin, beside ?: margin).coerceAtLeast(m.bounds.right)
    }

    /**
     * The core of paragraph, wrap and area edits. [leaderIds] are the first run of each existing line
     * (their font, size and baseline are reused line for line); [removeIds] are all runs that go away.
     * New lines past the old ones continue at the same line spacing; text below is pushed down when
     * it's in the way, as long as the page has room.
     */
    private fun planBlock(
        pageIndex: Int, leaderIds: List<Int>, removeIds: List<Int>, newText: String,
        rightOverride: Float?, color: Int? = null, gapOverride: Float? = null, justifiedOverride: Boolean? = null,
        bodyLeftOverride: Float? = null,
    ): ReflowPlan {
        if (leaderIds.isEmpty()) throw PdfEditException("That paragraph moved. Try again.")
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val lines = leaderIds.map { runOf(pageIndex, it) }
        val gone = removeIds.map { runOf(pageIndex, it) }
        val models = lines.map { it.second }
        val goneModels = gone.map { it.second }
        val n = lines.size
        val tol = 1.5f / geo.displayWidth
        val bodyLeft = bodyLeftOverride ?: models.drop(1).minOfOrNull { it.bounds.left } ?: models[0].bounds.left
        val right = rightOverride ?: goneModels.maxOf { it.bounds.right }
        fun lineRight(m: TextRun) = goneModels.filter { it.bounds.centerY > m.bounds.top && it.bounds.centerY < m.bounds.bottom }
            .maxOfOrNull { it.bounds.right } ?: m.bounds.right
        // Justified needs at least two lines meeting the right edge; one long line proves nothing.
        val justified = justifiedOverride ?: (n >= 3 && models.dropLast(1).all { abs(lineRight(it) - right) < tol * 2 && it.text.length > 12 })
        val gap = gapOverride ?: if (n >= 2) (models.last().bounds.top - models.first().bounds.top) / (n - 1) else {
            val m = models[0]; val h = m.bounds.height
            analysis(pageIndex).model.runs.filter {
                it.id != m.id && abs(it.fontSizePt - m.fontSizePt) < .6f && it.bounds.top > m.bounds.top + h * .8f && it.bounds.top < m.bounds.top + h * 2.4f &&
                    it.bounds.right > m.bounds.left && it.bounds.left < right
            }.minOfOrNull { it.bounds.top - m.bounds.top } ?: h * 1.25f
        }
        fun leftOf(j: Int) = if (j < n) models[j].bounds.left else bodyLeft
        fun template(j: Int) = lines[minOf(j, n - 1)]
        fun width(j: Int, text: String): Float {
            val (run, m) = template(j)
            return planText(page, run, m, text, false, TextOverrides()).report.widthRatio * m.bounds.width
        }

        // Greedy wrap with the real glyph widths of the block's own font; a typed line break starts a new line.
        val out = ArrayList<String>()
        val paraEnds = HashSet<Int>()
        for (para in newText.trim().split('\n')) {
            val words = para.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var cur = ""
            for (w in words) {
                val cand = if (cur.isEmpty()) w else "$cur $w"
                if (cur.isEmpty() || width(out.size, cand) <= right - leftOf(out.size) + tol) cur = cand
                else { out += cur; cur = w }
            }
            out += cur
            paraEnds += out.lastIndex
        }
        if (out.isEmpty()) throw PdfEditException("Type the new text first.")

        val issues = LinkedHashMap<FormatIssue.Kind, FormatIssue>()
        val removed = ArrayList<GlyphRec>(gone.flatMap { it.first.glyphs })
        val inserts = ArrayList<Pair<Int, List<Any>>>()
        val missing = LinkedHashSet<Char>()
        var allOriginal = true
        out.forEachIndexed { j, text ->
            val (run, m) = template(j)
            val dy = if (j >= n) (j - (n - 1)) * gap else 0f
            val dx = if (j >= n) bodyLeft - m.bounds.left else 0f
            val justify = if (justified && j !in paraEnds) right - leftOf(j) else null
            val plan = checked(pageIndex, run, m, text, planText(page, run, m, text, false, TextOverrides(color = color, moveX = dx, moveY = dy, justifyWidth = justify)))
            if (!plan.report.usesOriginalFont) allOriginal = false
            missing.addAll(plan.report.missingChars.toList())
            plan.report.issues.filter { it.kind !in setOf(FormatIssue.Kind.BreaksJustify, FormatIssue.Kind.Longer, FormatIssue.Kind.PastMargin) }
                .forEach { issues.putIfAbsent(it.kind, it) }
            inserts += plan.lastOp to plan.insertion
        }

        val extra = out.size - n
        if (extra > 0) {
            val lastBottom = goneModels.maxOf { it.bounds.bottom }
            val removedSet = removeIds.toSet()
            val all = analysis(pageIndex).model.runs.filter { !it.ocr && it.id !in removedSet }
            val needBottom = lastBottom + extra * gap
            val bandL = minOf(bodyLeft, goneModels.minOf { it.bounds.left })
            val below = all.filter { it.bounds.top >= lastBottom - .002f }
            val inBand = below.filter { it.bounds.right > bandL && it.bounds.left < right }
            val firstBelow = inBand.minOfOrNull { it.bounds.top }
            val fitsInGap = firstBelow == null || needBottom <= firstBelow - .002f
            val shift = extra * gap
            // Footers (page numbers, running titles) stay put and mark how low the body may go.
            val footers = below.filter { it.bounds.top > .9f && it.text.length < 60 }
            val bodyBelow = below - footers.toSet()
            // Everything below that shares the moving column moves with it (transitively, so rows stay rows),
            // keeping the original spacing between this block and what follows.
            val movers = LinkedHashSet<TextRun>(bodyBelow.filter { it.bounds.right > bandL && it.bounds.left < right })
            var grew = true
            while (grew) {
                grew = false
                for (r in bodyBelow) if (r !in movers && movers.any { o -> r.bounds.right > o.bounds.left && r.bounds.left < o.bounds.right && r.bounds.top >= o.bounds.top - .002f }) {
                    movers += r; grew = true
                }
            }
            val minTop = all.minOfOrNull { it.bounds.top } ?: .05f
            val limit = footers.minOfOrNull { it.bounds.top - gap * .5f }
                ?: maxOf(all.maxOfOrNull { it.bounds.bottom } ?: 0f, 1f - minTop).coerceAtMost(.985f)
            val lowest = movers.maxOfOrNull { it.bounds.bottom } ?: needBottom
            val canPush = movers.isNotEmpty() && lowest + shift <= limit + .002f && movers.all { it.editable }
            val plural = if (extra == 1) "" else "s"
            when {
                canPush -> {
                    for (mv in movers) {
                        val (rec, mm) = runOf(pageIndex, mv.id)
                        val p = planText(page, rec, mm, mm.text, false, TextOverrides(moveY = shift))
                        removed += rec.glyphs
                        inserts += p.lastOp to p.insertion
                    }
                    val pts = (shift * geo.displayHeight).roundToInt()
                    issues[FormatIssue.Kind.Wraps] = FormatIssue(FormatIssue.Kind.Wraps,
                        "Wraps onto $extra more line$plural · ${movers.size} line${if (movers.size == 1) "" else "s"} below move down $pts pt", blocking = false)
                    val pics = analysis(pageIndex).model.images.any { it.bounds.top >= lastBottom && it.bounds.right > bandL && it.bounds.left < right && it.bounds.top < .9f }
                    if (pics) issues[FormatIssue.Kind.LineCount] = FormatIssue(FormatIssue.Kind.LineCount,
                        "A picture below stays where it is — check it isn't covered", blocking = false)
                }
                fitsInGap -> issues[FormatIssue.Kind.Wraps] = FormatIssue(FormatIssue.Kind.Wraps,
                    "Wraps onto $extra more line$plural in the space below", blocking = false)
                movers.any { !it.editable } -> issues[FormatIssue.Kind.Overlaps] = FormatIssue(FormatIssue.Kind.Overlaps,
                    "Needs $extra more line$plural, but the text below can't be moved")
                else -> issues[FormatIssue.Kind.Overlaps] = FormatIssue(FormatIssue.Kind.Overlaps,
                    "Needs $extra more line$plural but the page is full — shorten it a little")
            }
        } else if (extra < 0) issues[FormatIssue.Kind.LineCount] = FormatIssue(FormatIssue.Kind.LineCount,
            "${-extra} line${if (extra == -1) "" else "s"} shorter — a gap stays below it", blocking = false)
        val first = models[0]
        val report = FontReport(allOriginal, if (allOriginal) first.fontName else "fallback font", if (allOriginal) 100 else 80,
            missing.joinToString(""), 1f, issues.values.toList())
        return ReflowPlan(report, removed, inserts, out.size)
    }

    fun deleteText(pageIndex: Int, runId: Int) { replaceText(pageIndex, runId, "", false) }

    fun moveText(pageIndex: Int, runId: Int, dx: Float, dy: Float) {
        val (_, model) = runOf(pageIndex, runId)
        replaceText(pageIndex, runId, model.text, false, TextOverrides(moveX = dx, moveY = dy))
    }

    private fun planText(page: PDPage, run: RunRec, model: TextRun, newText: String, fitWidth: Boolean, ov: TextOverrides): TextPlan {
        val first = run.glyphs.first()
        val last = run.glyphs.last()
        val info = FontNames.describe(first.font.name ?: first.font.fontDescriptor?.fontName ?: "")
        // Runs spanning several font subsets (Type 3 exports) can't reuse their bytes under one font.
        val mixed = first.font is PDType3Font || run.glyphs.any { it.font !== first.font }
        val th = first.th.takeIf { it > 0f } ?: 1f
        val tfs = first.tfs
        val scale = ov.sizeScale.coerceIn(.25f, 4f)

        // geometry of the original line
        val ax = first.trm.scaleX; val ay = first.trm.shearY
        val axisLen = hypot(ax, ay)
        val tmScale = if (tfs * th != 0f) axisLen / abs(tfs * th) else 1f
        val endX = last.trm.translateX + ax * last.w0
        val endY = last.trm.translateY + ay * last.w0
        val origUser = if (axisLen > 0) ((endX - first.trm.translateX) * ax + (endY - first.trm.translateY) * ay) / axisLen else 0f
        val origAdv = if (tmScale > 0) origUser / tmScale else 0f

        val baseName: COSName = first.fontResName ?: COSName.getPDFName("F1")
        var label = info.display
        var match = 100
        var fakeBold = false
        var usesOriginal = true
        var missing = ""
        // A line is written as font segments: [name, TJ array] — several when letters come from sibling subsets.
        val segs = ArrayList<Pair<COSName, COSArray>>()
        var curName: COSName? = null
        var arr = COSArray()
        val buf = ByteArrayOutputStream()
        fun flush() { if (buf.size() > 0) { arr.add(COSString(buf.toByteArray())); buf.reset() } }
        fun switchTo(n: COSName) {
            if (n == curName) return
            flush()
            curName?.let { if (arr.size() > 0) segs += it to arr }
            arr = COSArray(); curName = n
        }
        fun finish() { flush(); curName?.let { if (arr.size() > 0) segs += it to arr } }
        val names = HashMap<Any, COSName>()
        fun nameOf(f: PDFont): COSName =
            if (f === first.font) baseName else names.getOrPut(f.cosObject) { resourcesOf(page).add(f) }
        var newAdv: Float

        if (newText == model.text) {
            // Verbatim: reuse the exact glyph bytes (and fonts) and reproduce every gap and kern, so a
            // moved or recoloured line is pixel-identical to the original.
            run.glyphs.forEachIndexed { i, g ->
                switchTo(g.fontResName ?: baseName)
                if (i > 0) {
                    val p = run.glyphs[i - 1]
                    val pSpace = p.codeBytes.size == 1 && p.codeBytes[0].toInt() == 32
                    val expected = (p.w0 * p.tfs + p.tc + if (pSpace) p.tw else 0f) * p.th
                    val actualUser = if (axisLen > 0) ((g.trm.translateX - p.trm.translateX) * ax + (g.trm.translateY - p.trm.translateY) * ay) / axisLen else 0f
                    val actual = if (tmScale > 0) actualUser / tmScale else expected
                    val diff = actual - expected
                    if (abs(diff) > 1e-3f && tfs * th != 0f) { flush(); arr.add(COSFloat(-diff / (tfs * th) * 1000f)) }
                }
                buf.write(g.codeBytes)
            }
            finish()
            newAdv = origAdv
        } else {
            // 1) the line's own font, 2) sibling subsets of the same font elsewhere in the file,
            // 3) only then the closest font on the phone — for the whole line, so it stays uniform.
            val gapEm = wordGapEm(run, ax, ay, axisLen, tmScale)
            var (pieces, miss) = encodeFamily(listOf(first.font) + siblingsOf(first.font), newText, gapEm)
            if (miss.isNotEmpty()) {
                val cand = FontMatcher.find(info.serif, info.mono, info.bold, info.italic)
                    ?: throw PdfEditException("The original font is missing “$miss” and no fallback font was found.")
                val f = FontMatcher.load(doc, cand)
                val enc = encodeFamily(listOf(f), newText, gapEm)
                pieces = enc.first; miss = enc.second
                names[f.cosObject] = resourcesOf(page).add(f)
                label = cand.label
                match = cand.score
                fakeBold = cand.needsFakeBold
                usesOriginal = false
            }
            missing = miss
            fun adv(fp: FPiece) = when (val p = fp.piece) {
                is Piece.Glyph -> (p.w0 * tfs + first.tc + if (p.isSingleByteSpace) first.tw else 0f) * th
                is Piece.Gap -> p.em * tfs * th
            }
            newAdv = pieces.sumOf { adv(it).toDouble() }.toFloat()
            // Justify: spread the leftover width over the word gaps, exactly like the original typesetter.
            val spaces = pieces.count { it.space }
            val target = ov.justifyWidth?.let { w -> if (model.bounds.width > 0f) origAdv * (w / model.bounds.width) else null }
            val extra = if (target != null && spaces > 0 && target > newAdv) (target - newAdv) / spaces else 0f
            for (fp in pieces) {
                switchTo(nameOf(fp.font))
                when (val p = fp.piece) {
                    is Piece.Glyph -> buf.write(p.bytes)
                    is Piece.Gap -> { flush(); arr.add(COSFloat(-p.em * 1000f)) }
                }
                if (fp.space && extra > 0f && tfs * th != 0f) { flush(); arr.add(COSFloat(-extra / (tfs * th) * 1000f)) }
            }
            if (extra > 0f) newAdv += extra * spaces
            finish()
        }

        val ratio = if (origAdv > 0.01f) newAdv * scale / origAdv else 1f
        var tz = th * 100f
        if (fitWidth && newText != model.text && ratio > 1.002f) tz = max(th * 100f / ratio, th * 100f * 0.72f)

        // move: shift the text matrix so the glyphs land [moveX, moveY] away on the displayed page
        val tm = first.textMatrix
        var tx = tm.translateX; var ty = tm.translateY
        if (ov.moveX != 0f || ov.moveY != 0f) {
            val geo = PageGeometry(page)
            val cx = model.bounds.centerX; val cy = model.bounds.centerY
            val (ux0, uy0) = geo.toUser(cx, cy)
            val (ux1, uy1) = geo.toUser(cx + ov.moveX, cy + ov.moveY)
            val dux = ux1 - ux0; val duy = uy1 - uy0
            val c = first.ctm
            val det = c.scaleX * c.scaleY - c.shearY * c.shearX
            if (abs(det) > 1e-9f) {
                tx += (c.scaleY * dux - c.shearX * duy) / det
                ty += (-c.shearY * dux + c.scaleX * duy) / det
            }
        }

        val col = ov.color ?: first.color
        val r = ((col shr 16) and 0xFF) / 255f
        val g = ((col shr 8) and 0xFF) / 255f
        val b = (col and 0xFF) / 255f
        val mode = if (first.renderMode == 3) 0 else first.renderMode

        val t = ArrayList<Any>()
        t.add(op("q")); t.add(op("BT"))
        t.add(segs.firstOrNull()?.first ?: baseName); t.add(num(tfs * scale)); t.add(op("Tf"))
        t.add(num(first.tc * scale)); t.add(op("Tc"))
        t.add(num(first.tw * scale)); t.add(op("Tw"))
        t.add(num(tz)); t.add(op("Tz"))
        t.add(num(first.rise * scale)); t.add(op("Ts"))
        t.add(num(r)); t.add(num(g)); t.add(num(b)); t.add(op("rg"))
        if (fakeBold) {
            t.add(num(r)); t.add(num(g)); t.add(num(b)); t.add(op("RG"))
            t.add(num(tfs * scale * 0.032f)); t.add(op("w"))
            t.add(COSInteger.get(2)); t.add(op("Tr"))
        } else {
            if (mode == 1 || mode == 2) { t.add(num(r)); t.add(num(g)); t.add(num(b)); t.add(op("RG")) }
            t.add(COSInteger.get(mode.toLong())); t.add(op("Tr"))
        }
        t.add(num(tm.scaleX)); t.add(num(tm.shearY)); t.add(num(tm.shearX)); t.add(num(tm.scaleY))
        t.add(num(tx)); t.add(num(ty)); t.add(op("Tm"))
        segs.forEachIndexed { i, (n, a) ->
            if (i > 0) { t.add(n); t.add(num(tfs * scale)); t.add(op("Tf")) }
            t.add(a); t.add(op("TJ"))
        }
        t.add(op("ET")); t.add(op("Q"))

        val finalRatio = if (tz != th * 100f) ratio * tz / (th * 100f) else ratio
        return TextPlan(FontReport(usesOriginal, label, match, missing, finalRatio), t, run.glyphs.maxOf { it.opIndex },
            squeeze = if (th != 0f) tz / (th * 100f) else 1f, fakeBold = fakeBold)
    }

    /**
     * Removes [removed] glyphs in place (every other glyph keeps its exact position), inserts each
     * insertion right after the text object that contained its line, then appends [append] in a
     * clean graphics state.
     */
    private fun rewritePage(page: PDPage, removed: Collection<GlyphRec>, insertions: List<Pair<Int, List<Any>>>, append: List<Any> = emptyList()) {
        val tokens = parse(page)
        val top = removed.filter { it.opIndex >= 0 }
        val byOp = top.groupBy { it.opIndex }.mapValues { (_, gs) -> gs.associateBy { it.glyphInOp } }
        val fontOf = top.groupBy { it.opIndex }.mapValues { (_, gs) -> gs.first().font }
        val pending = insertions.sortedBy { it.first }.toMutableList()

        val out = ArrayList<Any>(tokens.size + 64)
        val operands = ArrayList<Any>()
        var k = 0
        for (tok in tokens) {
            if (tok is Operator) {
                val rm = byOp[k]
                if (rm != null) out.addAll(rewriteShowOp(tok.name, operands, fontOf.getValue(k), rm))
                else { out.addAll(operands); out.add(tok) }
                operands.clear()
                if (tok.name == "ET") while (pending.isNotEmpty() && pending.first().first <= k) out.addAll(pending.removeAt(0).second)
                k++
            } else operands.add(tok)
        }
        out.addAll(operands)
        pending.forEach { out.addAll(it.second) }
        if (append.isNotEmpty()) {
            val final = if (isClean(out)) out else ArrayList<Any>().apply { add(op("q")); addAll(out); add(op("Q")) }
            final.addAll(append)
            writeContent(page, final)
        } else writeContent(page, out)
    }

    private fun rewriteShowOp(name: String, operands: List<Any>, font: PDFont, removed: Map<Int, GlyphRec>): List<Any> {
        var gi = 0
        val arr = COSArray()
        val buf = ByteArrayOutputStream()
        fun flush() { if (buf.size() > 0) { arr.add(COSString(buf.toByteArray())); buf.reset() } }
        fun handle(s: COSString) {
            for (code in PageAnalyzer.decodeCodes(font, s.bytes)) {
                val rec = removed[gi]
                if (rec != null) {
                    flush()
                    val isSpace = code.size == 1 && code[0].toInt() == 32
                    val extra = if (rec.tfs != 0f) (rec.tc + if (isSpace) rec.tw else 0f) / rec.tfs else 0f
                    arr.add(COSFloat(-1000f * (rec.w0 + extra)))
                } else buf.write(code)
                gi++
            }
        }
        val res = ArrayList<Any>()
        when (name) {
            "Tj" -> (operands.lastOrNull() as? COSString)?.let(::handle)
            "TJ" -> (operands.firstOrNull() as? COSArray)?.forEach { el ->
                when (el) {
                    is COSString -> handle(el)
                    is COSNumber -> { flush(); arr.add(el) }
                    else -> {}
                }
            }
            "'" -> { res.add(op("T*")); (operands.lastOrNull() as? COSString)?.let(::handle) }
            "\"" -> {
                if (operands.size >= 3) {
                    res.add(operands[0]); res.add(op("Tw")); res.add(operands[1]); res.add(op("Tc"))
                }
                res.add(op("T*")); (operands.lastOrNull() as? COSString)?.let(::handle)
            }
            else -> return operands + op(name)
        }
        flush()
        res.add(arr); res.add(op("TJ"))
        return res
    }

    /** Adds brand-new text at a tapped point (top-left of the first line). */
    fun addText(pageIndex: Int, nx: Float, ny: Float, text: String, style: NewTextStyle) {
        if (text.isBlank()) return
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val cand = FontMatcher.find(style.family == FontStyleChoice.Serif, style.family == FontStyleChoice.Mono, style.bold, false)
            ?: throw PdfEditException("No usable font found on this device.")
        val font = FontMatcher.load(doc, cand)
        val name = resourcesOf(page).add(font)
        val enc = FontEncoder(font, emptyMap())
        val (asc, _) = FontNames.ascentDescent(font)
        val size = style.sizePt
        val theta = Math.toRadians(geo.rotation.toDouble())
        val cs = cos(theta).toFloat(); val sn = sin(theta).toFloat()
        val (ux, uy) = geo.toUser(nx, ny)
        val upX = -sn; val upY = cs
        val c = style.color
        val r = ((c shr 16) and 0xFF) / 255f; val g = ((c shr 8) and 0xFF) / 255f; val b = (c and 0xFF) / 255f

        val t = ArrayList<Any>()
        t.add(op("q")); t.add(op("BT"))
        t.add(name); t.add(num(size)); t.add(op("Tf"))
        t.add(num(r)); t.add(num(g)); t.add(num(b)); t.add(op("rg"))
        if (cand.needsFakeBold) {
            t.add(num(r)); t.add(num(g)); t.add(num(b)); t.add(op("RG"))
            t.add(num(size * 0.032f)); t.add(op("w")); t.add(COSInteger.get(2)); t.add(op("Tr"))
        }
        text.lines().forEachIndexed { i, line ->
            val down = asc * size + i * size * 1.28f
            val x = ux - upX * down; val y = uy - upY * down
            t.add(num(cs)); t.add(num(sn)); t.add(num(-sn)); t.add(num(cs)); t.add(num(x)); t.add(num(y)); t.add(op("Tm"))
            val arr = COSArray()
            val buf = ByteArrayOutputStream()
            fun flush() { if (buf.size() > 0) { arr.add(COSString(buf.toByteArray())); buf.reset() } }
            for (p in enc.encode(line).pieces) when (p) {
                is Piece.Glyph -> buf.write(p.bytes)
                is Piece.Gap -> { flush(); arr.add(COSFloat(-p.em * 1000f)) }
            }
            flush()
            t.add(arr); t.add(op("TJ"))
        }
        t.add(op("ET")); t.add(op("Q"))
        rewritePage(page, emptyList(), emptyList(), append = t)
        commit("Added “${text.take(24)}”")
    }

    // ───────────────────────── OCR ─────────────────────────

    /** Pages that show no real text at all — scans and photos that OCR can help. */
    fun pagesWithoutText(): List<Int> = (0 until pageCount).filter { p -> analysis(p).model.runs.isEmpty() }

    /** Lays invisible, searchable text over each page's recognised lines, as one undoable step. */
    fun addOcrLayers(layers: Map<Int, List<OcrLine>>): Int {
        var pages = 0
        for ((pi, lines) in layers) {
            if (lines.isEmpty()) continue
            val page = doc.getPage(pi)
            appendTokens(page, ocrTokens(PageGeometry(page), resourcesOf(page).add(PDType1Font.HELVETICA), lines))
            pages++
        }
        if (pages == 0) throw PdfEditException("No text was found on those pages.")
        commit("Recognised text on $pages page${if (pages == 1) "" else "s"}")
        return pages
    }

    // ───────────────────────── find & replace ─────────────────────────

    private val maxScanPages get() = min(pageCount, 300)

    fun findAll(query: String, matchCase: Boolean): List<FindMatch> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<FindMatch>()
        for (p in 0 until maxScanPages) {
            for (run in analysis(p).model.runs) {
                var i = run.text.indexOf(query, 0, !matchCase)
                while (i >= 0 && out.size < 999) {
                    out += FindMatch(run, i, i + query.length)
                    i = run.text.indexOf(query, i + query.length, !matchCase)
                }
            }
        }
        return out
    }

    /** Replaces every occurrence across the document in one undoable step. Returns the count. */
    /** Matches the last strict [replaceAll] left alone because they would have broken the format. */
    var skippedForFormat = 0
        private set

    fun replaceAll(query: String, replacement: String, matchCase: Boolean, strict: Boolean = false): Int {
        if (query.isEmpty()) return 0
        var count = 0
        skippedForFormat = 0
        for (p in 0 until maxScanPages) {
            val a = analysis(p)
            val page = doc.getPage(p)
            val removed = ArrayList<GlyphRec>()
            val inserts = ArrayList<Pair<Int, List<Any>>>()
            a.runs.forEachIndexed { i, run ->
                val model = a.model.runs[i]
                if (!model.editable || run.glyphs.any { it.opIndex < 0 }) return@forEachIndexed
                val n = Regex(Regex.escape(query), if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)).findAll(model.text).count()
                if (n == 0) return@forEachIndexed
                val newText = model.text.replace(query, replacement, ignoreCase = !matchCase)
                runCatching {
                    val plan = if (newText.isBlank()) null else checked(p, run, model, newText, planText(page, run, model, newText, !strict, TextOverrides()))
                    if (strict && plan != null && plan.report.breaksFormat) { skippedForFormat += n; return@runCatching }
                    removed.addAll(run.glyphs)
                    plan?.let { inserts += it.lastOp to it.insertion }
                    count += n
                }
            }
            if (removed.isNotEmpty()) rewritePage(page, removed, inserts)
        }
        if (count == 0) throw PdfEditException(
            if (skippedForFormat > 0) "All $skippedForFormat matches would break the formatting (Strict format is on)."
            else "No editable matches for “$query”.")
        commit("Replaced $count × “${query.take(16)}”")
        return count
    }

    // ───────────────────────── redaction ─────────────────────────

    /** Permanently removes text and image pixels inside [rect]; optionally covers it with a black bar. */
    fun redactArea(pageIndex: Int, rect: NRect, bar: Boolean): Int {
        val n = redactPage(pageIndex, listOf(rect), null, bar)
        commit("Redacted an area")
        return n
    }

    /** Redacts exactly the characters of every match (not the whole line). */
    fun redactMatches(query: String, matchCase: Boolean, bar: Boolean): Int {
        if (query.isEmpty()) return 0
        var total = 0
        for (p in 0 until maxScanPages) {
            val a = analysis(p)
            val geo = PageGeometry(doc.getPage(p))
            val glyphs = HashSet<GlyphRec>()
            val rects = ArrayList<NRect>()
            a.runs.forEachIndexed { i, run ->
                val text = a.model.runs[i].text
                var s = text.indexOf(query, 0, !matchCase)
                while (s >= 0) {
                    val gs = (s until s + query.length).mapNotNull { c -> run.charMap.getOrNull(c)?.takeIf { it >= 0 }?.let { run.glyphs[it] } }.toSet()
                    if (gs.isNotEmpty()) {
                        glyphs += gs
                        rects += gs.map { g -> geo.userRectToDisplay(g.user[0], g.user[1], g.user[2], g.user[3]) }.reduce { x, y -> x.union(y) }
                        total++
                    }
                    s = text.indexOf(query, s + query.length, !matchCase)
                }
            }
            if (rects.isNotEmpty()) redactPage(p, rects, glyphs, bar)
        }
        if (total == 0) throw PdfEditException("No matches for “$query”.")
        commit("Redacted $total × “${query.take(16)}”")
        return total
    }

    private fun redactPage(pageIndex: Int, rects: List<NRect>, explicit: Set<GlyphRec>?, bar: Boolean): Int {
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val a = analysis(pageIndex)
        val all = a.runs.flatMap { it.glyphs } + emptyList()
        fun hit(g: GlyphRec): Boolean {
            val d = geo.userRectToDisplay(g.user[0], g.user[1], g.user[2], g.user[3])
            return rects.any { it.contains(d.centerX, d.centerY) }
        }
        val targets = explicit ?: all.filter(::hit).toSet()
        val removable = targets.filter { it.opIndex >= 0 }
        val stuck = targets.size - removable.size   // text inside forms can't be removed

        // Scrub image pixels under the area (grouped so a reused image is repainted once).
        a.images.filter { img -> rects.any { r -> intersects(geo.unitSquareBounds(img.ctm), r) } }
            .groupBy { System.identityHashCode(it.resources) to it.name }
            .values.forEach { recs -> scrubImage(recs, rects, geo, if (bar || stuck > 0) android.graphics.Color.BLACK else android.graphics.Color.WHITE) }

        val append = ArrayList<Any>()
        if (bar || stuck > 0) for (r in rects) {
            val pts = listOf(r.left to r.top, r.right to r.top, r.right to r.bottom, r.left to r.bottom).map { (x, y) -> geo.toUser(x, y) }
            append.add(op("q")); append.add(num(0f)); append.add(num(0f)); append.add(num(0f)); append.add(op("rg"))
            pts.forEachIndexed { i, (x, y) -> append.add(num(x)); append.add(num(y)); append.add(op(if (i == 0) "m" else "l")) }
            append.add(op("h")); append.add(op("f")); append.add(op("Q"))
        }
        rewritePage(page, removable, emptyList(), append)
        return targets.size
    }

    private fun intersects(a: NRect, b: NRect) = a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

    private fun scrubImage(recs: List<ImageRec>, rects: List<NRect>, geo: PageGeometry, color: Int) {
        val rec = recs.first()
        val src = runCatching { rec.xobject.image }.getOrNull() ?: return
        val bmp = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
        for (img in recs) {
            val m = img.ctm
            val det = m.scaleX * m.scaleY - m.shearY * m.shearX
            if (abs(det) < 1e-9f) continue
            for (r in rects) {
                val path = android.graphics.Path()
                listOf(r.left to r.top, r.right to r.top, r.right to r.bottom, r.left to r.bottom).forEachIndexed { i, (nx, ny) ->
                    val (x, y) = geo.toUser(nx, ny)
                    val dx = x - m.translateX; val dy = y - m.translateY
                    val u = (m.scaleY * dx - m.shearX * dy) / det
                    val v = (-m.shearY * dx + m.scaleX * dy) / det
                    val px = u * w; val py = (1f - v) * h
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
        }
        val replacement = if (bmp.hasAlpha()) LosslessFactory.createFromImage(doc, bmp) else JPEGFactory.createFromImage(doc, bmp, 0.92f)
        rec.resources.put(rec.name, replacement)
        bmp.recycle()
    }

    // ───────────────────────── placement (signatures, stamps, pictures) ─────────────────────────

    /** Draws [bitmap] (alpha respected) into [rect] on the displayed page. */
    fun placeImage(pageIndex: Int, rect: NRect, bitmap: Bitmap, label: String) {
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val img = LosslessFactory.createFromImage(doc, bitmap)
        val name = resourcesOf(page).add(img)
        val (blx, bly) = geo.toUser(rect.left, rect.bottom)
        val (brx, bry) = geo.toUser(rect.right, rect.bottom)
        val (tlx, tly) = geo.toUser(rect.left, rect.top)
        val t = ArrayList<Any>()
        t.add(op("q"))
        t.add(num(brx - blx)); t.add(num(bry - bly)); t.add(num(tlx - blx)); t.add(num(tly - bly)); t.add(num(blx)); t.add(num(bly)); t.add(op("cm"))
        t.add(name); t.add(op("Do"))
        t.add(op("Q"))
        rewritePage(page, emptyList(), emptyList(), append = t)
        commit(label)
    }

    // ───────────────────────── smart fields ─────────────────────────

    private val months = "(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\\.?"
    private val smartPatterns = listOf(
        SmartKind.Email to Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"),
        SmartKind.Link to Regex("(?:https?://|www\\.)[^\\s]+", RegexOption.IGNORE_CASE),
        SmartKind.Amount to Regex("(?:[$€£₹¥]|Rs\\.?|INR|USD|EUR)\\s?\\d[\\d,]*(?:\\.\\d+)?|\\d[\\d,]*\\.\\d{2}\\s?(?:USD|EUR|GBP|INR)" +
            // plain money-looking numbers: 1,250.00 · 1,250 · 99.50 (but not dates like 12.01.2026)
            "|(?<![\\d./-])\\d{1,3}(?:,\\d{3})+(?:\\.\\d{2})?(?![\\d./-])|(?<![\\d./-])\\d+\\.\\d{2}(?![\\d./-])"),
        SmartKind.Date to Regex("\\b\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}\\b|\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b\\d{1,2}\\s$months,?\\s\\d{4}\\b|\\b$months\\s\\d{1,2},?\\s\\d{4}\\b"),
        SmartKind.Phone to Regex("\\+?\\(?\\d[\\d\\s().-]{7,}\\d"),
    )

    fun smartFields(): List<SmartField> {
        val out = ArrayList<SmartField>()
        for (p in 0 until maxScanPages) for (run in analysis(p).model.runs) {
            val taken = ArrayList<IntRange>()
            for ((kind, rx) in smartPatterns) for (m in rx.findAll(run.text)) {
                if (taken.any { it.first <= m.range.last && m.range.first <= it.last }) continue
                if (kind == SmartKind.Phone && m.value.count { it.isDigit() } < 9) continue
                taken += m.range
                out += SmartField(kind, m.value.trim(), run)
                if (out.size > 400) return out
            }
        }
        return out
    }

    // ───────────────────────── images ─────────────────────────

    fun extractImage(pageIndex: Int, imageId: Int): Bitmap {
        val rec = analysis(pageIndex).images.getOrNull(imageId) ?: throw PdfEditException("Image not found.")
        return rec.xobject.image ?: throw PdfEditException("This image format can't be decoded.")
    }

    fun replaceImage(pageIndex: Int, imageId: Int, source: Bitmap, fit: ImageFit) {
        val page = doc.getPage(pageIndex)
        val rec = analysis(pageIndex).images.getOrNull(imageId) ?: throw PdfEditException("Image not found.")
        val geo = PageGeometry(page)

        // How the image's pixel axes land on the displayed page (handles flips and 90° turns).
        val tl = geo.unitPointDisplayAbs(rec.ctm, 0f, 1f)
        val tr = geo.unitPointDisplayAbs(rec.ctm, 1f, 1f)
        val bl = geo.unitPointDisplayAbs(rec.ctm, 0f, 0f)
        val ux = tr.first - tl.first; val uy = tr.second - tl.second
        val vx = bl.first - tl.first; val vy = bl.second - tl.second
        val boxW = abs(ux) + abs(vx)
        val boxH = abs(uy) + abs(vy)
        if (boxW < 0.5f || boxH < 0.5f) throw PdfEditException("This image is too small to replace.")

        // 1) Compose the user's picture upright at the frame's aspect ratio.
        val longSide = min(2400, max(source.width, source.height))
        val dW: Int; val dH: Int
        if (boxW >= boxH) { dW = longSide; dH = max(1, (longSide * boxH / boxW).roundToInt()) }
        else { dH = longSide; dW = max(1, (longSide * boxW / boxH).roundToInt()) }
        val upright = Bitmap.createBitmap(dW, dH, Bitmap.Config.ARGB_8888)
        Canvas(upright).apply {
            val sx = dW.toFloat() / source.width; val sy = dH.toFloat() / source.height
            val s = if (fit == ImageFit.Fill) max(sx, sy) else min(sx, sy)
            val m = AMatrix().apply {
                postScale(s, s)
                postTranslate((dW - source.width * s) / 2f, (dH - source.height * s) / 2f)
            }
            drawBitmap(source, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }

        // 2) Re-orient it into the image's own pixel space so it shows upright once drawn.
        val minX = minOf(tl.first, tr.first, bl.first, tr.first + vx)
        val minY = minOf(tl.second, tr.second, bl.second, tr.second + vy)
        val kx = dW / boxW; val ky = dH / boxH
        val pW = max(1, (hypot(ux * kx, uy * ky)).roundToInt())
        val pH = max(1, (hypot(vx * kx, vy * ky)).roundToInt())
        val m = AMatrix()
        val src = floatArrayOf(0f, 0f, pW.toFloat(), 0f, 0f, pH.toFloat())
        val dst = floatArrayOf(
            (tl.first - minX) * kx, (tl.second - minY) * ky,
            (tr.first - minX) * kx, (tr.second - minY) * ky,
            (bl.first - minX) * kx, (bl.second - minY) * ky,
        )
        m.setPolyToPoly(src, 0, dst, 0, 3)
        val inv = AMatrix(); m.invert(inv)
        val pixels = Bitmap.createBitmap(pW, pH, Bitmap.Config.ARGB_8888)
        Canvas(pixels).drawBitmap(upright, inv, Paint(Paint.FILTER_BITMAP_FLAG))
        upright.recycle()

        val hasAlpha = fit == ImageFit.Fit
        val image = if (hasAlpha) LosslessFactory.createFromImage(doc, pixels)
        else JPEGFactory.createFromImage(doc, pixels, 0.92f)
        pixels.recycle()
        rec.resources.put(rec.name, image)
        commit("Replaced image")
    }

    fun removeImage(pageIndex: Int, imageId: Int) {
        val rec = analysis(pageIndex).images.getOrNull(imageId) ?: throw PdfEditException("Image not found.")
        val clear = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        rec.resources.put(rec.name, LosslessFactory.createFromImage(doc, clear))
        commit("Removed image")
    }

    // ───────────────────────── pages ─────────────────────────

    fun rotatePage(pageIndex: Int) {
        val p = doc.getPage(pageIndex)
        p.rotation = (p.rotation + 90) % 360
        commit("Rotated page ${pageIndex + 1}")
    }

    fun deletePage(pageIndex: Int) {
        if (doc.numberOfPages <= 1) throw PdfEditException("A PDF needs at least one page.")
        doc.removePage(pageIndex)
        commit("Deleted page ${pageIndex + 1}")
    }

    fun movePage(from: Int, to: Int) {
        if (from == to) return
        val pages = doc.pages
        val p = pages.get(from)
        pages.remove(from)
        if (to >= pages.count) pages.add(p) else pages.insertBefore(p, pages.get(to))
        commit("Moved page ${from + 1} → ${to + 1}")
    }

    // ───────────────────────── markup & ink ─────────────────────────

    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f)

    private fun gState(page: PDPage, alpha: Float, multiply: Boolean): COSName {
        val gs = PDExtendedGraphicsState()
        gs.nonStrokingAlphaConstant = alpha
        gs.strokingAlphaConstant = alpha
        if (multiply) gs.cosObject.setItem(COSName.getPDFName("BM"), COSName.getPDFName("Multiply"))
        return resourcesOf(page).add(gs)
    }

    private fun streamOf(tokens: List<Any>): COSStream {
        val s = PDStream(doc)
        s.createOutputStream(COSName.FLATE_DECODE).use { ContentStreamWriter(it).writeTokens(tokens) }
        return s.cosObject
    }

    /** Adds content on top of the page without re-writing what's already there (q … Q wraps the old content). */
    private fun appendTokens(page: PDPage, tokens: List<Any>) {
        val existing = page.cosObject.getDictionaryObject(COSName.CONTENTS)
        val arr = COSArray()
        arr.add(streamOf(listOf(op("q"))))
        when (existing) {
            is COSArray -> for (k in 0 until existing.size()) arr.add(existing.get(k))
            is COSStream -> arr.add(existing)
            else -> {}
        }
        val tail = ArrayList<Any>(tokens.size + 1)
        tail.add(op("Q")); tail.addAll(tokens)
        arr.add(streamOf(tail))
        page.cosObject.setItem(COSName.CONTENTS, arr)
    }

    private fun MutableList<Any>.pt(p: Pair<Float, Float>) { add(num(p.first)); add(num(p.second)) }

    /** Highlights, underlines or strikes through display-space rectangles — flattened into the page. */
    fun markup(pageIndex: Int, rects: List<NRect>, kind: MarkupKind, color: Int) {
        if (rects.isEmpty()) return
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val c = rgb(color)
        val t = ArrayList<Any>()
        t.add(op("q"))
        if (kind == MarkupKind.Highlight) {
            t.add(gState(page, 1f, true)); t.add(op("gs"))
            t.add(num(c[0])); t.add(num(c[1])); t.add(num(c[2])); t.add(op("rg"))
            for (r in rects) {
                t.pt(geo.toUser(r.left, r.top)); t.add(op("m"))
                t.pt(geo.toUser(r.right, r.top)); t.add(op("l"))
                t.pt(geo.toUser(r.right, r.bottom)); t.add(op("l"))
                t.pt(geo.toUser(r.left, r.bottom)); t.add(op("l"))
                t.add(op("h"))
            }
            t.add(op("f"))
        } else {
            t.add(num(c[0])); t.add(num(c[1])); t.add(num(c[2])); t.add(op("RG"))
            t.add(COSInteger.get(1)); t.add(op("J"))
            for (r in rects) {
                val y = r.top + r.height * (if (kind == MarkupKind.Underline) .94f else .56f)
                t.add(num((r.height * geo.displayHeight * .075f).coerceIn(.5f, 3f))); t.add(op("w"))
                t.pt(geo.toUser(r.left, y)); t.add(op("m"))
                t.pt(geo.toUser(r.right, y)); t.add(op("l"))
                t.add(op("S"))
            }
        }
        t.add(op("Q"))
        appendTokens(page, t)
        commit("${kind.label} on page ${pageIndex + 1}")
    }

    /** Freehand pen / marker strokes, smoothed into Bézier curves. */
    fun ink(pageIndex: Int, strokes: List<InkStroke>) {
        if (strokes.isEmpty()) return
        val page = doc.getPage(pageIndex)
        val geo = PageGeometry(page)
        val states = HashMap<Float, COSName>()
        val t = ArrayList<Any>()
        for (s in strokes) {
            val n = s.points.size / 2
            if (n < 1) continue
            val pts = (0 until n).map { geo.toUser(s.points[2 * it], s.points[2 * it + 1]) }
            val c = rgb(s.color)
            t.add(op("q"))
            if (s.alpha < .99f) { t.add(states.getOrPut(s.alpha) { gState(page, s.alpha, true) }); t.add(op("gs")) }
            t.add(num(c[0])); t.add(num(c[1])); t.add(num(c[2])); t.add(op("RG"))
            t.add(num(max(.3f, s.width * geo.displayWidth))); t.add(op("w"))
            t.add(COSInteger.get(1)); t.add(op("J")); t.add(COSInteger.get(1)); t.add(op("j"))
            t.pt(pts[0]); t.add(op("m"))
            when {
                n == 1 -> { t.pt(pts[0].first + .01f to pts[0].second); t.add(op("l")) }
                n == 2 -> { t.pt(pts[1]); t.add(op("l")) }
                else -> {
                    var px = pts[0].first; var py = pts[0].second
                    for (i in 1 until n - 1) {
                        val (cx, cy) = pts[i]
                        val mx = (cx + pts[i + 1].first) / 2f; val my = (cy + pts[i + 1].second) / 2f
                        t.add(num(px + 2f / 3f * (cx - px))); t.add(num(py + 2f / 3f * (cy - py)))
                        t.add(num(mx + 2f / 3f * (cx - mx))); t.add(num(my + 2f / 3f * (cy - my)))
                        t.add(num(mx)); t.add(num(my)); t.add(op("c"))
                        px = mx; py = my
                    }
                    t.pt(pts[n - 1]); t.add(op("l"))
                }
            }
            t.add(op("S")); t.add(op("Q"))
        }
        appendTokens(page, t)
        commit(if (strokes.size == 1) "Drew on page ${pageIndex + 1}" else "Drew ${strokes.size} strokes on page ${pageIndex + 1}")
    }

    // ───────────────────────── forms ─────────────────────────

    val hasForm: Boolean get() = runCatching { doc.documentCatalog.acroForm?.fields?.isNotEmpty() == true }.getOrDefault(false)

    fun formFields(): List<FormField> {
        val form = doc.documentCatalog.acroForm ?: return emptyList()
        val pageOf = HashMap<COSBase, Int>()
        doc.pages.forEachIndexed { i, p ->
            pageOf[p.cosObject] = i
            runCatching { p.annotations.forEach { a -> pageOf[a.cosObject] = i } }
        }
        val out = ArrayList<FormField>()
        for (f in form.fieldTree) {
            if (f !is PDTerminalField || f is PDPushButton) continue
            val w = f.widgets.firstOrNull()
            val pi = w?.let { wd -> wd.page?.let { pageOf[it.cosObject] } ?: pageOf[wd.cosObject] } ?: -1
            val bounds = if (w != null && pi >= 0) w.rectangle?.let { r ->
                PageGeometry(doc.getPage(pi)).userRectToDisplay(r.lowerLeftX, r.lowerLeftY, r.upperRightX, r.upperRightY)
            } else null
            val label = (f.alternateFieldName?.takeIf { it.isNotBlank() } ?: f.partialName ?: f.fullyQualifiedName ?: "Field")
                .replace('_', ' ').trim()
            val (kind, value, options) = when (f) {
                is PDTextField -> Triple(FieldKind.Text, f.value ?: "", emptyList())
                is PDCheckBox -> Triple(FieldKind.Check, if (f.isChecked) "Yes" else "Off", emptyList())
                is PDRadioButton -> Triple(FieldKind.Radio, f.value ?: "", f.onValues.toList())
                is PDChoice -> Triple(FieldKind.Choice, f.value.firstOrNull() ?: "", f.optionsDisplayValues.ifEmpty { f.options })
                is PDSignatureField -> Triple(FieldKind.Signature, "", emptyList())
                else -> Triple(FieldKind.Other, f.valueAsString ?: "", emptyList())
            }
            out += FormField(f.fullyQualifiedName ?: label, label, kind, value, options, pi, bounds, f.isReadOnly,
                (f as? PDTextField)?.isMultiline == true)
            if (out.size > 600) break
        }
        return out
    }

    /** Fills fields by fully-qualified name. Returns how many couldn't get a fresh appearance. */
    fun fillForm(values: Map<String, String>, flatten: Boolean): Int {
        val form = doc.documentCatalog.acroForm ?: throw PdfEditException("This PDF has no fillable form.")
        var rough = 0
        for ((name, v) in values) {
            val f = form.getField(name) ?: continue
            try {
                when (f) {
                    is PDCheckBox -> if (v == "Off" || v.isEmpty()) f.unCheck() else f.check()
                    is PDRadioButton -> if (v.isNotEmpty()) f.setValue(v)
                    is PDChoice -> f.setValue(v)
                    is PDTextField -> f.setValue(v)
                    else -> {}
                }
            } catch (e: Exception) {
                rough++
                runCatching { f.cosObject.setString(COSName.V, v) }
                form.needAppearances = true
            }
        }
        if (flatten) try { form.flatten() } catch (e: Exception) { throw PdfEditException("This form couldn't be flattened.") }
        commit(if (flatten) "Filled & flattened form" else "Filled form")
        return rough
    }

    // ───────────────────────── organise pages ─────────────────────────

    fun insertBlankPage(after: Int) {
        val ref = doc.getPage(after.coerceIn(0, pageCount - 1))
        val p = PDPage(PDRectangle(ref.cropBox.width, ref.cropBox.height))
        p.rotation = ref.rotation
        doc.pages.insertAfter(p, ref)
        commit("Inserted blank page ${after + 2}")
    }

    fun duplicatePage(pageIndex: Int) {
        val src = PDDocument.load(currentFile, MemoryUsageSetting.setupMainMemoryOnly())
        try {
            if (src.isEncrypted) src.isAllSecurityToBeRemoved = true
            val copy = doc.importPage(src.getPage(pageIndex))
            detachAnnotations(copy)
            doc.pages.remove(copy)
            doc.pages.insertAfter(copy, doc.getPage(pageIndex))
            commit("Duplicated page ${pageIndex + 1}")
        } finally { src.close() }
    }

    /** Writes the chosen pages (in order) to a brand-new PDF. */
    fun extractPages(indices: List<Int>, out: OutputStream) {
        if (indices.isEmpty()) throw PdfEditException("Pick at least one page.")
        PDDocument().use { nd ->
            for (i in indices) detachAnnotations(nd.importPage(doc.getPage(i)))
            nd.save(out)
        }
    }

    /** Appends every page of another PDF to the end of this one. */
    fun appendPdf(input: InputStream, name: String) {
        val bytes = input.use { it.readBytes() }
        val src = try { PDDocument.load(bytes) } catch (e: InvalidPasswordException) {
            throw PdfEditException("“$name” is password-protected.")
        } catch (e: Exception) { throw PdfEditException("“$name” isn't a valid PDF.") }
        try {
            if (src.isEncrypted) src.isAllSecurityToBeRemoved = true
            for (p in src.pages) detachAnnotations(doc.importPage(p))
            commit("Added ${src.numberOfPages} pages from ${name.removeSuffix(".pdf")}")
        } finally { src.close() }
    }

    // ───────────────────────── compress ─────────────────────────

    /** Re-encodes large photos as smaller JPEGs. Returns how many images shrank. */
    fun compress(level: CompressLevel): Int {
        val done = HashMap<COSBase, PDImageXObject?>()
        fun walk(res: PDResources?, depth: Int) {
            if (res == null || depth > 6) return
            for (name in res.xObjectNames.toList()) {
                val x = try { res.getXObject(name) } catch (e: Exception) { null } ?: continue
                when (x) {
                    is PDFormXObject -> walk(x.resources, depth + 1)
                    is PDImageXObject -> done.getOrPut(x.cosObject) { shrink(x, level) }?.let { res.put(name, it) }
                }
            }
        }
        for (p in doc.pages) walk(p.resources, 0)
        val n = done.values.count { it != null }
        if (n == 0) throw PdfEditException("The images here are already lean — nothing worth shrinking.")
        commit("Compressed $n image${if (n == 1) "" else "s"} (${level.label})")
        return n
    }

    private fun shrink(x: PDImageXObject, level: CompressLevel): PDImageXObject? {
        val c = x.cosObject
        if (x.isStencil || x.bitsPerComponent == 1) return null
        if (c.containsKey(COSName.SMASK) || c.containsKey(COSName.MASK)) return null
        val oldLen = c.length
        if (oldLen < 24_000) return null
        val src = try { x.image } catch (e: Throwable) { null } ?: return null
        val s = min(1f, level.maxPx.toFloat() / max(src.width, src.height))
        val w = max(1, (src.width * s).roundToInt()); val h = max(1, (src.height * s).roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(src, null, android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        src.recycle()
        out.setHasAlpha(false)
        val jpg = JPEGFactory.createFromImage(doc, out, level.quality)
        out.recycle()
        return if (jpg.cosObject.length < oldLen * 0.9) jpg else null
    }

    // ───────────────────────── watermark & page numbers ─────────────────────────

    private class Label(val name: COSName, val show: List<Any>, val widthEm: Float, val fakeBold: Boolean)

    private fun label(page: PDPage, text: String, bold: Boolean): Label {
        val std = if (bold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
        val bytes = try { std.encode(text) } catch (e: Exception) { null }
        if (bytes != null) return Label(resourcesOf(page).add(std), listOf(COSString(bytes), op("Tj")), std.getStringWidth(text) / 1000f, false)
        val cand = FontMatcher.find(false, false, bold, false) ?: throw PdfEditException("No usable font found on this device.")
        val font = FontMatcher.load(doc, cand)
        val arr = COSArray(); val buf = ByteArrayOutputStream(); var w = 0f
        fun flush() { if (buf.size() > 0) { arr.add(COSString(buf.toByteArray())); buf.reset() } }
        for (p in FontEncoder(font, emptyMap()).encode(text).pieces) when (p) {
            is Piece.Glyph -> { buf.write(p.bytes); w += p.w0 }
            is Piece.Gap -> { flush(); arr.add(COSFloat(-p.em * 1000f)); w += p.em }
        }
        flush()
        return Label(resourcesOf(page).add(font), listOf(arr, op("TJ")), w, cand.needsFakeBold)
    }

    /** Draws a label whose baseline runs at [angleDeg] (as seen), anchored at display point ([nx], [ny]). */
    private fun labelTokens(
        geo: PageGeometry, l: Label, size: Float, nx: Float, ny: Float, angleDeg: Float, anchor: Float,
        color: Int, alpha: COSName?,
    ): List<Any> {
        val a = Math.toRadians(angleDeg.toDouble())
        val (x0, y0) = geo.toUser(nx, ny)
        val (x1, y1) = geo.toUser(nx + cos(a).toFloat() / geo.displayWidth, ny - sin(a).toFloat() / geo.displayHeight)
        var dx = x1 - x0; var dy = y1 - y0
        val len = hypot(dx, dy).takeIf { it > 1e-6f } ?: 1f
        dx /= len; dy /= len
        val ux = -dy; val uy = dx
        val w = l.widthEm * size; val cap = .36f * size
        val ox = x0 - dx * w * anchor - ux * cap
        val oy = y0 - dy * w * anchor - uy * cap
        val c = rgb(color)
        val t = ArrayList<Any>()
        t.add(op("q"))
        if (alpha != null) { t.add(alpha); t.add(op("gs")) }
        t.add(num(c[0])); t.add(num(c[1])); t.add(num(c[2])); t.add(op("rg"))
        t.add(op("BT"))
        t.add(l.name); t.add(num(size)); t.add(op("Tf"))
        if (l.fakeBold) {
            t.add(num(c[0])); t.add(num(c[1])); t.add(num(c[2])); t.add(op("RG"))
            t.add(num(size * .03f)); t.add(op("w")); t.add(COSInteger.get(2)); t.add(op("Tr"))
        }
        t.add(num(dx)); t.add(num(dy)); t.add(num(ux)); t.add(num(uy)); t.add(num(ox)); t.add(num(oy)); t.add(op("Tm"))
        t.addAll(l.show)
        t.add(op("ET")); t.add(op("Q"))
        return t
    }

    fun watermark(text: String, color: Int, opacity: Float, diagonal: Boolean, scale: Float) {
        if (text.isBlank()) return
        for (i in 0 until pageCount) {
            val page = doc.getPage(i)
            val geo = PageGeometry(page)
            val l = label(page, text, true)
            val angle = if (diagonal) Math.toDegrees(kotlin.math.atan2(geo.displayHeight, geo.displayWidth).toDouble()).toFloat() else 0f
            val span = if (diagonal) hypot(geo.displayWidth, geo.displayHeight) * .62f else geo.displayWidth * .72f
            val size = (span * scale / max(l.widthEm, .1f)).coerceIn(8f, 260f)
            appendTokens(page, labelTokens(geo, l, size, .5f, .5f, angle, .5f, color, gState(page, opacity, false)))
        }
        commit("Watermark “${text.take(20)}”")
    }

    fun pageNumbers(format: String, position: NumberPosition, sizePt: Float, startAt: Int, skipFirst: Boolean) {
        val skip = if (skipFirst) 1 else 0
        val total = pageCount - skip
        for (i in skip until pageCount) {
            val page = doc.getPage(i)
            val geo = PageGeometry(page)
            val text = format.replace("{n}", "${startAt + i - skip}").replace("{total}", "${total + startAt - 1}")
            val l = label(page, text, false)
            val my = 26f / geo.displayHeight; val mx = 36f / geo.displayWidth
            val (nx, ny, anchor) = when (position) {
                NumberPosition.BottomCenter -> Triple(.5f, 1f - my, .5f)
                NumberPosition.BottomRight -> Triple(1f - mx, 1f - my, 1f)
                NumberPosition.BottomLeft -> Triple(mx, 1f - my, 0f)
                NumberPosition.TopRight -> Triple(1f - mx, my, 1f)
            }
            appendTokens(page, labelTokens(geo, l, sizePt, nx, ny, 0f, anchor, 0x3A3A3A, null))
        }
        commit("Page numbers")
    }

    // ───────────────────────── contents, properties, protection ─────────────────────────

    fun outline(): List<OutlineItem> {
        val root = runCatching { doc.documentCatalog.documentOutline }.getOrNull() ?: return emptyList()
        val idx = HashMap<COSBase, Int>()
        doc.pages.forEachIndexed { i, p -> idx[p.cosObject] = i }
        val out = ArrayList<OutlineItem>()
        fun walk(node: PDOutlineNode, depth: Int) {
            for (item in node.children()) {
                if (out.size > 800) return
                val page = try { item.findDestinationPage(doc) } catch (e: Exception) { null }
                out += OutlineItem(item.title?.trim().orEmpty().ifEmpty { "Untitled" }, page?.let { idx[it.cosObject] } ?: -1, depth)
                if (depth < 6) walk(item, depth + 1)
            }
        }
        runCatching { walk(root, 0) }
        return out
    }

    fun info(): DocInfo {
        val i = doc.documentInformation
        return DocInfo(
            i.title.orEmpty(), i.author.orEmpty(), i.subject.orEmpty(), i.keywords.orEmpty(),
            i.creator.orEmpty(), i.producer.orEmpty(), pageCount, doc.version,
            runCatching { i.creationDate?.timeInMillis }.getOrNull(), runCatching { i.modificationDate?.timeInMillis }.getOrNull(),
            currentFile.length(), hasForm,
        )
    }

    fun setInfo(title: String, author: String, subject: String, keywords: String) {
        val i = doc.documentInformation
        i.title = title.trim().ifEmpty { null }
        i.author = author.trim().ifEmpty { null }
        i.subject = subject.trim().ifEmpty { null }
        i.keywords = keywords.trim().ifEmpty { null }
        i.modificationDate = Calendar.getInstance()
        doc.documentInformation = i
        commit("Updated properties")
    }

    /** Writes an AES-256 encrypted copy; the working document stays unlocked. */
    fun exportProtected(out: OutputStream, password: String, allowPrint: Boolean, allowCopy: Boolean) {
        if (password.length < 4) throw PdfEditException("Use at least 4 characters.")
        PDDocument.load(currentFile, MemoryUsageSetting.setupMainMemoryOnly()).use { d ->
            val ap = AccessPermission().apply {
                setCanPrint(allowPrint); setCanPrintFaithful(allowPrint)
                setCanExtractContent(allowCopy); setCanExtractForAccessibility(true)
            }
            val policy = StandardProtectionPolicy(java.util.UUID.randomUUID().toString(), password, ap)
            policy.encryptionKeyLength = 256
            d.protect(policy)
            d.save(out)
        }
    }

    private fun unlockOriginal(password: String) {
        val d = try {
            PDDocument.load(file(0), password, MemoryUsageSetting.setupMainMemoryOnly())
        } catch (e: InvalidPasswordException) {
            throw PasswordRequiredException("That password didn't work. Try again.")
        }
        val tmp = File(workDir, "v0.tmp")
        d.use { it.isAllSecurityToBeRemoved = true; it.save(tmp) }
        if (!tmp.renameTo(file(0))) { tmp.copyTo(file(0), overwrite = true); tmp.delete() }
    }

    // ───────────────────────── content stream plumbing ─────────────────────────

    private fun resourcesOf(page: PDPage): PDResources =
        page.resources ?: PDResources().also { page.resources = it }

    private fun parse(page: PDPage): List<Any> {
        val bytes = page.contents?.use { it.readBytes() } ?: ByteArray(0)
        val parser = PDFStreamParser(bytes)
        parser.parse()
        @Suppress("UNCHECKED_CAST")
        return parser.tokens as List<Any>
    }

    private fun writeContent(page: PDPage, tokens: List<Any>) {
        val stream = PDStream(doc)
        stream.createOutputStream(COSName.FLATE_DECODE).use { ContentStreamWriter(it).writeTokens(tokens) }
        page.setContents(stream)
    }

    /** True when the content leaves the graphics state as it found it (so appended content starts clean). */
    private fun isClean(tokens: List<Any>): Boolean {
        var depth = 0
        for (t in tokens) if (t is Operator) when (t.name) {
            "q" -> depth++
            "Q" -> depth--
            "cm", "W", "W*" -> if (depth == 0) return false
        }
        return depth == 0
    }

    private fun op(name: String) = Operator.getOperator(name)
    private fun num(v: Float): COSBase = COSFloat(if (abs(v) < 1e-6f) 0f else v)
}

/**
 * Makes an imported page self-contained: annotations keep their look, but anything pointing back
 * into the source document (parents, popups, internal links) is dropped — otherwise the whole
 * source page tree would be dragged into the saved file.
 */
private fun detachAnnotations(page: PDPage) {
    val d = page.cosObject
    for (n in listOf("B", "AA", "StructParents")) d.removeItem(COSName.getPDFName(n))
    val arr = d.getDictionaryObject(COSName.ANNOTS) as? COSArray ?: return
    val out = COSArray()
    for (k in 0 until arr.size()) {
        val a = arr.getObject(k) as? com.tom_roush.pdfbox.cos.COSDictionary ?: continue
        val sub = a.getNameAsString(COSName.SUBTYPE)
        if (sub == "Popup") continue
        val action = a.getDictionaryObject(COSName.A) as? com.tom_roush.pdfbox.cos.COSDictionary
        val uri = action?.getNameAsString(COSName.S) == "URI"
        if (sub == "Link" && !uri) continue
        val c = com.tom_roush.pdfbox.cos.COSDictionary(a)
        for (n in listOf("P", "Parent", "Popup", "IRT", "Dest", "AA", "StructParent")) c.removeItem(COSName.getPDFName(n))
        if (action != null && !uri) c.removeItem(COSName.A)
        out.add(c)
    }
    if (out.size() == 0) d.removeItem(COSName.ANNOTS) else d.setItem(COSName.ANNOTS, out)
}
