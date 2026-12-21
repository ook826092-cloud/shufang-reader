# 随身书房 · M2 发版前独立复审 B：真接线与发版配置复核

- **复审角色**：发版前独立工程与接线审稿官 B（只读复审；未改 `origin` 代码、未提 PR、未触发 Release / CI 重跑）
- **复审对象**：`ook826092-cloud/shufang-reader` · `origin/main` @ **`704545547f0b2560e856de43dd23727d3e543d6e`**（`ci: cache per-shard test results as small deltas for hot reruns (#52)`，2026-12-21 18:25 +0800；已含 PR #22 + #23 + #24 + #25 + #51 + #52）
- **复审副本**：`/workspace/scratch/shufang-reaudit-b`（fresh `git clone --depth 1` → `7045455`，只读比对；本地只跑了 `check-baseline.sh` 与 `tools/md-engine-tests/test_offline.py`，未改任何源码）
- **复审时间**：2026-12-21 晚 (Asia/Shanghai)
- **依据**：前一轮报告 `/workspace/shufang-modules/M2_PRE_RELEASE_AUDIT_B_WIRING.md`（基线 `ef5a2de`，B-01–B-06 + S-01–S-09）、GitHub Issue #28、GitHub Actions / GitHub API 实测

---

## 0. 复审结论

> ## **BLOCK（仅剩「CI 重跑绿灯」与「B-04 发版收口动作」，无未修代码阻断）**
>
> - **代码 / 接线维度：PASS** —— 前轮 6 项阻断里，**B-01、B-02、B-05、B-06 已修实并带回归测试**；**B-03 的 2 条 `ContinuousScrollReaderTest` 失败已修复**，`main` 上 4 个分片 **3482 条 JVM 单测 0 失败**。
> - **发版门禁维度：暂为 BLOCK** —— 最新 `main` @ `7045455` 的 `CI · 静态检查门禁`（run **`50780094791`**）整体结论仍为 **failure**：4 个单测分片与 `static-checks` 全绿，但 `Detekt 静态质量门禁` 执行阶段拉取 `detekt-cli:1.23.8` 时遭 Maven Central **HTTP 429**，job 失败（非代码缺陷，但 `release.yml` 复用的正是 `ci.yml`，需重跑至全绿后再发版）。
> - **发版元数据维度：未做（预期内）** —— **B-04** 按计划留作发版收口：`versionCode = 2` / `versionName = 0.2.0-m1`、`CHANGELOG.md` 仍无 M2 章节，**属发版动作、非阻断代码 Bug**；发版前须升至 **`v0.3.0-m2`（`versionCode = 3`）** 并同步 `docs/app-config.json` 的 `update` 块。
> - **建议项 S-01–S-09**：S-01、S-02、S-07 已修；S-03 只修了账单文档陈述（符号改名按文档计划留待下一顺位）；S-04、S-05、S-09 仍未动；S-06 维持合规保留；S-08 部分收尾。**S-05 文档状态严重滞后**（README / HANDOFF / PARALLEL_BOARD / docs/audit 仍写 `main @ 4826a9d`、`PR #22 OPEN`、B-01/B-02 返工中），发版前强烈建议同步。

### 可直接同步到 Issue #28 的勾选状态表

```markdown
## 复审 B 复核结果（main @ 7045455，2026-12-21 晚）

### 阻断级
- [x] B-01 WebViewAssetLoader 路径注册顺序已修复（/assets/md_engine/assets/ 先于 /assets/md_engine/），回归测试已补
- [x] B-02 NetworkLogInterceptor 已挂到全部生产 OkHttpClient（attachNetworkInterceptor），装配测试已补
- [ ] B-03 原 2 条 ContinuousScrollReaderTest 失败已修（3482 条单测 0 失败）；但最新 main CI（run 50780094791）因 Detekt 依赖下载 429 整体红灯，需重跑至全绿
- [ ] B-04 版本号/CHANGELOG 仍为 M1（发版动作：v0.3.0-m2 / versionCode 3，非代码 Bug）
- [x] B-05 R8 mapping.txt 已归档（artifact）+ SourceFile,LineNumberTable 已打开
- [x] B-06 docs/app-config.json 已补齐（raw 200，terms/privacy 与 BundledPolicy 对齐）

### 建议项
- [x] S-01 FB2 已登记远端书库（SUPPORTED_EXTENSIONS + MIME + 测试）
- [x] S-02 WebDAV 默认目录已改 Shufang（8 语言提示一致）
- [ ] S-03 账单文档失实已更正；三符号（LumiMorphText / usesFlatLumiChrome / lumiRowClickable）改名仍未做（文档已明示留待下一顺位）
- [ ] S-04 LocalShufangBrowserState 仍只在 ShufangBrowserHost 内部提供（收藏页仍走 Activity 往返兜底）
- [ ] S-05 README / HANDOFF / PARALLEL_BOARD / docs/audit 仍停留在 main @ 4826a9d、PR #22 OPEN，严重滞后
- [ ] S-06 词典运行期仍依赖上游 huangder/Lumi_Books（合规保留；未改）
- [x] S-07 ShufangFonts 注释/口径已改（随包内置，bundledInApk=true）
- [ ] S-08 部分修：baseline profile 旧符号已清；licenses.html / 旧彩蛋 / Welcome 死参数 / SponsorActivity 命名仍在
- [ ] S-09 check-baseline.sh 仍不扫描 Kotlin 用户可见字符串字面量（未改）
- [ ] 遗留：MarkdownEngineReader.kt:710「已复制」Toast 硬编码中文（PR #53 未碰且 PR #53 自身 OPEN/红）
```

