@file:Suppress("MagicNumber", "ReturnCount", "TooManyFunctions", "MaxLineLength", "LoopWithTooManyJumpStatements")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): Markdown 图文包预览重写 —— 相对路径图片与 `![[wiki.png]]` 安全解析。

import java.util.Locale

/**
 * 把图文包里选中的 `.md` 重写成可直接交给 `MarkdownEngineReader` 的文档：
 * - 标准图片 `![](images/a.png)` 按其所在目录解析，改写成「包根相对路径」；
 * - Obsidian 嵌入 `![[foo.png]]`（可选 `|alt` / `|宽度`）仅解析为包内真实存在、位于包内的图片；
 * - 外链 / `data:` / `..` / 绝对路径一律保持原样（由 md-engine 拦截或显示占位）；
 * - 代码围栏（```` ``` ```` / `~~~`）内不重写。
 */
object MdPackMarkdownRewriter {
    private val WIKI_EMBED = Regex("""!\[\[([^\[\]\r\n]+)]]""")
    private val MARKDOWN_IMAGE = Regex(
        """!\[([^\]\r\n]*)]\(\s*(?:<([^>\r\n]+)>|([^)\s\r\n]+))(?:\s+("[^"\r\n]*"|'[^'\r\n]*'))?\s*\)"""
    )

    fun rewrite(markdown: String, mdRelativePath: String, packFiles: Set<String>): String {
        val mdDir = if ('/' in mdRelativePath) mdRelativePath.substringBeforeLast('/') else ""
        val normalizedMdDir = PwaPathPolicy.normalizeRelativePath(mdDir, decodePercent = false).orEmpty()
        val files = packFiles.mapNotNull { PwaPathPolicy.normalizeRelativePath(it, decodePercent = false) }.toSet()
        val byBasename = files.filter { PwaPathPolicy.isImageFile(it) }.groupBy { it.substringAfterLast('/') }
        val lines = markdown.split('\n')
        val output = ArrayList<String>(lines.size)
        var fenceMarker: String? = null
        for (line in lines) {
            val trimmed = line.trimStart()
            val fence = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (fence != null) {
                fenceMarker = if (fenceMarker == null) fence else if (fenceMarker == fence) null else fenceMarker
                output.add(line)
                continue
            }
            if (fenceMarker != null) {
                output.add(line)
                continue
            }
            val withWiki = WIKI_EMBED.replace(line) { match ->
                rewriteWiki(match.value, match.groupValues[1], normalizedMdDir, files, byBasename)
            }
            val withImages = MARKDOWN_IMAGE.replace(withWiki) { match ->
                rewriteImage(
                    original = match.value,
                    alt = match.groupValues[1],
                    angleSrc = match.groupValues[2],
                    plainSrc = match.groupValues[3],
                    titleToken = match.groupValues[4],
                    mdDir = normalizedMdDir,
                    files = files
                )
            }
            output.add(withImages)
        }
        return output.joinToString("\n")
    }

    private fun rewriteWiki(
        original: String,
        inner: String,
        mdDir: String,
        files: Set<String>,
        byBasename: Map<String, List<String>>
    ): String {
        val parts = inner.split('|', limit = 2)
        val targetRaw = parts[0].trim()
        if (targetRaw.isEmpty()) return original
        val option = parts.getOrNull(1)?.trim().orEmpty()
        val target = PwaPathPolicy.normalizeRelativePath(targetRaw, decodePercent = true, allowLeadingSlash = true)
            ?: return original
        if (!PwaPathPolicy.isImageFile(target)) return original
        val resolved = resolveTarget(target, mdDir, files, byBasename) ?: return original
        val alt = if (option.isNotEmpty() && option.any { !it.isDigit() }) {
            option.replace("]", " ").take(60)
        } else {
            target.substringAfterLast('/').substringBeforeLast('.').ifEmpty { "图片" }
        }
        return "![$alt](${formatDestination(resolved)})"
    }

    private fun rewriteImage(
        original: String,
        alt: String,
        angleSrc: String,
        plainSrc: String,
        titleToken: String,
        mdDir: String,
        files: Set<String>
    ): String {
        val srcRaw = angleSrc.ifEmpty { plainSrc }.trim()
        if (srcRaw.isEmpty()) return original
        val lower = srcRaw.lowercase(Locale.ROOT)
        if (lower.startsWith("data:") || lower.startsWith("//") || PwaPathPolicy.hasUriScheme(srcRaw)) return original
        val normalized = PwaPathPolicy.normalizeRelativePath(srcRaw, decodePercent = true) ?: return original
        val resolved = resolveRelative(normalized, mdDir, files) ?: return original
        val titlePart = titleToken.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
        return "![$alt](${formatDestination(resolved)}$titlePart)"
    }

    private fun resolveTarget(
        target: String,
        mdDir: String,
        files: Set<String>,
        byBasename: Map<String, List<String>>
    ): String? {
        if (mdDir.isNotEmpty()) {
            val dirCandidate = PwaPathPolicy.normalizeRelativePath("$mdDir/$target", decodePercent = false)
            if (dirCandidate != null && dirCandidate in files) return dirCandidate
        }
        if (target in files) return target
        return byBasename[target.substringAfterLast('/')].orEmpty().singleOrNull()
    }

    private fun resolveRelative(normalized: String, mdDir: String, files: Set<String>): String? {
        if (mdDir.isNotEmpty()) {
            val candidate = PwaPathPolicy.normalizeRelativePath("$mdDir/$normalized", decodePercent = false)
            if (candidate != null && candidate in files) return candidate
        }
        return normalized.takeIf { it in files }
    }

    private fun formatDestination(path: String): String {
        val needsBrackets = path.any { it.isWhitespace() || it == '(' || it == ')' || it == '<' || it == '>' }
        if (!needsBrackets) return path
        return "<" + path.replace("<", "%3C").replace(">", "%3E") + ">"
    }
}
