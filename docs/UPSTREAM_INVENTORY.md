# 上游源码真实地基普查（UPSTREAM_INVENTORY）

> 轨道 H · 2026-12-20 · **只读普查，未改动任何主仓代码**（写入范围仅 `/workspace/shufang-modules/UPSTREAM_INVENTORY.md`）
> 普查对象：`/workspace/shufang-reader/app/src/main/java`（911 个 `.kt`、259,630 行；另有 641 个测试 `.kt`）、`app/src/main/java/com/huangder/lumibooks/**`、`AndroidManifest.xml`、`app/build.gradle.kts`、`settings.gradle.kts`、`third_party/**`。
> 方法：逐文件读类声明 / 方法签名 / 头部注释 / 关键实现，按 grep 证据统计，**不靠文件名猜**。

---

## 0. 红绿灯总表（一页看全 · 先看这里再动手）

图例：✅ = 上游已完整可用；🟡 = 半成品 / 边界明确需补；🔴 = 上游没有；⛔ = 已拍板废弃替换。

| # | 功能域 | 上游状态 | 真实核心路径 | 决策 | 绝不重复造轮子提示 |
|---|---|---|---|---|---|
| 1 | 书籍导入管线（格式识别/去重/复制/封面/入库/文件夹归位） | ✅ | `ui/home/BookImportPipeline.kt`、`util/parser/BookParserFactory.kt`、`util/FileUtils.kt`、`ui/home/ImportBooksSheet.kt` | **直接复用** | 不要另写导入/去重/封面/元数据回退；`.zip`/`.html` 迷你应用只在 pipeline 前加分支（M2-3） |
| 2 | 格式支持（EPUB/PDF/TXT/MD/CBZ/MOBI/AZW/AZW3/DOCX/DOC） | ✅ | `util/parser/{Epub,Txt,Pdf,Markdown,Cbz,Kindle,Mobi,Word}Parser.kt`、`util/word/**`、`util/kindle/**`+`cpp/kindle_core.c` | **直接复用** | 无 RTF/CBR/MHTML；`DOC` 仍由 `WordConverter.doc()`（POI HWPF）支持，M0 要删得连分支一起删 |
| 3 | 外部 Intent 入口（`ACTION_VIEW`/`SEND`/`SEND_MULTIPLE`） | ✅ | `AndroidManifest.xml:245-341`、`MainActivity.kt:131-165, 321, 584`、`ExternalImportChoiceDialog` | **直接复用** | 文件分享已接；`text/plain` 纯链接分享上游不解析（轨道 B 补增量，别改坏文件分享路径） |
| 4 | SAF 授权目录免复制直读 + 持久授权 | ✅ | `util/AuthorizedStorageManager.kt`、`util/BookFileAccess.kt`、`util/AuthorizedFolderSnapshot*.kt`、`ui/home/AuthorizedFolder*.kt`、`NavGraph.kt:661,687` | **直接复用** | 直读/镜像缓存/目录树扫描/重命名移动/跨树复制已实现；Markdown 原位写回才是缺口（M2-4） |
| 5 | EPUB/MOBI/DOCX WebView 渲染引擎（书版原排版 + 双模式） | ✅ | `util/parser/EpubParser.kt`(3714)、`util/epub/EpubRenderSession.kt`、`util/epub/EpubDocumentTransformer.kt`(6482, `window.LumiReader`)、`ui/reader/EpubWebViewReader.kt`(4717)、`EpubPageTurnHost.kt`、`EpubSpreadReader.kt` | **直接复用**（书版原排版）+ **只换 UI 壳**（chrome） | `EpubRenderMode.BOOK_LAYOUT`(原版) / `READER_LAYOUT`(重排) 已双轨；`configureReader()` 注 CSS/JS，不要另搭 EPUB 引擎 |
| 6 | 分页/滚动/翻页动效（卷曲、滑动、淡入、波浪、滚动、E-Ink 硬切） | ✅ | `domain/model/ReaderPageTransition.kt`、`ui/reader/engine/{CurlPageAnim,PaperCurlGeometry,PaperCurlRenderer,PaperCurlShaderRenderer,SlidePageAnim,FadePageAnim,ScrollPageAnim,WavePageAnim,NoPageAnim}.kt`、`EpubPageTurnHost.kt` | **直接复用** | 卷曲是自研 paper-curl 仿真（含 API 33 RenderEffect Shader 路径），6 种动效都已接入 EPUB/重排/Markdown；别再造翻页动画 |
| 7 | TXT 引擎（编码探测/目录规则/快速打开/索引缓存/原位编辑） | ✅ | `util/parser/TxtParser.kt`(2214)、`util/parser/TxtTocRules.kt`(714, LUMI/LEGADO 方言)、`ui/reader/engine/ReadView.kt`(4047)、`ui/reader/TxtEditor*.kt`、`TxtEditOperations.kt` | **直接复用** | 目录规则解析器、UTF-8/GBK 探测、TXT 写回 SAF 都已存在 |
| 8 | 标注/笔记/书签/高亮规则/划词菜单/摘录卡片 | ✅ | `data/local/entity/{Note,Bookmark,AnnotationTag}Entity.kt`、`highlight/**`(RE2J 规则扫描/物化)、`SelectionMenuSettings.kt`(9 动作)、`ReaderScreen.kt`、`ui/bookshelf/BookNotes*`、`AnnotationFeed*`、`ui/excerpt/**` | **直接复用** | 9 个划词动作（含 REPLACE）与规则高亮引擎都是现成的，别重写选字/笔记数据层 |
| 9 | 脚注弹窗 / 目录 / 全书搜索 | ✅ | `EpubParser.isFootnoteHref/resolveFootnoteText`、`EpubWebViewReader`(JS footnote popover)、`ReaderScreen.kt` `ReaderFootnoteBubble`、`EpubTextSearch.kt`、`BookTextSearch.kt`、`TocFolding.kt` | **直接复用** | 轨道 D/F 的脚注点击应复用 `ReaderFootnoteBubble`，不要再做一张脚注卡 |
| 10 | TTS 听书（系统 TTS + 外部流式 TTS + 后台服务 + 悬浮字幕 + 全屏播放器） | ✅ | `tts/**`(32 文件：`TtsController` 2342、`TtsEngine`、`ExternalTtsEngine`、`TtsTextExtractor`)、`service/TtsForegroundService.kt`、`FloatingSubtitle*`、`ui/reader/FullScreenTts*`、`ui/listening/**` | **直接复用** | 已支持 MIMO_CHAT / OPENAI_SPEECH 两协议 24kHz PCM 流式、睡眠定时、自动翻页、PDF 页级 TTS；只换面板外观 |
| 11 | PDF 原版栅格渲染（切片/清晰度/页模式/双页/CBZ 同引擎/批注画布） | ✅ | `ui/reader/RasterReaderScreen.kt`(5166)、`RasterRenderSession.kt`、`RasterPageDecodePolicy.kt`、`PdfTileLayer.kt`、`PdfPageMode.kt`、`ui/reader/Cbz*`、`util/parser/Cbz*` | **直接复用** + **只换 UI 壳** | 768px 瓦片按需分配、NORMAL/HIGH/NATIVE 超采样、竖滚/竖翻/横翻三模式、RTL 漫画都已实现；`PdfPageMode` 已持久化 |
| 12 | PDF 文本层（文本提取/定位/划词/手写批注/目录/搜索） | ✅（重排除外） | `pdfconversion/{PdfTextExtractor,PdfConversionWorker,PdfConversionManager}`、`ui/reader/{PdfTextPage,PdfTextSession,PdfTextAnnotations,PdfTextSelectionActions,PdfOutline,PdfInkStroke}.kt` | **直接复用**；书级重排 **增量补缺口** | 逐字 glyph + quad + 旋转坐标 + locator v1 + 手写三工具（笔/荧光/橡皮）+ 大纲 + 跨页搜索已存在；**无插图/矢量图提取、无书级重排**（M1-9 在 `PdfTextSession` 之上加层，不要另写 PDF 解析器） |
| 13 | Markdown 阅读（上游：纯原生 TextView/Spannable + RecyclerView） | 🟡 可读但目标要换渲染核 | `util/parser/MarkdownParser.kt`、`util/markdown/native/{MarkdownDocument,MarkdownBlockSource,MarkdownPageProvider}.kt`、`ui/reader/MarkdownNativeReader.kt`(1676)、`util/markdown/{MarkdownSnapshotStore,MarkdownUpdateManager,MarkdownLocatorMigration}.kt` | **废弃替换渲染层**（M1-7 md-engine）；**导入/快照/定位迁移直接复用** | 上游已是原生渲染：CommonMark+扩展+JLatexMath 数学+Markwon+Prism4j 代码高亮+脚注+目录+连续滚动+标注/TTS；**没有** Mermaid/KaTeX/Callout/分块水合/空间锚点；别重写 `MarkdownSnapshotStore` 或 frontmatter 解析 |
| 14 | 字体管理（远程字体 + 本地 `.ttf/.otf/.ttc/.woff2` 导入 + 可变字重） | ✅ | `util/FontDownloadManager.kt`、`util/ReaderFontFileFormat.kt`、`CustomFontPreset.kt`、`ReaderViewModel.importFont`(4235)、`engine/{ReaderFileFonts,ReaderTypefaceResolver,ReaderVariableFonts}.kt`、`EpubReaderFontResolver.kt` | **直接复用** + 小增量 | 管路在，但 `FontDownloadManager` 只认 `app-config.json` 的 `fonts` 段（当前该文件不存在 → `ensure()` 恒 null）且白名单只放 `raw.githubusercontent.com`/`cdn.jsdelivr.net`；接霞鹜文楷要补配置或扩白名单+校验 SHA-256 |
| 15 | 主题色板 / 阅读主题套件 / 动态取色 / 自定义背景 | ✅ | `ui/theme/**`（`Theme.kt` 含 M3 dynamicColor 开关）、`AppAccentColor.kt`、`ReaderThemeSuite.kt`、`ReaderBackgroundPreset.kt`、`ReaderBackgroundImageProcessor.kt`、`HighlightPalette.kt`、`CoverThemeColor.kt`、`ReaderViewModel.kt:2791`(Palette) | **只换 UI 壳**（Token→`ShufangTheme`） | 色彩派生/对比度算法/书级主题套件/背景图模糊/封面色提取都已存在；`ShufangTheme` 目前**零页面接入**（mochi 只在 `shufang/design/ShufangTheme.kt` 出现 5 处） |
| 16 | 书架（列表/网格/紧凑网格/CoverFlow/书脊/Tiles、排序、文件夹、标签分组、搜索、封面裁剪、导出、书评） | ✅ | `ui/bookshelf/BookshelfScreen.kt`(4005)、`CoverFlow*.kt`(10)、`spine/*`(7)、`tiles/*`(2)、`BookSorting.kt`、`BookshelfBookFilters.kt`、`BookshelfFolderHierarchy.kt`、`BookshelfSearchOverlay.kt`、`CoverSearch*`、`BookDetailsActivity.kt`、`BookExport*`、`BookNotes*` | **直接复用** + **只换 UI 壳**（默认 2 列无字+精装皮层） | 书脊布局（直立/斜靠/平放 + 拖拽回弹）、3D CoverFlow、自定义排序、文件夹层级全在；`Tiles` 是官方版专属（OSS 回退 Grid） |
| 17 | 主页 / 继续阅读 / 阅读目标 / 连胜 / 统计 / 阅读日志 / 小组件 | ✅ | `ui/home/{HomeScreen,HomeViewModel,HomeReadingOverview,ContinueReadingCardFrame,RecentBooksRow,ReadingGoalSheet,ReadingStreakCalculator}.kt`、`reading/{ReadingActivityTracker,ActivityTimeline}.kt`、`reading/journal/**`、`ui/statistics/**`、`widget/{ContinueReading,Quote}WidgetProvider.kt`、`ui/reader/finish/**` | **只换 UI 壳**（主页）+ **直接复用** | 阅读+听书时长双计、目标/连胜、周打卡、年阅读 Insights、可选阅读日志（同意+保留期）、两个桌面小组件、读完烟花页都已有 |
| 18 | 远端书库（OPDS 1.x + WebDAV 浏览/下载/云端书） | ✅ | `data/remote/{RemoteHttp,OpdsClient,OpdsFeedParser,WebdavLibraryClient,WebdavListingParser,RemoteDownloadManager,RemoteLibraryStore,RemoteCredentialStore,RemoteFileSniffer,RemoteBookFiles,RemoteBookMetadataReader}.kt`、`ui/home/remote/**`(16) | **直接复用** | `RemoteHttp` 有统一 OkHttp 基座、摘要/Basic 认证、大小上限、流式下载+SHA-256；**不是 SSRF 防护**（不拦内网） |
| 19 | WebDAV 同步（清单/冲突/进度/日志页/自动同步 Worker） | ✅ | `data/sync/WebdavSyncManager.kt`(2349)、`WebdavClient.kt`(934)、`SyncManifest.kt`、`WebdavContentIdentity.kt`、`WebdavPortableStateSync.kt`、`WebdavSyncWorker.kt`、`WebdavSyncLogStore.kt`、`ui/settings/WebdavLogScreen.kt` | **直接复用** | 含阅读进度冲突、便携状态（设置/标注标签/个人词典/主题资源）、最近同步可读日志+分享；别另写 WebDAV 客户端 |
| 20 | 本地备份/恢复/定时备份/旧版导入 | ✅ | `data/backup/{BackupArchiveManager,PortableSnapshotManager,PortableSnapshotMerger,PortableSnapshot,BackupSchedule,ScheduledBackupWorker,LegacyBackupImporter,AppThemeBackup}.kt` | **直接复用** | ZIP(manifest+SHA-256+Zip Slip 校验)、旧 SQLite 备份迁移、SAF 树定时备份（保留 3/7/14/永久）都在 |
| 21 | 诊断（上游=问题反馈打包会话） | 🟡 半成品 | `util/diagnostics/{DiagnosticModels,DefaultDiagnosticLogger,DefaultDiagnosticSessionManager,DiagnosticRedactor,StartupTrace}.kt`、`EBookReaderApp.kt:86,185-190`、`ui/settings/DiagnosticActivity.kt`(74 行)、`BuildConfig.DIAGNOSTIC_BUILD` | **增量补缺口**（轨道 C）+ **复用上游脱敏/入口** | 有内存环形日志(4000 条/2MB)、`last-crash.json`、问题会话 zip、脱敏盐 `filesDir/diagnostics/redaction.salt`；**没有**总开关/持久双通道/保留策略/OkHttp 拦截器/三格式导出/日志中心 UI → 全是 C 的范围 |
| 22 | 更新检查 / 远程配置 | 🟡 半成品 | `util/UpdateChecker.kt`（指向本仓 `docs/app-config.json`，**该文件目前不存在**）、`ui/components/{AppUpdateDialog,UpdateDownloadSheet}.kt`、`GitHubContributorsClient.kt` | **增量补缺口** | 代码直接复用；不补 `docs/app-config.json` 则更新检查恒空、远程字体恒 null |
| 23 | 词典 / 生词本 / 翻译 / 替换净化 / 隐藏书库 / 摘录 / 书评 / Space | ✅（保留可用） | `dictionary/**`、`vocabulary/**`、`translation/**`、`replacement/**`、`privacy/**`+`ui/privacy/**`、`ui/space/**`、`ui/excerpt/**`、`BookReview*` | **保留可用**（不阻塞主线） | 词典下载源 `assets/dictionaries/catalog.json` 仍指上游 Releases；`PremiumAccess` 在 OSS 恒 true |
| 24 | 实时折射玻璃 / 旧皮肤（`third_party:backdrop`、`haze`、`LiquidGlass*`、`LumiBackground`） | ⛔ 废弃替换 | 71 文件 `import com.kyant.backdrop`、4 文件 `import dev.chrisbanes.haze`、176 文件引用 `LiquidGlass`（22 个专属文件）、`third_party/backdrop`(28 kt) | **废弃替换**（M0-1） | 先改 71 个引用再删模块；`MiuixProgressiveBlurEffect` 也藏在 `third_party/backdrop` 里（`ProgressiveTopBlur.kt` 在用），别删漏编译 |
| 25 | 原生 Markdown 依赖（commonmark/markwon/prism4j/jlatexmath）与 legacy `MarkdownEpubView` | ⛔ 废弃替换（D 接管） | 仅 3 文件用：`util/markdown/MarkdownRenderer.kt`、`native/MarkdownDocument.kt`、`native/MarkdownBlockSource.kt`；`MarkdownEpubView.kt` 零引用 | **废弃替换**（随 D 合入） | 注意 `MarkdownSnapshotStore.createWithMetadata()` 调 `MarkdownNativeParser.inspect()`（commonmark）；删 commonmark 前要先换掉它（或用 D 的 frontmatter 解析） |
| 26 | MinerU / premiumEdition 门控 | ✅ MinerU 零残留；🟡 premiumEdition 残留 | 见 §8 | **直接复用现状 / 增量清理** | `premiumEdition` 只在 `app/build.gradle.kts`，`src/premium` 不存在 → OSS 恒真；`PREMIUM_EDITION` BuildConfig 字段无代码读取；`src/oss/OssAccess` 所有功能 `unlocked=true` |

