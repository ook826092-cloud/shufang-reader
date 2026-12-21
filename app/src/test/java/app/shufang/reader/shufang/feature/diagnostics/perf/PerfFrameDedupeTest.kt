@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.diagnostics.perf

import app.shufang.reader.shufang.feature.diagnostics.DeviceInfo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯 JVM 单测：同一帧重复回调按 INTENDED_VSYNC_TIMESTAMP 去重，帧数/掉帧率不再翻倍注水。 */
class PerfFrameDedupeTest {

    @Test
    fun adjacentDuplicateFrameStamp_isDropped() {
        val deduplicator = PerfFrameDeduplicator()
        assertTrue(deduplicator.accept(1_000L))
        assertFalse(deduplicator.accept(1_000L))
        assertTrue(deduplicator.accept(2_000L))
        assertTrue(deduplicator.accept(3_000L))
    }

    @Test
    fun delayedDuplicateWithinHistoryWindow_isDropped() {
        val deduplicator = PerfFrameDeduplicator()
        assertTrue(deduplicator.accept(100L))
        assertTrue(deduplicator.accept(200L))
        assertTrue(deduplicator.accept(300L))
        assertFalse(deduplicator.accept(100L))
    }

    @Test
    fun oldStampBeyondHistoryWindow_isAcceptedAgain() {
        val deduplicator = PerfFrameDeduplicator(historySize = 2)
        assertTrue(deduplicator.accept(1L))
        assertTrue(deduplicator.accept(2L))
        assertTrue(deduplicator.accept(3L))
        assertTrue(deduplicator.accept(1L))
    }

    @Test
    fun invalidStamp_isConservativelyAcceptedAndResetClearsHistory() {
        val deduplicator = PerfFrameDeduplicator()
        assertTrue(deduplicator.accept(0L))
        assertTrue(deduplicator.accept(55L))
        assertFalse(deduplicator.accept(55L))
        deduplicator.reset()
        assertTrue(deduplicator.accept(55L))
    }

    @Test
    fun dedupedDuplicateFeed_doesNotInflateStatsOrExportJson() {
        var now = 1_700_000_000_000L
        val monitor = PerfMonitor(
            clock = { now },
            initialSettings = PerfMonitorSettings(enabled = true)
        )
        val deduplicator = PerfFrameDeduplicator()
        val frames = listOf(17.808862, 18.439588, 12.582372, 38.66454)
        frames.forEachIndexed { index, durationMs ->
            val frameStampNanos = (index + 1) * 8_333_333L
            repeat(2) {
                if (deduplicator.accept(frameStampNanos)) {
                    monitor.recordFrame(durationMs, 120f)
                }
            }
        }
        now += 1_000L
        val snapshot = monitor.snapshot()
        assertEquals(4, snapshot.frameStats.sampleCount)
        assertEquals(4L, snapshot.frameStats.totalFrames)
        assertEquals(4, snapshot.frameSamples.size)

        val report = PerfExporter(
            redactor = monitor.redactor,
            deviceInfoProvider = { DeviceInfo("0.5.0-m3", "25053RT47C", "Android 17 (API 37)") },
            clock = { now },
            appVersion = "0.5.0-m3"
        ).generate(snapshot, PerfExportFormat.JSON)
        val root = JSONObject(report.content)
        val framesJson = root.getJSONObject("summary").getJSONObject("frames")
        assertEquals(4, framesJson.getInt("sampleCount"))
        assertEquals(4L, framesJson.getLong("totalFrames"))
        assertEquals(4, root.getJSONObject("records").getJSONArray("frameSamples").length())
    }
}
