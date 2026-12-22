@file:Suppress("MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用 / Markdown 图文包统一启动契约。

import android.content.Context
import android.content.Intent

/**
 * 入口统一从这里进：
 * - [openHome]：「网页」Tab 的 + 弹层「导入网页应用（PWA / HTML）」入口（列表 / 删除 / 导入）；
 * - [containerIntent]：全屏沙箱 WebView 容器；
 * - [mdPackIntent]：Markdown 图文包目录页；
 * - [mdViewerIntent]：图文包内单篇 `.md` 离线阅览（`MarkdownEngineReader`）。
 */
object PwaLauncher {
    const val EXTRA_PWA_ID: String = "pwa_id"
    const val EXTRA_MD_PACK_ID: String = "md_pack_id"
    const val EXTRA_MD_PATH: String = "md_pack_md_path"
    /** 从「网页」Tab 的 + 弹层进入时直接拉起文件选择器（少一击）。 */
    const val EXTRA_START_IMPORT: String = "pwa_start_import"

    fun homeIntent(context: Context): Intent = Intent(context, PwaHomeActivity::class.java)

    fun openHome(context: Context) {
        context.startActivity(homeIntent(context))
    }

    /** 打开「网页迷你应用 / 图文包」管理页并直接弹出 .zip / .html 选择器。 */
    fun importIntent(context: Context): Intent =
        homeIntent(context).putExtra(EXTRA_START_IMPORT, true)

    fun containerIntent(context: Context, pwaId: String): Intent =
        Intent(context, PwaContainerActivity::class.java).putExtra(EXTRA_PWA_ID, pwaId)

    fun mdPackIntent(context: Context, packId: String): Intent =
        Intent(context, MdPackActivity::class.java).putExtra(EXTRA_MD_PACK_ID, packId)

    fun mdViewerIntent(context: Context, packId: String, mdRelativePath: String): Intent =
        Intent(context, MdPackViewerActivity::class.java)
            .putExtra(EXTRA_MD_PACK_ID, packId)
            .putExtra(EXTRA_MD_PATH, mdRelativePath)
}