---

## 1. 书籍导入与格式支持

### 1.1 格式清单与真实解析器（`BookFormat` + `BookParserFactory`）

`domain/model/Book.kt` 的 `BookFormat`：`EPUB, PDF, TXT, MOBI, CBZ, MARKDOWN, AZW, AZW3, DOCX, DOC`；扩展名表额外把 `md`→`MARKDOWN`、`mdpack`→`MARKDOWN`。**没有** RTF / CBR / MHTML / FB2 / DJVU。

| 格式 | 解析器（`util/parser/`） | 真实能力（读源码确认） |
|---|---|---|
| EPUB | `EpubParser.kt`(3714) + `util/epub/**`(22) | 元数据/封面/NCX+Nav 目录；按需加载章节；脚注识别+正文抽取（`isFootnoteHref`/`resolveFootnoteText`）；`EpubRenderMode.BOOK_LAYOUT`（WebView 书版）与 `READER_LAYOUT`（原生重排）；`EpubRenditionLayout.REFLOWABLE/PRE_PAGINATED`；`BookRenderSession`/`EpubRenderSession` 经 `WebViewAssetLoader` 提供章节/字体/背景 |
| PDF | `PdfParser.kt`(160) | 仅 `PdfRenderer` 逐页渲染成 JPEG（缓存 3 页）供旧文本路径；真正的 PDF 阅读走 `RasterReaderScreen`（见 §2） |
| TXT | `TxtParser.kt`(2214) | 编码探测（BOM/UTF-8/GBK 等，`TxtEncoding.kt`）、`TxtTocRules` LUMI/LEGADO 两方言（不执行第三方脚本）、快速打开索引缓存、`parseFastOpen`/`rebuildSemanticIndex`/`TxtIndexCoordinator`、`replaceChapterContent` 原位写回 |
| Markdown | `MarkdownParser.kt`(114) | 读 `MarkdownSnapshotStore` 快照（≤64MB），`MarkdownNativeParser` 解析成 `MarkdownDocument`（块/大纲/锚点/图片清单），磁盘对象缓存，`searchBook` 全文搜索（见 §3） |
| CBZ | `CbzParser.kt`(157)、`CbzArchive`、`CbzPageIndex`、`CbzComicInfo` | 图片页索引、`ComicInfo.xml`（含 Manga 方向→RTL）、按页计章；由栅格阅读器渲染 |
| MOBI/AZW/AZW3 | `KindleParser.kt`(122) → `KindleProbe` + `MobiParser.kt`(619) / `kindle_core.c`(JNI `lumi_kindle`) | 探测是否 KF8/AZW3 重建：需要重建则原生 libmobi 重建为 EPUB 再交 `EpubParser`；否则 `MobiParser` 直接渲染（`MobiRenderSession`）；失败原因有本地化枚举 |
| DOCX / DOC | `WordParser.kt`(47) → `util/word/WordConverter.kt`（`third_party:word-converters`：mammoth 1.13 + POI 5.5.1 HWPF） | 转成缓存 EPUB → 交 `EpubParser`；上限 64MB 源/128MB 展开/4096 条目；加密/旧格式报错本地化；`WordEpubCache` 最多缓存 3 本 |

### 1.2 导入管线（`BookImportPipeline.kt` 291 行）

`BookImportPipeline.import(context, documents, copyIntoApp, targetFolderId, groupByAuthorizedSource, inheritHighlightSwitches)`：
- 去重三级：`sourceDocumentKey`（SAF `documentKey`）→ 内容 `sha256`（`AuthorizedStorageManager.sha256`）→ 云端书匹配（`findCloudBookForImport`）；首次缺哈希时 `repairMissingSourceHashes` 回填。
- `copyIntoApp=true`：`FileUtils.copyFileToInternal` / `moveFileToInternal`（下载临时文件）；`false`：直接保留 `content://` URI（SAF 免复制直读）。Markdown 一律先 `MarkdownSnapshotStore.createWithMetadata` 做不可变快照。
- 封面：`parser.extractCoverPath`，失败时用 `fallbackCoverPath` 快照进 `files/covers/`。
- 元数据：`readEmbeddedBookMetadata`（各格式内嵌/文件名 `BookFilenameMetadata`）+ 传入 title/author 覆盖。
- 入库：`insertExternalBook`/`insertBook`/`updateBook`；失败时回滚删书/删文件；按 `groupByAuthorizedSource` 归位文件夹。另有 `findExisting(...)` 供远端下载判重。
- 调用方：`HomeViewModel`（`copyIntoApp=true` 1063 行 / `false` 1090 行）、`RemoteDownloadManager` 等。

### 1.3 外部 Intent（`AndroidManifest.xml` + `MainActivity.kt`）

- Manifest 过滤器：`VIEW` 覆盖 PDF / EPUB / DOC+DOCX / text/plain+markdown / MOBI 系 / CBZ / 通配扩展名 `azw|azw3|cbz|doc|docx`（行 245-321）；`SEND` + `SEND_MULTIPLE` 覆盖全部上述 MIME（行 324-341）。
- `MainActivity.extractImportUris()`（131-165）：只收 `data`、`EXTRA_STREAM`、`ClipData` 的 URI；`onCreate`(约 799) 与 `onNewIntent`(282) 都走 `handleNavigationIntent` + `handleImportIntent`；有 `ExternalImportChoiceDialog`/`ExternalImportFolder` 处理"复制还是直读"。
- **注意**：`ACTION_SEND + text/plain` 的纯文本（网页链接）不会被 `extractImportUris` 取出——这是轨道 B 的增量接入点。

### 1.4 SAF 授权目录免复制直读

