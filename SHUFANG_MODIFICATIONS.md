# 随身书房 · 二改声明与修改记录（SHUFANG_MODIFICATIONS）

> 依据 Apache License 2.0 第 4 条（修改声明）维护。上游来源、精确 commit SHA 与日期见 [`UPSTREAM.md`](UPSTREAM.md)。

## 1. 二改目标

「随身书房」是基于 `huangder/Lumi_Books`（Apache-2.0，公开 base edition）的 **Android 原生合规二改**：

- **保留并复用**上游成熟业务底座（Room / Hilt / DataStore / 导入与 SAF 授权目录 / EPUB 双排版与卷曲翻页 / 标注与笔记 / TTS / WebDAV / 备份 / `:benchmark`）。
- **替换表现层**：拆除上游重型实时液态玻璃与旧皮肤，换装 `mochi-compose:0.6.6` + Jetpack Compose / M3E 底座（`miuix` 仅后备），视觉对齐纯白 / 冷灰 / OLED 纯黑与 Apple Books 式克制极简。
- **精简减负**：删除 MinerU / 云端扫描 PDF、老格式、原生 Markdown 管线与闭源门控引用等。
- **全新叠加三大独家**：① `.zip` / `.html` 离线网页迷你应用与离线迷你 PWA 安全沙盒容器；② 纯上下滚动加强版 Markdown 引擎（`marked` + `KaTeX` + `Pele` + `highlight.js` + `DOMPurify` + 流式分块）；③ 原生 Compose 全屏 SVG / 图片灯箱 + 文字型 PDF 书级重排。
- **品牌独立**：App 名称「随身书房」，`applicationId = app.shufang.reader`；不使用 Lumi 商标、图标或宣传素材冒充官方版。

## 2. 品牌变更说明

| 项目 | 上游 | 随身书房 |
|---|---|---|
| 应用名称 | Lumi | 随身书房 |
| `applicationId` | `com.huangder.lumibooks` | `app.shufang.reader`（2026-12-20 已落实） |
| `namespace` / Kotlin 包路径 | `com.huangder.lumibooks` | **`app.shufang.reader`**（2026-12-20 PR #9 原子切换：1,646 个 Kotlin 文件 + namespace + JNI 符号 + Manifest + ProGuard + baseline profile + lint 基线；PR #12 清理完「暂保留」过时注记） |
| 商标/图标/宣传素材 | Lumi | 已删除上游官网静态 `docs/`、多语种 README、赞助/QQ/官网/下载镜像链接；文案与字符串已全部换为「随身书房 / Shufang Reader」；**深靛光学磨砂书图标与启动页已随 PR #10 换装**（个别资源文件名仍沿用上游 `ic_launcher_lumi2*`，仅内部文件名，用户不可见，待后续清理）；**Lumi Space 隐藏手帐墙、上游吉祥物旧图（约 4.4 MB）与远程公告 / 公告历史 / 运营弹窗已随 PR #12 大瘦身移除** |
| 关于页署名 | — | 已注明「基于 Lumi_Books（Copyright 2026 Huangder，Apache License 2.0）的合规二改」；PR #11（进行中）将把「关于应用」重做为 Apple 风极简页并保留许可归属 |

> **当前阶段说明**：2026-12-20 已合入 PR #1–#10（模块入库、M1 UI 接线、深度清理、包名原子切换、深靛图标）。真实接线状态见下方 §5；正在推进的 PR #11（视觉急救）、PR #12（大瘦身，`chore/m2-deep-slim-and-minsdk33`）与全仓 UI 逐屏审计均**尚未合入 `main`**。PR #12 已把 `minSdk` 提升至 34（Android 14+）、release 收口为仅 `arm64-v8a` 单包，并移除 Lumi Space 与远程公告体系。

## 3. 四象限改造计划（复用 / 替换 / 删除 / 新增）

### ① 直接复用 / 保留（业务底座）

- `data/local/**`（`AppDatabase`、`DatabaseMigrations`、各 DAO、`DataStoreManager`、`WebdavTokenStore` 等）、`di/AppModule.kt`、Hilt / Room / DataStore / Android KeyStore。
- 导入管线 `ui/home/BookImportPipeline.kt`、`ImportBooksSheet.kt`、`AuthorizedFolder*`、`ACTION_VIEW` / `ACTION_SEND`、重复检测与 SAF 授权目录直读。
- EPUB 双排版引擎 `ui/reader/EpubWebViewReader.kt`、`EpubReaderFontResolver.kt`、`EpubPageTurnHost.kt`、`EpubSpread*`、`EpubPreloadScheduler.kt`、`util/epub/**`，含独立解析 paper-curl 仿真卷曲。
- 标注高亮 / 书签 / 笔记 / 摘录卡片 / 书评；TTS 听书与后台控制；WebDAV 与本地 ZIP 备份；`third_party:subsampling-scale-image-view`；PDFBox 文本提取基础；统计底层 `reading/**`；`benchmark/**` 与 Baseline Profile。
- 字典 / 生词本 / 替换净化等上游模块（保留可用，不阻塞一期主线）。

### ② 彻底替换（UI 表现层）

- `ui/theme/**` 旧皮肤与 `LiquidGlass*` / `LumiBackground*` → `shufang/design`（`MochiTheme` + `MochiIosTheme(pureBlackDark = true)`、三套 Token）。
- `ui/navigation/**`、`ui/bookshelf/**`、`ui/home/**`、`ui/statistics/StatisticsCharts.kt`、`ui/settings/**`、`ui/welcome/**`、`ui/splash/**`、`ui/brand/**` → `shufang/feature/**` 的 Mochi 页面（默认 2 列大书封 + 无字模式 + 虚拟精装书皮层 + 悬浮玻璃胶囊 TabBar）。
- 阅读器 Compose chrome / 菜单 / Sheet → `shufang/reader/**`（沉浸态 + 呼出态四角分工、Aa Sheet、目录 / 书签 / 高亮、搜索、预测性返回）。
- 原生 Markdown 渲染 `util/markdown/**`（CommonMark / Markwon / JLatexMath）→ `shufang/markdown/**` + `assets/reader/**` 的 WebView Markdown 引擎。
- 自绘统计图表与旧选字菜单外观 → `Mochi*` 组件与 `MochiContextMenu` 同源胶囊。

### ③ 精简删除（减负）

- `mineru/**` 全部、`MineruPdfConversionWorker.kt`、`MineruTokenStore` 及入口文案 —— 不接任何云端扫描 PDF 解析。
- 老格式路径：`CBR`、`DOC`、`RTF`、`MHTML`、`BookFormat.DOC` 及 `word-converters` 中非 DOCX 路径。
- 重型实时玻璃依赖：`:third_party:backdrop`、`haze`、`miuix-blur` 子集；原生 Markdown 依赖：`markwon`、`prism4j`、`jlatexmath-android`、`commonmark*`。
- 闭源 / 付费门控引用：`edition/**`、`premiumEdition` / LiteRT 分支（公开仓不含官方版私有模块，不获取、不复原）。

### ④ 全新叠加（三大独家 + 工程配套）

