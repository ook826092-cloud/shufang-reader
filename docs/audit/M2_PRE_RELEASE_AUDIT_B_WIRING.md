# 随身书房 · M2 发版前独立双审 B：接线与残留核验报告

- **审计角色**：发版前独立工程与接线审稿官 B（只读审计；未改 `origin` 代码、未提 PR、未触发 Release）
- **审计对象**：`ook826092-cloud/shufang-reader` · `origin/main` @ **`ef5a2de74fba981a5ab915a1967981dcf97f126d`**（2026-12-21 06:18 UTC，`chore(deps): upgrade Kotlin to 2.4.21 and align dependencies (#20)`）
- **审阅副本**：`/workspace/scratch/shufang-audit-b`（fresh `git clone --depth 1`，本地跑过 `.github/scripts/check-baseline.sh` 与 `tools/md-engine-tests/test_offline.py`，只影响该临时副本）
- **审计时间**：2026-12-21 PM (Asia/Shanghai)
- **明确结论**：**BLOCK（不可发 M2）** —— 存在 **6 项阻断级** 问题，其中 3 项是代码/测试实锤的功能性缺口，3 项是发版门禁与产物必有项缺失。详见下方「阻断级清单」，修完并复跑 CI 后才可发版。

---

## 0. 总览（三张清单）

| 级别 | 数量 | 摘要 |
|---|---:|---|
| **阻断级（发版前必修）** | **6** | B-01 md-engine 快照图片被 `/assets/` 路径处理器截胡（ZIP / SAF 图片四模式之 2、3 与剪藏离线图真机 404）<br>B-02 日志中心「请求日志」通道空壳：`NetworkLogInterceptor` 未挂到任何 OkHttpClient<br>B-03 `origin/main` 单元测试红（2 failed），`release.yml` 强依赖的 `ci.yml` 门禁必挂<br>B-04 发版元数据未准备：`versionCode=2` / `versionName=0.2.0-m1`、`CHANGELOG.md` 无 M2 章节<br>B-05 R8 `mapping.txt` 未归档 / `SourceFile,LineNumberTable` 属性被注释<br>B-06 `docs/app-config.json` 404：设置「检查更新」永远报网络错误、远程字体配置失效 |
| **建议顺手修** | 9 | FB2 远端书库未登记；WebDAV 默认目录 `LumiBooks` 与 UI 文案「默认为 随身书房」不一致；3 个暂缓符号实际影响面与账单文档不符；`LocalShufangBrowserState` 只在 Host 内部提供导致多绕一圈；README/HANDOFF 状态严重滞后；词典运行期依赖上游仓库；字体注释与打包现实不一致；若干死代码/死文件；baseline 品牌扫描不覆盖 Kotlin 字面量 |
| **已通过** | 10 组 | md-engine JS 层（实跑 62/62）、md-engine 宿主接线（除 B-01）、FB2 本地解析、og-cards + MIGRATION_34_35、web-clipper、MochiBrowserSheet + ACTION_VIEW 零漏网、LogCenter 的初始化/脱敏/开关/1 击入口（除 B-02）、AboutLibraries 15.3.0（4 词典 + 11 外部署名）、品牌/旧功能地毯扫结论、发版配置中已就绪项（minSdk 34 / arm64-v8a 单包 / 16 KB 页对齐 / release 门禁结构） |

---

## 一、阻断级清单（发版前必修）

### B-01　md-engine 快照图片被 `/assets/` 通用处理器截胡（真机图片四模式之 2/3 + 剪藏离线图 404）

- **证据（源码）**
  - `app/src/main/java/app/shufang/reader/ui/reader/MarkdownEngineReader.kt:389-394`
    ```kotlin
    val assetLoader = WebViewAssetLoader.Builder()
        .setDomain(BookRenderSession.ASSET_DOMAIN)
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))       // 391：先注册
        .addPathHandler("/assets/md_engine/assets/", SnapshotAssetsPathHandler(assetsDirectory)) // 392：被 391 的更长前缀遮蔽
        .addPathHandler("/md-document/", MarkdownDocumentPathHandler(documentFile))
        .build()
    ```
  - `MarkdownEngineReader.kt:284` 相对图片的基底 URL 是 `$ENGINE_ORIGIN/assets/md_engine/assets/`；JS 侧 `app/src/main/assets/md_engine/md-engine.js:1084-1093` 把所有相对路径图片（ZIP 包、SAF Vault、剪藏 `assets/…`）改为 `https://appassets.androidplatform.net/assets/md_engine/assets/<rel>`。
  - `androidx.webkit.WebViewAssetLoader`（检查了本地缓存的 `webkit-1.16.0.aar` 字节码，且与当前官方 `PathHandler` 文档一致）：
    - `shouldInterceptRequest()` 按注册顺序遍历 `PathMatcher`，**返回第一个非 null 的 `WebResourceResponse`**；
    - `AssetsPathHandler.handle()` 在 APK 内找不到文件时 **不返回 `null`**，而是捕获 `IOException` 后返回 `new WebResourceResponse(null, null, null)`（= 空 body 404），直接把后续 matcher 短路。官方注释明言「if the requested file cannot be found a `WebResourceResponse` with a null `InputStream` will be returned **instead of null**. This saves the time of falling back to network…」
  - 因此请求 `/assets/md_engine/assets/foo.png` 时：先命中 `/assets/` → 去 APK 找 `assets/md_engine/assets/foo.png`（不存在；`app/src/main/assets/md_engine/` 下只有 `reader.html / index.html / md-boot.js / md-engine.js / md-engine.css / vendor/…`，没有 `assets/` 目录）→ 返回 404 响应 → `MarkdownEngineReader.kt:455-457` 直接返回该响应，`SnapshotAssetsPathHandler`（`:160-187`）**永远不会执行**。
- **影响**
  - 图片四模式里 **模式 2（Markdown ZIP 包相对图片）** 与 **模式 3（SAF Vault 文件夹相对图片）** 真机不显示（markdown 源文件本身因走 `/md-document/` 正常加载）；
  - **网页剪藏**保存的离线图片（写入快照 `assets/…`、markdown 用相对路径引用）同样全部裂图；
  - 本地 / 用户导入静态 SVG 的 `data-sf-svg-level="local-static"` 三级放行流程也依赖同一 `SnapshotAssetsPathHandler`，本地 SVG 也会失败。
- **为什么现有测试没抓到**
  - `tools/md-engine-tests/test_offline.py:69-101` 用 Playwright `route` 直接把 `/assets/md_engine/assets/` 映射到 fixture，绕开了 Android `WebViewAssetLoader` 的多 matcher 顺序；我本地实跑仍是 **62/62 PASS**（包括「相对路径图片经 assetBase 走本地安全域并加载成功」），但那是模拟路由，不是真机 assetLoader 行为；
  - `MarkdownEnginePolicyTest.kt` 只测纯函数策略，未覆盖 `WebViewAssetLoader.Builder` 注册顺序。
- **修法**
  1. 将更具体的 `/assets/md_engine/assets/` 注册在 `/assets/` **之前**（或不再注册通用 `/assets/`，改为只注册 `/assets/md_engine/` 与 `/assets/md_engine/assets/` 两个前缀，最小化暴露面）；
  2. 加一条回归测试（JVM/Robolectric 校验注册顺序，或真机/仪器测试验证 ZIP/SAF 快照图片 `naturalWidth>0`）；
  3. 顺便核对 `SnapshotAssetsPathHandler` 对 `<快照>/assets/assets/…`（剪藏 markdown 中 `assets/…` 相对路径）的路径拼接是否与 `MarkdownSnapshotStore` 落盘布局一致（目前是 `File(rootDir, "assets/xxx")`，与 `MarkdownSnapshotStore.kt:78-90` 的 `stage/assets/$relative` 对得上）。

---

### B-02　日志中心「请求日志」通道空壳：`NetworkLogInterceptor` 未挂到任何 OkHttpClient