- `AuthorizedStorageManager`（312 行）：`scan(treeUri)` 广度遍历（目录/文档/最后修改/大小/documentKey，按 `FileUtils.bookImportName` 过滤可导入文件）、`createDirectory`、`rename`、`move`、`copyThenDelete`、`sha256`、`documentKey`、`treeRootUri`、`queryDisplayName/LastModified`。
- `BookFileAccess`：`openSeekable(location)` 对 `content://` 走 `ReaderCacheStore` 持久镜像或临时缓存（原因是部分 ROM 二次打开 `/proc/self/fd` 丢失 SAF 授权）；`openDescriptor` 供 `PdfRenderer`/PDFBox；写回 lease 供 TXT 原位保存。
- 授权入口：`NavGraph.kt:687` `OpenDocumentTree()`；`NavGraph.kt:661` `OpenMultipleDocuments()`；`AuthorizedFolderSnapshotStore` 把树快照缓存在私有目录（可重建，不参与同步/备份）。
- UI：`ui/home/AuthorizedFolderBooksScreen.kt`(1085) / `AuthorizedFolderTree.kt`(325) / `AuthorizedFolderBooksActivity`；`ui/settings/AuthorizedFoldersScreen/ViewModel/Activity`（持久授权列表/重命名/移除）。
- 缺口：**Markdown 原位写回**不存在（只有 TXT `replaceChapterContent` + Markdown 快照的 `sourceChanged()` 检测外部修改）；Markdown 编辑只有只读快照。

---

## 2. PDF 能力全景

| 能力 | 上游状态与真实实现 | 细节 / 证据 |
|---|---|---|
| 文本提取 `PdfTextExtractor` | ✅ `pdfconversion/PdfTextExtractor.kt`(243 行) | 用 PDFBox `PDDocument`+`PDFTextStripper`（`sortByPosition=true`，32MB 混合内存），逐页 `PdfTextReflowFormatter.reflow()`：去 CJK 间空格、行合并（英文句末/中文标点判断断段）、独立行识别（`第X章`/`Chapter`/项目符号/短编号）。产出 `output.txt`（`PdfConversionContract.outputFile` → `books/converted_pdf/<id>.txt`），判定 `MIN_MEANINGFUL_CHARACTERS=20` 不足抛 `NoPdfTextException`。另有 `extractPages(source, pageIndices)` 仅取指定页（书签导出用）。**这是 PDF→TXT 转换，不是书级重排。** |
| PDF→TXT 转换管线 | ✅ `PdfConversionWorker/Manager/Contract` | WorkManager 唯一任务 `pdf_text_conversion_<id>`；`PdfConversionEngine.LOCAL` 唯一引擎（MinerU 已清）；进度/完成前台通知；生成新书 `<id>__pdf_parsed`（格式 TXT，删除旧书/替换选项）；错误码 `no_text/encrypted/file_missing/storage/unknown`。 |
| 插图提取 | 🔴 无 | 全仓无 `PDImageXObject` / `getResources()` / `PDPageContentStream`。PDFBox 只用于文本、目录、文本坐标；页面图像只来自 `android.graphics.pdf.PdfRenderer` 栅格化整页。 |
| 原版切片 `PdfTileLayer` | ✅ `ui/reader/PdfTileLayer.kt`(141) | `PDF_TILE_SIZE=768`；`visiblePdfTiles(page, pageBounds, viewport, fullRatio, crop, fallbackWidth, mode)` 只分配可见瓦片；`PageRenderMode.NORMAL(1f)/HIGH(1.25f)/NATIVE(1.5f)` 超采样；含 `RasterHorizontalCrop`、缩放、锐化（`rememberSharpenedBitmap`）、`RenderResourcePool` 复用。 |
| 手写批注 `PdfInkStroke` | ✅ `ui/reader/PdfInkStroke.kt` + `RasterReaderScreen.PdfPageInkCanvas/PdfDocumentInkCanvas` | 工具 `PEN/HIGHLIGHTER/ERASER`；点坐标+颜色+宽度；持久化为 Note（类型 `PdfInkPenType`/`PdfInkHighlighterType`，JSON `PdfInkStrokeLocatorV1` 版本 1，page 局部坐标）；支持跨页笔画桥接、橡皮命中测试、简化点集；漫画 CBZ 也有同套 `EpubComicInk*` 笔迹。 |
| 划词 `PdfTextSelectionActions` | ✅ `PdfTextSelectionActions.kt`(177) + `PdfTextAnnotations.kt`(583) | `PdfTextAnnotationController`（selection/dragging/actionSheet/notes/editing/preview/flash；`menuState()` 产出 `SelectionState`）；`PdfPageTextLayer` 把 `PdfTextPage.glyphs` 的 quad 映射到画布，拖柄选字；支持动作集 `PdfSelectionSupportedActions` = 除 `REPLACE` 外的 8 个划词动作；含摘录 `ExcerptRequest`、词典 `DictionaryLookupRequest`、网页搜索、页内搜索弹层 `PdfSelectionActionSheets`+`searchPdfText`。 |
| 目录 `PdfOutline` | ✅ `PdfOutline.kt`(98) | `loadPdfOutline` 用 PDFBox `documentCatalog.documentOutline` 遍历（带 `visited` 防环、去空白、深度、`pageIndexFor` 解析目标页）；返回 `PdfOutlineEntry(title, depth, pageIndex)`；`RasterReaderScreen.PdfTocSheet/PdfOutlineList` 展示，另有用户书签 Sheet `PdfBookmarksSheet`。 |
| 搜索 | ✅ | `searchPdfText(session, pageCount, query)` 逐页取 `PdfTextPage.text` `indexOf(ignoreCase)`，返回 `ReaderViewModel.SearchResult`（chapterIndex=页码、charOffset、长度、上下文）；结果可跳页并选中 `locator(...)`。 |
| 页模式/清晰度切换 | ✅ | `PdfPageMode.VERTICAL_SCROLL / VERTICAL_PAGING / HORIZONTAL_PAGING`（持久化 key）；`PageRenderMode.NORMAL/HIGH/NATIVE`；栅格阅读器还有缩放锁定、切边/裁剪、图像调整（对比度/亮度/锐化，`RasterImageAdjustmentSheet`）、长按菜单、页面缩略图 `PdfThumbnailItem`、双击/边缘点击翻页、书签拉拽手势、PDF 目录胶囊、批注工具胶囊（`PdfAnnotationToolCapsule`）。 |
| PDF 文本层坐标模型 | ✅ `PdfTextPage.kt`(197) + `PdfTextSession.kt`(291) | `PdfPositionStripper : PDFTextStripper` 逐 glyph 取 `textMatrix/widthDirAdj/fontDescriptor` 计算 4 点 quad（处理旋转、竖排、cropBox）；`PdfTextPage` 有 `hit/snap/quads/locator`，`PdfTextLocator` JSON v1（page/start/end/fingerprint/digest/quote/quads）；`PdfTextSession` 独立 Mutex+PDFBox 文档缓存 3 页，文件指纹 SHA-256。 |
| 书级重排切换 | 🔴 无 | 只有"PDF→TXT 转换书"（纯文本、无标题层级/页眉页脚处理/跨页合行/插图回插）。M1-9 的新增应建立在 `PdfTextSession/PdfTextPage` glyph 之上。 |
| PDF TTS | ✅（页级） | `ui/reader/TtsPageSources.kt` `PdfTtsPageSource(pageCount, pageTextProvider)` 以页为章朗读；`ReaderViewModel:5489` 接入。 |
| 与原版阅读器的集成 | ✅ | `RasterReaderScreen`(5166) 同时服务 PDF 与 CBZ；页容器 `PdfPageItem/PdfPagerPage/PdfSpreadPage/PdfSpreadSlot`；签页/目录/批注/图像调色/转换胶囊（`PdfConversionCapsule`+`PdfConversionBottomSheet`）均在其中。 |

---

## 3. Markdown 能力全景

**结论先行：上游 `.md` 是 100% 原生渲染（不是 WebView、不是 HTML 管线）。** `MarkdownParser` 注释明写："Markdown reading never constructs an EPUB, DOM, HTML or a document-sized Spannable." 现场用 `TextView/Spannable`（`MarkwonBlockSource`）+ `RecyclerView` 虚拟化（`MarkdownNativeSurface`）。

### 3.1 数据管线（真实路径）

1. **导入**：`BookImportPipeline`（format=MARKDOWN）→ `MarkdownSnapshotStore.createWithMetadata()`：
   - 复制 `.md` 到 `books/markdown/<bookId>/<hash>/document.md`（≤64MB），`stage-*` 临时目录 + 原子改名 `commit`；
   - `MarkdownNativeParser.inspect(raw)` 读 title/author/outline/images；
   - 按相对路径把本地图片复制进 `assets/<relative>`（上限 5002 条 / 256MB，`MarkdownRenderer.safeRelativePath` 防 `..`/绝对路径/编码穿越；`missing` 不致命）；
   - 写 `manifest.json`：`version/sourceSha256/sourceSize/sourceLastModified/originalName/title/author/assets{path:sha256}`；
   - `sourceChanged()` 用 SHA-256 判断源文件变化；`MarkdownUpdateManager.migrateNative()` 处理 v3 locator 迁移（note/bookmark/进度 `MarkdownLocatorMigration`）。
2. **解析**：`MarkdownParser.parse()` → 读 `document.md` → `MarkdownNativeParser.parse()`（缓存 `cacheDir/markdown_native/<sha>-native-<version>.bin`，可中断）→ `MarkdownDocument(blocks, outline, toc, title, author, images)` + `headingOffsets`。
3. **渲染**：`MarkwonBlockSource.renderBlock(index, style)`（Mutex 串行，LruCache 24MB）：Markwon 渲染 → `SpannableStringBuilder` 复制 span → 手工加标题字号、hr `MarkdownRuleSpan`、首行缩进 `MarkdownParagraphIndentSpan`、引用 `QuoteSpan`、列表层级缩进、代码 `TypefaceSpan(monospace)` + Prism4j 语法着色（`LumiCodeGrammars` 自定义语法子集：comment/string/number/其他四色，跨围栏 `MarkdownCodeContext`）；数学 `MathNode` → `JLatexMathDrawable`（行内/块级，`JLatexMathAndroid.init`）；图片通过 Coil `ImageLoader` + `SvgDecoder` 从 `assets` 解析，缺失则 `MissingMarkdownImageSpan`；链接 `Link` span；表格 `TableBlock` 拆成 `MarkdownTableCell`（`StaticLayout` 列宽）；脚注 `FootnoteDefinition` 生成 outline 锚点 `footnote-<label>`。
4. **分页/滚动**：`MarkdownPageProvider` 按块的 `StaticLayout` 高度切页（`MarkdownPageFragment`/`MarkdownCellFragment`）；`MarkdownNativeReaderContent(continuous)` → `MarkdownNativeSurface`：`continuous=true` 时用 `RecyclerView + LinearLayoutManager + BlockAdapter` 连续滚动（`ReaderScreen.kt:3593` 固定传 `continuous = true`），非连续时用分页；带 `MarkdownPageTransition` 复用卷曲/波浪/滚动/滑动动画。
5. **交互**：选字与拖柄（`MarkdownTouchSession`、`MarkdownAnnotationTextView`、`markdownTextOffsetAt/markdownWordRange/markdownAnnotationAt`）、笔记/高亮/下划线 span 叠加（`MarkdownNativeReader` 接收 `notes`/`highlightRules`/`activeHighlightPalette`）、TTS 高亮与跟随（`ttsSentence`/`ttsFollowEnabled`）、外链、内链跳转（`resolveLink` 支持 `#anchor`）、脚注（`isFootnoteHref = href.startsWith("#footnote-")`，`resolveFootnoteText` 从块文本取）、书签、划词菜单、搜索（`searchBook` 全文 `indexOf` 返回 locator）、阅读进度 locator v3（`href="document.md"`）。`ReaderScreen.kt:3584-3610` 整段是 Markdown 入口。

