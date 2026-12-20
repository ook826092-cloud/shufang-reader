# 轨道 G · M1 核心原生 UI 组件 · 主仓接入说明

> 目录：`/workspace/shufang-modules/m1-ui/`（独立模块；**未改动** `/workspace/shufang-reader/` 及其他轨道目录，`git -C /workspace/shufang-reader status --short` 为空）
> 包名占位：`com.huangder.lumibooks.shufang.ui`（与主仓当前源码包名一致；M0-2 全局重命名 `com.huangder.lumibooks` → `app.shufang.reader` 时整目录同步替换 package / import 即可）
> 视觉唯一依据：`/workspace/shufang-modules/UI_GUIDELINES.md`、`/workspace/shufang-modules/ui-prototype/UI_DESIGN_SPEC.md`、`shots/01..07.png`
> 组件基座：`mochi-compose:0.6.6` / `mochi-icons:0.6.6`（真实 AAR 已核实 API）、Compose BOM `2026.06.01`（runtime/ui/foundation `1.11.4`、material3 `1.4.0`）、Coil `2.7.0`、`ShufangTheme`（主仓既有）

---

## 1. 交付清单

| 文件 | 导出内容 |
|---|---|
| `BookCoverHardcover.kt` | `HardcoverBookCover`（4dp 精装皮层 + 冷白/深靛排版兜底）、`WordlessBookshelfGrid`（2 列无字大书封）、`BookshelfCoverItem`、`CoverFallbackTone`、`ShufangUiTokens`（内部 Token 桥） |
| `ShufangHomeCards.kt` | `ContinueReadingHeroCard`（吸书封主色横卡，含 `resolveHeroCardColors` 冷色夹取 + WCAG 对比度）、`ReadingGoalGaugeCard`（半圆仪表 + `0:00` + 全宽纯黑胶囊）、`RecentlyReadCompactCard`（「之前读过」白卡） |
| `ShufangReaderOverlay.kt` | `ReaderFourCornerOverlay`（iOS 27.2 四角分工 + 防透字磨砂）、`OledSegmentedChapterProgress`（OLED 缺口章节进度线）、`MiniBrowserBottomBar` + `BrowserSurfaceStyle`（`LIQUID_GLASS` / `FROSTED` 默认 / `SOLID`） |
| `ShufangBottomDock.kt` | `ShufangBottomDock`（官方 `MochiTabBar` 封装：搜索布局 + 附件条插槽 + `collapsed` 收起态）、`ShufangDockTab`、`ShufangDockDefaults`、`ShufangDockAccessory`（TTS / 继续阅读附件条内容）、`rememberShufangDockScrollBehavior` |
| `INTEGRATION.md` | 本文档：接入映射、零重复造轮子边界、编译实测与自审 |

### 1.1 复制进主仓

```bash
# 在 shufang-reader 仓库根目录执行
mkdir -p app/src/main/java/com/huangder/lumibooks/shufang/ui
cp ../shufang-modules/m1-ui/{BookCoverHardcover,ShufangHomeCards,ShufangReaderOverlay,ShufangBottomDock}.kt \
   app/src/main/java/com/huangder/lumibooks/shufang/ui/
```

**零新增 Gradle 依赖**：4 个文件只使用主仓 `app/build.gradle.kts` 已声明的 `compose-bom:2026.06.01`、`mochi-compose:0.6.6`、`mochi-icons:0.6.6`、`coil-compose:2.7.0`、`kotlinx-collections-immutable:0.5.2`，以及既有 `shufang/design/ShufangTheme.kt`。

---

## 2. 零重复造轮子边界（先看这张表）

### 2.1 复用的 mochi-compose:0.6.6 官方真实 API（以 AAR / 源码为准，无猜测名称）