- **证据**
  - `LogCenter.kt:265-287` 在 `ShufangLogCenter.build()` 里创建了 `NetworkLogInterceptor` 并塞进 `LogCenterController(networkInterceptor = interceptor)`（`:287`），但 `LogCenter.kt:231` 的 KDoc 只是示例：`val client = OkHttpClient.Builder().addInterceptor(logCenter.networkInterceptor).build()`。
  - 全仓检索 `networkInterceptor` / `ShufangLogCenter.peek` / `addInterceptor(.*networkInterceptor`：除 diagnostics 包自身与单测外 **零引用**；真实 OkHttp 客户端创建点均未接入：`data/remote/RemoteHttp.kt:227,246`、`data/sync/WebdavClient.kt:45`、`translation/TranslationHttpClient.kt:59`、`dictionary/DictionaryRepository.kt:46-48`、`shufang/feature/webbookmark/OpenGraphFetcher.kt`、`shufang/feature/webclipper/WebClipperService.kt:200-210`、`tts/ExternalTtsHttpClient.kt`、`data/github/GitHubContributorsClient.kt`、`ui/home/remote/RemoteLibrarySupport.kt`、`ui/reader/MarkdownEngineReader.kt:214-221`。
  - 写 REQUEST 通道的唯一生产代码是 `NetworkLogInterceptor.kt:395-397`（`engine.append(LogChannel.REQUEST, …)`）；写 ERROR 通道的唯一生产代码是 `CrashAndErrorLogger.kt:421`（未捕获异常链）。
  - `EBookReaderApp.kt:87-89` 只做 `installDiagnosticExceptionHandler()` 后 `ShufangLogCenter.getOrInit(...)`；`CrashAndErrorLogger` 的 `coroutineExceptionHandler()` / `recordError()` / `recordBreadcrumb()` 在 diagnostics 包外也 **零调用**（全仓 grep 只有定义和单测）。即实际只有全局未捕获崩溃会落 ERROR，请求日志长期为空。
- **影响**
  - 用户打开「日志中心」→「请求日志」永远空白（除非测试）——双日志诊断中心一半是空壳，违反「零空壳、真通电」；「应用报错」也只有未捕获崩溃，没有业务上报/协程异常。
  - 单测 `LogRetentionAndExportTest` 直接 `NetworkLogInterceptor(...)` 构造测试所以全过，CI 无法发现。
- **修法**
  - 把 `ShufangLogCenter.getOrInit(...).networkInterceptor` 统一挂到各 OkHttpClient.Builder（建议抽公共 client 工厂或在各 `OkHttpClient.Builder()` 处加一行）；给几个主要 scope 加 `errorLogger.coroutineExceptionHandler("tag")`，关键失败路径调用 `recordError`/`recordBreadcrumb`（注意总开关关闭时为 no-op，零写入）。

---

### B-03　`origin/main` @ `ef5a2de` 的 CI 单元测试失败 → `release.yml` 强门禁无法通过

- **证据（GitHub Actions 实测）**
  - Run **`50741814208`**（`CI · 静态检查门禁`，event=`push`，head=`ef5a2de74fba981a5ab915a1967981dcf97f126d`，2026-12-21T06:18:11Z）：
    - `静态检查与合规基线` → **success**
    - `JVM 单元测试` → **failure**
    - 日志：`3463 tests completed, 2 failed, 9 skipped`；`> Task :app:testDebugUnitTest FAILED`（`BUILD FAILED in 11m 20s`）。
  - 失败用例：
    1. `ContinuousScrollReaderTest > revisionKeepsVisibleTextWhileReplacementDecodeIsBlocked FAILED` —— `androidx.compose.ui.test.ComposeTimeoutException at ContinuousScrollReaderTest.kt:545`（源码 `app/src/test/java/app/shufang/reader/ui/reader/ContinuousScrollReaderTest.kt:528-557`，`:545` 为 `compose.waitUntil(15_000)`）
    2. `ContinuousScrollReaderTest > continuousTextUsesThePagedReadersLineSpacingMetrics FAILED` —— `java.util.NoSuchElementException at ContinuousScrollReaderTest.kt:1600`（CI 日志行号；本地 `ef5a2de` 文件共 1596 行，用例源码在 `:190-204`）
  - CodeQL 两项（javascript-typescript / java-kotlin）均 success。
  - 其他佐证：同时间多个 PR run 也 failure（如 `50742656851` on `2bc648f`，workflow 见 `gh run list`）；main 上并没有后续修复提交（`git ls-remote` HEAD 仍为 `ef5a2de`）。
- **为何阻断发版**
  - `.github/workflows/release.yml:41-47`：`static-checks` job `uses: ./.github/workflows/ci.yml`，`build-release` `needs: static-checks`；`ci.yml` 内包含 `unit-tests` job（`ci.yml:140-188`，跑 `:app:testDebugUnitTest`）。reusable workflow 任一 job 失败即 `static-checks` 失败，`build-release` 不会开始。**当前 main 直接打 tag 或手动触发 release 必然卡在门禁。**
- **修法**
  - 优先修复/稳定这两条 `ContinuousScrollReaderTest`（PR #17 曾修过它的时序抖动；PR #20 升级 Compose 1.13.1 / Coroutines 1.11 / Kotlin 2.4.21 后重新失败，看起来是异步/时钟时序问题），在 main 上复跑 CI 双绿后再发版；若确认是测试脆弱，需要改测试的同步方式而非跳过/删断言。

---

### B-04　发版元数据未准备 M2：`versionCode` / `versionName` 仍为 `0.2.0-m1`，`CHANGELOG.md` 无 M2 章节

- **证据**
  - `app/build.gradle.kts:59-60`：`versionCode = 2`、`versionName = "0.2.0-m1"`（仍是 M1 版本；`release.yml:205-215` 留空 tag 时会自动取 versionName 生成 `v0.2.0-m1`）。
  - `CHANGELOG.md:8` 顶部首个版本章节是 `## [0.2.0-m1] - 2026-12-20`，第二是 `:32` 的 `## [0.1.0-m0] - 2026-12-20`；**不存在 M2/0.2.1/0.3.0 章节**。
  - `release.yml:231-243`：若发布 tag 找不到匹配章节，会 **回退到 `sections[0]`（即 0.2.0-m1 的更新日志）** 作为 Release 正文；若不先准备，M2 的 Release 说明会张冠李戴。
- **修法**
  - 发版前：升 `versionCode`（>2）与 `versionName`（按拍板版本号）、在 `CHANGELOG.md` 顶部补 `## [新版本号] - 2026-12-21` M2 章节（与 tag 一致），并再同步更新 `README.md`/`docs/status/**`。

---

### B-05　R8 `mapping.txt` 未归档，且堆栈反混淆属性未保留

- **证据**
  - `app/build.gradle.kts:94-98`：release `isMinifyEnabled = true`、`isShrinkResources = true`、`proguardFiles(..., "proguard-rules.pro")` → 会生成 `mapping.txt`，但：
  - `app/proguard-rules.pro:17`：`#-keepattributes SourceFile,LineNumberTable` **被注释**；`:21` `#-renameSourcefileattribute SourceFile` 也被注释；`:66` `-dontoptimize` 仍保留混淆/压缩改名。
  - `.github/workflows/release.yml:187-195`（上传 artifact 仅 `dist/*.apk` + `dist/SHA256SUMS.txt`）与 `:262`（Release assets 仅 `dist/*.apk dist/SHA256SUMS.txt`）均 **不含 mapping.txt**；全 workflows `grep -n mapping` 零结果。
- **影响**
  - 与 `docs/status/HANDOFF.md` / `产品质量死线`「R8 留 `mapping.txt` 配合日志排错」不符；日志中心收集的 release 崩溃堆栈将无法反混淆（类名被 R8 重命名），且行号缺失。