### 3.2 特性矩阵（上游 vs 轨道 D md-engine）

| 特性 | 上游（原生） | 轨道 D md-engine（WebView） |
|---|---|---|
| 渲染载体 | Android `TextView`/`Spannable` + `RecyclerView` | System WebView + `marked 12.0.2` + `DOMPurify 3.5.1` |
| GFM 表格/删除线/任务清单/自动链接 | ✅ CommonMark `commonmark-ext-*` 0.24 | ✅ marked GFM |
| 脚注 | ✅ `FootnotesExtension` + 文末脚注块 + 锚点 | ✅ 自实现 `[^1]` + 引用顺序编号 |
| YAML frontmatter | ✅ `YamlFrontMatterExtension` / `YamlFrontMatterVisitor`（读 title/author） | ❌ 不解析（需 `markdownForReader()` 剥掉） |
| 数学公式 | 🟡 自写 `MathInlineFactory`（支持 `$…$` / `$$…$$` / `\(…\)` / `\[…\]`，带货币误判规避，16KB 上限；`JLatexMath` 渲染，能力有限） | ✅ KaTeX 0.19.1（行内/块级、代码区保护、货币误判规避） |
| 代码高亮 | 🟡 Prism4j + `LumiCodeGrammars`（17 个语言别名，comment/string/keyword/number 4 类 token，4 色） | ✅ highlight.js 11.13.0 common + 复制按钮 + 双主题 |
| Mermaid | 🔴 | ✅ Pele 1.13.0 → SVG + `onSvgTap` |
| Obsidian Callout | 🔴 | ✅ |
| 目录/TOC | ✅ 标题 outline 锚点 + `tocEntries` | ✅ `onToc` |
| 分块/流式渲染 | 🟡 `RecyclerView` 虚拟化 + 24MB span 缓存（整份先解析成 `MarkdownDocument`） | ✅ 首屏同步水合 2.4 屏，其余骨架占位懒水合（18.4 万字 352ms，4/362 块） |
| 连续滚动 | ✅ 已有（`continuous=true`） | ✅ 强制纯上下滚动 |
| 空间锚点（刻度轨/微字/章节线/跳回闪显） | 🔴 | ✅ 4 枚 |
| 选区/笔记/高亮/TTS/书签/搜索 | ✅ 全量原生打通 | ❌ 当前桥接只有脚注/外链/复制/跳转/灯箱（**接回上游能力是合入时最大缺口，见 §9**） |
| 内置编辑 | 🔴 只读快照（仅 TXT 有原位编辑） | 🔴 |
| 遗留死代码 | `util/markdown/MarkdownEpubView.kt`（HTML→EPUB DOM，**零引用**）；`MarkdownRenderer.render()` 仅单测用；`safeRelativePath()/slug()` 仍被快照与原生解析调用 | — |

---

## 4. 阅读器核与动效

### 4.1 EPUB / 重排双轨（`EpubRenderMode`：`BOOK_LAYOUT` / `READER_LAYOUT`）

- **书版原排版（BOOK_LAYOUT）**：`EpubWebViewReader.kt`(4717) `EpubContentWebView : WebView`（自定义 `onTouchEvent` 接 `WebViewSelectionHandles`，`evaluateJavascript` 拦截释放后回调）。
  - 章节由 `EpubRenderSession` 经 `WebViewAssetLoader`（`appassets.androidplatform.net`，路径 `/epub/<token>/`、`/reader-font/`、`/reader-background/`）供给；`EpubDocumentTransformer`（6482 行）用 Jsoup 清洗/改写 XHTML：注入 `READER_CSS`（约 510 行）+ `READER_SCRIPT`（6 段常量 `PART_1/1B/2/2B/3/3B` + 对齐脚本 ≈ 5500 行）→ `window.LumiReader` 提供 `goToPage/next/previous/currentPosition/paginationMeasurement/setViewportFrozen/dismissFootnote/goToFragment/setTtsFollowEnabled/cancelChapterTurn/finishChapterTurn/visibleText/repaginate/setTransition/moveSelectionHandle/setGlosses/setDictionarySelection/findText/clearSearchHighlight/...`。
  - 页转向：`EpubPageTurnHost.kt`(3969)（原生分页驱动，`curl/wave` 需要预渲染位图 `requiresEpubPreloadBitmap`，`slide/scroll` 走 live 内容；跨章/预载槽/角色提升）；`EpubSpreadReader.kt`(1702) 双页跨页（`EpubSpreadState`）；`EpubPreloadScheduler.kt` 预载相邻页；`EpubBackgroundPagination.kt` 后台分页；`EpubWebViewReaderOrientation.kt` 旋转重排。
  - 字体：`EpubReaderFontResolver.kt`（`rememberEpubRuleFonts`，内置字体/自定义字体/规则字体 → asset URL `@font-face`）。
- **阅读器重排（READER_LAYOUT）**：`ReadView.kt`(4047)（`PageAnimationSurface`/`FrameLayout`）+ `PageLayoutEngine.kt`(735) + `PageRenderer.kt` + `PageContentView.kt` + `JustifiedTextView.kt`(660) + `VerticalTextView.kt`(579) + `ReaderFileFonts/ReaderTypefaceResolver/ReaderVariableFonts`；TXT 同引擎。
- **动效**：`ReaderPageTransition` 枚举 7 值 `NONE/SLIDE/CONTINUOUS/VERTICAL_PAGING/FADE/CURL/WAVE`；引擎 `CurlPageAnim`(563)、`PaperCurlGeometry`（圆柱卷曲数学模型）、`PaperCurlMeshRenderer`、`PaperCurlShaderRenderer`（API 33+ `RenderNode`/shader）、`SlidePageAnim`(245)、`FadePageAnim`(210)、`ScrollPageAnim`(339)、`WavePageAnim`(250)、`NoPageAnim`（E-Ink 硬切）；`ReaderPageAnimationSettings` 每模式独立时长（curl 300..1200ms）；E-Ink 只允许 NONE/FADE/WAVE；竖排（`ReaderWritingMode.VERTICAL_RL`）把 continuous/scroll 降级为 slide。`EpubPageTurnHost:924-932`、`EpubSpreadReader:1136-1140`、`MarkdownPageTransition:47-50` 全部走这一套。
- **其它阅读核**：`ReaderScreen.kt`(14414 行) 是全 App 最大文件——四角布局 `ReaderCornerLayout`、可配置控制格 `ReaderControlGrid/Bindings`、音量键翻页 `ReaderVolumeKeyActions`、自动滚动/自动翻页、点击区、`BionicReadingFormatter`、`ReaderEnglishHyphenation`、`ReaderPunctuationCompression`（标点挤压）、`ReaderTextAlignmentFormatter`、主题面板 `ThemeSettingsSheet`、`TxtEditor*`、`ReaderStateSlices`、`ReaderOpeningSnapshot`、`ReadingActivityTracker` 计时。
- **书页装饰**：`ReaderSpreadBackground`、`ReaderGlossBridge/ReaderGlossPainter`、`CoverThemeColor`。

### 4.2 脚注 / 书签 / 笔记 / 高亮 / 划词 / 搜索

- 脚注：EPUB 由 `EpubParser` 预处理（`extractFootnoteElementText`、`stripFootnoteBodies`、`alignFootnoteReferences`…）+ JS `dismissFootnote` popover；连续/原生由 `ReaderScreen` `ReaderFootnoteBubble` + `ReaderFootnoteBubbleOverlay`（`footnoteBubble/renderedFootnote`）；`TocFolding` 折叠目录。
- 数据：`NoteEntity`（含 `type` = highlight/underline/note/ink、`origin`、`sourceRuleId`、`tagsJson`、`photoIds`、`isStale`、`bookProgress`、`syncId`、locator）、`BookmarkEntity`（有 `remark`、`tags`）、`AnnotationTagEntity`（标签可分组），全部 DAO + 同步 ID。`NotePhotos` 照片清理。
- 高亮规则：`highlight/**`（7 文件）`HighlightRuleMatcher`（RE2J 线性时间正则）、`HighlightRuleScanWorker`、`HighlightRuleMaterializer`、`DialogueQuoteMatcher`、`HighlightRuleImportPlanner/Codec`；`HighlightRuleEntities` 4 张表；规则可导入导出（`HighlightRuleImportResult`）。
- 划词菜单：`SelectionMenuAction` 9 项 `HIGHLIGHT/UNDERLINE/NOTE/DICTIONARY/EXCERPT/SEARCH/WEB_SEARCH/COPY/REPLACE` + `SelectionMenuSettings` 顺序/可见性；`SelectionMenuSettingsEditor`、`SelectionMenuSettingsScreen`；PDF 无 REPLACE。
- 搜索：`util/epub/EpubTextSearch.kt`、`BookTextSearch.kt`、`ReaderSearchNavigation`、`EpubSearchRequest/EpubLocatorRequest`（WebView JS 侧高亮）、`ReaderBookPages`。

### 4.3 TTS 听书（`tts/**` 32 文件 + `service/**` 9 文件）

- 引擎：`TtsEngine.kt`(1066，系统 `TextToSpeech`，`TtsEngineStatus`、locale 解析、异常类型)；`ExternalTtsEngine.kt`(484，流式 24kHz PCM16LE + 应用私有缓存 + 断点续播，懒建 HandlerThread 避免干扰系统 TTS)；`ExternalTtsHttpClient.kt`(395，`MIMO_CHAT` SSE 增量 + `OPENAI_SPEECH`，默认 `https://api.xiaomimimo.com/v1` `mimo-v2.5-tts` / `https://api.openai.com/v1` `gpt-4o-mini-tts`，可 `allowHttp` + 同意版本)；`TtsPlaybackEngine` 双实现统一接口。
- 文本切分：`TtsTextExtractor.kt`(430，句/分句边界、`TtsPauseDuration` 标点停顿、`MAX_SENTENCE_LENGTH=200`、`MAX_CLAUSE_LENGTH=24`)。
- 会话：`TtsController.kt`(2342)：`start/pause/resume/stop/skip/skipChapter/switchSessionEngine/onPageVisible/seekTo/setAutoPageTurn/setSpeechRate/setPitch/setSleepTimer(2141)/cancelSleepTimer`、`TtsSubtitleFrame`、`TtsListeningPosition`、`ExternalTtsResumePosition`、断点恢复、`TtsStartChoice/ResumeChoice`。
- 页面源：`TtsPageSources.kt` 有 `PdfTtsPageSource`、`OriginalLayoutEpubTtsPageSource`（WebView 页文本）及连续模式 provider；`TtsPageContent/TtsPageSource` 接口。
- 后台与外观：`service/TtsForegroundService`（媒体会话通知）、`TtsMediaButtons`、`TtsAudioFocus`、`FloatingSubtitleOverlayController/View`（悬浮字幕，需悬浮窗权限）、`ui/reader/FullScreenTtsActivity/Screen/ViewModel`、`ui/listening/ListeningMiniPlayer`、`ui/reader/{TtsStartDialog,TtsExitDialog,TtsPlayerPanel,TtsPauseMenu,ListeningResumePrompt}`、`tts/{FloatingSubtitleSettings,ListeningPageSettings,TtsHighlightStyle,ExternalPcmQueue,ExternalTtsAudioCache,ExternalTtsAudioPlayer}`。
- 设置的持久化：`TtsSettingsStore`（DataStore）。

### 4.4 其它阅读器功能