---

## 一、B-01–B-06 逐项实查（文件 + 行号）

### B-01 ✅ PASS —— `WebViewAssetLoader` 注册顺序已修复，且回归测试覆盖

| 项 | 证据 |
|---|---|
| 具体前缀先于通用前缀 | `app/src/main/java/app/shufang/reader/ui/reader/MarkdownEngineReader.kt:213-223` `buildMarkdownEngineAssetLoader(...)`：`:219` 先注册 `.addPathHandler("/assets/md_engine/assets/", SnapshotAssetsPathHandler(assetsDirectory))`；`:220` 后注册 `.addPathHandler("/assets/md_engine/", WebViewAssetLoader.AssetsPathHandler(context))`（**不再注册通用 `/assets/`**，暴露面同步收窄）；`:221` `/md-document/` |
| 注释与理由 | `MarkdownEngineReader.kt:207-212` 明确说明「snapshot handler must be registered before APK asset handler because WebViewAssetLoader returns the first non-null match and AssetsPathHandler answers missing files with empty 404」 |
| 生产接线 | `MarkdownEngineReader.kt:562` `val assetLoader = buildMarkdownEngineAssetLoader(context, assetsDirectory, documentFile)`（唯一生产调用点）；`assetsDirectory` 定义 `:518` `documentFile.parentFile?.let { File(it, "assets") }` |
| URL / 路径一致性 | `MarkdownEngineReader.kt:455` `ASSET_BASE_URL = "$ENGINE_ORIGIN/assets/md_engine/assets/"` → `:526` `put("assetBase", ASSET_BASE_URL)`；`app/src/main/assets/md_engine/md-engine.js:1084-1101` 相对路径经 `parts.map(encodeURIComponent).join('/')` 拼到 `assetBase` |
| 剪藏 `assets/…` 双前缀核对 | `WebClipperService.kt:484-485` `relativePath = "assets/$assetName"`、落盘 `outputDirectory/assets/$assetName`；`MarkdownSnapshotStore.kt:62-66` 按 `File(stage, "assets/$relative")` 落成 `<snapshot>/assets/assets/<name>`；`SnapshotAssetsPathHandler`（`MarkdownEngineReader.kt:178-203`）收到 `assets/<name>` 后解析为 `File(rootDir=<snapshot>/assets, "assets/<name>")` → **落盘/读取一致** |
| 回归测试 | `app/src/test/java/app/shufang/reader/ui/reader/MarkdownEngineReaderWiringTest.kt:29-48` `snapshotAssetRouteWinsBeforeGenericAssetsHandler`（Robolectric 直接 `loader.shouldInterceptRequest("https://appassets.androidplatform.net/assets/md_engine/assets/images/pic.png")` 断言 mime `image/png` 且字节一致）；`:50-75` 重建加载器；`:109-124` 静态 SVG 放行 / 动态 SVG 拒绝；`:77-107` C-01 slug/anchor 回归 |
| 本地实跑 | `python3 tools/md-engine-tests/test_offline.py` → **63/63 PASSED in 24.99s**（比上轮 62 项新增 C-01 中文冒号/超 30 字/下划线/重复标题目录锚点断言） |

### B-02 ✅ PASS（主体）—— 拦截器已挂到全部生产 `OkHttpClient`，有真实装配测试

- **统一入口**：`app/src/main/java/app/shufang/reader/shufang/feature/diagnostics/LogCenter.kt:253-257`
  ```kotlin
  fun attachNetworkInterceptor(builder: OkHttpClient.Builder): OkHttpClient.Builder {
      peek()?.networkInterceptor?.let { builder.addInterceptor(it) }
      return builder
  }
  ```
