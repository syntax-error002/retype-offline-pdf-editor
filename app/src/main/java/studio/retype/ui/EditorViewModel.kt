package studio.retype.ui

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import studio.retype.RetypeApplication
import studio.retype.pdf.FontReport
import studio.retype.pdf.FindMatch
import studio.retype.pdf.SmartField
import studio.retype.pdf.TextOverrides
import studio.retype.pdf.ImageBox
import studio.retype.pdf.ImageFit
import studio.retype.pdf.NRect
import studio.retype.pdf.NewTextStyle
import studio.retype.pdf.PageModel
import studio.retype.pdf.PageRenderer
import studio.retype.pdf.PdfEditException
import studio.retype.pdf.PdfSession
import studio.retype.pdf.TextRun
import studio.retype.pdf.InkStroke
import studio.retype.pdf.FormField
import studio.retype.pdf.OutlineItem
import studio.retype.pdf.DocInfo
import studio.retype.pdf.MarkupKind
import studio.retype.pdf.CompressLevel
import studio.retype.pdf.NumberPosition
import studio.retype.pdf.PasswordRequiredException
import java.io.File

enum class EditMode(val label: String) { Text("Text"), Image("Images"), Add("Add"), Markup("Markup"), Redact("Redact"), Pages("Pages") }

/** Pastel highlighter colours become their deeper ink equivalents for lines and pens. */
fun deepInk(c: Int) = when (c) {
    0xFFE45C -> 0xC98A00; 0x9BF0A8 -> 0x1F9D55; 0xFFB3D1 -> 0xD6336C; 0xA8D8FF -> 0x2E4BFF; else -> c
}

/** The four highlighter colours offered in Markup mode. */
val MarkupColors = listOf(0xFFE45C, 0x9BF0A8, 0xFFB3D1, 0xA8D8FF)

/** What a touch does in Markup mode. */
enum class MarkupTool(val label: String, val freehand: Boolean) {
    Highlight("Highlight", false), Underline("Underline", false), Strike("Strike", false), Pen("Pen", true), Marker("Marker", true)
}

sealed interface Selection {
    val pageIndex: Int
    val bounds: NRect
    data class Text(val run: TextRun) : Selection { override val pageIndex get() = run.pageIndex; override val bounds get() = run.bounds }
    data class Image(val image: ImageBox) : Selection { override val pageIndex get() = image.pageIndex; override val bounds get() = image.bounds }
    data class NewText(override val pageIndex: Int, val x: Float, val y: Float) : Selection {
        override val bounds get() = NRect(x, y, x + .001f, y + .001f)
    }
    /** An area dragged out in Redact mode. */
    data class Area(override val pageIndex: Int, override val bounds: NRect) : Selection
    /** Lines picked by dragging a box or drawing a lasso in Text mode; [outline] is the shape, normalised x,y pairs. */
    data class Block(override val pageIndex: Int, val runs: List<TextRun>, val outline: List<Float>) : Selection {
        override val bounds get() = NRect(runs.minOf { it.bounds.left }, runs.minOf { it.bounds.top }, runs.maxOf { it.bounds.right }, runs.maxOf { it.bounds.bottom })
    }
    /** A signature / stamp / picture being positioned before it's placed. */
    data class Place(override val pageIndex: Int, override val bounds: NRect, val bitmap: Bitmap, val label: String) : Selection
}

/** A short highlight drawn after an edit lands, so the eye finds what changed. */
@Immutable
data class Flash(val pageIndex: Int, val bounds: NRect, val token: Long)