`BookOpenTransition` HERO/LOADING_PAGE（`ui/animation/BookReaderSharedTransition`…）；`ui/reader/finish/{BookFinishPage,FireworksOverlay,FireworkShow}`（读完庆祝页）；`ReaderStateSlices`/`ReaderOpeningSnapshot`/`ReaderOpenWorkGate`（打开性能门控）；`util/performance/{EpubTurnTrace,ReaderOpenPerformance,ReaderPageTurnPerformance,ReaderClassWarmup}`；`benchmark/**` + baseline profile。

---

## 5. 字体与主题

### 5.1 字体

- `util/FontDownloadManager.kt`(123)：
  - 配置来自 `UpdateChecker.fetchUpdateConfig()?.remoteFonts`（`docs/app-config.json` 的 `"fonts"` 段，字段 `key/version/sizeBytes/urls`）；`allowedHosts = {raw.githubusercontent.com, cdn.jsdelivr.net}`，只允许 https，流式下载 + 大小上限（`declaredLength` 与累加双检查），版本+长度一致即命中缓存 `filesDir/fonts/remote_<key>.ttf`，写 `dataStoreManager.remoteFontVersions`。
  - `DownloadedFonts.file/typeface/family/familyOrDefault` 供 Compose/TextView 读取。
  - **现状缺口**：`docs/app-config.json` 已被删（仅剩代码里 CONFIG_URL），所以 `ensure()` 当前恒返回 null；`ShufangFontCatalog` 里霞鹜文楷直链是 `github.com/lxgw/LxgwWenKai/releases/...`（重定向到 `objects.githubusercontent.com`，不在白名单），且需校验 SHA-256——M1-5 要扩展，不是直接可用。
- 本地导入字体：`ReaderViewModel.importFont`(4235) 从 URI 复制进内部存储，`ReaderFontFileFormat.detect()` 按魔数识别 `ttf/otf/ttc/woff/woff2`（拒绝伪造扩展名）；`CustomFontPreset(id,path,name)` + `CustomFontPresetCodec` JSON；`ReaderVariableFonts` 解析 OpenType `wght` 可变字重轴（`readerVariableWeightRange`）；`ReaderFileFonts` LruCache 8；`ReaderTypefaceResolver.resolveReaderTypeface` 统一所有渲染器；`EpubReaderFontResolver.rememberEpubRuleFonts` 给 WebView 注入 `@font-face`（内置字体资源/自定义/规则字体）；`ReaderSerifFontFamily` Compose 侧。
- 内置字体资源：`res/font`（系统宋/黑等；**没有霞鹜文楷**，未打包）；`ShufangFonts.kt` 仅记录规格（v1.530、25,928,940 字节、SHA-256、`bundledInApk=false`），**尚无下载实现**。

### 5.2 主题 / 取色 / 个性化

- `ui/theme/Theme.kt`(293)：`LightColorScheme/DarkColorScheme/EInkColorScheme`；`dynamicColor` 参数可选 Material You（`dynamicLightColorScheme/dynamicDarkColorScheme`，`eInk` 时禁用）；`AppTokens.kt`(216) 大量 CompositionLocal（明暗/主题变体/强调色/降低透明度/E-Ink/动效/卡片描边/封面进度等）；`AppAccentColor.kt` 自定义强调色（对比度 7:1 自动提亮、HCT/HLS 混合）；`AppSurfaceCustomization` 界面为官方版预留定制接口（OSS 不提供实现，`AppFontScale/AppShapes/AppShapeDrawing/AppPresentation/PageVisibility/LumiBackground*`）。
- 阅读主题：`ReaderThemeSettings`（`ReaderThemeSuite.kt` 633 行，书级 `ReaderThemeSuite` 套件、亮/暗双态、字号/字重/行高/字距/对齐/段距/首行缩进/四角边距/高亮与下划线微调）；预设 `day/night/sepia/green`（`ReaderPresetColors`）；自定义背景 `ReaderBackgroundPreset`（纯色或图片 + 模糊 `ReaderBackgroundImageProcessor`、`resolveImageSource`）；`ReaderPaperColor` 解析打开瞬间纸色；`ThemeSettingsSheet.kt`（超 4900 行，Aa 面板实现）。
- 取色：`Palette`（androidx）用于 `ui/components/AmbientGlow.kt:45`（封面环境光）与 `ReaderViewModel.kt:2791`（封面主题色）；`CoverThemeColor.extractCoverEdgeColor`（封面上下边缘取色 + 弱引用缓存）；`FolderCoverLuminance`。
- 高亮色板：`HighlightPalette`（6 槽命名色板 + codec）、`ReaderHighlightPalette/HighlightSwatches`。
- 书脊主题：`ui/bookshelf/spine/BookSpine.kt`（`spineFontFor` CJK 用 `SpineWenKai`，其他 `SpineSerif`；`SpineTitle` 旋转/水平排版；`spineShade`）。
- `shufang/design/ShufangTheme.kt`(375 行)：已建 `ShufangThemeMode{FOLLOW_SYSTEM,MORNING_WHITE,COOL_GRAY,OLED_BLACK}`、`ShufangPalette`、`ShufangThemeColors`、`LocalShufangThemeColors`、`ShufangGlassTokens`、`ShufangBookshelfTokens`、`shufangMochiColorScheme()`、`shufangTextStyles()`；根 `ShufangTheme` 包 `MochiTheme`。**目前全仓无任何页面 import `shufang.design`（0 处调用）**，仅 B 的 `WebBookmarkCard` 依赖它。

---

## 6. 书架与主页

### 6.1 书架（`ui/bookshelf/` 61 文件）

- 布局：`BookshelfLayout` 6 模式 `List(1)/Grid(2)/CompactGrid(3)/CoverFlow(4)/Spine(5)/Tiles(6)`（`displayed()` 在 `tilesAvailable=false` 时回退 Grid；`Tiles` 只在官方版有内容，OSS 下 `ui/bookshelf/tiles/` 只有 `TileLayoutEngine/TileShelfParams` 2 文件）。
  - 默认 UI：`BookshelfScreen.kt`(4005)、`BookshelfCollection`、`BookshelfListing`、`BookshelfBookFilters`、`BookshelfFolderHierarchy`、`BookshelfFolderSheets`、`BookshelfSearchOverlay`、`BookshelfFilter`；
  - CoverFlow：`CoverFlowBookshelf/Scene/Geometry/Materials/Atmosphere/FolderCards/Reorder/Scrollbar/State/Actions`(10)；
  - 书脊：`spine/{BookSpine,SpineBookshelf,SpineLayout,SpineDrop,SpineReorder,SpineShelfSession,SpineText}.kt`(7) — `SpinePose.Upright/Leaning/Flat`、木架行排布、拖拽/堆叠/回弹动效（`SpineDrop` 236ms）、竖排标题 `SpineText`；`SpineBookshelf.kt:190`。
  - 交互：`BookDragGesture`、`BookContextMenuOverlay/State`、`FolderContextMenuOverlay/State`、`LongPressBookEffect`、`CoverCropOverlay`、`CustomCoverSourceSheet`、`BookTagBottomSheet`、分类页 `BookshelfCategoriesActivity/BookshelfCategoryBooksActivity`、`ReadingMarkFilter`。
- 排序/分组：`ui/home/BookSorting.kt` `SortBy{LAST_READ,TITLE,AUTHOR,DATE_ADDED,CUSTOM}`（置顶优先、CUSTOM 用 `customOrder`）；文件夹（`FolderRepository`、`FolderPreviewPlanner`、`FolderNameValidator`）；标签与标签组（`TagEntity/TagGroupEntity/BookTagCrossRefEntity`、`TagManagementRepository`（部分操作受 `PremiumAccess` 门控，但 OSS 解锁）；标签筛选 `BookshelfBookFilters`、`TagPickerCatalog`）。
- 书籍详情与扩展：`BookDetailsActivity`、`BookMetadataRepairSheet/BookMetadataRepair`、`BookReviewActivity/BookReview`、`BookNotesActivity/Screen/ViewModel/ExportBuilder/Formatter`、`AnnotationFeed*`(4)、`BookExportAction/BookExportWriter`（导出笔记/标注）、`BookShareActivity/BookShareRenderer/ShareDocumentPreview`（书摘分享图，`BookShareStyle` SIMPLE/COVER/TICKET）、`Excerpt*`(8，摘录卡片渲染 `ExcerptRenderer/ExcerptPng/ExcerptTemplate/ExcerptTheme`)。
- 封面搜索：`CoverSearchActivity/Engine/ViewModel` —— 已内置 Bing/Baidu/Google 图片搜索与网页搜索 URL 构造（`CoverSearchEngine.buildImageSearchUrl/buildWebSearchUrl/queryFromUrl`），用内置 `WebView` 显示结果。
- 导航辅助：`WebdavSyncBanner`、`WebdavSyncStatusSheet`。

### 6.2 主页（`ui/home/` 34 文件 + `remote/` 16）

- `HomeScreen.kt`(1162)：`HomeHeader`、`ContinueReadingCard` + `ContinueReadingCardFrame`（继续阅读）、`RecentBooksRow`（之前读过）、`HomeReadingOverview`、`ReadingGoalCard` + `ArcProgressBar`（目标仪表）、`WeeklyCheckIn`（周打卡）、`BooksReadGrid`、`ImportHint`。
- `HomeViewModel.kt`(2701)：全部书库/统计/导入/目标状态；`ReadingGoalSheet.kt`（每日目标选择/自定义/今日与周视图）；`ReadingStreakCalculator.kt`（完成时长阈值判定连胜，今日未完成不清零）。
- 统计：`reading/ReadingActivityTracker.kt`（统一计时：阅读 + 听书双时长 `ActivityIncrement{readingDuration, listeningDuration}`、`ActivityTimeline`、`EditionActivityObserver`、定时落库）；`data/local/entity/ReadingRecordEntity`（bookId+date+deviceId 唯一，含 `listeningDuration`）；`domain/model/{ReadingStatistics,ReadingActivitySummary}`；`ui/statistics/`：`StatisticsScreen`(289)、`StatisticsViewModel`、`ReadingInsights.kt`(204：全部/周/月/年、`InsightsBook`、`PeriodComparison`、`annualBooksByMonth`)、`StatisticsCharts.kt`、`BookReadingArchive.kt`、`report/**`。
- 阅读日志（可选）：`reading/journal/**`（`ReadingJournalRecorder` 需用户同意才录、`ReadingJournalSettings` 保留期 MONTH/YEAR/NEVER + 同意版本、`JournalSessionMerger`、`JournalMilestoneDetector`、`ReadingJournalRepository`、`ReadingJournalRetentionPolicy`）；表 `ReadingJournalEventEntity`（session/finished/want_to_read）。
- 桌面小组件：`widget/ContinueReadingWidgetProvider.kt`(108)、`widget/QuoteWidgetProvider.kt`(171)（RemoteViews + 位图预算 `WidgetBitmapBudget` + `QuoteExcerptFormatter` + `WidgetProviderSupport` + `WidgetRefreshCoordinator` + `WidgetDiagnostics`）；Manifest 已注册 `APPWIDGET_UPDATE`。
- 欢迎/启动：`ui/welcome/**`(7，引导、功能故事、安装状态)、`ui/splash/**`(3，`SplashLaunchActivity`/`DirectLaunchActivity`/品牌启动时序)、`ui/brand/LumiDawn/LumiWordmark`（旧品牌，M0-5 换装）。

---

## 7. 网络、备份、同步与诊断

### 7.1 网络客户端（OkHttp 4.12.0，全部真实创建点）