- **生产客户端逐个挂载**（全仓 `grep OkHttpClient.Builder|OkHttpClient()` 除测试/诊断包外每处均走 `attachNetworkInterceptor`）：

| 客户端 | 位置 |
|---|---|
| `RemoteHttp`（OPDS 基础 client + `clientFor` 派生） | `data/remote/RemoteHttp.kt:222`（lazy）、`:224-234`（`buildBaseClient()` 链式 `attachNetworkInterceptor`）、`:246-253` `baseClient.newBuilder()` 保留拦截器 |
| `WebdavClient` | `data/sync/WebdavClient.kt:41` |
| `TranslationHttpClient` | `translation/TranslationHttpClient.kt:55` |
| `DictionaryRepository` | `dictionary/DictionaryRepository.kt:61` |
| `OpenGraphFetcher` | `shufang/feature/webbookmark/OpenGraphFetcher.kt:331-332` |
| `WebClipperService` | `shufang/feature/webclipper/WebClipperService.kt:203-204` |
| `WebBookmarkImageLoader` | `shufang/feature/webbookmark/WebBookmarkImageLoader.kt:29-30` |
| `ExternalTtsHttpClient` | `tts/ExternalTtsHttpClient.kt:124` |
| `GitHubContributorsClient` | `data/github/GitHubContributorsClient.kt:26` |
| `RemoteLibrarySupport` 封面 Coil 兜底 client | `ui/home/remote/RemoteLibrarySupport.kt:50` |
| `MarkdownExternalSvgFetcher` / `MarkdownExternalImageFetcher` | `ui/reader/MarkdownEngineReader.kt:253` / `:331`（lazy，注释说明在 `ShufangLogCenter` 初始化后构建） |

- **启动顺序**：`EBookReaderApp.kt:86-89` 在 `super.onCreate()` 后立即 `ShufangLogCenter.getOrInit(applicationContext, BuildConfig.VERSION_NAME)`；Application 字段注入均为 `dagger.Lazy` 或非网络对象（`:40-67`、`:70-75`），网络客户端都是 `by lazy`/按需构造，不会抢在 `getOrInit` 前固化。
- **装配测试**：`app/src/test/java/app/shufang/reader/shufang/feature/diagnostics/NetworkLogWiringTest.kt`
  - `:40-47` `setUp` 先初始化日志中心；
  - `:54-80` `allProductionOkHttpClientsCarryTheNetworkLogInterceptor` 反射取出 `client` 字段，逐个断言 `interceptors` 含同一个 `networkInterceptor` 实例（覆盖 `WebdavClient` / `GitHubContributorsClient` / `TranslationHttpClient` / `OpenGraphFetcher` / `WebClipperService` / `ExternalTtsHttpClient` / `RemoteHttp.buildBaseClient()` / `WebBookmarkImageLoader.guardedClient` / `MarkdownExternalSvgFetcher` / `MarkdownExternalImageFetcher` / `DictionaryRepository`）；
  - `:83-112` `enabledLogCenterRecordsRequestsFromAttachedClients` 用 `MockWebServer` 实发 `/wired-probe`，断言 REQUEST 通道收到 `statusCode == 200` 条目；`finally` 关开关清理。`main` CI 4 分片 0 失败，即该测试已通过。
- **遗留（非本轮阻断核心，建议后续补）**：
  - 原报告也提到「应用报错」通道。全仓 `grep` `recordError` / `recordBreadcrumb` / `coroutineExceptionHandler` 在 `shufang/feature/diagnostics/` 之外 **仍为 0 调用**（`LogCenter.kt:166` 仅代理定义）；也就是说当前只有全局未捕获异常链（`CrashAndErrorLogger.kt:283-301` 安装）会落 ERROR，协程异常/业务失败上报尚未接入。
  - `NetworkLogWiringTest` 未覆盖 `RemoteLibrarySupport.kt:50` 的内联兜底 client（源码已正确调用 `attachNetworkInterceptor`），且构造顺序是先 `getOrInit` 后 new client，未验证冷启动真实顺序（当前 `Application` 注入图已静态核对无提前构造风险）。

### B-03 ⚠️ 原失败已修复、单测全绿；但最新 `main` CI 因 Detekt 依赖 429 整体红灯

