package com.huangder.lumibooks.shufang.feature.diagnostics

import java.util.concurrent.TimeUnit

/**
 * 随身书房诊断日志保留策略（纯 Kotlin，可单测）。
 *
 * 硬规范（用户 2026-12-20 锁死）：
 * 1. [enabled] 总开关**默认关闭**；关闭时引擎零磁盘写入、极低开销。
 * 2. 开启后默认永久保留：[retentionDays] 与 [maxSizeMb] 均为 null 时既不按时间删、也不按大小删。
 * 3. 按时间删除可关闭（null）或自定义天数（7 / 14 / 30 / 90 …天）。
 * 4. 按大小上限删除可关闭（null）或自定义 MB（50 / 100 / 200 …MB），超出按最旧条目/分片 FIFO 删除。
 * 5. 两项同时设置时：**哪个先达到就先按哪个逻辑删（OR 触发）**——见 [LogRetentionEngine.enforcePolicyLocked]。
 */
data class LogRetentionPolicy(
    /** 总开关：默认关闭。关闭时所有记录入口直接返回，不触碰磁盘。 */
    val enabled: Boolean = false,
    /** 自动删除天数；null（或 <= 0）表示永久保留，不按时间删除。 */
    val retentionDays: Int? = null,
    /** 日志总大小上限（MB）；null（或 <= 0）表示无上限，不按大小删除。 */
    val maxSizeMb: Int? = null
) {
    /** 归一化：非法天数/大小一律视作「关闭该规则」。 */
    fun normalized(): LogRetentionPolicy = copy(
        retentionDays = retentionDays?.takeIf { it > 0 },
        maxSizeMb = maxSizeMb?.takeIf { it > 0 }
    )

    /** 按时间规则的毫秒阈值；null 表示不启用该规则。 */
    val retentionMillis: Long?
        get() = retentionDays?.takeIf { it > 0 }?.let { TimeUnit.DAYS.toMillis(it.toLong()) }

    /** 按大小规则的字节阈值；null 表示不启用该规则。 */
    val maxSizeBytes: Long?
        get() = maxSizeMb?.takeIf { it > 0 }?.let { it.toLong() * BYTES_PER_MB }

    val hasTimeLimit: Boolean get() = retentionMillis != null
    val hasSizeLimit: Boolean get() = maxSizeBytes != null

    companion object {
        const val BYTES_PER_MB: Long = 1024L * 1024L

        /** 截图里给出的时间选项（永久之外）。 */
        val RETENTION_DAY_OPTIONS: List<Int> = listOf(7, 14, 30, 90)

        /** 截图里给出的大小上限选项（无上限之外）。 */
        val SIZE_MB_OPTIONS: List<Int> = listOf(50, 100, 200)

        /** 默认策略：总开关关闭。 */
        val DEFAULT: LogRetentionPolicy = LogRetentionPolicy()

        /** 开启记录后的默认策略：永久保留（不做任何自动删除）。 */
        val RECORD_FOREVER: LogRetentionPolicy = LogRetentionPolicy(enabled = true)
    }
}
