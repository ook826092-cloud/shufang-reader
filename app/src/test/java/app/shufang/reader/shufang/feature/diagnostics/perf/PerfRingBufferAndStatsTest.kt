@file:Suppress("MagicNumber", "MaxLineLength", "TooManyFunctions")

package app.shufang.reader.shufang.feature.diagnostics.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 纯 JVM 单测：环形缓冲上限淘汰与线程安全、P50/P95/P99 分位计算、帧预算与低内存阈值。 */
class PerfRingBufferAndStatsTest {

    @Test
    fun ringBuffer_evictsOldestAtCapacity() {
        val buffer = PerfRingBuffer<Int>(3)
        assertEquals(3, buffer.capacity)
        for (value in 1..5) buffer.add(value)
        assertEquals(listOf(3, 4, 5), buffer.snapshot())
        assertEquals(3, buffer.size())
        assertEquals(5L, buffer.totalAdded())
        assertEquals(2L, buffer.evicted())
        assertFalse(buffer.isEmpty())
    }

    @Test
    fun ringBuffer_resetClearsItemsAndCounters() {
        val buffer = PerfRingBuffer<String>(2)
        buffer.add("a")
        buffer.add("b")
        buffer.add("c")
        assertEquals(listOf("b", "c"), buffer.snapshot())
        buffer.reset()
        assertTrue(buffer.isEmpty())
        assertEquals(0, buffer.size())
        assertEquals(0L, buffer.totalAdded())
        assertEquals(0L, buffer.evicted())
    }

    @Test
    fun ringBuffer_rejectsNonPositiveCapacity() {
        try {
            PerfRingBuffer<Int>(0)
            fail("容量 0 应抛 IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertEquals("capacity must be positive", expected.message)
        }
    }

    @Test
    fun ringBuffer_isThreadSafeUnderConcurrentWriters() {
        val capacity = 100
        val threads = 4
        val perThread = 500
        val buffer = PerfRingBuffer<Int>(capacity)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(threads)
        repeat(threads) { threadIndex ->
            pool.execute {
                start.await(2, TimeUnit.SECONDS)
                repeat(perThread) { index ->
                    buffer.add(threadIndex * perThread + index)
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(capacity, buffer.size())
        assertEquals((threads * perThread).toLong(), buffer.totalAdded())
        assertEquals((threads * perThread - capacity).toLong(), buffer.evicted())
        // 任意时刻快照都不得超过上限。
        assertTrue(buffer.snapshot().size <= capacity)
    }

    @Test
    fun percentile_nearestRankOnHundredSamples() {
        val samples = (1..100).map { it.toDouble() }
        assertEquals(50.0, PerfStatistics.percentile(samples, 50.0), 0.0)
        assertEquals(95.0, PerfStatistics.percentile(samples, 95.0), 0.0)
        assertEquals(99.0, PerfStatistics.percentile(samples, 99.0), 0.0)
        assertEquals(1.0, PerfStatistics.percentile(samples, 0.0), 0.0)
        assertEquals(100.0, PerfStatistics.percentile(samples, 100.0), 0.0)
    }

    @Test
    fun percentile_smallSampleAndEmpty() {
        val ten = (1..10).map { it.toDouble() }
        assertEquals(5.0, PerfStatistics.percentile(ten, 50.0), 0.0)
        assertEquals(10.0, PerfStatistics.percentile(ten, 95.0), 0.0)
        assertEquals(10.0, PerfStatistics.percentile(ten, 99.0), 0.0)
        assertEquals(0.0, PerfStatistics.percentile(emptyList(), 95.0), 0.0)
        assertEquals(0.0, PerfStatistics.percentileOfUnsorted(emptyList(), 50.0), 0.0)
        assertEquals(95.0, PerfStatistics.percentileOfUnsorted(listOf(95.0, 1.0, 50.0, 99.0, 2.0), 80.0), 0.0)
    }

    @Test
    fun frameBudget_matchesRefreshRate() {
        assertEquals(16.6667, PerfStatistics.frameBudgetMs(60f), 0.001)
        assertEquals(8.3333, PerfStatistics.frameBudgetMs(120f), 0.001)
        assertEquals(16.6667, PerfStatistics.frameBudgetMs(0f), 0.001)
        assertEquals(60f, PerfStatistics.normalizeRefreshHz(Float.NaN))
    }

    @Test
    fun jankThreshold_usesFrameBudget() {
        assertFalse(PerfStatistics.isJankFrame(16.0, 60f))
        assertTrue(PerfStatistics.isJankFrame(17.0, 60f))
        assertFalse(PerfStatistics.isJankFrame(8.3, 120f))
        assertTrue(PerfStatistics.isJankFrame(8.4, 120f))
        assertTrue(PerfStatistics.isJankFrame(100.1, 60f))
    }

    @Test
    fun computeFrameStats_aggregatesQuantilesAndJankRate() {
        val samples = listOf(
            FrameSample(1L, 5.0, 60f),
            FrameSample(2L, 20.0, 60f),
            FrameSample(3L, 30.0, 60f),
            FrameSample(4L, 6.0, 60f)
        )
        val stats = PerfStatistics.computeFrameStats(
            samples = samples,
            totalFrames = 4L,
            jankFrames = 2L,
            maxConsecutiveJank = 2,
            refreshHz = 60f
        )
        assertEquals(4, stats.sampleCount)
        assertEquals(50.0, stats.jankRatePercent, 0.001)
        assertEquals(6.0, stats.p50Ms, 0.001)
        assertEquals(30.0, stats.p95Ms, 0.001)
        assertEquals(30.0, stats.p99Ms, 0.001)
        assertEquals(60f, stats.refreshHz)
        assertEquals(2, stats.maxConsecutiveJank)
    }

    @Test
    fun computeFrameStats_emptySamplesIsSafe() {
        val stats = PerfStatistics.computeFrameStats(emptyList(), 0L, 0L, 0, 0f)
        assertEquals(0, stats.sampleCount)
        assertEquals(0.0, stats.jankRatePercent, 0.001)
        assertEquals(0.0, stats.p50Ms, 0.001)
        assertEquals(60f, stats.refreshHz)
    }

    @Test
    fun lowMemoryWatermark_flagsLowAndSystemPressure() {
        val threshold = 192L * 1024L * 1024L
        assertTrue(PerfStatistics.isLowMemoryWatermark(threshold - 1L, false, threshold))
        assertFalse(PerfStatistics.isLowMemoryWatermark(threshold, false, threshold))
        assertFalse(PerfStatistics.isLowMemoryWatermark(threshold * 4L, false, threshold))
        assertTrue(PerfStatistics.isLowMemoryWatermark(threshold * 4L, true, threshold))
    }

    @Test
    fun thermalStatuses_clampAndClassify() {
        assertEquals(0, ThermalStatuses.clamp(-3))
        assertEquals(6, ThermalStatuses.clamp(99))
        assertFalse(ThermalStatuses.isThrottling(0))
        assertFalse(ThermalStatuses.isThrottling(1))
        assertTrue(ThermalStatuses.isThrottling(2))
        assertTrue(ThermalStatuses.isThrottling(6))
        assertEquals("正常", ThermalStatuses.label(0))
        assertEquals("轻微发热", ThermalStatuses.label(1))
        assertEquals("中度降频", ThermalStatuses.label(2))
        assertEquals("严重降频", ThermalStatuses.label(3))
        assertEquals("关机", ThermalStatuses.label(6))
    }
}
