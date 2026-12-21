package app.shufang.reader.shufang.net

import android.os.Build
import app.shufang.reader.BuildConfig

/**
 * 网页抓取 User-Agent 动态拼装：
 * Android 版本取 `Build.VERSION.RELEASE`，应用版本取 `BuildConfig.VERSION_NAME`，
 * 不再写死 `Android 15` / `ShufangReader/0.1`。
 */
object ShufangUserAgent {

    fun current(component: String): String = build(
        component = component,
        androidVersion = runCatching { Build.VERSION.RELEASE }.getOrNull(),
        appVersion = runCatching { BuildConfig.VERSION_NAME }.getOrNull()
    )

    /** 纯函数便于 JVM 单测（不触碰 Android 静态字段；纯 JVM 单测下系统字段可能为 null）。 */
    internal fun build(component: String, androidVersion: String?, appVersion: String?): String {
        val android = androidVersion?.trim().orEmpty().ifEmpty { "unknown" }
        val app = appVersion?.trim().orEmpty().ifEmpty { "unknown" }
        val suffix = component.trim()
        val base = "Mozilla/5.0 (Linux; Android $android) ShufangReader/$app"
        return if (suffix.isEmpty()) base else "$base $suffix"
    }
}