| 位置 | 用途 / 特点 |
|---|---|
| `data/remote/RemoteHttp.kt`(370) | 远端书库共享基座：`baseClient`（UA、15s/60s 超时、跟随重定向、`OriginAuthenticator` 同源凭据）、Digest 认证 `HttpDigest`、`fetch`(带 maxBytes 限制，结构化 `RemoteErrorKind` 18 种)、`download`(流式 + SHA-256 + 进度 + 剩余空间检查)、`contentLength` |
| `data/sync/WebdavClient.kt`(934) | WebDAV：PROPFIND/GET/PUT/MKCOL/DELETE/MOVE（含重定向/重试/长写超时、`WebdavException`、`WebdavUploadResult/DownloadResult/ProbeResult`） |
| `data/remote/OpdsClient.kt`(84) + `OpdsFeedParser.kt` | OPDS 1.x Atom 目录解析（拒绝 OPDS2） |
| `data/remote/WebdavLibraryClient.kt`(146) + `WebdavListingParser.kt` | 只读 WebDAV 浏览目录 |
| `translation/TranslationHttpClient.kt`(130) | OpenAI 兼容 `/chat/completions` 翻译（https/`allowHttp` 校验、token store、`TranslationRepository/Session/Settings/ViewModel/Ui`） |
| `tts/ExternalTtsHttpClient.kt`(395) | 外部 TTS SSE 流（MIMO/OpenAI）、错误映射、token store |
| `dictionary/DictionaryRepository.kt` | 内置/网络词典下载与查询（`client` 15s 超时），`dictionary/**` 8 文件、`DictionaryPackageInstaller`、`DictionaryWorkers`、`DictionaryFilterPolicy`、个人词典 |
| `data/github/GitHubContributorsClient.kt`(67) | 贡献者列表（10s/15s 超时） |
| `ui/home/remote/RemoteLibrarySupport.kt:46` | 读取保存的客户端失败时 `OkHttpClient()` 兜底 |
| 其它 | `FontDownloadManager` 用 `HttpURLConnection`（**不走 OkHttp**，轨道 C 拦截器抓不到）；`util/UpdateChecker` 也用自己的请求实现（读 `app-config.json`，小时级缓存） |

### 7.2 远端书库（`data/remote/**` 12 + `ui/home/remote/**` 16）

`RemoteSource(WEBDAV/OPDS)`、`RemoteLibraryStore`（私有 JSON，不进 DataStore 同步）、`RemoteCredentialStore`（密码）、`RemoteDownloadManager`（`RemoteDestination.AppStorage/...`、`RemoteDownloadState`、进度/取消/空间检查）、`RemoteFileSniffer`（魔数判格式）、`RemoteBookFiles`（remoteDocumentKey）、`RemoteBookMetadataReader`（下载后补元数据/封面）、`ui/home/remote/*Screen/ViewModel/Activity`（远端书架/详情/表单/底部栏）。`LocalNetworkAccess.LocalNetworkTargetClassifier`（50 行）只做**本地网络权限提示**地址分类（`10/127/172.16-31/192.168/100.64-127/169.254`、IPv6 `fc00::/7`、mapped 等），不是拦截。

### 7.3 WebDAV 同步（`data/sync/**` 25 文件）

- `WebdavSyncManager.kt`(2349) 全量同步：`SyncResult`、`CloudBookDownloadResult`、阶段 `WebdavSyncPhase{PREPARING,MANIFEST,REMOTE_CHANGES,UPLOADING_BOOKS,BOOK_DATA,COMMIT,PORTABLE_STATE}`、`WebdavSyncTrigger{MANUAL,AUTO}`；`SyncManifest.kt`(298) 清单模型（`SyncFileEntry/SyncBookMetadata/SyncBookIdentity/DeletedBookEntry`、元数据/封面冲突裁决）；`WebdavContentIdentity.kt`(155) 内容身份与重复/变更体处理；`WebdavOpenBooks`、`WebdavBookIdentityStore`、`WebdavBookFileName`、`WebdavPortableStateSync`（设置便携状态）、`WebdavPersonalDictionary`、`WebdavReaderThemeAssets`、`WebdavAnnotationTags`、`WebdavSupersededCopies`、`WebdavManifestCommit`、`WebdavLocalBookState`、`ReadingProgressConflict`（阅读位置冲突时间戳判定）。
- 调度：`WebdavSyncWorker`(132) + `WebdavAutoSyncScheduler`；`WebdavSyncProgress`；`WebdavUrl/WebdavFailure/WebdavSyncUpgradeStore`。
- 同步日志：`WebdavSyncLogStore.kt`(139) 保存最近若干次完整同步的可读日志（`WebdavSyncRun/WebdavLogEntry`），`ui/settings/WebdavLogScreen.kt`(234) 展示+分享文本；UI 入口 `WebdavSettingsScreen`、`WebdavSyncBanner/StatusSheet`。
- 设置页：`WebdavSettingsScreen`、`WebdavLogScreen`、`ScheduledBackupSettings`。

### 7.4 本地备份

- `BackupArchiveManager.kt`(254)：ZIP 格式（`state.json` + 资源条目 + `manifest.json` 含 format/version/createdAt/appVersion/entries{path,size,sha256}）；写出时逐条校验源未变；恢复先校验大小/SHA-256/清单，`extractSafely` 防 Zip Slip/炸弹 + 最小剩余空间；无 manifest 时交 `LegacyBackupImporter` 迁移旧 SQLite 库。定时备份版本额外带整体 SHA-256（`createScheduled`）。
- `PortableSnapshotManager.kt`(744)：捕获/应用便携快照（书、文件夹、标签、规则、主题、自定义字体/背景、Space 照片等资源），`PortableSnapshotBundle/PortableAssetSource`；`PortableSnapshotMerger` 合并本地/远端（按 `updatedAt`，删除标记）；`PortableSnapshot.kt`(499) JSON 编解码（含 `PortablePreference/PortableReaderTheme/PortableTagCompatibility/PersonalDictionaryJson/SpacePhotoAssets`）。
- 定时备份：`BackupSchedule.kt`(150)（SAF 树、间隔分钟、保留 3/7/14/0=永久、`BackupOutcome`）、`ScheduledBackupWorker.kt`(54, HiltWorker 前台服务)、`ScheduledBackupFiles.kt`（清理旧归档）；`ui/settings/ScheduledBackupSettings.kt`。

### 7.5 诊断（上游现状）

- `util/diagnostics/DiagnosticModels.kt`(147)：`DiagnosticLevel`、`DiagnosticIssueType`(10 类：IMPORT/OPEN_BOOK/RENDER/PAGE_TURN/SELECTION/TTS/SYNC/BACKUP/WIDGET/OTHER，各带分类集合)、`DiagnosticEvent`、`DiagnosticSession`、`DiagnosticBundleRequest`、`DiagnosticLogger` 接口（`log/startSession/recordCrashSynchronously...`）、`DiagnosticSessionManager`、`DiagnosticLoggerRegistry`。
- `DefaultDiagnosticLogger.kt`(262)：进程内环形缓冲（默认 4000 条/2MB，diagnostic 构建 8000/8MB）、单值截断 256、持久 `active-session.json` 与 `last-crash.json`、崩溃同步落盘。
- `DefaultDiagnosticSessionManager.kt`(263) + `DiagnosticBundleBuilder`：按问题类型收集日志/设备信息打成诊断 zip（反馈用）。
- `DiagnosticRedactor.kt`(46)：盐文件 `filesDir/diagnostics/redaction.salt`（缺省自建 UUID），`hashIdentifier(v)=sha256("$salt:$v").take(16)`，`sanitize()` 规则（Bearer、`token|password|passwd|secret|api_key|cookie=…`、URL→`https://host/[REDACTED]`、路径→`[PATH]`、邮箱、IPv4）。
- `StartupTrace.kt`(138)：仅本地启动追踪记录（诊断构建开启）。
- 入口：`ui/settings/DiagnosticActivity.kt`(74 行，从 `FeedbackActivity.kt:173` 进入)；`EBookReaderApp.kt` 安装链式 `UncaughtExceptionHandler`（先 `recordCrashSynchronously` 再转发原 handler）；`ErrorHandler.installDiagnosticLogger`；构建类型 `diagnostic`（`BuildConfig.DIAGNOSTIC_BUILD=true`）。
- **上游没有**：总开关、持久化 NDJSON 双通道、保留策略（时间/大小 FIFO OR）、OkHttp 拦截器、JSON/TXT/MD 三格式导出、独立日志中心页面。这些全是轨道 C 的缺口。

### 7.6 更新检查 / 远程配置

- `util/UpdateChecker.kt`(422)：`CONFIG_URL = https://raw.githubusercontent.com/ook826092-cloud/shufang-reader/main/docs/app-config.json`；`Channel`、`remoteFonts: List<RemoteFontConfig>`、`RemoteNotice`、小时级缓存；`ui/components/AppUpdateDialog/UpdateDownloadSheet`（只留本仓 Releases）。
- **现状**：`docs/app-config.json` 不在仓库中（`ls docs` 无此文件）→ 更新检查恒空、`remoteFonts` 恒空；`assets/dictionaries/catalog.json` 仍指上游 Releases（DEVELOPMENT_PLAN 已登记）。

---

## 8. 安全与残留废弃项（含精确引用清单）

### 8.1 MinerU：已清干净 ✅

```
grep -rni "mineru" app third_party benchmark settings.gradle.kts build.gradle.kts  → 0 处
```
仓库内仅剩 `README.md` / `SHUFANG_MODIFICATIONS.md` / `UPSTREAM.md` / `docs/` 的文字表述（历史记录，不算代码残留）。`pdfconversion/PdfConversionEngine` 只剩 `LOCAL`。

### 8.2 `third_party:backdrop`（`com.kyant.backdrop`）：仍被 71 个主源码文件直接 import ⛔

- 模块：`third_party/backdrop/`（28 个 `.kt`，`namespace com.kyant.backdrop`，`settings.gradle.kts` include，`app/build.gradle.kts:251` `implementation(project(":third_party:backdrop"))`）。其中含改编自 compose-miuix-ui 的 `effects/ProgressiveBlur.kt`（`MiuixProgressiveBlurEffect`）。
- 主源码 `^import com.kyant.backdrop`：**71 个文件**（按包分组，完整文件名见附录 A）：
  - `MainActivity.kt`（1）
  - `dictionary/DictionaryUi.kt`（1）
  - `ui/reader` 15 + `ui/reader/finish` 1 = **16**
  - `ui/components` **16**（LiquidGlassSurface/Dialog/Switch/SegmentedControl、AnchoredLiquidGlassMenu、LiquidMenuOptics、LumiCardSurface、PillSlider、ProgressiveTopBlur、StatusGradient、GlassBitmapBackdrop、CollapsingPageScaffold、NotificationBanner、AnnotationTagSheet、SelectionMenuSettingsEditor、FloatingTabBar）
  - `ui/home` 5 + `ui/home/remote` 6 = **11**
  - `ui/settings` **8**
  - `ui/bookshelf` 6 + `ui/bookshelf/spine` 1 = **7**
  - `ui/navigation` **3**（HomeBottomBar、MainTabsPager、NavGraph）
  - 其余各 1：`ui/theme/LumiBackground`、`ui/statistics/StatisticsScreen`、`ui/space/LumiSpaceHome`、`ui/privacy/HiddenLibraryScreen`、`ui/listening/ListeningMiniPlayer`、`ui/excerpt/ExcerptActivity`、`ui/brand/LumiDawn`、`ui/bookshare/BookShareActivity`。
