@file:Suppress("MagicNumber", "ReturnCount")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): Markdown / PWA 统一导入分流 —— .zip 自动识别 PWA / Markdown 图文包 / 非法包。

import android.content.Context
import java.io.File
import java.util.Locale

/** 图文包 ZIP 里是否存在本地图片资源（决定走 MdPack 保留目录结构，或回退旧的单本 Markdown 书）。 */
fun ZipInspection.containsLocalImages(): Boolean =
    kind == PwaZipKind.MARKDOWN_PACK && members.any { PwaPathPolicy.isImageFile(it.path) }

/**
 * `.zip` 导入分流：
 * 1. 含根 `manifest.json` 或根 `.html` → PWA 网页迷你应用容器；
 * 2. 无 manifest 但含 `.md` → Markdown 图文包（保留目录结构与本地图片）；
 * 3. 其余或安全校验失败 → Rejected。
 */
class PackageImportRouter(
    private val pwaInstaller: PwaPackageInstaller,
    private val mdPackInstaller: MdPackInstaller,
    private val limits: ZipSafetyLimits = ZipSafetyLimits()
) {
    fun inspectZip(zipFile: File): ZipInspection = ZipPackageInspector.inspect(zipFile, limits)

    fun importZip(zipFile: File, sourceName: String): PackageImportResult {
        val inspection = inspectZip(zipFile)
        if (inspection.error != null) return PackageImportResult.Rejected(inspection.error, inspection.detail)
        return when (inspection.kind) {
            PwaZipKind.PWA -> when (val result = pwaInstaller.installZipWithInspection(zipFile, sourceName, inspection)) {
                is PwaInstallResult.Success -> PackageImportResult.PwaInstalled(result.pwa)
                is PwaInstallResult.Failure -> PackageImportResult.Rejected(result.error, result.detail)
            }
            PwaZipKind.MARKDOWN_PACK ->
                when (val result = mdPackInstaller.installZipWithInspection(zipFile, sourceName, inspection)) {
                    is MdPackInstallResult.Success -> PackageImportResult.MarkdownPackInstalled(result.pack)
                    is MdPackInstallResult.Failure -> PackageImportResult.Rejected(result.error, result.detail)
                }
            PwaZipKind.INVALID -> PackageImportResult.Rejected(PwaInstallError.NO_RECOGNIZED_CONTENT)
        }
    }

    fun importHtml(htmlFile: File, sourceName: String): PackageImportResult =
        when (val result = pwaInstaller.installHtml(htmlFile, sourceName)) {
            is PwaInstallResult.Success -> PackageImportResult.PwaInstalled(result.pwa)
            is PwaInstallResult.Failure -> PackageImportResult.Rejected(result.error, result.detail)
        }

    /** 按文件名后缀与文件头兜底识别用户选中的单个文件：`.zip` 或 `.html`。 */
    fun importFile(file: File, sourceName: String): PackageImportResult {
        val name = sourceName.trim()
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".zip") || looksLikeZip(file) -> importZip(file, name)
            lower.endsWith(".html") || lower.endsWith(".htm") || looksLikeHtml(file) -> importHtml(file, name)
            else -> PackageImportResult.Rejected(PwaInstallError.UNSUPPORTED_FILE)
        }
    }

    companion object {
        /** App 标准目录（`filesDir/pwa` + `filesDir/md_packs`）的统一分流器，书架主导入与迷你应用页共用。 */
        fun forApp(context: Context): PackageImportRouter = PackageImportRouter(
            PwaPackageInstaller(File(context.filesDir, "pwa")),
            MdPackInstaller(File(context.filesDir, "md_packs"))
        )

        fun looksLikeZip(file: File): Boolean {
            if (!file.isFile || file.length() < 4L) return false
            val header = ByteArray(4)
            val read = runCatching { file.inputStream().use { it.read(header) } }.getOrNull() ?: return false
            if (read < 4) return false
            return header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                (header[2] == 0x03.toByte() || header[2] == 0x05.toByte() || header[2] == 0x07.toByte()) &&
                (header[3] == 0x04.toByte() || header[3] == 0x06.toByte() || header[3] == 0x08.toByte())
        }

        fun looksLikeHtml(file: File): Boolean {
            if (!file.isFile || file.length() <= 0L) return false
            val head = runCatching {
                file.inputStream().use { input ->
                    val buffer = ByteArray(4096)
                    val read = input.read(buffer)
                    if (read <= 0) "" else String(buffer, 0, read, Charsets.UTF_8)
                }
            }.getOrNull() ?: return false
            val trimmed = head.trimStart().lowercase(Locale.ROOT)
            return trimmed.startsWith("<!doctype html") || trimmed.startsWith("<html") ||
                trimmed.contains("<html") || trimmed.contains("<head") || trimmed.contains("<body")
        }
    }
}
