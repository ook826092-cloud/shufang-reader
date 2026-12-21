package app.shufang.reader.util

// Modified by 随身书房 (2026-12-21): M2-A —— 全 App 外链统一入口。
// http/https 链接路由回 MainActivity 的内置 MochiBrowserSheet（singleTask + onNewIntent），
// 只有 mailto: / tel: 等非网页协议才交给系统。

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.shufang.reader.MainActivity

object AppBrowser {
    const val ACTION_OPEN_IN_APP_BROWSER = "app.shufang.reader.action.OPEN_IN_APP_BROWSER"
    const val EXTRA_BROWSER_URL = "app.shufang.reader.extra.BROWSER_URL"

    fun isWebUrl(rawUrl: String?): Boolean {
        val value = rawUrl?.trim().orEmpty()
        val lower = value.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    /** 打开内置浏览器；非网页协议回到系统 ACTION_VIEW。 */
    fun open(context: Context, rawUrl: String?) {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty()) return
        if (isWebUrl(url)) {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_IN_APP_BROWSER
                putExtra(EXTRA_BROWSER_URL, url)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (!started) openExternally(context, url)
        } else {
            openExternally(context, url)
        }
    }

    fun openExternally(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun extractBrowserUrl(intent: Intent?): String? {
        if (intent?.action != ACTION_OPEN_IN_APP_BROWSER) return null
        return intent.getStringExtra(EXTRA_BROWSER_URL)?.trim()?.takeIf { isWebUrl(it) }
    }
}