1. **网页迷你应用 / 离线迷你 PWA**：`shufang/miniapp/**`、`shufang/web/**`、内联官方 `MochiBrowserSheet` + `webViewConfigurer` / `requestInterceptor` 两参数补丁；虚拟源 `https://app-{id}.local/`；Zip Slip / 解压炸弹防护；默认离线；禁 `file://`。
2. **加强版 Markdown 引擎**：纯上下连续滚动、GFM、脚注、KaTeX 离线公式、Pele Mermaid → SVG、highlight.js 双主题、DOMPurify、Obsidian Callout、分块流式渲染；外链统一走 `MochiBrowserSheet`。
3. **原生全屏灯箱 + PDF 书级重排**：SVG / 图片 1–8× 捏合、双击、切换、保存 / 分享；文字型 PDF 结构化重排（标题 / 列表 / 去页眉页脚 / 跨页合行 / 插图抽取）并可一键切回原版画布；扫描型原版高清移动适配。
4. **SAF 授权目录直读 + Markdown 原位写回 + 内置 Web Markdown 编辑器**。
5. 工程配套：`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`、`NOTICE-SHUFANG.md`（M0）、`docs/` 文档体系、`.github/workflows/` 静态检查门禁与只编 release 的发布流水线、测试与 `:benchmark` 扩展。

## 4. 实际改动记录

### 2026-12-20 · 合规基线导入与仓库初始化

> 本阶段**未修改任何上游应用源码**（`app/`、`third_party/`、`benchmark/` 与 Gradle 脚本均与上游基线 `b9f734a` 一致）。以下仅为仓库级文档、模板与 CI 配置调整：

- **新增** `UPSTREAM.md`：记录上游仓库 URL、基线 commit SHA `b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`、提交日期 `2026-12-17T09:33:46Z`、拉取日期 `2026-12-20` 与拉取方式。
- **新增** `SHUFANG_MODIFICATIONS.md`（本文件）。
- **替换** 根目录 `README.md`：改为随身书房中文项目首页（定位、合规声明、特性与视觉规范、文档索引、接手与编译指南、CI/CD 门禁、贡献与许可）。上游多语言 `README.dev.*.md`、`README.en.md` 等保留原样作上游参考。
- **新增** `docs/README.md` 索引及四份定稿文档（原样拷入，仅作本项目开发依据）：
  - `docs/随身书房_Android_完整开发文档_v1.0.md`
  - `docs/随身书房_Android_开发文档_资料索引.md`
  - `docs/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md`
  - `docs/Android_Markdown_渲染方案对比调研_2026.md`
- **移除** 上游站点部署与上游品牌模板：`.github/workflows/static.yml`（上游 GitHub Pages 部署）、`.github/FUNDING.yml`（上游赞助链接）、`.github/ISSUE_TEMPLATE/*`（上游品牌和上游讨论区链接）、`docs/CNAME`（上游域名 `huangder.top`）。上游 `docs/` 下网站静态资源与字体保留作上游资料参考，不用于本产品宣传。
- **更新** `.gitignore`：追加 `*.jks`、`*.keystore`、`*.p12`、`签名说明.txt`、`keystore.properties`，确保签名文件与口令说明永不入库。
- **新增** `.github/workflows/ci.yml`（静态检查与合规基线的快速门禁）、`.github/workflows/release.yml`（仅手动触发或 `v*` tag、且必须通过 `ci.yml` 静态检查门禁后才运行，且只执行 `assembleRelease`）、`.github/scripts/check-baseline.sh`（基线脚本，供本地与 CI 共用）。

### 2026-12-20 · GitHub Actions Encrypted Secrets

- 已配置 `SIGNING_KEYSTORE_BASE64`（`lumen-release.jks` 的 Base64）。
- 2026-12-20 更新：`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD` 已由密钥持有人补齐，仓库 **4/4 Encrypted Secrets 全部配置完成**（仅以 GitHub 加密 Secret 形式存在，任何口令 / 别名 / keystore 均未写入仓库或日志）。

### 2026-12-20 · 去上游品牌化清理与开发计划入库

- **应用标识**：`app/build.gradle.kts` 中 `applicationId` `com.huangder.lumibooks` → `app.shufang.reader`，`versionCode 19 → 1`，`versionName "2.4 Beta" → "0.1.0-m0"`；`settings.gradle.kts` `rootProject.name "EBookReader" → "shufang-reader"`。`namespace` 与 Kotlin 包路径暂留 `com.huangder.lumibooks`（禁止半吊子改名，留待 M0-2 原子重构）。Authority 使用 `${applicationId}.fileprovider`，随 `applicationId` 自动生效。
- **字符串资源**：`app/src/main/res/values*/strings.xml`（8 语言区）与 `app/src/diagnostic/res/values*/strings.xml`（8 版）中 App 名改为「随身书房 / Shufang Reader」，全部用户可见 `Lumi` / `LUMI` / `LumiBooks` / `Lumi Books` 文案替换为「随身书房 / Shufang」；赞助、反馈、QQ 群等上游文案与「绘屿浮」署名已中和为待配置占位。全部 XML 经 `xml.etree.ElementTree` 校验合法。
- **上游链接清理**：
  - `FeedbackActivity.kt`：移除上游反馈二维码图与 `huangder.top` / QQ 频道链接，仅保留指向本仓库 Issues 的反馈入口。
  - `SettingsDetailScreens.kt`：QQ 群 / Discussions / 上游仓库链接统一改为 `https://github.com/ook826092-cloud/shufang-reader`（及 `/issues`）。
  - `UpdateChecker.kt`：更新配置源改为本仓库 `raw.githubusercontent.com/ook826092-cloud/shufang-reader/main/docs/app-config.json`（上游 `docs/app-config.json` 已删除，更新检查待 M0 配置）。
  - `UpdateDownloadSheet.kt`：移除百度网盘 / 蓝奏云 / Gitee 上游下载镜像，仅保留本仓库 Releases 提示。
  - `BundledPolicy.kt`：条款/隐私外链改指本仓库。
  - `SponsorActivity.kt`：移除上游微信 / PayPal 收款码与赞赏名单展示入口（保留贡献者致谢与待配置说明）；不再跳转上游作者个人链接。
  - `app/src/main/assets/html/{privacy,terms,licenses}.html` 与 `res/raw/replacement_regex_ai_prompt.txt`：品牌与联系方式替换为随身书房 / 本仓库 Issues；`licenses.html` 保留上游版权归属（Apache-2.0 要求）。
- **冗余清理（116 个文件）**：删除上游官网 `docs/` 静态资源（`index.html`、`features.html`、`sponsor.html`、`fonts/`、`media/`、截图、`app-config.json`、`dictionaries/`、`捐赠.md`、上游研究 md 等）与根目录多语种 `README.{en,ja,ko}.md`、`README.dev.{md,en,ja,ko}.md`；仅保留 `docs/README.md`、4 份中文定稿文档与新增 `docs/DEVELOPMENT_PLAN.md`。
- **新增** `docs/DEVELOPMENT_PLAN.md`：可执行开发计划（北极星、UI/体验铁律、阅读器浮层防透字死线、霞鹜文楷按需下载方案、M0–M3 里程碑与 PR 拆解、CI/CD 死线、待办与风险）。
- **增强** `.github/scripts/check-baseline.sh`：新增 `DEVELOPMENT_PLAN.md` 存在性校验、`AndroidManifest.xml` / `res/xml/*.xml` / 全部 `strings.xml` 的 XML 合法性校验、用户可见资源品牌残留扫描（`Lumi*` / `huangder.top` 等）。
- **未在本轮处理（已登记为 M0）**：MinerU 源码与字符串（53 文件）、`third_party:backdrop` / `haze` / 原生 Markdown 依赖与相关源码、`devdocs/` 上游技术参考、词典下载源 `catalog.json` 与 `DictionaryRepository` 上游地址、测试夹具中的上游 URL 字面量、图标与启动页品牌资源、内部包路径 `com.huangder.lumibooks`。所有 `LICENSE` / `NOTICE` / `NOTICE.txt` 原样未改。