- **修法**
  - `release.yml` 在 `assembleRelease` 之后定位 `app/build/**/outputs/mapping/release/mapping.txt` 一并上传 artifact（可选用与版本号对应的名称，敏感度低但避免放进公开 Release assets，或仅内部 artifact 保留）；`proguard-rules.pro` 打开 `-keepattributes SourceFile,LineNumberTable` 并按需 `-renamesourcefileattribute SourceFile`。

---

### B-06　`docs/app-config.json` 不存在（404）→ 设置「检查更新」是坏入口，远程字体配置亦失效

- **证据**
  - `app/src/main/java/app/shufang/reader/util/UpdateChecker.kt:27`：`CONFIG_URL = "https://raw.githubusercontent.com/ook826092-cloud/shufang-reader/main/docs/app-config.json"`（缓存击穿拼参数 `:119`）；仓库 `docs/` 下没有 `app-config.json`，实测 `curl` 该 raw URL 返回 **404**（`gh api …/contents/docs` 列表亦无此文件）。
  - 用户可见入口存在：`SettingsDetailScreens.kt:2224-2234`（按钮 clickable 在 `:2232`）的「检查更新」`{ viewModel.checkUpdate(isAutoCheck = false) }`；
  - `SettingsViewModel.kt:1322-1331`：`UpdateChecker.fetchUpdateConfig()` 返回 null → `isNetworkError = true` + `Toast(R.string.network_error)` 后直接 `return`；因此手动检查更新永远报网络错误，永远到不了 `update_already_latest`（`:1379`）。
  - 启动自动检查 `MainActivity.kt:1294-1367`：config 为 null 时静默 return（不会弹窗、不会崩，这点符合「不自动弹更新提示」）；但 `FontDownloadManager.kt:38-42` 的 `UpdateChecker.fetchUpdateConfig()?.remoteFonts` 也恒为 null → 远程配置驱动字体（`AppTokens.kt:97` 注明的仿宋等按需下载字体）永远下载不到；`RemoteLibraryViewModel.kt:324-325` 的 `blockedOpdsUrls` 也恒空。
- **影响**：一个真实可见的设置入口成为「必报网络错误」的死入口，且字体下载链路名存实亡。
- **修法**
  - 若 M2 保留在线更新/策略/远程字体：补 `docs/app-config.json`（`update` 块指向本仓库 release `shufang-reader-release.apk`、`terms_version`/`privacy_version` 与 `BundledPolicy` 对齐；如需远程字体则补 `fonts`）；
  - 若不保留：移除/改写「检查更新」入口与 `FontDownloadManager` 依赖，避免用户看到错误 Toast。
  - 补充说明：`update_already_latest`（`res/values/strings.xml:260` 及 `values-zh-rCN/rHK/rMO/rTW/strings.xml`，共 5 份资源）只在手动检查且无更新时触发（`SettingsViewModel.kt:1378-1380`），**启动自动检查不会弹它**，符合「删更新提示」的原意（该点通过）。

---

## 二、建议顺手修（非阻断，建议发版前/发版后首轮处理）

| 编号 | 事项 | 证据（文件:行号） | 说明 / 建议 |
|---|---|---|---|
| S-01 | **FB2 在远端书库（OPDS / WebDAV 云端）仍被当作不支持格式** | `app/src/main/java/app/shufang/reader/data/remote/RemoteBookFiles.kt:9`（`SUPPORTED_EXTENSIONS` 无 `fb2`）、`:11-25`（`MIME_EXTENSIONS` 无 `application/x-fictionbook+xml`）、`:27-38`（FB2 被放进 `UNSUPPORTED_MIME_LABELS`）；`OpdsFeedParser.kt:123-132`、`WebdavLibraryClient.kt:63`、`RemoteDownloadManager.kt:238` 均走这些过滤器；而 `mimeTypeForExtension` 已写 `"fb2"` 映射（`:74`） | 本地导入/文件选择器/同步备份路径 FB2 已通（见「已通过」）；但远端书库会把 `.fb2` 显示为不支持或直接跳过。建议加进 `SUPPORTED_EXTENSIONS` 与 `MIME_EXTENSIONS`、从 `UNSUPPORTED_MIME_LABELS` 移除，并同步 `RemoteBookFilesTest.kt:73-80` |
| S-02 | **WebDAV 默认同步目录仍是 `LumiBooks`，与 8 语言提示「默认为 随身书房 / Shufang」不一致** | 默认值：`WebdavConfig.kt:12,36`、`DataStoreManager.kt:1492`、`WebdavSettingsScreen.kt:218`；UI 提示：`res/values/strings.xml:915`、`values-zh-rCN/strings.xml:725`、`values-en/strings.xml:873`、`values-ja/strings.xml:645`、`values-ko/strings.xml:645`、`values-zh-rHK|rMO|rTW/strings.xml:645` | 用户新建 WebDAV 同步时会看到「默认为 随身书房」但实际在远端创建的是 `LumiBooks` 文件夹（用户可见的上游品牌残留 + 文案矛盾）。兼容建议：默认新配置改 `随身书房`（或 `Shufang`），读取旧配置时回退识别 `LumiBooks`；至少修正文案/首次提示 |
| S-03 | **3 个 PR #17 暂缓符号实际影响面远大于账单文档描述，且账单陈述失实** | `docs/全仓品牌与小尾巴清扫账单.md:72`（称只被 `BookshelfSearchOverlay.kt`、`WelcomeActivity.kt`、`ThemeSettingsSheet.kt` 引用）；实际 `LumiMorphText` 被 **16 个生产文件 + 1 个测试**引用（含 `SettingsScreen/SettingsDetailScreens/ReaderScreen/BookshelfScreen/HomeScreen/InsightsDesign/WebdavSettingsScreen/BookNotesScreen/…`），`usesFlatLumiChrome` 被 **8 个生产文件**引用，`lumiRowClickable` 被 **8 个生产文件**引用；`WelcomeActivity.kt` 并未引用其中任何一个 | 三者均为 `internal` 标识符（非用户可见、无功能影响），但汇率文档误导后续接手者；建议把账单文档该条更正，并在单一机械替换 commit 里完成改名（同时注意 `ShufangMorphTest.kt:31` 测试） |
| S-04 | **`LocalShufangBrowserState` 只在 `ShufangBrowserHost` 内部提供，`WebBookmarksScreen` 永远读到 null** | `shufang/ui/components/ShufangBrowserHost.kt:71`（`CompositionLocalProvider` 包在 Host 自己的 Box 里）；`shufang/feature/webbookmark/WebBookmarksScreen.kt:76`（`LocalShufangBrowserState.current`）与 `:98`（null 时回退 `AppBrowser.open`） | 目前不崩：回退 `AppBrowser.open` → MainActivity `ACTION_OPEN_IN_APP_BROWSER`（`MainActivity.kt:299,1157-1158`）→ `requestedBrowserUrl` → `NavGraph.kt:486-491` `appBrowserState.open(url)` 仍会打开同一个 `MochiBrowserSheet`，只是多一次 Activity 往返；建议把 Provider 提到 `NavGraph` 根部/把 `appBrowserState` 传下去 |
| S-05 | **README / HANDOFF / PARALLEL_BOARD 状态严重滞后** | `README.md:9,35,41-46,53,85,107,109,150`（仍写 PR #11/#12 OPEN、`main` 仍 `minSdk 26`、md-engine/og-cards/web-clipper/MochiBrowserSheet「已入库但尚未通电」）；`docs/status/HANDOFF.md:40-53`、`docs/status/PARALLEL_BOARD.md` 同类滞后 | 实际 main 已合入 PR #11–#20（含 4 Tab、md-engine、FB2、og-cards、web-clipper、MochiBrowserSheet、LogCenter、AboutLibraries、Kotlin 2.4.21）；发版前应同步更新，否则用户/协作者看到「尚未通电」的假状态 |
| S-06 | **词典运行期仍依赖上游 `huangder/Lumi_Books` 仓库** | `DictionaryRepository.kt:596` `CATALOG_URL = https://raw.githubusercontent.com/huangder/Lumi_Books/main/docs/dictionaries/catalog.json`（`:173-192` 用户刷新词库时拉取并校验）；`DictionaryModels.kt:133-138` 仅允许 `huangder/Lumi_Books/releases/download/`；`assets/dictionaries/catalog.json:15,36,57,78,91` 下载地址均为上游 release | 属账单文档 §1.3 明示的「字典分发合规保留」；非界面文字残留。但若上游仓库删档/私有化，4 本词典下载与刷新即失效；建议后续镜像到本仓库 release 或把 URL 改为可配置并保留校验白名单兼容 |
| S-07 | **字体配置注释与现实不符** | `shufang/design/ShufangFonts.kt:3,8,22` 写「霞鹜文楷按需下载，不随 APK 打包 `bundledInApk=false`」；实际 `app/src/main/res/font/lxgw_wenkai.ttf`（13.8 MB）随包，且大量代码用 `R.font.lxgw_wenkai`（如 `EpubReaderFontResolver.kt:83`、`AppTokens.kt:101`、`ExcerptRenderer.kt:91`） | 不影响运行（随包更稳），但注释/文档是错的；同时说明 `docs` 里「不随 APK 打包」口径需统一（另 `res/font/source_serif4_regular/italic.ttf` 也在包内）。给 `ShufangFonts` 改注释或改成真实配置 |
| S-08 | **若干死代码/遗留物（非用户可见）** | ① `assets/html/licenses.html` 已无代码入口（`DetailActivity.kt:235` 已切到 `OssLicensesDetail`；grep 无 `licenses.html` 引用），文件内还保留 Lumi 旧许可页；② `app/src/release/generated/baselineProfiles/baseline-prof.txt:21569,21579,21645` 仍含 `pendingEarlyDonorNotice` 符号；③ 旧彩蛋不可达：`SettingsViewModel.kt:697-699`（`lumi_chan` 拦截 Toast）、`:876` `unlockShufangEasterEgg` 无调用者、`BookReview.kt:82`/`BookReviewActivity.kt:241,351` 的 `lumi_chan` 分支归一后不可达；④ `WelcomeActivity.kt:198-199` 仍往 `appThemeOptions` 塞 `liquid_glass`/`lumi`，但 `WelcomeScreen` 已不再消费主题选项（只有 `hasThemeOptions` 控制 FEATURES 页出现）；⑤ `SponsorActivity` 类名/路由与 `sponsor_*` 字符串 key 带旧命名（用户界面已改为「致谢与贡献者」，无泄漏） | 均不影响用户；建议 M2 收尾或 M3 清理，避免误以为还有旧功能 |
| S-09 | **`check-baseline.sh` 的品牌扫描不覆盖 Kotlin 字符串字面量与默认值** | `.github/scripts/check-baseline.sh:172-222`：TARGETS 只含 gradle/manifest/部分 html/raw/strings.xml，白名单又把 `dictionaries/catalog.json`、`assets/html/*` 排除；Kotlin 代码只查旧包名（`:229-235`） | B-02/S-02/S-06 类型的问题都扫描不到；建议把 Kotlin 源码里的用户可见字符串字面量（或至少 `WebdavConfig` 默认值等）纳入扫描/测试 |

