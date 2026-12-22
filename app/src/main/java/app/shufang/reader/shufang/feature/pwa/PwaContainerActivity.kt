@file:Suppress("MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用全屏容器宿主。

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
class PwaContainerActivity : ComponentActivity() {

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val launchTheme = LaunchThemeController.themeSnapshot(this)
        val pwaId = intent?.getStringExtra(PwaLauncher.EXTRA_PWA_ID).orEmpty()
        val installer = PwaPackageInstaller(File(filesDir, "pwa"))
        val pwa = installer.find(pwaId)
        val appDir = installer.contentDir(pwaId)
        setContent {
            PwaThemeHost(dataStoreManager = dataStoreManager, launchTheme = launchTheme) { _ ->
                PwaContainerScreen(
                    pwa = pwa,
                    appDir = appDir,
                    onFinish = { finishWithPush() }
                )
            }
        }
    }
}