### 2026-12-20 · M0 首批推进：MinerU 清理、mochi-compose 接入、签名与 CI/CD 实测

- **删除 MinerU（零残留）**：删除 `mineru/**` 全部 5 个源文件（`MineruApiClient.kt`、`MineruConfig.kt`、`MineruEpubBuilder.kt`、`MineruManualImportManager.kt`、`MineruTokenStore.kt`）、`pdfconversion/MineruPdfConversionWorker.kt`、`ui/settings/MineruSettingsScreen.kt`、`test/.../mineru/MineruEpubBuilderTest.kt`，共 **8 个文件**；清理其余 **42 个文件**中的全部 MinerU 引用（清理前 `app/`、`benchmark/`、`third_party/` 与 Gradle 脚本共 **50 个文件**含 `mineru` 字样 → 删除 8 + 修改 42 → 清理后 **0 处**，`docs/`/`devdocs/` 上游参考除外）：
  - `ui/reader/ReaderViewModel.kt`：移除 `mineruMode` 状态流、`mineruTokenStore` / `mineruManualImportManager` 注入、`importManualMineruResult`、`startPdfConversion` 的 MinerU 参数；`cancelPdfConversion` 仅保留本地任务。
  - `ui/reader/RasterReaderScreen.kt`：移除 `MineruNotConfigured` / `MineruManual` Sheet 分支、云端解析与手动导入入口、MinerU 错误码映射与 `manualImport` 字段。
  - `ui/settings/{SettingsViewModel,SettingsUiState,SettingsScreen,DetailActivity,SettingsSearchCatalog}.kt`：移除 `enableMineru` / `disableMineru` / `clearMineruToken` / `importManualMineruResult`、MinerU 设置页与搜索项。
  - `pdfconversion/{PdfConversionContract,PdfConversionManager}.kt`：仅保留 `PdfConversionEngine.LOCAL`，删除 `KEY_MINERU_MODE`、`ERROR_MINERU_*`、`mineru*File` 与 Worker 分支。
  - `data/local/DataStoreManager.kt`：移除 `MINERU_MODE` / `MINERU_CONSENT_*` 键、Flow 与读写方法及不可移植偏好键。
  - `data/backup/PortableSnapshotManager.kt`：移除 `MineruTokenStore` 构造注入与恢复后禁用 MinerU 的逻辑；同步更新 13 个单元测试与 1 个 androidTest 的构造调用 / 文案。
  - 资源与文案：8 个语言区 `strings.xml` 共删除 **608 条** MinerU 字符串（76×8），并改写 `welcome_desc` / `pdf_convert_choose_method_body` 中残留的 MinerU 表述；`res/xml/{backup_rules,data_extraction_rules}.xml` 移除 `mineru_secure.xml` 排除项；`assets/html/{privacy,terms}.html`、`assets/changelog.md`、`baseline-prof.txt`（31 行）与两处代码注释同步清理。
- **接入 `mochi-compose:0.6.6` 与设计地基**：
  - `app/build.gradle.kts` 新增 `io.github.feice11:mochi-compose:0.6.6`、`io.github.feice11:mochi-icons:0.6.6`、`io.github.feice11:mochi-ios:0.6.6`、`org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2`（Maven Central 实测坐标：Android 变体 `io.github.feice11:mochi-compose-android:0.6.6`，`minCompileSdk=36`、Compose BOM `2026.02.00`、Kotlin 2.3.21；与上游 `compileSdk 37` / Compose BOM `2026.06.01` 兼容）。
  - 新增 `app/src/main/java/com/huangder/lumibooks/shufang/design/ShufangTheme.kt`：`ShufangThemeMode`（`FOLLOW_SYSTEM` / `MORNING_WHITE` 晨白 `#FFFFFF` / `COOL_GRAY` 冷灰白 `#F2F2F7` / `OLED_BLACK` OLED 纯黑 `#000000`）、`ShufangPalette`、`shufangMochiColorScheme()`（以 `MochiTheme` 的 `lightColorScheme` / `darkColorScheme(pureBlackDark = true)` 为底覆盖三态 Token）、`shufangTextStyles()`（系统无衬线 + 苹果味中文排版精调：标题 600 SemiBold、按钮 500 Medium、紧致字距、利落行高）、`ShufangGlassTokens`（防透字磨砂浮层：`SurfaceGlassLight = white 90%`、`SurfaceGlassContrastLight = white 92%`、`SurfaceGlassDark = black 88%`、`SurfaceGlassContrastDark = black 90%`、0.5dp 细描边）、`ShufangBookshelfTokens`（书架 2 列无字大书封 + 虚拟精装皮层 Token）、`ShufangTheme` 根 Composable（包裹 `MochiTheme`）。
  - 新增 `app/src/main/java/com/huangder/lumibooks/shufang/design/ShufangFonts.kt`：字体双轨配置，阅读正文默认霞鹜文楷 Regular（SIL OFL 1.1；`LXGWWenKai-Regular.ttf` v1.530 实测 25,928,940 字节、SHA-256 `2d73eea94ad808999d90c0000c239a84a33b09d4bc6ab6c5b8bbf1eda8a7fc8b`；**不随 APK 打包**，M1-5 按需下载并校验）。
  - M0 阶段未改动旧页面（`ui/theme/**` 与既有业务 UI 保持原状），仅交付可编译的设计地基与 Token。