---

## 三、已通过清单（逐项带证据）

### 1) md-engine JS 引擎层与语法能力（已通过，前述 B-01 是原生侧静态资源问题，不在此列）
- **实测**：在本审计副本上运行 `python3 tools/md-engine-tests/test_offline.py` → **62/62 PASSED in 23.89s**（Chromium 断网环境、390×844、`https://appassets.androidplatform.net/assets/md_engine/` 虚拟源；脚本 `tools/md-engine-tests/test_offline.py:1-20` 说明虚拟源与路由）。覆盖：24 节语法、4 处审图修复、折叠 Callout、任务交互、脚注预览、SVG 三级放行、图片四模式（JS 层）、零外网请求（外链关闭时）、零横向溢出、OLED。
- **24 节语法落点（`app/src/main/assets/md_engine/md-engine.js`）**：
  - YAML frontmatter 剥离 `:250-255`；`==高亮==`→`<mark class="sf-mark">` `:337-348`；下标 `~` `:350-359`；上标 `^` `:360-369`；脚注引用 `:371-381`、脚注定义+惰性续行 `:500-533`；Obsidian Callout（`[!type]` + `+/-` 折叠标记）`:476-499`；链接引用定义 `:534-550`；有序列表显式重启 `:551-564`；定义列表 `<dl>` `:565-579`；任务清单归一（兼容 `- []` / `- [x]` / `- [X]`）`:582-597`；Callout 类型/别名/图标 `:64-88`，`IMPORTANT`（`--sf-c-important:#6E3FD1` / OLED `#BF5AF2`）与 `CAUTION`（`#C7221A` / OLED `#FF453A`）独立色 `md-engine.css:89-90,166-167,475-476`；`<details><summary>` 轻卡片 `md-engine.css:359-404`（`PURIFY_CONFIG.FORBID_TAGS` 未含 details/summary，`md-engine.js:128-141`）；行内公式尾句读 `.sf-math-tail` `md-engine.js:1251` + `md-engine.css:666`。
- **交互复选框**：
  - JS 将 marked 复选框替换成 `button.sf-task[role=checkbox][aria-checked]`（`md-engine.js:1322-1355`），点击 `toggleTask()` 改状态并 `bridgeEmit('onTaskToggle', {id, checked, text, key})`（`:2025-2036`），`open()` 读取 `options.taskStates`（`:2628`）；
  - 原生桥 shim `MarkdownEngineReader.kt:292-303`（`onTaskToggle` → `MarkdownNativeBridge.emit`）→ `:414-420` 读取 `id/checked` 并写 `MarkdownTaskStateStore.save`（`MarkdownEnginePrefs.kt:7-31` 持久化到 SharedPreferences `shufang_md_engine_tasks`）；`openPayload` 把 taskStates 带回给 JS（`MarkdownEngineReader.kt:351-362`）。测试通过（`test_offline.py:235-255`「§7 任务复选框为可点击 button（7 项，4 项已勾选）」「§7 点击任务复选框可交互并回调持久化」）。
- **SVG 三级放行**：
  - 本地/用户导入静态 SVG：`SnapshotAssetsPathHandler` 校验 `MarkdownEnginePolicy.isDynamicSvg(text)`（`MarkdownEngineReader.kt:170-174`；策略 `MarkdownEnginePolicy.kt:18-35`，`MAX_SVG_BYTES=2MB` `:17`）；JS 侧对本地 SVG 加 `data-sf-svg-level="local-static"`（`md-engine.js:1088-1093`）；
  - 外链静态 SVG：原生 `MarkdownExternalSvgFetcher`（`MarkdownEngineReader.kt:206-267`，共享 `SsrfGuard`、无重定向、≤2MB、强制 https、动态 SVG 直接拒绝）经桥回传 `receiveExternalSvg`（`:423-444` / `md-engine.js:993-1021`）→ JS `sanitizeExternalSvg`（`:952-971`，DOMPurify SVG profile）后以 `data:image/svg+xml` 放行 `:1015-1021`；
  - 外链动态 SVG：JS 与原生两侧 `isDynamicSvg` 均拒绝并显示「外链动态 SVG 已拦截」占位（`md-engine.js:944-950,1006-1011`）。
  - 测试覆盖：`test_offline.py:468-520`（本地静态放行、本地动态拦截、外链静态净化放行、外链动态禁止）。
