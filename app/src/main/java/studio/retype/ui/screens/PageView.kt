package studio.retype.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import kotlinx.coroutines.launch
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.positionChange
import studio.retype.pdf.TextRun
import studio.retype.ui.theme.Ember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.retype.pdf.FontStyleChoice
import studio.retype.pdf.NRect
import studio.retype.pdf.NewTextStyle
import studio.retype.pdf.PageModel
import studio.retype.ui.EditMode
import studio.retype.ui.Flash
import studio.retype.ui.MarkupTool
import studio.retype.ui.deepInk
import studio.retype.pdf.InkStroke
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import studio.retype.ui.EditorViewModel
import studio.retype.ui.Selection
import studio.retype.ui.components.shimmer
import studio.retype.ui.theme.Motion
import studio.retype.ui.theme.RetypeTheme
import kotlin.math.roundToInt

/** Draft of text being added, drawn live on the page before it's committed. */
data class AddDraft(val text: String, val style: NewTextStyle)

/**
 * Everything one page needs, already narrowed to that page. Pages only recompose when *their*
 * slice changes — scrolling, typing in a panel or editing another page leaves them alone.
 */
@Immutable
data class PageUi(
    val index: Int,
    val aspect: Float,
    val widthPt: Int,
    val version: Int,
    val model: PageModel?,
    val mode: EditMode,
    val selection: Selection?,
    val busy: Boolean,
    val busyBounds: NRect?,
    val flash: Flash?,
    val draft: AddDraft?,
    val markupTool: MarkupTool,
    val markupColor: Int,
    val ink: List<InkStroke>,
)