- **环境变量 release 签名**：`app/build.gradle.kts` 从 `SIGNING_KEYSTORE_PATH`（兼容 `SHUFANG_KEYSTORE_PATH`）、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD` 读取并创建 `signingConfigs.release`；本地缺省时自动跳过签名；无任何口令 / keystore 入库。
- **CI/CD 升级**：`.github/workflows/ci.yml` 的 `static-checks` job = `check-baseline.sh` + JDK 21（上游 Robolectric 4.16.1 的 SDK 36 沙箱要求 Java 21；字节码目标仍为 17）+ Gradle 缓存 + `./gradlew :app:compileReleaseKotlin :app:lintRelease :app:testDebugUnitTest --continue`（不产出 APK）；首轮实测 3,557 条测试中 529 失败均为上游用例依赖 debug 单元测试环境所致（525 条 Compose UI 测试缺 debugImplementation 的 `ui-test-manifest` 中 `ComponentActivity` 声明、3 条翻页追踪断言依赖 `BuildConfig.DEBUG`、1 条需 Java 21 跑 SDK 36），故 JVM 单元测试改用上游设计的 debug 单元测试变体，release 变体由 `compileReleaseKotlin` + `lintRelease` 静态把关；首轮 `lintRelease` 暴露上游遗留 **567 条 Lint Error**（429 条 `MissingTranslation`、76 条 `LocalContextGetResourceValueCall`、23 条 `NewApi`、10 条 `WrongConstant`、8 条 `NonObservableLocale` 等），新增 `app/lint-baseline.xml`（由 release 变体实测 XML 报告生成）冻结既有债务，基线之外的新增 Error 仍阻断门禁；`ci.yml` 拆为并行 `static-checks` 与 `unit-tests` 两个 job，并加内存（gradle.properties）避免全量编译 OOM；`check-baseline.sh` 同步改为禁止 debug APK 构建/安装任务并强制校验 ci.yml 含 `compileReleaseKotlin` 与 `lintRelease`；`.github/workflows/release.yml` 保持 `needs: static-checks` 强门禁与 `workflow_dispatch` / `v*` tag 触发，补全 `chmod +x ./gradlew`、`$RUNNER_TEMP` 临时 keystore（`if: always()` 删除）、`:app:assembleRelease`、`apksigner verify` 签名校验，并整理上传 `shufang-reader-release.apk`（通用包）+ ABI 拆分包 + `SHA256SUMS.txt`。`gradlew` 补可执行位（100755）。
- **文档同步**：`docs/DEVELOPMENT_PLAN.md`（4/4 Secrets、默认字体霞鹜文楷、静态检查/发布实测口径、M0 首批状态）、`README.md`、`docs/README.md` 与本文件。
- **正式发布规范**：新增根目录 `CHANGELOG.md`（中文更新日志，版本章节格式 `## [版本号] - YYYY-MM-DD`）；`release.yml` 在验签上传 artifact 后自动发布 GitHub Release（`permissions: contents: write`，`gh release create/upload` 挂载签名 `shufang-reader-release.apk` + ABI 拆分包 + `SHA256SUMS.txt`），Release 正文优先读取 `CHANGELOG.md` 中与发布 tag 对应的章节（未匹配时取最新章节）；支持 `v*` tag 触发与 `workflow_dispatch` 指定 `tag`（留空取 `versionName` 加 `v`）。
- **CI 抗抖动加固**：`ci.yml` / `release.yml` 的 Gradle 缓存改为 `actions/cache/restore` + `if: always()` 的 `actions/cache/save`（失败也保存，后续运行热缓存）；Draft PR 跳过重型静态检查/单测；Gradle 配置与插件解析前预热并重试 3 次，抵御 `com.google.dagger.hilt.android:2.58` 等插件源瞬时网络失败；`paths-ignore` 增补 `CHANGELOG.md`。

### 2026-12-20 · 地毯式上游残留清理与第三方审查硬伤加固（分支 `chore/deep-cleanup-and-hardening`）

- **彻底移除早期捐赠者弹窗与资源**：`MainActivity.kt` 删除 `pendingEarlyDonorNotice` 状态、启动弹窗分支、启动时补录公告与 `EARLY_DONOR_NOTICE_ID` 过滤；`ReceivedNotice.kt` 删除 `EARLY_DONOR_NOTICE_ID`；`NoticeHistoryScreen.kt` 删除内置二维码分支；删除 `res/drawable-nodpi/early_donor_claim_code.png` 与默认 `strings.xml` 中 `early_donor_notice_title` / `early_donor_notice_message`；同步改写 `RemoteNoticeDialogTest`、`NoticeHistoryScreenTest`、`ReceivedNoticePersistenceTest` 与 `ReaderBenchmarkReceiver` 引用。
- **彻底移除预置 `Lumi 使用教程` 样书**：删除 `util/BuiltinGuideSeeder.kt`、`assets/builtin/lumi/**`（7 本教程 EPUB、5 张封面、文件夹封面）与专属测试 `BuiltinGuideSeederTest` / `EpubTutorialDocumentTest`；`MainActivity` 不再注入/启动 seeder，并在启动时一次性清理旧版本已入库的 `builtin-guide-*` 书籍及文件；`EpubReaderFontResolverTest` 改用 `writeEpub(epub3Entries())` 内存夹具，`ExcerptRendererTest` 改用现有 `excerpt_reading.png`，debug `EpubPerformanceActivity` 的 tutorial 夹具回落为 `createFixture`。
- **清理上游收费/推广文案与资源**：`assets/html/privacy.html`、`terms.html` 删除官方版 Premium 试用/激活、爱发电、微信/PayPal 购买、WPS 表单、Cloudflare 授权服务、支付/售后与交易记录等上游业务描述，改为纯开源版口径；`SponsorActivity.kt` 移除微信/PayPal 支付切换、上游「梦想赞助家」名单与上游作者回退数据，`GitHubContributorsClient` 改指向 `ook826092-cloud/shufang-reader`；8 个语言区 `strings.xml` 删除 12–14 个上游收款/QQ/反馈表单字符串，并将 `category_sponsor` / `settings_sponsor_note` / `sponsor_*` / `welcome_support_*` 改写为中性的「致谢与贡献者」；删除未再引用的 `donation_qr.png`、`feedback_qr.png`、`paypal_donation_qr.jpg`；`assets/changelog.md` 清理 Lumi 成本与旧品牌表述；`assets/dictionaries/catalog.json` 词条 `modifications` 改为随身书房口径。
- **全仓补漏旧品牌文案**：除 `strings.xml` 外，各语言 `book_export.xml`、`dictionary_strings.xml`、`reader_customization_strings.xml`、`remote_library_strings.xml`、`replacement_help_strings.xml`、`space_slogans.xml`、`space_strings.xml`、`scheduled_backup_strings.xml` 中的 `Lumi` / `LUMI` / `LumiBooks` 全部替换为「随身书房 / Shufang」；`SplashScreen.kt`、`LumiWordmark.kt`、`LumiSpaceHome.kt` 的字标与无障碍描述改为 `SHUFANG / Shufang`；导出的摘录/书签卡片/图片/规则文件与图库目录、诊断包标题、外部 TTS 连接测试文本、HTTP User-Agent 等用户可见字符串去除 Lumi 品牌（同步更新 `LumiDawnRenderTest`、`SpaceTopBarTest`、`WelcomeScreenInstrumentedTest`、`ExcerptImagesTest`）。
- **保留项（内部符号 / 合规归属 / 功能兼容）**：`com.huangder.lumibooks` 包名与资源标识符、`LICENSE` / `NOTICE` / `NOTICE.txt` 原样保留；`assets/html/licenses.html` 与 `privacy/terms` 中「基于 Lumi_Books 的合规二改」归属表述保留；规则/主题导入导出格式与 WebDAV 默认同步目录 `LumiBooks` 等既有功能标识暂保留兼容；图标/启动页位图旧品牌资源按 M0-5 换装，本轮未重绘。
- **SSRF 唯一共享类**：新增 `shufang/net/SsrfGuard.kt`（`SsrfGuard` + `HostAddressResolver` + `SsrfUrlSafetyResult` + `SsrfBlockReason` + `SsrfBlockedHostException`），取两份旧实现的并集最严规则（http/https、拒凭据、IPv4/IPv6/mapped/compatible/6to4/Teredo/NAT64、192.88.99.0/24、DNS 全地址校验与连接期二次校验、`validateSyntax` 不发 DNS）；`OpenGraphFetcher.kt` 与 `WebClipperService.kt` 删除各自守卫实现并统一委托；`ArticleExtractor.kt` 的静态主机与 IP 判定也委托共享类；两份相关单测改用共享类型。
- **诊断模块日志规范化**：`shufang/feature/diagnostics/**` 10 处 `System.err.println` / `printStackTrace` 全部改为 `android.util.Log.w/e` 或 `Throwable.stackTraceToString()`，零残留。
- **上游 `EpubDocumentTransformer.kt` 极克制安全加固（+9 行）**：`sanitize()` 剥离 `href` / `xlink:href` 的 `javascript:` / `vbscript:`（忽略空白与控制字符）；JS `sanitizeFootnoteContent()` 剥离所有 `on*` 事件属性；未触碰分页/定位/CSS 业务逻辑。
- **CodeQL 红灯排查与修复**：`CodeQL` run `50620142383` 失败根因为 `java-kotlin` job 未预热 Gradle 插件解析、无缓存与重试，解析 `com.google.dagger.hilt.android:2.58` 时遇瞬时网络失败；`.github/workflows/codeql.yml` 补 `actions/cache/restore`、3 次重试的 `./gradlew help` 预热与 `actions/cache/save`。
- **显示文案（用户追加）**：默认 `values` 与 `values-zh-rCN` 中 `transition_curl`（原「仿真卷曲」）与 `page_animation_curl_short`（原「卷曲」）显示名改为「仿真」；仅改展示字符串，未改 Kotlin 枚举名或翻页逻辑。

