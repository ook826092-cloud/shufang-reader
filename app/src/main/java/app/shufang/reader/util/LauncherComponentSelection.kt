package app.shufang.reader.util

import app.shufang.reader.domain.model.AppIconStyle

internal object LauncherComponentNames {
    const val SHUFANG_CHAN_SPLASH = "app.shufang.reader.ui.splash.ShufangChanSplashLauncherActivity"
    const val SHUFANG_CHAN_DIRECT = "app.shufang.reader.ui.splash.ShufangChanDirectLauncherActivity"
    const val SHUFANG_2_SPLASH =
        "app.shufang.reader.ui.splash.SplashLauncherActivity"
    const val SHUFANG_2_DIRECT =
        "app.shufang.reader.ui.splash.DirectLauncherActivity"
    const val SHUFANG_2_DARK_SPLASH =
        "app.shufang.reader.ui.splash.Shufang2DarkSplashLauncherActivity"
    const val SHUFANG_2_DARK_DIRECT =
        "app.shufang.reader.ui.splash.Shufang2DarkDirectLauncherActivity"
    const val SHUFANG_2_AUTO_SPLASH =
        "app.shufang.reader.ui.splash.Shufang2AutoSplashLauncherActivity"
    const val SHUFANG_2_AUTO_DIRECT =
        "app.shufang.reader.ui.splash.Shufang2AutoDirectLauncherActivity"
    const val CLASSIC_SPLASH =
        "app.shufang.reader.ui.splash.ClassicSplashLauncherActivity"
    const val CLASSIC_DIRECT =
        "app.shufang.reader.ui.splash.ClassicDirectLauncherActivity"

    /** Manifest `android:enabled` values; only the Shufang 2 splash entry is enabled by default. */
    val manifestDefaults: Map<String, Boolean> = mapOf(
        SHUFANG_CHAN_SPLASH to false,
        SHUFANG_CHAN_DIRECT to false,
        SHUFANG_2_SPLASH to true,
        SHUFANG_2_DIRECT to false,
        SHUFANG_2_DARK_SPLASH to false,
        SHUFANG_2_DARK_DIRECT to false,
        SHUFANG_2_AUTO_SPLASH to false,
        SHUFANG_2_AUTO_DIRECT to false,
        CLASSIC_SPLASH to false,
        CLASSIC_DIRECT to false
    )
}

internal fun launcherComponentStates(
    style: String?,
    splashEnabled: Boolean,
    easterEggUnlocked: Boolean = false
): Map<String, Boolean> {
    val selectedStyle = AppIconStyle.fromStoredValue(style, easterEggUnlocked)
    // Auto keeps one component identity; Android resolves its icon's -night resource.
    // Do not toggle launcher components in response to a system theme change.
    fun entry(style: AppIconStyle, splash: Boolean) =
        selectedStyle == style && splashEnabled == splash
    return linkedMapOf(
        LauncherComponentNames.SHUFANG_CHAN_SPLASH to entry(AppIconStyle.SHUFANG_CHAN, true),
        LauncherComponentNames.SHUFANG_CHAN_DIRECT to entry(AppIconStyle.SHUFANG_CHAN, false),
        LauncherComponentNames.SHUFANG_2_SPLASH to entry(AppIconStyle.SHUFANG_2, true),
        LauncherComponentNames.SHUFANG_2_DIRECT to entry(AppIconStyle.SHUFANG_2, false),
        LauncherComponentNames.SHUFANG_2_DARK_SPLASH to entry(AppIconStyle.SHUFANG_2_DARK, true),
        LauncherComponentNames.SHUFANG_2_DARK_DIRECT to entry(AppIconStyle.SHUFANG_2_DARK, false),
        LauncherComponentNames.SHUFANG_2_AUTO_SPLASH to entry(AppIconStyle.SHUFANG_2_AUTO, true),
        LauncherComponentNames.SHUFANG_2_AUTO_DIRECT to entry(AppIconStyle.SHUFANG_2_AUTO, false),
        LauncherComponentNames.CLASSIC_SPLASH to entry(AppIconStyle.CLASSIC, true),
        LauncherComponentNames.CLASSIC_DIRECT to entry(AppIconStyle.CLASSIC, false)
    )
}
