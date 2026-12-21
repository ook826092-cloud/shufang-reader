package app.shufang.reader.shufang.design

// Modified by 随身书房 (2026-12-20): M0 字体双轨配置 —— 正文默认霞鹜文楷（按需下载，不随 APK 打包）。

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
