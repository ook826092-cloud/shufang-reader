@file:Suppress("MagicNumber", "MaxLineLength", "ReturnCount")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— WebViewAssetLoader 窄路径 Handler 与拦截响应。

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

private const val MAX_SERVED_FILE_BYTES = 64L * 1024L * 1024L
private const val NOSNIFF_HEADER_NAME = "X-Content-Type-Options"
private const val NOSNIFF_HEADER_VALUE = "nosniff"
private const val CSP_VALUE =
    "default-src 'self' data: blob:; script-src 'self' 'unsafe-inline' 'wasm-unsafe-eval' blob:; " +
        "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; " +
        "media-src 'self' data: blob:; connect-src 'self'; frame-src 'self' data: blob:; " +
        "object-src 'none'; base-uri 'self'; form-action 'none'"

/**
 * 只服务单个迷你应用解压目录的窄路径 Handler：
 * - 拒绝 `..`、绝对路径、控制字符、隐藏路径段；
 * - canonical 路径必须仍在应用根目录内；
 * - 统一 `nosniff` + `no-store`，HTML 额外注入严格 CSP。
 */
internal class PwaAppPathHandler(private val rootDir: File) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val relative = PwaPathPolicy.normalizeRelativePath(
            raw = path.substringBefore('?').substringBefore('#'),
            decodePercent = false
        ) ?: return notFound()
        if (relative.split('/').any { it.startsWith(".") }) return notFound()
        val root = runCatching { rootDir.canonicalFile }.getOrNull() ?: return notFound()
        if (!root.isDirectory) return notFound()
        val file = runCatching { File(root, relative).canonicalFile }.getOrNull() ?: return notFound()
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile) return notFound()
        if (file.length() > MAX_SERVED_FILE_BYTES) return notFound()
        val mime = PwaPathPolicy.mimeTypeFor(relative)
        val stream = runCatching { FileInputStream(file) }.getOrNull() ?: return notFound()
        val headers = HashMap<String, String>()
        headers["Cache-Control"] = "no-store"
        headers[NOSNIFF_HEADER_NAME] = NOSNIFF_HEADER_VALUE
        if (mime == "text/html") headers["Content-Security-Policy"] = CSP_VALUE
        return WebResourceResponse(
            mime,
            if (PwaPathPolicy.isTextMime(mime)) "utf-8" else null,
            200,
            "OK",
            headers,
            stream
        )
    }

    private fun notFound(): WebResourceResponse =
        blockedWebResponse(404, "Not Found")
}

internal fun buildPwaAssetLoader(pwaId: String, appDir: File): WebViewAssetLoader =
    WebViewAssetLoader.Builder()
        .setDomain(PwaWebOrigin.host(pwaId))
        .addPathHandler("/", PwaAppPathHandler(appDir))
        .build()

internal fun blockedWebResponse(statusCode: Int, reasonPhrase: String): WebResourceResponse =
    WebResourceResponse(
        "text/plain",
        "utf-8",
        statusCode,
        reasonPhrase,
        mapOf("Cache-Control" to "no-store", NOSNIFF_HEADER_NAME to NOSNIFF_HEADER_VALUE),
        ByteArrayInputStream(ByteArray(0))
    )