- **图片四模式（引擎/策略侧）**：
  1. 单文件 `data:image/...;base64`：`md-engine.js:1036-1050`；
  2. Markdown ZIP 包：识别/主入口选择 `MarkdownZipPackage.kt:17-88`（根/最浅 `index.md` 优先、单 `.md` 自动选、多个需选择器）、解包与相对图片抽取 `MarkdownSnapshotStore.kt:101-176`；导入链路 `BookImportPipeline.kt:99-125`、zip 选择 UI `NavGraph.kt:603-645,725-745`、主入口参数透传 `HomeViewModel.kt:1667-1698`；变更检测 `MarkdownSnapshotStore.kt:169-198`、`MarkdownUpdateManager.kt:62-121`、`ReaderViewModel.kt:4421-4436`、`ReaderScreen.kt:6600-6623`；
  3. SAF Vault 目录：授权目录遍历 `HomeViewModel.authorizeBookDirectory`（`NavGraph.kt:757-790`、`HomeViewModel.kt:1090,1387`），快照 `resolveAsset` 按 `parentUri` 逐级查 `DocumentsContract` 子文档（`MarkdownSnapshotStore.kt:273-295`）；
  4. 外链 `https://` 图片默认关闭：JS 占位卡带「显示外链图片」按钮（`md-engine.js:1051-1058`）→ 桥 `onRequestExternalImages`（`:2045-2048`）→ 原生持久化开关 `MarkdownEnginePrefs`（`MarkdownEnginePrefs.kt:39-47`）→ `shouldInterceptRequest` 仅放行 `https + isSafeExternalImageUrl + SsrfGuard.validate`（`MarkdownEngineReader.kt:459-466`），并带 `referrerpolicy=no-referrer`。
  - **注**：模式 2/3/剪藏图片的原生资产服务被 **B-01** 卡住（引擎侧逻辑正确），修 B-01 后即可。
- **审图 2 处微抛光（PR #17）**：
  - 含链接/行内公式的中文段落左对齐：`md-engine.css:311-315`（`p:has(a) / p:has(.sf-math-inline) / p:has(.katex) { text-align: left; text-justify: auto; }`）；
  - 顶部 H2 提示胶囊 100% 实底：`md-engine.css:64`（浅色 `--sf-hint-bg:#FFFFFF`）、`:143`（OLED `#000000`）、`:854-864`（`.sf-tophint` 用 `var(--sf-hint-bg)`，无 background-blur）；实测断言通过（`test_offline.py:403-415`，我本次运行输出 `bg: rgb(255,255,255), backdrop: none`）。
- **生产宿主接线（除 B-01 路径顺序）**：`ReaderScreen.kt:1522`（`isMarkdownNative`）、`:1894-1909`（`mdEngineController` / `mdEngineFallback` / `mdExternalImages` / `mdEngineActive` / 初始恢复进度）、`:3592-3622`（`MarkdownEngineReader(...)` 主分支，失败自动回退 `MarkdownNativeReader`，`:3623+`）、`:4727-4732`（目录跳转 `goToAnchor`）、`:4783-4788`（书签 `goToRatio`）、`:5035-5040`（搜索命中定位）、`:6591-6599`（外链弹窗 + `openExternalBookLink`）；引擎文件 `reader.html` 存在且是精简生产壳（`app/src/main/assets/md_engine/reader.html:1-25`，仅 `#sf-flow` + 6 个 defer 本地脚本，无 `md-boot.js`）。

### 2) FB2 解析（本地链路已通过；远端书库见 S-01）
- 格式注册：`domain/model/Book.kt:58-79`（`BookFormat.FB2`、`fromExtension("fb2")`、`supportsEpubFeatures` 含 FB2 `:62`）；`data/local/entity/BookEntity.kt:44,59`（Room 字符串枚举 `"FB2"`）；导入扩展名集合自动含 `fb2`（`Book.kt:73-78`）。
- 解析器与转换：`util/parser/Fb2Parser.kt:21-99`（`Fb2EpubCache.acquire`：SHA-256 + 64MB 上限 + 缓存 `fb2_epubs/<hash>-v1.epub` + 只保留 4 本）；`util/parser/Fb2Converter.kt:39-185`（安全 XML 工厂：禁 DOCTYPE/ENTITY、禁外部实体/XInclude、secure processing；元数据 title/author/lang/cover；`<body>` 主/附 body 含 `<section>`、`<title>`、`<epigraph>`、`<poem>/<stanza>`、`<table>`（:296 起）、`<a>` 链接（:360 起）、`<notes>`（:132）、`<binary>` 内嵌图片（:103 起，扩展名/大小过滤 + `:384` 动态 SVG 拒绝））；`Fb2EpubWriter`（`:501-578`）生成最小 EPUB3（`OEBPS/content.opf` 等）。
- 接线：`BookParserFactory.kt:24`（`BookFormat.FB2 -> Fb2Parser(context)`）；`EmbeddedBookMetadata.kt:55-58`；书库导出笔记 `BookNotesExportBuilder.kt:122`；文件选择器 MIME `EbookContentPickerContract.kt:47`（`application/x-fictionbook+xml`）；WebDAV 同步命名 `WebdavSyncManager.kt:1805`（`.fb2`）；授权存储 MIME `AuthorizedStorageManager.kt:294`；`AuthorizedStorageManager.kt:287-294`。
- 测试：`app/src/test/java/app/shufang/reader/util/parser/Fb2ConverterTest.kt:59-165`（7 个用例：元数据/正文/TOC/图片、转义/昵称、坏 XML、非 fictionbook 根、DOCTYPE/ENTITY 拒绝、EPUB 结构与导航/图片、动态 SVG binary 不导入）。

### 3) og-cards（网页收藏）+ `MIGRATION_34_35`
- Room：`AppDatabase.kt:61-64,80`（entities 含 `WebBookmarkEntity`，`version = 35`，`webBookmarkDao()`）；`data/local/database/DatabaseMigrations.kt:9-26` `MIGRATION_34_35`（建 `web_bookmarks` 表 + 唯一 URL 索引 `index_web_bookmarks_url` + `index_web_bookmarks_createdAt`，列与实体 `shufang/feature/webbookmark/WebBookmarkModels.kt:101-127` 完全一致）；`di/AppModule.kt:97` 已把 `MIGRATION_34_35` 加入 `addMigrations(...)`；`AppModule.kt:170` `provideWebBookmarkDao`；`AppModule.kt:179-182` `provideOpenGraphFetcher(guard)`。
- 数据层：`data/local/dao/WebBookmarkDao.kt:11-36`（observeAll/getById/findByUrl/upsert/delete/markOpened/setFetchError）；`shufang/feature/webbookmark/WebBookmarkRepository.kt:11-74`（ingestUrl 抓 OG 并 upsert、refresh 保留旧元数据失败写 fetchError、markOpened、delete）；`OpenGraphFetcher.kt:341-343` `fetchAsync` 切 IO；共享 `shufang/net/SsrfGuard.kt`。
- 界面/入口：`MainTabsPager.kt:68` 四 Tab `mainTabRoutes = [Home, Bookshelf, Favorites, Statistics]`；`Screen.kt:7` `Favorites("favorites")`；`NavGraph.kt:1859-1867`（`page == 2` → `WebBookmarksScreen`）；`WebBookmarksScreen.kt:70-428`（添加链接 sheet `:340-392`、搜索/粘贴链接/必应轻搜 `:152-200`、抓取状态/失败重试 `:201-280`、空态 `:281-295`、长按菜单 `重新抓取/存为离线文章/在默认浏览器中打开/删除` `:296-312`、错误行 `:321-330`）；`WebBookmarksViewModel.kt:17-129`（ingest/refresh/markOpened/delete/clip/clipUrl）；分享纯文本入站 `MainActivity.kt:306-334`（`SharedIntentUrlReader.extractSharedUrl`，`ACTION_SEND` 纯文本 → `webBookmarkRepository.ingestUrl`，消费后移除 EXTRA_TEXT/clipData），并已在 `onNewIntent` `:294-296` 与冷启动 `:872-877` 两处调用。
- 测试：`data/local/database/WebBookmarkMigrationTest.kt:27-99`（对照 Room 期望 schema、唯一索引生效、保留既有 books 行）；`shufang/feature/webbookmark/WebBookmarkRoutingTest.kt`（5 个用例）；`OpenGraphFetcherTest.kt`（21 个用例）。