| 能力 | 官方 API（`mochi-compose-android-0.6.6`） | 用在哪 |
|---|---|---|
| 悬浮标签栏（搜索布局 + 果冻药丸 + 按住滑切 + 附件条 + 滚动收起） | `ui.feice.mochi.basic.MochiTabBar`（参数含 `search: MochiTabBarSearch?`、`accessory: (@Composable (inline: Boolean) -> Unit)?`、`scrollBehavior`、`material: MochiGlass?`、`backdrop: MochiBackdrop?`）、`MochiTabItem`、`MochiTabBarDefaults.behavior/colors`、`rememberMochiTabBarScrollBehavior`、`MochiTabBarScrollBehavior.collapse()/expand()/nestedScrollConnection` | `ShufangBottomDock` 直接透传官方 `MochiTabBar`，**零自绘标签栏** |
| 独立搜索圆钮 → 展开搜索框（含融球颈） | `MochiTabBarSearch(active, onActiveChange, query, onQueryChange, placeholder, onSearch, icon)` | `ShufangBottomDock(search = …)` |
| 卡片表面与按压反馈 | `MochiSurface(onClick, shape, color, contentColor)` | `ContinueReadingHeroCard`、`RecentlyReadCompactCard` |
| 全宽主按钮 | `MochiButton` + `MochiButtonDefaults.colors(MochiButtonStyle.Filled)` / `behavior(...)` | `ReadingGoalGaugeCard` 的纯黑胶囊「继续阅读」 |
| 连续圆角形状 | `MochiRoundedRectangle(radius)`（G2 连续曲率）、`MochiCapsule` | 26dp 主卡/目标卡、20dp 小卡、胶囊/正圆 |
| 线性图标（统一 1.5dp 描边，Lucide 2,255 个） | `ui.feice.mochi.icons.MochiLucideIcon(name, style, size, tint)`（`house / library / bookmark / chevron-left / chevron-right / ellipsis / x / rotate-cw / play / pause / book-open`） | 全部图标 |
| 液态玻璃（仅迷你浏览器 `LIQUID_GLASS` + 传入 backdrop 时） | `MochiGlassCapsule(backdrop, material = MochiGlass(style = MochiGlassStyle.Regular), …)`、`LocalMochiBackdrop`、`MochiBackdrop` | `MiniBrowserBottomBar` 的 `BrowserSurface` |
| 附件条内容色 | `LocalContentColor`（由 `MochiTabBar` 附件条槽位提供） | `ShufangDockAccessory` |

### 2.2 复用的主仓既有代码（本模块**不**重写这些）

| 主仓既有资产 | 位置 | 本模块边界 |
|---|---|---|
| `ShufangTheme` / `ShufangPalette` / `ShufangThemeColors` / `ShufangGlassTokens` | `shufang/design/ShufangTheme.kt` | 所有画布 / 卡片 / 主文字 / 胶囊按钮 / 细线等主色**一律读 `ShufangTheme.colors`**；不新建第二套 `Theme`。仅把 `UI_DESIGN_SPEC §1.1` 中 M0 桥接尚未携带的精确 Token（`#007AFF`、`#8E8E93`、`#C7C7CC`、`#E5E5EA`、`#1B2638`、`#FAFAFC`、书封皮层 / 浮层实底等）收口在唯一 `internal object ShufangUiTokens`（`BookCoverHardcover.kt` 顶部），后续可整体迁入 `ShufangTheme.kt` 而无需改任何调用点。 |
| `Book` / `BookFormat` | `domain/model/Book.kt` | 组件不持有领域模型；`BookshelfCoverItem` 只是 6 个 UI 字段的轻量投影，页面用 `Book.id/title/author/coverPath/readingProgress/isReadingFinished` 映射。 |
| `Palette` 吸色 | `ui/components/AmbientGlow.kt` 的 `rememberCoverColors(coverPath)`（内部 `Palette.from(bitmap)` + 32 个封面 `LruCache` + IO 调度）；`ui/reader/ReaderViewModel.kt` 的 `extractDominantColor(file)`（`Palette.from`） | 本模块**不做任何位图解码 / Palette 提取**。`ContinueReadingHeroCard(paletteColor = …)` 直接接收上游吸出的颜色；`resolveHeroCardColors()` 只负责冷色域夹取 + 文字对比度 ≥ 4.5:1。暖色 / 低饱和（米黄、陶土、豆绿）自动回落默认深靛 `#1B2638`。 |
| `ReaderViewModel` / `ReaderUiState` / `Bookmark` / `ReaderTtsState` | `ui/reader/ReaderViewModel.kt` | 阅读器浮层完全受控（`progress / isBookmarked / canReturnToPrevious / callbacks`）；不复制阅读状态机。`onToggleBookmark` 接既有 `addBookmark()/deleteBookmark(Bookmark)`，`onMore` 接既有 Reader 菜单（目录 / 书内搜索 / Aa），`onClose` 接 `ReaderScreen` 既有 `exitReader`（内部调 `viewModel.keepReadingPosition()` 并按需弹出 TTS 退出确认），`onReturnToPrevious` 接页面级位置栈或既有 `previousChapter()`。 |
| 书封加载与缓存键 | `ui/animation/*` 的 `bookCoverMemoryCacheKey(book.id, coverPath)`；`HomeScreen.kt` / `BookshelfScreen.kt` 的 Coil `ImageRequest` | `HardcoverBookCover(coverModel: Any?)` 直接吃 Coil `ImageRequest` / `File` / URL / `null`；页面把既有 `ImageRequest.Builder(context).data(book.coverPath).memoryCacheKey(bookCoverMemoryCacheKey(book.id, book.coverPath)).build()` 传进来即可命中同一缓存。 |
| `PdfTextExtractor` | `pdfconversion/PdfTextExtractor.kt`（`extract(source, output, onProgress)` / `extractPages(...)`，PDFBox 文本层抽取） | 本模块**完全不碰** PDF 解析 / 文本层抽取 / 分页；书架与主页只显示已入库 `Book` 的 `coverPath` 与 `readingProgress`。PDF 无文本层判定、转换任务仍走既有 `PdfConversionWorker` + `PdfTextExtractor`。 |
| `HomeViewModel` / `HomeUiState` / `prepareHomeReadingOverview` | `ui/home/HomeViewModel.kt`、`ui/home/HomeReadingOverview.kt` | 主页卡片是纯展示组件；`lastRead` / `recent` / `todayReadingTime`（毫秒）/ `dailyGoal`（分钟）由既有 ViewModel 提供。 |
| `BookshelfScreen` / `BookshelfListing` | `ui/bookshelf/BookshelfScreen.kt` | 网格组件只负责 2 列书封区；分段「全部｜书籍｜应用｜收藏」、排序、导入、文件夹分组、`MochiDropdown` / `MochiContextMenu` 仍由页面既有逻辑驱动。 |
| `MochiBrowserSheet` / `SsrfGuard` / `BingSearchHelper` | mochi-compose 官方；`shufang-modules/og-cards/` | 迷你浏览器底栏只画三件套壳；WebView 容器、SSRF 防护、必应轻搜仍复用既有实现。 |

