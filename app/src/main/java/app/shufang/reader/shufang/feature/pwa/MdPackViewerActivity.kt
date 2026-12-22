@file:Suppress("MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— Markdown 图文包单篇离线阅览宿主。

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.FileProvider
import app.shufang.reader.R
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.shufang.feature.markdowneditor.MarkdownEditorLauncher
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class MdPackViewerActivity : ComponentActivity() {

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val launchTheme = LaunchThemeController.themeSnapshot(this)
        val packId = intent?.getStringExtra(PwaLauncher.EXTRA_MD_PACK_ID).orEmpty()
        val mdPath = intent?.getStringExtra(PwaLauncher.EXTRA_MD_PATH).orEmpty()
        val installer = MdPackInstaller(File(filesDir, "md_packs"))
        val title = installer.find(packId)?.markdownFiles?.firstOrNull { it.relativePath == mdPath }?.title
            ?: mdPath.substringAfterLast('/').substringBeforeLast('.').ifEmpty {
                getString(R.string.pwa_home_mdpack_title)
            }
        setContent {
            PwaThemeHost(dataStoreManager = dataStoreManager, launchTheme = launchTheme) { isDark ->
                MdPackViewerScreen(
                    packId = packId,
                    mdPath = mdPath,
                    title = title,
                    installer = installer,
                    isDark = isDark,
                    onEdit = { openInMarkdownEditor(packId, mdPath) },
                    onBack = { finishWithPush() }
                )
            }
        }
    }

    private fun openInMarkdownEditor(packId: String, mdPath: String): Boolean {
        val installer = MdPackInstaller(File(filesDir, "md_packs"))
        val file = installer.originalFile(packId, mdPath) ?: return false
        return runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val editorIntent = MarkdownEditorLauncher.openDocumentIntent(this, uri).addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            startActivity(editorIntent)
        }.isSuccess
    }
}
