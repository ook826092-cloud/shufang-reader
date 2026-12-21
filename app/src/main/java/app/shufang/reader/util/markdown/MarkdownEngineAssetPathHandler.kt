package app.shufang.reader.util.markdown

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.util.Locale

/**
 * Serves the packaged files under `assets/md_engine/` for the
 * `https://appassets.androidplatform.net/assets/md_engine/` prefix.
 *
 * `WebViewAssetLoader.AssetsPathHandler` resolves the suffix against the assets root
 * (`assets/<suffix>`), so mounting it at `/assets/md_engine/` made it look for
 * `assets/reader.html` instead of `assets/md_engine/reader.html`. That turned every
 * md-engine reader load into a main-frame 404 / ERR_FAILED and silently flipped the
 * reader back to the native Markdown renderer. This handler keeps the exposed URL
 * prefix narrow while resolving relative paths from `md_engine/`.
 */
internal class MarkdownEngineAssetPathHandler(private val context: Context) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val relative = path.substringBefore('?').substringBefore('#').trimStart('/')
        val valid = relative.isNotEmpty() && !relative.contains("..") && !relative.contains('\\')
        val stream = if (valid) {
            runCatching { context.assets.open("md_engine/$relative") }.getOrNull()
        } else {
            null
        }
        return stream?.let { input ->
            val mime = markdownEngineAssetMimeType(relative)
            val encoding = if (isTextualMarkdownEngineAsset(mime)) "utf-8" else null
            WebResourceResponse(mime, encoding, input).apply {
                responseHeaders = mapOf(
                    "X-Content-Type-Options" to "nosniff",
                    "Cache-Control" to "no-store"
                )
            }
        }
    }
}

internal fun markdownEngineAssetMimeType(relative: String): String {
    val extension = relative.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (extension) {
        "html" -> "text/html"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "svg" -> "image/svg+xml"
        "json" -> "application/json"
        "woff2" -> "font/woff2"
        "woff" -> "font/woff"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "txt", "md" -> "text/plain"
        else -> "application/octet-stream"
    }
}

internal fun isTextualMarkdownEngineAsset(mime: String): Boolean =
    mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json") || mime.contains("svg")