- **前轮 2 条失败的修复**（对比 `ef5a2de` → `7045455` 的 `app/src/test/java/app/shufang/reader/ui/reader/ContinuousScrollReaderTest.kt`）：
  - `continuousTextUsesThePagedReadersLineSpacingMetrics`（`:190-204`）：`waitUntil { restored }` 后新增 `awaitVisibleTextView()`（`:196`）确保可见 TextView 就绪再断言行距；
  - `revisionKeepsVisibleTextWhileReplacementDecodeIsBlocked`（`:529-560`）：把 decode 阻塞改为 `AtomicBoolean decodeBlocked`（`:535-538`），先断言初始恢复视口 `firstVisibleItemScrollOffset > 1000`（`:546-550`），再 `waitUntil { decodeBlocked.get() }` 确认新解码请求已发起再断言旧正文与视口保持（`:554-560`）；`gate.await` 超时 10s→30s。均未用 `@Ignore`/跳过/删断言。
  - 其他时序稳定性小修：触摸自动滚动帧数 30→60（`:878`）、touch 后 `waitForIdle()`（`:873`）。
- **最新 `main` CI 实测（GitHub Actions API）**：
  - Run **`50780094791`**（`CI · 静态检查门禁`，event=`push`，head=`7045455`，2026-12-21T10:26:00Z，run_number 135）→ **conclusion = failure**，job 明细：
    | job | 结果 |
    |---|---|
    | 静态检查与合规基线 | ✅ success |
    | JVM 单元测试（分片 0/4） | ✅ success（154 个测试类，896 条用例，失败 0，错误 0，跳过 3） |
    | JVM 单元测试（分片 1/4） | ✅ success（154 类，786 条，失败 0，错误 0，跳过 5） |
    | JVM 单元测试（分片 2/4） | ✅ success（156 类，898 条，失败 0，错误 0，跳过 1） |
    | JVM 单元测试（分片 3/4） | ✅ success（156 类，902 条，失败 0，错误 0，跳过 0） |
    | Detekt 静态质量门禁 | ❌ **failure** |
    | **合计单测** | **3,482 条用例，失败 0、错误 0、跳过 9**（`ContinuousScrollReaderTest` 两条均在套件内且通过） |
  - Run **`50780094776`**（`CodeQL 安全漏洞扫描`，同 head `7045455`）→ ✅ **success**（java-kotlin / javascript-typescript 双绿）。
  - 同一内容在 PR #52 分支（head `b9ce8ff`，run `50778266196`）曾经 **CI success**，说明代码本身绿灯。
- **Detekt job 失败根因（日志原文）**：`> Task :app:detekt FAILED` → `Could not resolve io.gitlab.arturbosch.detekt:detekt-cli:1.23.8` → `Could not GET 'https://repo.maven.apache.org/maven2/io/gitlab/arturbosch/detekt/detekt-cli/1.23.8/detekt-cli-1.23.8.pom'. Received status code 429 from server: Too Many Requests`。
  - 重试盲区：`.github/workflows/ci.yml:269-290` detekt 步骤只在日志**不含** `^> Task :`（配置/插件解析阶段）时重试；`:281-283` `if grep -qE '^> Task :' "$LOG"; then ... exit "$code"`。本次 429 发生在 `:app:detekt` 任务已开始后的依赖解析，因此首轮失败即退出，未重试。
- **对发版的含义**：`.github/workflows/release.yml:55-61` `static-checks` job `uses: ./.github/workflows/ci.yml`，`build-release` `needs: static-checks`；`ci.yml` 的 `detekt`（`:220` 起）任一失败即门禁失败。因此**在 main 重跑至全绿（或把 detekt 执行阶段依赖 429 纳入有限重试）之前，不能宣称发版门禁通过**。这属于 CI 基础设施瞬时问题，不构成代码缺陷。

### B-04 ⏳ 待发版动作（非阻断代码 Bug）—— 版本元数据仍为 M1

- `app/build.gradle.kts:61-62`：`versionCode = 2`、`versionName = "0.2.0-m1"`（尚未升到 **`versionCode = 3` / `versionName = "0.3.0-m2"`**）。
- `CHANGELOG.md:8` 顶部仍为 `## [0.2.0-m1] - 2026-12-20`，下一章节 `:32` 为 `## [0.1.0-m0]`，**无 M2 章节**。
- `docs/app-config.json:4-6` 仍广告 `latest_version_name = 0.2.0-m1` / `latest_version_code = 2` / `release_url = .../releases/tag/v0.2.0-m1`；发版后须同步改成 `0.3.0-m2` / `3` / `.../v0.3.0-m2`（否则老客户端检查更新看不到 M2，新客户端手动检查仍报最新）。
- 连带风险：`.github/workflows/release.yml:283-289` 若 tag 找不到匹配章节会回退 `sections[0]`（即 0.2.0-m1 日志）；`.github/workflows/release.yml:309` Release 附件只挂 `dist/*.apk` + `dist/SHA256SUMS.txt`。发版前务必先补 `## [0.3.0-m2] - 2026-12-21`（或发版日）章节，tag 与 `versionName` 完全一致。

