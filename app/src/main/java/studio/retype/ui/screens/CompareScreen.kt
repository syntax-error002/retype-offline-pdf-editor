package studio.retype.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import studio.retype.ui.EditorViewModel
import studio.retype.ui.components.Haptic
import studio.retype.ui.components.rememberHaptics
import studio.retype.ui.theme.RetypeTheme
import kotlin.math.roundToInt

@Composable
fun CompareScreen(vm: EditorViewModel, startPage: Int, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var page by remember { mutableIntStateOf(startPage) }
    var highlight by remember { mutableStateOf(true) }
    val split = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()

    // Entrance: the "after" wipes in from the right and settles in the middle.
    LaunchedEffect(page) {
        split.snapTo(1f)
        split.animateTo(.5f, spring(.75f, 120f))
    }

    Column(Modifier.fillMaxSize().background(RetypeTheme.colors.canvas).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Before / after", style = MaterialTheme.typography.titleMedium)
                Text("Drag the handle to compare", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilterChip(
                selected = highlight, onClick = { highlight = !highlight },
                label = { Text("Changes") }, leadingIcon = { Icon(Icons.Rounded.Highlight, null, Modifier.size(18.dp)) },
                modifier = Modifier.padding(end = 8.dp),
            )
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            val aspect = state.aspects.getOrElse(page) { .7071f }
            val density = LocalDensity.current
            val boxAspect = with(density) { maxWidth.toPx() / maxHeight.toPx() }
            val pageMod = if (aspect > boxAspect) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxSize().aspectRatio(aspect, matchHeightConstraintsFirst = true)
            val widthPx = with(density) { (if (aspect > boxAspect) maxWidth else maxHeight * aspect).toPx() }.roundToInt().coerceAtLeast(200)

            val after by produceState<Bitmap?>(null, page, state.version, widthPx) { value = vm.render(page, widthPx, state.version) }
            val before by produceState<Bitmap?>(null, page, widthPx) { value = vm.renderOriginal(page, widthPx) }
            val diff by produceState<Bitmap?>(null, before, after) {
                val a = before; val b = after
                value = if (a != null && b != null) withContext(Dispatchers.Default) { diffMask(a, b, RetypeTheme_selection) } else null
            }

            Box(
                pageMod.shadow(16.dp, RoundedCornerShape(3.dp)).clip(RoundedCornerShape(3.dp)).background(Color.White)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { haptic(Haptic.Tick) },
                        ) { change, drag ->
                            change.consume()
                            scope.launch { split.snapTo((split.value + drag / size.width).coerceIn(0f, 1f)) }
                        }
                    },
            ) {
                before?.let { Image(it.asImageBitmap(), "Original", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                after?.let { a ->
                    Image(
                        a.asImageBitmap(), "Edited",
                        Modifier.fillMaxSize().drawWithContent {
                            clipRect(right = size.width * split.value) { this@drawWithContent.drawContent() }
                        },
                        contentScale = ContentScale.FillBounds,
                    )
                }
                val diffAlpha by androidx.compose.animation.core.animateFloatAsState(if (highlight) 1f else 0f, tween(260), label = "diff")
                diff?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = diffAlpha }, contentScale = ContentScale.FillBounds)
                }
                val sel = RetypeTheme.colors.selection
                Canvas(Modifier.fillMaxSize()) {
                    val x = size.width * split.value
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 6f)
                    drawLine(sel, Offset(x, 0f), Offset(x, size.height), 3f)
                    val c = Offset(x, size.height / 2)
                    drawCircle(Color.Black.copy(alpha = .18f), 26f, c + Offset(0f, 3f))
                    drawCircle(Color.White, 24f, c)
                    drawCircle(sel, 24f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
                    // arrows
                    drawLine(sel, c + Offset(-10f, 0f), c + Offset(-4f, -6f), 3f); drawLine(sel, c + Offset(-10f, 0f), c + Offset(-4f, 6f), 3f)
                    drawLine(sel, c + Offset(10f, 0f), c + Offset(4f, -6f), 3f); drawLine(sel, c + Offset(10f, 0f), c + Offset(4f, 6f), 3f)
                }
                Label("Edited", Modifier.align(Alignment.TopStart).padding(10.dp), visible = split.value > .18f)
                Label("Original", Modifier.align(Alignment.TopEnd).padding(10.dp), visible = split.value < .82f)
            }
        }

        if (state.pageCount > 1) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (page > 0) page-- }, enabled = page > 0) { Icon(Icons.Rounded.ChevronLeft, "Previous page") }
                Text("Page ${page + 1} of ${state.pageCount}", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { if (page < state.pageCount - 1) page++ }, enabled = page < state.pageCount - 1) { Icon(Icons.Rounded.ChevronRight, "Next page") }
            }
        } else Spacer(Modifier.width(1.dp).padding(12.dp))
    }
}

@Composable
private fun Label(text: String, modifier: Modifier, visible: Boolean) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        Surface(shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = .72f), contentColor = Color.White) {
            Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}

private val RetypeTheme_selection = 0xFF2E4BFF.toInt()

/** Marks pixels that differ between two renders, dilated a little so small edits are easy to spot. */
private fun diffMask(a: Bitmap, b: Bitmap, color: Int): Bitmap? {
    if (a.width != b.width || a.height != b.height) return null
    val w = a.width; val h = a.height
    val pa = IntArray(w * h); val pb = IntArray(w * h)
    a.getPixels(pa, 0, w, 0, 0, w, h); b.getPixels(pb, 0, w, 0, 0, w, h)
    val cell = 6
    val cw = (w + cell - 1) / cell; val ch = (h + cell - 1) / cell
    val hit = BooleanArray(cw * ch)
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        val p = pa[i]; val q = pb[i]
        if (p != q) {
            val d = kotlin.math.abs(((p shr 16) and 255) - ((q shr 16) and 255)) +
                kotlin.math.abs(((p shr 8) and 255) - ((q shr 8) and 255)) + kotlin.math.abs((p and 255) - (q and 255))
            if (d > 40) hit[(y / cell) * cw + (x / cell)] = true
        }
    }
    val out = IntArray(w * h)
    val fill = (0x38 shl 24) or (color and 0xFFFFFF)
    for (cy in 0 until ch) for (cx in 0 until cw) {
        var on = false
        for (dy in -1..1) for (dx in -1..1) {
            val nx = cx + dx; val ny = cy + dy
            if (nx in 0 until cw && ny in 0 until ch && hit[ny * cw + nx]) on = true
        }
        if (!on) continue
        for (y in cy * cell until minOf(h, (cy + 1) * cell)) for (x in cx * cell until minOf(w, (cx + 1) * cell)) out[y * w + x] = fill
    }
    return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
}