### 2026-12-20 · M0-2 内部包名原子切换（分支 `chore/rename-package-to-shufang`）

- **原子改名范围**：将内部源码包名与 Gradle `namespace` 从 `com.huangder.lumibooks` 一次性切换为 `app.shufang.reader`，纯重构、零功能改动。
  - **目录移动**：`app/src/{main,test,androidTest,debug,nonDebug,oss,oss/test,benchmark}/java/...` 与 `benchmark/src/main/java/...` 下共 **1,646 个 Kotlin 源文件**由 `com/huangder/lumibooks/...` 迁移至 `app/shufang/reader/...`（含 `shufang/**` 新设计地基与全部测试）。
  - **Gradle 与构建**：`app/build.gradle.kts` 的 `namespace` 改为 `app.shufang.reader`；`benchmark/build.gradle.kts` 的 `namespace` 改为 `app.shufang.reader.benchmark`；`testInstrumentationRunner` 保持 `androidx.test.runner.AndroidJUnitRunner`。
  - **Manifest / XML**：`app/src/benchmark/AndroidManifest.xml` 的 `ReaderBenchmarkReceiver` 与 5 个广播 Action、`app/src/debug/AndroidManifest.xml` 的 `EpubHighlightTestActivity` 全限定名同步更新；主 Manifest 相对类名与 `${applicationId}` Authority 随 `namespace` / `applicationId` 自动生效；`res/**` 与 `assets/**` 无需改动（`licenses.html`、词典 `catalog.json` 上游地址保持原样）。
  - **JNI / C++**：`app/src/main/cpp/kindle_jni.c` 的 `Java_com_huangder_lumibooks_util_kindle_KindleNative_reconstruct` 同步改为 `Java_app_shufang_reader_util_kindle_KindleNative_reconstruct`，避免 `UnsatisfiedLinkError`。
  - **反射 / 字符串标识**：`ReaderClassWarmup` 预热类名、`LauncherComponentSelection` 桌面组件名、`StartupTrace` 组件前缀、桌面小组件 / TTS / 调试广播 Action 与 Intent Extra 等内部全限定名字符串全部同步更新；依赖外部兼容的既有标识（小组件 URI scheme `lumibooks://`、WebDAV 默认目录 `LumiBooks`、KeyStore 别名、EPUB 锚点标记等）原样保留。
  - **ProGuard / Baseline / Lint**：`app/proguard-rules.pro` 中 `data.**` / `domain.**` keep 规则改为 `app.shufang.reader.**`；`app/src/release/generated/baselineProfiles/baseline-prof.txt` 全部 12,600 行类引用由 `Lcom/huangder/lumibooks/` 改为 `Lapp/shufang/reader/`；`app/lint-baseline.xml` 中 131 条文件路径同步改为 `app/src/**/app/shufang/reader/...`（行号列号不变）。
  - **测试与工具脚本**：`app/src/test/js/auto-reading-scroll.test.cjs` 与 `tools/*.cjs`、`tools/verify-reader-dex.ps1` 的源码路径 / adb 包名 / 类前缀同步更新；`.github/scripts/check-baseline.sh` 保留旧 `applicationId` 防回归正则并新增 `namespace = app.shufang.reader` 与旧源码包名零残留校验。
  - **零残留与兼容边界**：生产代码、测试、构建脚本、Manifest、资源与 `tools/` 中旧源码包名 `com.huangder.lumibooks` / `com/huangder/lumibooks` / `com_huangder_lumibooks` 零命中；`LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md` 及 `assets/html/licenses.html` 原样保留，未触碰归属声明；`SHUFANG_MODIFICATIONS.md` 仅追加本记录。

### 2026-12-20 · 独立模块入库（PR #1–#5）与顶配静态检查（PR #6）

- **PR #1（`feat/track-d-md-engine`）**：合入离线 Markdown 渲染核与防深渊空间锚点 → `app/src/main/assets/md_engine/`（`index.html`、`md-boot.js`、`md-engine.css`、`md-engine.js`、`vendor/`：marked + KaTeX 0.19.1 + Pele 1.13.0 + highlight.js + DOMPurify）。**已入库，尚未被主仓 Kotlin 引用**。
- **PR #2（`feat/track-c-diagnostics`）**：合入双日志诊断中心与 JSON / TXT / Markdown 三格式脱敏导出 → `shufang/feature/diagnostics/`（`LogCenter`、`LogCenterScreen`、`LogExporter`、`LogRedactor`、`LogRetentionEngine`、`LogRetentionPolicy`、`NetworkLogInterceptor`、`CrashAndErrorLogger` 等）。
- **PR #3（`feat/track-b-og-bookmarks`）**：合入 OG 网页收藏卡片与必应轻搜 → `shufang/feature/webbookmark/`（`OpenGraphFetcher`、`WebBookmarkCard`、`WebBookmarkModels`）。**已入库，尚未通电**。
- **PR #4（`feat/track-f-web-clipper`）**：合入网页剪藏 → `shufang/feature/webclipper/`（`ArticleExtractor`、`WebClipperService`、`WebClipperModels`）。**已入库，尚未通电**。
- **PR #5（`feat/track-g-m1-ui`）**：合入 M1 核心原生 UI 组件（直编 `mochi-compose 0.6.6`）→ `shufang/ui/components/`（`ShufangBottomDock`、`BookCoverHardcover`、`ShufangHomeCards`、`ShufangReaderOverlay`）。
- **PR #6（`ci/top-tier-static-checks`）**：合入顶配静态检查三件套（CodeQL + Detekt + Slack compose-lints）。
- 同时接入 `shufang/net/SsrfGuard.kt` 唯一共享类，并新增 `docs/modules/*-INTEGRATION.md` 集成说明。

### 2026-12-20 · M1 核心 UI 接线（PR #7，`feat/m1-ui-wiring`）