### B-05 ✅ PASS —— R8 `mapping.txt` 已归档 + 反混淆属性已打开

- `app/proguard-rules.pro:15-18`：
  ```
  -keepattributes SourceFile,LineNumberTable
  -renamesourcefileattribute SourceFile
  ```
  （不再是注释；`:63` 仍有 `-dontoptimize`，但 shrink/obfuscation 仍产出 `mapping.txt`）
- `.github/workflows/release.yml:208-214`：`assembleRelease` 后 `find app/build ... '*/outputs/mapping/release/mapping.txt'`，缺失即 `::error::` 退出；存在则 `cp "$MAPPING_FILE" dist/mapping.txt` 并打印字节数。
- `.github/workflows/release.yml:236-242`：单独 `actions/upload-artifact@v4` 上传 `dist/mapping.txt`，artifact 名 `shufang-reader-release-mapping`，`if-no-files-found: error`，保留 30 天；**不放入公开 Release 附件**（`:309` 仅 `dist/*.apk dist/SHA256SUMS.txt`），与「留档反混淆、不外泄」相符。

### B-06 ✅ PASS —— `docs/app-config.json` 已补齐并可正常解析

- 文件存在：`docs/app-config.json:1-15`（456 bytes），实测 `curl https://raw.githubusercontent.com/ook826092-cloud/shufang-reader/main/docs/app-config.json` → **HTTP 200**（内容与仓库内一致）。
- 字段与消费端对齐：
  - `update.latest_version_name = "0.2.0-m1"`、`latest_version_code = 2`、`release_url`（`:4-6`）→ `UpdateChecker.kt:141-165` `parseConfig` 用 `latest_version_name` / `latest_version_code` / `release_url` 解析，键名匹配；
  - `terms_version = 4`、`privacy_version = 5`（`:11-12`）与 `ui/settings/BundledPolicy.kt:14-15` `TERMS(4, ...)`、`PRIVACY(5, ...)` 一致；
  - `fonts: []`（`:13`）与 `blocked_opds_urls: []`（`:14`）为合法空数组；霞鹜文楷已随包内置（见 S-07），远程字体当前无需下发；
  - `schema_version = 1`（`:2`）。
- 调用链：`UpdateChecker.kt:27` `CONFIG_URL` 指向该文件；`:129-139` 缓存击穿请求 → 200 JSON → `ConfigFetchResult.Success`；`SettingsViewModel.kt:1316-1390` 手动检查不再走 `network_error` 分支，当前版本 2 = 配置版本 2 → 提示 `update_already_latest`（`:1380-1383`）；`FontDownloadManager.kt:38-42` 拿到 `remoteFonts = emptyList()` 而非 null，不再因 404 失效；`RemoteLibraryViewModel` 的 `blockedOpdsUrls` 也为合法空集。

---

## 二、S-01–S-09 逐项复核

