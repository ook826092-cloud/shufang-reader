@file:Suppress("MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— Markdown 图文包目录页宿主。

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.shufang.reader.data.local.DataStoreManager
import app.shufang.reader.ui.animation.finishWithPush
import app.shufang.reader.util.LaunchThemeController
import app.shufang.reader.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class MdPackActivity : ComponentActivity() {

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
        val installer = MdPackInstaller(File(filesDir, "md_packs"))
        val pack = installer.find(packId)
        setContent {
            PwaThemeHost(dataStoreManager = dataStoreManager, launchTheme = launchTheme) { _ ->
                MdPackScreen(
                    pack = pack,
                    onOpenDocument = { mdPath ->
                        startActivity(PwaLauncher.mdViewerIntent(this@MdPackActivity, packId, mdPath))
                    },
                    onBack = { finishWithPush() }
                )
            }
        }
    }
}