### 4) web-clipper（网页剪藏）
- 服务：`shufang/feature/webclipper/WebClipperService.kt:189-420+`（共享 `SsrfGuard` `:46,190`；`fetchAndClipAsync`/`clipHtmlAsync`/`clip`；逐跳重定向校验 `:806`；5MB 上限与流式读取；`extractor.extract(...)` 调 `ArticleExtractor`（2225 行）→ `finalizeArticle` 离线图片 `assets/` + 原子写 `.md` + YAML frontmatter `article.toMarkdown()`）；`WebClipperModels.kt`（448 行，含 `YamlFrontMatter`/`SafeFileName` 等）。
- 仓库/VM：`WebClipRepository.kt:24-106`（`clipToLibrary` → `WebClipperService.fetchAndClipAsync` → 临时目录 → `BookImportPipeline.import(...)` 入库为 `MARKDOWN` 快照 → 清理临时目录；`WebClipOutcome.Success/Failure`）；`WebClipViewModel.kt:12-39`（`clip(url)` 状态与结果）；`AppModule.kt:186-190` `provideWebClipperService(guard)`。
- 入口：内置浏览器胶囊「存为离线文章」→ `ShufangBrowserHost.kt:109-129`（仅 http/https 可见，`clipViewModel.clip(currentUrl)`；`LaunchedEffect(outcome)` `:59-69` 用 `MochiToastHost` 提示「已存入书架 / 书库里已有这篇文章 / 剪藏失败」）；收藏卡片长按菜单 `WebBookmarksScreen.kt:300-308`（`viewModel.clip(bookmark)`）；`WebBookmarksViewModel.kt:101-126`。
- 测试：`shufang/feature/webclipper/WebClipperTest.kt`（20 个 `@Test`）。

### 5) MochiBrowserSheet 与全 App 外链内开（含 `ACTION_VIEW` 漏网排查）
- 宿主：`shufang/ui/components/ShufangBrowserHost.kt:48-133`；`MochiMaterialsScope(MochiMaterials())` 强制关实时折射玻璃（`:74`）走白/OLED 实底；`MochiBrowserSheet(...)` `:75-107`，`onExternalUri` 对 `http/https` 返回 `false`（留在内嵌），仅对非 `http(s)` scheme 走系统 `ACTION_VIEW`（`:98-105`）；全局状态 `appBrowserState = rememberMochiBrowserState()`（`NavGraph.kt:484`），跨 Activity 请求 `LaunchedEffect(requestedBrowserUrl)` `:486-491`，Host 挂在 NavGraph 根 Box 上方 `:2414-2417`。
- 统一入口：`util/AppBrowser.kt:23-48`（http/https → `ACTION_OPEN_IN_APP_BROWSER` 意图回 MainActivity `singleTask` → `onNewIntent` `MainActivity.kt:294,299-303` → `pendingBrowserUrl` → `NavGraph.kt:1157-1158`；仅非网页协议或启动失败才 `openExternally` `:36-43`）。调用方覆盖：`AppUpdateDialog.kt:56`、`LocalDictionarySheet.kt:348`、`ReaderScreen.kt:7236-7240`、`BookshelfSearchOverlay.kt:348`、`BundledPolicy.kt:25`、`SettingsDetailScreens.kt:2152`、`SponsorActivity.kt:294`、`FeedbackActivity.kt:203`、`DictionaryUi.kt:236`、`WebBookmarksScreen.kt:98,309`、`OssLicensesScreen.kt:386,424`。
- **`ACTION_VIEW` 全仓审计（`app/src/main/java` + `app/src/oss/java`）仅余 3 处 + 1 处入站过滤器**：
  1. `ReaderScreen.kt:7243`：`openExternalBookLink` 中只有 `mailto:` / `tel:` 才走系统 `ACTION_VIEW`，`http/https` 已先行 `AppBrowser.open`（`:7238-7240`）；
  2. `AppBrowser.kt:41`：`openExternally`，仅非网页协议或内置入口启动失败兜底；
  3. `ShufangBrowserHost.kt:103`：`onExternalUri` 只对非 `http(s)` scheme 走系统；
  4. `MainActivity.kt:136`：`<intent-filter>` 入站 `ACTION_VIEW`（content/file 文件打开），非外跳。
  - 另有 `WebBookmarksScreen.kt:309`「在默认浏览器中打开」是用户显式菜单选择，合规。
  - 结论：**未发现 http/https 外链漏网外跳**；旧 `CoverSearchActivity.kt:278-284` / `WebViewActivity.kt:159-174` 均在自身 WebView 内处理。

### 6) LogCenter（除 B-02 外其余通过）
- 启动挂载：`EBookReaderApp.kt:87-89`（先 `installDiagnosticExceptionHandler()`，再 `ShufangLogCenter.getOrInit(applicationContext, BuildConfig.VERSION_NAME)`，符合 docs/modules 顺序要求）；全局未捕获异常链：`CrashAndErrorLogger.kt:283-301`（包装当前 default handler，记录后转发 `previous.uncaughtException` `:444-452`）。
- 设置主列表 1 击可达：`SettingsScreen.kt:276-286`（`关于应用/反馈` 分组中的 `CategoryItem(AppIcons.Pulse, log_center_title, log_center_entry_desc) { startActivity(Intent(context, LogCenterActivity::class.java)) }`）；另有搜索直达 `SettingsSearchCatalog.kt:209-210`、反馈页 `FeedbackActivity.kt:177-179`、关于页 `SettingsDetailScreens.kt:2250-2252`；`AndroidManifest.xml:406-410` 已注册 `LogCenterActivity`。
- 双开关/设置：`LogCenterScreen.kt:108,139-140,152,163`（「显示敏感原文（仅本地）」`showSensitiveRaw` → `LogDetailSheet.kt:29-75` 开关 + 「原文 · 仅本地」标签）；`LogCenterScreen.kt:68-69` 导出读取 `controller.state.settings.exportRedact` 传给 `exportAsync(redact = …)`；`LogExportSheet.kt:58-105,175-182`（自动脱敏开关 + 关闭后警示 + 导出未脱敏二次确认弹窗）；`LogCenter.kt:26-31,36-66`（`LogCenterSettings.exportRedact` 默认 true，prefs key `export_redact`；总开关默认 false、默认永久、时间/大小 OR 先到先删）；`LogSettingsSheet.kt:117` 等。
- 脱敏落实：`LogRedactor.kt:25-29`（`salt` + `redact` 开关）、`:43-61`（IPv6 候选、JWT、`github_pat_`、`sk-`、`AIza`、`xox[baprs]-`、`AKIA` 正则）、`:101-152`（裸密钥 / IPv6 校验）、`:152-337`（sanitizeText/sanitizeUrl/redactHeaders/sanitizeBody/sanitizeStackTrace/redactRequestEntry/redactErrorEntry）；原始字段只落到私有 `filesDir/shufang/diagnostics/logs` 的 `raw`（`CrashAndErrorLogger.kt:382-420`、`NetworkLogInterceptor.kt:395-397` 附近）；单测 `LogRedactorTest.kt`、`LogRetentionAndExportTest.kt` 在本次 CI 中通过（只有 2 条 ContinuousScroll 失败）。