---

## 3. 逐组件接入方式（直接替换主仓对应页面）

> 所有页面根节点必须包裹 `ShufangTheme(mode = …) { … }`；以下示例假设已在 `ShufangTheme` 子树内。

### 3.1 `BookCoverHardcover.kt` → 书架 2 列无字大书封（屏 02）

**替换位置**：M1 新建 `shufang/feature/bookshelf/BookshelfScreen.kt`（或换装 `ui/bookshelf/BookshelfScreen.kt` 的网格区）；保留既有 `BookshelfViewModel`、分段、排序、导入、文件夹、菜单逻辑。

```kotlin
private fun Context.bookCoverModel(book: Book): Any? {
    val path = book.coverPath ?: return null
    return ImageRequest.Builder(this)
        .data(path)
        .memoryCacheKey(bookCoverMemoryCacheKey(book.id, path))
        .crossfade(false)
        .build()
}

private fun Book.toCoverItem(context: Context) = BookshelfCoverItem(
    id = id,
    title = title,
    author = author,
    coverModel = context.bookCoverModel(this),
    progress = readingProgress,
    isFinished = isReadingFinished
)
```

```kotlin
WordlessBookshelfGrid(
    items = books.map { it.toCoverItem(context) },
    onBookClick = { item -> onOpenBook(item.id) },
    onBookLongClick = { item -> openContextMenu(item.id) },     // 页面接既有 MochiContextMenu
    onBookMoreClick = { item -> openBookActions(item.id) },      // 页面接既有 MochiDropdown / MochiContextMenu
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, top = 149.dp, bottom = 110.dp)
)
```

- **无字模式死线**：有真实封面时网格**不渲染任何书名 / 作者文字**，封面下仅 `3%` / `12%` / `未读` / `已读完` + 淡灰 `…`；无封面（TXT/MD）时书名排在 `HardcoverBookCover` 的冷白排版兜底封面内部，同样不额外挂文字行。
- **单本封面**：`HardcoverBookCover(title, coverModel, modifier = Modifier.fillMaxWidth().aspectRatio(ShufangCoverAspectRatio))`；`coverModel = null` 即切极简冷白 / 深靛（`fallbackTone = CoverFallbackTone.DeepIndigo`）排版兜底。
- **皮层规格**：4dp 圆角、左侧 1dp 黑 22% 折痕 + 1dp 白 34% 微高光 + 2–7dp 淡暗过渡、顶部 6% / 底部 5% 纸感柔光 + 1px 白 2.2% 细条纹、0.5dp 黑 16% 贴边 + 1dp 白 10% 内高光、紧短投影 + 底部椭圆接触影（`drawWithCache` 一次缓存 Brush/Shader）。
- `…` 触控热区 44×44dp（`requiredSize(44.dp)`，不撑高 26dp 信息条）；列表/网格/无字模式切换仍由 屏 07 的 `…` 菜单持久化。

