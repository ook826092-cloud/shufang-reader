@file:Suppress("MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用 / Markdown 图文包统一启动契约。

import android.content.Context
import android.content.Intent

/**
 * 入口统一从这里进：
 * - [openHome]：设置页「实用」分组里的「网页迷你应用」入口（导入 / 列表 / 删除）；
 * - [containerIntent]：全屏沙箱 WebView 容器；
 * - [mdPackIntent]：Markdown 图文包目录页；
 * - [mdViewerIntent]：图文包内单篇 `.md` 离线阅览（`MarkdownEngineReader`）。
 */
object PwaLauncher {
    const val EXTRA_PWA_ID: String = "pwa_id"
    const val EXTRA_MD_PACK_ID: String = "md_pack_id"
    const val EXTRA_MD_PATH: String = "md_pack_md_path"

    fun homeIntent(context: Context): Intent = Intent(context, PwaHomeActivity::class.java)

    fun openHome(context: Context) {
        context.startActivity(homeIntent(context))
    }

    fun containerIntent(context: Context, pwaId: String): Intent =
        Intent(context, PwaContainerActivity::class.java).putExtra(EXTRA_PWA_ID, pwaId)

    fun mdPackIntent(context: Context, packId: String): Intent =
        Intent(context, MdPackActivity::class.java).putExtra(EXTRA_MD_PACK_ID, packId)

    fun mdViewerIntent(context: Context, packId: String, mdRelativePath: String): Intent =
        Intent(context, MdPackViewerActivity::class.java)
            .putExtra(EXTRA_MD_PACK_ID, packId)
            .putExtra(EXTRA_MD_PATH, mdRelativePath)
}