### 7) AboutLibraries 15.3.0（含 4 词典 + 11 项外部署名）
- 构建：根 `build.gradle.kts:11` 插件 `com.mikepenz.aboutlibraries.plugin.android` `15.3.0`；`app/build.gradle.kts:9` 应用插件、`:213-224` `aboutLibraries { offlineMode.set(false); collect { includePlatform.set(false); fetchRemoteLicense.set(false) } }`、`:258` `implementation("com.mikepenz:aboutlibraries-core:15.3.0")`（仅数据模型，不引 MD3 UI）；`app/src/main/res/raw/keep.xml:1-4` `tools:keep="@raw/aboutlibraries"` 防止资源压缩误删编译期生成的清单。
- 数据层：`shufang/feature/licenses/OssLicensesRepository.kt:17-31`（读 `R.raw.aboutlibraries` + `assets/licenses/external_attributions.json` + `assets/dictionaries/catalog.json`）；`OssLicenseModels.kt:58-93`（`Libs.Builder().withJson(json).build()` 映射 AboutLibraries JSON）、`:95-145`（外部署名解析）、`:148-187`（词典署名解析：license/upstreamVersion/attribution/modifications）、`:189-222`（合并三类来源 + 许可证全文缺失时读本地 fallback asset）。
- 清单实测（脚本解析 `app/src/main/assets/`）：
  - `licenses/external_attributions.json`：`formatVersion=1`，`entries` = **11 项**：①随身书房（应用本体）②随身书房 Paper Curl / TXT Heading Presets ③AndroidLiquidGlass / Backdrop ④Miuix · 渐进模糊 ⑤Fluent UI System Icons ⑥LXGW WenKai（霞鹜文楷）⑦Source Serif 4 ⑧Subsampling Scale Image View ⑨libmobi ⑩词典处理工具 · OpenCC ⑪Markwon / Prism4j / JLatexMath Android；所有引用 `asset` 路径均实际存在（含新增的 `chinese-xinhua-mit.txt`、`libmobi/…`）。
  - `dictionaries/catalog.json`：**4 部词典**：`chinese-xinhua`（MIT，Copyright PWXCOO）、`wordnet`（CC BY 4.0 + Princeton WordNet License，2025-edition）、`wiki-zh`（维基汉语·简体，CC BY-SA 4.0，zhwiktionary 2026-09-01 / Wiktextract）、`wiki-en-zh`（维基英汉，CC BY-SA 4.0），均带 `modifications` 说明。
- 页面与入口：`OssLicensesScreen.kt:72-190`（`OssLicensesDetail`：`MochiSearchBar` 搜索、首字母分组 `groupDependencyEntries`、外部署名分组卡 `ExternalGroupCard`、footer）、`:287-500`（`MochiSheet` 详情：版本/坐标/作者/组织/项目链接/许可全文）；入口 `SettingsDetailScreens.kt:2254-2258`「开源许可」（title `:2256`，onClick `:2258`）→ `DetailActivity.kt:235` `category="licenses" -> OssLicensesDetail`；搜索索引 `SettingsSearchCatalog.kt:202`。
- 测试：`app/src/test/java/app/shufang/reader/shufang/feature/licenses/OssLicensesTest.kt`（7 个 `@Test`）。
- 备注：`res/raw/aboutlibraries.json` 为编译期生成产物、不在 git 中，其实际条目数与生成内容需在 release 构建后核验一次（当前只能验证插件/配置/数据链路均就位）。

### 8) 品牌与旧功能残留地毯扫（结论）
- **零残留（代码/资源/可见文案）**：
  - `f.wps.cn`：0 命中（`app/src/main` 全域）；
  - `QQ` / `qm.qq.com` / `pd.qq.com`：0 命中（代码/XML/JSON/非 vendor 文本；仅 `katex.min.js` 等压缩第三方里偶然字母组合，不算）；
  - `donor` / `donate` / `捐赠` / `打赏` / `爱发电` / `afdian` / `paypal`：0 命中（代码与资源）；
  - `公告` / `RemoteNotice` / `NoticeConfig` / `ReceivedNotice` / `notice_history` / `pendingRemoteNotice`：0 命中（远程公告/公告历史/运营弹窗体系已整根删除，`UpdateChecker.kt` 已无 notice 字段）；
  - `Lumi Space`：源码/资源 0 命中；仅保留 `DatabaseMigrations.kt:30-31`（`MIGRATION_33_34` DROP TABLE）与 `:45-68`（历史 `MIGRATION_31_32` 建表 SQL），属旧库升级链合法兼容；
  - `res/values*/strings.xml`、`AndroidManifest.xml`、`xml/`、widget 资源：无 `lumi`/`huangder` 品牌值；
  - `已是最新版本`：`res/values/strings.xml:260` `update_already_latest` 仅用于手动检查更新（`SettingsViewModel.kt:1379`，`!isAutoCheck` 分支）；启动自动检查 `MainActivity.kt:1294-1367` 不会弹此提示（且 `checkUpdate(isAutoCheck=true)` 不弹 App 更新框 `SettingsViewModel.kt:1374`）；`WelcomeInstallState` 升级不再弹欢迎页（已由 PR #11 处理）。
- **合法保留（兼容/合规，非用户可见残留）**：
  - 备份/持久化兼容标识：`HighlightRuleCodec.kt:52` `_lumi`、`HighlightRuleScanWorker.kt:35` `lumi-highlight-rules-*`、`HighlightRuleMaterializer.kt:174` `lumi-highlight:`、`HighlightRuleImportPlanner.kt:108` `_lumi`、`ReaderPositionLocator.kt:40` `lumi_reader_position`、`TxtTocRules.kt:288` `lumi-txt-toc-rules`、`EpubComicIndex.kt:71` `lumi_epub_comic_position`、`ReplacementRuleTransfer.kt:12` `lumi-replacement-rules`、`BackupSchedule.kt:148` `lumi.local.daily.backup`、`BackupArchiveManager.kt:231` `lumi-portable-backup`、`WebdavSyncWorker.kt:103` `lumi_webdav_auto_sync`、`ReaderThemeSuite.kt:485` `lumi-theme-bundle`（导入端兼容旧文件名 `ReaderViewModel.kt:6291-6294`、`ReaderSettingsPreviewViewModel.kt:371-374`）、`LaunchThemeController.kt:53`/`DataStoreManager.kt:562` `lumi_easter_egg_unlocked`、Keystore 别名 `WebdavTokenStore.kt:78` `lumibooks_webdav_token`、`RemoteCredentialStore.kt:84`、`TranslationTokenStore.kt:80`、`ExternalTtsTokenStore.kt:78`；
  - 内部主题/图标存储值：`lumi` / `lumi_chan` / `lumi2*`（`AppTokens.kt:25-30`、`Theme.kt:146,194`、`LiquidGlassCapability.kt:28-37` 归一为 `lumi` / `material3`、`SettingsDetailScreens.kt:1067` 界面显示为「随身书房 · 冷灰白」、`AppIconStyle.kt:4-12`）；
  - `MainActivity.kt:838,863` 清理解锁后遗留空 `lumi` 文件夹（正常维护逻辑）；
  - 合规/Apache-2.0 归属：`LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`、`assets/html/{privacy,terms}.html`、`assets/html/licenses.html`（无入口保留文件）、`assets/licenses/external_attributions.json`、`assets/licenses/libmobi/NOTICE.txt`、`docs/**`/`devdocs/**`/`tools/**` 等；
  - 词典分发（见 S-06）：`DictionaryRepository.kt:596`、`DictionaryModels.kt:133-138`、`assets/dictionaries/catalog.json`。
- **用户可见的漏网/不一致**（不构成合规问题但建议修）：
  - WebDAV 默认目录 `LumiBooks` 与 8 语言提示「默认为 随身书房 / Shufang」矛盾（S-02）；
  - 其余未发现用户可见 `Lumi`/`huangder` 文案（`SponsorActivity` 页面标题/字符串已改为「致谢与贡献者」：`res/values/strings.xml:112,271-275,721`，页面逻辑 `SponsorActivity.kt:153-213` 只展示 GitHub contributors）。

### 9) `3 个 PR #17 暂缓符号` 影响评估