### 3.2 `ShufangHomeCards.kt` → 主页三卡（屏 01）

**替换位置**：M1 新建 `shufang/feature/home/HomeScreen.kt` 的内容区（数据仍来自既有 `HomeViewModel`）。

```kotlin
val uiState by viewModel.homeScreenState.collectAsStateWithLifecycle()   // (HomeUiState, HomeReadingOverview)
val (home, overview) = uiState
val lastRead = overview.lastRead
val recent = overview.recent.take(2)
val coverColors = rememberCoverColors(lastRead?.coverPath)              // 复用上游 Palette + LruCache
val todayMinutes = (home.todayReadingTime / 60_000L).toInt()
val elapsedSeconds = /* 页面计时器状态；初值可用 (home.todayReadingTime / 1000L).toInt() */

lastRead?.let { book ->
    ContinueReadingHeroCard(
        title = book.title,
        chapterTitle = /* 该书上文章节名（可复用 ReaderViewModel 上次保存的章节标题；缺省 "继续上次位置"） */ "继续上次位置",
        progress = book.readingProgress,
        coverModel = context.bookCoverModel(book),
        paletteColor = coverColors.firstOrNull(),
        remainingMinutes = /* 可选：按上游阅读速度估算；无则 null，仅显示「已读 23%」 */ null,
        onClick = { openReader(book) }
    )
}
Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    recent.forEach { book ->
        RecentlyReadCompactCard(
            title = book.title,
            subtitle = buildString {
                append(if (book.isReadingFinished) "已读完" else "已读 ${(book.readingProgress * 100).roundToInt()}%")
                append(" · ")
                append(SimpleDateFormat("M月d日", Locale.CHINA).format(Date(book.lastReadTime))) // 与上游主页日期写法保持一致
            },
            coverModel = context.bookCoverModel(book),
            onClick = { openReader(book) },
            modifier = Modifier.weight(1f)
        )
    }
}
ReadingGoalGaugeCard(
    todayMinutes = todayMinutes,
    goalMinutes = home.dailyGoal,
    elapsedSeconds = elapsedSeconds,
    onContinueReading = { lastRead?.let(::openReader) }
)
```

- **主卡配色**：`paletteColor = null`（或无封面）→ 默认深靛 `#1B2638`；传入上游 `Palette` 主色时由 `resolveHeroCardColors()` 夹到冷色域 185°–320°、饱和度 ≤ 0.55，并自动选浅 / 深文字、必要时微调明度直到对比度 ≥ 4.5:1（米黄 / 陶土 / 豆绿一律回落深靛）。
- **仪表**：`Canvas` 画半径 82dp / 轨道 6dp 半圆弧 + 29 个内圈刻度点（1.1dp）+ 起点蓝点 r=3.4dp；`todayMinutes / goalMinutes` 决定填充弧长（目标为 0 时不填充）；大号计时 `44sp Bold / -1.6sp / tnum`（`formatElapsedTimer(seconds)` → `0:00` / `1:02:03`）。目标卡尺寸按屏 01 坐标逐项对齐（内边距 18dp、主按钮 52dp 高、上下间距使整卡 ≈ 252dp）。
- **主按钮**：`MochiButton`（`MochiButtonStyle.Filled`，容器色取 `ShufangTheme.colors.pillButton` → 浅色纯黑 / OLED 纯白，胶囊圆角，右侧 18dp chevron）。

### 3.3 `ShufangReaderOverlay.kt` → 阅读器浮层 / OLED 进度 / 迷你浏览器底栏（屏 03 / 04）

#### ReaderFourCornerOverlay（屏 03）

**替换位置**：`ui/reader/ReaderScreen.kt` 的最外层覆盖层（`Box` 顶层，叠在正文 `WebView` / 分页之上）。

