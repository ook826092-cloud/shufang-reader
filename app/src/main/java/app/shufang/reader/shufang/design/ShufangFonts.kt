package app.shufang.reader.shufang.design

// Modified by 随身书房 (2026-12-20): M0 字体配置 —— 正文默认霞鹜文楷（已随 APK 打包至 res/font/lxgw_wenkai.ttf；远程字体仅作可选补充）。

/**
 * 字体规格描述：M1-5 的下载器 / 缓存 / `@font-face` 映射与 Aa 面板共用。
 *
 * @property bundledInApk 是否随 release APK 打包；霞鹜文楷已随包提供（`res/font/lxgw_wenkai.ttf`）。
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
    val bundledInApk: Boolean = true
)
