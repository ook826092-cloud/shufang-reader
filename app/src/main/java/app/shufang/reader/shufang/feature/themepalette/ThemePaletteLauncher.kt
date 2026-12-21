package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 启动契约。

import android.content.Context
import android.content.Intent

/**
 * 自定义主题调色器的统一入口契约（Issue #45 极简版）。
 *
 * 为避免与在跑分支（PR #73/#75 与「真机体验大手术」）改到同一处设置页，
 * 本模块先不修改 `SettingsScreen.kt` / `ThemeSettingsSheet.kt`；入口收口分支只需调用：
 * ```kotlin
 * ThemePaletteLauncher.open(context)                 // 打开调色器（默认载入当前应用主题）
 * ThemePaletteLauncher.open(context, paletteId)      // 直接编辑指定色板
 * ```
 */
object ThemePaletteLauncher {
    const val EXTRA_PALETTE_ID: String = "theme_palette_id"

    fun createIntent(context: Context, paletteId: String? = null): Intent =
        Intent(context, ThemePaletteActivity::class.java).apply {
            paletteId?.trim()?.takeIf { it.isNotEmpty() }?.let { putExtra(EXTRA_PALETTE_ID, it) }
        }

    fun open(context: Context, paletteId: String? = null) {
        context.startActivity(createIntent(context, paletteId))
    }
}