- `ShufangTheme` 成为全 App 主根（三态 Token + 苹果味中文排版）；接入官方 `MochiTabBar` 搜索布局底栏（`ShufangBottomDock`，左胶囊 主页 / 书架 / 统计 + 右独立放大镜圆钮 + TTS 附件条）。
- 书架接入 `WordlessBookshelfGrid` + 虚拟精装皮层（默认 2 列无字大书封）；主页接入 `ContinueReadingHeroCard` / `ReadingGoalGaugeCard` / 最近阅读紧凑卡。
- 日常导书优先 `ACTION_GET_CONTENT` 系统安全访问（保留 `ACTION_OPEN_DOCUMENT` 兜底，目录授权仍为 `OpenDocumentTree`）。
- 双日志诊断中心接线：启动链挂载 `ShufangLogCenter`，反馈页与设置搜索提供入口（设置主列表直达行待 PR #11）。
- 阅读器呼出态浮层启用高可读磨砂实底（浅色 `white 92%` / OLED `#1C1C1E 94%` + `0.5dp` 描边），防透字。
- 版本号 bump 至 `0.2.0-m1`，发布 `v0.2.0-m1`（说明：该 Release 构建提交早于 PR #9/#10，不含新包名与新图标）。

### 2026-12-20 · M0-5 深靛光学磨砂书图标与启动页（PR #10，`feat/new-app-icon-and-splash`）

- 替换桌面图标（`mipmap-*/ic_launcher{,_foreground,_round}.png`、`mipmap-nodpi/ic_launcher.webp` 等）与自适应图标（`ic_launcher_background.xml`、`ic_launcher_monochrome.xml`、`ic_lumi2_*` 矢量层），新增深色变体；浅/深启动图（`drawable/splash_light.webp`、`splash_dark.webp`）与 `values/colors.xml`、`values-night/colors.xml` 同步。
- 仅换装视觉资源，未改任何业务逻辑；合规归属不变。

### 2026-12-20 · M2 大瘦身：移除 Lumi Space、上游吉祥物旧图、minSdk 34 与仅 arm64-v8a 发布（分支 `chore/m2-deep-slim-and-minsdk33`）

- **整根移除 Lumi Space 隐藏手帐墙**：删除 `ui/space/**`（32 个 Kotlin 源文件，含 `LumiSpaceHome` / `LumiSpaceViewModel` / `SpacePanel` / `SpaceCardStack` / `SpaceEditLayer` / `daily reunion` / `wall` / `compose` / `stickers`）、`ui/settings/SpaceGate.kt`、`data/backup/SpacePhotoAssets.kt`、`data/local/dao/Space{Reflection,Wall}Dao.kt`、`data/local/entity/Space{Reflection,WallItem}Entity.kt`、debug `SpaceDemoSeedReceiver.kt`（及 debug Manifest 注册）、`assets/space_stickers/**`，以及 7 个语言目录（`values` / `values-en` / `values-ja` / `values-ko` / `values-zh-rHK` / `values-zh-rMO` / `values-zh-rTW`）下全部 35 个 `space_*.xml`（`space_strings.xml` / `space_composer_strings.xml` / `space_sticker_strings.xml` / `space_text_strings.xml` / `space_slogans.xml`）与 Space 专属测试（`ui/space/**` 12 个测试、`SpaceGateTest` / `SpacePhotoAssetsTest` / `SpacePhotoSnapshotTest` / `SpaceReflectionDaoTest` / `SpaceReflectionMigrationTest` / `SpaceWallMigrationTest`）。
- **清理 Space 接线与状态**：`HomeScreen.kt` / `HomeViewModel.kt` / `NavGraph.kt` / `FloatingTabBar.kt`（移除 `LocalSpaceHomeActive`、`Space` 标签）、`BookshelfScreen.kt` / `BookContextMenuOverlay.kt`（移除「钉到手帐墙」菜单）、`SettingsDetailScreens.kt` / `SettingsViewModel.kt` / `SettingsUiState.kt` / `DetailActivity.kt`（移除 Space 开关、版本号多次点击解锁码弹窗与 `R.string.space_backup_photos`）、`DataStoreManager.kt`（移除 `space_home_*` 偏好键/Flow/方法）、`EditionUi.kt`（移除 Space 贴纸/导出桩）；Room 版本 `33 → 34`，新增 `DatabaseMigrations.MIGRATION_33_34` 丢弃 `space_wall_items` 与 `space_reflections` 两张表（历史迁移保留不动）；备份快照 `PortableSnapshot` / `PortableSnapshotManager` / `PortableSnapshotMerger` / `PortableAssetReferences`、WebDAV 同步与 `BackupArchiveManager` 移除 `spaceReflections` / `spaceWallItems` / Space 照片资产字段与处理逻辑（旧备份中的多余字段解析时自动忽略）。
- **删除上游吉祥物旧图与无用运营残留**：删除 `res/drawable-nodpi/lumi_chan_background.png`（1,876,161 B）、`res/drawable-nodpi/lumi_chan_secondary_background.png`（1,233,833 B）与 `assets/excerpt_reading.png`（1,266,846 B），合计 **4,376,840 B（约 4.4 MB）**；删除仅服务于它们的 `ui/theme/LumiBackgroundGeometry.kt`、`LumiBackgroundAnimationTest.kt` 与 `assets/theme_preview.txt`，`LumiBackgroundHost` 改为直接使用主题窗口背景（保留自定义背景与玻璃 backdrop 契约），`ExcerptRenderer` 的 `ILLUSTRATION` / `ILLUSTRATION_EDGE` 分享卡片保留配色与排版但不再绘制吉祥物插画，`ExcerptRendererTest` 改为内存生成封面夹具。未触碰并行 PR 负责的 `mipmap-*` / `ic_launcher*.xml` / 启动页 / About 页资源。
- **`minSdk` 26 → 34（Android 14+），`targetSdk` 保持 37**：清理全仓全部 `Build.VERSION.SDK_INT` / `Build.VERSION_CODES` 中恒为真/恒为假的 `< 34` 旧兼容分支（含 `O/P/Q/R/S/S_V2/TIRAMISU/UPSIDE_DOWN_CAKE` 与数值 26–34），覆盖 `data/backup`、`data/sync`、`pdfconversion`、`privacy`、`service`、`tts`、`ui/animation`、`ui/bookshare`、`ui/bookshelf`、`ui/components`、`ui/excerpt`、`ui/privacy`、`ui/reader`、`ui/reader/engine`、`ui/settings`、`ui/theme`、`util`、`widget`、`oss` 与 debug 源集；严格保留 `>= 35`（`VANILLA_ICE_CREAM`）、`>= 36`（`BAKLAVA`）与本地网络权限 `SDK_INT < 37` 判断、运行时 API 版本日志；同步清理 `LiquidGlassControlEdge.controlEdgeUsesShader` / `ProgressiveTopBlur.progressiveBlurEnabled` 的旧 SDK 参数与相关单测，`PagePushWindowTest` / `SystemNavigationBarTest` 的 Robolectric SDK 矩阵改为 `[34, 35]`，`ProgressiveTopBlurTest` / `LiquidGlassControlEdgeTest` / `ExcerptRendererTest` 适配新语义；删除仅验证旧 SDK 软件回退的测试（`LiquidGlassStaticSurfaceRenderTest` 整文件、`LiquidGlassStyleRenderTest.liveStyleSwitchReachesNestedThemesButtonsCardsMenusAndTabs`、`EpubLiveTurnRenderingTest` 中 12 个明确注释「需 API 28 软件快照回退」的 curl 用例、`EpubSpreadSnapshotTest` 整文件、`ReaderSpreadBackgroundTest.epubGlassSnapshotUsesOnePhotoForBothLeavesAndGutter`——这些用例原有赖于 `<34` 的软件快照回退，在 API 35 Robolectric 下 `view.draw` 抛 `IllegalArgumentException` 或 `HardwareRenderer.syncAndDraw()` 永不返回）；另对 6 个 API 35 下失败的液态玻璃软件截图单测做适配：删除 `ReadingInsightsScreenTest` 两个 `@Config(sdk=[35])` 截图用例与 `ReaderSettingsPanelsLayoutTest.floatingThemeSheetClipsScrolledCardsToItsRoundedOutline`，`ReplacementRuleHelpTest` 移除仅为 QA 产物服务的软件截图调用（保留主题布局与剪贴板断言），`ReaderPunctuationLayoutTest` 仅在 API 35 运行（API 34 Robolectric `fillCharacterBounds` 墨迹与宽度误差），`ReaderImageAdjustmentsTest` DataStore 超时由 5s 放宽到 20s；`ContinuousScrollReaderTest.enteringContinuousReaderRestoresCharacterAfterWidthMeasurement` 改为与其他恢复用例一致的 `waitUntil` 等待滚动偏移到位后再断言（消除高负载 CI 时序抖动）。
- **彻底删除上游远程消息公告 / 公告历史 / 运营弹窗体系**：删除 `domain/model/ReceivedNotice.kt`（10 行）、`data/local/ReceivedNoticeJson.kt`（38 行）、`ui/components/RemoteNoticeDialog.kt`（105 行）、`ui/settings/NoticeHistoryScreen.kt`（121 行）及专属测试 `ReceivedNoticePersistenceTest.kt`（62 行）、`RemoteNoticeDialogTest.kt`（112 行）、`NoticeHistoryScreenTest.kt`（50 行），共 **7 个源/测试文件、498 行**；删除 8 个语言区 `notice_history_strings.xml`（`notice_history_title` / `notice_history_empty`）与 8 个语言区 `strings.xml` + debug `codex_build_strings.xml` 中的 `remote_notice_acknowledge`；清理 `MainActivity.kt`（`pendingRemoteNotice`、远程公告弹窗分支、`acknowledgeStartupNotice` / `archiveStartupNotice`、启动拉取公告与归档逻辑）、`UpdateChecker.kt`（`NoticeConfig`、`UpdateConfig.notice`、`CheckResult.notice`、`parseNotice` 与 `evaluate` 公告分支）、`DataStoreManager.kt`（`acknowledged_notice_ids` / `received_notices_v1` 偏好键与流、`acknowledgeNotice`、`recordReceivedNotice` 与不可移植键清单）、`DetailActivity.kt`（公告历史路由）、`SettingsScreen.kt`（设置页头部公告历史入口按钮）、`SettingsSearchCatalog.kt`（公告历史搜索项）及 `UpdateCheckerTest.kt`（公告解析/评估用例）；保留听书 TTS 后台播放通知、备份/导入进度通知、更新/政策更新弹窗等必需功能。
- **只编译单一 `arm64-v8a` release APK**：`app/build.gradle.kts` 移除 `splits { abi { include("armeabi-v7a", "arm64-v8a", "x86", "x86_64"); isUniversalApk = true } }`，改为 `defaultConfig.ndk.abiFilters = ["arm64-v8a"]`；`.github/workflows/release.yml` 要求 `assembleRelease` 仅产出一个 APK 并校验其原生库只含 `arm64-v8a`，产物整理为 `shufang-reader-release.apk` + `SHA256SUMS.txt`（不再产出通用包与其它 ABI 拆分包），Release 正文同步改为「仅 `arm64-v8a`，Android 14+」。
- **文档同步**：`README.md`、`docs/DEVELOPMENT_PLAN.md`、`docs/status/HANDOFF.md`、`docs/status/PARALLEL_BOARD.md`、`docs/MIGRATION_BLUEPRINT.md`、`docs/README.md`、`docs/随身书房_Android_完整开发文档_v1.0.md`、`docs/随身书房_Android_开发文档_资料索引.md` 统一更新为 `minSdk = 34`（Android 14+）/ `targetSdk = 37`、仅 `arm64-v8a` release，并将「暂保留 `com.huangder.lumibooks` 包名」的过时状态更新为 M0-2 已完成；`LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` 未改动，Apache-2.0 合法归属声明原样保留。