| 编号 | 状态 | 证据与说明（main @ 7045455） |
|---|---|---|
| **S-01** FB2 远端书库 | ✅ **已修** | `data/remote/RemoteBookFiles.kt:9` `SUPPORTED_EXTENSIONS` 含 `"fb2"`；`:18` `MIME_EXTENSIONS` 含 `"application/x-fictionbook+xml" to "fb2"`；`UNSUPPORTED_MIME_LABELS`（`:28-37`）已移除普通 FB2，仅保留 `application/fb2+zip`、`application/x-zip-compressed-fb2` 两种压缩 FB2 变体（合理，导入器确实不支持）；`:74` `mimeTypeForExtension("fb2")` 原有映射保留。新增测试 `app/src/test/java/app/shufang/reader/data/remote/RemoteBookFilesFb2Test.kt:9-16` 断言 MIME↔扩展名与支持列表 |
| **S-02** WebDAV 默认目录 | ✅ **已修** | `domain/model/WebdavConfig.kt:40-41` `DEFAULT_SYNC_PATH = "Shufang"`（注释说明已保存的旧 `LumiBooks` 值原样保留）；`DataStoreManager.kt:1492` 读取缺省回退 `WebdavConfig.DEFAULT_SYNC_PATH`；`WebdavSettingsScreen.kt:218` 保存空值回退 `DEFAULT_SYNC_PATH`；8 份 `res/values*/strings.xml` 的 `webdav_sync_path_hint` 全部已改「默认为 Shufang」（`values/strings.xml:911`、`values-zh-rCN/strings.xml:723`、`values-en/strings.xml:870`、`values-ja/strings.xml:642`、`values-ko/strings.xml:642`、`values-zh-rHK|rMO|rTW/strings.xml:642`）。全仓 `grep LumiBooks` 仅剩 `WebdavConfig.kt:40` 注释一处 |
| **S-03** 三符号改名 + 账单更正 | ◐ **部分完成** | **账单文档已更正**：`docs/全仓品牌与小尾巴清扫账单.md:55-60` 已如实写明 `LumiMorphText` 被 16 生产文件+1 测试引用、`usesFlatLumiChrome` 8 文件、`lumiRowClickable` 8 文件，并标注「待下一顺位单一机械替换 commit 统一改名」。**改名本身未做**：`ui/components/LumiMorphText.kt:65,72`、`ui/theme/AppTokens.kt:30`、`ui/components/ShufangFormControls.kt:60` 定义仍在；`grep` 命中 29 个生产文件 + 测试 `ShufangMorphTest.kt` 仍用旧名。均为 `internal`，不影响功能，非阻断 |
| **S-04** `LocalShufangBrowserState` | ❌ **未修** | `shufang/ui/components/ShufangBrowserHost.kt:41` 定义、`:71` `CompositionLocalProvider(LocalShufangBrowserState provides state)` **仍只包住 Host 自己的 `Box`**（`:72-125`），而 Host 作为 NavGraph 根 Box 的兄弟浮层挂载（`ui/navigation/NavGraph.kt:2397-2400`）；`shufang/feature/webbookmark/WebBookmarksScreen.kt:80` 读 `LocalShufangBrowserState.current`、`:105` 仍 `if (browser != null) browser.open(url) else AppBrowser.open(context, url)` → 该页始终为 null，继续走一次 Activity 往返兜底（可用但多绕一圈） |
| **S-05** README / HANDOFF / PARALLEL_BOARD 滞后 | ❌ **未修（滞后更严重）** | 仍停留在 `main @ 4826a9d`：`README.md:9`（`main @ 4826a9d`、`PR #22 OPEN`、三审 BLOCK 返工中）、`:49`（B-01 返工中）、`:50`（S-01 返工中）、`:54`（**B-02 尚未挂到任何生产 OkHttpClient**）、`:66-67`（一线本地返工中 / 二线 PR #22 OPEN）、`:103`、`:226`（CI 实测仍列旧 run `50752827057`）；`docs/status/HANDOFF.md:6`（`main HEAD 4826a9d`）、`:43`、`:54`、`:59`（B-02 空壳返工中）、`:79`（PR #22 OPEN）；`docs/status/PARALLEL_BOARD.md:3,12,14,33-34,63,76`；`docs/audit/README.md:5,18,21` 同样陈旧。实际上 PR #22/#23/#24/#25/#51/#52 均已合入 `main @ 7045455`，B-01/02/05/06、S-01/02/07 已落地 |
| **S-06** 词典上游依赖 | ◐ **未变（合规保留）** | `dictionary/DictionaryRepository.kt:600` `CATALOG_URL = https://raw.githubusercontent.com/huangder/Lumi_Books/main/docs/dictionaries/catalog.json`；`dictionary/DictionaryModels.kt:136` 下载白名单仍限 `/huangder/Lumi_Books/releases/download/`；`assets/dictionaries/catalog.json:15,36,57,78,91` 指向上游 release。属账单 §1.3 明示合规保留；上游删档风险仍在，建议后续镜像 |
| **S-07** 字体注释/口径 | ✅ **已修** | `shufang/design/ShufangFonts.kt:3` 注释已改为「正文默认霞鹜文楷（已随 APK 打包至 res/font/lxgw_wenkai.ttf；远程字体仅作可选补充）」；`:8` KDoc、`:22` `bundledInApk: Boolean = true` 已对齐现实；`app/src/main/res/font/lxgw_wenkai.ttf`（13.87 MB）确实在包内 |
| **S-08** 死代码/遗留物 | ◐ **部分修** | ✅ `app/src/release/generated/baselineProfiles/baseline-prof.txt` 已无 `pendingEarlyDonorNotice`（`grep` 0 命中）。❌ 其余仍在：① `app/src/main/assets/html/licenses.html` 仍在（代码无引用，仅 `app/src/test/java/app/shufang/reader/ui/settings/BundledDocumentThemeTest.kt:12` 校验文件存在；`check-baseline.sh` 白名单仍列它）；③ `SettingsViewModel.kt:697-699` `lumi_chan` 拦截逻辑与 `:876-878` `unlockShufangEasterEgg` 仍无生产调用者（`DataStoreManager.kt:3130` 同）；④ `WelcomeActivity.kt:197` 仍传 `appThemeOptions = listOf("lumi","material3")`，`WelcomeScreen.kt:221-227` 只把它折算成 `hasThemeOptions` 控制新手引导 FEATURES 页出现，页面不再消费主题选项；⑤ `ui/settings/SponsorActivity.kt:79` 类名与 `sponsor_*` 字符串 key 仍在（界面文案已是「致谢与贡献者」，无泄漏） |
| **S-09** `check-baseline.sh` Kotlin 扫描 | ❌ **未修** | `.github/scripts/check-baseline.sh:172-222` 第 7 节 `TARGETS` 仍只有 gradle / manifest / privacy.html / terms.html / replacement prompt / `values*/strings.xml`（`:183-190`），白名单（`:177-182`）仍跳过 `assets/html/licenses.html`、`catalog.json` 等；Kotlin 仅 `:236-240` 查旧包名 `com.huangder.lumibooks`。本次本地实跑 `bash .github/scripts/check-baseline.sh` → 全部通过（2,293 个文本文件密钥扫描、23 XML、22 个资源文件品牌扫描） |

