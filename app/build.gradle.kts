import io.gitlab.arturbosch.detekt.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
    id("com.mikepenz.aboutlibraries.plugin.android")
    id("io.gitlab.arturbosch.detekt")
}

// Opt in without changing release's debuggability, R8 or resource shrinking.
val releaseStartupTrace = providers.gradleProperty("shufangStartupTrace")
    .map { it.toBooleanStrict() }
    .orElse(false)

// Release 签名：从环境变量读取（CI 由 GitHub Encrypted Secrets 注入；本地未配置时跳过签名，保证同步/构建不失败）。
// 绝不硬编码任何口令，也不把 keystore 写入仓库。
val signingKeystorePath = providers.environmentVariable("SIGNING_KEYSTORE_PATH").orNull?.takeIf { it.isNotBlank() }
    ?: providers.environmentVariable("SHUFANG_KEYSTORE_PATH").orNull?.takeIf { it.isNotBlank() }
val signingStorePassword = providers.environmentVariable("SIGNING_STORE_PASSWORD").orNull
val signingKeyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").orNull
val signingKeyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").orNull
val hasReleaseSigning = signingKeystorePath?.let { file(it).isFile } == true &&
    !signingStorePassword.isNullOrEmpty() &&
    !signingKeyAlias.isNullOrEmpty() &&
    !signingKeyPassword.isNullOrEmpty()

// 合规基线：仅构建 Apache-2.0 公开基线（不使用任何上游闭源/私有模块）。
val forceOss = providers.gradleProperty("shufang.oss").map { it.toBooleanStrict() }.orElse(false)
val premiumEdition = !forceOss.get() && file("src/premium/java").isDirectory
// KSP/Hilt outputs must not survive a switch to a source set with fewer declarations.
// Concurrent verification in this checkout needs separate generated resources and classes.
val buildTag = providers.gradleProperty("shufang.buildTag").orNull
require(buildTag == null || buildTag.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid shufang.buildTag" }
layout.buildDirectory.set(layout.projectDirectory.dir(
    "build/${if (premiumEdition) "official" else "oss"}${buildTag?.let { "/$it" }.orEmpty()}"
))

// 版本号注入：优先 Gradle property（shufang.versionName / shufang.versionCode 或 SHUFANG_VERSION_*），
// 其次环境变量 SHUFANG_VERSION_NAME / SHUFANG_VERSION_CODE（release.yml 按触发 tag 注入），
// 未传时使用默认版本名并按 主*1_000_000 + 次*10_000 + 修*100 + 里程碑 自动推导 versionCode。
val shufangDefaultVersionName = "0.5.0-m3"
fun shufangVersionCodeFor(versionName: String): Int {
    val match = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)(?:-m(\\d+))?").find(versionName) ?: return 0
    val (major, minor, patch) = match.destructured
    val milestone = match.groupValues[4].toIntOrNull() ?: 0
    return major.toInt() * 1_000_000 + minor.toInt() * 10_000 + patch.toInt() * 100 + milestone
}
val shufangInjectedVersionName = (
    providers.gradleProperty("shufang.versionName").orNull
        ?: providers.gradleProperty("SHUFANG_VERSION_NAME").orNull
        ?: providers.environmentVariable("SHUFANG_VERSION_NAME").orNull
    )?.trim()?.removePrefix("v")?.takeIf { it.isNotEmpty() }
val shufangAppVersionName = shufangInjectedVersionName ?: shufangDefaultVersionName
require(shufangAppVersionName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]*"))) {
    "Invalid version name: $shufangAppVersionName"
}
val shufangInjectedVersionCode = (
    providers.gradleProperty("shufang.versionCode").orNull
        ?: providers.gradleProperty("SHUFANG_VERSION_CODE").orNull
        ?: providers.environmentVariable("SHUFANG_VERSION_CODE").orNull
    )?.trim()?.takeIf { it.isNotEmpty() }