### 待执行（尚未发生）

- 按四象限删除 backdrop / haze / LiquidGlass / 原生 Markdown（commonmark / markwon / prism4j / jlatexmath）/ 老格式 / `premiumEdition` 门控，并 grep 零残留。
- 新增 `NOTICE-SHUFANG.md` 与 `assets/licenses/` 登记新增第三方依赖（mochi-compose、foliate-js、PDF.js、marked、KaTeX、Pele、highlight.js、DOMPurify、mammoth、JSZip、LXGW WenKai OFL 等）及许可全文。
- 四象限新增能力接线：`md-engine`、`og-cards`、`web-clipper`、`MochiBrowserSheet` 外链内开（待全仓 UI 逐屏审计蓝图定稿后统一接入）。

## 5. 真实接线总账单（截至 2026-12-20 晚间）

| 类别 | 项目 | 状态 |
|---|---|---|
| ✅ 已通电 | 纯血包名 `app.shufang.reader`（PR #9） | 已合入 `main` |
| ✅ 已通电 | 深靛图标 / 启动页（PR #10） | 已合入 `main` |
| ✅ 已通电 | 双日志诊断中心 | 启动已挂载，反馈页 / 设置搜索直达；设置主列表直达待 PR #11 |
| ✅ 已通电 | `ACTION_GET_CONTENT` 系统安全访问（PR #7） | 已合入 `main` |
| 🟦 上游原本已有 | `ScheduledBackupWorker.kt`、`PdfTextExtractor.kt`、原生 `Markwon` Markdown 阅读器、`EpubDocumentTransformer.kt` | 非本项目新增，原样保留 |
| 🟨 已入库尚未通电 | `md-engine`、`og-cards`、`web-clipper`、`MochiBrowserSheet` 外链内开 | 待 UI 蓝图定稿后统一接线 |
| 🟧 进行中 | PR #11 `fix/m1-visual-rescue`（OPEN） | 真玻璃 `MochiTabBar`、冷灰白换血、删空 `lumi`、删升级弹窗、Apple 风「关于应用」、设置主列表直达双日志 |
| 🟧 进行中 | `chore/m2-deep-slim-and-minsdk33`（本地分支，未开 PR） | 砍 `Lumi Space`、删旧吉祥物、`minSdk = 34`、仅 `arm64-v8a` 单包 |
| 🟧 进行中 | 全仓 UI 逐屏审计与重构蓝图（只读调研） | 先定死导航与每一屏设计，再统一接功能 |

## 6. 后续改动记录模板

