package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— SharedPreferences 轻量持久化。

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** 基于独立 SharedPreferences 文件的单键 JSON 存储（不触碰既有 DataStore / Room 表）。 */
class SharedPreferencesThemePaletteStorage(
    private val prefs: SharedPreferences
) : ThemePaletteStorage {
    override fun read(): String? = prefs.getString(KEY_STATE_JSON, null)

    override fun write(raw: String) {
        prefs.edit { putString(KEY_STATE_JSON, raw) }
    }

    companion object {
        const val PREFS_NAME: String = "shufang_theme_palettes"
        const val KEY_STATE_JSON: String = "theme_palette_state_json"
    }
}

private object ThemePaletteRepositoryHolder {
    @Volatile
    var applicationContext: Context? = null

    @Volatile
    var repository: ThemePaletteRepository? = null
}

/**
 * 生产环境入口：同一 Application 进程内共享一个仓库实例，让调色器里的「应用」
 * 与主题层（EBookReaderTheme / ShufangTheme）观察到同一份 [ThemePaletteRepository.state]。
 * 测试可直接 new [ThemePaletteRepository] 并注入内存存储。
 */
fun createThemePaletteRepository(context: Context): ThemePaletteRepository {
    val appContext = context.applicationContext
    ThemePaletteRepositoryHolder.repository
        ?.takeIf { ThemePaletteRepositoryHolder.applicationContext === appContext }
        ?.let { return it }
    return synchronized(ThemePaletteRepositoryHolder) {
        ThemePaletteRepositoryHolder.repository
            ?.takeIf { ThemePaletteRepositoryHolder.applicationContext === appContext }
            ?: run {
                val prefs = appContext.getSharedPreferences(
                    SharedPreferencesThemePaletteStorage.PREFS_NAME,
                    Context.MODE_PRIVATE
                )
                ThemePaletteRepository(SharedPreferencesThemePaletteStorage(prefs)).also { repository ->
                    ThemePaletteRepositoryHolder.applicationContext = appContext
                    ThemePaletteRepositoryHolder.repository = repository
                }
            }
    }
}
