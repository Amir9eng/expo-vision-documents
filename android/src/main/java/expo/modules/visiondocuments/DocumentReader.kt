package expo.modules.visiondocuments

import android.content.Context
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.IOException

/**
 * Reads one image with ML Kit and returns the same shape as iOS (`RecognizedDocument[]`).
 *
 * What Android can't match: ML Kit has no tables, lists or titles, so `tables` and `lists` are empty and
 * `title` is null. It also treats the whole image as one document. `customWords` and `useLanguageCorrection`
 * have no ML Kit equivalent and are ignored; `languages` picks the language for detected data.
 */
internal class DocumentReader(private val context: Context) {
  suspend fun read(uri: Uri, options: RecognizeOptions): List<Map<String, Any?>> {
    // fromFilePath decodes the file and applies its EXIF rotation, so boxes match the upright image.
    val image =
      try {
        InputImage.fromFilePath(context, uri)
      } catch (e: IOException) {
        throw ImageNotFoundException(uri.toString(), e)
      }
    val size = uprightSize(image)

    val text: Text
    val barcodes: List<Barcode>
    try {
      text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { it.process(image).await() }
      barcodes =
        if (options.detectBarcodes) BarcodeScanning.getClient().use { it.process(image).await() } else emptyList()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      throw RecognitionFailedException(e)
    }

    if (text.textBlocks.isEmpty() && barcodes.isEmpty()) return emptyList()

    // Build the full text ourselves from lines, so we know where every line starts and ends in it.
    // Detected data comes back as character ranges, and these spans turn a range into a box.
    val lineSpans = mutableListOf<LineSpan>()
    val builder = StringBuilder()
    val paragraphs =
      readingOrder(text.textBlocks).map { block ->
        if (builder.isNotEmpty()) builder.append('\n')
        val blockStart = builder.length
        block.lines.forEachIndexed { i, line ->
          if (i > 0) builder.append('\n')
          val start = builder.length
          builder.append(line.text)
          line.boundingBox?.let { lineSpans += LineSpan(start, builder.length, it) }
        }
        mapOf("text" to builder.substring(blockStart), "box" to boxMap(block.boundingBox, size))
      }
    val fullText = builder.toString()

    val documentRect = Rect()
    text.textBlocks.forEach { block -> block.boundingBox?.let { documentRect.union(it) } }
    barcodes.forEach { barcode -> barcode.boundingBox?.let { documentRect.union(it) } }

    val document =
      mapOf(
        "text" to fullText,
        "title" to null,
        "paragraphs" to paragraphs,
        "tables" to emptyList<Any>(),
        "lists" to emptyList<Any>(),
        "detectedData" to detectData(fullText, lineSpans, options.languages, size),
        "barcodes" to barcodes.map { barcodeMap(it, size) },
        "box" to boxMap(documentRect, size),
      )
    return listOf(document)
  }

  /** Entity extraction is a nice extra: if it fails (say, its model can't download offline) we still return the text. */
  private suspend fun detectData(
    fullText: String,
    lineSpans: List<LineSpan>,
    languages: List<String>?,
    size: ImageSize,
  ): List<Map<String, Any?>> {
    if (fullText.isBlank()) return emptyList()
    return try {
      DataDetector.detect(fullText, languages).map { found ->
        found.fields + mapOf("box" to boxMap(rectFor(found.start, found.end, lineSpans), size))
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Skipping detected data: ${e.message}", e)
      emptyList()
    }
  }

  companion object {
    const val TAG = "ExpoVisionDocuments"
  }
}

internal data class LineSpan(val start: Int, val end: Int, val rect: Rect)

internal data class ImageSize(val width: Int, val height: Int)

/** ML Kit reports boxes in the upright image; a 90° or 270° rotation swaps width and height. */
internal fun uprightSize(image: InputImage): ImageSize =
  if (image.rotationDegrees % 180 == 0) ImageSize(image.width, image.height)
  else ImageSize(image.height, image.width)

/**
 * ML Kit returns blocks in its own order (a table can come back column by column). iOS gives reading order,
 * so group blocks into rows (blocks whose vertical centres are within half a line of each other) and read
 * each row left to right.
 */
internal fun readingOrder(blocks: List<Text.TextBlock>): List<Text.TextBlock> {
  val placed = blocks.filter { it.boundingBox != null }.sortedBy { it.boundingBox!!.exactCenterY() }
  val rows = mutableListOf<MutableList<Text.TextBlock>>()
  for (block in placed) {
    val box = block.boundingBox!!
    val lineHeight = box.height() / block.lines.size.coerceAtLeast(1)
    val row = rows.lastOrNull()
    val rowCenter = row?.first()?.boundingBox?.exactCenterY()
    if (row != null && rowCenter != null && box.exactCenterY() - rowCenter < lineHeight / 2f) row += block
    else rows += mutableListOf(block)
  }
  return rows.flatMap { row -> row.sortedBy { it.boundingBox!!.left } } + blocks.filter { it.boundingBox == null }
}

/** The union of the boxes of every line the range [start, end) touches. */
internal fun rectFor(start: Int, end: Int, lineSpans: List<LineSpan>): Rect? {
  val rect = Rect()
  lineSpans.filter { it.start < end && start < it.end }.forEach { rect.union(it.rect) }
  return if (rect.isEmpty) null else rect
}

/** Pixels → normalized 0…1 with a top-left origin, like iOS. Android's y already grows downwards. */
internal fun boxMap(rect: Rect?, size: ImageSize): Map<String, Double> {
  if (rect == null || rect.isEmpty || size.width <= 0 || size.height <= 0) {
    return mapOf("x" to 0.0, "y" to 0.0, "width" to 0.0, "height" to 0.0)
  }
  val w = size.width.toDouble()
  val h = size.height.toDouble()
  val left = (rect.left / w).coerceIn(0.0, 1.0)
  val top = (rect.top / h).coerceIn(0.0, 1.0)
  val right = (rect.right / w).coerceIn(0.0, 1.0)
  val bottom = (rect.bottom / h).coerceIn(0.0, 1.0)
  return mapOf("x" to left, "y" to top, "width" to right - left, "height" to bottom - top)
}

internal fun barcodeMap(barcode: Barcode, size: ImageSize): Map<String, Any?> =
  mapOf(
    "payload" to barcode.rawValue,
    "symbology" to symbologyName(barcode.format),
    "box" to boxMap(barcode.boundingBox, size),
  )

/** Same names as iOS where both platforms read the code. */
internal fun symbologyName(format: Int): String =
  when (format) {
    Barcode.FORMAT_QR_CODE -> "qr"
    Barcode.FORMAT_AZTEC -> "aztec"
    Barcode.FORMAT_DATA_MATRIX -> "dataMatrix"
    Barcode.FORMAT_PDF417 -> "pdf417"
    Barcode.FORMAT_EAN_13 -> "ean13"
    Barcode.FORMAT_EAN_8 -> "ean8"
    Barcode.FORMAT_UPC_A -> "upca"
    Barcode.FORMAT_UPC_E -> "upce"
    Barcode.FORMAT_CODE_128 -> "code128"
    Barcode.FORMAT_CODE_39 -> "code39"
    Barcode.FORMAT_CODE_93 -> "code93"
    Barcode.FORMAT_CODABAR -> "codabar"
    Barcode.FORMAT_ITF -> "i2of5" // interleaved 2 of 5, Vision's name for it
    else -> "unknown"
  }