```kotlin
val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
val isBookmarked = bookmarks.any { it.bookId == uiState.book?.id && it.chapterIndex == uiState.currentChapterIndex }

Box(Modifier.fillMaxSize()) {
    ReaderContent(/* 既有正文 WebView / md_engine 渲染，不要改 */)

    ReaderFourCornerOverlay(
        visible = uiState.isMenuVisible,
        isDark = ShufangTheme.colors.isDark,                       // OLED 自动走 #1C1C1E 94%
        chapterLabel = uiState.chapterTitles.getOrNull(uiState.currentChapterIndex)?.let { "第 ${uiState.currentChapterIndex + 1} 章" },
        progress = readerOverallProgress(uiState),                 // 见下
        isBookmarked = isBookmarked,
        canReturnToPrevious = previousStack.isNotEmpty(),
        onClose = exitReader,                                     // 复用 ReaderScreen 既有 exitReader（内部已调 viewModel.keepReadingPosition() 并处理 TTS 退出确认）
        onToggleBookmark = { /* 既有 addBookmark() / deleteBookmark(bookmark) */ },
        onReturnToPrevious = { previousStack.removeLastOrNull()?.let(::restorePosition) },
        onMore = { viewModel.toggleMenu() /* 或直接展开既有 MochiDropdown：目录 / 书内搜索 / Aa */ }
    )
}
```

- `readerOverallProgress(uiState)` 建议：`if (chapterCount <= 0) 0f else (currentChapterIndex + pageFraction) / chapterCount`，其中 `pageFraction = if (totalPages > 0) currentPageIndex.toFloat() / totalPages else 0f`；屏 03 示例 23% 即全书进度。
- **防透字死线**：`shufangGlassSurface()` 先铺**不透明实底**（浅 `#FFFFFF` / OLED `#1C1C1E`）再叠 `white 92%` / `#1C1C1E 94%`，加 0.5dp 描边与轻影后裁切。覆盖在 WebView 正文上**零透字**；不使用 `third_party:backdrop` 实时折射玻璃，也不只靠系统模糊。
- 四角：左上 ×（20dp）、右上独立书签（收藏后 `MochiIconStyle.Filled` + 强调蓝 `#007AFF` / OLED `#0A84FF`）、左下「返回上一位置」胶囊（44dp 高，icon 18dp + 14sp Medium，无可用位置时内容 38% 置灰且禁用点击）、右下 `…`（20dp）；顶部居中可选 12sp Bold / 字距 +1.8dp 蓝色章节；底部仅 150×2dp 细进度条（距底 22dp，距胶囊 48dp）。
- 显隐动画内置：`fadeIn + scaleIn(0.96→1)` 180ms / 退出 140ms；浮层显示时由页面隐藏系统栏（既有沉浸逻辑）。
- 顶部避让：`safeDrawing` 顶部 + 水平 + 7dp 额外留白；如沿用原型 47dp 状态栏区域，可在页面外层自行加顶部 padding。
- 「返回上一位置」：上游 `ReaderViewModel` 目前没有专用“上一位置栈”公开 API；浮层只暴露 `canReturnToPrevious` / `onReturnToPrevious`，建议在 `ReaderScreen` 内维护一个轻量位置栈（跳目录 / 搜索 / 书签时入栈，返回时出栈），或先接既有 `previousChapter()`；**不要**在 UI 组件里复制阅读状态。

#### OledSegmentedChapterProgress（屏 04）

```kotlin
OledSegmentedChapterProgress(
    segmentCount = 4,                                    // 四卷 / 四个等分区間
    currentSegment = (overallProgress * 4).toInt().coerceIn(0, 3),
    segmentProgress = (overallProgress * 4f) % 1f,
    onSegmentClick = { segment -> jumpToSegment(segment) },      // 页面接既有章节跳转：navigateEpub(...) / jumpToContinuousChapter(...) / viewModel.setChapter(...)
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 26.dp, vertical = 10.dp)    // 24dp 组件高，2dp 线居中 → 线落在屏幕底部约 22dp
)
```

- 段间距 4dp、2dp 细线；轨道 `#FFF 16%`、已过段填满、当前段按页内进度填 `#E5E5EA 38%`；整组件高 24dp（触控带上下各 11dp，满足点击快跳热区）。

#### MiniBrowserBottomBar + BrowserSurfaceStyle（Kelivo 风三件套）

**替换位置**：M1 迷你浏览器容器（`shufang/feature/browser/` 的 WebView 壳底部）；若当前仍使用官方 `MochiBrowserSheet`（OG 收藏页），可先保留官方 Sheet，待 M1 壳换装时替换。

