package app.shufang.reader.shufang.feature.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * 纯 JVM 单测：历史退出原因过滤规则、timestamp 去重、中文描述映射与 trace 前缀安全读取。
 */
class HistoricalExitReasonCollectorTest {

    private fun record(
        timestamp: Long,
        reason: Int = HistoricalExitReasonCollector.REASON_CRASH_NATIVE,
        description: String? = null,
        processName: String? = "app.shufang.reader",
        status: Int = 0
    ) = HistoricalExitRecord(
        timestamp = timestamp,
        reason = reason,
        description = description,
        processName = processName,
        status = status
    )

    @Test
    fun abnormalReasons_areCollected() {
        val abnormal = listOf(
            HistoricalExitReasonCollector.REASON_UNKNOWN,
            HistoricalExitReasonCollector.REASON_EXIT_SELF,
            HistoricalExitReasonCollector.REASON_SIGNALED,
            HistoricalExitReasonCollector.REASON_LOW_MEMORY,
            HistoricalExitReasonCollector.REASON_CRASH,
            HistoricalExitReasonCollector.REASON_CRASH_NATIVE,
            HistoricalExitReasonCollector.REASON_ANR,
            HistoricalExitReasonCollector.REASON_INITIALIZATION_FAILURE,
            HistoricalExitReasonCollector.REASON_EXCESSIVE_RESOURCE_USAGE,
            HistoricalExitReasonCollector.REASON_DEPENDENCY_DIED,
            HistoricalExitReasonCollector.REASON_OTHER,
            HistoricalExitReasonCollector.REASON_FREEZER
        )
        for (reason in abnormal) {
            assertTrue("reason=$reason 应视为异常退出", HistoricalExitReasonCollector.isAbnormalExitReason(reason))
        }
    }

    @Test
    fun normalReasons_areIgnored() {
        val normal = listOf(
            HistoricalExitReasonCollector.REASON_USER_REQUESTED,
            HistoricalExitReasonCollector.REASON_USER_STOPPED,
            HistoricalExitReasonCollector.REASON_PACKAGE_UPDATED,
            HistoricalExitReasonCollector.REASON_PACKAGE_STATE_CHANGE,
            HistoricalExitReasonCollector.REASON_PERMISSION_CHANGE,
            99
        )
        for (reason in normal) {
            assertFalse("reason=$reason 不应写入日志", HistoricalExitReasonCollector.isAbnormalExitReason(reason))
        }
    }

    @Test
    fun reasonDescriptions_areChineseAndDistinct() {
        val reasons = (0..HistoricalExitReasonCollector.REASON_PACKAGE_UPDATED).toList()
        val descriptions = reasons.map(HistoricalExitReasonCollector::describeReason)
        assertEquals("每个已知原因都应有独立描述", reasons.size, descriptions.toSet().size)
        for (description in descriptions) {
            assertTrue("描述不能为空", description.isNotBlank())
            assertTrue(
                "描述应包含中文：$description",
                description.any { char -> char in '\u4e00'..'\u9fff' }
            )
        }
        assertTrue(HistoricalExitReasonCollector.describeReason(HistoricalExitReasonCollector.REASON_CRASH_NATIVE).contains("Native"))
        assertTrue(HistoricalExitReasonCollector.describeReason(HistoricalExitReasonCollector.REASON_ANR).contains("ANR"))
        assertTrue(HistoricalExitReasonCollector.describeReason(HistoricalExitReasonCollector.REASON_LOW_MEMORY).contains("内存"))
        assertTrue(HistoricalExitReasonCollector.describeReason(HistoricalExitReasonCollector.REASON_CRASH).contains("崩溃"))
        assertEquals("未知原因（404）", HistoricalExitReasonCollector.describeReason(404))
    }

    @Test
    fun selectPending_skipsConsumedTimestamp_andSortsAscending() {
        val records = listOf(
            record(timestamp = 300L, reason = HistoricalExitReasonCollector.REASON_CRASH),
            record(timestamp = 100L, reason = HistoricalExitReasonCollector.REASON_ANR),
            record(timestamp = 500L, reason = HistoricalExitReasonCollector.REASON_CRASH_NATIVE)
        )
        val pending = HistoricalExitReasonCollector.selectPending(records, lastConsumedTimestamp = 100L)
        assertEquals(listOf(300L, 500L), pending.map { it.timestamp })
    }

    @Test
    fun selectPending_dedupesSameTimestamp_keepingFirstAbnormal() {
        val records = listOf(
            record(timestamp = 200L, reason = HistoricalExitReasonCollector.REASON_USER_REQUESTED),
            record(timestamp = 200L, reason = HistoricalExitReasonCollector.REASON_CRASH_NATIVE),
            record(timestamp = 200L, reason = HistoricalExitReasonCollector.REASON_ANR),
            record(timestamp = 300L, reason = HistoricalExitReasonCollector.REASON_CRASH)
        )
        val pending = HistoricalExitReasonCollector.selectPending(records, lastConsumedTimestamp = 0L)
        assertEquals(listOf(200L, 300L), pending.map { it.timestamp })
        assertEquals(HistoricalExitReasonCollector.REASON_CRASH_NATIVE, pending[0].reason)
    }

