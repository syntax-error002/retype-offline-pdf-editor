package studio.retype.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** Rasterises pages with the platform's PDFium-backed renderer. One page at a time; synchronized. */
class PageRenderer(file: File) : Closeable {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)

    /** Display size of each page in points (rotation applied). */
    val sizes: List<Pair<Int, Int>> = (0 until renderer.pageCount).map { i ->
        renderer.openPage(i).use { it.width to it.height }
    }

    val pageCount get() = sizes.size

    fun aspect(i: Int): Float = sizes.getOrNull(i)?.let { it.first.toFloat() / it.second } ?: (1f / 1.4142f)

    @Synchronized
    fun render(index: Int, targetWidthPx: Int): Bitmap {
        val (wPt, hPt) = sizes[index]
        val w = min(targetWidthPx, 3000).coerceAtLeast(64)
        var h = (w.toFloat() * hPt / wPt).roundToInt().coerceAtLeast(64)
        // keep big pages within a sane memory budget (~24 MP)
        val scale = if (w.toLong() * h > 24_000_000L) kotlin.math.sqrt(24_000_000.0 / (w.toLong() * h)).toFloat() else 1f
        val bw = (w * scale).roundToInt(); h = (h * scale).roundToInt()
        val bmp = Bitmap.createBitmap(bw, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        renderer.openPage(index).use { it.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
        return bmp
    }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}