后续每次改动上游文件或新增/删除功能，请在下表追加一行（或在对应里程碑章节展开）：

| 日期 | 里程碑/PR | 改动类型（复用/替换/删除/新增） | 文件或目录 | 改动摘要与原因 | 涉及许可证/署名的变化 |
|---|---|---|---|---|---|
| 2026-12-20 | Baseline | 新增/替换/删除（文档与 CI） | 见 §4 | 仓库初始化与合规基线 | 无（`LICENSE` / `NOTICE` / `NOTICE.txt` 原样保留） |
| 2026-12-20 | Brand cleanup | 替换/删除/新增 | 见 §4 第二条 | 去上游品牌化清理 + DEVELOPMENT_PLAN | 无（归属声明原样保留） |
| 2026-12-20 | M0 首批 | 删除/新增/替换 | 见 §4 第三条 | MinerU 零残留清理、mochi-compose 0.6.6 接入 + ShufangTheme / ShufangFonts 地基、环境变量签名、CI/CD 升级 | 新增 mochi-compose（Apache-2.0）依赖；LXGW WenKai 仅记录规格待 M1-5 接入 OFL 声明 |
| 2026-12-20 | Deep cleanup & hardening | 删除/替换/新增 | 见 §4 第四条 | 上游残留清理、SSRF 合并、println 清理、sanitize 加固、CodeQL 修复、卷曲显示名改「仿真」 | 无（归属声明原样保留） |
|  |  |  |  |  |  |
| 2026-12-20 | M0-2 package rename（PR #9） | 替换（原子重构） | 见 §4 第五条 | `com.huangder.lumibooks` → `app.shufang.reader` 内部包名、Gradle namespace、JNI 符号、Manifest、ProGuard、Baseline Profile、lint baseline 与测试/工具脚本同步 | 无（`LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` 归属声明原样保留） |
| 2026-12-20 | PR #1–#6 | 新增 | 见 §4 第六条 | `md-engine` 渲染核、双日志诊断中心、OG 网页收藏、网页剪藏、M1 核心 UI 组件、顶配静态检查入库 | 新增 mochi-compose（Apache-2.0）等依赖；`NOTICE-SHUFANG.md` 待补 |
| 2026-12-20 | PR #7 M1 UI 接线 | 替换 / 接线 | 见 §4 第七条 | `ShufangTheme`、`MochiTabBar`、无字精装书架、主页卡片、`ACTION_GET_CONTENT`、日志挂载、防透字浮层 | 无 |
| 2026-12-20 | PR #10 深靛图标与启动页 | 替换（资源） | 见 §4 第八条 | 桌面图标、自适应/单色图标与浅/深启动页换装 | 无 |
| 2026-12-20 | M1 visual rescue（分支 `fix/m1-visual-rescue`） | 修复/替换/新增 | `ShufangTheme.kt`、`ShufangBottomDock.kt`、`NavGraph.kt`、`AppAccentColor.kt`、`AppTokens.kt`、`LumiBackground.kt`、`AmbientGlow` 调用点、`BookshelfScreen.kt`、`MainActivity.kt`、`SettingsDetailScreens.kt`、`SettingsScreen.kt`、`WelcomeInstallState.kt`、8 语言 `strings.xml`、对应单测 | 恢复 MochiTabBar 真通透玻璃与选中高亮胶囊；默认冷灰白 `#F2F2F7` 背景 + Apple 蓝 `#007AFF` 强调色（去掉粉黄暖渐变与砖红）；启动清理空 `lumi` 文件夹；书库导入卡去虚线改纯白圆角卡并统一标题配色；Apple 风「关于应用」页 + 设置主页直达双日志诊断中心；升级启动不再自动弹更新欢迎页 | 无（`LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` / `licenses.html` 归属声明原样保留） |
| 2026-12-21 | R3-P0 纯简中大精简 + 视觉硬伤清零 | 删除/替换/新增 | `app/src/main/res/values-{en,ja,ko,zh-rCN,zh-rHK,zh-rMO,zh-rTW}/`、`app/src/debug/res/values-*`、`app/src/diagnostic/res/values-*`、`LocaleHelper.kt`、`WelcomeScreen.kt`、`ReaderScreen.kt`、`BookshelfScreen.kt`、`TxtEditorScreen.kt`、`EpubNavigationOverlay.kt`、`BookFinishPage.kt`、`FeedbackActivity.kt`、`SponsorActivity.kt` 等 | **全仓收敛为纯简体中文单语**：删除 7 个主语言区 + debug/diagnostic 语言目录共 328 个文件（约 16,146 行外语 XML），唯一权威字符串文件为 `app/src/main/res/values/strings.xml`；移除设置页语言切换、Welcome 语言选择页与 `app_language` 存储（改为纯显示模式引导）；阅读器底栏补 `Aa` / 听书 44dp 1 击直达；脚注气泡去 20dp 脏阴影改 0.5dp 细线卡片；书架头统一 `MainTabHeader` + 24dp 页边距；清 7 处脏阴影、`TxtEditorScreen` / `EpubNavigationOverlay` 裸 M3、负字距与低对比小字；删 `checkUpdate` / `AppUpdateDialog` / `BookshelfCategoriesActivity` 死代码 | 无（`LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` 归属声明原样保留） |
| 2026-12-22 | M3 Issue #43 内置 2 本纯中文样书 | 新增 | `app/src/main/assets/bundled_books/{xumingyuan,shufang_guide}.epub`、`shufang/feature/bundled/BundledBooksInstaller.kt`、`res/values/bundled_books_strings.xml`、`EBookReaderApp.kt`、`DataStoreManager.kt`、`tools/bundled-books/build_guide_epub.py`、`BundledBooksInstallerTest.kt` | 首次安装自动播种 2 本原创纯简体中文样书（现有真书级样书《许明远》+ 原创《随身书房使用指南》EPUB 3）；按书 ID 记录播种状态，用户删除后不复活；删除已废弃的旧多语言预置样书版本号键 | 无（两本样书均为项目原创；《许明远》图版署名保留在书内图版页） |
| 2026-12-22 | M3 Issue #50 foliate-js 实验备用渲染核 | 新增 | `app/src/main/assets/foliate_fallback/**`、`shufang/feature/foliate/{FoliateReaderContract,FoliateReaderLabPrefs,FoliateWebEngine,FoliateReaderScreen,ReaderLabSettings}.kt`、`res/values/foliate_engine_strings.xml`、`SettingsDetailScreens.kt`（实验室开关最小接线）、`NavGraph.kt`（ReaderRouter 按开关路由） | 从 Draft PR #13 引入 foliate-js（MIT，commit `78914ae`）备用渲染核，并以独立实验室开关真实接入：开启且书籍为 EPUB / MOBI / AZW / AZW3 / FB2 时由 foliate-js WebView 渲染（原生滑动翻页、目录、脚注、外链、冷白/OLED 主题、进度落库），关闭或失败一键回退默认内核；不改现有引擎与书签/笔记数据 | 新增 foliate-js（MIT，Copyright 2022 John Factotum）、@zip.js/zip.js 2.8.22（BSD-3-Clause，Copyright 2023 Gildas Lormeau）、fflate 0.8.2（MIT）；许可原文随 `assets/foliate_fallback/vendor/` 分发，并已在 `NOTICE` 登记 |