    @Test
    fun selectPending_filtersNormalReasons() {
        val records = listOf(
            record(timestamp = 10L, reason = HistoricalExitReasonCollector.REASON_USER_REQUESTED),
            record(timestamp = 20L, reason = HistoricalExitReasonCollector.REASON_PACKAGE_UPDATED),
            record(timestamp = 30L, reason = HistoricalExitReasonCollector.REASON_ANR)
        )
        val pending = HistoricalExitReasonCollector.selectPending(records, lastConsumedTimestamp = 0L)
        assertEquals(listOf(30L), pending.map { it.timestamp })
    }

    @Test
    fun nextLastConsumedTimestamp_isMonotonic_andUsesNewestRecord() {
        val records = listOf(record(100L), record(400L), record(250L))
        assertEquals(400L, HistoricalExitReasonCollector.nextLastConsumedTimestamp(0L, records))
        assertEquals(500L, HistoricalExitReasonCollector.nextLastConsumedTimestamp(500L, records))
        assertEquals(123L, HistoricalExitReasonCollector.nextLastConsumedTimestamp(123L, emptyList()))
    }

    @Test
    fun readTracePrefix_readsAtMostEightKb_andClosesStream() {
        val bytes = ByteArray(HistoricalExitReasonCollector.MAX_TRACE_BYTES * 3) { 'A'.code.toByte() }
        val stream = TrackingInputStream(ByteArrayInputStream(bytes))
        val prefix = HistoricalExitReasonCollector.readTracePrefix(stream)
        assertEquals(HistoricalExitReasonCollector.MAX_TRACE_BYTES.coerceAtMost(bytes.size), prefix.length)
        assertEquals(HistoricalExitReasonCollector.MAX_TRACE_BYTES, prefix.length)
        assertTrue("读取后必须关闭流", stream.closed)
    }

    @Test
    fun readTracePrefix_decodesUtf8_andHonorsSmallerLimit() {
        val text = "Native crash trace 中文行 🔥\n".repeat(8)
        val fullStream = TrackingInputStream(ByteArrayInputStream(text.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(text, HistoricalExitReasonCollector.readTracePrefix(fullStream))
        assertTrue(fullStream.closed)

        val limited = ByteArrayInputStream("0123456789".toByteArray(StandardCharsets.UTF_8))
        assertEquals("0123", HistoricalExitReasonCollector.readTracePrefix(limited, maxBytes = 4))
    }

    @Test
    fun readTracePrefix_swallowsReadException_andClosesStream() {
        val stream = object : InputStream() {
            var closed = false
            override fun read(): Int = throw IOException("boom")
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = throw IOException("boom")
            override fun close() {
                closed = true
            }
        }
        assertEquals("", HistoricalExitReasonCollector.readTracePrefix(stream))
        assertTrue("读取异常时也必须关闭流", stream.closed)
    }

    @Test
    fun buildExitMessage_andExtra_includeChineseReasonAndMetadata() {
        val record = record(
            timestamp = 1_700_000_000_000L,
            reason = HistoricalExitReasonCollector.REASON_CRASH_NATIVE,
            description = "Killed by signal 11 (SIGSEGV)",
            processName = "app.shufang.reader",
            status = 11
        )
        val message = HistoricalExitReasonCollector.buildExitMessage(
            record,
            trace = "backtrace:\n  #00 pc 0000000000012345"
        )
        assertTrue(message.contains("Native 原生崩溃"))
        assertTrue(message.contains("reason=5"))
        assertTrue(message.contains("app.shufang.reader"))
        assertTrue(message.contains("SIGSEGV"))
        assertTrue(message.contains("trace "))
        val extra = HistoricalExitReasonCollector.buildExitExtra(record)
        assertEquals("Native 原生崩溃", extra["exitReason"])
        assertEquals("5", extra["exitReasonCode"])
        assertEquals("1700000000000", extra["exitTimestamp"])
        assertEquals("11", extra["exitStatus"])
        assertEquals("app.shufang.reader", extra["exitProcess"])
        assertEquals("Killed by signal 11 (SIGSEGV)", extra["exitDescription"])
    }

    private class TrackingInputStream(private val delegate: InputStream) : InputStream() {
        var closed: Boolean = false

        override fun read(): Int = delegate.read()

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            delegate.read(buffer, offset, length)

        override fun close() {
            closed = true
            delegate.close()
        }
    }
}
