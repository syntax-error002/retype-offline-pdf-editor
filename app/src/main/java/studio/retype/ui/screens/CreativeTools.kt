package studio.retype.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import studio.retype.ui.components.bouncyClick
import java.text.DateFormat
import java.util.Date
import kotlin.math.max
import kotlin.math.min

// ───────────────────────── Add mode chooser ─────────────────────────

enum class AddKind { Text, Signature, Stamp }

@Composable
fun AddChooser(onPick: (AddKind) -> Unit) {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = .92f), contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
        Row(Modifier.padding(4.dp)) {
            listOf(Triple(AddKind.Text, "Text", Icons.Rounded.TextFields), Triple(AddKind.Signature, "Signature", Icons.Rounded.Draw), Triple(AddKind.Stamp, "Stamp", Icons.Rounded.Approval))
                .forEach { (k, label, icon) ->
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).bouncyClick { onPick(k) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
        }
    }
}

// ───────────────────────── Signature ─────────────────────────

private val inks = listOf(Color(0xFF111114), Color(0xFF1B3BD6), Color(0xFF0E7A4E))

@Composable
fun SignatureSheet(saved: Bitmap?, onUse: (Bitmap, remember: Boolean) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var ink by remember { mutableStateOf(inks[0]) }
    var keep by remember { mutableStateOf(true) }
    var padSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
        Text("Sign", style = MaterialTheme.typography.headlineSmall)
        Text("Draw with your finger. It's placed as a transparent image you can move and resize.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        if (saved != null) {
            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().bouncyClick { onUse(saved, false) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(110.dp, 48.dp).clip(RoundedCornerShape(4.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                        Image(saved.asImageBitmap(), null, Modifier.fillMaxSize().padding(4.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Use saved signature", style = MaterialTheme.typography.titleSmall)
                        Text("Or draw a new one below", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Box(
            Modifier.fillMaxWidth().aspectRatio(2.4f).shadow(4.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)).background(Color.White)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { current = listOf(it) },
                        onDragEnd = { if (current.size > 1) strokes.add(current); current = emptyList() },
                        onDragCancel = { current = emptyList() },
                    ) { change, _ -> current = current + change.position; change.consume() }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                padSize = size
                drawLine(Color(0xFFDDDAD3), Offset(24f, size.height * .72f), Offset(size.width - 24f, size.height * .72f), 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                (strokes + listOf(current)).forEach { pts ->
                    if (pts.size < 2) return@forEach
                    drawPath(smooth(pts), ink, style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            if (strokes.isEmpty() && current.isEmpty()) {
                Text("Sign here", Modifier.align(Alignment.Center), color = Color(0xFFB9B5AC), style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            inks.forEach { c ->
                val s by animateFloatAsState(if (ink == c) 1.2f else 1f, spring(.5f, 500f), label = "ink")
                Box(Modifier.padding(end = 10.dp).size(26.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(c)
                    .border(if (ink == c) 3.dp else 0.dp, MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .bouncyClick { ink = c })
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { strokes.clear() }, enabled = strokes.isNotEmpty()) { Text("Clear") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remember this signature", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(keep, { keep = it })
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { signatureBitmap(strokes, ink.toArgb(), padSize)?.let { onUse(it, keep) } },
            enabled = strokes.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(6.dp),
        ) { Text("Place on page") }
    }
}

private fun smooth(pts: List<Offset>): Path = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        val p = pts[i - 1]; val c = pts[i]
        quadraticTo(p.x, p.y, (p.x + c.x) / 2, (p.y + c.y) / 2)
    }
    lineTo(pts.last().x, pts.last().y)
}

/** Renders strokes to a tightly-cropped, transparent, high-resolution bitmap. */
private fun signatureBitmap(strokes: List<List<Offset>>, color: Int, pad: androidx.compose.ui.geometry.Size): Bitmap? {
    val all = strokes.flatten()
    if (all.isEmpty() || pad.width <= 0f) return null
    val minX = all.minOf { it.x }; val maxX = all.maxOf { it.x }
    val minY = all.minOf { it.y }; val maxY = all.maxOf { it.y }
    val scale = 3f
    val margin = 14f
    val w = ((maxX - minX + margin * 2) * scale).toInt().coerceIn(16, 3000)
    val h = ((maxY - minY + margin * 2) * scale).toInt().coerceIn(16, 3000)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = 5f * scale * 1.6f
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    for (pts in strokes) {
        if (pts.size < 2) continue
        val path = android.graphics.Path()
        fun x(o: Offset) = (o.x - minX + margin) * scale
        fun y(o: Offset) = (o.y - minY + margin) * scale
        path.moveTo(x(pts[0]), y(pts[0]))
        for (i in 1 until pts.size) {
            val p = pts[i - 1]; val q = pts[i]
            path.quadTo(x(p), y(p), (x(p) + x(q)) / 2, (y(p) + y(q)) / 2)
        }
        path.lineTo(x(pts.last()), y(pts.last()))
        c.drawPath(path, paint)
    }
    return bmp
}

// ───────────────────────── Stamps ─────────────────────────

data class StampSpec(val text: String, val color: Int, val withDate: Boolean = true)

val stampSpecs = listOf(
    StampSpec("PAID", 0xFF14905A.toInt()),
    StampSpec("APPROVED", 0xFF14905A.toInt()),
    StampSpec("RECEIVED", 0xFF1B3BD6.toInt()),
    StampSpec("REVIEWED", 0xFF6B3FD4.toInt()),
    StampSpec("DRAFT", 0xFF6B6A66.toInt(), withDate = false),
    StampSpec("COPY", 0xFF6B6A66.toInt(), withDate = false),
    StampSpec("CONFIDENTIAL", 0xFFD0303A.toInt(), withDate = false),
    StampSpec("VOID", 0xFFD0303A.toInt()),
)

/** A rubber-stamp look: double border, heavy tracking, slight tilt, transparent background. */
fun stampBitmap(spec: StampSpec): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spec.color; textSize = 120f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); letterSpacing = .12f
    }
    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spec.color; textSize = 44f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); letterSpacing = .08f
    }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()).uppercase()
    val tw = textPaint.measureText(spec.text)
    val dw = if (spec.withDate) datePaint.measureText(date) else 0f
    val innerW = max(tw, dw) + 90f
    val innerH = if (spec.withDate) 230f else 170f
    val tilt = -7f
    val diag = kotlin.math.hypot(innerW, innerH)
    val bw = (diag + 40).toInt(); val bh = (innerH + innerW * .14f + 60).toInt()
    val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.rotate(tilt, bw / 2f, bh / 2f)
    val left = (bw - innerW) / 2; val top = (bh - innerH) / 2
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = spec.color; style = Paint.Style.STROKE; strokeWidth = 12f }
    c.drawRoundRect(RectF(left, top, left + innerW, top + innerH), 26f, 26f, border)
    border.strokeWidth = 4f
    c.drawRoundRect(RectF(left + 16, top + 16, left + innerW - 16, top + innerH - 16), 16f, 16f, border)
    val baseline = if (spec.withDate) top + 128f else top + innerH / 2 + 42f
    c.drawText(spec.text, left + (innerW - tw) / 2, baseline, textPaint)
    if (spec.withDate) c.drawText(date, left + (innerW - dw) / 2, top + 192f, datePaint)
    // a little ink texture: knock out speckles so it reads as stamped, not printed
    val erase = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
    val rnd = java.util.Random(spec.text.hashCode().toLong())
    repeat(260) { c.drawCircle(rnd.nextFloat() * bw, rnd.nextFloat() * bh, 1f + rnd.nextFloat() * 2.6f, erase) }
    return bmp
}

@Composable
fun StampSheet(onPick: (Bitmap, String) -> Unit) {
    val stamps = remember { stampSpecs.map { it to stampBitmap(it) } }
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
        Text("Stamps", style = MaterialTheme.typography.headlineSmall)
        Text("Dated stamps use today's date.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.heightIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(stamps, key = { it.first.text }) { (spec, bmp) ->
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(6.dp)).background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                        .bouncyClick { onPick(bmp, spec.text.lowercase().replaceFirstChar { it.uppercase() } + " stamp") }
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) { Image(bmp.asImageBitmap(), spec.text, Modifier.fillMaxSize()) }
            }
        }
    }
}

