@file:Suppress("ReturnCount")

package app.shufang.reader.shufang.feature.diagnostics.perf

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 导出格式化工具（统一 UTF-8 本地时间、Locale.US 数字格式）。 */
object PerfExportFormatting {

    private const val BYTES_PER_KB: Double = 1024.0
    private const val BYTES_PER_MB: Double = 1024.0 * 1024.0
    private const val BYTES_PER_GB: Double = 1024.0 * 1024.0 * 1024.0
    private const val HZ_INTEGER_TOLERANCE: Float = 0.05f

    fun formatLocalTime(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        formatter.timeZone = TimeZone.getDefault()
        return formatter.format(Date(epochMs))
    }

    fun formatIso(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US)
        formatter.timeZone = TimeZone.getDefault()
        return formatter.format(Date(epochMs))
    }

    fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

    fun formatTwoDecimals(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun formatRefreshHz(refreshHz: Float): String {
        val hz = PerfStatistics.normalizeRefreshHz(refreshHz)
        return if (kotlin.math.abs(hz - kotlin.math.round(hz)) < HZ_INTEGER_TOLERANCE) {
            String.format(Locale.US, "%.0f", hz)
        } else {
            String.format(Locale.US, "%.1f", hz)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < BYTES_PER_KB.toLong()) return "$bytes B"
        val kb = bytes / BYTES_PER_KB
        if (kb < BYTES_PER_KB) return String.format(Locale.US, "%.1f KB", kb)
        val mb = bytes / BYTES_PER_MB
        if (mb < BYTES_PER_KB) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", bytes / BYTES_PER_GB)
    }
}
