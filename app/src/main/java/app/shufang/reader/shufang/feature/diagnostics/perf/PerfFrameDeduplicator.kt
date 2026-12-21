@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

/**
 * 帧回调去重器：以 `FrameMetrics.INTENDED_VSYNC_TIMESTAMP` 作为帧身份，
 * 丢弃最近窗口内已记录过的同一帧重复回调。
 *
 * 真机（Android 17 / 小米 25053RT47C）实测同一帧会被重复回调两次（时间戳与耗时完全相同），
 * 导致 `totalFrames` 与掉帧率翻倍注水；保留最近 8 帧的身份窗口，
 * 可同时覆盖晚一拍到达的重复回调。纯 Kotlin，可纯 JVM 单测。
 */
class PerfFrameDeduplicator(historySize: Int = DEFAULT_HISTORY_SIZE) {

    private val capacity = historySize.coerceAtLeast(1)
    private val recentFrameStamps = ArrayDeque<Long>(capacity)

    /**
     * 判断一帧回调是否应被记录：新帧返回 true；最近窗口内已出现过的同一帧返回 false。
     * 传入非法时间戳（≤ 0）时无法识别帧身份，保守放行。
     */
    @Synchronized
    fun accept(frameStampNanos: Long): Boolean {
        if (frameStampNanos <= 0L) return true
        if (recentFrameStamps.contains(frameStampNanos)) return false
        if (recentFrameStamps.size >= capacity) recentFrameStamps.removeFirst()
        recentFrameStamps.addLast(frameStampNanos)
        return true
    }

    @Synchronized
    fun reset() {
        recentFrameStamps.clear()
    }

    companion object {
        const val DEFAULT_HISTORY_SIZE: Int = 8
    }
}