| 符号 | 定义 | 实际引用（生产代码） | 是否用户可见 | 影响判断 |
|---|---|---|---|---|
| `LumiMorphText` | `ui/components/LumiMorphText.kt:65,72`（`internal fun`，数值变化字形/位移动画文本组件，`:1-110+`） | **16 个生产文件 + 1 测试**：`ThemeSettingsSheet.kt`（7）、`InsightsDesign.kt`（4）、`ReadingInsightsUi.kt`（3）、`WebdavSettingsScreen.kt`（3）、`SettingsDetailScreens.kt`（3）、`BookshelfScreen.kt`（3）、`ReaderScreen.kt`（2）、`RemoteBookDetailsScreen.kt`（2）、`ScheduledBackupSettings.kt`、`ReplacementRuleHelpContent.kt`、`FullScreenTtsScreen.kt`、`RemoteBrowserScreen.kt`、`LiquidGlassButton.kt`、`CloudBookUi.kt`、`BookshelfSearchOverlay.kt`、`BookNotesScreen.kt`；测试 `ShufangMorphTest.kt:31` | 否（仅内部 API 名） | 0 功能/0 用户可见影响；`docs/全仓品牌与小尾巴清扫账单.md:72,76` 的「只被三条并行分支文件引用」**失实**（`WelcomeActivity.kt` 根本未引用），实际是全局 UI 组件改名；建议下一顺位一次性重命名为 `ShufangMorphText` |
| `usesFlatLumiChrome` | `ui/theme/AppTokens.kt:30`（`internal fun`：`LocalAppThemeVariant.current == "lumi" && !LocalEInkMode.current`；`lumi` 归一后默认恒真 except E-Ink） | **8 个生产文件**：`SettingsScreen.kt`（3）、`FloatingTabBar.kt`（3）、`BookshelfScreen.kt`（3）、`ThemeSettingsSheet.kt`（2）、`ReaderControlGrid.kt`（2）、`ContinueReadingCardFrame.kt`（2）、`BookshelfSearchOverlay.kt`（2）、`HomeScreen.kt`（1） | 否 | 0 功能影响；纯内部命名，改名时注意 `ThemeSettingsSheet.kt:3722`、`SettingsScreen.kt:483` 等分支逻辑保持不变 |
| `lumiRowClickable` | `ui/components/ShufangFormControls.kt:61`（`internal fun Modifier.lumiRowClickable(...)`，iOS 压感行点击） | **8 个生产文件**：`ShufangFormControls.kt`（4）、`SettingsScreen.kt`（2）、`RuleManagementScreens.kt`（2）、`ReaderSettingsPreviewActivity.kt`（2）、`ThemeSettingsSheet.kt`（2）、`HomeScreen.kt`（2）、`SelectionMode.kt`（2）、`SettingsDetailScreens.kt`（1）、`ShufangControls.kt`（1） | 否 | 0 功能影响；纯内部命名 |

**小结**：三符号都是 `internal` 实现细节，**不影响 M2 发版**，无用户可见残留；唯一要修的是账单文档的失实陈述，并把「待改名」从 3 个文件改为全 App 批量机械替换。

### 10) 发版配置现状（已就绪 vs 见阻断项）

| 检查项 | 结果 | 证据 |
|---|---|---|
| `minSdk = 34` | ✅ | `app/build.gradle.kts:57`（`targetSdk = 37` `:58`） |
| 仅 `arm64-v8a` 单包 | ✅ | `app/build.gradle.kts:72-73` `abiFilters.clear(); abiFilters += "arm64-v8a"`；`release.yml:158-169` 强制只允许 1 个 APK 且 `lib/*` ABI 列表必须等于 `arm64-v8a`；`benchmark/build.gradle.kts:20-21` 同步 `minSdk=34/targetSdk=37` |
| 16 KB 页对齐标志 | ✅ | `app/src/main/cpp/CMakeLists.txt:23-24`：`target_link_options(mobi PRIVATE "-Wl,-z,max-page-size=16384")`、`target_link_options(shufang_kindle PRIVATE "-Wl,-z,max-page-size=16384")`；全仓仅此一个 CMake/native 工程（`.so` 均为源码构建，无预置 .so 入库） |
| `release.yml` 强依赖 `static-checks` | ✅（结构层面） | `release.yml:41-47`（`static-checks` 复用 `ci.yml`，`build-release` `needs: static-checks`）；`ci.yml:51-138` static-checks（`:app:compileReleaseKotlin :app:lintRelease`）、`:140-188` unit-tests（`:app:testDebugUnitTest`） |
| 仓库基线脚本 | ✅（在副本实跑通过） | `bash .github/scripts/check-baseline.sh` 退出码 0：合规文件、Apache-2.0 归属、门禁结构、签名禁令、2276 个文本文件密钥泄露扫描、23 个 XML 校验、22 个可见资源品牌扫描、旧包名零残留均 OK |
| R8 / `mapping.txt` | ❌ 阻断 | 见 **B-05** |
| `versionCode/versionName` & `CHANGELOG` M2 | ❌ 阻断 | 见 **B-04** |
| 单元测试绿灯 | ❌ 阻断 | 见 **B-03**（main HEAD run `50741814208` unit-tests failure，2 failed） |

---

## 四、最终结论

## **BLOCK —— 当前 `origin/main`（`ef5a2de`）不可发 M2。**

发版前必改（按优先级）：
1. **B-01** 修 `MarkdownEngineReader.kt:389-394` 的 `WebViewAssetLoader` 路径注册顺序（`/assets/md_engine/assets/` 需在 `/assets/` 之前或改用更窄前缀），补测试；
2. **B-02** 把 `ShufangLogCenter.getOrInit(...).networkInterceptor` 真正挂到 OkHttpClient（至少 RemoteHttp / Webdav / Translation / Dictionary / TTS / RemoteLibrary / OpenGraphFetcher / WebClipperService），并补业务错误/协程异常接入；
3. **B-03** 修复/稳定 `ContinuousScrollReaderTest` 两条失败用例，确保 main 上 `CI · 静态检查门禁` 双绿（静态检查 + JVM 单元测试）；
4. **B-04** 升 `versionCode` / `versionName`，在 `CHANGELOG.md` 顶部写 M2 章节（与 tag 一致）；
5. **B-05** `release.yml` 归档 `mapping.txt`，`proguard-rules.pro` 打开 `SourceFile,LineNumberTable`；
6. **B-06** 补 `docs/app-config.json`（含 `update` / `terms_version` / `privacy_version` / 远程字体如需要）或下线坏掉的「检查更新」入口与远程字体依赖。

建议同步处理：S-01 ~ S-09（尤其 S-02 WebDAV `LumiBooks` 文案/默认值、S-05 文档状态、S-03 账单文档失实与三符号改名）。

**复检建议**：改完后重跑 `ci.yml` 双 job 与 `check-baseline.sh`；在 main 双绿后基于新 commit 触发一次 `workflow_dispatch` 的 `release.yml`（不带 tag 或带 `v<新版本>` tag），确认 `static-checks → build-release` 全链路通过、签名 APK 与 `SHA256SUMS.txt` 产出、Release 正文取到 M2 章节、mapping artifact 留存；真机（Android 14+ arm64）重点手测：Markdown ZIP / SAF 文件夹文章图片（B-01）、日志中心开启总开关后任意网络操作出现请求日志（B-02）、设置→检查更新（B-06）。

---

### 附：本次审计方法与可复现证据
- 审阅副本：`/workspace/scratch/shufang-audit-b` @ `ef5a2de74fba981a5ab915a1967981dcf97f126d`（`git log -1` 确认）；未对 `origin` 做任何写入。
- 实际执行并观察：
  - `python3 tools/md-engine-tests/test_offline.py` → `=== 62/62 PASSED in 23.89s ===`（临时副本内重写了 `tools/md-engine-tests/report.json` 与截图，仅审计副本）；
  - `bash .github/scripts/check-baseline.sh` → `基线检查全部通过。`；
  - `gh run view 50741814208 -R ook826092-cloud/shufang-reader --log-failed` → `3463 tests completed, 2 failed, 9 skipped`，失败项见 B-03；
  - `gh api repos/ook826092-cloud/shufang-reader/contents/docs` 与 `curl …/docs/app-config.json` → `404`（B-06）；
  - 反编译本地缓存 `androidx.webkit:webkit:1.16.0` 的 `WebViewAssetLoader` / `AssetsPathHandler` 字节码，并对照官方 `PathHandler.handle` 文档确认 `AssetsPathHandler` 缺失资源返回非 null 404 响应的行为（B-01）。
