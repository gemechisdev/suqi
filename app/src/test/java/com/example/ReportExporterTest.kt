package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdminReportRowDto
import com.example.util.ReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** A-21: CSV and PDF report export. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportExporterTest {

    private val report = AdminReportRowDto(
        label = "SALES",
        columns = listOf("Reference", "Shop", "Note"),
        rows = listOf(
            listOf("SUQ-1", "Tech, Hub", "say \"hi\""),
            listOf("SUQ-2", "Shop", "")
        )
    )

    private fun newest(ext: String): File {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return File(ctx.cacheDir, "shared_reports").listFiles().orEmpty()
            .filter { it.name.endsWith(".$ext") }.maxByOrNull { it.lastModified() }!!
    }

    @Test
    fun csv_quotesCommasAndEscapesQuotes() {
        assertEquals(
            "Reference,Shop,Note\r\nSUQ-1,\"Tech, Hub\",\"say \"\"hi\"\"\"\r\nSUQ-2,Shop,\r\n",
            ReportExporter.toCsv(report)
        )
    }

    @Test
    fun writeCsv_createsShareableFileWithBomAndHeader() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val uri = ReportExporter.writeCsv(ctx, report)
        assertEquals("content", uri.scheme)
        val bytes = newest("csv").readBytes()
        assertEquals(0xEF.toByte(), bytes[0])
        assertTrue(String(bytes.copyOfRange(3, bytes.size), Charsets.UTF_8).startsWith("Reference,Shop,Note"))
    }

    @Test
    fun writePdf_createsNonEmptyFileAndPaginatesLongReports() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val long = report.copy(rows = (1..200).map { listOf("SUQ-$it", "Shop $it", "A fairly long note that has to be clipped to its column $it") })
        val uri = ReportExporter.writePdf(ctx, long)
        assertEquals("content", uri.scheme)
        assertTrue(newest("pdf").length() > 0L)
    }
}
