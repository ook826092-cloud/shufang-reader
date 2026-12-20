# 随身书房 · 顶配静态检查三件套接入说明

本 PR 新增三把顶级质量与安全门禁（零修改主仓业务代码）：

1. **GitHub 官方 `CodeQL`（`.github/workflows/codeql.yml`）**
   - 覆盖 `java-kotlin`（Android 主仓）+ `javascript-typescript`（`md-engine/`、`readability_bridge.js`、未来迷你应用宿主）。
   - 使用 `security-extended` 规则集，专扫 **SSRF、SQL 注入、Zip Slip 路径穿越、XSS、硬编码密钥**。
   - 自动跳过 Draft PR，避免多草稿并发抢算力；每周一 UTC 02:30 定时全量扫。

2. **Detekt Kotlin 静态质量（`config/detekt/detekt.yml`）**
   - 严抓 **空 `catch`、吞异常、不安全 `!!`、超长函数、`TODO/FIXME` 遗留**。
   - 合入启用时在根 `build.gradle.kts` 接入 `io.gitlab.arturbosch.detekt` 插件：
     ```kotlin
     detekt {
         config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
         baseline = file("$rootDir/config/detekt/detekt-baseline.xml")
         buildUponDefaultConfig = true
     }
     ```
   - 首次执行 `./gradlew detektBaseline` 冻结上游既有存量，此后所有新增代码 **0 容忍阻断**。

3. **Slack `compose-lints`（Compose 性能与重组审查）**
   - 专抓 **`@Composable` 命名、不可变集合/稳定参数、忘记 `remember`、Modifier 顺序错误、不必要的重组**。
   - 在 `app/build.gradle.kts` 的 `dependencies` 中加入一行即可随 `lintRelease` 自动生效：
     ```kotlin
     lintChecks("com.slack.lint.compose:compose-lint-checks:1.4.2")
     ```
   - 若上游存量有提示，直接用现有 `app/lint-baseline.xml` 冻结，确保**所有新写 UI（轨道 G 及后续 M1/M2）100% 干净零问题**。
