package com.huangder.lumibooks.shufang.design

// Modified by 随身书房 (2026-12-20): M0 字体双轨配置 —— 正文默认霞鹜文楷（按需下载，不随 APK 打包）。

/**
 * 随身书房字体双轨（docs/DEVELOPMENT_PLAN.md §2.8）：
 *
 * - **Compose UI（无衬线）**：默认系统无衬线 + 苹果味中文排版精调（见 [shufangTextStyles]），
 *   标题 600 SemiBold、按钮 500 Medium、紧致字距、利落行高；导航 / 按钮 / 设置标签永远无衬线。
 * - **阅读正文默认**：**霞鹜文楷（LXGW WenKai）Regular**（SIL OFL 1.1，用户已拍板接入）。
 *
 * 体积与授权说明（2026-12-20 实测）：
 * - `LXGWWenKai-Regular.ttf` v1.530 为 25,928,940 字节（≈24.7 MiB），TrueType（magic `00 01 00 00`）；
 * - 远超 M3「≤18 MB release APK」体积目标，因此**不随基础 APK 打包**（`bundledInApk = false`）；
 * - 由 M1-5 的 Aa 排版面板按需下载并缓存到应用私有字体目录，下载后校验 SHA-256；
 * - 许可全文与版权声明（SIL OFL 1.1）随 `NOTICE-SHUFANG.md` 与 `app/src/main/assets/licenses/` 保留；
 * - 同时支持用户通过 SAF 导入自定义 `.ttf` / `.otf`（复用上游 `FontDownloadManager` / `ReaderFontFileFormat`）。
 *
 * 本轮（M0）仅在主题 / 字体配置中预留并记录下载与集成点，不改动上游字体下载管路。
 */
object ShufangFontCatalog {
    const val LXGW_WENKAI_DISPLAY_NAME = "霞鹜文楷"
    const val LXGW_WENKAI_FAMILY_NAME = "LXGW WenKai"
    const val LXGW_WENKAI_LICENSE_NAME = "SIL Open Font License 1.1"
    const val LXGW_WENKAI_LICENSE_URL = "https://openfontlicense.org/open-font-license-official-text/"
    const val LXGW_WENKAI_HOMEPAGE = "https://github.com/lxgw/LxgwWenKai"

    /** 霞鹜文楷下载完成前的阅读正文回退字体（系统宋 / 黑），保证首启与离线场景零空白。 */
    const val DEFAULT_READING_FALLBACK = "系统宋体（Noto Serif SC）/ 系统黑体（Noto Sans SC）"

    /** 正文默认中文字体：霞鹜文楷 Regular（按需下载，SHA-256 校验后离线可用）。 */
    val LXGW_WENKAI_REGULAR = ShufangFontSpec(
        id = "lxgw_wenkai_regular",
        displayName = LXGW_WENKAI_DISPLAY_NAME,
        familyName = LXGW_WENKAI_FAMILY_NAME,
        fileName = "LXGWWenKai-Regular.ttf",
        version = "v1.530",
        sizeBytes = 25_928_940L,
        sha256 = "2d73eea94ad808999d90c0000c239a84a33b09d4bc6ab6c5b8bbf1eda8a7fc8b",
        downloadUrl = "https://github.com/lxgw/LxgwWenKai/releases/download/v1.530/LXGWWenKai-Regular.ttf",
        licenseName = LXGW_WENKAI_LICENSE_NAME,
        licenseUrl = LXGW_WENKAI_LICENSE_URL,
        homepage = LXGW_WENKAI_HOMEPAGE,
        bundledInApk = false
    )

    /** 阅读正文默认字体（M1-5 接入 Aa 面板与 WebView `@font-face` 时读取）。 */
    val DEFAULT_READING_FONT: ShufangFontSpec = LXGW_WENKAI_REGULAR

    val all: List<ShufangFontSpec> = listOf(LXGW_WENKAI_REGULAR)
}

/**
 * 字体规格描述：M1-5 的下载器 / 缓存 / `@font-face` 映射与 Aa 面板共用。
 *
 * @property bundledInApk 是否随 release APK 打包；霞鹜文楷为 `false`（按需下载）。
 */
data class ShufangFontSpec(
    val id: String,
    val displayName: String,
    val familyName: String,
    val fileName: String,
    val version: String,
    val sizeBytes: Long,
    val sha256: String,
    val downloadUrl: String,
    val licenseName: String,
    val licenseUrl: String,
    val homepage: String,
    val bundledInApk: Boolean = false
)