@Immutable
data class EditorState(
    val loading: Boolean = true,
    val error: String? = null,
    val name: String = "",
    val aspects: List<Float> = emptyList(),
    val widthsPt: List<Int> = emptyList(),
    val version: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val history: List<String> = emptyList(),
    val mode: EditMode = EditMode.Text,
    val selection: Selection? = null,
    val pages: Map<Int, PageModel> = emptyMap(),
    val busy: Boolean = false,
    val busyBounds: Pair<Int, NRect>? = null,
    val flash: Flash? = null,
    val report: FontReport? = null,
    /** Lines of the paragraph around the selected line (2+ means it can be reflowed). */
    val paragraph: List<TextRun> = emptyList(),
    val canWriteBack: Boolean = false,
    val currentPage: Int = 0,
    val findResults: List<FindMatch> = emptyList(),
    val smart: List<SmartField>? = null,
    val signature: Bitmap? = null,
    val needsPassword: Boolean = false,
    val passwordError: String? = null,
    val markupTool: MarkupTool = MarkupTool.Highlight,
    val markupColor: Int = 0xFFE45C,
    val ink: List<Pair<Int, InkStroke>> = emptyList(),
    val hasForm: Boolean = false,
    val form: List<FormField>? = null,
    val outline: List<OutlineItem>? = null,
    val info: DocInfo? = null,
    /** Page being read aloud, or null. */
    val speaking: Int? = null,
) {
    val pageCount get() = aspects.size
    val edits get() = version
}

sealed interface EditorEvent {
    data class Message(val text: String, val undo: Boolean = false) : EditorEvent
    data class Share(val intent: Intent) : EditorEvent
    data object Saved : EditorEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModel(app: Application, private val docId: String) : AndroidViewModel(app) {
    private val library = (app as RetypeApplication).library
    private val engine = Dispatchers.IO.limitedParallelism(1)
    private val renderLock = Mutex()

    private var session: PdfSession? = null
    private var renderer: PageRenderer? = null
    private var originalRenderer: PageRenderer? = null
    private var hasForm = false
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt().coerceIn(32 shl 20, 160 shl 20)) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private val _state = MutableStateFlow(EditorState(name = library.find(docId)?.name ?: ""))
    val state = _state.asStateFlow()