### 顺查：PR #53 尚未碰到的遗留

- **PR #53**（`feat(ui): M2 UI 收尾——MochiSheet 抽屉、MochiToast 与设置/听书面板精修`，head `dacec0d98`）当前 **OPEN 未合入**，最新 CI run **`50782639544`** 仍 **failure**（`static-checks` 的 `:app:lintRelease` 失败；分片 0/4、1/4 失败：`AdvancedSettingsSheetTest` 4 条、`ReaderExpandingSlidersTest` 4 条；Detekt 与 CodeQL success）。它新增 `AppToast.kt` 并声称清零全 App `Toast.makeText`，但其改动文件清单**不含**以下两处：
  1. **`app/src/main/java/app/shufang/reader/ui/reader/MarkdownEngineReader.kt:706-711`**：`copyMarkdownText()` 仍 `Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()`（`:710`）——硬编码简体中文、未走资源化（8 语言资源里没有 `"已复制"`），也未走 `AppToast/MochiToast`；PR #53 合并后会成为全 App 唯一「硬编码中文原生 Toast」。
  2. `app/src/main/java/app/shufang/reader/service/FloatingSubtitleOverlayController.kt:323`：`Toast.makeText(context, R.string.floating_subtitle_locked_toast, ...)`（已资源化，但同样是 PR #53 未收编的原生 Toast）。
- 另：PR #53 的文案资源化也没有覆盖 `ShufangBrowserHost.kt:59-67,105-107` 里「已存入书架 / 书库里已有这篇文章 / 剪藏失败 / 正在剪藏… / 存为离线文章」等硬编码简体中文（该文件不在 PR #53 变更清单）。

---

## 三、其他发版配置复核（已就绪项，均在本版 main 复核）

| 检查项 | 结果 | 证据 |
|---|---|---|
| `minSdk = 34` / `targetSdk = 37` | ✅ | `app/build.gradle.kts:59-60` |
| 仅 `arm64-v8a` 单包 | ✅ | `app/build.gradle.kts:74-75`；`release.yml:190-201` 强校验唯一 APK 且 `lib/*` ABI == `arm64-v8a` |
| R8 开启 | ✅ | `app/build.gradle.kts:96-99` `isMinifyEnabled = true` / `isShrinkResources = true` / `proguardFiles(...)` |
| `release.yml` 强依赖 `ci.yml` | ✅（结构） | `release.yml:55-61` `static-checks: uses: ./.github/workflows/ci.yml`，`build-release: needs: static-checks` |
| 仓库基线脚本 | ✅（本地实跑） | `bash .github/scripts/check-baseline.sh` → `基线检查全部通过。`（8 节全 OK） |
| `md-engine` 离线测试 | ✅（本地实跑） | `python3 tools/md-engine-tests/test_offline.py` → `=== 63/63 PASSED in 24.99s ===` |
| CodeQL | ✅ | run `50780094776`（head `7045455`）success；GitHub API 查 repo 开放 CodeQL 告警：见下方备注 |
| 最新 main CI 整体 | ❌ | run `50780094791` failure（仅 Detekt job：Maven Central 429 解析 `detekt-cli:1.23.8`） |
| B-04 版本/日志 | ⏳ | `versionCode=2` / `0.2.0-m1`，`CHANGELOG.md:8` 无 M2 章节 |

