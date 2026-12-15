package studio.retype.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ScanFilter(val label: String) { Original("Original"), Document("Document"), Gray("Gray"), Mono("B&W") }

/** A captured page: the photo, where the paper's corners are (0..1, TL TR BR BL), and its look. */
class ScanPage(val photo: Bitmap) {
    var corners by mutableStateOf(listOf(Offset(0f, 0f), Offset(1f, 0f), Offset(1f, 1f), Offset(0f, 1f)))
    var filter by mutableStateOf(ScanFilter.Document)
}

private fun filterMatrix(f: ScanFilter): FloatArray? {
    fun m(sat: Float, contrast: Float, lift: Float): FloatArray {
        val lr = .2126f; val lg = .7152f; val lb = .0722f
        val s = sat; val i = 1 - s
        val off = 128f * (1 - contrast) + lift
        return floatArrayOf(
            (lr * i + s) * contrast, lg * i * contrast, lb * i * contrast, 0f, off,
            lr * i * contrast, (lg * i + s) * contrast, lb * i * contrast, 0f, off,
            lr * i * contrast, lg * i * contrast, (lb * i + s) * contrast, 0f, off,
            0f, 0f, 0f, 1f, 0f,
        )
    }
    return when (f) {
        ScanFilter.Original -> null
        ScanFilter.Document -> m(1.05f, 1.45f, 34f)   // whiter paper, crisper ink, colour kept
        ScanFilter.Gray -> m(0f, 1.25f, 18f)
        ScanFilter.Mono -> m(0f, 2.6f, 40f)
    }
}

/** Straightens the page to a flat rectangle and applies its filter. Runs off the main thread. */
fun ScanPage.render(maxSide: Int = 2400): Bitmap {
    val w = photo.width.toFloat(); val h = photo.height.toFloat()
    val p = corners.map { Offset(it.x * w, it.y * h) }
    val outW0 = (hypot(p[1].x - p[0].x, p[1].y - p[0].y) + hypot(p[2].x - p[3].x, p[2].y - p[3].y)) / 2f
    val outH0 = (hypot(p[3].x - p[0].x, p[3].y - p[0].y) + hypot(p[2].x - p[1].x, p[2].y - p[1].y)) / 2f
    val k = min(1f, maxSide / max(outW0, outH0))
    val outW = (outW0 * k).roundToInt().coerceAtLeast(16); val outH = (outH0 * k).roundToInt().coerceAtLeast(16)
    val src = floatArrayOf(p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y, p[3].x, p[3].y)
    val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
    val mx = Matrix().apply { setPolyToPoly(src, 0, dst, 0, 4) }
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    c.drawColor(android.graphics.Color.WHITE)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    filterMatrix(filter)?.let { paint.colorFilter = ColorMatrixColorFilter(android.graphics.ColorMatrix(it)) }
    c.drawBitmap(photo, mx, paint)
    return out
}

private fun decodePhoto(ctx: Context, uri: Uri, maxSide: Int = 2600): Bitmap? = runCatching {
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder honours the camera's EXIF rotation.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
            val s = min(1f, maxSide.toFloat() / max(info.size.width, info.size.height))
            dec.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
        ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
    }
}.getOrNull()

private fun Bitmap.rotated90(): Bitmap = Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(90f) }, true)

