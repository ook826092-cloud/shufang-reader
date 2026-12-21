package app.shufang.reader.domain.model

/** Launcher icon and splash artwork pairs exposed by the app. */
enum class AppIconStyle(val storedValue: String) {
    SHUFANG_CHAN("lumi_chan"),
    SHUFANG_2("lumi2"),

    /** Shufang 2 artwork on a dark background, regardless of the system theme. */
    SHUFANG_2_DARK("lumi2_dark"),

    /** Shufang 2 artwork that follows the system theme through Android's `-night` resources. */
    SHUFANG_2_AUTO("lumi2_auto"),
    CLASSIC("classic");

    /** Whether this style is one of the Shufang 2 appearance variants (light / dark / auto). */
    val isShufang2Family: Boolean
        get() = this == SHUFANG_2 || this == SHUFANG_2_DARK || this == SHUFANG_2_AUTO

    companion object {
        fun fromStoredValue(value: String?): AppIconStyle =
            entries.firstOrNull { it.storedValue == value } ?: SHUFANG_2

        fun fromStoredValue(value: String?, easterEggUnlocked: Boolean): AppIconStyle =
            fromStoredValue(value).takeUnless { it == SHUFANG_CHAN && !easterEggUnlocked } ?: SHUFANG_2

        fun normalize(value: String?, easterEggUnlocked: Boolean = true): String =
            fromStoredValue(value, easterEggUnlocked).storedValue
    }
}