- 另外 `ui/components/ProgressiveTopBlur.kt` 直接使用 `MiuixProgressiveBlurEffect`、`ProgressiveBlurDirection`、`progressiveBlurFraction`（都在 backdrop 模块里）——删模块时必须同步改此文件。
- `ui/components/` 下 22 个 `*LiquidGlass*`/`*LiquidMenu*`/`AnchoredLiquidGlassMenu` 专属文件；全仓 `grep -rl LiquidGlass` = **176 个文件**（含导入、类型、设置项）。

### 8.3 `haze`：4 个文件直接 import `dev.chrisbanes.haze` ⛔

`app/build.gradle.kts:250` `implementation("dev.chrisbanes.haze:haze:1.1.1")`；直接引用（仅这 4 个）：
1. `ui/navigation/NavGraph.kt`（`HazeState`、`haze`）
2. `ui/navigation/HomeBottomBar.kt`（`HazeState`）
3. `ui/components/FloatingTabBar.kt`（`HazeState` 等）
4. `ui/listening/ListeningMiniPlayer.kt`（`HazeState`）
> 注：`ui/space/SpaceCardStack.kt` 里的 `Modifier.haze(...)` 是本地自绘扩展函数，与 haze 库无关。

### 8.4 `miuix`：主源码 0 个 import

- `grep "import.*miuix" app/src/main/java` = **0**。
- 仅存：`third_party/backdrop/.../ProgressiveBlur.kt`（Miuix 源码改编，`MiuixProgressiveBlurEffect`）被 `ui/components/ProgressiveTopBlur.kt` 使用；`ui/components/StatusGradient.kt:21` 与 `ui/settings/SettingsDetailScreens.kt:1726,1732` 为注释里的「miuix 复刻」字样。`mochi-compose` 列表里没有 miuix 依赖（`settings.gradle.kts` 只有 app / benchmark / third_party 3 个）。

### 8.5 `premiumEdition` 等闭源/门控残留 🟡

- `app/build.gradle.kts`：`val premiumEdition = !forceOss.get() && file("src/premium/java").isDirectory`（第 31 行），用于 buildDir 命名、`BuildConfig.PREMIUM_EDITION` 字段、sourceSet 选择、`noCompress += "tflite"`、`litert:1.4.2` 依赖（仅 `premiumEdition` 时）。`app/src/premium` **目录不存在** → `premiumEdition == false`（OSS 构建）。
- `PREMIUM_EDITION` 在主源码 **无任何读取**；`com.google.ai.edge.litert`/`tflite` 仅在 Gradle 条件分支，无源码引用。
- `edition/PremiumAccess.kt`（接口 `unlocked/isUnlocked/canAddRemoteSource/start`）+ `edition/EditionWidgetRefresh.kt`；OSS 实现 `app/src/oss/java/.../OssAccess.kt`：**`unlocked = MutableStateFlow(true)`、`isUnlocked() = true`、`canAddRemoteSource() = true`**（即公开版全部功能解锁）。`src/oss/java` 另有 `ExcerptEdition/ExcerptPreviewContent/BookShareEdition/EditionDictionaryImport/EditionActivityObserver/EditionAppThemeBackup/EditionUi` 7 个 stub。
- 23 个主源码文件引用 `PremiumAccess/isPremium/premiumOnly/unlocked`（`ExcerptViewModel/Preferences`、`LumiSpaceViewModel/Home`、`ComposerStickerSheet/SpaceComposerSheet`、`TagManagementRepository`、`VocabularyReaderViewModel`、`BookShareActivity/Renderer`、`HiddenLibrary*`、`EBookReaderApp`、`MainActivity`、`NavGraph`、`ReaderScreen`、`DataStoreManager`、`LumiEasterEgg`、`Settings*`、`LaunchThemeController` 等）——因为 `OssAccess` 恒真，这些门控在公开版实际不拦功能，**清理时不要顺手删掉被门控的功能代码**。
- `BookshelfLayout.Tiles(6)` 注释标"official edition only"，OSS 回退 Grid（`ui/bookshelf/tiles/` 仅 2 文件）。

### 8.6 原生 Markdown 依赖残留（随 D 合入清）⛔

- `org.commonmark:*`(0.24.0 及 6 个 extension)、`io.noties.markwon:core`、`io.noties:prism4j`、`ru.noties:jlatexmath-android` 只在 **3 个文件**中被 import：`util/markdown/MarkdownRenderer.kt`（commonmark + jsoup）、`util/markdown/native/MarkdownDocument.kt`（commonmark 扩展/节点 + `MathInlineFactory`）、`util/markdown/native/MarkdownBlockSource.kt`（Markwon + Prism4j + JLatexMath + coil-svg）。
- 关联未引用文件：`util/markdown/MarkdownEpubView.kt`（0 外部引用）；`MarkdownRenderer.render()` 仅 `app/src/test/.../MarkdownRendererTest.kt` 使用，但 `MarkdownRenderer.slug()/safeRelativePath()/STYLE` 仍被 `MarkdownSnapshotStore`、`native/MarkdownDocument`、`native/MarkdownBlockSource` 调用；`MarkdownSnapshotStore.createWithMetadata` 调 `MarkdownNativeParser.inspect`（commonmark；出 title/author/images）；`EmbeddedBookMetadata` 也调 `MarkdownNativeParser.inspect`。

### 8.7 其它值得登记的残留

- `Lumi*` 命名的源文件仍在：`ui/theme/LumiBackground.kt`、`LumiBackgroundGeometry.kt`、`ui/components/{LumiCardSurface,LumiControls,LumiMorphText,LumiTimePicker}.kt`、`ui/brand/{LumiDawn,LumiWordmark}.kt`、`ui/space/{LumiSpaceHome,LumiSpaceViewModel}.kt`、`ui/settings/LumiAboutHeader.kt`、`domain/model/LumiEasterEgg.kt`（M0-2 包重命名 / 换装时处理）。
- `dictionary` 的 `assets/dictionaries/catalog.json` 仍用上游 GitHub Releases 下载地址；`UpdateChecker.CONFIG_URL` 指向的本仓 `docs/app-config.json` 缺失。
- `ShufangTheme/ShufangFonts` 已加入但未被任何页面接入；`mochi-compose 0.6.6` 目前只被 `ShufangTheme.kt` 引用（5 处 import）。
- `data/local/entity/BookEntity.kt` 里还重复定义了一个 `enum class BookFormat`（与 `domain/model/Book.kt` 的同名但无 `fromExtension`/`isRasterPageFormat` 等）；改格式清单时两处都要看。

---

## 9. 与已完工 B/C/D/F 模块的重合检查（防双套实现）

### 9.1 总览

| 模块 | 与上游重合的类 / 文件 | 结论 | 合入时必须做的事 |
|---|---|---|---|
| **B** `og-cards` | `WebBookmarkCard.kt`（依赖 `ShufangTheme.colors/textStyles`、`MochiRoundedRectangle`）；无上游网页收藏功能 | **新增为主，无业务重合** | ① 卡片依赖的 `ShufangTheme` 已在主仓存在（`ShufangTheme.colors`/`LocalShufangThemeColors`/`MochiTheme.textStyles` 都有），可直接编译；② `Room` 迁移 33→34 与主仓 `AppDatabase version=33`（21 实体，`AppModule` 已注册 `MIGRATION_1_2..32_33`，数一下目前 addMigrations 到 33）一致；③ `SsrfGuard` 不要声称复用 `LocalNetworkTargetClassifier`（语义不同，它是权限提示分类器） |
| **B** `BingSearchHelper` | 上游 `ui/bookshelf/CoverSearchEngine.kt` 已有 `BING/BAIDU/GOOGLE` 的 `buildWebSearchUrl` / `buildImageSearchUrl` / `queryFromUrl` | **部分重合** | 保留 B 的 `cn.bing.com` + 400 字截断 + `%20` 编码（与 `CoverSearchEngine` 的 `www.bing.com`+`URLEncoder(+"+")` 细节不同）；**建议把两处收敛到一处**或至少互相调用，避免两套 Bing URL 规则；`CoverSearchEngine` 服务的是封面搜索 WebView，别删 |
| **C** `LogRedactor.kt` | 上游 `util/diagnostics/DiagnosticRedactor.kt`：同盐文件 `filesDir/diagnostics/redaction.salt`、同算法 `sha256("$salt:$value").take(16)`、同 `sanitize` 规则 | **重复实现（规则层面）** | 保留 C 的 `sanitizeUrl`/`redactHeaders`/`sanitizeBody`/`sanitizeStackTrace` 增量，但 `hashIdentifier`/基础 `sanitizeText` 必须与 `DiagnosticRedactor` 同源（直接委托或保留现有读同一盐文件的做法即可，勿另建盐）；测试里断言两处 hash 一致 |
| **C** `CrashAndErrorLogger.kt` | 上游 `EBookReaderApp.installDiagnosticExceptionHandler()` + `DefaultDiagnosticLogger.recordCrashSynchronously`（`last-crash.json`、内存环 4000 条/2MB）+ `ErrorHandler.installDiagnosticLogger` | **重复占用全局 UncaughtExceptionHandler** | 上游已有链式 handler；C 只应"再链一层"并严格保证：先写 C 日志 → 转发上游 → 上游再转发系统；**不能覆盖/丢掉上游**。建议 `DefaultDiagnosticLogger` 同步转发到 C 引擎（或按 C `INTEGRATION` §2 的顺序在 `installDiagnosticExceptionHandler()` 之后初始化）；`DiagnosticActivity`/`FeedbackActivity` 继续保留上游反馈打包功能 |
| **C** `NetworkLogInterceptor.kt` | 上游 **没有**任何 OkHttp `Interceptor`；但有 8 处客户端创建点 | **新增，需统一接线** | 给现有客户端统一挂拦截器：`RemoteHttp.baseClient`、`WebdavClient`、`TranslationHttpClient`、`ExternalTtsHttpClient`、`DictionaryRepository`、`GitHubContributorsClient`、`RemoteLibrarySupport` 兜底、`OpdsClient`/`WebdavLibraryClient`（复用 `RemoteHttp.clientFor` 即自动带上）；**`FontDownloadManager` 用 `HttpURLConnection`、`UpdateChecker` 非 OkHttp**，不会进网络日志，需知悉或改写 |
| **C** `LogCenterScreen.kt` / `LogCenter.kt` | 上游 `DiagnosticActivity`(74 行)、`DiagnosticModels.DiagnosticIssueType`、`ShufangPalette` 色值 | **UI 新增，可复用入口/色板** | 入口挂在 `FeedbackActivity` → `DiagnosticActivity` 旁；颜色可改读 `ShufangTheme.colors`（C 自带 `LogCenterPalette` 是重复色板，合入时二选一）；`StartupTrace` 可转发进 C 引擎 |
| **D** `md-engine.js/css/vendor` | 上游原生渲染：`MarkdownParser`+`MarkdownNativeParser`+`MarkwonBlockSource`+`MarkdownPageProvider`+`MarkdownNativeReader`（连续滚动/选区/笔记/TTS/搜索/书签全已通） | **有意替换渲染层，但不要重造周边** | ① **直接复用** `MarkdownSnapshotStore`（导入快照、assets 沙箱复制、manifest/SHA-256、外部变更检测）与 `BookImportPipeline` 的 `MARKDOWN` 分支；② **直接复用** `MarkdownUpdateManager`/`MarkdownLocatorMigration`（旧 v1/v2 locator → v3 迁移）；③ frontmatter（title/author）可复用上游 `MarkdownNativeParser.inspect()` 或 `MarkdownRenderer`（其由 commonmark 驱动）；若删 commonmark，改用 D 的 frontmatter 解析并保证 F 的 6 键 frontmatter 兼容；④ 上游 `MarkdownNativeReader` 的选区/高亮笔记/TTS 跟随/书签/搜索在 D 的 WebView 侧目前**没有桥接**（D 的 JSBridge 只有脚注/外链/复制/跳转/图灯箱）——合入 M1-7 前必须补齐或明确降级，否则会丢上游整套标注/朗读能力；⑤ 脚注面板直接复用 `ReaderScreen` 的 `ReaderFootnoteBubble`/`ReaderFootnoteOverlay`；⑥ `MarkdownEpubView.kt` 可删（0 引用） |
| **D** `KaTeX/Pele/highlight.js/DOMPurify` | 上游 `JLatexMath`+`Prism4j`+`CommonMark` | **替换** | 切完 D 后再删依赖；删前处理 §8.6 的 `MarkdownNativeParser.inspect` 调用点（`MarkdownSnapshotStore`、`EmbeddedBookMetadata`）以及 `MarkdownRenderer.safeRelativePath/slug` 被复用之处 |
| **F** `WebClipSsrfGuard` | 与轨道 B `SsrfGuard` 规则表几乎逐条重复（两个模块各自一份） | **跨模块重复** | 合入后把 F 的 `WebClipSsrfGuard` 委托给 B 的 `SsrfGuard`（做一次失败枚举映射），或将公共规则抽成 shared；不要两份各自维护 IP 段表 |
| **F** `WebClipperService` 网络层 | 上游 `RemoteHttp`（统一 OkHttp 基座/大小限制/错误分类/流式下载+SHA256） | **部分能力重合** | F 的 5MB 硬上限、逐跳重定向校验、SSRF DNS 二次校验、字符集嗅探是上游没有的，保留；但 OkHttp 客户端应挂 C 拦截器，可复用上游 `RemoteErrorKind` 命名风格以便 UI 映射 |
| **F** `YamlFrontMatter` / `ClippedArticle.toMarkdown` | 上游 `YamlFrontMatterExtension`（commonmark 0.24，`MarkdownNativeParser.inspect`/`MarkdownRenderer`）已能解析 frontmatter 的 `title/author`；`MarkdownSnapshotStore` 能读 manifest 元数据 | **写入格式必须对齐** | F 固定 6 键双引号格式已被上游 commonmark 验证可读；入库直接走 `BookImportPipeline`（`BookFormat.MARKDOWN`）+ `MarkdownSnapshotStore`，**不要另写 Markdown 导入/快照**；给 D 的 md-engine 喂文本时才用 `markdownForReader()` 剥 frontmatter（D 不解析 frontmatter） |
| **F** `SafeFileName` / `ReadingTime` / `MarkdownConverter` / `readability_bridge.js` | 上游无对应（上游只有 `FileUtils` 基础文件名与 `MarkdownRenderer.safeRelativePath`） | **纯新增** | 保留；`safeRelativePath` 规则与 F 的 `assets/` 相对路径约定一致即可 |
| **B/F** `MochiBrowserSheet` | 上游无（库在 `mochi-compose:0.6.6`）；上游只有简单 `ui/settings/WebViewActivity.kt` 与 `CoverSearchActivity`（封面图搜 WebView） | **新增** | 不要动 `CoverSearchActivity` 的图片搜索 WebView（它是封面检索特化）；两模块共用同一个 `MochiBrowserState` 接线点 |

