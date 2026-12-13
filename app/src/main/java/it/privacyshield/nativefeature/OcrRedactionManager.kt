package it.privacyshield.nativefeature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import it.privacyshield.R
import it.privacyshield.engine.DeterministicValidators
import it.privacyshield.engine.ItalianNerEngine
import it.privacyshield.engine.PrivacyEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.abs

data class OcrRedactionBox(
    val id: String,
    val normalizedRect: RectF,
    val detectedText: String,
    val isSensitiveSuggestion: Boolean,
    val isSelected: Boolean,
    val isCustom: Boolean = false
)

data class OcrAnalysisResult(
    val bitmap: Bitmap,
    val extractedText: String,
    val boxes: List<OcrRedactionBox>,
    val usedLuminanceFallback: Boolean
)

class OcrRedactionManager(
    private val context: Context,
    @Suppress("unused") private val privacyEngine: PrivacyEngine
) {

    suspend fun loadAndAnalyzeImage(uri: Uri): OcrAnalysisResult = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxDim = 1800
            val w = info.size.width
            val h = info.size.height
            if (w > maxDim || h > maxDim) {
                val scale = maxDim.toFloat() / maxOf(w, h)
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            }
        }
        val bitmap = if (decoded.config == Bitmap.Config.ARGB_8888) decoded else decoded.copy(Bitmap.Config.ARGB_8888, false)
        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val visionText = suspendCancellableCoroutine<com.google.mlkit.vision.text.Text?> { cont ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { res -> cont.resume(res) }
                .addOnFailureListener { cont.resume(null) }
        }

        val boxes = mutableListOf<OcrRedactionBox>()
        val extracted = visionText?.text.orEmpty()

        visionText?.textBlocks?.forEach { block ->
            block.lines.forEach { line ->
                val bb = line.boundingBox ?: return@forEach
                val lineText = line.text
                val sensitive = isLikelySensitiveText(lineText)
                boxes += OcrRedactionBox(
                    id = UUID.randomUUID().toString(),
                    normalizedRect = RectF(
                        (bb.left / w).coerceIn(0f, 1f),
                        (bb.top / h).coerceIn(0f, 1f),
                        (bb.right / w).coerceIn(0f, 1f),
                        (bb.bottom / h).coerceIn(0f, 1f)
                    ),
                    detectedText = lineText,
                    isSensitiveSuggestion = sensitive,
                    isSelected = sensitive
                )
            }
        }

        var usedFallback = false
        if (boxes.isEmpty()) {
            usedFallback = true
            boxes += detectLuminanceTextBands(bitmap)
        }

        OcrAnalysisResult(
            bitmap = bitmap,
            extractedText = extracted,
            boxes = boxes,
            usedLuminanceFallback = usedFallback
        )
    }

    private fun isLikelySensitiveText(line: String): Boolean {
        if (DeterministicValidators.detectAll(line).isNotEmpty()) return true
        if (ItalianNerEngine.detectAll(line).isNotEmpty()) return true
        return false
    }

    /**
     * Fallback offline detector using horizontal luminance contrast bands when ML Kit finds no blocks.
     */
    private fun detectLuminanceTextBands(bitmap: Bitmap): List<OcrRedactionBox> {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return emptyList()

        val rowActivity = FloatArray(h)
        val stepX = maxOf(1, w / 160)
        for (y in 0 until h step 2) {
            var prevLum = -1f
            var transitions = 0
            var samples = 0
            for (x in 0 until w step stepX) {
                val px = bitmap.getPixel(x, y)
                val lum = 0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)
                if (prevLum >= 0f && abs(lum - prevLum) > 28f) {
                    transitions++
                }
                prevLum = lum
                samples++
            }
            val score = if (samples > 0) transitions.toFloat() / samples else 0f
            rowActivity[y] = score
            if (y + 1 < h) rowActivity[y + 1] = score
        }

        val bands = mutableListOf<OcrRedactionBox>()
        var inBand = false
        var bandStart = 0
        for (y in 0 until h) {
            val active = rowActivity[y] > 0.08f
            if (active && !inBand) {
                inBand = true
                bandStart = y
            } else if (!active && inBand) {
                inBand = false
                if (y - bandStart >= 8) {
                    bands += OcrRedactionBox(
                        id = UUID.randomUUID().toString(),
                        normalizedRect = RectF(
                            0.06f,
                            (bandStart.toFloat() / h).coerceIn(0f, 1f),
                            0.94f,
                            (y.toFloat() / h).coerceIn(0f, 1f)
                        ),
                        detectedText = context.getString(R.string.vm_ocr_luminance_band_label),
                        isSensitiveSuggestion = false,
                        isSelected = false
                    )
                }
            }
        }
        return bands.take(24)
    }

    /**
     * Irreversibly burns solid #000000 rectangles directly into the Bitmap pixels (no overlay layer).
     */
    fun burnRedactionToBitmap(source: Bitmap, boxes: List<OcrRedactionBox>): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val w = output.width.toFloat()
        val h = output.height.toFloat()
        boxes.filter { it.isSelected }.forEach { box ->
            val r = box.normalizedRect
            canvas.drawRect(
                (r.left * w).coerceIn(0f, w),
                (r.top * h).coerceIn(0f, h),
                (r.right * w).coerceIn(0f, w),
                (r.bottom * h).coerceIn(0f, h),
                paint
            )
        }
        return output
    }

    /**
     * Exports a clean PNG bitmap stripped of all EXIF metadata.
     */
    suspend fun exportExifFreePng(redactedBitmap: Bitmap, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            redactedBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: error(context.getString(R.string.err_export_png))
    }

    /**
     * Exports a flat rasterized PDF containing ONLY the burned bitmap image (zero underlying text layer).
     */
    suspend fun exportFlatRasterizedPdf(redactedBitmap: Bitmap, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            writeFlatPdf(redactedBitmap, out)
        } ?: error(context.getString(R.string.err_export_pdf))
    }

    private fun writeFlatPdf(bitmap: Bitmap, out: OutputStream) {
        val pdfDoc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
        val page = pdfDoc.startPage(pageInfo)
        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
        pdfDoc.finishPage(page)
        pdfDoc.writeTo(out)
        pdfDoc.close()
    }
}
