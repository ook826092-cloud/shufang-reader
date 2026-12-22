@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions", "CyclomaticComplexMethod")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 路径 / 颜色 / MIME 纯策略（零 Android 依赖）。

import java.net.URLDecoder
import java.util.Locale

object PwaPathPolicy {
    val IMAGE_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "avif")
    val MARKDOWN_EXTENSIONS: Set<String> = setOf("md", "markdown", "mdown", "mkd")
    private val HTML_EXTENSIONS: Set<String> = setOf("html", "htm")
    private val COLOR_PATTERN = Regex("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
    private val SCHEME_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private const val MAX_PATH_LENGTH = 512

    /**
     * 归一化应用内相对路径：
     * - 拒绝绝对路径、`..`、冒号（盘符 / 备用流）、控制字符与超长路径；
     * - 反斜杠统一成 `/`，去掉空段与 `.`；
     * - [decodePercent] 用于 URL/HTML 来源（先解码再判穿越），ZIP 条目名传 false。
     */
    fun normalizeRelativePath(
        raw: String?,
        decodePercent: Boolean = true,
        allowLeadingSlash: Boolean = false
    ): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.length > MAX_PATH_LENGTH || hasControlChar(value)) return null
        var decoded = value
        if (decodePercent) {
            decoded = runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrNull() ?: return null
            if (decoded.isEmpty() || decoded.length > MAX_PATH_LENGTH || hasControlChar(decoded)) return null
        }
        var slashes = decoded.replace('\\', '/')
        if (slashes.startsWith("/")) {
            if (!allowLeadingSlash) return null
            slashes = slashes.trimStart('/')
        }
        if (slashes.isEmpty()) return null
        val result = ArrayList<String>()
        for (segment in slashes.split('/')) {
            if (segment.isEmpty() || segment == ".") continue
            if (segment == ".." || segment.contains(':')) return null
            result.add(segment)
        }
        if (result.isEmpty()) return null
        return result.joinToString("/")
    }

    fun extensionOf(path: String): String =
        path.substringAfterLast('/').substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun isImageFile(path: String): Boolean = extensionOf(path) in IMAGE_EXTENSIONS

    fun isMarkdownFile(path: String): Boolean = extensionOf(path) in MARKDOWN_EXTENSIONS

    fun isHtmlFile(path: String): Boolean = extensionOf(path) in HTML_EXTENSIONS

    fun isHiddenPath(path: String): Boolean =
        path.split('/').any { segment -> segment.startsWith(".") || segment == "__MACOSX" }

    fun hasUriScheme(raw: String): Boolean = SCHEME_PATTERN.containsMatchIn(raw.trim())

    /** 解析 manifest `start_url`：拒绝外链与穿越，去掉 query / fragment，仅保留应用内相对路径。 */
    fun sanitizeStartUrl(raw: String?, fallback: String = "index.html"): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.startsWith("//") || hasUriScheme(value)) return fallback
        val pathOnly = value.substringBefore('#').substringBefore('?')
        return normalizeRelativePath(pathOnly, decodePercent = true, allowLeadingSlash = true) ?: fallback
    }

    fun normalizeColor(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        return value.takeIf { COLOR_PATTERN.matches(it) }
    }

    /** CSS 颜色（#RGB / #RRGGBB / #RRGGBBAA，alpha 在末尾）转 Android ARGB。 */
    fun parseColorArgb(raw: String?): Int? {
        val hex = normalizeColor(raw)?.removePrefix("#") ?: return null
        return runCatching {
            when (hex.length) {
                3 -> {
                    val r = hex[0].digitToInt(16) * 17
                    val g = hex[1].digitToInt(16) * 17
                    val b = hex[2].digitToInt(16) * 17
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                6 -> (0xFF shl 24) or hex.toInt(16)
                8 -> {
                    val rgb = hex.substring(0, 6).toInt(16)
                    val alpha = hex.substring(6, 8).toInt(16)
                    (alpha shl 24) or rgb
                }
                else -> null
            }
        }.getOrNull()
    }

    fun isDarkArgb(argb: Int): Boolean {
        val red = (argb ushr 16) and 0xFF
        val green = (argb ushr 8) and 0xFF
        val blue = argb and 0xFF
        val luminance = (0.2126 * red + 0.7152 * green + 0.0722 * blue) / 255.0
        return luminance < 0.5
    }

    fun mimeTypeFor(path: String): String = when (extensionOf(path)) {
        "html", "htm" -> "text/html"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "json", "map" -> "application/json"
        "webmanifest" -> "application/manifest+json"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "avif" -> "image/avif"
        "ico" -> "image/x-icon"
        "bmp" -> "image/bmp"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "wasm" -> "application/wasm"
        "txt" -> "text/plain"
        "xml" -> "application/xml"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    fun isTextMime(mime: String): Boolean =
        mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json" ||
            mime == "application/manifest+json" || mime == "application/xml"

    private fun hasControlChar(value: String): Boolean =
        value.any { ch -> ch == '\u0000' || ch.code < 0x20 || ch.code == 0x7F }
}
