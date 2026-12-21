// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.library") version "9.5.3" apply false
    id("com.android.test") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.google.dagger.hilt.android") version "2.61" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
    id("androidx.baselineprofile") version "1.5.0" apply false
    // M2：开源许可清单 —— 随 Kotlin 2.4.21 / AGP 9.5.3 升至最新稳定 15.3.0。
    id("com.mikepenz.aboutlibraries.plugin.android") version "15.3.0" apply false
    // 顶配静态检查：Detekt 1.23.8（Maven Central 最新稳定版，兼容 JDK 21）。
    id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false
}