@Composable
fun PageView(
    ui: PageUi,
    vm: EditorViewModel,
    renderScale: Float,
    modifier: Modifier = Modifier,
    onTap: (Selection?) -> Unit,
    onMove: (TextRun, Float, Float) -> Unit = { _, _, _ -> },
    onPlaceChange: (NRect) -> Unit = {},
    onMarkRun: (TextRun) -> Unit = {},
    onMarkArea: (Int, NRect) -> Unit = { _, _ -> },
    onStroke: (Int, FloatArray) -> Unit = { _, _ -> },
    onEmptyArea: () -> Unit = {},
    onAreaStart: () -> Unit = {},
) {
    val index = ui.index
    val model = ui.model
    LaunchedEffect(index, ui.version) { vm.ensurePage(index) }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .aspectRatio(ui.aspect)
            .shadow(14.dp, RoundedCornerShape(3.dp), ambientColor = RetypeTheme.colors.paperShadow, spotColor = RetypeTheme.colors.paperShadow)
            .clip(RoundedCornerShape(3.dp))
            .background(Color.White),
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val target = (widthPx * renderScale).roundToInt().coerceAtMost(2600)

        // Keep showing the last bitmap until the sharper / newer one is ready, then cross-fade.
        var bitmap by remember { mutableStateOf<Pair<Int, Bitmap>?>(null) }
        LaunchedEffect(ui.version, target) {
            vm.render(index, target, ui.version)?.let { it.prepareToDraw(); bitmap = ui.version to it }
        }
        Crossfade(bitmap, animationSpec = tween(240, easing = Motion.Emphasized), label = "page$index") { b ->
            if (b != null) Image(b.second.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            else Box(Modifier.fillMaxSize().shimmer(MaterialTheme.colorScheme.primary.copy(alpha = .12f)))
        }

        var dragOffset by remember { mutableStateOf(Offset.Zero) }
        var areaDraft by remember { mutableStateOf<Rect?>(null) }
        val live = remember { LiveStroke() }
        val pageImage = remember(bitmap) { bitmap?.second?.asImageBitmap() }

        Overlay(ui, widthPx, heightPx, pageImage, { dragOffset }, areaDraft, live)
        // Box / lasso selection in Text mode: the shape being drawn and the lines it has caught so far.
        val lasso = remember { mutableStateListOf<Offset>() }
        BlockOverlay(ui, lasso)

        val freehand = ui.mode == EditMode.Markup && ui.markupTool.freehand
        val areaMode = ui.mode == EditMode.Redact || (ui.mode == EditMode.Markup && !ui.markupTool.freehand)
        Box(
            Modifier.fillMaxSize()
                // Drag a selected line to move it.
                .pointerInput(ui.mode, ui.selection, ui.busy) {
                    val sel = ui.selection as? Selection.Text
                    if (ui.mode != EditMode.Text || sel == null || !sel.run.editable || ui.busy) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = 10.dp.toPx() / size.width
                        if (!sel.run.bounds.contains(down.position.x / size.width, down.position.y / size.height, slop)) return@awaitEachGesture
                        val start = awaitTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
                        var total = start.position - down.position
                        dragOffset = total
                        drag(start.id) { c -> total += c.positionChange(); dragOffset = total; c.consume() }
                        if (total.getDistance() > 6f) onMove(sel.run, total.x / size.width, total.y / size.height)
                        dragOffset = Offset.Zero
                    }
                }
                // Pen & marker: one finger draws, two fingers scroll / zoom (handled by the list).
                .pointerInput(freehand, ui.busy) {
                    if (!freehand || ui.busy) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        live.start(down.position.x / size.width, down.position.y / size.height)
                        var cancelled = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.count { it.pressed } >= 2) { cancelled = true; break }
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            if (c.positionChange() != Offset.Zero) {
                                live.add(c.position.x / size.width, c.position.y / size.height, 1.5f / size.width)
                                c.consume()
                            }
                        }
                        val pts = live.finish()
                        if (!cancelled && pts != null) onStroke(index, pts)
                    }
                }
                // Text mode: long-press, then drag a box (straight drag) or draw round the text (lasso).
                .pointerInput(ui.mode, model, ui.busy, ui.selection) {
                    if (ui.mode != EditMode.Text || ui.busy || model == null) return@pointerInput
                    var ignore = false
                    detectDragGesturesAfterLongPress(
                        onDragStart = { p ->
                            val sel = ui.selection as? Selection.Text
                            ignore = sel != null && sel.run.bounds.contains(p.x / size.width, p.y / size.height, 0f)
                            if (!ignore) { onAreaStart(); lasso.clear(); lasso.add(p) }
                        },
                        onDrag = { c, _ ->
                            if (!ignore) {
                                val last = lasso.lastOrNull()
                                if (last == null || (c.position - last).getDistance() > 3f) lasso.add(c.position)
                                c.consume()
                            }
                        },
                        onDragEnd = {
                            if (!ignore && lasso.size >= 2) {
                                val shape = areaShape(lasso.toList(), size.width.toFloat(), size.height.toFloat())
                                val runs = runsInside(model.runs, shape)
                                if (runs.isEmpty()) onEmptyArea()
                                else onTap(Selection.Block(index, runs, shape.flatMap { listOf(it.x, it.y) }))
                            }
                            lasso.clear()
                        },
                        onDragCancel = { lasso.clear() },
                    )
                }
                // Long-press and drag to mark an area (redact / highlight).
                .pointerInput(areaMode, ui.busy) {
                    if (!areaMode || ui.busy) return@pointerInput
                    var from = Offset.Zero
                    detectDragGesturesAfterLongPress(
                        onDragStart = { from = it; areaDraft = Rect(it, it) },
                        onDrag = { c, _ ->
                            val p = c.position
                            areaDraft = Rect(minOf(from.x, p.x), minOf(from.y, p.y), maxOf(from.x, p.x), maxOf(from.y, p.y))
                            c.consume()
                        },
                        onDragEnd = {
                            areaDraft?.let { r ->
                                if (r.width > 8f && r.height > 8f) {
                                    val n = NRect((r.left / size.width).coerceIn(0f, 1f), (r.top / size.height).coerceIn(0f, 1f),
                                        (r.right / size.width).coerceIn(0f, 1f), (r.bottom / size.height).coerceIn(0f, 1f))
                                    if (ui.mode == EditMode.Markup) onMarkArea(index, n) else onTap(Selection.Area(index, n))
                                }
                            }
                            areaDraft = null
                        },
                        onDragCancel = { areaDraft = null },
                    )
                }
                .pointerInput(ui.mode, model, ui.busy, freehand) {
                    if (freehand) return@pointerInput
                    detectTapGestures { o ->
                        if (ui.busy) return@detectTapGestures
                        val nx = o.x / size.width; val ny = o.y / size.height
                        val slop = 6.dp.toPx() / size.width
                        fun runAt() = model?.runs?.filter { it.bounds.contains(nx, ny, slop) }?.minByOrNull { it.bounds.width * it.bounds.height }
                        fun imageAt() = model?.images?.filter { it.bounds.contains(nx, ny, slop) }?.minByOrNull { it.bounds.width * it.bounds.height }
                        when (ui.mode) {
                            EditMode.Text -> onTap(runAt()?.takeIf { !it.ocr }?.let { Selection.Text(it) })
                            EditMode.Image -> onTap(imageAt()?.let { Selection.Image(it) })
                            EditMode.Add -> onTap(Selection.NewText(index, nx.coerceIn(0f, .95f), ny.coerceIn(0f, .97f)))
                            EditMode.Markup -> runAt()?.let(onMarkRun)
                            EditMode.Redact -> {
                                val b = runAt()?.bounds?.let { NRect(it.left - .004f, it.top - .003f, it.right + .004f, it.bottom + .003f) } ?: imageAt()?.bounds
                                onTap(b?.let { Selection.Area(index, it) })
                            }
                            EditMode.Pages -> onTap(null)
                        }
                    }
                },
        )

        (ui.selection as? Selection.Place)?.let { place ->
            PlaceBox(place, widthPx, heightPx, onPlaceChange)
        }
    }
}

