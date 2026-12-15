package studio.retype.ui.screens

import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.RecordVoiceOver
import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilledIconButton
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import studio.retype.pdf.NewTextStyle
import studio.retype.ui.EditMode
import studio.retype.ui.EditorEvent
import studio.retype.ui.EditorViewModel
import studio.retype.ui.LocalSharedScopes
import studio.retype.ui.Selection
import studio.retype.ui.MarkupTool
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.statusBars
import studio.retype.ui.components.Haptic
import studio.retype.ui.components.bouncyClick
import studio.retype.ui.components.rememberHaptics
import studio.retype.ui.components.shimmer
import studio.retype.ui.theme.Motion
import studio.retype.ui.theme.RetypeTheme
import kotlin.math.roundToInt
import kotlin.math.abs

@OptIn(FlowPreview::class)
@Composable
fun EditorScreen(docId: String, vm: EditorViewModel, onBack: () -> Unit, onCompare: (Int) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val context = LocalContext.current
    @Suppress("DEPRECATION") val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val density = LocalDensity.current

    var showExport by rememberSaveable { mutableStateOf(false) }
    var showPages by rememberSaveable { mutableStateOf(false) }
    var showTools by rememberSaveable { mutableStateOf(false) }
    val strict by vm.strict.collectAsState()
    var toolsTab by rememberSaveable { mutableIntStateOf(0) }
    var showSignature by rememberSaveable { mutableStateOf(false) }
    var showStamps by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingProtect by remember { mutableStateOf<Triple<String, Boolean, Boolean>?>(null) }
    var pendingExtract by remember { mutableStateOf<List<Int>>(emptyList()) }
    var draft by remember { mutableStateOf<AddDraft?>(null) }
    var pickedImage by remember { mutableStateOf<android.net.Uri?>(null) }

    // zoom
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var renderScale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        snapshotFlow { zoom }.debounce(220).collect { renderScale = it.coerceIn(1f, 2f) }
    }

    val baseName = state.name.removeSuffix(".pdf").ifBlank { "Document" }
    val extractLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null && pendingExtract.isNotEmpty()) vm.extractPages(uri, pendingExtract)
    }
    val protectLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val p = pendingProtect
        if (uri != null && p != null) vm.exportProtected(uri, p.first, p.second, p.third)
        pendingProtect = null
    }
    val appendLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) vm.appendPdf(uri) }
    val freehand by remember { derivedStateOf { state.mode == EditMode.Markup && state.markupTool.freehand } }
    val freehandNow by rememberUpdatedState(freehand)

    fun runTool(t: ToolId) {
        haptic(Haptic.Tick)
        sheet = null
        fun markup(m: MarkupTool) { vm.setMode(EditMode.Markup); vm.setMarkupTool(m) }
        when (t) {
            ToolId.EditText -> vm.setMode(EditMode.Text)
            ToolId.SelectArea -> { vm.setMode(EditMode.Text); vm.notify("Long-press the page, then drag a box or draw round the text") }
            ToolId.ReadAloud -> vm.readAloud(state.currentPage)
            ToolId.ExportText -> vm.exportText()
            ToolId.EditImages -> vm.setMode(EditMode.Image)
            ToolId.AddText -> vm.setMode(EditMode.Add)
            ToolId.FindReplace -> { toolsTab = 0; showTools = true }
            ToolId.Ocr -> vm.recognizeText()
            ToolId.SmartFields -> { toolsTab = 1; showTools = true }
            ToolId.Highlight -> markup(MarkupTool.Highlight)
            ToolId.Underline -> markup(MarkupTool.Underline)
            ToolId.Strike -> markup(MarkupTool.Strike)
            ToolId.Pen -> markup(MarkupTool.Pen)
            ToolId.Marker -> markup(MarkupTool.Marker)
            ToolId.FillForm -> { vm.loadForm(); sheet = "form" }
            ToolId.Sign -> { vm.setMode(EditMode.Add); showSignature = true }
            ToolId.Stamp -> { vm.setMode(EditMode.Add); showStamps = true }
            ToolId.Organize -> showPages = true
            ToolId.InsertBlank -> vm.insertBlank(state.currentPage)
            ToolId.Duplicate -> vm.duplicatePage(state.currentPage)
            ToolId.AppendPdf -> appendLauncher.launch("application/pdf")
            ToolId.Extract -> sheet = "extract"
            ToolId.PageNumbers -> sheet = "numbers"
            ToolId.Watermark -> sheet = "watermark"
            ToolId.Redact -> vm.setMode(EditMode.Redact)
            ToolId.Protect -> sheet = "protect"
            ToolId.Compress -> sheet = "compress"
            ToolId.Contents -> { vm.loadOutline(); sheet = "contents" }
            ToolId.Properties -> { vm.loadInfo(); sheet = "props" }
            ToolId.Print -> vm.currentFile()?.let { f ->
                runCatching { printPdf(context, f, "$baseName.pdf") }.onFailure { scope.launch { snackbar.showSnackbar("Printing isn't available on this device.") } }
            }
            ToolId.ShareImages -> sheet = "images"
            ToolId.SaveShare -> showExport = true
            ToolId.Compare -> if (state.edits > 0) onCompare(state.currentPage) else scope.launch { snackbar.showSnackbar("No changes yet to compare.") }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) pickedImage = uri }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is EditorEvent.Message -> {
                    if (e.undo) haptic(Haptic.Confirm)
                    val r = snackbar.showSnackbar(e.text, actionLabel = if (e.undo) "Undo" else null, duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.undo()
                }
                is EditorEvent.Share -> try { context.startActivity(e.intent) } catch (_: ActivityNotFoundException) {}
                EditorEvent.Saved -> haptic(Haptic.Confirm)
            }
        }
    }

    // Track the page in view.
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex + if (list.firstVisibleItemScrollOffset > 300) 1 else 0 }
            .collect { vm.setCurrentPage(it.coerceAtMost((state.pageCount - 1).coerceAtLeast(0))) }
    }
    val scrolling by remember { derivedStateOf { list.isScrollInProgress } }

    // Back peels away layers: selection → mode → leave.
    val zoomed by remember { derivedStateOf { zoom > 1.01f } }
    BackHandler(enabled = state.selection != null || zoomed || state.ink.isNotEmpty()) {
        when {
            state.selection != null -> { vm.select(null); draft = null }
            state.ink.isNotEmpty() -> vm.undoStroke()
            else -> { zoom = 1f; panX = 0f }
        }
    }

    val statusTop = WindowInsets.statusBars.getTop(density)
    // Bring a newly selected line above the edit panel.
    LaunchedEffect(state.selection) {
        val sel = state.selection ?: return@LaunchedEffect
        if (zoom > 1.01f) return@LaunchedEffect
        if (list.layoutInfo.visibleItemsInfo.none { it.index == sel.pageIndex }) list.animateScrollToItem(sel.pageIndex)
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == sel.pageIndex } ?: return@LaunchedEffect
        val selTop = item.offset + sel.bounds.top * item.size
        // Park the line just under the top bar, so the edit panel + keyboard never cover it.
        val desired = statusTop + with(density) { 96.dp.toPx() }
        val delta = selTop - desired
        if (abs(delta) > 24f) list.animateScrollBy(delta, spring(.9f, 260f))
    }

    Box(Modifier.fillMaxSize().background(RetypeTheme.colors.canvas)) {
        if (state.needsPassword) {
            LockedState(state.passwordError, state.loading, onUnlock = vm::unlock, onBack = onBack)
        } else if (state.loading) {
            LoadingPages()
        } else if (state.error != null) {
            ErrorState(state.error!!, onBack)
        } else {
            val shared = LocalSharedScopes.current
            LazyColumn(
                state = list,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            do {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = ev.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    // two fingers: pinch to zoom, drag to scroll (also how you scroll while drawing)
                                    list.dispatchRawDelta(-ev.calculatePan().y / zoom)
                                    val z = ev.calculateZoom()
                                    val c = ev.calculateCentroid()
                                    val newZoom = (zoom * z).coerceIn(1f, 4f)
                                    val w = size.width.toFloat()
                                    // keep the pinch centre under the fingers horizontally
                                    panX = ((panX - (c.x - w / 2f)) * (newZoom / zoom) + (c.x - w / 2f) + ev.calculatePan().x)
                                    zoom = newZoom
                                    val maxPan = (w * (zoom - 1f)) / 2f
                                    panX = panX.coerceIn(-maxPan, maxPan)
                                    ev.changes.forEach { it.consume() }
                                } else if (pressed == 1 && zoom > 1.01f && !freehandNow) {
                                    val w = size.width.toFloat()
                                    val maxPan = (w * (zoom - 1f)) / 2f
                                    panX = (panX + ev.calculatePan().x).coerceIn(-maxPan, maxPan)
                                }
                            } while (ev.changes.any { it.pressed })
                            if (zoom < 1.05f) { zoom = 1f; panX = 0f }
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom; scaleY = zoom; translationX = panX
                        transformOrigin = TransformOrigin(.5f, .3f)
                    },
                contentPadding = PaddingValues(
                    top = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + 76.dp,
                    bottom = 180.dp, start = 18.dp, end = 18.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(state.aspects, key = { i, _ -> "p$i" }, contentType = { _, _ -> "page" }) { i, aspect ->
                    val sharedMod = if (i == 0 && shared != null) with(shared.shared) {
                        Modifier.sharedElement(rememberSharedContentState("page-$docId-0"), shared.visibility,
                            boundsTransform = { _, _ -> spring(.86f, 300f) })
                    } else Modifier
                    val pageSel = state.selection?.takeIf { it.pageIndex == i }
                    val ui = PageUi(
                        index = i, aspect = aspect, widthPt = state.widthsPt.getOrElse(i) { 595 }, version = state.version,
                        model = state.pages[i], mode = state.mode, selection = pageSel, busy = state.busy,
                        busyBounds = state.busyBounds?.takeIf { it.first == i }?.second,
                        flash = state.flash?.takeIf { it.pageIndex == i },
                        draft = if (pageSel is Selection.NewText) draft else null,
                        markupTool = state.markupTool, markupColor = state.markupColor,
                        ink = if (state.ink.isEmpty()) emptyList() else state.ink.filter { it.first == i }.map { it.second },
                    )
                    PageView(
                        ui = ui,
                        vm = vm,
                        renderScale = renderScale,
                        modifier = Modifier.widthIn(max = 720.dp).then(sharedMod),
                        onTap = { sel ->
                            if (sel != null) haptic(Haptic.Tick)
                            if (sel is Selection.NewText) draft = draft ?: AddDraft("", NewTextStyle())
                            else draft = null
                            vm.select(sel)
                        },
                        onMove = { run, dx, dy -> haptic(Haptic.Confirm); vm.moveText(run, dx, dy) },
                        onMarkRun = { run -> haptic(Haptic.Confirm); vm.markupRun(run) },
                        onMarkArea = { p, r -> haptic(Haptic.Confirm); vm.markupArea(p, r) },
                        onStroke = { p, pts -> vm.addStroke(p, pts) },
                        onAreaStart = { haptic(Haptic.Long) },
                        onEmptyArea = { vm.notify("No editable text inside that shape") },
                        onPlaceChange = vm::updatePlace,
                    )
                }
            }
        }

        TopBar(
            title = state.name.removeSuffix(".pdf"), edits = state.edits,
            canUndo = state.canUndo && !state.busy, canRedo = state.canRedo && !state.busy,
            onBack = onBack, onUndo = { haptic(Haptic.Tick); vm.undo() }, onRedo = { haptic(Haptic.Tick); vm.redo() },
            onTools = { sheet = "hub" },
        )
        // Paper strip under the gesture bar so docked panels meet the screen edge.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        )

        // Page counter that appears while scrolling.
        AnimatedVisibility(
            visible = scrolling && state.pageCount > 1,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(400, 500)),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
        ) {
            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                Text("${state.currentPage + 1} / ${state.pageCount}", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
        }

        // Bottom: contextual panel or the mode toolbar.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val sel = state.selection
            // One shared slot above the panel: messages win over hints, nothing ever stacks or covers the page.
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp), contentAlignment = Alignment.BottomCenter) {
                val hintKey = if (sel == null && state.ink.isEmpty()) state.mode to (if (state.mode == EditMode.Markup) state.markupTool else null) else null
                var hintVisible by remember { mutableStateOf(false) }
                LaunchedEffect(hintKey) {
                    hintVisible = hintKey != null
                    if (hintKey != null) { kotlinx.coroutines.delay(3200); hintVisible = false }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = hintVisible && !scrolling && snackbar.currentSnackbarData == null && hintKey != null,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(260)),
                ) { hintKey?.let { (m, t) -> ModeHint(m, t) } }
                androidx.compose.animation.AnimatedVisibility(state.speaking != null && sel == null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
                    ReadingBar(page = (state.speaking ?: 0) + 1, onStop = { vm.readAloud(state.speaking ?: 0) })
                }
                SnackbarHost(snackbar)
            }
            AnimatedContent(
                targetState = when (sel) {
                    is Selection.Text -> "text-${sel.run.pageIndex}-${sel.run.id}"
                    is Selection.Image -> "image"
                    is Selection.NewText -> "add"
                    is Selection.Area -> "area"
                    is Selection.Place -> "place"
                    is Selection.Block -> "block-${sel.pageIndex}-${sel.runs.joinToString(",") { it.id.toString() }}"
                    null -> if (state.ink.isNotEmpty()) "ink" else "toolbar"
                },
                transitionSpec = {
                    (slideInVertically(tween(200, easing = studio.retype.ui.theme.Motion.EmphasizedDecelerate)) { it / 4 } + fadeIn(tween(160))) togetherWith
                        fadeOut(tween(100))
                },
                label = "bottom",
            ) { key ->
                when {
                    key.startsWith("text") && sel is Selection.Text -> TextEditPanel(
                        run = sel.run, report = state.report, busy = state.busy, strict = strict,
                        onStrict = vm::setStrict,
                        onPreview = { t, fit, ov -> vm.preview(sel.run, t, fit, ov) },
                        onApply = { t, fit, ov, force -> vm.replaceText(sel.run, t, fit, ov, force) },
                        paragraph = state.paragraph,
                        onPreviewParagraph = { t -> vm.previewParagraph(state.paragraph, t) },
                        onApplyParagraph = { t, force -> vm.reflowParagraph(state.paragraph, t, force) },
                        onDelete = { vm.deleteText(sel.run) },
                        onClose = { vm.select(null) },
                    )
                    key.startsWith("block") && sel is Selection.Block -> BlockEditPanel(
                        block = sel, report = state.report, busy = state.busy, strict = strict,
                        onPreview = { t -> vm.previewArea(sel, t) },
                        onApply = { t, force -> vm.replaceArea(sel, t, force) },
                        onCopy = { t -> clipboard.setText(androidx.compose.ui.text.AnnotatedString(t)); vm.notify("Copied ${sel.runs.size} line${if (sel.runs.size == 1) "" else "s"}") },
                        onClose = { vm.select(null) },
                    )
                    key == "image" && sel is Selection.Image -> ImageActionBar(
                        image = sel.image,
                        busy = state.busy,
                        onReplace = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onRemove = { vm.removeImage(sel.image) },
                        onSave = { vm.saveImage(sel.image) },
                        onClose = { vm.select(null) },
                    )
                    key == "add" && sel is Selection.NewText -> AddTextPanel(
                        draft = draft ?: AddDraft("", NewTextStyle()),
                        busy = state.busy,
                        onChange = { draft = it },
                        onApply = {
                            val d = draft ?: return@AddTextPanel
                            vm.addText(sel.pageIndex, sel.x, sel.y, d.text, d.style); draft = null
                        },
                        onClose = { vm.select(null); draft = null },
                    )
                    key == "area" && sel is Selection.Area -> RedactPanel(
                        busy = state.busy,
                        onRedact = { bar -> vm.redactArea(sel, bar) },
                        onCancel = { vm.select(null) },
                    )
                    key == "place" && sel is Selection.Place -> PlacePanel(
                        label = sel.label, busy = state.busy,
                        onPlace = { vm.commitPlace() },
                        onCancel = { vm.select(null) },
                    )
                    key == "ink" -> InkPanel(
                        strokes = state.ink.size, busy = state.busy,
                        onUndo = { haptic(Haptic.Tick); vm.undoStroke() },
                        onClear = { vm.clearInk() },
                        onDone = { vm.commitInk() },
                    )
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        if (state.mode == EditMode.Markup) MarkupChooser(
                            state.markupTool, state.markupColor,
                            onTool = { haptic(Haptic.Tick); vm.setMarkupTool(it) },
                            onColor = { haptic(Haptic.Tick); vm.setMarkupColor(it) },
                        ) else if (state.mode == EditMode.Add) AddChooser { k ->
                            haptic(Haptic.Tick)
                            when (k) {
                                AddKind.Text -> scope.launch { snackbar.showSnackbar("Tap where the new text should start") }
                                AddKind.Signature -> showSignature = true
                                AddKind.Stamp -> showStamps = true
                            }
                        }
                        EditDock(
                            mode = state.mode, edits = state.edits,
                            onSelect = { m -> haptic(Haptic.Tick); vm.setMode(m) },
                            onSave = { showExport = true },
                        )
                    }
                }
            }
        }

    }

    if (sheet != null) {
        val skip = sheet != "hub" && sheet != "form" && sheet != "contents"
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            when (sheet) {
                "hub" -> ToolsHubSheet(state.hasForm, ::runTool)
                "form" -> FormSheet(state.form, state.busy) { values, flatten ->
                    if (values.isEmpty() && !flatten) sheet = null else { sheet = null; vm.fillForm(values, flatten) }
                }
                "contents" -> ContentsSheet(state.outline, state.pageCount, state.currentPage) { p ->
                    sheet = null; scope.launch { list.animateScrollToItem(p) }
                }
                "watermark" -> WatermarkSheet(state.busy) { t, c, o, d, sc -> sheet = null; vm.watermark(t, c, o, d, sc) }
                "numbers" -> PageNumbersSheet(state.pageCount, state.busy) { f, pos, sz, st, skipFirst -> sheet = null; vm.pageNumbers(f, pos, sz, st, skipFirst) }
                "compress" -> CompressSheet(remember(state.version) { vm.fileSize() }, state.busy) { l -> sheet = null; vm.compress(l) }
                "props" -> PropertiesSheet(state.info, state.busy) { t, a, su, k -> sheet = null; vm.setInfo(t, a, su, k) }
                "protect" -> ProtectSheet { pw, print, copy ->
                    sheet = null
                    pendingProtect = Triple(pw, print, copy)
                    protectLauncher.launch("$baseName (locked).pdf")
                }
                "extract" -> PageRangeSheet("Extract pages", "Save as new PDF", state.pageCount, state.currentPage) { pages ->
                    sheet = null
                    pendingExtract = pages
                    extractLauncher.launch("$baseName – pages.pdf")
                }
                "images" -> PageRangeSheet("Pages as images", "Share", state.pageCount, state.currentPage) { pages ->
                    sheet = null; vm.sharePagesAsImages(pages)
                }
                else -> Spacer(Modifier.height(1.dp))
            }
            if (skip) Spacer(Modifier.navigationBarsPadding())
        }
    }

    if (showExport) {
        ModalBottomSheet(onDismissRequest = { showExport = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ExportSheet(state, vm, onDone = { showExport = false })
        }
    }
    if (showTools) {
        ModalBottomSheet(onDismissRequest = { showTools = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ToolsSheet(state, vm, toolsTab, onJump = { run -> showTools = false; vm.jumpTo(run) }, onDone = { showTools = false })
        }
    }
    if (showSignature) {
        ModalBottomSheet(onDismissRequest = { showSignature = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            SignatureSheet(state.signature) { bmp, keep ->
                showSignature = false
                if (keep) vm.saveSignature(bmp)
                vm.startPlacement(bmp, "Signature")
            }
        }
    }
    if (showStamps) {
        ModalBottomSheet(onDismissRequest = { showStamps = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            StampSheet { bmp, label -> showStamps = false; vm.startPlacement(bmp, label) }
        }
    }
    if (showPages) {
        ModalBottomSheet(onDismissRequest = { showPages = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            PagesSheet(state, vm, onJump = { p ->
                showPages = false
                scope.launch { list.animateScrollToItem(p) }
            })
        }
    }
    pickedImage?.let { uri ->
        val sel = state.selection as? Selection.Image
        if (sel == null) { pickedImage = null } else {
            ModalBottomSheet(onDismissRequest = { pickedImage = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                ReplaceImageSheet(uri, sel.image, state, onApply = { fit ->
                    pickedImage = null
                    vm.replaceImage(sel.image, uri, fit)
                })
            }
        }
    }
}

@Composable
internal fun TopBar(
    title: String, edits: Int, canUndo: Boolean, canRedo: Boolean,
    onBack: () -> Unit, onUndo: () -> Unit, onRedo: () -> Unit, onTools: () -> Unit,
) {
    // Flat booklet header: name of the document, how many corrections, history and tools. A ruled line closes it.
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        Row(Modifier.height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                AnimatedContent(edits, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "edits") { n ->
                    Text(
                        if (n == 0) "No corrections yet" else "$n correction${if (n == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (n == 0) MaterialTheme.colorScheme.onSurfaceVariant else RetypeTheme.colors.margin,
                    )
                }
            }
            IconButton(onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, "Undo") }
            IconButton(onClick = onRedo, enabled = canRedo) { Icon(Icons.AutoMirrored.Rounded.Redo, "Redo") }
            IconButton(onClick = onTools) { Icon(Icons.Rounded.Apps, "All tools") }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }
}

private data class ModeItem(val mode: EditMode, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val modeItems = listOf(
    ModeItem(EditMode.Text, Icons.Rounded.TextFields),
    ModeItem(EditMode.Image, Icons.Rounded.Image),
    ModeItem(EditMode.Add, Icons.Rounded.AddComment),
    ModeItem(EditMode.Markup, Icons.Rounded.BorderColor),
)

/** Docked footer: four labelled modes, the current one underlined in ink, and Save. */
@Composable
internal fun EditDock(mode: EditMode, edits: Int, onSelect: (EditMode) -> Unit, onSave: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            modeItems.forEach { item ->
                val selected = item.mode == mode
                val tint by androidx.compose.animation.animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, tween(150), label = "t")
                val line by animateFloatAsState(if (selected) 1f else 0f, tween(150), label = "u")
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(role = androidx.compose.ui.semantics.Role.Tab) { onSelect(item.mode) }
                        .semantics { this.selected = selected },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, null, tint = tint, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(item.mode.label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(24.dp).height(2.dp).graphicsLayer { scaleX = line; alpha = line }.background(MaterialTheme.colorScheme.primary))
                }
            }
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.Button(
                onClick = onSave, shape = RoundedCornerShape(6.dp), modifier = Modifier.height(44.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Text(if (edits > 0) "Save" else "Share")
            }
        }
    }
}

@Composable
private fun ModeHint(mode: EditMode, tool: MarkupTool? = null) {
    AnimatedContent(mode to tool, transitionSpec = { fadeIn(tween(200, 80)) togetherWith fadeOut(tween(100)) }, label = "hint") { (m, t) ->
        val text = when (m) {
            EditMode.Markup -> when {
                t?.freehand == true -> "Draw with one finger · two fingers scroll"
                else -> "Tap a line to ${t?.label?.lowercase() ?: "mark"} it · long-press & drag for an area"
            }
            EditMode.Text -> "Tap a line to retype it · long-press & drag to select an area"
            EditMode.Image -> "Tap an image to replace, remove or save it"
            EditMode.Add -> "Tap where the new text should start"
            EditMode.Redact -> "Tap a line, or long-press and drag over an area"
            EditMode.Pages -> "Reorder, rotate or delete pages"
        }
        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
            Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Shown while a page is read aloud: what's playing and a way to stop it. */
@Composable
private fun ReadingBar(page: Int, onStop: () -> Unit) {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.RecordVoiceOver, null, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Reading page $page aloud", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(6.dp))
            TextButton(onClick = onStop, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)) { Text("Stop") }
        }
    }
}

@Composable
private fun LoadingPages() {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 90.dp, start = 18.dp, end = 18.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(2) {
            Box(Modifier.fillMaxWidth().height(460.dp).shadow(8.dp, RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Color.White)
                .shimmer(MaterialTheme.colorScheme.primary.copy(alpha = .12f)))
        }
    }
}

@Composable
private fun ErrorState(message: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Can't open this one", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBack, shape = RoundedCornerShape(6.dp)) { Text("Back to library") }
    }
}

@Composable
internal fun BusyButton(text: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val w by animateDpAsState(if (busy) 52.dp else 132.dp, Motion.spatial(), label = "busyW")
    Button(
        onClick = onClick, enabled = enabled && !busy, shape = RoundedCornerShape(6.dp),
        modifier = Modifier.height(52.dp).width(w),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(disabledContainerColor = if (busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = .12f)),
    ) {
        AnimatedContent(busy, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) }, label = "busy") { b ->
            if (b) CircularProgressIndicator(Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.5.dp)
            else Text(text, maxLines = 1)
        }
    }
}
