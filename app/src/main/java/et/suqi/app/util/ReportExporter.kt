package et.suqi.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import et.suqi.app.data.model.AdminReportRowDto
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A-21: writes an admin report to a CSV or PDF file in the cache and shares it through FileProvider. */
object ReportExporter {

    private const val DIR = "shared_reports"

    /** RFC 4180 style CSV; writeCsv prepends a UTF-8 BOM so Excel reads Amharic / Oromo text correctly. */
    fun toCsv(report: AdminReportRowDto): String {
        fun cell(value: String): String {
            val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
            return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
        }
        val sb = StringBuilder()
        sb.append(report.columns.joinToString(",") { cell(it) }).append("\r\n")
        report.rows.forEach { row -> sb.append(row.joinToString(",") { cell(it) }).append("\r\n") }
        return sb.toString()
    }

    fun writeCsv(context: Context, report: AdminReportRowDto): Uri {
        val file = newFile(context, report, "csv")
        file.outputStream().use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            out.write(toCsv(report).toByteArray(Charsets.UTF_8))
        }
        return uriFor(context, file)
    }

    /** A4 landscape, repeating header row, text clipped to its column. */
    fun writePdf(context: Context, report: AdminReportRowDto): Uri {
        val pageWidth = 842
        val pageHeight = 595
        val margin = 36f
        val rowHeight = 22f
        val columns = report.columns.ifEmpty { listOf(report.label) }
        val colWidth = (pageWidth - margin * 2) / columns.size

        val titlePaint = Paint().apply { isAntiAlias = true; textSize = 16f; typeface = Typeface.DEFAULT_BOLD }
        val headPaint = Paint().apply { isAntiAlias = true; textSize = 10f; typeface = Typeface.DEFAULT_BOLD }
        val cellPaint = Paint().apply { isAntiAlias = true; textSize = 10f }
        val linePaint = Paint().apply { strokeWidth = 0.6f; color = 0xFFBBBBBB.toInt() }

        fun fit(text: String, paint: Paint): String {
            val maxWidth = colWidth - 8f
            if (paint.measureText(text) <= maxWidth) return text
            val count = paint.breakText(text, true, maxWidth - paint.measureText("\u2026"), null)
            return text.take(count) + "\u2026"
        }

        val document = PdfDocument()
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin

        fun header() {
            canvas.drawText("Suqi \u00B7 ${report.label}", margin, y + 12f, titlePaint)
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            canvas.drawText(stamp, pageWidth - margin - cellPaint.measureText(stamp), y + 12f, cellPaint)
            y += 32f
            columns.forEachIndexed { i, c -> canvas.drawText(fit(c, headPaint), margin + i * colWidth + 4f, y + 12f, headPaint) }
            y += rowHeight
            canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, linePaint)
        }
        header()

        report.rows.forEach { row ->
            if (y + rowHeight > pageHeight - margin) {
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin
                header()
            }
            columns.indices.forEach { i ->
                canvas.drawText(fit(row.getOrElse(i) { "" }, cellPaint), margin + i * colWidth + 4f, y + 12f, cellPaint)
            }
            y += rowHeight
            canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, linePaint)
        }
        document.finishPage(page)

        val file = newFile(context, report, "pdf")
        try {
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return uriFor(context, file)
    }

    fun share(context: Context, uri: Uri, mimeType: String, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun newFile(context: Context, report: AdminReportRowDto, extension: String): File {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeLabel = report.label.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "report" }
        return File(dir, "suqi_${safeLabel}_$stamp.$extension")
    }

    private fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
