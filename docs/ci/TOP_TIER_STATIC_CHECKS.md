# 随身书房 · 顶配静态检查三件套与真机基准

本仓库把三把质量与安全门禁正式焊死进 CI，并另备一条按需触发的 Macrobenchmark 仪表基准通道。
所有门禁都遵循同一个原则：**存量问题冻结进 baseline，增量新代码 0 容忍阻断**（靠 baseline，绝不靠关规则）。

---

## 1. GitHub 官方 `CodeQL`（`.github/workflows/codeql.yml`）

- 覆盖 `java-kotlin`（Android 主仓）+ `javascript-typescript`（`md-engine/`、`readability_bridge.js`、未来迷你应用宿主）。
- 使用 `security-extended` 规则集，专扫 **SSRF、SQL 注入、Zip Slip 路径穿越、XSS、硬编码密钥**。
- 自动跳过 Draft PR，避免多草稿并发抢算力；每周一 UTC 02:30 定时全量扫。

---

## 2. Detekt Kotlin 静态质量（`config/detekt/detekt.yml`）

- **版本**：`io.gitlab.arturbosch.detekt` **1.23.8**（Maven Central / Gradle Plugin Portal 最新稳定版，
  在 JDK 21 + Gradle 9.7.0 + AGP 9.5.3 + Kotlin 2.4.21 源码树上实测通过；更高的 2.x 目前仍只有 alpha，不采用）。
- **接入位置**：
  - 根 `build.gradle.kts` 声明 `id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false`；
  - `app/build.gradle.kts` 应用插件并配置：`config/detekt/detekt.yml`、`buildUponDefaultConfig = true`、
    `baseline = config/detekt/detekt-baseline.xml`，源码覆盖 `app/src/**/*.kt`（main / test / androidTest / debug / nonDebug / oss / benchmark）。
- **规则重点**：空 `catch`、吞异常、`TooGenericExceptionCaught`、不安全可空调用、超长函数 / 过高圈复杂度、
  过多函数、`TODO/FIXME` 遗留、超长行（140 列）等。
- **存量锁定**：`config/detekt/detekt-baseline.xml` 冻结当前存量问题，`build.maxIssues = 0` 使任何
  **baseline 之外的新增问题直接阻断 CI**。
- **CI 门禁**：`.github/workflows/ci.yml` 的独立 job `Detekt 静态质量门禁` 真实执行 `./gradlew :app:detekt`，
  并通过 `actions/upload-artifact` 上传 `detekt.sarif` / `detekt.html` / `detekt.txt` / `detekt.xml`（artifact 名 `detekt-reports`）。
- **本地命令**：
  ```bash
  ./gradlew :app:detekt          # 按门禁跑，新增问题直接失败
  ./gradlew :app:detektBaseline  # 仅在有意清理存量时重生 baseline（务必人工逐行审阅 diff）
  ```

---

## 3. Slack `compose-lints`（Compose 性能与重组审查）

- **版本**：`com.slack.lint.compose:compose-lint-checks` **1.6.1**（最新稳定版，构建于 Kotlin 2.4.20 / Lint 32.4.1）。
  - 仓库已升级至 AGP 9.5.3（Lint 32.5.3，`CURRENT_API = 16`）/ Kotlin 2.4.21，与 1.6.1 对齐（1.6.1 注册表 `api = minApi = 16`）；
    1.4.2 只面向旧 Lint 31 / AGP 8.x，不再使用。
- **接入位置**：`app/build.gradle.kts` 的 `dependencies` 中：
  ```kotlin
  lintChecks("com.slack.lint.compose:compose-lint-checks:1.6.1")
  ```
  随 `:app:lintRelease` 自动生效。
- **规则重点**：`ComposeModifierMissing` / `ComposeModifierReused` / `ComposeModifierWithoutDefault`、
  `ComposeUnstableCollections`、`ComposeRememberMissing`、`ComposeNamingUppercase` / `ComposeNamingLowercase`、
  `ComposeParameterOrder`、`ComposeViewModelForwarding` / `ComposeViewModelInjection`、`SlotReused` 等 23 条。