```kotlin
var surfaceStyle by remember { mutableStateOf(BrowserSurfaceStyle.FROSTED) }   // 默认磨砂防透字
var canGoBack by remember { mutableStateOf(false) }
var addressText by remember { mutableStateOf<String?>(null) }

MiniBrowserBottomBar(
    addressText = addressText,
    placeholder = "搜索或输入网址",
    surfaceStyle = surfaceStyle,
    canGoBack = canGoBack,
    onBack = { if (webView.canGoBack()) webView.goBack() },
    onAddressClick = { showAddressSheet = true },          // 关键词走必应轻搜（复用 BingSearchHelper）
    onReload = { webView.reload() },
    onMenuClick = { showBrowserMenu = true },              // MochiDropdown：新建标签页 / 历史 / 存为离线文章 / 书签 / 浏览器设置 / 关闭浏览器
    backdrop = if (surfaceStyle == BrowserSurfaceStyle.LIQUID_GLASS) drinkBackdrop else null,
    modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
        .padding(bottom = 12.dp)
)
```

- 三件套：左 44dp 正圆 `‹` + 中间 44dp 胶囊「搜索或输入网址 · ↻」+ 右 44dp 正圆 `…`；中间地址区与刷新钮各自 44dp / 36dp 可点。
- **`FROSTED`（默认）**：不透明实底 + white 92% / OLED `#1C1C1E 94%` + 0.5dp 描边 + 轻影，盖在 WebView 上零透字。
- **`SOLID`**：不透明表面、无投影。
- **`LIQUID_GLASS`**：仅在传入 `MochiBackdrop` 时走官方 `MochiGlassCapsule`（`MochiGlass(style = Regular)`）；无背景源时自动退回防透字实底，绝不静默变成低可读透明玻璃，也绝不使用 `third_party:backdrop`。
- 表面样式三选一持久化建议放既有 DataStore；默认搜索引擎 **Bing**（`BingSearchHelper`）。

### 3.4 `ShufangBottomDock.kt` → 底部悬浮导航（全部一级页面）

**替换位置**：`ui/navigation/NavGraph.kt` 中 `HomeBottomBar(...)` 调用点（当前约第 2044 行）；M1 新页面统一挂 `ShufangBottomDock`。

```kotlin
val dockScroll = rememberShufangDockScrollBehavior()
var searchActive by remember { mutableStateOf(false) }
var searchQuery by remember { mutableStateOf("") }

Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(dockScroll.nestedScrollConnection)     // 滚动自动收起 / 展开
    ) { /* 主页 / 书架内容 */ }

    ShufangBottomDock(
        selected = selectedTab.toDockTab(),
        onSelect = { tab -> selectTab(tab.ordinal) },
        searchActive = searchActive,
        searchQuery = searchQuery,
        onSearchActiveChange = { searchActive = it },
        onSearchQueryChange = { searchQuery = it },
        onSearchSubmit = { q -> /* 打开全库搜索 / 必应轻搜 */ },
        searchPlaceholder = "搜索书名、作者",
        accessory = listeningPlayer?.let { player ->
            { inline ->
                ShufangDockAccessory(
                    title = player.title,
                    subtitle = player.chapterTitle,
                    isPlaying = player.isPlaying,
                    inline = inline,
                    onClick = { openListeningBook(player.bookId) },
                    onPlayToggle = toggleListeningPlayback
                )
            }
        },
        collapsed = if (listState.firstVisibleItemIndex > 0) true else null,   // 或接既有 HomeBarCollapseState
        scrollBehavior = dockScroll,
        backdrop = LocalMochiBackdrop.current
    )
}
```