### 9.2 可直接复用上游组件清单（B/C/D/F 合入对照）

| 需要的能力 | 直接用的上游实现 | 不要写第二套 |
|---|---|---|
| 日志脱敏盐、hash、基础规则 | `util/diagnostics/DiagnosticRedactor.kt`（`filesDir/diagnostics/redaction.salt`、`hashIdentifier`、`sanitize`） | C `LogRedactor` 的另一套盐/算法 |
| 全局崩溃链、反馈会话 zip | `EBookReaderApp.kt:185`、`util/diagnostics/DefaultDiagnosticLogger`、`DefaultDiagnosticSessionManager` | 第二个覆盖式 `setDefaultUncaughtExceptionHandler` |
| OkHttp 复用/凭据/限流基座 | `data/remote/RemoteHttp.kt`（`baseClient`、`clientFor`、`fetch/download` 限额+取消+进度） | 又一套下载/大小限制 |
| 已保存 WebDAV 同步日志 UI | `data/sync/WebdavSyncLogStore.kt` + `ui/settings/WebdavLogScreen.kt`（这是同步日志，不是 C 的请求日志中心，两者并存别合并错） | — |
| 字体下载/导入 | `util/FontDownloadManager.kt` + `ReaderFontFileFormat.kt` + `CustomFontPreset.kt` + `ReaderViewModel.importFont` | 新 HTTP 字体下载器（给霞鹜文楷扩配置/白名单+SHA-256 校验即可） |
| PDF 文本/坐标/目录/批注 | `pdfconversion/PdfTextExtractor.kt`、`ui/reader/PdfTextSession/PdfTextPage/PdfTextAnnotations/PdfOutline/PdfInkStroke/PdfTextSelectionActions.kt` | 新 PDFBox 解析/新字形提取；M1-9 书级重排在它们之上加层 |
| PDF 栅格化/瓦片/页模式 | `RasterReaderScreen.kt`、`PdfTileLayer.kt`、`RasterRenderSession.kt`、`RasterPageDecodePolicy.kt`、`PdfPageMode.kt` | 新 PDF 渲染器 |
| Markdown 导入快照/定位迁移/元数据 | `util/markdown/MarkdownSnapshotStore.kt`、`MarkdownUpdateManager.kt`、`MarkdownLocatorMigration.kt`、`util/parser/MarkdownParser.kt` | 新 `.md` 导入/快照/定位 |
| Markdown 脚注气泡 | `ReaderScreen.kt` `ReaderFootnoteBubble` + `ReaderFootnoteBubbleOverlay` | D/F 的第三张脚注 UI |
| 文件选中/文件分享过滤器 | `AndroidManifest.xml:245-341`、`MainActivity.extractImportUris()` | 另写一套 intent-filter / 文件 URI 解析 |
| Web 搜索 URL 规则 | `ui/bookshelf/CoverSearchEngine.kt`（Bing/Baidu/Google） | 两套 Bing URL（合入时收敛） |
| 页面过渡/封面取色/主题数据模型 | `ReaderPageTransition`、`ReaderPageAnimationSettings`、`ShufangTheme`(已建)、`CoverThemeColor`、`Palette` 用法 | 新的翻页动画/封面取色/色板 |
| 阅读统计与目标计时 | `reading/ReadingActivityTracker.kt`、`ActivityTimeline.kt`、`ReadingRecordDao`、`ReadingStreakCalculator` | 新计时器/新目标表 |
| 本地备份/便携快照 | `data/backup/BackupArchiveManager.kt`、`PortableSnapshotManager.kt` | 新备份 zip 格式 |
| 截断/路径校验工具 | `FileUtils.kt`、`MarkdownRenderer.safeRelativePath`（若保留为小工具）、`AuthorizedStorageManager` | 重复的文件名/路径清洗 |

---

## 附录 A：71 个 `import com.kyant.backdrop` 文件完整清单（按包分组）

- **根**：`MainActivity.kt`
- **dictionary**：`DictionaryUi.kt`
- **ui/bookshare**：`BookShareActivity.kt`
- **ui/brand**：`LumiDawn.kt`
- **ui/excerpt**：`ExcerptActivity.kt`
- **ui/listening**：`ListeningMiniPlayer.kt`
- **ui/privacy**：`HiddenLibraryScreen.kt`
- **ui/statistics**：`StatisticsScreen.kt`
- **ui/theme**：`LumiBackground.kt`
- **ui/space**：`LumiSpaceHome.kt`
- **ui/navigation**：`HomeBottomBar.kt`、`MainTabsPager.kt`、`NavGraph.kt`
- **ui/bookshelf**：`AnnotationFeedScreen.kt`、`BookDetailsActivity.kt`、`BookNotesScreen.kt`、`BookReviewActivity.kt`、`BookshelfScreen.kt`、`CoverFlowBookshelf.kt`；**ui/bookshelf/spine**：`SpineBookshelf.kt`
- **ui/components**：`AnchoredLiquidGlassMenu.kt`、`AnnotationTagSheet.kt`、`CollapsingPageScaffold.kt`、`FloatingTabBar.kt`、`GlassBitmapBackdrop.kt`、`LiquidGlassDialog.kt`、`LiquidGlassSegmentedControl.kt`、`LiquidGlassSurface.kt`、`LiquidGlassSwitch.kt`、`LiquidMenuOptics.kt`、`LumiCardSurface.kt`、`NotificationBanner.kt`、`PillSlider.kt`、`ProgressiveTopBlur.kt`、`SelectionMenuSettingsEditor.kt`、`StatusGradient.kt`
- **ui/home**：`AuthorizedFolderBooksActivity.kt`、`AuthorizedFolderBooksScreen.kt`、`ContinueReadingCardFrame.kt`、`HomeScreen.kt`、`ImportBooksSheet.kt`；**ui/home/remote**：`RemoteBookDetailsScreen.kt`、`RemoteBottomBar.kt`、`RemoteBrowserScreen.kt`、`RemoteLibraryRoute.kt`、`RemoteSourceScreens.kt`、`RemoteThemedContent.kt`
- **ui/reader**：`EpubComicSwitchDialog.kt`、`HighlightRulesSheet.kt`、`ListeningResumePrompt.kt`、`LocalDictionarySheet.kt`、`PdfTextAnnotations.kt`、`PdfTextSelectionActions.kt`、`RasterReaderScreen.kt`、`ReaderAnnotationTagControls.kt`、`ReaderScreen.kt`、`ReaderSearchNavigation.kt`、`ThemeSettingsSheet.kt`、`TtsExitDialog.kt`、`TtsStartDialog.kt`、`TxtEditorActivity.kt`、`TxtEditorScreen.kt`；**ui/reader/finish**：`BookFinishPage.kt`
- **ui/settings**：`AuthorizedFoldersActivity.kt`、`CollapsingSettingsScaffold.kt`、`ReaderCustomizationScreens.kt`、`ReaderSettingsPreviewActivity.kt`、`SelectionMenuSettingsScreen.kt`、`SettingsActivity.kt`、`SettingsDetailScreens.kt`、`SettingsSearchLayout.kt`

> 注：`dev.chrisbanes.haze` 4 文件：`ui/navigation/NavGraph.kt`、`ui/navigation/HomeBottomBar.kt`、`ui/components/FloatingTabBar.kt`、`ui/listening/ListeningMiniPlayer.kt`。

---

## 附录 B：本次普查的核验命令（可复现）

```bash
cd /workspace/shufang-reader
# 规模
find app/src/main/java -name '*.kt' | wc -l; find app/src/main/java -name '*.kt' -print0 | xargs -0 cat | wc -l
# 残留
grep -rni "mineru" app third_party benchmark settings.gradle.kts build.gradle.kts | wc -l      # 0
grep -rl  "^import com.kyant.backdrop" app/src/main/java --include=*.kt | wc -l              # 71
grep -rl  "^import dev.chrisbanes.haze" app/src/main/java --include=*.kt | wc -l             # 4
grep -rn  "import.*miuix" app/src/main/java --include=*.kt | wc -l                            # 0
grep -rn  "premiumEdition" app/build.gradle.kts | wc -l                                       # 10（源码 0）
grep -rln "org.commonmark\|io.noties.markwon\|io.noties.prism4j\|ru.noties.jlatexmath" app/src/main/java | wc -l  # 3
grep -rl  "LiquidGlass" app/src/main/java --include=*.kt | wc -l                              # 176
```
