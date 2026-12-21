@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.diagnostics.perf

import app.shufang.reader.domain.model.BookFormat as DomainBookFormat
import app.shufang.reader.shufang.feature.diagnostics.DeviceInfo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯 JVM 单测：开书打点接线器把分段耗时写入 bookOpen 记录，并出现在导出 JSON 中。 */
class PerfBookOpenTrackerTest {

    private fun enabledMonitor(clock: () -> Long = { 1_700_000_000_000L }): PerfMonitor =
        PerfMonitor(clock = clock, initialSettings = PerfMonitorSettings(enabled = true))

    @Test
    fun enabledMonitor_recordsBookOpenAndExportsHashedIdWithoutTitle() {
        var nanos = 0L
        val monitor = enabledMonitor()
        val tracker = PerfBookOpenTracker(monitorProvider = { monitor }, nanoClock = { nanos })

        assertTrue(tracker.begin(DomainBookFormat.EPUB, bookId = "非常私密书名-123"))
        assertTrue(tracker.isActive)
        tracker.updateFileSize(12_345_678L)
        nanos += 12_000_000L
        tracker.markDiskReadDone()
        tracker.updateWebViewState(WebViewState.COLD)
        nanos += 180_000_000L
        tracker.updateWordCount(120_000L)
        tracker.markParseDone()
        nanos += 40_000_000L
        tracker.markHydrateDone()
        nanos += 88_000_000L
        assertTrue(tracker.finishOnFirstVisible())
        assertFalse(tracker.isActive)

        val snapshot = monitor.snapshot()
        assertEquals(1, snapshot.bookOpens.size)
        val record = snapshot.bookOpens.single()
        assertEquals(BookFormat.EPUB, record.format)
        assertEquals(12_345_678L, record.fileSizeBytes)
        assertEquals(120_000L, record.wordCount)
        assertEquals(WebViewState.COLD, record.webViewState)
        assertEquals(12L, record.diskReadMs)
        assertEquals(180L, record.parseMs)
        assertEquals(40L, record.hydrateMs)
        assertEquals(88L, record.firstVisibleMs)
        assertEquals(320L, record.totalMs)
        val expectedHash = monitor.hashBookId("非常私密书名-123")
        assertEquals(expectedHash, record.bookIdHash)
        assertTrue(Regex("^[0-9a-f]{16}$").matches(expectedHash))

        val report = PerfExporter(
            redactor = monitor.redactor,
            deviceInfoProvider = { DeviceInfo("0.5.0-m3", "25053RT47C", "Android 17 (API 37)") },
            clock = { 1_700_000_001_000L },
            appVersion = "0.5.0-m3"
        ).generate(snapshot, PerfExportFormat.JSON)
        val root = JSONObject(report.content)
        assertEquals(1, root.getJSONObject("summary").getJSONObject("bookOpen").getInt("count"))
        assertEquals(
            "EPUB",
            root.getJSONObject("summary").getJSONObject("bookOpen")
                .getJSONObject("latest").getString("format")
        )
        val records = root.getJSONObject("records").getJSONArray("bookOpens")
        assertEquals(1, records.length())
        val exported = records.getJSONObject(0)
        assertEquals(expectedHash, exported.getString("bookIdHash"))
        assertTrue(exported.isNull("bookTitle"))
        assertFalse(report.content.contains("非常私密书名-123"))
    }

    @Test
    fun disabledMonitor_recordsNothingAndStaysInactive() {
        val monitor = PerfMonitor(initialSettings = PerfMonitorSettings(enabled = false))
        val tracker = PerfBookOpenTracker(monitorProvider = { monitor }, nanoClock = { 0L })
        assertFalse(tracker.begin(DomainBookFormat.TXT, bookId = "book-1"))
        assertFalse(tracker.isActive)
        tracker.markDiskReadDone()
        tracker.markParseDone()
        tracker.markHydrateDone()
        assertFalse(tracker.finishOnFirstVisible())
        assertEquals(0, monitor.snapshot().bookOpens.size)
    }

    @Test
    fun missingMonitor_recordsNothing() {
        val tracker = PerfBookOpenTracker(monitorProvider = { null }, nanoClock = { 0L })
        assertFalse(tracker.begin(DomainBookFormat.PDF, bookId = "book-1"))
        assertFalse(tracker.finishOnFirstVisible())
    }

    @Test
    fun beginTwice_replacesPreviousTraceWithoutRecordingStale() {
        var nanos = 0L
        val monitor = enabledMonitor()
        val tracker = PerfBookOpenTracker(monitorProvider = { monitor }, nanoClock = { nanos })
        assertTrue(tracker.begin(DomainBookFormat.EPUB, bookId = "book-a"))
        nanos += 50_000_000L
        assertTrue(tracker.begin(DomainBookFormat.TXT, bookId = "book-b"))
        nanos += 30_000_000L
        assertTrue(tracker.finishOnFirstVisible())

        val opens = monitor.snapshot().bookOpens
        assertEquals(1, opens.size)
        assertEquals(BookFormat.TXT, opens.single().format)
        assertEquals(monitor.hashBookId("book-b"), opens.single().bookIdHash)
    }

    @Test
    fun cancel_discardsPendingTrace() {
        val monitor = enabledMonitor()
        val tracker = PerfBookOpenTracker(monitorProvider = { monitor }, nanoClock = { 0L })
        assertTrue(tracker.begin(DomainBookFormat.EPUB, bookId = "book-a"))
        tracker.cancel()
        assertFalse(tracker.isActive)
        assertFalse(tracker.finishOnFirstVisible())
        assertEquals(0, monitor.snapshot().bookOpens.size)
    }

    @Test
    fun domainFormatMapping_coversAllReaderFormats() {
        assertEquals(BookFormat.EPUB, DomainBookFormat.EPUB.toPerfBookFormat())
        assertEquals(BookFormat.PDF, DomainBookFormat.PDF.toPerfBookFormat())
        assertEquals(BookFormat.TXT, DomainBookFormat.TXT.toPerfBookFormat())
        assertEquals(BookFormat.MARKDOWN, DomainBookFormat.MARKDOWN.toPerfBookFormat())
        assertEquals(BookFormat.MOBI, DomainBookFormat.MOBI.toPerfBookFormat())
        assertEquals(BookFormat.MOBI, DomainBookFormat.AZW3.toPerfBookFormat())
        assertEquals(BookFormat.FB2, DomainBookFormat.FB2.toPerfBookFormat())
        assertEquals(BookFormat.CBZ, DomainBookFormat.CBZ.toPerfBookFormat())
        assertEquals(BookFormat.UNKNOWN, DomainBookFormat.DOCX.toPerfBookFormat())
    }
}