/** The stroke under the finger. Points live outside snapshot state; [tick] invalidates only the draw. */
@Stable
class LiveStroke {
    private val pts = ArrayList<Float>(256)
    var tick by mutableIntStateOf(0)
        private set
    val active get() = pts.isNotEmpty()

    fun start(x: Float, y: Float) { pts.clear(); pts.add(x); pts.add(y); tick++ }
    fun add(x: Float, y: Float, minStep: Float) {
        val n = pts.size
        if (n >= 2 && kotlin.math.hypot(x - pts[n - 2], y - pts[n - 1]) < minStep) return
        pts.add(x); pts.add(y); tick++
    }
    fun finish(): FloatArray? {
        val out = if (pts.size >= 2) pts.toFloatArray() else null
        pts.clear(); tick++
        return out
    }
    fun snapshot(): FloatArray = pts.toFloatArray()
}

/** The signature / stamp being positioned: drag to move, corner handle to resize (aspect locked). */
@Composable
private fun PlaceBox(place: Selection.Place, w: Float, h: Float, onChange: (NRect) -> Unit) {
    val density = LocalDensity.current
    val b = place.bounds
    val current by androidx.compose.runtime.rememberUpdatedState(b)
    val img = remember(place.bitmap) { place.bitmap.asImageBitmap() }
    val sel = RetypeTheme.colors.selection
    Box(
        Modifier
            .offset { IntOffset((b.left * w).roundToInt(), (b.top * h).roundToInt()) }
            .size(with(density) { (b.width * w).toDp() }, with(density) { (b.height * h).toDp() })
            .pointerInput(Unit) {
                detectDragGestures { c, d ->
                    c.consume()
                    val r = current
                    onChange(clampRect(r.left + d.x / w, r.top + d.y / h, r.width, r.height))
                }
            },
    ) {
        Image(img, place.label, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize()) {
            drawRect(sel, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
        }
        Box(
            Modifier.align(Alignment.BottomEnd).offset(12.dp, 12.dp).size(30.dp)
                .shadow(4.dp, androidx.compose.foundation.shape.CircleShape)
                .background(Color.White, androidx.compose.foundation.shape.CircleShape)
                .border(3.dp, sel, androidx.compose.foundation.shape.CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { c, d ->
                        c.consume()
                        val r = current
                        val aspect = r.height / r.width
                        val nw = (r.width + d.x / w).coerceIn(.05f, 1f)
                        onChange(clampRect(r.left, r.top, nw, nw * aspect))
                    }
                },
        )
    }
}

@Composable
private fun Overlay(
    ui: PageUi, w: Float, h: Float,
    pageImage: androidx.compose.ui.graphics.ImageBitmap?, dragOffset: () -> Offset, areaDraft: Rect?, live: LiveStroke,
) {
    val c = RetypeTheme.colors
    val index = ui.index
    val model = ui.model
    val sel = ui.selection
    val mode = ui.mode
    val draft = ui.draft

    // "Scan" reveal: when a mode starts, outlines sweep in from the top of the page.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(mode, model != null) {
        reveal.snapTo(0f)
        reveal.animateTo(1.15f, tween(650, easing = Motion.EmphasizedDecelerate))
    }

    // Selection glides between targets instead of jumping.
    val selRect = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val selAlpha = remember { Animatable(0f) }
    LaunchedEffect(sel) {
        if (sel != null && sel !is Selection.NewText && sel !is Selection.Place) {
            val r = sel.bounds.toRect(w, h)
            if (selAlpha.value < .05f) selRect.snapTo(r.inflate(10f))
            kotlinx.coroutines.coroutineScope {
                launch { selRect.animateTo(r, Motion.rectSpatial) }
                launch { selAlpha.animateTo(1f, tween(160)) }
            }
        } else selAlpha.animateTo(0f, tween(140))
    }

    // Flash after an edit lands.
    val flash = remember { Animatable(0f) }
    val flashInfo = ui.flash
    LaunchedEffect(flashInfo?.token) {
        if (flashInfo != null) { flash.snapTo(1f); flash.animateTo(0f, tween(900, easing = Motion.Emphasized)) }
    }

    // Only pages that actually show a pulse pay for a running animation.
    val pulse: State<Float>? = if (sel is Selection.NewText || ui.busyBounds != null) {
        rememberInfiniteTransition(label = "pulse")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p")
    } else null

    // Pending ink (not yet written into the PDF) plus the stroke under the finger.
    val inkColors = remember(ui.ink) { ui.ink.map { Color(0xFF000000.toInt() or it.color).copy(alpha = it.alpha) } }

    Canvas(Modifier.fillMaxSize()) {
        val p = pulse?.value ?: 0f
        val sweep = reveal.value
        // sweep line
        if (sweep < 1.1f && (mode == EditMode.Text || mode == EditMode.Image || (mode == EditMode.Markup && !ui.markupTool.freehand)) && model != null) {
            val y = sweep * size.height
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, c.selection.copy(alpha = .18f), Color.Transparent), startY = y - 60f, endY = y + 6f),
                topLeft = Offset(0f, y - 60f), size = Size(size.width, 66f),
            )
        }
        when (mode) {
            EditMode.Markup -> if (!ui.markupTool.freehand) model?.runs?.forEach { r ->
                val vis = ((sweep * size.height - r.bounds.top * size.height) / 80f).coerceIn(0f, 1f)
                if (vis <= 0f) return@forEach
                val rect = r.bounds.toRect(size.width, size.height).inflate(2f)
                drawRoundRect(Color(0xFF000000.toInt() or ui.markupColor).copy(alpha = .16f * vis), rect.topLeft, rect.size, CornerRadius(3f))
            }
            EditMode.Text -> model?.runs?.forEach { r ->
                if (r.ocr) return@forEach
                val vis = ((sweep * size.height - r.bounds.top * size.height) / 80f).coerceIn(0f, 1f)
                if (vis <= 0f) return@forEach
                val rect = r.bounds.toRect(size.width, size.height).inflate(2f)
                if (r.editable) {
                    drawRoundRect(c.selectionFill, rect.topLeft, rect.size, CornerRadius(4f), alpha = vis)
                } else {
                    drawRoundRect(Color.Gray.copy(alpha = .5f), rect.topLeft, rect.size, CornerRadius(4f),
                        style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))), alpha = vis)
                }
            }
            EditMode.Redact -> model?.runs?.forEach { r ->
                val vis = ((sweep * size.height - r.bounds.top * size.height) / 80f).coerceIn(0f, 1f)
                val rect = r.bounds.toRect(size.width, size.height).inflate(2f)
                drawRoundRect(Color.Black.copy(alpha = .06f * vis), rect.topLeft, rect.size, CornerRadius(3f))
            }
            EditMode.Image -> model?.images?.forEach { im ->
                val vis = ((sweep * size.height - im.bounds.top * size.height) / 120f).coerceIn(0f, 1f)
                val rect = im.bounds.toRect(size.width, size.height)
                drawRect(c.selection.copy(alpha = .10f * vis), rect.topLeft, rect.size)
                cornerTicks(rect, c.selection.copy(alpha = vis), 18f, 3f)
            }
            else -> {}
        }

        // selection
        if (selAlpha.value > 0.01f) {
            val r = selRect.value.inflate(4f)
            drawRoundRect(c.selection.copy(alpha = .10f * selAlpha.value), r.topLeft, r.size, CornerRadius(8f))
            drawRoundRect(c.selection.copy(alpha = .25f * selAlpha.value), r.topLeft.minus(Offset(3f, 3f)), Size(r.width + 6f, r.height + 6f), CornerRadius(10f), style = Stroke(6f))
            drawRoundRect(c.selection.copy(alpha = selAlpha.value), r.topLeft, r.size, CornerRadius(8f), style = Stroke(2.5f))
            if (mode == EditMode.Image) {
                listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach {
                    drawCircle(Color.White, 9f * selAlpha.value, it); drawCircle(c.selection, 9f * selAlpha.value, it, style = Stroke(3f))
                }
            }
        }

        // redaction area (selected or being dragged)
        val area = (sel as? Selection.Area)?.bounds?.toRect(size.width, size.height) ?: areaDraft
        if (area != null && mode == EditMode.Markup) {
            drawRect(Color(0xFF000000.toInt() or ui.markupColor).copy(alpha = .4f), area.topLeft, area.size)
            drawRect(c.selection, area.topLeft, area.size, style = Stroke(2f))
        } else if (area != null) {
            drawRect(Color.Black.copy(alpha = .62f), area.topLeft, area.size)
            var x = area.left - area.height
            while (x < area.right) {
                drawLine(Color.White.copy(alpha = .12f), Offset(x, area.bottom), Offset(x + area.height, area.top), 3f)
                x += 14f
            }
            drawRect(Ember, area.topLeft, area.size, style = Stroke(2.5f))
        }

        // move ghost: the line itself, lifted and following the finger
        val dragOffset = dragOffset()
        if (dragOffset != Offset.Zero && sel is Selection.Text && pageImage != null) {
            val r = sel.run.bounds.toRect(size.width, size.height).inflate(3f)
            val sx = pageImage.width / size.width; val sy = pageImage.height / size.height
            val src = androidx.compose.ui.unit.IntOffset((r.left * sx).roundToInt().coerceAtLeast(0), (r.top * sy).roundToInt().coerceAtLeast(0))
            val srcSize = androidx.compose.ui.unit.IntSize((r.width * sx).roundToInt().coerceAtLeast(1), (r.height * sy).roundToInt().coerceAtLeast(1))
            drawRect(Color.White.copy(alpha = .7f), r.topLeft, r.size)
            drawRoundRect(c.selection.copy(alpha = .25f), r.topLeft + dragOffset + Offset(0f, 6f), r.size, CornerRadius(6f))
            drawImage(pageImage, src, srcSize, androidx.compose.ui.unit.IntOffset((r.left + dragOffset.x).roundToInt(), (r.top + dragOffset.y).roundToInt()),
                androidx.compose.ui.unit.IntSize(r.width.roundToInt(), r.height.roundToInt()))
            drawRoundRect(c.selection, r.topLeft + dragOffset, r.size, CornerRadius(6f), style = Stroke(2f))
        }

        // working on it
        ui.busyBounds?.let { b ->
            val r = b.toRect(size.width, size.height).inflate(6f)
            val x = r.left + (r.width + 200f) * p - 100f
            drawRoundRect(c.selection.copy(alpha = .12f), r.topLeft, r.size, CornerRadius(8f))
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, c.selection.copy(alpha = .35f), Color.Transparent), startX = x - 80f, endX = x + 80f),
                r.topLeft, r.size,
            )
        }

        // edit landed
        if (flash.value > 0f && flashInfo != null) {
            val grow = (1f - flash.value) * 12f
            val r = flashInfo.bounds.toRect(size.width, size.height).inflate(4f + grow)
            drawRoundRect(c.success.copy(alpha = .28f * flash.value), r.topLeft, r.size, CornerRadius(8f))
            drawRoundRect(c.success.copy(alpha = flash.value), r.topLeft, r.size, CornerRadius(8f), style = Stroke(2f))
        }

        // ink
        ui.ink.forEachIndexed { i, st -> drawInk(st.points, st.width * size.width, inkColors[i]) }
        live.tick
        if (live.active) {
            val marker = ui.markupTool == MarkupTool.Marker
            drawInk(live.snapshot(), (if (marker) .018f else .0035f) * size.width,
                if (marker) Color(0xFF000000.toInt() or ui.markupColor).copy(alpha = .45f) else Color(0xFF000000.toInt() or deepInk(ui.markupColor)))
        }

        // add-text insertion point
        if (sel is Selection.NewText) {
            val o = Offset(sel.x * size.width, sel.y * size.height)
            drawCircle(c.selection.copy(alpha = (1f - p) * .35f), 10f + p * 26f, o)
            drawCircle(c.selection, 7f, o)
            drawCircle(Color.White, 3f, o)
        }
    }

    // Live preview of text being added (approximates the system font that will be embedded).
    if (sel is Selection.NewText && draft != null && draft.text.isNotEmpty()) {
        val ptToPx = w / ui.widthPt
        val density = LocalDensity.current
        val fontSize = with(density) { (draft.style.sizePt * ptToPx).toSp() }
        Text(
            draft.text,
            modifier = Modifier.offset { IntOffset((sel.x * w).roundToInt(), (sel.y * h).roundToInt()) },
            color = Color(0xFF000000.toInt() or draft.style.color),
            fontSize = fontSize,
            lineHeight = fontSize * 1.28f,
            fontWeight = if (draft.style.bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = when (draft.style.family) {
                FontStyleChoice.Sans -> FontFamily.SansSerif
                FontStyleChoice.Serif -> FontFamily.Serif
                FontStyleChoice.Mono -> FontFamily.Monospace
            },
        )
    }
}