- **存量锁定 + 零容忍**：`app/build.gradle.kts` 已开启 `lint { abortOnError = true; warningsAsErrors = true }`，
  并把当前存量 **Error + Warning（含 compose-lints 全部告警）** 一并冻结进 `app/lint-baseline.xml`。
  任何不在基线内的新增 Lint / compose-lints 问题（哪怕只是 Warning）都会升级为 Error 阻断 CI。
- **CI 门禁**：`ci.yml` 的 `静态检查与合规基线` job 执行 `./gradlew :app:compileReleaseKotlin :app:lintRelease`，
  并上传 `lint-diagnostics`（XML / HTML / TXT 报告）。
- **本地命令**：
  ```bash
  ./gradlew :app:lintRelease                    # 按门禁跑，新增问题直接失败
  ./gradlew :app:updateLintBaselineRelease      # 仅在有意清理存量时更新 release 基线（务必审阅 diff）
  ```

---

## 4. Macrobenchmark / 真机基准

### 4.1 本地连接小米真机一键跑（推荐，数据代表真实体验）

前提：手机已开启「开发者选项 → USB 调试」，USB/无线已连接并 `adb devices` 可见（未授权先在手机上点允许）；
电量 ≥ 20% 或插电（避免 `LOW-BATTERY` 报错），解锁亮屏。

```bash
# 全量 Macrobenchmark（冷启动 / 大 TXT·EPUB 首开 / 连续翻页 / 书架滚动等）
./gradlew :benchmark:connectedBenchmarkAndroidTest

# 只跑单个用例（例：冷启动）
./gradlew :benchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.shufang.reader.benchmark.ReaderMacrobenchmark#coldStartup

# 只跑某几个用例（逗号分隔）
./gradlew :benchmark:connectedBenchmarkAndroidTest \
  "-Pandroid.testInstrumentationRunnerArguments.class=app.shufang.reader.benchmark.ReaderMacrobenchmark#coldStartup,app.shufang.reader.benchmark.ReaderMacrobenchmark#continuousThirtyPageTurnsTxt"
```

真机运行**不需要**加 `androidx.benchmark.suppressErrors=EMULATOR`；该参数只在模拟器上使用。
结果报告位于 `benchmark/build/reports/androidTests/connected/` 与 `benchmark/build/outputs/connected_android_test_additional_output/`。

### 4.2 GitHub Actions 模拟器基准（`.github/workflows/macrobenchmark.yml`）

- **仅手动触发**：`workflow_dispatch`，绝不挂 `pull_request` / `push`，不拖慢日常 PR；合入默认分支后
  在 GitHub Actions 页面（或 `gh workflow run macrobenchmark.yml -f api_level=35`）触发。
- **输入参数**：
  - `api_level`：模拟器 API 级别（`34` / `35` / `36`，默认 `35`）；
  - `test_class`：要跑的测试类/方法，默认 `app.shufang.reader.benchmark.ReaderMacrobenchmark`，留空跑全部。
- **实现**：KVM 硬件加速 + `reactivecircus/android-emulator-runner@v2`（`pixel_6` / `x86_64` / `google_apis` /
  4 GB RAM / 关闭动画），脚本内执行 `:benchmark:connectedBenchmarkAndroidTest`，并显式传入
  `androidx.benchmark.suppressErrors=EMULATOR`（模拟器数据只用于回归趋势参考，**不代表真机**）；结果与报告作为
  artifact `macrobenchmark-results-api<API>` 上传。

### 4.3 `benchmark/` 模块现状备注（本 PR 未改动）

- 模块为 `com.android.test`（`targetProjectPath = ":app"`、self-instrumenting、`baselineProfile { useConnectedDevices = true }`），
  依赖 `benchmark-macro-junit4:1.4.1` + `uiautomator:2.3.0`。
- 静态审阅发现两处待后续清理（不影响本 PR 门禁，避免与并行 PR #20 冲突故未改）：
  - `BaselineProfileGenerator.kt` 仍用 `By.textStartsWith("Lumi ")` 查找内置引导书，`BenchmarkBooks.kt` 的 fixture 名仍带 `lumi_*` / `Lumi EPUB` 旧品牌残留，且该选择器在改名后可能匹配不到；
  - 真机 / 模拟器实际可跑性尚未在本 PR 验证（本机无 Android 设备），需在真机上首次执行上面的命令确认。
