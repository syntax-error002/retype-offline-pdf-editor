package studio.retype.pdf

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** On-device text recognition (bundled model; never touches the network). Call off the main thread. */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun lines(bitmap: Bitmap): List<OcrLine> {
        val w = bitmap.width.toFloat(); val h = bitmap.height.toFloat()
        val result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        return result.textBlocks.flatMap { it.lines }.mapNotNull { l ->
            val b = l.boundingBox ?: return@mapNotNull null
            if (l.text.isBlank()) return@mapNotNull null
            OcrLine(l.text, NRect(b.left / w, b.top / h, b.right / w, b.bottom / h))
        }
    }
}