private fun DrawScope.drawInk(pts: FloatArray, width: Float, color: Color) {
    val n = pts.size / 2
    if (n == 0) return
    if (n == 1) { drawCircle(color, width / 2f, Offset(pts[0] * size.width, pts[1] * size.height)); return }
    val path = androidx.compose.ui.graphics.Path()
    path.moveTo(pts[0] * size.width, pts[1] * size.height)
    for (i in 1 until n - 1) {
        val cx = pts[2 * i] * size.width; val cy = pts[2 * i + 1] * size.height
        val mx = (cx + pts[2 * i + 2] * size.width) / 2f; val my = (cy + pts[2 * i + 3] * size.height) / 2f
        path.quadraticTo(cx, cy, mx, my)
    }
    path.lineTo(pts[2 * n - 2] * size.width, pts[2 * n - 1] * size.height)
    drawPath(path, color, style = Stroke(width.coerceAtLeast(1f), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

private fun NRect.toRect(w: Float, h: Float) = Rect(left * w, top * h, right * w, bottom * h)

private fun DrawScope.cornerTicks(r: Rect, color: Color, len: Float, stroke: Float) {
    val l = minOf(len, r.width / 3, r.height / 3)
    fun tick(o: Offset, dx: Float, dy: Float) {
        drawLine(color, o, o + Offset(dx * l, 0f), stroke)
        drawLine(color, o, o + Offset(0f, dy * l), stroke)
    }
    tick(r.topLeft, 1f, 1f); tick(r.topRight, -1f, 1f); tick(r.bottomLeft, 1f, -1f); tick(r.bottomRight, -1f, -1f)
}


/**
 * Turns the finger's path into the selection shape (normalised): a mostly straight drag becomes the box
 * between its ends; a path that encloses something is a free lasso.
 */
internal fun areaShape(pts: List<Offset>, w: Float, h: Float): List<Offset> {
    val n = pts.map { Offset(it.x / w, it.y / h) }
    val minX = n.minOf { it.x }; val maxX = n.maxOf { it.x }; val minY = n.minOf { it.y }; val maxY = n.maxOf { it.y }
    var a = 0f
    for (i in n.indices) { val p = n[i]; val q = n[(i + 1) % n.size]; a += p.x * q.y - q.x * p.y }
    val enclosed = kotlin.math.abs(a) / 2f
    val box = (maxX - minX) * (maxY - minY)
    return if (n.size < 8 || box <= 0f || enclosed < box * .3f) {
        val s = n.first(); val e = n.last()
        val l = minOf(s.x, e.x); val r = maxOf(s.x, e.x); val t = minOf(s.y, e.y); val b = maxOf(s.y, e.y)
        listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))
    } else n
}

/** Editable lines whose middle falls inside the shape (ray casting). */
internal fun runsInside(runs: List<TextRun>, shape: List<Offset>): List<TextRun> {
    if (shape.size < 3) return emptyList()
    fun inside(x: Float, y: Float): Boolean {
        var c = false
        var j = shape.lastIndex
        for (i in shape.indices) {
            val pi = shape[i]; val pj = shape[j]
            if ((pi.y > y) != (pj.y > y) && x < (pj.x - pi.x) * (y - pi.y) / (pj.y - pi.y) + pi.x) c = !c
            j = i
        }
        return c
    }
    return runs.filter { it.editable && !it.ocr && inside(it.bounds.centerX, it.bounds.centerY) }
}

/** Draws the box / lasso while it's being drawn, and the chosen lines once a block is selected. */
@Composable
private fun BlockOverlay(ui: PageUi, lasso: List<Offset>) {
    val ink = MaterialTheme.colorScheme.primary
    val block = (ui.selection as? Selection.Block)?.takeIf { it.pageIndex == ui.index }
    val runs = ui.model?.runs.orEmpty()
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))
        fun outline(pts: List<Offset>, closed: Boolean) {
            if (pts.size < 2) return
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; if (closed) close()
            }
            drawPath(path, ink.copy(alpha = .06f))
            drawPath(path, ink, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
        }
        fun mark(r: TextRun) = drawRect(ink.copy(alpha = .16f),
            Offset(r.bounds.left * w - 2f, r.bounds.top * h - 2f), Size(r.bounds.width * w + 4f, r.bounds.height * h + 4f))
        if (lasso.size >= 2) {
            val shape = areaShape(lasso, w, h)
            runsInside(runs, shape).forEach(::mark)
            outline(if (shape.size == 4) shape.map { Offset(it.x * w, it.y * h) } else lasso, closed = true)
        } else if (block != null) {
            block.runs.forEach(::mark)
            val o = block.outline.chunked(2).map { Offset(it[0] * w, it[1] * h) }
            outline(o, closed = true)
        }
    }
}
