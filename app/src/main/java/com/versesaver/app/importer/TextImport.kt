package com.versesaver.app.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Result of reading a scan or PDF: a suggested title plus the formatted note body (HTML). */
data class ImportDraft(val title: String, val html: String, val source: String)

/** One recognized line of text and where it sits on the page (pixels). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * Reads photos and PDFs with on-device ML Kit text recognition, then rebuilds the layout
 * (headings, indentation, bullets, numbering, blanks, line breaks) from where each line sits.
 */
object TextImport {

    /** Camera photo or gallery image -> draft. */
    suspend fun fromImage(context: Context, uri: Uri): ImportDraft? {
        val image = InputImage.fromFilePath(context, uri) // also applies the photo's rotation
        return buildDraft(listOf(recognize(image)), "scan")
    }

    /** PDF -> draft. Each page is rendered and read, so scanned PDFs work too. */
    suspend fun fromPdf(context: Context, uri: Uri): ImportDraft? = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "import.pdf")
        val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
        input.use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }

        val pages = mutableListOf<List<OcrLine>>()
        try {
            ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = minOf(renderer.pageCount, MAX_PDF_PAGES)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = TARGET_PAGE_WIDTH / page.width.toFloat()
                            val bmp = Bitmap.createBitmap(
                                (page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages += recognize(InputImage.fromBitmap(bmp, 0))
                            bmp.recycle()
                        }
                    }
                }
            }
        } finally {
            tmp.delete()
        }
        buildDraft(pages, "pdf")
    }

    private const val MAX_PDF_PAGES = 30
    private const val TARGET_PAGE_WIDTH = 1800f

    private suspend fun recognize(image: InputImage): List<OcrLine> = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val lines = result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                    line.boundingBox?.let { b -> OcrLine(line.text, b.left, b.top, b.right, b.bottom) }
                }
                recognizer.close()
                cont.resume(lines)
            }
            .addOnFailureListener { e ->
                recognizer.close()
                cont.resumeWithException(e)
            }
    }

    // ------------------------------------------------------------------
    // Layout reconstruction
    // ------------------------------------------------------------------

    private class Row(var text: String, var left: Int, var top: Int, var bottom: Int) {
        val height get() = max(bottom - top, 1)
    }

    private val bulletRegex = Regex("^[•·●▪■◦○*\\-–—]\\s+(.+)$")
    private val numberRegex = Regex("^(\\d{1,3})[.)]\\s+(.+)$")
    private val underscoreBlank = Regex("_(?:\\s*_){2,}")
    private val dottedBlank = Regex("\\.{5,}|[-–—]{5,}|…{3,}")
    private const val BLANK = "________"

    /** Turns recognized lines (one list per page) into a draft with HTML formatting. */
    fun buildDraft(pages: List<List<OcrLine>>, source: String): ImportDraft? {
        val html = StringBuilder()
        var firstLine: String? = null

        for (lines in pages) {
            if (lines.isEmpty()) continue
            if (html.isNotEmpty()) html.append("<div><br></div>")

            val charWidth = medianCharWidth(lines)
            val rows = buildRows(lines, charWidth)
            if (rows.isEmpty()) continue

            val medianHeight = median(rows.map { it.height.toFloat() }).coerceAtLeast(1f)
            val lefts = rows.map { it.left }.sorted()
            val baseLeft = lefts[lefts.size / 10] // ignore a few odd lines at the far left

            var listTag: String? = null
            var listIndent = -1
            var previous: Row? = null

            fun closeList() {
                if (listTag != null) html.append("</$listTag>")
                listTag = null
                listIndent = -1
            }

            for (row in rows) {
                val text = normalizeBlanks(row.text).trim()
                if (text.isEmpty()) continue
                if (firstLine == null) firstLine = text

                val indent = ((row.left - baseLeft) / (charWidth * 4f)).roundToInt().coerceIn(0, 6)
                val margin = indent * 24
                val gapBefore = previous?.let { row.top - it.bottom } ?: 0

                val bullet = bulletRegex.find(text)
                val number = numberRegex.find(text)
                if (bullet != null || number != null) {
                    val tag = if (bullet != null) "ul" else "ol"
                    if (listTag != tag || listIndent != indent) {
                        closeList()
                        val start = number?.groupValues?.get(1)?.let { " start=\"$it\"" } ?: ""
                        html.append("<$tag$start style=\"margin-left:${margin}px\">")
                        listTag = tag
                        listIndent = indent
                    }
                    val itemText = bullet?.groupValues?.get(1) ?: number!!.groupValues[2]
                    html.append("<li>").append(esc(itemText)).append("</li>")
                } else {
                    closeList()
                    if (gapBefore > medianHeight * 1.2f) html.append("<div><br></div>")
                    if (row.height > medianHeight * 1.35f && text.length <= 80) {
                        html.append("<h3 style=\"margin-left:${margin}px\">").append(esc(text)).append("</h3>")
                    } else {
                        html.append("<div style=\"margin-left:${margin}px\">").append(esc(text)).append("</div>")
                    }
                }
                previous = row
            }
            closeList()
        }

        if (html.isEmpty()) return null
        val title = (firstLine ?: "").replace(BLANK, "").trim().take(60)
        return ImportDraft(title, html.toString(), source)
    }

    /** Groups recognized lines that share a baseline into rows; big horizontal gaps become blanks. */
    private fun buildRows(lines: List<OcrLine>, charWidth: Float): List<Row> {
        val sorted = lines.sortedWith(compareBy({ it.top }, { it.left }))
        val groups = mutableListOf<MutableList<OcrLine>>()
        for (line in sorted) {
            val group = groups.lastOrNull()
            val ref = group?.first()
            val h = max(line.bottom - line.top, 1)
            if (group != null && ref != null && abs(centerY(line) - centerY(ref)) < h * 0.6f) {
                group.add(line)
            } else {
                groups.add(mutableListOf(line))
            }
        }
        return groups.map { group ->
            val parts = group.sortedBy { it.left }
            val text = StringBuilder(parts.first().text)
            for (i in 1 until parts.size) {
                val gap = parts[i].left - parts[i - 1].right
                // A wide empty gap in a line of text is usually a drawn blank to fill in.
                text.append(if (gap > charWidth * 6f) " $BLANK " else " ").append(parts[i].text)
            }
            Row(text.toString(), parts.minOf { it.left }, parts.minOf { it.top }, parts.maxOf { it.bottom })
        }
    }

    private fun normalizeBlanks(s: String) =
        s.replace(underscoreBlank, BLANK).replace(dottedBlank, BLANK)

    private fun centerY(l: OcrLine) = (l.top + l.bottom) / 2f

    private fun medianCharWidth(lines: List<OcrLine>): Float {
        val widths = lines.filter { it.text.length >= 4 }.map { (it.right - it.left).toFloat() / it.text.length }
        return if (widths.isEmpty()) 10f else median(widths).coerceAtLeast(4f)
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val s = values.sorted()
        return s[s.size / 2]
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