- **默认「搜索布局」**：`MochiTabBar` 左侧胶囊（主页 `house` / 书架 `library` / 收藏 `bookmark`，`height = 58dp`、`itemWidth = 77dp`、标签显示）+ 右侧独立放大镜正圆钮（点开后官方动画收成小圆、圆钮展开成搜索框，带融球颈）。
- **附件条**：`accessory = { inline -> … }` 即官方 iOS bottomAccessory 槽位；展开时 48dp 胶囊显示两行（标题 + 副标题），滚动收起后切 `inline = true` 紧凑单行并自动挪到小圆右侧，切版带官方模糊交叉淡入。上游 `listeningPlayer`（`ListeningMiniPlayerUiState`）/ TTS `ReaderTtsState` 直接映射到 `ShufangDockAccessory`，无需自己写迷你播放器。
- **`collapsed`**：`true` / `false` 受控收起 / 展开（驱动官方 `MochiTabBarScrollBehavior.collapse()/expand()`）；也可传 `collapsed = null` 仅靠 `dockScroll.nestedScrollConnection` 滚动触发；也可用 `rememberShufangDockScrollBehavior()` 并在页面自己读 `collapsed`。
- **配色**：`ShufangDockDefaults.colors()` 显式覆盖 mochi 默认的 `secondaryContainer` 选中块，避免带出主题种子绿：浅色纯白胶囊 + 纯白选中块（投影分层）/ OLED `#1C1C1E` 胶囊 + `#2C2C2E` 选中块、文字 `#F5F5F7`。
- **物料**：`material` 默认 `MochiTheme.materials.bar`（`ShufangTheme` 当前为纯色）；若后续在 `ShufangTheme` 里配 `mochiGlassMaterials(MochiGlass(Frosted / Regular))`，同一条官方 Dock 自动切成玻璃标签栏。
- 旧 `HomeBottomBar` 中的导入 `+` 与统计快捷菜单不放进 Dock（渐进式披露：导入移到书架右上「＋导入」圆钮，统计入口留在头像 / `…`）。

---

## 4. 实测编译验证（0 error / 0 warning）

### 4.1 环境与真实依赖

- 编译器：**Kotlin `2.3.10`**（与主仓 `build.gradle.kts` 插件版本一致，`kotlin-compiler-embeddable-2.3.10.jar` + `kotlin-compose-compiler-plugin-embeddable-2.3.10.jar`）**及 `2.3.21`** 双版本验证；JRE Temurin 17.0.21，`-jvm-target 17`。
- Classpath 全部使用真实发布产物（AAR 解出的 `classes.jar`）：
  - Compose BOM `2026.06.01`：`runtime / runtime-saveable / runtime-annotation / animation / animation-core / animation-graphics / ui / ui-graphics / ui-text / ui-unit / ui-geometry / ui-util / foundation / foundation-layout / material3(1.4.0) / material-ripple`（全部 `1.11.4`，`material3 1.4.0`）；
  - `mochi-compose-android-0.6.6.aar` + `mochi-icons-android-0.6.6.aar`（`classes.jar`）及其传递依赖 `capsule 2.1.3`、`backdrop 1.0.6`、`kotlinx-collections-immutable 0.5.2`、`graphics-shapes 1.1.0`、`material-color-utilities 4.1.1`、`activity-compose 1.10.1`、`lifecycle-runtime-compose 2.8.7`、`core 1.15.0`；
  - `coil-compose / coil-compose-base / coil / coil-base 2.7.0`；
  - Android API 36 类库 `org.robolectric:android-all:16-robolectric-13921718`（非插桩版）。
- 参编文件：主仓只读的 `ShufangTheme.kt` + 本目录 4 个 Kotlin 文件（真实 `@Composable` 编译，Compose 编译器插件开启）。

### 4.2 结果

| 编译版本 | 命令核心 | 结果 |
|---|---|---|
| Kotlin **2.3.10**（主仓同版） | `K2JVMCompiler -jvm-target 17 -Xplugin=kotlin-compose-compiler-plugin-2.3.10.jar -classpath <真实 AAR/JAR> -d out_310 ShufangTheme.kt BookCoverHardcover.kt ShufangHomeCards.kt ShufangReaderOverlay.kt ShufangBottomDock.kt` | **exit 0，stdout/stderr 均为空（0 error / 0 warning），产出 30 个 `.class`** |
| Kotlin **2.3.21** | 同上（2.3.21 编译器 + 插件） | **exit 0，0 error / 0 warning，产出 30 个 `.class`** |

> 说明：本次为**本机真实 Kotlin + 真实 mochi/Compose AAR 编译验证**；未在 Android 真机 / 模拟器运行，也未修改主仓 Gradle 工程。合入主仓后仍需按仓库门禁跑：
> ```bash
> ./gradlew :app:compileReleaseKotlin
> ./gradlew :app:lintRelease
> ./gradlew :app:testReleaseUnitTest
> ```
> 并在真机按 `UI_DESIGN_SPEC §7` 逐屏目检（重点：屏 03 浮层防透字、屏 01 仪表刻度对齐、屏 02 无字模式）。

---

## 5. 自审清单（逐条通过）