val shufangAppVersionCode = if (shufangInjectedVersionCode == null) {
    shufangVersionCodeFor(shufangAppVersionName).also {
        require(it > 0) { "Cannot derive versionCode from version name: $shufangAppVersionName" }
    }
} else {
    requireNotNull(shufangInjectedVersionCode.toIntOrNull()?.takeIf { it > 0 }) {
        "Invalid version code: $shufangInjectedVersionCode"
    }
}

android {
    namespace = "app.shufang.reader"
    ndkVersion = "28.0.13004108"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "app.shufang.reader"
        minSdk = 34
        targetSdk = 37
        versionCode = shufangAppVersionCode
        versionName = shufangAppVersionName

        buildConfigField("boolean", "DIAGNOSTIC_BUILD", "false")
        buildConfigField("boolean", "STARTUP_TRACE_ENABLED", "false")
        buildConfigField("boolean", "PREMIUM_EDITION", premiumEdition.toString())

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        ndk {
            // Only 64-bit ARM devices are supported; ship a single arm64-v8a artifact.
            abiFilters.clear()
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(signingKeystorePath!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            buildConfigField("boolean", "STARTUP_TRACE_ENABLED", releaseStartupTrace.get().toString())
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("diagnostic") {
            initWith(getByName("release"))
            versionNameSuffix = "-diagnostic"
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "DIAGNOSTIC_BUILD", "true")
            buildConfigField("boolean", "STARTUP_TRACE_ENABLED", "true")
        }
        create("benchmark") {
            initWith(getByName("release"))
            buildConfigField("boolean", "STARTUP_TRACE_ENABLED", "false")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("main") {
            kotlin.directories += if (premiumEdition) "src/premium/java" else "src/oss/java"
            assets.srcDir("../third_party/libmobi/licenses")
            if (premiumEdition) {
                res.srcDir("src/premium/res")
                assets.srcDir("src/premium/assets")
            }
        }
        getByName("debug") {
            if (premiumEdition) {
                kotlin.directories += "src/premium/debug/java"
                res.srcDir("src/premium/debug/res")
            }
        }
        // Only the debug build type includes the development controls.
        listOf("release", "benchmark", "diagnostic").forEach { buildType ->
            getByName(buildType) {
                kotlin.directories += "src/nonDebug/java"
                if (premiumEdition) kotlin.directories += "src/premium/nonDebug/java"
            }
        }
        // The benchmark build measures what release ships, including its Baseline Profile.
        getByName("benchmark") {
            baselineProfiles.srcDir("src/release/generated/baselineProfiles")
        }
        getByName("testDebug") {
            if (premiumEdition) kotlin.directories += "src/premium/debug/test"
        }
        getByName("test") {
            kotlin.directories += if (premiumEdition) "src/premium/test" else "src/oss/test"
        }
    }
    // Modified by 随身书房 (2026-12-22): 内置样书 EPUB 已是压缩包，避免 AAPT 二次压缩并加快 assets 读取。
    androidResources.noCompress += "epub"
    if (premiumEdition) androidResources.noCompress += "tflite"
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // pdfbox-android 捆绑的 BouncyCastle PQC 参数文件为死资源（全项目无 import），省 ~4MB
            excludes += "org/bouncycastle/**"
        }
    }
    lint {
        abortOnError = true
        // 顶配静态检查：把 Warning 也升级为 Error，配合 lint-baseline.xml 冻结存量，
        // 让 Slack compose-lints 等所有规则对增量新代码 0 容忍阻断。
        warningsAsErrors = true
        xmlReport = true
        htmlReport = true
        textReport = true
        // 存量问题（M0 以来的 Lint Error + Warning，含 compose-lints 告警）
        // 全部冻结在 lint-baseline.xml；任何不在基线内的新增问题都会阻断 ci.yml 门禁。
        // 仅在有意清理存量时执行 ./gradlew :app:updateLintBaselineRelease 更新基线，并逐行审阅 diff。
        baseline = file("lint-baseline.xml")
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
                it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
                // Optional host JNI build for real Kindle reconstruction tests, never packaged.
                System.getenv("SHUFANG_KINDLE_NATIVE_DIR")?.let { nativeDirectory ->
                    it.systemProperty("java.library.path", nativeDirectory)
                }
            }
            // 本地单测跑在 JVM 上，解析层里的 android.util.Log 没有实现；
            // 允许框架方法返回默认值，避免 "Method ... not mocked" 直接把用例打挂。
            isReturnDefaultValues = true
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        // Map debug DEX directly from the APK instead of inflating it at process start.
        variant.packaging.dex.useLegacyPackaging.set(false)
    }
    onVariants { variant ->
        if (premiumEdition) variant.sources.manifests.addStaticManifestFile("src/premium/AndroidManifest.xml")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// M2：开源许可清单由 AboutLibraries 在编译期自动扫描运行时依赖并写入 res/raw/aboutlibraries.json。
// 只引 aboutlibraries-core 数据模型（不引它自带的 MD3 UI），页面由 mochi-compose 冷白分组白卡自绘。
aboutLibraries {
    // 允许联网拉取 SPDX 标准协议全文（仅 SPDX，不调用 GitHub API 免限流影响）。
    offlineMode.set(false)
    collect {
        // BOM / platform 不是实际代码库，不列入清单。
        includePlatform.set(false)
        // 不调用 GitHub API 查询远程仓库许可证，避免匿名 60 次/小时限流。
        fetchRemoteLicense.set(false)
    }
}

// 顶配静态检查：Detekt（规则见 config/detekt/detekt.yml）。
// 存量问题冻结在 config/detekt/detekt-baseline.xml；新增问题 0 容忍（maxIssues: 0）阻断 CI。
detekt {
    buildUponDefaultConfig = true
    config.setFrom(files(rootProject.file("config/detekt/detekt.yml")))
    baseline = rootProject.file("config/detekt/detekt-baseline.xml")
    // 覆盖 app 模块全部 Kotlin 源码（main / test / androidTest / debug / nonDebug / oss / benchmark）
    source.setFrom(fileTree(projectDir) { include("src/**/*.kt") })
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = "17"
    reports {
        sarif.required.set(true)
        html.required.set(true)
        txt.required.set(true)
        xml.required.set(true)
    }
}

// Baseline Profile generation runs against the plugin-created nonMinifiedRelease variant.
// It needs the benchmark receiver that skips onboarding and prepares fixtures; the variant
// is never shipped. The plugin rewrites that build type's source set, so add per variant.
androidComponents {
    onVariants(selector().withBuildType("nonMinifiedRelease")) { variant ->
        variant.sources.kotlin?.addStaticSourceDirectory("src/benchmark/java")
        variant.sources.manifests.addStaticManifestFile("src/benchmark/AndroidManifest.xml")
    }
}

// 上游已内置同包名、同 API 的补丁版 :third_party:backdrop（com.kyant.backdrop，基于 io.github.kyant0:backdrop:1.0.6）。
// mochi-compose 传递依赖的 io.github.kyant0:backdrop 会与其产生重复类（R8: Type ... defined multiple times），全局排除。
configurations.configureEach {
    exclude(group = "io.github.kyant0", module = "backdrop")
}

dependencies {
    implementation(project(":third_party:subsampling-scale-image-view"))

    // Core Android
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.graphics:graphics-shapes:1.1.0")
    // 开源许可清单核心数据模型（Apache-2.0；仅 core，不引其默认 MD3 UI）。
    implementation("com.mikepenz:aboutlibraries-core:15.3.0")
    // UI 主力：mochi-compose 0.6.6（Apache-2.0）—— MochiTheme / iOS 26+ Liquid Glass 招牌件 / Lucide 图标
    implementation("io.github.feice11:mochi-compose:0.6.6")
    implementation("io.github.feice11:mochi-icons:0.6.6")
    implementation("io.github.feice11:mochi-ios:0.6.6")
    // 双引擎底座：MIUI X（Apache-2.0，零传染）—— 全 App 日常基础件的统一兜底组件层。
    // 锁定 0.9.4 正式版（Kotlin 2.4.20 发布，兼容项目 Kotlin 2.4.21 + Compose BOM 2026.12.00）：
    //  · 0.9.5-beta03 的 AAR metadata 要求 compileSdk 37.2，项目/AGP 9.5.3 基线为 android-37.1，实测冲突已回退；
    //  · 0.9.5-rc* 要求 Kotlin 2.5.0，政策明令绝不拉升 Kotlin；
    //  · 不引 miuix-blur（要求 minSdk 33 且与 mochi-ios 玻璃管线重叠）。
    // 0.9.5 系为预发布版，Lint NewerVersionAvailable 的升级提示按政策显式抑制。
    //noinspection NewerVersionAvailable
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")
    //noinspection NewerVersionAvailable
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.4")
    //noinspection NewerVersionAvailable
    implementation("top.yukonga.miuix.kmp:miuix-squircle-android:0.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2")
    // Vendored subset of Fluent UI System Icons containing only vectors used by AppIcons.
    implementation(files("libs/fluentui-system-icons-used.jar"))
    // 2.x 2.3.0（core + blur）：Haze 2 已拆分为 low-level haze 与 haze-blur 两个模块。
    implementation("dev.chrisbanes.haze:haze:2.3.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.3.0")
    implementation(project(":third_party:backdrop"))
    implementation("io.github.kyant0:shapes:1.2.1")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.10.2")

    // Hilt
    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-android-compiler:2.61")
    implementation("androidx.hilt:hilt-navigation-compose:1.4.0")

    // Room
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    // Faithful, sandboxed EPUB HTML/CSS rendering
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("org.jsoup:jsoup:1.24.1")
    implementation(project(path = ":third_party:word-converters", configuration = "shadow"))

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Linear-time regular expressions for local highlight rules.
    implementation("com.google.re2j:re2j:1.9")

    // PDF text extraction and persistent background conversion
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // AES-256 加密备份 ZIP（M3 #44；Apache-2.0，Java 8 字节码，无传递依赖）
    implementation("net.lingala.zip4j:zip4j:2.12.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.hilt:hilt-work:1.4.0")
    ksp("androidx.hilt:hilt-compiler:1.4.0")

    // Markdown -> 安全本地 EPUB（CommonMark 扩展）
    implementation("org.commonmark:commonmark:0.33.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.33.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.33.0")
    implementation("org.commonmark:commonmark-ext-task-list-items:0.33.0")
    implementation("org.commonmark:commonmark-ext-autolink:0.33.0")
    implementation("org.commonmark:commonmark-ext-footnotes:0.33.0")
    implementation("org.commonmark:commonmark-ext-yaml-front-matter:0.33.0")
    implementation("io.noties.markwon:core:4.6.2") {
        exclude(group = "com.atlassian.commonmark")
    }
    implementation("io.noties:prism4j:2.0.0") {
        // Prism4j 2.0.0 still publishes the Java 5 annotations jar, which
        // duplicates the modern annotations artifact already used by AndroidX.
        exclude(group = "org.jetbrains", module = "annotations-java5")
    }
    implementation("ru.noties:jlatexmath-android:0.2.0")
    // Direct dependency: 本地网络请求使用 OkHttp 的流式请求体。
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // Coil 3（Image Loading）：coil-network-okhttp 提供 OkHttp 网络拉取器。
    implementation("io.coil-kt.coil3:coil:3.7.0")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-svg:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    if (premiumEdition) implementation("com.google.ai.edge.litert:litert:2.5.0")

    // SVG rasterisation for reader-layout images (coil-svg already pulls this in at runtime;
    // declared explicitly so the reader can rasterise SVG illustrations itself).
    implementation("com.caverock:androidsvg-aar:1.4")

    // Image dominant color extraction
    implementation("androidx.palette:palette-ktx:1.1.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.json:json:20261213")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.5.1")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    // Installs the bundled Baseline Profile on devices where the store does not.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":benchmark"))

    // 顶配静态检查：Slack compose-lints（随 :app:lintRelease 自动运行）。
    // 1.6.1 为最新稳定版（构建于 Kotlin 2.4.20 / Lint 32.4.1），对齐当前 AGP 9.5.3 / Kotlin 2.4.21。
    lintChecks("com.slack.lint.compose:compose-lint-checks:1.6.1")
}