> 备注：本轮未再逐个翻查 CodeQL 开放告警列表（上轮已核 0 开放告警；PR #52/#23 期间 CodeQL run 均为 success）。如 Issue #28 需要「0 开放告警」的逐秒级截屏，可在 GitHub Security → Code scanning 页确认。

---

## 四、发版前剩余动作清单（按优先级）

1. **重跑 `main @ 7045455` 的 `CI · 静态检查门禁` 至全绿**（或给 `ci.yml:269-290` 的 Detekt 步骤补「执行阶段依赖下载 429/5xx 有限重试」，与 `static-checks` 步骤同思路）；确认 4 分片 + 静态检查 + Detekt 全绿后再触发 release。当前红灯纯粹是 Maven Central 429 瞬时故障。
2. **B-04 发版收口**（发版动作，非代码 Bug）：`app/build.gradle.kts:61-62` 升 `versionCode = 3` / `versionName = "0.3.0-m2"`；`CHANGELOG.md` 顶部新增 `## [0.3.0-m2] - 2026-12-21`；把 `docs/app-config.json:4-6` 的 `update` 块同步为 `0.3.0-m2` / `3` / `.../releases/tag/v0.3.0-m2`；确认 `release.yml` 产出的 Release 正文取到 M2 章节。
3. **同步滞后文档（S-05）**：`README.md`、`docs/status/HANDOFF.md`、`docs/status/PARALLEL_BOARD.md`、`docs/audit/README.md` 从 `4826a9d` / `PR #22 OPEN` / B-01、B-02 返工中，更新为 `main @ 7045455` 及本次复审状态。
4. **PR #53 处理**：其当前 OPEN 且 CI 红（lint + 2 个分片 8 条测试失败）；合入前顺手把 `MarkdownEngineReader.kt:710` 的 `"已复制"` 硬编码 Toast 一并收编（改资源字符串 + `MochiToast/AppToast`），并同步 `FloatingSubtitleOverlayController.kt:323`。
5. **非阻断建议项**（可 M2 后首轮）：S-03 三符号机械改名（含 `ShufangMorphTest.kt`）、S-04 把 `LocalShufangBrowserState` 提到 NavGraph 根、S-06 词典镜像/可配置、S-08 清理 `licenses.html`/旧彩蛋/Welcome 死参数/`SponsorActivity` 命名、S-09 扩充 `check-baseline.sh` 扫 Kotlin 用户可见字符串字面量；以及 B-02 遗留的业务错误/协程异常上报接线。
6. **真机手测（发版前）**：Markdown ZIP / SAF 文件夹 / 网页剪藏离线图片正常显示（B-01）；日志总开关开启后任意网络操作在「请求日志」出现条目（B-02）；设置→检查更新不再报网络错误（B-06）；R8 崩溃堆栈可用归档 `mapping.txt` 反混淆（B-05）。

---

## 五、本次复审方法与可复现证据

- 审阅副本：`/workspace/scratch/shufang-reaudit-b`（`git clone --depth 1 https://github.com/ook826092-cloud/shufang-reader.git`，HEAD `704545547f0b2560e856de43dd23727d3e543d6e`）；未对 `origin` 做任何写入。
- 实际执行并观察：
  - `bash .github/scripts/check-baseline.sh` → `基线检查全部通过。`（2,293 个文本文件密钥扫描 0 命中；23 XML；22 个资源文件品牌扫描 0 命中）；
  - `python3 tools/md-engine-tests/test_offline.py` → `=== 63/63 PASSED in 24.99s ===`（副本内 `tools/md-engine-tests/report.json` 被测试脚本重写，已 `git checkout --` 还原）；
  - GitHub API：`/commits/7045455/check-runs` → 8 条（4 分片 success、static-checks success、Detekt failure、CodeQL ×2 success）；`/actions/runs/50780094791/jobs` 与 `gh run view 50780094791 --log` → 分片汇总 896/786/898/902、失败 0；Detekt 日志 429 原文；
  - `curl https://raw.githubusercontent.com/ook826092-cloud/shufang-reader/main/docs/app-config.json` → HTTP 200 456 bytes，内容与仓库 `docs/app-config.json:1-15` 一致；
  - GitHub API `/pulls?state=all`、`/pulls/53/files`、`/commits/dacec0d98/check-runs` → PR #22–#25/#51/#52 已合并，PR #53 OPEN 且 run `50782639544` 失败（失败用例清单见上）。
