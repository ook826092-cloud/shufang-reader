@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 网页迷你应用 / PWA 容器 —— 纯 Kotlin 数据模型。

import androidx.compose.runtime.Immutable
import java.io.File
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Web App Manifest 的 display 字段；缺省或未知值按规范回退为 [BROWSER]。 */
enum class PwaDisplayMode(val manifestValue: String) {
    FULLSCREEN("fullscreen"),
    STANDALONE("standalone"),
    MINIMAL_UI("minimal-ui"),
    BROWSER("browser");

    companion object {
        fun fromManifest(raw: String?): PwaDisplayMode =
            entries.firstOrNull { it.manifestValue.equals(raw?.trim(), ignoreCase = true) } ?: BROWSER
    }
}

@Immutable
data class PwaIcon(
    val src: String,
    val sizes: String? = null,
    val type: String? = null,
    val purpose: String? = null
)

@Immutable
data class PwaManifest(
    val name: String,
    val shortName: String,
    val startUrl: String,
    val icons: ImmutableList<PwaIcon> = persistentListOf(),
    val themeColor: String? = null,
    val backgroundColor: String? = null,
    val display: PwaDisplayMode = PwaDisplayMode.BROWSER,
    val isHtmlFallback: Boolean = false
)

@Immutable
data class InstalledPwa(
    val id: String,
    val name: String,
    val shortName: String,
    val startUrl: String,
    val display: PwaDisplayMode,
    val themeColor: String? = null,
    val backgroundColor: String? = null,
    val isHtmlFallback: Boolean = false,
    val fileCount: Int = 0,
    val sizeBytes: Long = 0L,
    val installedAt: Long = 0L,
    val sourceName: String = ""
)

@Immutable
data class MdPackEntry(
    val relativePath: String,
    val title: String
)

@Immutable
data class InstalledMdPack(
    val id: String,
    val name: String,
    val createdAt: Long,
    val markdownFiles: ImmutableList<MdPackEntry>,
    val fileCount: Int,
    val sizeBytes: Long,
    val sourceName: String
)

/** 供既有 `MarkdownEngineReader` 直接挂载的预览快照：`document.md` 与同级 `assets/`。 */
@Immutable
data class MdPackPreview(
    val documentFile: File,
    val assetsDir: File,
    val title: String
)

enum class PwaZipKind { PWA, MARKDOWN_PACK, INVALID }

enum class PwaInstallError {
    UNSUPPORTED_FILE,
    UNSAFE_ENTRY,
    TOO_MANY_FILES,
    TOO_LARGE,
    NO_ENTRY_PAGE,
    NO_RECOGNIZED_CONTENT,
    ARCHIVE_INVALID,
    IO_ERROR
}

sealed interface PwaInstallResult {
    data class Success(val pwa: InstalledPwa) : PwaInstallResult
    data class Failure(val error: PwaInstallError, val detail: String? = null) : PwaInstallResult
}

sealed interface MdPackInstallResult {
    data class Success(val pack: InstalledMdPack) : MdPackInstallResult
    data class Failure(val error: PwaInstallError, val detail: String? = null) : MdPackInstallResult
}

sealed interface PackageImportResult {
    data class PwaInstalled(val pwa: InstalledPwa) : PackageImportResult
    data class MarkdownPackInstalled(val pack: InstalledMdPack) : PackageImportResult
    data class Rejected(val error: PwaInstallError, val detail: String? = null) : PackageImportResult
}

/** 每个迷你应用使用独立虚拟主机，天然隔离 localStorage / IndexedDB / CacheStorage。 */
object PwaWebOrigin {
    const val DOMAIN_SUFFIX: String = ".androidplatform.net"

    fun host(pwaId: String): String = "pwa-$pwaId$DOMAIN_SUFFIX"

    fun entryUrl(pwaId: String, startUrl: String): String = "https://${host(pwaId)}/$startUrl"

    fun isInAppUrl(pwaId: String, scheme: String?, host: String?, port: Int, path: String?): Boolean =
        scheme.equals("https", ignoreCase = true) &&
            host.equals(host(pwaId), ignoreCase = true) &&
            (port == -1 || port == 443) &&
            !path.isNullOrEmpty()
}