@Composable
fun ScanScreen(busy: Boolean, onDismiss: () -> Unit, onSave: (pages: List<ScanPage>, ocr: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember { mutableStateListOf<ScanPage>() }
    var current by remember { mutableIntStateOf(0) }
    var ocr by remember { mutableStateOf(true) }
    var pendingShot by remember { mutableStateOf<Uri?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun add(uris: List<Uri>) {
        if (uris.isEmpty()) return
        loading = true
        scope.launch {
            val bmps = withContext(Dispatchers.IO) { uris.mapNotNull { decodePhoto(ctx, it) } }
            bmps.forEach { pages += ScanPage(it) }
            if (bmps.isNotEmpty()) current = pages.lastIndex
            loading = false
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pendingShot
        if (ok && u != null) add(listOf(u))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { add(it) }

    fun shoot() {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "scan-${System.currentTimeMillis()}.jpg")
        val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        pendingShot = u
        runCatching { camera.launch(u) }
    }
    fun pickPhotos() = gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    // Open straight into the camera: scanning is a capture-first job.
    LaunchedEffect(Unit) { shoot() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF111214), contentColor = Color.White) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // ── top: close · title · OCR · save
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close scanner") }
                    Text(
                        if (pages.isEmpty()) "Scan" else "Scan · ${pages.size} page${if (pages.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    Text("OCR", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = .8f))
                    Switch(ocr, { ocr = it }, Modifier.padding(horizontal = 8.dp))
                    Button(
                        onClick = { onSave(pages.toList(), ocr) }, enabled = pages.isNotEmpty() && !busy,
                        shape = RoundedCornerShape(6.dp), modifier = Modifier.padding(end = 8.dp),
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Save PDF")
                    }
                }

                // ── middle: the page with its crop
                Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    val page = pages.getOrNull(current)
                    when {
                        loading && page == null -> CircularProgressIndicator(color = Color.White)
                        page == null -> EmptyScan(onCamera = ::shoot, onGallery = ::pickPhotos)
                        else -> CropView(page)
                    }
                    if (busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(12.dp))
                            Text(if (ocr) "Straightening and reading text…" else "Straightening pages…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                val page = pages.getOrNull(current)
                if (page != null) {
                    // ── page tools: filters · rotate · reset · delete
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScanFilter.entries.forEach { f ->
                            FilterChip(page.filter == f, { page.filter = f }, label = { Text(f.label) })
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = {
                            val i = current
                            val rotated = pages[i].photo.rotated90()
                            pages[i] = ScanPage(rotated).also { it.filter = pages[i].filter }
                        }) { Icon(Icons.Rounded.RotateRight, "Rotate page") }
                        IconButton(onClick = { page.corners = listOf(Offset(0f, 0f), Offset(1f, 0f), Offset(1f, 1f), Offset(0f, 1f)) }) {
                            Icon(Icons.Rounded.CropFree, "Reset crop")
                        }
                        IconButton(onClick = {
                            pages.removeAt(current); current = current.coerceAtMost((pages.size - 1).coerceAtLeast(0))
                        }) { Icon(Icons.Rounded.DeleteOutline, "Delete page") }
                    }
                }

                // ── page strip
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    pages.forEachIndexed { i, p ->
                        val sel = i == current
                        val scale by animateFloatAsState(if (sel) 1f else .9f, spring(.6f, 500f), label = "thumb")
                        Image(
                            p.photo.asImageBitmap(), "Page ${i + 1}", contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp * scale, 70.dp * scale).clip(RoundedCornerShape(4.dp))
                                .border(2.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(4.dp))
                                .clickable { current = i },
                        )
                    }
                    StripButton(Icons.Rounded.CameraAlt, "Take another photo", onClick = ::shoot)
                    StripButton(Icons.Rounded.PhotoLibrary, "Add from gallery", onClick = ::pickPhotos)
                }
            }
        }
    }
}

@Composable
private fun StripButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp, 70.dp).clip(RoundedCornerShape(4.dp)).border(1.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White.copy(alpha = .85f)) }
}

@Composable
private fun EmptyScan(onCamera: () -> Unit, onGallery: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.CameraAlt, null, Modifier.size(38.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Scan paper into a PDF", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text("Lay the page flat in good light. You can straighten it after.", style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = .65f))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onCamera, shape = RoundedCornerShape(6.dp)) {
            Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Take photo")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onGallery, shape = RoundedCornerShape(6.dp)) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Choose photos")
        }
    }
}

/** The photo with the page outline; drag any corner to fit the paper. */
@Composable
private fun CropView(page: ScanPage) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bw = constraints.maxWidth.toFloat(); val bh = constraints.maxHeight.toFloat()
        val iw = page.photo.width.toFloat(); val ih = page.photo.height.toFloat()
        val s = min(bw / iw, bh / ih)
        val dw = iw * s; val dh = ih * s
        val ox = (bw - dw) / 2f; val oy = (bh - dh) / 2f
        val image = remember(page.photo) { page.photo.asImageBitmap() }
        val cm = filterMatrix(page.filter)
        Image(
            image, "Page photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            colorFilter = cm?.let { ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(it)) },
        )
        val accent = MaterialTheme.colorScheme.primary
        var dragging by remember { mutableIntStateOf(-1) }
        Canvas(
            Modifier.fillMaxSize().pointerInput(page) {
                val grab = with(density) { 44.dp.toPx() }
                detectDragGestures(
                    onDragStart = { o ->
                        val pts = page.corners.map { Offset(ox + it.x * dw, oy + it.y * dh) }
                        val (i, d) = pts.mapIndexed { i, p -> i to (p - o).getDistance() }.minBy { it.second }
                        dragging = if (d < grab) i else -1
                    },
                    onDragEnd = { dragging = -1 }, onDragCancel = { dragging = -1 },
                    onDrag = { ch, delta ->
                        val i = dragging
                        if (i >= 0) {
                            ch.consume()
                            val c = page.corners[i]
                            val n = Offset((c.x + delta.x / dw).coerceIn(0f, 1f), (c.y + delta.y / dh).coerceIn(0f, 1f))
                            page.corners = page.corners.toMutableList().also { it[i] = n }
                        }
                    },
                )
            },
        ) {
            val pts = page.corners.map { Offset(ox + it.x * dw, oy + it.y * dh) }
            val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (k in 1..3) lineTo(pts[k].x, pts[k].y); close() }
            // dim outside the page
            val outside = Path().apply {
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                op(this, path, androidx.compose.ui.graphics.PathOperation.Difference)
            }
            drawPath(outside, Color.Black.copy(alpha = .45f))
            drawPath(path, accent, style = Stroke(2.dp.toPx()))
            pts.forEachIndexed { i, p ->
                val r = if (i == dragging) 16.dp.toPx() else 11.dp.toPx()
                drawCircle(Color.White, r, p)
                drawCircle(accent, r - 3.dp.toPx(), p)
            }
        }
    }
}
