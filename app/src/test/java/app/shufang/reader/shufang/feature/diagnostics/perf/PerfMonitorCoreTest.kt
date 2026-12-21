@file:Suppress("MagicNumber", "MaxLineLength", "TooManyFunctions")

package app.shufang.reader.shufang.feature.diagnostics.perf

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

/** 纯 JVM 单测：默认关零副作用、六维记录、阈值、脱敏、环形缓冲与清空。 */
class PerfMonitorCoreTest {

    private val tempDirs = ArrayList<File>()
    private var now: Long = 1_700_000_000_000L

    @Before
    fun setUp() {
        tempDirs.clear()
        now = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        for (dir in tempDirs) dir.deleteRecursively()
    }

    private fun newTempDir(): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "shufang-perf-test-${UUID.randomUUID()}")
        tempDirs.add(dir)
        return dir
    }

    private fun newMonitor(
        enabled: Boolean = true,
        gate: () -> Boolean = { true },
        config: PerfConfig = PerfConfig(),
        store: PerfSettingsStore? = null,
        writer: PerfAsyncWriter? = null
    ): PerfMonitor = PerfMonitor(
        config = config,
        settingsStore = store,
        clock = { now },
        externalGate = gate,
        asyncWriter = writer,
        initialSettings = if (store == null) PerfMonitorSettings(enabled) else null
    )

    @Test
    fun defaultOff_hasZeroSideEffectsAndNoDiskWrites() {
        val dir = newTempDir()
        val writer = PerfAsyncWriter(dir)
        val store = InMemoryPerfSettingsStore()
        val monitor = PerfMonitor(
            settingsStore = store,
            clock = { now },
            asyncWriter = writer
        )
        assertFalse(monitor.isEnabled)
        assertFalse(monitor.isRecording)
        assertFalse(monitor.recordStartup(StartupKind.COLD, 100L, 200L))
        assertFalse(monitor.recordBookOpen(sampleBookRecord()))
        assertFalse(monitor.recordFrame(5.0, 60f))
        assertFalse(monitor.recordMemory(sampleReading()))
        assertFalse(monitor.recordStall(StallKind.MAIN_THREAD_BLOCK, "main", 200L, "stack"))
        assertFalse(monitor.recordMainThreadBlock(250L, "stack"))
        assertFalse(monitor.recordSlowIo(SlowIoCategory.DISK, "read", 300L))
        assertFalse(monitor.recordNetwork(sampleNetwork()))

        val snapshot = monitor.snapshot()
        assertFalse(snapshot.enabled)
        assertFalse(snapshot.recording)
        assertEquals(0, snapshot.totalBufferedRecords)
        assertEquals(0L, snapshot.frameStats.totalFrames)
        assertTrue(snapshot.startups.isEmpty())
        assertTrue(snapshot.bookOpens.isEmpty())
        assertTrue(snapshot.memories.isEmpty())
        assertTrue(snapshot.stalls.isEmpty())
        assertTrue(snapshot.network.isEmpty())
        assertTrue(snapshot.thermal.isEmpty())

        writer.flush()
        assertFalse("总开关关闭时不应创建目录或文件", dir.exists())
        writer.close()
    }

    @Test
    fun defaultOff_bookOpenTraceReturnsNull() {
        val monitor = newMonitor(enabled = false)
        val trace = PerfBookOpenTrace.start(monitor, BookFormat.EPUB, 1024L, 1000L, WebViewState.COLD, "book-1")
        assertNull(trace)
        assertEquals(0, monitor.snapshot().bookOpens.size)
    }

    @Test
    fun logCenterGateClosed_blocksRecordingEvenWhenEnabled() {
        val monitor = newMonitor(enabled = true, gate = { false })
        assertTrue(monitor.isEnabled)
        assertFalse(monitor.isRecording)
        assertFalse(monitor.recordStartup(StartupKind.COLD, 100L, 200L))
        assertFalse(monitor.recordFrame(5.0, 60f))
        assertNotNull(monitor.snapshot())
        assertFalse(monitor.snapshot().gateOpen)
        assertFalse(monitor.snapshot().recording)
        assertEquals(0, monitor.snapshot().totalBufferedRecords)
    }

    @Test
    fun setEnabled_persistsToStoreAndStopsRecording() {
        val store = InMemoryPerfSettingsStore()
        val monitor = newMonitor(store = store)
        assertFalse(store.load().enabled)
        monitor.setEnabled(true)
        assertTrue(store.load().enabled)
        assertTrue(monitor.isRecording)
        assertTrue(monitor.recordStartup(StartupKind.COLD, 820L, 1240L))
        monitor.setEnabled(false)
        assertFalse(store.load().enabled)
        assertFalse(monitor.isRecording)
        assertFalse(monitor.recordStartup(StartupKind.COLD, 900L, 1300L))
        assertEquals(1, monitor.snapshot().startups.size)
    }

    @Test
    fun recordStartup_keepsLatestAndEvictsOldestAtCapacity() {
        val monitor = newMonitor(config = PerfConfig(maxStartups = 2))
        assertTrue(monitor.recordStartup(StartupKind.COLD, 800L, 1200L))
        now += 1000L
        assertTrue(monitor.recordStartup(StartupKind.WARM, 300L, 500L))
        now += 1000L
        assertTrue(monitor.recordStartup(StartupKind.HOT, 120L, 200L))

        val snapshot = monitor.snapshot()
        assertEquals(2, snapshot.startups.size)
        assertEquals(StartupKind.WARM, snapshot.startups[0].kind)
        assertEquals(StartupKind.HOT, snapshot.startups[1].kind)
        assertEquals(StartupKind.HOT, snapshot.latestStartup?.kind)
        assertEquals(120L, snapshot.latestStartup?.ttidMs)
        assertEquals(2, snapshot.totalBufferedRecords)
    }

    @Test
    fun bookOpenTrace_measuresStagesAndHashesBookId() {
        var nanos = 0L
        val monitor = newMonitor()
        val trace = PerfBookOpenTrace.start(
            monitor = monitor,
            format = BookFormat.EPUB,
            fileSizeBytes = 12_345_678L,
            wordCount = 120_000L,
            webViewState = WebViewState.COLD,
            bookId = "我的私密书名",
            nanoClock = { nanos }
        )
        assertNotNull(trace)
        nanos += 12_000_000L
        trace!!.markDiskReadDone()
        nanos += 180_000_000L
        trace.markParseDone()
        nanos += 40_000_000L
        trace.markHydrateDone()
        nanos += 88_000_000L
        trace.markFirstVisibleDone()
        assertTrue(trace.finish())

        val record = monitor.snapshot().latestBookOpen
        assertNotNull(record)
        assertEquals(BookFormat.EPUB, record?.format)
        assertEquals(WebViewState.COLD, record?.webViewState)
        assertEquals(12_345_678L, record?.fileSizeBytes)
        assertEquals(120_000L, record?.wordCount)
        assertEquals(12L, record?.diskReadMs)
        assertEquals(180L, record?.parseMs)
        assertEquals(40L, record?.hydrateMs)
        assertEquals(88L, record?.firstVisibleMs)
        assertEquals(320L, record?.totalMs)
        val expectedHash = monitor.hashBookId("我的私密书名")
        assertEquals(expectedHash, record?.bookIdHash)
        assertFalse(expectedHash == "我的私密书名")
        assertTrue(Regex("^[0-9a-f]{16}$").matches(expectedHash))
    }

    @Test
    fun recordBookOpen_reHashesRawTitlePassedAsBookIdHash() {
        val monitor = newMonitor(config = PerfConfig(maxBookOpens = 2))
        val rawTitle = "书名不该泄漏"
        val record = sampleBookRecord().copy(bookIdHash = rawTitle)
        assertTrue(monitor.recordBookOpen(record))
        val stored = monitor.snapshot().latestBookOpen
        assertNotNull(stored)
        assertEquals(monitor.hashBookId(rawTitle), stored?.bookIdHash)
        assertFalse(stored?.bookIdHash == rawTitle)
    }

    @Test
    fun bookOpenTrace_finishUsesMeasuredTotalWhenLargerThanStageSum() {
        var nanos = 0L
        val monitor = newMonitor()
        val trace = PerfBookOpenTrace.start(
            monitor = monitor,
            format = BookFormat.PDF,
            webViewState = WebViewState.NONE,
            nanoClock = { nanos }
        )!!
        nanos += 10_000_000L
        trace.markParseDone()
        nanos += 5_000_000L
        assertTrue(trace.finish(measuredTotalMs = 400L))
        val record = monitor.snapshot().latestBookOpen
        assertEquals(400L, record?.totalMs)
        assertEquals(10L, record?.parseMs)
        assertNull(record?.bookIdHash)
    }

    @Test
    fun recordFrame_countsJankPeakAndSlowFrame() {
        val monitor = newMonitor(
            config = PerfConfig(maxFrameSamples = 4, slowFrameThresholdMs = 100L)
        )
        assertTrue(monitor.recordFrame(5.0, 60f))
        assertTrue(monitor.recordFrame(20.0, 60f))
        assertTrue(monitor.recordFrame(6.0, 60f))
        assertTrue(monitor.recordFrame(30.0, 60f))
        assertTrue(monitor.recordFrame(200.0, 60f))

        val snapshot = monitor.snapshot()
        val stats = snapshot.frameStats
        assertEquals(4, stats.sampleCount)
        assertEquals(5L, stats.totalFrames)
        assertEquals(3L, stats.jankFrames)
        assertEquals(60.0, stats.jankRatePercent, 0.001)
        assertEquals(2, stats.maxConsecutiveJank)
        assertEquals(60f, stats.refreshHz)
        assertEquals(20.0, stats.p50Ms, 0.001)
        assertEquals(200.0, stats.p95Ms, 0.001)
        assertEquals(200.0, stats.p99Ms, 0.001)
        assertEquals(1L, snapshot.slowFrameCount)
        assertEquals(1, snapshot.stalls.size)
        assertEquals(StallKind.SLOW_FRAME, snapshot.latestStall?.kind)
        assertEquals(200L, snapshot.latestStall?.durationMs)
        assertEquals(100L, snapshot.latestStall?.thresholdMs)
    }

    @Test
    fun recordFrame_supports120HzBudgetAndIgnoresInvalidValues() {
        val monitor = newMonitor()
        assertTrue(monitor.recordFrame(8.0, 120f))
        assertTrue(monitor.recordFrame(8.4, 120f))
        assertFalse(monitor.recordFrame(0.0, 120f))
        assertFalse(monitor.recordFrame(Double.NaN, 120f))
        val stats = monitor.snapshot().frameStats
        assertEquals(120f, stats.refreshHz)
        assertEquals(2L, stats.totalFrames)
        assertEquals(1L, stats.jankFrames)
        assertEquals(0L, monitor.snapshot().slowFrameCount)
    }

    @Test
    fun recordMemory_flagsLowWatermarkAndKeepsFields() {
        val monitor = newMonitor(config = PerfConfig(maxMemories = 2, lowMemoryWatermarkBytes = 1000L))
        now = 10L
        assertTrue(monitor.recordMemory(PerfMemoryReading(300L, 512L, 200L, 900L, 8000L, false, 3L, 45L)))
        now = 20L
        assertTrue(monitor.recordMemory(PerfMemoryReading(310L, 512L, 210L, 2000L, 8000L, false, 4L, 50L)))
        now = 30L
        assertTrue(monitor.recordMemory(PerfMemoryReading(320L, 512L, 220L, 4000L, 8000L, true, 5L, 55L)))

        val snapshot = monitor.snapshot()
        assertEquals(2, snapshot.memories.size)
        assertEquals(30L, snapshot.latestMemory?.timestamp)
        assertTrue(snapshot.latestMemory?.lowMemory == true)
        assertEquals(320L, snapshot.latestMemory?.javaHeapUsedBytes)
        assertEquals(512L, snapshot.latestMemory?.javaHeapMaxBytes)
        assertEquals(220L, snapshot.latestMemory?.nativeHeapUsedBytes)
        assertEquals(5L, snapshot.latestMemory?.gcCount)
        assertEquals(55L, snapshot.latestMemory?.gcTimeMs)
        assertFalse(snapshot.memories.first().lowMemory)
    }

    @Test
    fun recordStall_enforcesThresholdsAndRedactsSensitiveText() {
        val monitor = newMonitor()
        assertFalse(monitor.recordMainThreadBlock(100L, "not over"))
        assertTrue(
            monitor.recordMainThreadBlock(
                180L,
                "token=supersecret api 192.168.1.5 user@example.com"
            )
        )
        val block = monitor.snapshot().latestStall
        assertEquals(StallKind.MAIN_THREAD_BLOCK, block?.kind)
        assertEquals("main_thread", block?.operation)
        assertEquals(180L, block?.durationMs)
        assertEquals(100L, block?.thresholdMs)
        assertFalse(block?.summary?.contains("supersecret") == true)
        assertFalse(block?.summary?.contains("192.168.1.5") == true)
        assertFalse(block?.summary?.contains("user@example.com") == true)
        assertTrue(block?.summary?.contains("[REDACTED]") == true)
        assertTrue(block?.summary?.contains("[IP]") == true)
        assertTrue(block?.summary?.contains("[EMAIL]") == true)

        assertFalse(monitor.recordSlowIo(SlowIoCategory.DISK, "read", 50L))
        assertTrue(monitor.recordSlowIo(SlowIoCategory.ROOM, "query token=leak", 80L, "slow query"))
        val ioRecord = monitor.snapshot().latestStall
        assertEquals(StallKind.SLOW_IO, ioRecord?.kind)
        assertEquals(SlowIoCategory.ROOM, ioRecord?.category)
        assertFalse(ioRecord?.operation?.contains("leak") == true)
        assertEquals(1L, monitor.snapshot().mainThreadBlockCount)
        assertEquals(1L, monitor.snapshot().slowIoCount)
        assertEquals(0L, monitor.snapshot().slowFrameCount)
    }

    @Test
    fun recordStall_slowFrameKindCountsIntoSlowFrameCounter() {
        val monitor = newMonitor(config = PerfConfig(slowFrameThresholdMs = 100L))
        assertFalse(monitor.recordStall(StallKind.SLOW_FRAME, "frame", 100L))
        assertTrue(monitor.recordStall(StallKind.SLOW_FRAME, "frame", 101L))
        assertEquals(1L, monitor.snapshot().slowFrameCount)
    }

    @Test
    fun recordNetwork_sanitizesFieldsAndKeepsLayeredDurations() {
        val monitor = newMonitor(config = PerfConfig(maxNetwork = 2))
        val record = NetworkTimingRecord(
            timestamp = now,
            method = "get",
            host = "api.example.com",
            path = "/v1/books?token=secret",
            protocolName = "http/1.1",
            statusCode = 200,
            failed = false,
            errorSummary = null,
            dnsMs = 3L,
            connectMs = 10L,
            tlsMs = 20L,
            sendMs = 2L,
            ttfbMs = 40L,
            transferMs = 30L,
            totalMs = 105L
        )
        assertTrue(monitor.recordNetwork(record))
        assertTrue(
            monitor.recordNetwork(
                record.copy(
                    method = "post",
                    host = "192.168.1.7",
                    path = "/v1/pay",
                    statusCode = null,
                    failed = true,
                    errorSummary = "timeout user@example.com"
                )
            )
        )
        val snapshot = monitor.snapshot()
        assertEquals(2, snapshot.network.size)
        val first = snapshot.network[0]
        assertEquals("GET", first.method)
        assertEquals("api.example.com", first.host)
        assertFalse(first.path.contains("secret"))
        assertEquals(3L, first.dnsMs)
        assertEquals(10L, first.connectMs)
        assertEquals(20L, first.tlsMs)
        assertEquals(2L, first.sendMs)
        assertEquals(40L, first.ttfbMs)
        assertEquals(30L, first.transferMs)
        assertEquals(105L, first.totalMs)
        val second = snapshot.latestNetwork
        assertEquals("POST", second?.method)
        assertEquals("[IP]", second?.host)
        assertTrue(second?.failed == true)
        assertFalse(second?.errorSummary?.contains("user@example.com") == true)
        assertTrue(second?.errorSummary?.contains("[EMAIL]") == true)
    }

    @Test
    fun recordThermal_clampsAndClassifiesThrottling() {
        val monitor = newMonitor()
        assertTrue(monitor.recordThermal(0))
        assertTrue(monitor.recordThermal(2))
        assertTrue(monitor.recordThermal(9))
        val snapshot = monitor.snapshot()
        assertEquals(3, snapshot.thermal.size)
        assertFalse(snapshot.thermal[0].throttling)
        assertTrue(snapshot.thermal[1].throttling)
        assertEquals(2, snapshot.thermal[1].status)
        assertEquals(6, snapshot.latestThermal?.status)
        assertEquals(6, snapshot.thermal.last().status)
        assertTrue(monitor.snapshot().latestThermal?.throttling == true)
    }

    @Test
    fun summarizeStack_keepsTopFramesAndRedactsSecrets() {
        val frames = Array(12) { index ->
            if (index == 0) StackTraceElement("com.example.Foo", "bar", "user@example.com", 10)
            else StackTraceElement("com.example.Cls", "m$index", "Cls.kt", index)
        }
        val monitor = newMonitor()
        val summary = monitor.summarizeStack(frames)
        assertTrue(summary.startsWith("at com.example.Foo.bar"))
        assertFalse(summary.contains("user@example.com"))
        assertTrue(summary.contains("[EMAIL]"))
        assertEquals(8, summary.lines().size)
    }

    @Test
    fun clear_resetsBuffersCountersAndSessionFile() {
        val dir = newTempDir()
        val writer = PerfAsyncWriter(dir)
        val monitor = newMonitor(writer = writer)
        assertTrue(monitor.recordStartup(StartupKind.COLD, 100L, 200L))
        assertTrue(monitor.recordBookOpen(sampleBookRecord()))
        assertTrue(monitor.recordFrame(5.0, 60f))
        assertTrue(monitor.recordFrame(200.0, 60f))
        assertTrue(monitor.recordMemory(sampleReading()))
        assertTrue(monitor.recordSlowIo(SlowIoCategory.DISK, "read", 120L))
        assertTrue(monitor.recordNetwork(sampleNetwork()))
        assertTrue(monitor.recordThermal(1))
        writer.flush()
        assertTrue(writer.file.exists())
        val totalBefore = monitor.snapshot().totalBufferedRecords
        assertTrue(totalBefore > 0)

        monitor.clear()
        val snapshot = monitor.snapshot()
        assertEquals(0, snapshot.totalBufferedRecords)
        assertEquals(0L, snapshot.frameStats.totalFrames)
        assertEquals(0L, snapshot.slowFrameCount)
        assertEquals(0L, snapshot.mainThreadBlockCount)
        assertEquals(0L, snapshot.slowIoCount)
        assertFalse(writer.file.exists())
        monitor.close()
    }

    private fun sampleBookRecord(): BookOpenRecord = BookOpenRecord(
        timestamp = now,
        format = BookFormat.TXT,
        fileSizeBytes = 2048L,
        wordCount = 500L,
        webViewState = WebViewState.NONE,
        diskReadMs = 1L,
        parseMs = 2L,
        hydrateMs = 3L,
        firstVisibleMs = 4L,
        totalMs = 10L
    )

    private fun sampleReading(): PerfMemoryReading = PerfMemoryReading(
        javaHeapUsedBytes = 100L,
        javaHeapMaxBytes = 200L,
        nativeHeapUsedBytes = 50L,
        availableBytes = 5000L,
        totalBytes = 8000L,
        systemLowMemory = false,
        gcCount = 1L,
        gcTimeMs = 2L
    )

    private fun sampleNetwork(): NetworkTimingRecord = NetworkTimingRecord(
        timestamp = now,
        method = "GET",
        host = "api.example.com",
        path = "/v1/ping",
        statusCode = 200,
        totalMs = 42L
    )
}