- **三态色板**：晨白 / 冷灰白 / OLED 全部从 `ShufangTheme.colors` 或 `ShufangUiTokens`（规格 Token 桥）取值；`grep "Color(0x" *.kt` 仅命中 `ShufangUiTokens` 定义处；**零米黄 / 暖黄 / 陶土红 / 豆绿**（另有 `resolveHeroCardColors` 运行时把暖色吸色强制夹回深靛 / 冷色域）。
- **圆角纪律**：书封 4dp（`RoundedCornerShape(4.dp)`，规范明文例外）；卡片 20 / 26dp 走 `MochiRoundedRectangle`（G2 连续曲率）；胶囊 / 正圆走 `MochiCapsule`；无多余圆角。
- **防透字**：`ShufangReaderOverlay` 与 `MiniBrowserBottomBar(FROSTED/SOLID)` 使用 `shufangGlassSurface()` 不透明实底 + 92% / 94% 叠加 + 0.5dp 描边 + 轻影；`LIQUID_GLASS` 只在有 `MochiBackdrop` 时走官方 `MochiGlassCapsule`，无背景源自动退回实底；不引入 `third_party:backdrop`。
- **渐进式披露**：Dock 只保留 3 个主标签 + 搜索；附件条单行；`…` 菜单交给页面既有 `MochiDropdown` / `MochiContextMenu`。
- **触控与无障碍**：阅读器四角 / Dock / `…` / 刷新 / 播放均为 ≥ 44dp 触控目标；所有可点元素带 `contentDescription` / `onClickLabel` / `Role.Button`；文字对比度：主卡自动 ≥ 4.5:1，正文 / 主文字沿用主题高对比 Token。
- **重组性能（android-skills / jetpack-compose-performance）**：
  - `HardcoverBookCover` 接触影、书脊 / 纸感 / 描边全部在 `drawWithCache` 中一次缓存 Brush / Shader / 常量，`onDrawBehind` 内零 Bitmap / Brush 分配；1×2px 纸纹瓦片为进程级 `lazy` 单例；
  - `WordlessBookshelfGrid` 的 `LazyVerticalGrid` 每项提供原始 `key: String` 与 `contentType`；`BookshelfCoverItem` / `HeroCardColors` 为 `@Immutable` 扁平模型（无大型集合，不滥用 `@Immutable` 集合）；
  - 颜色换算、文案拼接、`TextStyle` 均 `remember` 缓存；无 `LaunchedEffect` 同步副作用、无 `onGloballyPositioned`、无 `BoxWithConstraints` / `SubcomposeLayout`；
  - 有真实封面时不再组合兜底排版层，减少懒加载项节点数。
- **代码卫生**：无空 `catch`、无吞异常、无 `TODO/FIXME`、无悬空引用；4 个文件括号平衡（编译器验证）；未修改主仓（`git -C /workspace/shufang-reader status --short` 为空）。

## 6. 已知边界 / 合入注意

1. **`ShufangUiTokens` 桥接**：主仓 `ShufangTheme.kt` 目前缺 `accentBlue / textSecondary(#8E8E93) / textTertiary / textOledBody / hairlineSoft / heroIndigo / goalCard / segTray` 等规格 Token；本模块统一放在 `BookCoverHardcover.kt` 顶部 `internal object ShufangUiTokens`，建议 M1 收口时整体迁入 `ShufangTheme.kt`（`ShufangThemeColors` 增字段），组件调用点无需改动。
2. **`ShufangTheme.colors.textSecondary` 当前为 `#6B6B70`**，而 `UI_DESIGN_SPEC §1.1` 要求进度微字 / 次文字 `#8E8E93`；本模块微字统一用 `ShufangUiTokens.TextSecondary`（`#8E8E93`），主文字 / 画布 / 卡片 / 胶囊按钮仍读 `ShufangTheme.colors`。
3. **Hero 章节名**：上游 `Book` 不存“当前章节标题”；`ContinueReadingHeroCard.chapterTitle` 由页面传入（可接 `ReaderViewModel` 上次章节 / `locatorJson` 解析结果，缺省用「继续上次位置」）。
4. **返回上一位置**：上游暂无专用上一位置栈 API；浮层只负责展示与回调，位置栈由 `ReaderScreen` 维护或先接 `previousChapter()`。
5. **阅读器顶部避让**：`ReaderFourCornerOverlay` 使用 `WindowInsets.safeDrawing` 顶部 + 水平 + 7dp；若要求严格复刻原型 47dp 状态栏占位，页面可在外层追加顶部 padding。
6. **M0-2 包重命名**：`com.huangder.lumibooks` → `app.shufang.reader` 时，把 4 个文件的 `package` 与对 `ShufangTheme` 的 import 同步原子替换。
