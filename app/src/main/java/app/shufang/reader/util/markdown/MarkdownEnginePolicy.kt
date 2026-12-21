package app.shufang.reader.util.markdown

import app.shufang.reader.shufang.net.SsrfGuard
import java.util.Locale

/**
 * Pure policy helpers shared by the md-engine WebView host and its JVM tests.
 *
 * The same three-level SVG rule is enforced on both sides:
 *  1. local / user-imported static SVG (served by the snapshot asset handler);
 *  2. external static SVG (fetched with SSRF checks, then DOMPurify-sanitized in the engine);
 *  3. external dynamic SVG (script / animation / event handler / foreignObject) is refused.
 */
object MarkdownEnginePolicy {
    val IMAGE_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")
    const val MAX_SVG_BYTES: Int = 2 * 1024 * 1024
    const val MAX_MARKDOWN_BYTES: Long = 64L * 1024L * 1024L

    private val dynamicSvgPattern = Regex(
        """<\s*(?:script|animate|animatetransform|animatemotion|set|foreignobject|iframe|object|embed|handler|listener)\b""",
        RegexOption.IGNORE_CASE
    )
    private val eventHandlerPattern = Regex("""\son[a-z]+\s*=""", RegexOption.IGNORE_CASE)
    private val dangerousSchemePattern = Regex("""javascript\s*:|vbscript\s*:|<\?xml-stylesheet""", RegexOption.IGNORE_CASE)
    private val entityPattern = Regex("""<!ENTITY|<!DOCTYPE[^>]*\[""", RegexOption.IGNORE_CASE)

    /** True when an SVG carries executable or animated content that must never be admitted. */
    fun isDynamicSvg(text: String?): Boolean {
        if (text.isNullOrEmpty()) return false
        return dynamicSvgPattern.containsMatchIn(text) ||
            eventHandlerPattern.containsMatchIn(text) ||
            dangerousSchemePattern.containsMatchIn(text) ||
            entityPattern.containsMatchIn(text)
    }

    /**
     * Normalizes a snapshot-relative asset path. Returns null when the path is empty,
     * absolute, escapes the snapshot root, or uses a non-image extension.
     */
    fun normalizeSnapshotPath(raw: String?, requireImageExtension: Boolean = true): String? {
        val decoded = raw?.substringBefore('#')?.substringBefore('?')?.replace('\\', '/')?.trim().orEmpty()
        if (decoded.isEmpty() || decoded.startsWith('/') || decoded.contains('\u0000')) return null
        if (decoded.length > 1024) return null
        val segments = decoded.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty() || segments.any { it == ".." || it.contains(':') }) return null
        val normalized = segments.joinToString("/")
        if (requireImageExtension) {
            val extension = normalized.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (extension !in IMAGE_EXTENSIONS) return null
        }
        return normalized
    }

    fun mimeTypeFor(path: String): String? = when (path.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "svg" -> "image/svg+xml"
        else -> null
    }

    /** Static syntax-level check for external images: HTTPS only, no credentials, public host. */
    fun isSafeExternalImageUrl(raw: String?): Boolean {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.length > 2048) return false
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        return !SsrfGuard().isStaticallyBlockedHost(host)
    }
}