// ───────────────────────── Panels ─────────────────────────

@Composable
fun PlacePanel(label: String, busy: Boolean, onPlace: () -> Unit, onCancel: () -> Unit) {
    PanelShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text("Drag to move · pull the corner to resize", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Cancel") }
        }
        Spacer(Modifier.height(10.dp))
        Row { Spacer(Modifier.weight(1f)); BusyButton("Place", busy, onClick = onPlace) }
    }
}

@Composable
fun RedactPanel(busy: Boolean, onRedact: (bar: Boolean) -> Unit, onCancel: () -> Unit) {
    var bar by remember { mutableStateOf(true) }
    PanelShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Redact this area", style = MaterialTheme.typography.titleSmall)
                Text("Text and image pixels underneath are permanently removed from the file.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Cancel") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cover with a black bar", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(bar, { bar = it })
        }
        AnimatedVisibility(!bar, enter = fadeIn(), exit = fadeOut()) {
            Text("Without a bar the area becomes blank — handy for erasing a line or a logo cleanly.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row { Spacer(Modifier.weight(1f)); BusyButton(if (bar) "Redact" else "Erase", busy) { onRedact(bar) } }
    }
}

@Composable
internal fun PanelShell(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) { content() } }
}

internal fun clampRect(l: Float, t: Float, w: Float, h: Float): studio.retype.pdf.NRect {
    val ww = min(w, 1f); val hh = min(h, 1f)
    val x = l.coerceIn(0f, 1f - ww); val y = t.coerceIn(0f, 1f - hh)
    return studio.retype.pdf.NRect(x, y, x + ww, y + hh)
}
