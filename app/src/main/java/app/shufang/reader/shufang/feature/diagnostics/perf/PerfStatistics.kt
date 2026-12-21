@file:Suppress("ReturnCount", "MagicNumber")

package app.shufang.reader.shufang.feature.diagnostics.perf

import kotlin.math.ceil
import kotlin.math.round

/** 纯函数统计工具：分位数、帧预算 / 掉帧判定、低内存水位判断。 */
object PerfStatistics {

    const val DEFAULT_REFRESH_HZ: Float = 60f
    const val DEFAULT_LOW_MEMORY_WATERMARK_BYTES: Long = 192L * 1024L * 1024L
    private const val MILLIS_PER_SECOND: Double = 1000.0
    private const val PERCENT_MAX: Double = 100.0
    private const val PERCENT_SCALE: Double = 100.0

    /** 归一化刷新率：非法或过小回落到 60 Hz。 */
    fun normalizeRefreshHz(refreshHz: Float): Float =
        if (refreshHz.isFinite() && refreshHz > 1f) refreshHz else DEFAULT_REFRESH_HZ

    /** 单帧预算（ms）。 */
    fun frameBudgetMs(refreshHz: Float): Double = MILLIS_PER_SECOND / normalizeRefreshHz(refreshHz)

    /** 超过当前刷新率对应的单帧预算即视为掉帧帧。 */
    fun isJankFrame(durationMs: Double, refreshHz: Float): Boolean =
        durationMs > frameBudgetMs(refreshHz)

    /**
     * 最近秩法（nearest-rank）分位数：`rank = ceil(p / 100 * n)`，取升序数组第 rank 个。
     * 空数组返回 0。
     */
    fun percentile(sortedAscending: List<Double>, percentile: Double): Double {
        if (sortedAscending.isEmpty()) return 0.0
        val clamped = percentile.coerceIn(0.0, PERCENT_MAX)
        if (clamped <= 0.0) return sortedAscending.first()
        val rank = ceil(clamped / PERCENT_MAX * sortedAscending.size).toInt()
            .coerceIn(1, sortedAscending.size)
        return sortedAscending[rank - 1]
    }

    /** 对未排序样本求分位数。 */
    fun percentileOfUnsorted(samples: List<Double>, percentile: Double): Double {
        if (samples.isEmpty()) return 0.0
        return percentile(samples.sorted(), percentile)
    }

    /** 由缓冲中的帧样本与会话累计计数生成掉帧统计。 */
    fun computeFrameStats(
        samples: List<FrameSample>,
        totalFrames: Long,
        jankFrames: Long,
        maxConsecutiveJank: Int,
        refreshHz: Float
    ): FrameStats {
        val sorted = samples.map { it.durationMs }.sorted()
        val jankRate = if (totalFrames > 0L) {
            jankFrames.toDouble() / totalFrames.toDouble() * PERCENT_MAX
        } else {
            0.0
        }
        return FrameStats(
            sampleCount = sorted.size,
            totalFrames = totalFrames,
            jankFrames = jankFrames,
            jankRatePercent = round2(jankRate),
            p50Ms = round2(percentile(sorted, 50.0)),
            p95Ms = round2(percentile(sorted, 95.0)),
            p99Ms = round2(percentile(sorted, 99.0)),
            refreshHz = normalizeRefreshHz(refreshHz),
            maxConsecutiveJank = maxConsecutiveJank
        )
    }

    /** 低内存水位警戒：系统报低内存，或可用内存低于阈值。 */
    fun isLowMemoryWatermark(availableBytes: Long, systemLowMemory: Boolean, watermarkBytes: Long): Boolean =
        systemLowMemory || (availableBytes >= 0L && availableBytes < watermarkBytes)

    fun round2(value: Double): Double = round(value * PERCENT_SCALE) / PERCENT_SCALE
}
