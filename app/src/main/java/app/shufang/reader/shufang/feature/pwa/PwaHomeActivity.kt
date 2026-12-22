@file:Suppress("MaxLineLength")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用管理页宿主。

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
class PwaHomeActivity : ComponentActivity() {

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val launchTheme = LaunchThemeController.themeSnapshot(this)
        val pwaInstaller = PwaPackageInstaller(File(filesDir, "pwa"))
        val mdPackInstaller = MdPackInstaller(File(filesDir, "md_packs"))
        val router = PackageImportRouter.forApp(this)
        val startImportOnLaunch = intent?.getBooleanExtra(PwaLauncher.EXTRA_START_IMPORT, false) == true
        setContent {
            PwaThemeHost(dataStoreManager = dataStoreManager, launchTheme = launchTheme) { _ ->
                PwaHomeScreen(
                    pwaInstaller = pwaInstaller,
                    mdPackInstaller = mdPackInstaller,
                    router = router,
                    startImportOnLaunch = startImportOnLaunch,
                    onOpenPwa = { id -> startActivity(PwaLauncher.containerIntent(this@PwaHomeActivity, id)) },
                    onOpenMdPack = { id -> startActivity(PwaLauncher.mdPackIntent(this@PwaHomeActivity, id)) },
                    onBack = { finishWithPush() }
                )
            }
        }
    }
}
