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
| `applicationId` | `com.huangder.lumibooks` | `app.shufang.reader`（M0 落实） |
| `namespace` | `com.huangder.lumibooks` | 保留 `com.huangder.lumibooks`（减少无意义 diff，关于页署名来源） |
| 商标/图标/宣传素材 | Lumi | 不使用上游商标；M0 更换图标与启动页，删除 Lumi 品牌文案 |
| 关于页署名 | — | 将注明「基于 Lumi_Books（Copyright 2026 Huangder，Apache License 2.0）的合规二改」 |

> **当前阶段说明**：截至 2026-12-20 的「合规基线导入」阶段，上述品牌变更**仅完成规划与文档落盘**；`app/build.gradle.kts` 中的 `applicationId` 等源码仍是上游原值，将于 M0 统一修改并在此逐条登记。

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
- `SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`：签名说明文件明确写明 alias 与密码**不在**该签名文件包内，尚未配置，需由密钥持有人另行提供后写入 Secrets。**任何口令、别名值均未写入仓库或日志。**

### 待执行（M0 里程碑，尚未发生）

- `applicationId` 改为 `app.shufang.reader`、App 名「随身书房」、更换图标与启动页品牌。
- 按四象限删除 MinerU / backdrop / haze / LiquidGlass / 原生 Markdown / 老格式 / `premiumEdition` 门控，并 grep 零残留。
- 新增 `NOTICE-SHUFANG.md` 登记新增第三方依赖（mochi-compose、foliate-js、PDF.js、marked、KaTeX、Pele、highlight.js、DOMPurify、mammoth、JSZip 等）及许可全文。
- 接入 `./gradlew lint test` 到 `ci.yml` 的静态检查门禁；实现 `release.yml` 的签名配置读取 4 个 Secrets 并产出 release APK。

## 5. 后续改动记录模板

后续每次改动上游文件或新增/删除功能，请在下表追加一行（或在对应里程碑章节展开）：

| 日期 | 里程碑/PR | 改动类型（复用/替换/删除/新增） | 文件或目录 | 改动摘要与原因 | 涉及许可证/署名的变化 |
|---|---|---|---|---|---|
| 2026-12-20 | Baseline | 新增/替换/删除（文档与 CI） | 见 §4 | 仓库初始化与合规基线 | 无（`LICENSE` / `NOTICE` / `NOTICE.txt` 原样保留） |
|  |  |  |  |  |  |