    private val _events = MutableSharedFlow<EditorEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            try {
                withContext(engine) { openSession(null) }
                refresh()
                val sig = withContext(Dispatchers.IO) {
                    File(app.filesDir, "signature.png").takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
                }
                _state.update { it.copy(signature = sig) }
            } catch (e: PasswordRequiredException) {
                _state.update { it.copy(loading = false, needsPassword = true) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: "Couldn't open this document.") }
            }
        }
    }

    private fun openSession(password: String?) {
        val s = PdfSession.open(library.workDir(docId), password) { null }
        session = s
        renderer = PageRenderer(s.currentFile)
        hasForm = s.hasForm
    }

    /** Unlocks a password-protected PDF (once — the workspace keeps an unlocked copy). */
    fun unlock(password: String) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, passwordError = null) }
            try {
                withContext(engine) { openSession(password) }
                _state.update { it.copy(needsPassword = false) }
                refresh()
                _events.tryEmit(EditorEvent.Message("Unlocked"))
            } catch (e: PasswordRequiredException) {
                _state.update { it.copy(loading = false, passwordError = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, needsPassword = false, error = e.message ?: "Couldn't open this document.") }
            }
        }
    }

    private fun refresh() {
        val s = session ?: return
        val r = renderer ?: return
        val doc = library.find(docId)
        _state.update {
            it.copy(
                loading = false,
                aspects = (0 until r.pageCount).map(r::aspect),
                widthsPt = r.sizes.map { p -> p.first },
                version = s.version,
                canUndo = s.canUndo,
                canRedo = s.canRedo,
                history = s.history,
                pages = emptyMap(),
                findResults = emptyList(),
                smart = null,
                hasForm = hasForm,
                form = null,
                outline = null,
                info = null,
                ink = emptyList(),
                canWriteBack = doc?.canWriteBack == true,
                currentPage = it.currentPage.coerceAtMost((r.pageCount - 1).coerceAtLeast(0)),
            )
        }
        library.touch(docId, r.pageCount, s.version)
    }

    // ───────────── rendering & analysis ─────────────

    suspend fun render(page: Int, widthPx: Int, version: Int): Bitmap? {
        val bucket = ((widthPx + 127) / 128) * 128
        val key = "$version:$page:$bucket"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.Default) {
            renderLock.withLock {
                if (version != _state.value.version) return@withLock null
                val r = renderer ?: return@withLock null
                if (page >= r.pageCount) return@withLock null
                runCatching { r.render(page, bucket) }.getOrNull()?.also { cache.put(key, it) }
            }
        }
    }

    suspend fun renderOriginal(page: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.Default) {
        renderLock.withLock {
            val s = session ?: return@withLock null
            val r = originalRenderer ?: PageRenderer(s.originalFile).also { originalRenderer = it }
            if (page >= r.pageCount) null else runCatching { r.render(page, widthPx) }.getOrNull()
        }
    }

    fun ensurePage(page: Int) {
        if (_state.value.pages.containsKey(page)) return
        val version = _state.value.version
        viewModelScope.launch {
            val model = withContext(engine) {
                val s = session ?: return@withContext null
                if (s.version != version) return@withContext null
                runCatching { s.page(page) }.getOrNull()
            } ?: return@launch
            _state.update { if (it.version == version) it.copy(pages = it.pages + (page to model)) else it }
        }
    }

    // ───────────── UI state ─────────────

    fun setMode(m: EditMode) = _state.update { it.copy(mode = m, selection = null, report = null) }
    fun setMarkupTool(t: MarkupTool) = _state.update { it.copy(markupTool = t) }
    fun setMarkupColor(c: Int) = _state.update { it.copy(markupColor = c) }
    fun select(sel: Selection?) {
        _state.update { it.copy(selection = sel, report = null, paragraph = emptyList()) }
        val run = (sel as? Selection.Text)?.run ?: return
        if (!run.editable) return
        val version = _state.value.version
        viewModelScope.launch {
            val para = withContext(engine) { runCatching { session?.paragraphOf(run.pageIndex, run.id) }.getOrNull().orEmpty() }
            _state.update { if (it.version == version && (it.selection as? Selection.Text)?.run?.id == run.id) it.copy(paragraph = para) else it }
        }
    }

    fun previewParagraph(lines: List<TextRun>, text: String) {
        val version = _state.value.version
        val anchor = (_state.value.selection as? Selection.Text)?.run?.id
        viewModelScope.launch {
            val rep = withContext(engine) {
                runCatching { session?.previewReflow(lines.first().pageIndex, lines.map { it.id }, text) }.getOrNull()
            }
            _state.update { if (it.version == version && (it.selection as? Selection.Text)?.run?.id == anchor) it.copy(report = rep) else it }
        }
    }

    fun reflowParagraph(lines: List<TextRun>, text: String, force: Boolean = false) {
        val first = lines.first()
        val b = NRect(lines.minOf { it.bounds.left }, first.bounds.top, lines.maxOf { it.bounds.right }, lines.last().bounds.bottom)
        edit(first.pageIndex, b, "Paragraph updated") {
            it.reflowParagraph(first.pageIndex, lines.map { r -> r.id }, text, strict = strict.value && !force)
        }
    }
    // ───────────── area (box / lasso) ─────────────

    fun previewArea(sel: Selection.Block, text: String) {
        val version = _state.value.version
        viewModelScope.launch {
            val rep = withContext(engine) { runCatching { session?.previewArea(sel.pageIndex, sel.runs.map { it.id }, text) }.getOrNull() }
            _state.update { if (it.version == version && it.selection == sel) it.copy(report = rep) else it }
        }
    }

    fun replaceArea(sel: Selection.Block, text: String, force: Boolean = false) =
        edit(sel.pageIndex, sel.bounds, if (text.isBlank()) "Area cleared" else "Area replaced") {
            it.replaceArea(sel.pageIndex, sel.runs.map { r -> r.id }, text, strict = strict.value && !force)
        }

    fun notify(text: String) { _events.tryEmit(EditorEvent.Message(text)) }

    // ───────────── read aloud & plain text ─────────────

    private var tts: android.speech.tts.TextToSpeech? = null
    private var ttsReady = false

    /** Reads the page aloud with the phone's own offline voice; calling again stops it. */
    fun readAloud(page: Int) {
        if (_state.value.speaking != null) { tts?.stop(); _state.update { it.copy(speaking = null) }; return }
        viewModelScope.launch {
            val text = withContext(engine) { runCatching { session?.plainText(page) }.getOrNull() }.orEmpty()
                .replace(Regex("-\\s*\\n\\s*"), "").replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) { notify("There's no text to read on this page."); return@launch }
            val chunks = speechChunks(text)
            _state.update { it.copy(speaking = page) }
            fun speak(t: android.speech.tts.TextToSpeech) {
                t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { if (id == "last") _state.update { it.copy(speaking = null) } }
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) { _state.update { it.copy(speaking = null) } }
                })
                chunks.forEachIndexed { i, c ->
                    t.speak(c, if (i == 0) android.speech.tts.TextToSpeech.QUEUE_FLUSH else android.speech.tts.TextToSpeech.QUEUE_ADD, null,
                        if (i == chunks.lastIndex) "last" else "c$i")
                }
            }
            val existing = tts
            if (existing != null && ttsReady) speak(existing)
            else tts = android.speech.tts.TextToSpeech(getApplication()) { status ->
                if (status == android.speech.tts.TextToSpeech.SUCCESS) { ttsReady = true; tts?.let(::speak) }
                else { _state.update { it.copy(speaking = null) }; notify("No text-to-speech voice is installed on this phone.") }
            }
        }
    }

    private fun speechChunks(text: String): List<String> {
        val max = 3000
        val out = ArrayList<String>()
        var rest = text
        while (rest.length > max) {
            val cut = rest.lastIndexOfAny(charArrayOf('.', '!', '?', ';'), max).takeIf { it > max / 3 } ?: rest.lastIndexOf(' ', max).takeIf { it > 0 } ?: max
            out += rest.substring(0, cut + 1).trim(); rest = rest.substring(cut + 1)
        }
        if (rest.isNotBlank()) out += rest.trim()
        return out
    }

    /** Shares every word of the document as a .txt file (reading order). */
    fun exportText() = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val intent = withContext(engine) {
            runCatching {
                val app = getApplication<Application>()
                val text = session!!.plainText()
                if (text.isBlank()) return@runCatching null
                val dir = File(app.cacheDir, "share/text").apply { deleteRecursively(); mkdirs() }
                val f = File(dir, _state.value.name.removeSuffix(".pdf").ifBlank { "Document" } + ".txt")
                f.writeText(text)
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", f)
                Intent.createChooser(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uri).setType("text/plain")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Export text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }.getOrNull()
        }
        _state.update { it.copy(busy = false) }
        if (intent != null) _events.tryEmit(EditorEvent.Share(intent)) else notify("This PDF has no text to export. Try Scan & OCR first.")
    }

    fun setCurrentPage(p: Int) { if (_state.value.currentPage != p) _state.update { it.copy(currentPage = p) } }
    fun clearFlash() = _state.update { it.copy(flash = null) }

    /** Live font report while the user types. */
    fun preview(run: TextRun, text: String, fit: Boolean, ov: TextOverrides = TextOverrides()) {
        val version = _state.value.version
        viewModelScope.launch {
            val rep = withContext(engine) {
                runCatching { session?.previewReplace(run.pageIndex, run.id, text, fit, ov) }.getOrNull()
            }
            _state.update { if (it.version == version && (it.selection as? Selection.Text)?.run?.id == run.id) it.copy(report = rep) else it }
        }
    }

    // ───────────── edits ─────────────

    val strict = library.strict
    fun setStrict(on: Boolean) = library.setStrict(on)

    /** [force]: the user saw the format warnings and chose to apply anyway. */
    fun replaceText(run: TextRun, text: String, fit: Boolean, ov: TextOverrides = TextOverrides(), force: Boolean = false) =
        edit(run.pageIndex, run.bounds, if (text.isBlank()) "Text removed" else if (text == run.text) "Style updated" else "Text updated") {
            it.replaceText(run.pageIndex, run.id, text, fit, ov, strict = strict.value && !force)
        }

    fun moveText(run: TextRun, dx: Float, dy: Float) {
        val b = run.bounds
        edit(run.pageIndex, NRect(b.left + dx, b.top + dy, b.right + dx, b.bottom + dy), "Text moved") { it.moveText(run.pageIndex, run.id, dx, dy) }
    }

    // ───────────── power tools ─────────────

    fun find(query: String, matchCase: Boolean) {
        val version = _state.value.version
        viewModelScope.launch {
            val res = withContext(engine) { runCatching { session?.findAll(query, matchCase) }.getOrNull() } ?: emptyList()
            _state.update { if (it.version == version) it.copy(findResults = res) else it }
        }
    }

    fun replaceAll(query: String, replacement: String, matchCase: Boolean) =
        edit(_state.value.currentPage, NRect(0f, 0f, 0f, 0f), "Replaced everywhere") {
            val n = it.replaceAll(query, replacement, matchCase, strict = strict.value)
            val skipped = it.skippedForFormat
            if (skipped > 0) "Replaced $n · left $skipped alone that would break the format" else "Replaced $n everywhere"
        }

    fun redactMatches(query: String, matchCase: Boolean, bar: Boolean) =
        edit(_state.value.currentPage, NRect(0f, 0f, 0f, 0f), "Redacted everywhere") { it.redactMatches(query, matchCase, bar) }

    fun redactArea(sel: Selection.Area, bar: Boolean) = edit(sel.pageIndex, sel.bounds, "Area redacted") { it.redactArea(sel.pageIndex, sel.bounds, bar) }

    fun loadSmart() {
        if (_state.value.smart != null) return
        val version = _state.value.version
        viewModelScope.launch {
            val res = withContext(engine) { runCatching { session?.smartFields() }.getOrNull() } ?: emptyList()
            _state.update { if (it.version == version) it.copy(smart = res) else it }
        }
    }

    /** Jump to a line from search / smart fields and open it for editing. */
    fun jumpTo(run: TextRun) = _state.update {
        it.copy(mode = EditMode.Text, selection = Selection.Text(run), report = null, currentPage = run.pageIndex)
    }

    /** Start positioning a bitmap (signature, stamp) on the current page. */
    fun startPlacement(bitmap: Bitmap, label: String) {
        val s = _state.value
        val page = s.currentPage
        val pageAspect = s.aspects.getOrElse(page) { .7071f }
        val bmpAspect = bitmap.width.toFloat() / bitmap.height
        val w = .42f
        val h = (w * pageAspect / bmpAspect).coerceAtMost(.5f)
        val ww = h * bmpAspect / pageAspect
        val left = .5f - ww / 2; val top = .62f - h / 2
        _state.update { it.copy(mode = EditMode.Add, selection = Selection.Place(page, NRect(left, top, left + ww, top + h), bitmap, label)) }
    }

    fun updatePlace(rect: NRect) = _state.update { st ->
        val p = st.selection as? Selection.Place ?: return@update st
        st.copy(selection = p.copy(bounds = rect))
    }

    fun commitPlace() {
        val p = _state.value.selection as? Selection.Place ?: return
        edit(p.pageIndex, p.bounds, "${p.label} placed") { it.placeImage(p.pageIndex, p.bounds, p.bitmap, "Placed ${p.label.lowercase()}") }
    }

    fun saveSignature(bmp: Bitmap) {
        _state.update { it.copy(signature = bmp) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(getApplication<Application>().filesDir, "signature.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }

    fun deleteText(run: TextRun) = edit(run.pageIndex, run.bounds, "Text removed") { it.deleteText(run.pageIndex, run.id) }

    fun addText(page: Int, x: Float, y: Float, text: String, style: NewTextStyle) =
        edit(page, NRect(x, y, (x + .4f).coerceAtMost(1f), (y + .05f).coerceAtMost(1f)), "Text added") { it.addText(page, x, y, text, style) }

    fun replaceImage(img: ImageBox, uri: Uri, fit: ImageFit) = edit(img.pageIndex, img.bounds, "Image replaced") { s ->
        val bmp = decode(uri)
        s.replaceImage(img.pageIndex, img.id, bmp, fit)
        bmp.recycle()
    }

    fun removeImage(img: ImageBox) = edit(img.pageIndex, img.bounds, "Image removed") { it.removeImage(img.pageIndex, img.id) }

    fun rotatePage(p: Int) = edit(p, NRect(0f, 0f, 1f, 1f), "Page rotated") { it.rotatePage(p) }
    fun deletePage(p: Int) = edit(p, NRect(0f, 0f, 1f, 1f), "Page deleted") { it.deletePage(p) }
    fun movePage(from: Int, to: Int) = edit(to, NRect(0f, 0f, 1f, 1f), "Page moved") { it.movePage(from, to) }

    fun undo() = history("Undone") { it.undo() }
    fun redo() = history("Redone") { it.redo() }
    fun revertAll() = history("Back to the original") { it.revertAll() }

    private fun history(msg: String, block: (PdfSession) -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, selection = null, report = null) }
            withContext(engine) { session?.let(block); reopen() }
            refresh()
            _state.update { it.copy(busy = false) }
            _events.tryEmit(EditorEvent.Message(msg))
        }
    }

    private fun edit(page: Int, bounds: NRect, message: String, block: (PdfSession) -> Any?) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyBounds = page to bounds) }
            try {
                val result = withContext(engine) {
                    val s = session ?: throw PdfEditException("Document closed.")
                    val r = block(s)
                    reopen()
                    r
                }
                refresh()
                _state.update {
                    it.copy(busy = false, busyBounds = null, selection = null, report = null,
                        flash = Flash(page.coerceAtMost((it.pageCount - 1).coerceAtLeast(0)), bounds, System.nanoTime()))
                }
                _events.tryEmit(EditorEvent.Message((result as? String) ?: message, undo = true))
            } catch (e: PdfEditException) {
                _state.update { it.copy(busy = false, busyBounds = null) }
                _events.tryEmit(EditorEvent.Message(e.message ?: "That edit didn't work."))
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, busyBounds = null) }
                _events.tryEmit(EditorEvent.Message("That edit didn't work on this file. Nothing was changed."))
            }
        }
    }

    private suspend fun reopen() {
        val s = session ?: return
        renderLock.withLock {
            renderer?.close()
            renderer = PageRenderer(s.currentFile)
            cache.evictAll()
            hasForm = s.hasForm
        }
    }

    private fun decode(uri: Uri): Bitmap {
        val cr = getApplication<Application>().contentResolver
        return if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longSide = maxOf(info.size.width, info.size.height)
                if (longSide > 3000) { val f = 3000f / longSide; d.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt()) }
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(cr, uri)
        }.copy(Bitmap.Config.ARGB_8888, false)
    }

    // ───────────── markup & ink ─────────────

    private val markupKind get() = when (_state.value.markupTool) {
        MarkupTool.Underline -> MarkupKind.Underline
        MarkupTool.Strike -> MarkupKind.Strike
        else -> MarkupKind.Highlight
    }

    fun markupRun(run: TextRun) {
        val b = run.bounds
        val kind = markupKind
        val r = if (kind == MarkupKind.Highlight) NRect(b.left - .003f, b.top - .002f, b.right + .003f, b.bottom + .002f) else b
        val color = if (kind == MarkupKind.Highlight) _state.value.markupColor else inkColorFor(_state.value.markupColor)
        edit(run.pageIndex, r, "${kind.label} added") { it.markup(run.pageIndex, listOf(r), kind, color) }
    }

    fun markupArea(page: Int, rect: NRect) {
        val kind = markupKind
        val color = if (kind == MarkupKind.Highlight) _state.value.markupColor else inkColorFor(_state.value.markupColor)
        edit(page, rect, "${kind.label} added") { it.markup(page, listOf(rect), kind, color) }
    }

    private fun inkColorFor(c: Int) = deepInk(c)

    fun addStroke(page: Int, points: FloatArray) {
        val st = _state.value
        val marker = st.markupTool == MarkupTool.Marker
        val stroke = InkStroke(points, if (marker) st.markupColor else inkColorFor(st.markupColor), if (marker) .018f else .0035f, if (marker) .45f else 1f)
        _state.update { it.copy(ink = it.ink + (page to stroke)) }
    }

    fun undoStroke() = _state.update { it.copy(ink = it.ink.dropLast(1)) }
    fun clearInk() = _state.update { it.copy(ink = emptyList()) }

    fun commitInk() {
        val ink = _state.value.ink
        if (ink.isEmpty()) return
        val first = ink.first().first
        edit(first, NRect(0f, 0f, 0f, 0f), "Drawing added") { s ->
            ink.groupBy({ it.first }, { it.second }).forEach { (p, strokes) -> s.ink(p, strokes) }
        }
    }

    // ───────────── forms ─────────────

    fun loadForm() {
        val version = _state.value.version
        viewModelScope.launch {
            val res = withContext(engine) { runCatching { session?.formFields() }.getOrNull() } ?: emptyList()
            _state.update { if (it.version == version) it.copy(form = res) else it }
        }
    }

    fun fillForm(values: Map<String, String>, flatten: Boolean) =
        edit(_state.value.currentPage, NRect(0f, 0f, 0f, 0f), if (flatten) "Form filled & flattened" else "Form filled") { s ->
            val rough = s.fillForm(values, flatten)
            if (rough > 0) "Form filled — $rough field${if (rough == 1) "" else "s"} will refresh in other viewers" else null
        }

    // ───────────── navigation & properties ─────────────

    fun loadOutline() {
        if (_state.value.outline != null) return
        val version = _state.value.version
        viewModelScope.launch {
            val res = withContext(engine) { runCatching { session?.outline() }.getOrNull() } ?: emptyList()
            _state.update { if (it.version == version) it.copy(outline = res) else it }
        }
    }

    fun loadInfo() {
        val version = _state.value.version
        viewModelScope.launch {
            val res = withContext(engine) { runCatching { session?.info() }.getOrNull() }
            _state.update { if (it.version == version) it.copy(info = res) else it }
        }
    }

    fun setInfo(title: String, author: String, subject: String, keywords: String) =
        edit(0, NRect(0f, 0f, 0f, 0f), "Properties saved") { it.setInfo(title, author, subject, keywords) }

    // ───────────── page tools ─────────────

    fun watermark(text: String, color: Int, opacity: Float, diagonal: Boolean, scale: Float) =
        edit(_state.value.currentPage, NRect(.1f, .3f, .9f, .7f), "Watermark added to every page") { it.watermark(text, color, opacity, diagonal, scale) }

    fun pageNumbers(format: String, pos: NumberPosition, size: Float, startAt: Int, skipFirst: Boolean) =
        edit(_state.value.currentPage, NRect(.3f, .92f, .7f, 1f), "Page numbers added") { it.pageNumbers(format, pos, size, startAt, skipFirst) }

    /** OCR every page that has no real text, then lay an invisible searchable layer over it. */
    fun recognizeText() = edit(_state.value.currentPage, NRect(0f, 0f, 1f, 1f), "Text recognised") { s ->
        val targets = s.pagesWithoutText()
        if (targets.isEmpty()) throw studio.retype.pdf.PdfEditException("Every page already has real text — OCR is for scans and photos.")
        val layers = PageRenderer(s.currentFile).use { r ->
            targets.associateWith { p -> r.render(p, 2000).let { bmp -> studio.retype.pdf.Ocr.lines(bmp).also { bmp.recycle() } } }
        }
        val n = s.addOcrLayers(layers)
        val lines = layers.values.sumOf { it.size }
        "Read $lines line${if (lines == 1) "" else "s"} on $n page${if (n == 1) "" else "s"} · now searchable"
    }

    fun compress(level: CompressLevel) = edit(_state.value.currentPage, NRect(0f, 0f, 1f, 1f), "Compressed") { s ->
        val before = s.currentFile.length()
        val n = s.compress(level)
        val after = s.currentFile.length()
        val saved = (100 - after * 100 / before.coerceAtLeast(1)).coerceAtLeast(0)
        "Shrank $n image${if (n == 1) "" else "s"} · ${studio.retype.ui.components.formatSize(before)} → ${studio.retype.ui.components.formatSize(after)} (−$saved%)"
    }

    fun insertBlank(after: Int) = edit(after + 1, NRect(0f, 0f, 1f, 1f), "Blank page added") { it.insertBlankPage(after) }
    fun duplicatePage(p: Int) = edit(p + 1, NRect(0f, 0f, 1f, 1f), "Page duplicated") { it.duplicatePage(p) }

    fun appendPdf(uri: Uri) = edit(_state.value.pageCount, NRect(0f, 0f, 1f, 1f), "Pages added") { s ->
        val app = getApplication<Application>()
        val input = app.contentResolver.openInputStream(uri) ?: throw PdfEditException("Couldn't read that file.")
        s.appendPdf(input, library.displayName(uri))
    }

    fun extractPages(uri: Uri, pages: List<Int>) = viewModelScope.launch {
        val err = withContext(engine) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { session!!.extractPages(pages, it) }
            }.exceptionOrNull()
        }
        _events.tryEmit(EditorEvent.Message(if (err == null) "Saved ${pages.size} page${if (pages.size == 1) "" else "s"} as a new PDF" else err.message ?: "Couldn't save there."))
    }

    fun exportProtected(uri: Uri, password: String, allowPrint: Boolean, allowCopy: Boolean) = viewModelScope.launch {
        val err = withContext(engine) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { session!!.exportProtected(it, password, allowPrint, allowCopy) }
            }.exceptionOrNull()
        }
        if (err == null) { _events.tryEmit(EditorEvent.Saved); _events.tryEmit(EditorEvent.Message("Locked copy saved · AES-256")) }
        else _events.tryEmit(EditorEvent.Message((err as? PdfEditException)?.message ?: "Couldn't save the locked copy."))
    }

    /** The current version on disk (for printing). */
    fun currentFile(): File? = session?.currentFile

    /** Renders pages to JPEGs and opens the share sheet. */
    fun sharePagesAsImages(pages: List<Int>) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val intent = withContext(Dispatchers.Default) {
            runCatching {
                val app = getApplication<Application>()
                val dir = File(app.cacheDir, "share/pages").apply { deleteRecursively(); mkdirs() }
                val base = _state.value.name.removeSuffix(".pdf").ifBlank { "Page" }
                val uris = ArrayList<Uri>()
                for (p in pages.take(60)) {
                    val bmp = renderLock.withLock { renderer?.render(p, 1800) } ?: continue
                    val f = File(dir, "$base-${p + 1}.jpg")
                    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    bmp.recycle()
                    uris.add(FileProvider.getUriForFile(app, "${app.packageName}.files", f))
                }
                val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                Intent.createChooser(send.setType("image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share pages")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }.getOrNull()
        }
        _state.update { it.copy(busy = false) }
        if (intent != null) _events.tryEmit(EditorEvent.Share(intent)) else _events.tryEmit(EditorEvent.Message("Couldn't prepare the images."))
    }

    // ───────────── export ─────────────

    fun saveImage(img: ImageBox) = viewModelScope.launch {
        val ok = withContext(engine) {
            runCatching {
                val bmp = session!!.extractImage(img.pageIndex, img.id)
                val cr = getApplication<Application>().contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Retype_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Retype")
                }
                val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                cr.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.isSuccess
        }
        _events.tryEmit(EditorEvent.Message(if (ok) "Image saved to Pictures/Retype" else "Couldn't save that image."))
    }

    fun fileSize(): Long = session?.currentFile?.length() ?: 0L
    fun originalSize(): Long = session?.originalFile?.length() ?: 0L

    fun exportTo(uri: Uri) = viewModelScope.launch {
        val ok = withContext(engine) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { session!!.exportTo(it) }
            }.isSuccess
        }
        if (ok) _events.tryEmit(EditorEvent.Saved) else _events.tryEmit(EditorEvent.Message("Couldn't save there. Try another folder."))
    }

    fun overwriteOriginal() {
        val uri = library.find(docId)?.uri ?: return
        exportTo(Uri.parse(uri))
    }

    fun share() = viewModelScope.launch {
        val intent = withContext(engine) {
            runCatching {
                val app = getApplication<Application>()
                val dir = File(app.cacheDir, "share").apply { mkdirs() }
                val name = _state.value.name.ifBlank { "Document.pdf" }.let { if (it.endsWith(".pdf", true)) it else "$it.pdf" }
                val out = File(dir, name)
                out.outputStream().use { session!!.exportTo(it) }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", out)
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Share PDF",
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }.getOrNull()
        }
        if (intent != null) _events.tryEmit(EditorEvent.Share(intent)) else _events.tryEmit(EditorEvent.Message("Couldn't prepare the file."))
    }

    override fun onCleared() {
        runCatching { tts?.stop(); tts?.shutdown() }
        val s = session; val r = renderer; val o = originalRenderer
        session = null; renderer = null; originalRenderer = null
        Thread { runCatching { r?.close(); o?.close(); s?.close() } }.start()
    }

    class Factory(private val app: Application, private val docId: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = EditorViewModel(app, docId) as T
    }
}
