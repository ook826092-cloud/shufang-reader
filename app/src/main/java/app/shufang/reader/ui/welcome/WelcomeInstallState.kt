package app.shufang.reader.ui.welcome

import android.content.Context
import java.io.File

internal data class WelcomeInstallState(
    val firstInstallTime: Long,
    val lastUpdateTime: Long
) {
    val installMarker: Long
        get() = lastUpdateTime

    val isUpdate: Boolean
        get() = firstInstallTime > 0L && lastUpdateTime > firstInstallTime

    fun shouldShowWelcome(completedInstallTime: Long): Boolean {
        // Modified by 随身书房 (2026-12-20): 升级版本启动后不再自动弹出「你已更新到新版本」/
        // What's New 欢迎页，安静直达主页；用户可在「关于应用 → 更新日志」主动查看。
        if (isUpdate) return false
        return installMarker <= 0L || completedInstallTime != installMarker
    }
}

internal fun Context.readWelcomeInstallState(): WelcomeInstallState {
    return try {
        packageManager.getPackageInfo(packageName, 0).let { packageInfo ->
            WelcomeInstallState(
                firstInstallTime = packageInfo.firstInstallTime,
                lastUpdateTime = packageInfo.lastUpdateTime
            )
        }
    } catch (_: Exception) {
        WelcomeInstallState(
            firstInstallTime = 0L,
            lastUpdateTime = File(applicationInfo.sourceDir).lastModified()
        )
    }
}
