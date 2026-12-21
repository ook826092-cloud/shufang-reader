package app.shufang.reader.shufang.feature.licenses

import android.content.Context
import app.shufang.reader.R

/**
 * Modified by 随身书房 (2026-12-21): M2 —— 开源许可页数据入口。
 *
 * - `R.raw.aboutlibraries`：AboutLibraries Gradle 插件在编译期生成的依赖清单；
 * - `assets/licenses/external_attributions.json`：随包内置组件与应用自身的手工署名；
 * - `assets/dictionaries/catalog.json`：可选本地词典的许可证、署名、上游版本与修改说明。
 */
object OssLicensesRepository {
    const val EXTERNAL_ATTRIBUTIONS_ASSET = "licenses/external_attributions.json"
    const val DICTIONARY_CATALOG_ASSET = "dictionaries/catalog.json"

    fun load(context: Context): OssLicenseEntries {
        val aboutJson = runCatching {
            context.resources.openRawResource(R.raw.aboutlibraries)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull()
        val externalJson = readAsset(context, EXTERNAL_ATTRIBUTIONS_ASSET)
        val catalogJson = readAsset(context, DICTIONARY_CATALOG_ASSET)
        return buildLicenseEntries(aboutJson, externalJson, catalogJson) { path -> readAsset(context, path) }
    }

    private fun readAsset(context: Context, path: String): String? = runCatching {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()
}
