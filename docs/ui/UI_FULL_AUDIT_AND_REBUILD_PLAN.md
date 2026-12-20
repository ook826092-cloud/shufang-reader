# 随身书房（Shufang Reader）· 全仓 UI 逐屏审计与重构蓝图

> **审计基线**：`origin/main` = `6200f31d6899c7c01262faa6ecc985ef387e2e23`（`feat(branding): replace app icon, adaptive monochrome icon & splash logo with deep indigo design (#10)`），独立浅克隆在 `/workspace/scratch/shufang-ui-audit`（**只读分析，未改动任何 Kotlin/XML/Gradle 文件**）。
> **并行分支（本审计不触碰，只做差异标注）**：
> - PR #11 `fix/m1-visual-rescue`（`1d209b1`，OPEN）—— 已覆盖部分「粉黄渐变 / 砖红 / 空 lumi 文件夹 / 虚线导入框 / MochiTabBar 死白 / About 重做 / 设置直链日志中心」，**本蓝图在其合并后仍适用，文中逐条标注「PR #11 已修 / 未修」**。
> - `chore/m2-deep-slim-and-minsdk33`（`3bd5478` 起，大瘦身 PR：将删除消息通知 / 公告历史 / 远程运营弹窗 UI 体系与其余上游包袱）。
> **审计时间**：2026-12-20 (Asia/Shanghai) · **产物**：本文件（建议后续同步到仓库 `docs/UI_FULL_AUDIT_AND_REBUILD_PLAN.md`，本任务不 push）。
> **规范来源**：`/workspace/shufang-modules/UI_GUIDELINES.md`、`/workspace/shufang-modules/ui-prototype/UI_DESIGN_SPEC.md` + `shots/01..07.png`、`/workspace/design-skills/android-skills/`、`mochi-compose:0.6.6` 真源码（`/workspace/scratch/m1ui_build/mochi_src`）。

---

## 0. 执行摘要（先看这一页）

### 0.1 用户真机痛点 → 源码级根因（全部已定位到行）

| # | 用户看到的真机现象 | 源码级根因（基线 `6200f31`） | 对应文件:行 | PR #11 状态 |
|---|---|---|---|---|
| 1 | 主页/书架/统计顶部 **粉黄暖渐变** | ① `DEFAULT_APP_ACCENT_HEX = "#E85D5D"`（砖红）→ `AmbientGlow(rememberCoverColors(...))` 无封面时用 accent 三色回退：`accent` + `shiftHue(28°)`（橙黄）+ `shiftHue(-24°)`（粉紫），以 34% 半径光斑铺在页面顶部；② 统计页直接用 `insightsAccent()`（= 当前 accent）+ Indigo + Teal 光斑；③ `ShufangTheme` 根本没映射 `appTheme`（见 §1.1），light 默认窗底 `#F8F8F9`；④ 欢迎页 `LumiDawnBackground()` 也是 accent 发光 | `domain/model/AppAccentColor.kt:9`；`ui/components/AmbientGlow.kt:62-71,82-108`；`ui/navigation/NavGraph.kt:1724-1727`；`ui/statistics/StatisticsScreen.kt:109-111`；`ui/home/HomeScreen.kt:249-251`；`ui/theme/AppTokens.kt:113` | ✅ 已修（accent→`#007AFF`、浅色不铺 AmbientGlow、`LumiLightWindowBackground`→`#F2F2F7`）；❌ `WelcomeScreen` 的 `LumiDawnBackground` 仍在 |
| 2 | **砖红强调色**（选中日「日」、书库标题、按钮文字、概览图标） | `AppColors.Accent = LocalAppAccentColor.current`，默认解析自 `DEFAULT_APP_ACCENT_HEX="#E85D5D"`；另有 7 处硬编码 `#E85D5D/#D92D3A/#B8D92D3A` 散落 | `domain/model/AppAccentColor.kt:9`；`ui/theme/AppTokens.kt:132,135`；`ui/bookshelf/BookshelfScreen.kt:3036`；`ui/bookshelf/BookshelfSearchOverlay.kt:624,803`；`ui/bookshelf/BookNotesScreen.kt:815`；`ui/settings/SettingsDetailScreens.kt:1482,1500` | ✅ 默认值已改 `#007AFF`；❌ 7 处硬编码仍在 |
| 3 | 书架里 **空的 `lumi` 文件夹** | 旧版预置样书文件夹的残留：启动清理只删了 `id.startsWith("builtin-guide-")` 的书，**没删其空文件夹**（`FolderEntity` 仍留在 Room） | `MainActivity.kt:787-798`；`data/local/entity/FolderEntity.kt`；`data/local/dao/FolderDao.kt` | ✅ 已修（启动时按名忽略大小写清理空 `lumi` 文件夹树） |
| 4 | 书架里 **丑虚线 `+` 导入框** | `AddBookItem` 用 `Canvas + PathEffect.dashPathEffect(8dp,6dp)` 画 2dp 虚线 + 32dp 灰 `+` + 下方「导入图书」小字 | `ui/bookshelf/BookshelfScreen.kt:4000-4043`（虚线在 4015-4027） | ✅ 已修（改成白底圆角卡片 + 0.5dp 细描边） |
| 5 | **`ShufangBottomDock` 把 `MochiTabBar` 盖成死白不透明** | 三重原因叠加：① `ShufangTheme` 调 `MochiTheme(...)` **没传 `materials`** → `mochi-compose` 默认材质「全部纯色」，`MochiTabBar` 走非玻璃分支；② `NavGraph` 没有给内容盒挂 `MochiBackdrop` 源，`ShufangBottomDock` 的 `backdrop` 默认 `LocalMochiBackdrop.current`（null）；③ `ShufangDockDefaults.colors()` 把 `container = colors.card`（纯白 `#FFFFFF` 不透明）且 `indicator` 也是白，选中块完全看不出 | `shufang/design/ShufangTheme.kt:366-390`；`shufang/ui/components/ShufangBottomDock.kt:80-93,140-141,167-181`；`ui/navigation/NavGraph.kt:2056-2106` | ✅ 已修（`mochiGlassMaterials(glass=MochiGlass(Regular, adaptive=false))` + `rememberMochiBackdrop`/`mochiBackdropSource` + `indicator=#D1D1D6`） |
| 6 | **4 个新模块全躺在仓库里没通电** | ① `md-engine`：`app/src/main/assets/md_engine/{index.html,md-boot.js,md-engine.css,md-engine.js,vendor/}` 已在仓，但全仓 **0 处** 引用 `md_engine` / `ShufangMd`；`.md` 仍走上游 `MarkdownNativeReader`；② `og-cards`：`shufang/feature/webbookmark/{OpenGraphFetcher,WebBookmarkCard,WebBookmarkModels}.kt` 3 文件在仓，**无 DAO/Entity 迁移(当前 DB v33)/仓库/ViewModel/页面/分享入口**，0 处外部引用；③ `web-clipper`：`shufang/feature/webclipper/{ArticleExtractor,WebClipperModels,WebClipperService}.kt` + `assets/web_clipper/readability_bridge.js` 在仓，0 处外部引用；④ `MochiBrowserSheet`：全仓 **0 处调用**，所有外链仍走 `Intent.ACTION_VIEW`（13 处） | 详见 §4 | ❌ 未修（本蓝图 §4 给出施工级接线） |

### 0.2 关键数字（供验收与汇报）

| 指标 | 数值 | 证据 |
|---|---|---|
| `ui/` Kotlin 文件 / 行数 | **555 文件 / 188,130 行** | `find app/src/main/java/app/shufang/reader/ui -name '*.kt'` |
| `shufang/` 新模块 Kotlin 文件 / 行数 | **21 文件 / 11,563 行** | `shufang/{design,feature,net,ui}` |
| Manifest 注册 Activity 数 | **41**（含 10 个桌面图标别名 Launcher Activity） | `app/src/main/AndroidManifest.xml` |
| `mochi-compose` 真实被引用文件 | **仅 6 个文件 / 37 行 import**（`ShufangTheme`、`ShufangBottomDock`、`ShufangHomeCards`、`ShufangReaderOverlay`、`BookCoverHardcover`、`WebBookmarkCard`） | `grep -rl 'ui\.feice\.mochi' app/src/main/java` |
| `com.kyant.backdrop` 真实 import 文件 / import 行 | **71 文件 / 189 行**（另有 35 个文件只在注释/字符串里提到 backdrop，`backdrop` 字样共 106 个文件） | `grep -rl '^\s*import com\.kyant\.backdrop'` |
| `third_party/backdrop` 模块 | 33 文件 / 228 KB / 28 个 `.kt` | `third_party/backdrop/` |
| `Haze` 真实引用 | **4 文件 / 7 行 import**（`NavGraph`、`HomeBottomBar`、`FloatingTabBar`、`ListeningMiniPlayer`） | `grep -rn 'import dev\.chrisbanes\.haze'` |
| `LiquidGlass*` 旧玻璃组件被引用文件 | **118 个文件**（`ReaderScreen.kt` 97 处、`ThemeSettingsSheet.kt` 90 处为最重） | `grep -rl 'LiquidGlassSurface\|LiquidGlassButton\|...'` |
| Kotlin 硬编码暖色 `Color(0xFF…)` | **101 处 / 35 文件**（其中必须改的砖红/粉黄约 20 处，其余为警告橙/高亮/护眼/贴纸等合法语义色） | 扫描脚本见 §3.3 |
| 外链 `Intent.ACTION_VIEW` 调用点 | **13 处**（业务外链 8 处：阅读器、词典×2、更新弹窗、关于×3、赞助、反馈、政策回退） | §4.4 全表 |
| `MochiBrowserSheet` 调用点 | **0**（mochi-compose 0.6.6 官方 AAR 中真实存在，API 已核实） | `grep -rn MochiBrowserSheet app/src/main/java` |
| `md_engine` / `ShufangMd` 调用点 | **0** | 同上 |
| `webbookmark` / `webclipper` 在 `shufang/feature/` 之外的引用 | **0**（`SsrfGuard.kt` 注释里提到合并来源） | 同上 |
| 旧吉祥物/品牌图资源 | `drawable-nodpi/about_header.webp`、`about_header_lumi_chan.webp`、`lumi_chan_background.png`、`lumi_chan_secondary_background.png`；`mipmap-nodpi/ic_launcher_lumi_chan.png`、`ic_launcher_lumi2(_dark).webp`；`drawable/ic_lumi2_*.xml`、`welcome_theme_*.webp`、`splash_light/dark.webp` | `res/drawable*` / `res/mipmap*` |

### 0.3 一句话结论

> **基线的 `mochi-compose` 只「装进了依赖、用在了 6 个文件」，95% 的界面仍是上游自绘的 `LiquidGlass*`（强依赖 `com.kyant.backdrop` 实时折射）+ 旧 `EBookReaderTheme`（默认砖红 `#E85D5D` + 默认主题 `lumi`）；新写的 `ShufangTheme` 只包住了 `MainActivity`/`LogCenterActivity`，其余 25 处 `EBookReaderTheme` 调用点（全仓 27 个调用点 + 1 行函数定义）根本没进 `MochiTheme` 子树。** 因此重构主线是：**先把 `ShufangTheme` 升为全 App 唯一根主题 → 拔掉 `AmbientGlow/LumiDawn/LumiArtwork` 暖色源 → 逐屏以 `mochi-compose`（缺失才 M3E，`miuix` 仅兜底）换壳 → 给 4 个未通电模块接线（§4）→ 按 §6 收敛入口深度。**

---

## 1. 架构现状总览

### 1.1 主题双轨（这是所有视觉不一致的总根）

```
MainActivity.setContent
└─ ShufangTheme(mode = shufangMode)              // MainActivity.kt:949 —— 只提供 MochiTheme + Shufang tokens
   └─ EBookReaderTheme(appTheme="lumi", appAccentColor="#E85D5D", …)  // MainActivity.kt:950-969
      └─ Surface → LiquidGlassDialogHost → MainNavGraph
```

| 事实 | 证据 |
|---|---|
| `ShufangTheme` 只被 **2 个 Activity** 使用：`MainActivity.kt:949`、`LogCenterActivity.kt:66`；其余 **25 处** `EBookReaderTheme(...)` 调用（`grep` 命中 28 行 = 27 个调用点 + `Theme.kt:143` 定义；未包 `ShufangTheme` 的包括 `NavGraph.kt:391` 阅读器路由、`SettingsActivity.kt:85`、`BookDetailsActivity.kt:174`、`WelcomeActivity.kt:123`、`ExcerptActivity.kt:118` …）**全部没有 `ShufangTheme` 包裹**，`ShufangTheme.colors` 回落到默认 `MorningWhiteColors`，`MochiTheme` 也是未初始化的默认值 | `grep -rn "ShufangTheme(" app/src/main/java` = 2 处；`grep -rn "EBookReaderTheme("` = 28 行 |
| `shufangMode` 只按暗色/墨水屏二选一，**不读取用户选的 `appTheme`（lumi/material3/liquid_glass/lumi_chan）与 `appAccentColor`**，所以用户装完后在设置里换主题/改强调色，不会影响 `ShufangTheme` 子树 | `MainActivity.kt:944-948` |
| `EBookReaderTheme` 仍是旧体系：默认 `appTheme = "lumi"`、`appAccentColor = DEFAULT_APP_ACCENT_HEX`；`appTheme=="lumi"` 时浅色窗底是 `LumiLightWindowBackground = #F8F8F9`；注入 `LocalAppAccentColor`/`LocalAppAccentHex`；向 `MochiTheme` 外再提供 `MaterialTheme`（Compose M3 1.4.0） | `ui/theme/Theme.kt:143-286`（146/195/257）；`ui/theme/AppTokens.kt:113,132` |
| `appTheme` 默认值在三处写死 `"lumi"`：`SettingsUiState.kt:86`、`LaunchThemeController.kt:21/132`、`Theme.kt:146` | 连线：`DataStoreManager.kt:1244,1515` |
| `ShufangTheme` 自身：`MochiTheme(...)` **未传 `materials`** → 默认纯色材质（`LocalMochiMaterials = DefaultMaterials`，注释「默认全部纯色」）；`ShufangPalette.MochiKeyColor = #2B6A5A`（未覆盖的 mochi 语义角色会带出种子绿）；三态 `MorningWhiteColors / CoolGrayColors / OledBlackColors` 已定义但仅 2 个 Activity 可见 | `shufang/design/ShufangTheme.kt:24-216,366-390`；mochi 源码 `theme/MochiMaterials.kt:55-57`、`theme/MochiGlass.kt:11-89` |

**重构目标（§5/§7 落地）**：
1. `ShufangTheme` 成为全 App 唯一根主题（新建 `ShufangThemeHost` 或把 `EBookReaderTheme` 内部改为调用 `ShufangTheme`；所有 Activity 改包 `ShufangTheme`）。
2. `ShufangThemeMode` 接入 DataStore（新增 `shufangAppearanceMode`：`FOLLOW_SYSTEM / MORNING_WHITE / COOL_GRAY / OLED_BLACK`，默认 `FOLLOW_SYSTEM`，并迁移旧 `appTheme`/`darkMode`）；`appAccentColor` 只允许 `#007AFF`（默认）或纯黑 `#000000`（用户可选），删除 `lumi / lumi_chan / material3 / liquid_glass` 四套旧主题选项（阅读器纸张主题另见 `ThemeSettingsSheet`，不混用）。
3. `ShufangTheme` 传 `materials = mochiGlassMaterials(glass = MochiGlass(style = Regular, adaptive = false))`（PR #11 已做），并给所有 `MochiTabBar`/`MochiSheet`/`MochiDropdown` 提供 `LocalMochiBackdrop` 源。

### 1.2 导航骨架（`ui/navigation/`）

| 文件 | 关键行 | 作用 / 现状 |
|---|---|---|
| `Screen.kt` | 3-16 | 路由表：`Welcome("welcome")`、`Home("home")`、`Bookshelf("bookshelf")`、`Statistics("statistics")`、`Reader("reader/{bookId}")`、`Settings("settings")`、`HiddenLibrary("hidden_library")`、`Notes("notes/{bookId}")` |
| `NavGraph.kt` | 208 `ReaderRouter`；450 `MainNavGraph`；1245-1335 主题/背景/菜单 Host；1436-1676 `NavHost`（HiddenLibrary/Reader 等）；1685-1876 常驻 `MainTabsPager`；1944-2108 底部导航 `AnimatedVisibility`；2071-2106 `ShufangBottomDock`；2347 `NotificationBannerHost` | 一级页 **不在 `NavHost` 里**，而是 `MainTabsPager` 的 3 个 page（0 Home / 1 Bookshelf / 2 Statistics，见 1716-1858）；打开书籍用 `bookReaderTransition` 共享元素过渡；`LumiBackgroundHost` 包在 1274；仍持有 `hazeState`(612) 与旧 `layerBackdrop` 捕获逻辑 |
| `MainTabsPager.kt` | 308 行 | 横向 pager（带预测性返回跟手），背景由 NavGraph 传入 `AmbientGlow(...)` |
| `ShufangBottomDock.kt` | 52-58 `ShufangDockTab { HOME("主页",house), BOOKSHELF("书架",library), FAVORITES("收藏",bookmark), STATISTICS("统计",chart-column) }`；123-182 `ShufangBottomDock`（透传 `MochiTabBar`）；194-281 `ShufangDockAccessory` | **唯一已真实渲染的 mochi 组件**。NavGraph 2057 只传 `HOME/BOOKSHELF/STATISTICS`，`FAVORITES -> Unit` 是空占位（正好留给「网页收藏」Tab） |
| `HomeBottomBar.kt` | 143 `HomeBottomBar` | **已无调用点**（`grep "HomeBottomBar("` 只命中定义），但仍在 `NavGraph.kt:195` import 了 Haze 并写进 `hazeState` 传参 → 随 §3.2 整体删除 |
| `FloatingTabBar.kt` | 150?（1436 行，含 36 处 backdrop、3 行 Haze import） | 仅在 `useSideNavigation`（横屏/宽屏侧栏）分支使用：`NavGraph.kt:2030-2054`（`FloatingImportButton` + `FloatingTabBar`） |
| `ListeningMiniPlayer.kt` | 65/79/195 Haze | 横屏侧栏底部的听书迷你条（`NavGraph.kt:2116-2132`）；竖屏已由 Dock `accessory` 槽位替代 |
| `NavigationBackdropPolicy.kt` | 12 行 | 决定哪些路由禁止全局玻璃 capture（阅读器路由禁止） |

### 1.3 组件体系现状（一句话：mochi 是「孤岛」，上游自绘是「大陆」）

| 体系 | 现状 | 典型文件 |
|---|---|---|
| `mochi-compose:0.6.6`（`ui.feice.mochi.*`） | 仅 6 个文件 import：`ShufangTheme`、`ShufangBottomDock`（唯一渲染）、`ShufangHomeCards`（主页三卡）、`BookCoverHardcover`（书架无字网格 `BookshelfScreen.kt:159,2322`）、`ShufangReaderOverlay`（**0 调用点**）、`WebBookmarkCard`（**0 调用点**） | — |
| 上游自绘 `LiquidGlass*` + `com.kyant.backdrop` | 118 个文件引用；71 个文件 import `com.kyant.backdrop`；含 `LiquidGlassSurface/Button/IconButton/Dialog/Switch/SegmentedControl/AnchoredLiquidGlassMenu/LiquidGlassMenuHost/PillSlider/ProgressiveTopBlur` 等 | `ui/components/LiquidGlass*.kt`、`AnchoredLiquidGlassMenu.kt`（1740 行）、`FloatingTabBar.kt`（1436 行） |
| `Haze` | 4 文件 7 import | `FloatingTabBar.kt`、`HomeBottomBar.kt`、`NavGraph.kt`、`ListeningMiniPlayer.kt` |
| Compose Material 3（非 Expressive 专门依赖，BOM 2026.06.01 → material3 1.4.0 含 expressive API） | 全仓大量 `androidx.compose.material3.Text/Icon/Button/…`，但无系统 M3E 组件规范 | — |
| `miuix` | **未接入任何依赖**（`app/build.gradle.kts` 无 miuix 坐标） | — |

---

## 2. 逐屏盘点（文件 · 行号 · Composable · 技术栈 · 问题）

> 图例：`[自绘]` 上游 Compose 自绘 + `backdrop` 玻璃；`[M3]` 直接 Material3；`[Mochi]` 已用 mochi-compose；`[Haze]` 用 Haze；`[旧图]` 用 lumi 暖色图/渐变。

### 2.1 启动页与欢迎流程

| 屏 | 文件:行 | 主要 Composable | 现状 | 问题 |
|---|---|---|---|---|
| 启动页 | `ui/splash/SplashScreen.kt:56-195` | `SplashScreen(modifier, breathing)` | `[自绘]` 径向 accent 光晕（70-77：`accent.copy(alpha=0.07~0.09)`）+ `SplashBook`（书页呼吸动画）+ 衬线体字标 `SHUFANG`（103-111：**"LUMI" 字样已改成 `lumi` 变量名，实际文本是 "SHUFANG"**） | 砖红 accent 时 halo 发红；`LumiCodename.CURRENT` 仍是上游彩蛋名（`ui/brand/LumiWordmark.kt`），需核对显示文案；纯 Compose 启动页与系统 Splash（`splash_background*.xml`）两套 |
| 启动 Launcher | `ui/splash/LauncherActivities.kt:1-58`（含 10 个别名 Activity：`SplashLaunchActivity`、`ClassicDirectLauncherActivity`、`Lumi2Auto*`、`LumiChan*` 等）+ `BrandedSplashTiming.kt` | 无 UI | 仅按 `AppIconStyle` 切换启动 Activity | 旧名 `Lumi2/LumiChan` 仍在清单元数据；`res/drawable/splash_background_dawn.xml`、`splash_light/dark.webp`、`ic_lumi2_*.xml` 需按大瘦身清理 |
| 启动内容门 | `ui/navigation/ReaderOpeningPlaceholder.kt:73 行` | `ReaderOpeningPlaceholder` | 阅读器打开前的纯色占位 | 用 `AppColors.PageBg`（旧 token） |
| 欢迎流程 | `ui/welcome/WelcomeScreen.kt:205-984`；`WelcomeFeatureStories.kt:90-285`；`WelcomeActivity.kt:123` | `WelcomeScreen`、`LanguageAndEInkPage`(410)、`WelcomeActionButton`(353) | `[自绘][旧图]` `WelcomeScreen.kt:577` 调 `brand.LumiDawnBackground()` —— accent 大光斑 + 30° 偏色 + 补色小光斑（`ui/brand/LumiDawn.kt:122-150,199-280`） | 砖红 accent 时是粉红/橙黄渐变；`welcome_theme_*.webp`（3 张）旧预览图；PR #11 已把「升级后自动弹更新日志欢迎页」跳过（`WelcomeInstallState.kt`），但欢迎流程本身未换装 |

### 2.2 导航与底栏

| 组件 | 文件:行 | Composable | 现状 | 问题 |
|---|---|---|---|---|
| 一级页分页 | `ui/navigation/MainTabsPager.kt:1-308` | `MainTabsPager` | `[自绘]` `HorizontalPager` + 预测性返回；背景槽 `background` 由 NavGraph 传 `AmbientGlow`（NavGraph:1723-1728） | AmbientGlow 暖色源；背景 capture 与 `backdrop` 强耦合（NavGraph:1310-1335） |
| 底部 Dock（竖屏） | `shufang/ui/components/ShufangBottomDock.kt:123-182`；接线 `NavGraph.kt:2056-2106` | `ShufangBottomDock` → 官方 `MochiTabBar` | `[Mochi]` 搜索布局：左胶囊 3 项（主页/书架/统计）+ 右独立放大镜圆钮 + TTS 附件条（`ShufangDockAccessory` 2059-2070）+ 搜索提交把 `bookshelfSearchRequest` 传给书架 | ① 死白不透明（§0.1#5，PR #11 已修）；② `FAVORITES` 未接入；③ 附件条只接 `listeningPlayer` 未接 TTS 状态；④ 搜索只搜"书名、作者"（本地），无必应轻搜行；⑤ `collapsed` 只在有 `listeningPlayer` 时传入（2102） |
| 侧栏导航（横屏/宽屏） | `NavGraph.kt:2030-2054`；`FloatingTabBar.kt`；`HomeBottomBar.kt`（死代码） | `FloatingImportButton`、`FloatingTabBar(vertical=true)` | `[自绘][Haze][backdrop]` 旧版胶囊侧栏 + `hazeChild` 磨砂 + import 圆钮 | 与竖屏 `MochiTabBar` 风格割裂；应改用 mochi 的 `MochiNavigationRail`（已核实存在：`navigation/MochiNavigationRail.kt`）或至少复用同一配色；删除 `HomeBottomBar.kt`、Haze |
| 听书迷你条（侧栏） | `ui/listening/ListeningMiniPlayer.kt:65-195` | `ListeningMiniPlayer` | `[Haze]` `hazeState` 参数 + `floatingBarPlainSurface` | 竖屏已有 Dock accessory；横屏可继续用但需去掉 Haze/backdrop，改纯色或 mochi `MochiGlassCapsule` |
| 全局通知横幅 | `NavGraph.kt:611,2347`；`ui/components/NotificationBanner.kt`（473 行） | `NotificationBannerHost` | `[自绘][backdrop]` 顶部下滑横幅（导入/同步/更新等 transient message） | **含远程运营公告 Banner**——按追加决定属于「消息通知/公告体系」，随大瘦身删除；本地 transient toast 改用 `MochiToastHost`（mochi 已核实存在） |

### 2.3 主页（正在阅读）

| 项 | 文件:行 | Composable | 现状 | 问题 |
|---|---|---|---|---|
| 主页根 | `ui/home/HomeScreen.kt:153-495` | `HomeScreen` | `[自绘]+[Mochi 三卡]`；`spaceHomeEnabled==true` 时走 `LumiSpaceHome`（269-296，隐藏玩法） | 背景 `AmbientGlow(rememberCoverColors(lastReadBook?.coverPath))`（249-251）+ `AppColors.PageBg`；`HomeHeader`(500-589) 头像点击→`SettingsActivity`（316-320）；`ImportHint`(591-629，空书架时显示「在此处管理您的本地 PDF 和 EPUB 图书 / 导入」大白卡)；有书时用 `ContinueReadingHeroCard`(347-355)、`RecentlyReadCompactCard`(384-390)、`ReadingGoalGaugeCard`(423-432) |
| 旧主页卡片（仍编译但主路径已被替换） | `HomeScreen.kt:630-899 ContinueReadingCard`、`914-996 ReadingGoalCard`、`997-1035 ArcProgressBar`、`1101-1231 BooksReadGrid` | — | `[自绘]` | 死代码候选：`grep ContinueReadingCard(` 仅定义；随换装删除 |
| 周签到 | `HomeScreen.kt:1037-1100` | `WeeklyCheckIn` | `[自绘]` 7 天圆点，选中日用 `AppColors.Accent`（红） | 改 `MochiChip`/自绘冷灰胶囊 + `#007AFF` |
| 阅读目标 Sheet | `ui/home/ReadingGoalSheet.kt:1-737` | `ReadingGoalSheet` | `[自绘][backdrop]` | 换成 `MochiSheet` + `MochiStepSlider`/`MochiSlider` |
| 导入弹层 | `ui/home/ImportBooksSheet.kt:1-1171`；`ui/components/ExternalImportChoiceDialog.kt`；`ui/navigation/EbookContentPickerContract.kt:17-57` | `ImportBooksActionSheet`、`ImportBooksConfirmationSheet`、`EbookContentPickerContract`（M1 新增：HyperOS 友好 `ACTION_GET_CONTENT` + 回退 `OpenMultipleDocuments`） | `[自绘][backdrop]`；PDF/CBZ 文件类型渐变块 `ImportBooksSheet.kt:1142-1144`（`#DFA19C→#B95E5B`、`#E0B87C→#B07A3C` 暖色） | 换 `MochiSheet`；入口本身够浅（主页空态 1 击 / 书架 1 击） |
| 远程书库 | `ui/home/remote/*`（RemoteLibraryRoute/Screen/BookDetails/RemoteBrowserScreen 776 行等 13 文件） | `RemoteLibraryRoute` 等 | `[自绘][backdrop]` 自带一套 `RemoteBottomBar`/`RemoteBrowserControls` WebView 浏览器 | 与 `MochiBrowserSheet` 重复造浏览器；保留业务（WebDAV/OPDS 书库抓取）但 UI 换 `MochiSheet`/`MochiBrowserSheet`；可放到 M3 阶段 |

### 2.4 书架 / 书库

| 项 | 文件:行 | Composable | 现状 | 问题 |
|---|---|---|---|---|
| 书架根 | `ui/bookshelf/BookshelfScreen.kt:207-1831` | `BookshelfScreen` | `[自绘][Mochi 网格]` 6 种布局（`domain/model/BookshelfLayout.kt:4-23`：List=1, Grid=2, CompactGrid=3, CoverFlow=4, Spine=5, Tiles=6） | 路由默认布局由 `initialBookshelfLayoutMode` 决定；`WordlessBookshelfGrid` 仅在 2322 处用（`BookshelfCollection` 1832/2484 区域），List/CompactGrid/CoverFlow/Spine 未被替换 |
| 书架标题/面包屑 | `BookshelfScreen.kt:2485-2531 BookshelfTitle`；2800-3153 `BookshelfCapsuleHeader` | `BookshelfTitle`、`MainTabHeader`(2931) | `[自绘]` 标题「书库」在子文件夹时用 `AppColors.Accent`（2502，红）；文件夹名用楷体 `resolveAppFontFamily(KaiTi)`（2520）；`" > "` 分隔（2511） | 截图上「书库 > lumi」即此；PR #11 已统一标题色为黑 + 清空 lumi 文件夹；楷体标题与苹果风无衬线规范不符（`UI_GUIDELINES §3` 要求界面默认系统无衬线） |
| 书架头部胶囊 | `BookshelfScreen.kt:2931-3153` | `LiquidGlassIconButton` 编辑/更多、`MainTabHeader` | `[自绘][backdrop]` 搜索胶囊 + 筛选胶囊 `BookshelfFilterCapsule`(3201-3392) | 换 `MochiSearchBar` + `MochiChip`/`MochiDropdown` + `GlassCircleButton`(38dp 自绘 token) |
| `…` 菜单 | `BookshelfScreen.kt:2552-2718` `rememberBookshelfMoreMenu`；2610 导入、2621 排序、文件夹、同步、布局 | `LiquidGlassMenuItem`（AnchoredLiquidGlassMenu） | `[自绘][backdrop]` | 换 `MochiDropdown`（已核实 `basic/MochiDropdown.kt:219`） |
| 书籍网格项 | `BookshelfScreen.kt:3394-3721` `AnimatedBookGridItem`/`BookGridItem`；3723-3952 `FolderListItem`/`FolderGridItem`；`shufang/ui/components/BookCoverHardcover.kt:155 HardcoverBookCover,424 WordlessBookshelfGrid` | 网格用 `[Mochi]` `WordlessBookshelfGrid`；列表/文件夹自绘 | 列表项含封面 + 标题 + 作者 + 进度；文件夹为旧 `FolderCover` | 网格已到位；列表项改 `MochiListRow`；文件夹卡用 `MochiRoundedRectangle` |
| `+` 导入框 | `BookshelfScreen.kt:3954-3997 AddBookListItem`（列表）、`4000-4043 AddBookItem`（网格虚线框） | `AddBookItem`、`AddBookListItem` | `[自绘]` 虚线 Canvas + `+` + 「导入图书」（PR #11 已改白卡细线） | 蓝图建议：直接复用 `MochiFloatingActionButton` 或 `GlassCircleButton` + `MochiLucideIcon("plus")`，网格末位改成「白底 0.5dp 描边圆角卡 + 居中 `+`」即可 |
| 空态 | `ui/components/EmptyState.kt`（82 行） | `EmptyState` | `[自绘][旧图]` | 换 `MochiEmptyState`（已核实 `basic/MochiEmptyState.kt:46`） |
| 文件夹 Sheet | `ui/bookshelf/BookshelfFolderSheets.kt:1-682`；`BookTagBottomSheet.kt`；`BookContextMenuOverlay.kt`(622，backdrop)；`FolderContextMenuOverlay.kt`(360)；`BookContextMenuState.kt`；`FolderContextMenuState.kt` | `BookshelfFolderSheets`、`BookContextMenuOverlay`、`FolderContextMenuOverlay` | `[自绘][backdrop]` | 换 `MochiSheet` + `MochiContextMenu`（`basic/MochiContextMenu.kt:87,257`） |
| 书架搜索浮层 | `ui/bookshelf/BookshelfSearchOverlay.kt:181-383` | `BookshelfSearchOverlay`（`BookshelfSearchLauncher` 120） | `[自绘]` 全屏 morph 搜索 + 本地过滤（218-220 `filterBookshelfSearchResults`），只有本地书库结果 | 需在结果列表顶部加「必应轻搜：『query』」行（`BingSearchHelper.buildRequest`）→ 打开 `MochiBrowserSheet` |
| 其它书架页 | `BookshelfCategoriesActivity.kt`(1331)；`BookshelfCategoryBooksActivity.kt`(179)；`CoverSearchActivity.kt`(777，Bing/百度/Google 图片搜封面，`CoverSearchEngine.kt:15-31`)；`BookMetadataRepairSheet.kt`(194) | — | `[自绘][backdrop]` | 保留业务；UI 换 mochi；`CoverSearchEngine.buildWebSearchUrl`(24-31) 与 `BingSearchHelper` 收敛为一处 |
| 旧布局引擎 | `ui/bookshelf/CoverFlowBookshelf.kt:83`、`CoverFlowScene/Parts/Geometry/Materials/Atmosphere`；`ui/bookshelf/spine/SpineBookshelf.kt:190`（木书架渐变 `1446-1448`：`#C89B6D→#94653F` 浅色、`#6B4A33→#452E1F` 深色、书脊板 `#C9A777` `BookSpine.kt:304,374`）；`ui/bookshelf/tiles/*`（Tile 官方版专属） | — | `[自绘][旧图]` 暖木色 | 蓝图：M2 只保留 **Grid（默认 2 列无字）+ List** 两种官方布局；CoverFlow/Spine/Tiles 收进「实验布局」或随瘦身 PR 删除（与 `m2-deep-slim` 对齐） |

### 2.5 阅读统计 / 报告

| 项 | 文件:行 | Composable | 现状 | 问题 |
|---|---|---|---|---|
| 统计页根 | `ui/statistics/StatisticsScreen.kt:64-201` | `StatisticsScreen` | `[自绘]` 背景 `AmbientGlow(listOf(insightsAccent(), Indigo, Teal), intensity=.8f)`（109-111）；`MainTabHeader`(135) + `ScopeSelector`(145)；列表 `InsightsSummary`(164)、`InsightsMetrics`(179)、`ActivityCalendar`(187)、`ActivityBreakdown`(191)、`AnnotationInsights`(192)、`TopBooksCard`(193)、`ReadingHighlights`(194) | 截图的「统计」页粉黄渐变 + 红色「本周概览」图标即此；PR #11 仅删了 AmbientGlow（浅色）；内部组件仍是旧自绘 |
| 子组件 | `ui/statistics/ReadingInsightsUi.kt`（825 行：`InsightsCard`87、`ScopeSelector`118、`PeriodNavigation`167、`InsightsSummary`183、`InsightsMetrics`221、`ActivityBreakdown`239、`ActivityBars`535/551、`ActivityCalendar`409、`ReadingDaySheet`777）；`InsightsDesign.kt`（500 行：语义色 181-185 `Orange #FF9500/Pink #FF2D55/Yellow #FFB800/Red #FF3B30`、`InsightsCardHeader`235、`MetricTile`288、`MetricGrid`321、`ReadListenRing`336、`InsightsProgress`364、`InsightSegmented`383、`InsightsSkeleton`412）；`StatisticsCharts.kt`(108)；`StatisticsPeriod.kt`；`ReadingFeatureTheme.kt`；`report/ReadingReportPeriod.kt` | — | `[自绘]` 卡片/分段/进度条全部自绘；`InsightSegmented` 是自绘分段器 | 映射：`InsightsCard`→`MochiSurface`/M3 `ElevatedCard`；`ScopeSelector`/`InsightSegmented`→`MochiSegmentedControl`；`InsightsProgress`→`MochiWavyProgressBar` 或 `MochiProgressRing`；`MetricTile`→`MochiListIconTile`/自绘 token；`ActivityBars`→`MochiBarChart`/`MochiLineChart`（`chart/MochiBarChart.kt:43,93`、`MochiLineChart.kt:57,117`）；`ReadListenRing`→`MochiSectorChart`/`MochiProgressRing`；`InsightsSkeleton`→`MochiSkeleton`；`ReadingDaySheet`→`MochiSheet` |

### 2.6 设置主页与核心子页

| 页面 | 文件:行 | Composable / 入口 | 现状 | 问题 |
|---|---|---|---|---|
| 设置主页 | `ui/settings/SettingsScreen.kt:83-313` | `SettingsScreen` → `AdaptiveSettingsOverview`(158) → `SettingsOverviewContent`(AdaptiveSettingsOverview.kt:35-63) + `CollapsingSettingsScaffold`(311 行，backdrop) + `SettingsSearchLayout`(374 行，backdrop) | `[自绘][backdrop]` **overview 区**：头像卡(172-230 点击改头像/昵称)、`EditionMembershipEntry`、**授权文件夹**(234-236)、`EditionTagManagementSettingsEntry`；**preferences 区**：分组一 `阅读设置`(245) / `显示与外观`(249) / `语言`(254) / `隐私`(259) / `存储`(263) / `备份`(267)；分组二 `第三方服务`(273) / `关于应用`(277) / `赞助`(281) / `反馈`(285)；右上角动作钮 = **公告历史**（162-166，按追加决定删除） | 分类项 `CategoryItem` 用 `LiquidGlassSurface`+图标彩块（`SettingsTileColors`）；标题字体楷体；`SettingsActivity.kt:85` 未包 `ShufangTheme`；信息层级可再压平（见 §6） |
| 设置搜索索引/布局 | `SettingsSearchCatalog.kt`（243 行；219-221 日志中心直达）、`SettingsSearchIndex.kt`(80)、`SettingsSearchLayout.kt`(374) | `settingsSearchCatalog` | `[自绘][backdrop]` 拼音/中英关键词搜索（如 `"shuang ri zhi zhen duan zhong xin | ri zhi"`） | 搜索是好东西，保留并换 `MochiSearchBar` + `MochiList` |
| 设置二级壳 | `ui/settings/DetailActivity.kt:46-289`；`SettingsDetailScreens.kt:207 DetailPage`、`CollapsingPageScaffold.kt`(268，backdrop) | `DetailPage` | `[自绘][backdrop]` 大标题折叠顶栏 | 换 `MochiLargeTitleScaffold`/`MochiTitleBar` |
| 阅读设置 | `SettingsDetailScreens.kt:270-541 ReadingSettingsDetail`；`ReaderCustomizationScreens.kt`(1145)；`ReaderSettingsPreviewActivity.kt`(2352)，`ReadingSettingsPreviewViewModel.kt` | `ReadingSettingsDetail` | `[自绘][backdrop]` 阅读正文主题（纸张/字体/排版） | 阅读正文主题属于阅读器，不动业务；UI 壳换 mochi/M3E |
| 显示与外观 | `SettingsDetailScreens.kt:1012-1229` | `DisplayDetail` | `[自绘][backdrop]`：外观区 `AppThemeGridSettingRow`(1047) 选项 = 「扁平(lumi) / Material 3 / 液态玻璃(设备支持时) / ？」(1018-1025，`lumi_chan` 彩蛋)；`ThemeColorSettingRow`(1052 强调色弹窗 `ThemeColorDialog` 1282)；深色模式下拉(1055)；图标样式(1063)；界面图标风格(1079)；字体区(1093-1123 全局字体/字号)；启动与书架(1125-1158)；墨水屏(1160-1169)；视觉效果(1171-1193) | **旧四主题是「扁平/液态玻璃」视觉包袱的入口**；蓝图改为三态外观（跟随系统/晨白/冷灰/OLED）+ 强调色（Apple 蓝/纯黑） |
| 存储 | `SettingsDetailScreens.kt:1513-2292`（`StorageOverview` 1739、`StorageCylinder` 1915、`StorageCategoryRow` 2124、`StorageUsageBar` 2294） | `StorageDetail` | `[自绘]` 存储圆柱可视化；分类色 `1482-1501`（`#E85D5D 电子书文件`、`#F5A623 封面图片`、`#E85D5D PDF`、`#C98A3C CBZ`、`1546 #FFB23F`） | 暖色硬编码改语义冷色/状态色 |
| 备份恢复 | `SettingsDetailScreens.kt:2321-2450 BackupRestoreDetail`；`ScheduledBackupSettings.kt`(156) | — | `[自绘][backdrop]` | 换 `MochiListSection`/`MochiSwitch`；保留业务 |
| 关于应用 | `SettingsDetailScreens.kt:2451-2579`；`LumiAboutHeader.kt:1-168`（`Image(R.drawable.about_header)` 116、`about_header_lumi_chan` 127；彩蛋点击 91-113；版本号 40sp） | `AboutDetail`、`LumiAboutHeader` | `[旧图]` 上游票根/粉紫头图；卡片行里 `official_qq_group` 实际打开 GitHub issues（2529-2538，语义错位）；`github_discussions` 同样指向 issues（2540-2549） | PR #11 已重做 Apple 极简风关于页（居中图标+版本+开源/日志/许可）；蓝图要求一并删除 `about_header*.webp` 与 `LumiAboutHeader.kt` |
| 双日志诊断中心 | `ui/settings/LogCenterActivity.kt:28-97`；`shufang/feature/diagnostics/LogCenterScreen.kt`（1462 行）；`shufang/feature/diagnostics/LogCenter.kt`；`EBookReaderApp.kt:89` 初始化 | `LogCenterActivity` → `LogCenterScreen(controller, palette=rememberLogCenterPalette(isDark))` | `[Mochi 主题 + 自绘]` `ShufangTheme(mode = shufangMode)` 包裹；已支持总开关（默认关）/默认永久/按时间或大小 OR 先到先删/双视图/JSON·TXT·Markdown 导出 | **入口太深**：基线只在 `FeedbackActivity.kt:176-180`（设置→反馈→日志中心 = 3 击）和设置搜索索引（`SettingsSearchCatalog.kt:219`）；PR #11 已在设置二级分组加直链（Settings→日志中心 = 2 击）。见 §6 |
| 反馈 | `ui/settings/FeedbackActivity.kt:165-200` | `FeedbackOverviewPage` | `[自绘][backdrop]` 诊断采集(170-174)、日志中心(176-180)、GitHub issues 外链(186-198, ACTION_VIEW 202) | 反馈页保留；外链改 `MochiBrowserSheet` |
| 诊断采集 | `DiagnosticActivity.kt:23`；`FeedbackActivity.kt:204+ DiagnosticPage` | — | `[自绘]` 诊断会话/截图/导出 | 保留业务，壳换 mochi |
| 政策/条款/许可/更新日志 | `BundledPolicy.kt`；`SettingsDetailScreens.kt:2625-2727 ChangelogDetail`；`WebViewActivity.kt:79`；`PolicyUpdateDialog.kt`；`AppUpdateDialog.kt` | — | `[自绘]` WebView 打开 assets 内 HTML（`privacy.html`/`terms.html`/`licenses.html`）；旧版本回退 `ACTION_VIEW` 到 GitHub（BundledPolicy.kt:25） | 外链改 `MochiBrowserSheet`；更新检查弹窗保留（非公告体系），但按大瘦身 PR 裁决 |
| 其它设置子页 | `AppIconStyleScreen.kt:232`（含 `ic_launcher_lumi_chan` 89-90）；`AuthorizedFoldersScreen/Activity`(157/128)；`ListeningPreferencesScreen.kt`/`ListeningPageSettingsActivity.kt`；`ExternalTtsSettingsScreen.kt`(1149)；`TranslationSettingsScreen.kt`；`WebdavSettingsScreen.kt`(694)；`WebdavLogScreen.kt`；`SelectionMenuSettingsScreen.kt`(184)；`VisualMotionSettingsScreen.kt`；`RuleManagementScreens.kt`/`RuleManagementEditors.kt`；`NoticeHistoryScreen.kt`（**删除**）；`SponsorActivity.kt`(314)；`StorageVisualization.kt` | — | 多数 `[自绘][backdrop]` | 按大瘦身 + mochi 换壳；图标样式页只保留「随身书房 2」等新图标，删 `LUMI_CHAN` 选项与旧图 |
| 公告历史（**不保留**） | `NoticeHistoryScreen.kt`、`DetailActivity.kt:140`、`SettingsScreen.kt:162-166`、`SettingsSearchCatalog.kt:74`、`ReceivedNotice.kt`、`ReceivedNoticeJson.kt`、`DataStoreManager.kt:3729-3740`、`RemoteNoticeDialog.kt`、`NotificationBanner.kt`、`MainActivity.kt:266,1091,1119,1228-1240,1321` | — | `[自绘]` 远程运营弹窗 + 公告历史列表 | **按用户追加决定：新 UI 蓝图一律不保留消息通知/公告入口**（只保留 TTS、导入/转换、定时备份这类系统状态通知：`service/TtsNotificationManager.kt`、`pdfconversion/PdfConversionWorker.kt`、`data/backup/ScheduledBackupWorker.kt`） |

### 2.7 书籍详情 / 笔记批注 / 搜索

| 页面 | 文件:行 | Composable | 现状 | 问题 |
|---|---|---|---|---|
| 书籍详情 | `ui/bookshelf/BookDetailsActivity.kt:135`（Activity）、`261-429 BookDetailsScreen`、430 `BookHero`、447 `MetricGrid`、531 `ReviewEntryCard`、734 `FloatingDetailTag`、800 `EditBookDialog` | `BookDetailsScreen` | `[自绘][backdrop]` 封面主视觉 + 指标 + 信息卡 + 标签浮条 + 书评入口 | 换 `MochiLargeTitleScaffold`/`MochiListSection`/`MochiSurface`；外链（作者/来源）走 `MochiBrowserSheet` |
| 书评 | `ui/bookshelf/BookReviewActivity.kt:127,222 BookReviewScreen,340 BookReviewHero`；`BookReview.kt:72`（`#FFB938` 星色） | — | `[自绘][backdrop]` | 保留；星色改 `#FF9500` 语义橙或 `#007AFF` |
| 本书笔记/书签 | `ui/bookshelf/BookNotesScreen.kt:110-409`（`SegmentedTabBar` 411、`NoteList` 455、`BookmarkList` 517、`HighlightNoteItem` 564、`BookmarkItem` 669、`ExportBookmarksButton` 736；`parseColor` 811-817 含 `#E85D5D` 兜底 815） | `BookNotesScreen` | `[自绘][backdrop]` 已自绘 `SegmentedTabBar` | 换 `MochiSegmentedControl` + `MochiList`；`#E85D5D` 兜底改 `#007AFF` |
| 全书批注流（抽屉卡入口） | `ui/bookshelf/AnnotationFeedScreen.kt:114-311`（`AnnotationFeedList` 313、`AnnotationFeedSearchField` 409、`RuleHighlightToggle` 564）；`AnnotationFeedActivity.kt:71` | `AnnotationFeedScreen` | `[自绘][backdrop]` | 换 mochi 列表 + `MochiSearchBar` |
| 全库搜索 | 书架内 `BookshelfSearchOverlay`(§2.4) + 底栏搜索圆钮 | — | `[自绘]` | 加必应轻搜行 |
| 封面搜索 | `ui/bookshelf/CoverSearchActivity.kt:220/537/651`；`CoverSearchViewModel.kt`；`CoverSearchEngine.kt:8-57` | — | `[自绘][backdrop]` 内嵌 Web 搜索图片 | 保留；图片搜索用 `MochiBrowserSheet` 或 WebView 壳 |

### 2.8 阅读器壳层（最重：ReaderScreen 14,424 行 / RasterReaderScreen 5,166 行 / EpubWebViewReader 4,717 行）

| 部件 | 文件:行 | Composable | 现状 | 问题 |
|---|---|---|---|---|
| 路由入口 | `ui/navigation/NavGraph.kt:208-448 ReaderRouter`；391 `EBookReaderTheme`（**无 ShufangTheme**）；`ui/reader/ReaderScreen.kt:1290 ReaderScreen`、1323 `ReaderScreenContent`；`RasterReaderScreen.kt:466`（PDF/CBZ） | — | 引擎分派：`format.isRasterPageFormat || epubComicReader` → `RasterReaderScreen`（NavGraph:369）；否则 `ReaderScreen`；`isMarkdownNative` = `uiState.book?.format?.name == "MARKDOWN"`（ReaderScreen.kt:1527），走内部分支 `MarkdownNativeReader`（`MarkdownNativeReaderOrientation.kt:12` → `MarkdownNativeReaderContent` 53） | MD 渲染核待接替（§4.1） |
| 顶栏 | `ReaderScreen.kt:7485-7714 ReaderTopBar`、`7716-7760 ReaderMoreMenu`、`7762-7794 ReaderTopBarButton`、`7796-8000 AidControls`；`ReaderControlGrid.kt`(805)、`RasterReaderScreen.kt:2740 PdfTopBar` | `ReaderTopBar`、`ReaderTopBarButton`、`PdfTopBar` | `[自绘][backdrop]` `controlBackground` 硬编码 `#3A3A3C/#F2F2F7`（7524-7530）；更多菜单走 `AnchoredLiquidGlassMenu` | 换 `ReaderFourCornerOverlay`（已存在 `shufang/ui/components/ShufangReaderOverlay.kt:146`，**0 调用**）或按 iOS 27.2 四角分工重排 |
| 底栏/目录胶囊/Aa | `ReaderScreen.kt:8043-8341 FloatingReaderMenu`、`8407-8676 CatalogCapsule`、`8718-8805 ActionCapsule`；`ReaderControlVisuals.kt` | — | `[自绘][backdrop]` 胶囊背景 `capsuleBgColor` 传入；Aa 按钮打开 `ThemeSettingsSheet` | 换防透字磨砂胶囊（`white 92%` / `#1C1C1E 94%`）；底部仅 150×2dp 进度线 |
| Aa 面板 | `ui/reader/ThemeSettingsSheet.kt:232-1098 ThemeSettingsSheet`；`2535-3441 AdvancedSettingsSheet`（90 处 LiquidGlass 引用）；`1100 ReaderThemeSuiteSelector`、`1702 ReaderBackgroundSelector`、`1849 BackgroundPresetItem`、`223 ReaderSepiaBg #F5E6D3` | 两块 Sheet | `[自绘][backdrop]` 整张 Sheet 走 `LiquidGlass`/`backdrop` 且体积 5,169 行 | 换 `MochiSheet`（顶圆 28 底方）+ 内部 `MochiSlider`/`MochiSegmentedControl`/`MochiSwitch`；保留全部阅读主题业务（主题套件/自定义背景/字体/排版/亮度/翻页） |
| 目录 / 书签 / 搜索 | `ReaderScreen.kt:10399-10909 TocSheet`、`11462-11636 SearchSheet`、`11638-11904 NetworkSearchSheet`、`13459-13489 ReaderBookmarkRemarkSheet`、`13711-13871 NotesListSheet`、`14137-14274 ReaderFootnoteBubbleOverlay`；`LocalDictionarySheet.kt:352`（backdrop） | — | `[自绘][backdrop]` | 全部换 `MochiSheet`；脚注气泡复用为「防透字」样式接 md-engine `onFootnoteTap` |
| 选区菜单/批注/高亮 | `ReaderScreen.kt:12342-12848 SelectionMenuOverlay`（12964 `replaceAccent=#FF6268`、13704 `HighlightYellow=#FFEB3B`）；`HighlightRulesSheet.kt`(1553)；`ReplacementRulesSheet.kt`(795)；`AutoReading…`；`engine/GlassSelectionLens.kt`(320) | — | `[自绘][backdrop]` 放大镜也是玻璃 | 高亮色属阅读器内容语义可保留；UI 壳换 mochi；`GlassSelectionLens` 的 backdrop 采样按防透字死线改为纯色/磨砂 |
| 外链打开 | `ReaderScreen.kt:7171-7184 isExternalBookLink/openExternalBookLink` → 7182 `Intent.ACTION_VIEW`；`6660-6690 ReaderExternalLinkDialog`（**现有确认弹窗**） | `ReaderExternalLinkDialog` | `[自绘][backdrop]` 弹窗询问后 `ACTION_VIEW` 跳出 App | **必须改 `MochiBrowserSheet`（§4.4）**；md-engine `onExternalLink` 也走同一入口 |
| 角落信息 | `ReaderScreen.kt:6713-7080 ReaderPageCornerOverlay/CornerStatusRow/TimeStatus/Battery`；`ReaderCornerLayout.kt`(22)；`ReaderTitleCapsule.kt`(71) | — | `[自绘]` 阅读器四角时间/电量/章节信息 | 保留选项，样式并入四角浮层 token |
| PDF/CBZ 光栅阅读器 | `RasterReaderScreen.kt:466-2379`；`2381 PdfPagerPage`、`2643 PdfSpreadPage`、`2740 PdfTopBar`、`2991 PdfBottomMenu`、`3194 PdfConversionBottomSheet`、`RasterImageAdjustmentSheet.kt:128`；`RasterReaderActions.kt`(182) | — | `[自绘][backdrop]` `pdfGlassBackdrop` 1431-1467；墨色默认 `#D6C58D` 4515/4541 | 顶/底栏换四角浮层；`PdfConversionBottomSheet` 换 `MochiSheet`；去掉 `pdfGlassBackdrop` 实时折射（WebView/页面之上 → 防透字死线） |
| EPUB WebView | `EpubWebViewReader.kt:580 EpubWebViewReaderContent`（4,717 行）；`configureReader` 4236；`EpubRenderSession.kt:88-121 assetLoader`（domain=`appassets.androidplatform.net`，见 `BookRenderSession.kt:64`） | — | WebView 正文 + JS 桥（`addJavascriptInterface` 见 `EpubWebViewReader` 内部）；页面外所有浮层用 `activeReaderGlassBackdrop`（3390-3421、6075-6078） | 正文上方**所有浮层禁止 backdrop 实时折射**（用户铁律 #4）→ 改 `white 92%/#1C1C1E 94%` 实底+轻影；`WebViewAssetLoader` 是接 md-engine 的现成落点 |
| 听书/TTS | `ui/reader/TtsPlayerPanel.kt:95 TtsPlayerOverlay,123 TtsPlayerPanel`；`TtsPlayerPanel.kt`(587)、`FullScreenTtsScreen.kt:86/123`、`TtsStartDialog.kt`、`TtsExitDialog.kt`、`ListeningResumePrompt.kt`、`ReaderTtsFloatingHost.kt`、`ListeningMiniPlayer.kt` | — | `[自绘][backdrop]` 多处 | 换 `MochiSheet`/`MochiSlider`；保留全部 TTS 业务 |
| TXT 编辑器/替换规则/其它 | `TxtEditorScreen.kt:125`、`TxtEditorActivity.kt:68`；`ReplacementRuleHelpContent.kt`；`HighlightRulesSheet.kt`；`LocalDictionarySheet.kt`；`TxtTocRuleHelpActivity.kt`；`finish/BookFinishPage.kt`(769) | — | `[自绘][backdrop]` | 保留业务，壳换 mochi；`BookFinishPage` 烟花动效保留但配色走冷色 |
| 选中/摘录分享 | `ui/excerpt/ExcerptActivity.kt:102/163 ExcerptSheet`、`ExcerptRenderer.kt:112`（引用 `lumi_chan_secondary_background`） | — | `[自绘][旧图]` | 摘录模板去掉 `lumi_chan_secondary_background` 背景图，改纯白/纯黑 + 细线；分享卡片模板用冷色 |

### 2.9 主题与视觉系统（`ui/theme/` + `shufang/design/`）

| 文件 | 关键行 | 用途 | 现状 / 问题 |
|---|---|---|---|
| `ui/theme/Color.kt` | 6-15, 39-43 | `PrimaryLight #007AFF`、`BackgroundLight #F2F2F7`、`BackgroundDark #000000`、**护眼 `ReaderSepiaBackground #F5E6D3`** | 基础冷色正确；只是默认 accent 被 `AppAccentColor.kt:9` 覆盖成 `#E85D5D` |
| `ui/theme/AppTokens.kt` | 23-45 locals；101 `KaiTi = res/font/lxgw_wenkai`；113 `LumiLightWindowBackground #F8F8F9`；115-178 `AppColors`（`Accent=LocalAppAccentColor`、`Destructive light #D92D3A / dark #FF6961`）；181-194 `AppType`；197-216 `AppSpace/AppRadius` | 旧设计 token | `LumiLightWindowBackground`、`Accent`、`Destructive` 需并入 `ShufangTheme`；`KaiTi` 被用于所有大标题（2520、411、129…）违反「界面系统无衬线」规范（应仅用于阅读正文/摘录） |
| `ui/theme/Theme.kt` | 41-123 `LightColorScheme/DarkColorScheme/EInk`；143-286 `EBookReaderTheme` | 旧 M3 主题桥 | 默认 `appTheme="lumi"`；`appAccentColor=DEFAULT_APP_ACCENT_HEX`；`LumiBackgroundHost` 挂载点 271-283；`LocalBackdropSamplingScale` 注入 257-258 |
| `ui/theme/LumiBackground.kt` | 48-93 `LumiBackgroundHost`；119-189 `LumiArtwork`（123-124 `R.drawable.lumi_chan_background` / `lumi_chan_secondary_background`）；`LumiBackgroundGeometry.kt` | 上游 `lumi_chan` 彩蛋主题背景插画 | 粉黄暖插画源；PR #11 已改为 `Box(modifier.background(AppColors.WindowBg))` 纯色；剩余 `LumiBackgroundGeometry.kt` 与两张 PNG 可删 |
| `ui/theme/LiquidGlassCapability.kt` | 24-29 | `effectiveAppTheme(appTheme, capability)` 把 `liquid_glass/lumi_chan` 降级为 `"lumi"` | 锁定旧主题体系，随重构删除 |
| `ui/theme/ReaderColors.kt` | 33/44/51-55 | 阅读器纸张主题（深棕 `accent #6C231D`、`#F5E6D3` 牛皮纸、`#D4736A`） | 属阅读器内容语义，保留；仅 UI 壳不跟随纸色 |
| `ui/brand/LumiDawn.kt` | 122-150 `dawnColors(accent,dark)`；199-280 `LumiDawnBackground` | 启动/欢迎光斑 | 粉黄渐变源（accent + shiftHue 34° + complement 180°）；改纯冷灰白/纯黑底，或只在 OLED 用极低透明度蓝光斑 |
| `ui/brand/LumiWordmark.kt` | 47-48 | 启动字标 | 保留（字标为 `SHUFANG` 文本） |
| `shufang/design/ShufangTheme.kt` | 27-216 tokens；366-390 `ShufangTheme` | 新三态主题 | 作为唯一根主题整合（§1.1）；`ShufangPalette.MochiKeyColor #2B6A5A` 应改为 `#007AFF` 或中性种子，避免未覆盖角色发绿 |
| `shufang/design/ShufangFonts.kt` | 21-71 | 霞鹜文楷规格（说"不随 APK 打包"） | **与现状不符**：`res/font/lxgw_wenkai.ttf` 实际 13.87 MB 已随包（`AppTokens.kt:101`、`EpubReaderFontResolver.kt:83` 在用）。文档/策略需对齐：要么保留内置（简化首启，体积可接受），要么按规格改为按需下载 |
| `ui/components/LumiCardSurface.kt`、`LumiControls.kt`、`LumiMorphText.kt`、`LumiTimePicker.kt`、`StatusGradient.kt`、`LiquidGlass*.kt`、`AnchoredLiquidGlassMenu.kt`、`GlassBitmapBackdrop.kt`、`ProgressiveTopBlur.kt` 等 | 见 §3.1 | 旧玻璃控件库 | 替换为 mochi `MochiSurface/MochiButton/MochiGlassCapsule/MochiDropdown` 后整组删除 |
| `ui/theme/AppShapes.kt`、`AppShapeDrawing.kt`、`G2ContinuousShape.kt` | — | 圆角/连续曲率 | 保留，但新页面圆角统一改 `MochiRoundedRectangle`（`ui.feice.mochi.shape`） |

### 2.10 其余二级/辅助界面（保留业务，换壳优先级 P2）

| 区域 | 文件（行数） | 说明 |
|---|---|---|
| 隐藏书架/隐私锁 | `ui/privacy/HiddenLibraryScreen.kt:83`(324)、`HiddenLibraryGate.kt`、`GateLayout.kt`(225)、`PasscodeKeypad.kt`(166)、`PasscodeDots.kt`、`ArchivedBooksScreen.kt`(108)、`SecureWindow.kt` | `[自绘][backdrop]` 密码键盘/栅栏；保留；换 mochi 数字键盘 `MochiKeypad`（已核实 `basic/MochiKeypad.kt`） |
| 记忆墙 / LUMI Space 首页 | `ui/space/LumiSpaceHome.kt:157`(1143)、`SpacePanel*.kt`、`MemoryCard.kt`(1389)、`wall/*`、`compose/*`、`stickers/*`、`SpaceColors.kt`（`#FF4F12/#FF7A45` 橙、`#F06292` 粉、`WallBackgrounds.kt` 暖纸 `#F6F1E8/#CBA77B/#C79964`） | 上游隐藏玩法（默认关闭，`spaceHomeUnlocked` 才出现，`SettingsDetailScreens.kt:1135`）；**它自带一整套暖色/贴纸/手账视觉**，与冷灰白规范冲突。蓝图建议：默认关闭不投入 UI 换装；若保留，仅做冷色 token 适配，禁止出现在一级入口/默认开启 |
| 分享/摘录/Widget | `ui/bookshare/BookShareActivity.kt:270`（票根渐变 `#F2D7A0→#C9955B`）、`ui/excerpt/*`、`widget/QuoteWidgetProvider.kt:60`（`R.font.lxgw_wenkai`） | 分享长图/摘录模板去掉暖色票根渐变；Widget 保留 |
| 远程书库/WebDAV | `ui/home/remote/*`、`ui/settings/WebdavSettingsScreen.kt`、`WebdavSyncBanner.kt`、`WebdavSyncStatusSheet.kt`(378)、`WebdavLogScreen.kt` | 保留业务；banner/sheet 换 mochi |
| 其他工具页 | `ui/reader/TxtEditorScreen.kt:125`、`ReplacementRuleHelpActivity.kt`、`TxtTocRuleHelpActivity.kt`、`ui/listening/*`、`ui/settings/SponsorActivity.kt`、`ui/welcome/*` | 保留业务；随批次换壳 |

---

## 3. 性能杀手与旧视觉包袱 · 全仓精准清点

### 3.1 `com.kyant.backdrop` / `third_party/backdrop`（实时折射玻璃）

**口径**：`grep -rl '^\s*import com\.kyant\.backdrop' app/src/main/java --include=*.kt` = **71 个文件 / 189 行 import**；另有 35 个文件只在注释里出现 "backdrop"（合计提到 106 个文件）。`third_party/backdrop/` 模块 33 文件 / 228 KB / 28 个 `.kt`。

#### 3.1.1 分类（按「重构时怎么处理」）

| 类别 | 文件数 | 处理策略 | 文件清单（import 行数） |
|---|---:|---|---|
| **A. 旧玻璃控件基座（整组删除）** | 13 | 换 mochi 后删文件 | `FloatingTabBar.kt(11)`、`LiquidGlassSurface.kt(10)`、`PillSlider.kt(10)`、`LiquidGlassSwitch.kt(10)`、`ProgressiveTopBlur.kt(9)`、`LiquidGlassSegmentedControl.kt(6)`、`LiquidMenuOptics.kt(5)`、`AnchoredLiquidGlassMenu.kt(5)`、`LumiCardSurface.kt(4)`、`StatusGradient.kt(3)`、`LiquidGlassDialog.kt(1)`、`GlassBitmapBackdrop.kt(1)`、`NotificationBanner.kt(1)`（公告体系另删） |
| **B. 导航/主题壳（随 PR5 换装删除）** | 5 | 改 mochi / ShufangTheme | `NavGraph.kt(4)`、`MainTabsPager.kt(3)`、`LumiBackground.kt(4)`、`LumiDawn.kt(2)`、`HomeBottomBar.kt(1)`（已无调用点） |
| **C. 主页 / 书架 / 统计 / 隐私 / 空间（逐屏换壳）** | 16 | 页面级替换 | `BookshelfScreen.kt(3)`、`SpineBookshelf.kt(3)`、`CoverFlowBookshelf.kt(2)`、`BookNotesScreen.kt(3)`、`AnnotationFeedScreen.kt(2)`、`BookReviewActivity.kt(2)`、`BookDetailsActivity.kt(2)`、`HomeScreen.kt(3)`、`ContinueReadingCardFrame.kt(3)`、`AuthorizedFolderBooksScreen.kt(3)`、`StatisticsScreen.kt(2)`、`HiddenLibraryScreen.kt(2)`、`LumiSpaceHome.kt(2)`、`ImportBooksSheet.kt(2)`、`RemoteBrowserScreen.kt(3)`、`RemoteThemedContent.kt(2)`、`RemoteBookDetailsScreen.kt(2)`、`RemoteSourceScreens.kt(1)`（共 18 项，其中 `RemoteSourceScreens.kt` 属 remote 组） |
| **D. 设置 / 反馈 / 诊断 / 分享 / 活动页** | 19 | 页面级替换 | `CollapsingSettingsScaffold.kt(3)`、`ReaderCustomizationScreens.kt(3)`、`SettingsDetailScreens.kt(2)`、`SettingsSearchLayout.kt(2)`、`SettingsActivity.kt(2)`、`CollapsingPageScaffold.kt(2)`、`SelectionMenuSettingsScreen.kt(2)`、`AuthorizedFoldersActivity.kt(2)`、`ReaderSettingsPreviewActivity.kt(2)`、`ExcerptActivity.kt(2)`、`BookShareActivity.kt(2)`、`MainActivity.kt(2)`、`SelectionMenuSettingsEditor.kt(1)`、`AnnotationTagSheet.kt(1)`、`RemoteLibraryRoute.kt(1)`、`RemoteBottomBar.kt(1)`、`AuthorizedFolderBooksActivity.kt(1)`、`dictionary/DictionaryUi.kt(1)`、`ui/listening/ListeningMiniPlayer.kt(1)` |
| **E. 阅读器层（WebView/正文之上 → 防透字死线重点）** | 20 | 全部改磨砂实底 / 换 mochi | `ReaderScreen.kt(3)`、`RasterReaderScreen.kt(3)`、`ThemeSettingsSheet.kt(2)`、`TxtEditorScreen.kt(1)`、`TxtEditorActivity.kt(2)`、`LocalDictionarySheet.kt(3)`、`HighlightRulesSheet.kt(1)`、`TtsStartDialog.kt(1)`、`TtsExitDialog.kt(1)`、`ReaderSearchNavigation.kt(1)`、`ListeningResumePrompt.kt(1)`、`PdfTextAnnotations.kt(1)`、`PdfTextSelectionActions.kt(1)`、`ReaderAnnotationTagControls.kt(1)`、`EpubComicSwitchDialog.kt(1)`、`finish/BookFinishPage.kt(1)`、`glass/…` 引擎侧不 import；`ReaderSettingsPreviewActivity.kt` 已计入 D |
| 合计 | **71** | — | 与附录 A 全表一致 |

> 说明：分类 C/D/E 有 1-2 个文件跨类，附录 A 以 `grep` 原样清单为准（71 行不重不漏）。

#### 3.1.2 关键工程约束（**不能盲删 `third_party:backdrop`**）

- `mochi-compose:0.6.6` 自己的玻璃引擎（`ui.feice.mochi.effect.glass.*`，`MochiBackdrop.kt`、`GlassMotion.kt`、`GlassBody.kt` 等至少 6 个文件）**直接 import `com.kyant.backdrop.Backdrop` / `backdrops.LayerBackdrop`**。
- 主仓 `app/build.gradle.kts:226-229` 全局 `exclude(group="io.github.kyant0", module="backdrop")`（避免与内置补丁版重复类），并在 `:257` 用 `implementation(project(":third_party:backdrop"))` 提供同包名实现。
- **结论**：
  1. 「清零 backdrop」指的是 **App 代码侧 71 个文件的 `com.kyant.backdrop` 直接引用全部消失**（grep 门禁：`app/src/main/java/app` 下 0 行，排除 `shufang` 与非 `third_party`）。
  2. `settings.gradle.kts:24` 与 `:257` 依赖**在 `mochi-compose` 仍引用 `com.kyant.backdrop` 期间必须保留**（或另开 PR 验证「去掉全局 exclude、删 `third_party:backdrop`、改由 `io.github.kyant0:backdrop:1.0.6` 供给 mochi」——属依赖治理，风险中，不与 UI PR 混做）。
  3. `ProgressiveTopBlur.kt`（9 行 backdrop import，265 行）是旧「顶部渐进模糊」特效，被 `CollapsingPageScaffold`、`CollapsingSettingsScaffold`、`SelectionMenuSettingsScreen`、`RemoteBottomBar`、`RemoteSourceScreens`、`RemoteBookDetailsScreen`、`LumiBackground` 引用（26 处 `progressiveBlurEnabled`/`ProgressiveTopBlur`）→ 随页面换 `MochiLargeTitleScaffold` 一并删。
  4. 阅读器 WebView 之上的 `readerGlassBackdrop`/`pdfGlassBackdrop`（ReaderScreen.kt:3401-3421、RasterReaderScreen.kt:1431-1467）必须在任何视觉验收前换成实底磨砂（这是用户真机翻车死线）。

### 3.2 `Haze` 全部引用点（4 文件 / 7 import）

| 文件 | import 行 | 使用点 | 处理 |
|---|---|---|---|
| `ui/navigation/NavGraph.kt` | 195-196 | 612 `HazeState()`；1325 根内容盒 `Modifier.haze(hazeState)`；2045/2049/2120 传给侧栏 `FloatingImportButton`/`FloatingTabBar`/`ListeningMiniPlayer` | 侧栏换 mochi `MochiTabBar`/`MochiNavigationRail` 后，删除 `hazeState` 参数与 `Modifier.haze` |
| `ui/navigation/HomeBottomBar.kt` | 61 | 152/234/244/252 透传 | **文件已无调用点，整文件删除** |
| `ui/components/FloatingTabBar.kt` | 153-155 | 238/254-265/275/340/375-422/1147/1172 `hazeChild` + `HazeTint` 磨砂胶囊 | 随竖屏 Dock 统一/侧栏换 mochi 后删除；文件本体属 A 类删除对象 |
| `ui/listening/ListeningMiniPlayer.kt` | 65 | 79/195 `floatingBarPlainSurface(material, CircleShape, hazeState)` | 改纯色或 `MochiGlassCapsule`，删 Haze 参数 |
| `app/build.gradle.kts` | 256 | `implementation("dev.chrisbanes.haze:haze:1.1.1")` | 以上 4 文件清零后删依赖（门禁：`grep -rn "dev.chrisbanes.haze" app/src` = 0） |

### 3.3 硬编码暖色 / 粉黄渐变 / 砖红 / 旧吉祥物

#### 3.3.1 必须改（与「禁米黄/暖黄/粉黄渐变/砖红」直接冲突）

| 文件:行 | 值 / 形态 | 说明 | 处理 |
|---|---|---|---|
| `domain/model/AppAccentColor.kt:9` | `DEFAULT_APP_ACCENT_HEX = "#E85D5D"` | 砖红总开关 | PR #11 已改 `#007AFF` |
| `ui/theme/AppTokens.kt:135` | `Destructive` 浅色 `#D92D3A` / 深色 `#FF6961` | 删除类按钮用色 | 统一 `#FF3B30`（`UI_GUIDELINES §2` 状态红） |
| `ui/bookshelf/BookshelfScreen.kt:3036` | `liquidScrimColor = Color(0xB8D92D3A)` | 编辑按钮砖红 scrim | 改 `#007AFF` 10% 或冷灰 |
| `ui/bookshelf/BookshelfSearchOverlay.kt:624,803` | `favoritePink = #E85D5D / #FF8A80` | 收藏高亮 | 改 `#007AFF` / `#0A84FF` |
| `ui/bookshelf/BookNotesScreen.kt:815` | `Color(0xFFE85D5D)` | 笔记颜色解析兜底 | 改 `#007AFF` |
| `ui/settings/SettingsDetailScreens.kt:1482,1483,1500,1501,1546` | `#E85D5D/#F5A623/#C98A3C/#FFB23F` | 存储分类色/PDF/CBZ 色 | 改 `#007AFF/#5856D6/#34C759/#8E8E93` 或冷灰 |
| `ui/components/AmbientGlow.kt:62-71,82-108` | accent 三色回退 + 34% 径向光斑 | 粉黄渐变生成器 | 浅色禁用；深色改低透明度 `#0A84FF` 系统蓝光斑或直接删组件（PR #11 已跳过浅色） |
| `ui/brand/LumiDawn.kt:122-150,199-280` | accent + shiftHue(34°) + complement(180°) 三个大光斑 | 欢迎页粉黄渐变 | 改 `base=#F2F2F7/#000000`，去掉 hue 偏移；或换纯色 + 细线品牌页 |
| `ui/theme/LumiBackground.kt:119-189` + `res/drawable-nodpi/lumi_chan_background.png`、`lumi_chan_secondary_background.png` | 粉黄插画背景 | `lumi_chan` 主题 | PR #11 已停用绘制；蓝图删文件与 `LumiBackgroundGeometry.kt` |
| `ui/splash/SplashScreen.kt:70-74` | accent 径向 halo 7–9% | 启动页 | accent 改蓝后可接受；建议改纯白/纯黑无 halo |
| `ui/animation/CoverFlowEntrance.kt:145,147` | `#F1BC97/#D69370` 暖橙入场色 | 仅 CoverFlow 布局（建议下线） | 随 CoverFlow 下线删或改冷色 |
| `ui/bookshelf/spine/SpineBookshelf.kt:1446-1448`；`ui/bookshelf/spine/BookSpine.kt:304,374` | 木色渐变 `#C89B6D→#94653F`、`#6B4A33→#452E1F`、书脊板 `#C9A777` | Spine 木书架布局 | 随 Spine 布局下线/删除（与 m2 瘦身对齐） |
| `ui/home/ImportBooksSheet.kt:1142-1144`；`ui/home/remote/RemoteLibraryComponents.kt:110-112` | PDF `#DFA19C→#B95E5B`、CBZ `#E0B87C→#B07A3C` | 文件类型渐变块 | 改冷色/语义色纯色块（`#007AFF` 蓝 / `#5856D6` 紫） |
| `ui/bookshare/BookShareActivity.kt:270` | 票根 `#F2D7A0→#C9955B` | 分享长图模板 | 改白/冷灰模板 + 细线 |
| `ui/space/SpaceColors.kt:49-50`；`ui/space/wall/WallBackgrounds.kt:80,90,95`；`ui/space/wall/WallTextItems.kt:129-134,270-275,382-383`；`SpacePanelModules.kt:190-194` | 橙 `#FF4F12`、粉 `#F06292`、暖纸 `#F6F1E8/#CBA77B/#C79964`、牛皮纸 `#D9B88A`、荧光 `#C9A94B` | LUMI Space 手账/墙纸（默认关闭的隐藏玩法） | 非默认入口；若保留，限定用户自选贴纸/纸色，页面默认仍冷灰白；建议随瘦身评估下线 |
| `ui/components/Backup`? `ui/settings/WebdavLogScreen.kt:175` `#D9822B` | WARN 文字 | 状态语义橙 | 统一 `#FF9500` |
| `ui/reader/HighlightRulesSheet.kt:144-146` | 规则高亮 `#E07871/#D45F58` | 用户可调高亮色 | 阅读内容语义，保留 |
| `ui/reader/ReaderHighlightPalette.kt:24-28`；`ReaderScreen.kt:13704,13980,14067,14081`；`RasterReaderScreen.kt:4515,4541` | 荧光黄/棕红选区把手/`#D6C58D` 墨色 | 阅读/批注内容色 | 阅读内容语义，保留（但 UI 外框不跟这些色） |

#### 3.3.2 旧吉祥物/旧品牌资源清单（`res/`）

| 资源 | 引用点 | 处理 |
|---|---|---|
| `drawable-nodpi/about_header.webp` | `ui/settings/LumiAboutHeader.kt:116` | PR #11 已弃用；删文件 + 删 `LumiAboutHeader.kt` |
| `drawable-nodpi/about_header_lumi_chan.webp` | `LumiAboutHeader.kt:127` | 同上 |
| `drawable-nodpi/lumi_chan_background.png`、`lumi_chan_secondary_background.png` | `LumiBackground.kt:123-124`；`ExcerptRenderer.kt:112` | 删 `LumiBackground` 绘图层 + 改 `ExcerptRenderer` 底色后删两张 PNG |
| `mipmap-nodpi/ic_launcher_lumi_chan.png` | `ui/settings/AppIconStyleScreen.kt:90` + `AppIconStyle.LUMI_CHAN`（`domain/model/AppIconStyle.kt:5`） | 从界面图标列表移除「随身书房酱」选项（旧品牌彩蛋） |
| `mipmap-nodpi/ic_launcher_lumi2.webp` / `_dark.webp`；`drawable/ic_lumi2_*.xml`；`mipmap-anydpi-v26/ic_launcher_lumi2_*.xml`；`mipmap-night-anydpi-v26/ic_launcher_lumi2_auto_adaptive.xml` | `ui/splash/LauncherActivities.kt` 的 `Lumi2*` 别名 Activity；`AppIconStyleScreen` | 与 m2 瘦身 PR 对齐决定保留哪套「随身书房 2」图标；仅保留新深靛图标 + 一套可选样式 |
| `drawable-nodpi/welcome_theme_flat.webp` / `welcome_theme_liquid_glass.webp` / `welcome_theme_material3.webp` | `WelcomeFeatureStories.kt` 主题故事页 | 随欢迎页改版删 |
| `drawable/splash_background_dawn.xml`、`splash_light.webp`、`splash_dark.webp`、`splash_book_breathing.xml` | Android 12+ SplashScreen 主题（`values-v30`） | 新深靛图标已换；核对 `splash_background_dawn` 不再含暖色 |
| `mipmap-*` 旧 `ic_launcher_lumi_chan` | 同上 | 删 |
| `res/font/lxgw_wenkai.ttf`（13.87 MB） | `AppTokens.kt:101`（`KaiTi`，被大标题用）、`EpubReaderFontResolver.kt:83`、`ExcerptRenderer.kt:91`、`QuoteWidgetProvider.kt:60`、`BookNotesExportBuilder.kt:305`、`ReaderViewModel.kt:6531`、`ReaderTypefaceResolver.kt:47`、`BookSpine.kt:64` | **保留字体文件**（阅读正文默认），但把 `KaiTi` 从界面大标题撤掉（`resolveAppFontFamily(KaiTi)` 在 HomeScreen:410、StatisticsScreen:129、BookshelfScreen:2520、Settings 标题等多处）→ 改系统无衬线；并修正 `ShufangFonts.kt` 文档（当前说"不随包"与实际矛盾） |

### 3.4 「消息通知 / 公告历史 / 远程运营弹窗」体系（**按追加决定：新蓝图一律不保留入口**）

| 文件 / 位置 | 角色 | 新蓝图处置 |
|---|---|---|
| `ui/settings/NoticeHistoryScreen.kt:1-121`（`NOTICE_HISTORY_CATEGORY = "notice_history"`） | 公告历史列表 | **删除**（m2 瘦身 PR 负责） |
| `ui/settings/SettingsScreen.kt:162-166`（右上角聊天圆钮 → 公告历史） | 入口 | **删除**（新设置页右上角不再放公告钮） |
| `ui/settings/DetailActivity.kt:140`、`SettingsSearchCatalog.kt:74` | 路由/搜索索引 | **删除** |
| `domain/model/ReceivedNotice.kt`、`data/local/ReceivedNoticeJson.kt`、`DataStoreManager.kt:3729-3740` | 持久化 | 随瘦身删 |
| `ui/components/RemoteNoticeDialog.kt`、`ui/components/NotificationBanner.kt`（横幅同时承担本地 transient message） | 远程运营弹窗 / 顶部横幅 | **删除远程弹窗**；本地 transient message 统一改用 `MochiToastHost`（mochi：`basic/MochiToast.kt`/`NotificationDefaults`） |
| `MainActivity.kt:266,1091-1129,1228-1240,1321`、`NavGraph.kt:611,2347` | 拉取/排队/展示 | 随瘦身删 |
| `ui/components/PolicyUpdateDialog.kt`、`AppUpdateDialog.kt`、`UpdateChecker` 更新检查 | 政策更新 / App 版本更新 | **不属于运营公告**；保留，但由大瘦身 PR 统一裁决是否保留在线检查；新蓝图不新增任何入口，只保留「关于」页内检查更新按钮（1 处） |
| 保留的系统通知（非消息中心） | `service/TtsNotificationManager.kt:84-93`（听书前台通知）、`pdfconversion/PdfConversionWorker.kt:176-284`（导入/PDF 转换进度）、`data/backup/ScheduledBackupWorker.kt:43-44`（定时备份） | **保留**（用户明确：仅保留 TTS 听书与导入的系统通知；定时备份属系统状态通知，交 m2 裁决） |

---

## 4. 4 个未通电模块 · 施工级接线方案

> 以下所有路径以基线 `6200f31` 的 `app/src/main/java/app/shufang/reader/` 为根；包名已是 `app.shufang.reader`。
> 共享基础设施按 `MIGRATION_BLUEPRINT §1` 唯一收敛：`shufang/net/SsrfGuard.kt`（已存在，299 行）同时服务 OG 抓取与网页剪藏；网络客户端复用上游 OkHttp 并在 8 处创建点挂 `NetworkLogInterceptor`；搜索结果 URL 统一走 `BingSearchHelper`（或把 `CoverSearchEngine.buildWebSearchUrl` 改为委托它）。

### 4.1 `md-engine` —— 替换 `.md` 渲染（离线内核 + 4 枚空间锚点）

**现状**：`assets/md_engine/` 已就位（`index.html` 30 行、`md-boot.js`、`md-engine.css`、`md-engine.js` 88 KB、`vendor/{marked.min.js,purify.min.js,highlight.common.min.js,pele.global.js,katex/}`，合计 1.7 MB）；全仓 0 引用；`.md` 仍走 `ReaderViewModel.parser = MarkdownParser` → `MarkdownNativeReaderContent`（`ui/reader/MarkdownNativeReader.kt:53`）。

#### 4.1.1 文件落点

| 改动 | 位置 | 说明 |
|---|---|---|
| 生产宿主页 | **新增** `app/src/main/assets/md_engine/reader.html` | 复制 `index.html` 去掉 `#sfThemeToggle` 演示按钮与 `md-boot.js`（保留 `#sf-flow` + 6 个 defer 脚本 + `md-engine.css`）。也可直接复用 `index.html`（多一个隐藏按钮无功能影响），但推荐薄壳避免 `md-boot.js` 去 `fetch('test_doc.md')` |
| 引擎内核 | 不动 `md-engine.js/.css/vendor/` | 1.7 MB 资产已在仓；`NOTICE-SHUFANG.md` 需登记 `marked 12.0.2 / KaTeX 0.19.1 / Pele 1.13.0 / highlight.js 11.13.0 / DOMPurify 3.5.1`（`vendor/LICENSES.txt` 可整份放 `assets/licenses/`） |
| WebView 壳 | **新增** `app/src/main/java/app/shufang/reader/ui/reader/MarkdownEngineReader.kt` | `@Composable internal fun MarkdownEngineReader(source: MarkdownBlockSource, state: ReaderUiState, theme: MdEngineTheme, style: MdEngineStyle, locator: JSONObject?, onEvent: (MdEngineEvent) -> Unit, modifier)` —— `AndroidView { WebView(it) }` |
| 路由条件 | `ui/reader/ReaderScreen.kt:1527` 附近 | 新增开关：`val useMdEngine = isMarkdownNative && uiState.mdEngineEnabled`（DataStore 新键 `md_engine_enabled`，默认 `true`；Aa 面板/高级设置提供「渲染引擎：离线内核 / 原生」切换，**保留 `MarkdownNativeReader` 作回退**） |
| 挂载点 | `ReaderScreen.kt:4687`（目录跳转 `isMarkdownNative` 分支）、`4967`（`viewModel.getMarkdownBlockSource()?.document?.text` 取正文）、`ContinuousScrollReaderContent`（8843）之外 | 当 `useMdEngine` 时正文区渲染 `MarkdownEngineReader`，不再调 `MarkdownNativeReader`；顶/底栏、TocSheet、主题面板仍由 `ReaderScreen` 统一管 |

#### 4.1.2 WebView 与 AssetLoader（精确）

1. **安全配置**（沿用上游 WebView 安全基线）：`allowFileAccess=false`、`allowContentAccess=false`、`mixedContentMode=MIXED_CONTENT_NEVER_ALLOW`、`setSupportMultipleWindows(false)`、`javaScriptCanOpenWindowsAutomatically=false`、`domStorageEnabled=true`（引擎不需要外部网络）。
2. **AssetLoader**：上游 domain 是 `BookRenderSession.ASSET_DOMAIN = "appassets.androidplatform.net"`（`util/epub/BookRenderSession.kt:64`；不是 `md-engine/INTEGRATION.md` 写的 `reader.local`）。新建会话级 loader：
   ```kotlin
   WebViewAssetLoader.Builder()
       .setDomain(BookRenderSession.ASSET_DOMAIN)
       .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context)) // 默认映射 APK assets/
       // 当前阅读文章的快照 assets：File(booksDir, "markdown/<bookId>/<snapshotKey>/assets")
       // WebViewAssetLoader 取「最长路径前缀」→ 比 /assets/ 更精确，覆盖 AB 包内同名路径
       .addPathHandler("/assets/md_engine/assets/", SnapshotAssetsPathHandler(currentAssetsDir))
       .build()
   ```
   入口 URL：`https://appassets.androidplatform.net/assets/md_engine/reader.html`。
3. **正文图片路径**：`MarkdownSnapshotStore` 把相对图片复制到 `<snapshot>/assets/<relative>`（`util/markdown/MarkdownSnapshotStore.kt:56,92-101`）；md-engine 的 marked 会把 `![](assets/x.jpg)` 输出为 `<img src="assets/x.jpg">`，相对页面 URL 解析成 `https://appassets.androidplatform.net/assets/md_engine/assets/x.jpg` → 命中上面的 `SnapshotAssetsPathHandler`（只放行 png/jpg/jpeg/gif/webp/bmp/svg，`canonicalFile` 前缀校验拒绝 `../`）。**无需改写 Markdown 文本**。直接打开外链图片被引擎拦成「外链图片已离线拦截」占位卡（符合预期）。
4. **JS 桥接**：`webView.addJavascriptInterface(bridge, "ShufangNative")`，`bridge` 只暴露 `@JavascriptInterface fun postMessage(raw: String)`；`onPageFinished` 注入 `md-engine/INTEGRATION.md §3.2` 的薄 shim 把 `window.ShufangBridge.onXxx(p)` 转成信封 `{v:1,type:'…',payload:p,ts:Date.now()}` 发到 `ShufangNative.postMessage`（不要同时在 `@JavascriptInterface` 里暴露同名 `onXxx` 方法，避免双重触发）。
5. **加载顺序**：`loadUrl(reader.html)` → `onPageFinished` 注入 shim → `evaluateJavascript("window.__shufangMd && window.__shufangMd.invoke('open', ${JSONObject.quote(payload.toString())})", null)`（payload 含 `markdown`、`theme`、`style`、`locator`；>4 MB 文档先用临时文件走 `url` 形式，或裁剪到引擎支持上限）。

#### 4.1.3 事件 ↔ 上游业务映射

| md-engine 事件（`type`） | 原生处理（落点） | 说明 |
|---|---|---|
| `reader:ready` | 置 `onPageReady`；若 `open` 尚未下发则下发 | `onReady` payload 带 `engineVersion/tocCount/chunkCount`，可写日志中心 |
| `reader:toc` | 写入 `mdTocEntries: List<TocEntry>`（复用 `util/parser/BookParser.kt:19 TocEntry(title,level,chapterIndex,isGroup,anchor)`：`label→title`、`level`、`href→anchor`、`chapterNumber-1→chapterIndex`），供 `TocSheet`（ReaderScreen.kt:10399）显示 | md-engine 是平铺 `{level}` 列表；`TocSheet` 现有层级渲染即可 |
| `reader:relocate` | `percent`→进度条/底部细线；防抖 300ms 写进度：`viewModel.saveProgressDirect(bookId, percent)`（`ReaderViewModel.kt:5733`）并持久化 locator `{scrollRatio, headingId}` 到既有阅读进度/书签 `locatorJson`（`Bookmark.kt:8`） | 退出阅读器前（`leaveReader` 回调）强制 `flush` 一次（沿用主文档 §6.10） |
| `reader:linkInternal` | 引擎内部自行平滑跳转+闪蓝线，原生仅更新进度 | — |
| `media:openLightbox`（`kind:svg/image`） | 校验 `svg.length ≤ 512*1024` → Compose 全屏灯箱（`com.caverock:androidsvg-aar` 已在 `app/build.gradle.kts` 依赖里；失败用 WebView 快照兜底）；或复用现有 `EpubImagePreview` 灯箱 | 关闭后不滚走（payload 带 `anchor.scrollRatio`） |
| `reader:footnoteTap` | 复用 `ReaderFootnoteBubbleOverlay`（`ReaderScreen.kt:14137`）或 `ReaderFootnoteBubble`（520） | payload `{href,title,html,text}` |
| `reader:linkExternal` | **改走 `MochiBrowserSheet`（§4.4）**，不再 `ACTION_VIEW` | 关闭浏览器回到原句 |
| `reader:copyText` | `ClipboardManager` + `MochiToast`「已复制」 | — |
| `onExternalLink/onFootnoteTap…`（`ShufangBridge` 形式） | 由 shim 转成上表信封 | — |

#### 4.1.4 主题/样式映射

| 上游阅读状态 | md-engine `theme` | `style` |
|---|---|---|
| `LocalIsDarkTheme` 或阅读器深色纸（`ReaderColors` 深色套件） | `oled` | `fontFamily: serif`（默认 LXGW WenKai 栈；`res/font/lxgw_wenkai.ttf` 已随包，可用 WebView `@font-face` 或系统回退），`fontSize`/`lineHeight`/`marginX` 读 `state` 当前字号/行距/边距，`indent` 读首行缩进 |
| 浅色（晨白） | `morning` | 同上；**不传 canvas/ink/accent 自定义色**（引擎锁死 `#FFFFFF/#F2F2F7/#000000` 零米黄） |

#### 4.1.5 与 `MarkdownNativeReader` 的分工（明确边界）

| 能力 | 离线内核 `md-engine`（默认） | 上游 `MarkdownNativeReader`（回退/增强） |
|---|---|---|
| 渲染（GFM/KaTeX/Mermaid/Callout/脚注/代码高亮/表格） | ✅ 全支持，分块懒水合（18.4 万字首屏 ~352ms） | ⚠️ Markwon + JLatex，无 Mermaid/Callout |
| 纯上下连续滚动 + 4 锚点（刻度轨/微字/章节线/闪显） | ✅ | ❌ 原生分页 |
| 文本选择/划线/笔记/高亮/查词/TTS 句级跟随 | ❌ 尚未桥接（PR6 再补；`md-engine` 只提供 `onFootnoteTap/onCopyText/linkExternal`） | ✅ 完整 |
| 书签（按 locator） | ✅ 可用 `scrollRatio + headingId` 存书签 | ✅ |
| 目录 | ✅ `reader:toc` | ✅ 原生 parser |
| 导入/快照元数据 | 不参与：`MarkdownSnapshotStore.createWithMetadata()` 仍用 `MarkdownNativeParser.inspect()`（`MarkdownSnapshotStore.kt:49`），**不要删 CommonMark/Markwon 依赖** | — |

→ **发布策略**：`md_engine_enabled=true` 默认用离线内核；当用户在当前 MD 书籍里触发「选区/批注/查词/TTS 跟随」时，弹一次提示可切回「原生渲染」（或 Aa→高级设置里切换）；PR6 补齐选区/笔记/TTS 桥接后删除开关与回退。

#### 4.1.6 风险与测试

- 风险：中（WebView 生命周期 + 进度 locator 双写冲突）。**必须先合 §4.1 再合 §4.3 网页剪藏**。
- 验收：`app/src/test` 无新依赖；真机打开 1 篇长 MD（`/workspace/朝闻道.md` 236 KB / 65 万字级）+ 1 篇带 KaTeX/Mermaid 的 `test_doc.md`；断网可用；OLED 切纯黑；退出重进恢复位置 ±1 屏；外链打开 `MochiBrowserSheet`。

---

### 4.2 `og-cards` —— OG 网页收藏卡片 + 必应轻搜

**现状**：`shufang/feature/webbookmark/{OpenGraphFetcher.kt(591),WebBookmarkCard.kt(275),WebBookmarkModels.kt(449)}` 已在仓，**0 外部引用**；没有 DAO / Room 迁移 / Repository / ViewModel / 页面 / 分享 Intent 接线；`AppDatabase` 仍 `version = 33`（`data/local/database/AppDatabase.kt:62`）。

#### 4.2.1 数据层（Room 33 → 34）

1. **Entity 复用**：`WebBookmarkEntity`（`WebBookmarkModels.kt:100-127`，`tableName="web_bookmarks"`，唯一索引 `index_web_bookmarks_url(url)`、索引 `index_web_bookmarks_createdAt(createdAt)`）。
2. **新增** `data/local/dao/WebBookmarkDao.kt`（建议接口名与 `og-cards/INTEGRATION.md §4.1` 一致）：
   ```kotlin
   @Dao interface WebBookmarkDao {
       @Query("SELECT * FROM web_bookmarks ORDER BY createdAt DESC") fun observeAll(): Flow<List<WebBookmarkEntity>>
       @Query("SELECT * FROM web_bookmarks WHERE url = :url LIMIT 1") suspend fun findByUrl(url: String): WebBookmarkEntity?
       @Upsert suspend fun upsert(entity: WebBookmarkEntity): Long           // 或 @Insert(onConflict = REPLACE)
       @Query("DELETE FROM web_bookmarks WHERE id = :id") suspend fun deleteById(id: Long)
       @Query("UPDATE web_bookmarks SET readState = :state, lastOpenedAt = :openedAt, updatedAt = :updatedAt WHERE id = :id")
       suspend fun markOpened(id: Long, state: String, openedAt: Long, updatedAt: Long)
   }
   ```
   （Room 2.8.4 支持 `@Upsert`；若团队规范用 `@Insert(onConflict=IGNORE)+@Update` 亦可。）
3. **`AppDatabase.kt`**：`entities` 列表（39-61）追加 `WebBookmarkEntity::class`；`version = 33` → **`34`**（62）；抽象方法区（66-80）追加 `abstract fun webBookmarkDao(): WebBookmarkDao`。
4. **`DatabaseMigrations.kt`**：新增 `MIGRATION_33_34`（放在文件顶部 `MIGRATION_32_33` 之前）：
   ```kotlin
   val MIGRATION_33_34 = object : Migration(33, 34) {
       override fun migrate(db: SupportSQLiteDatabase) {
           db.execSQL(
               "CREATE TABLE IF NOT EXISTS web_bookmarks (" +
                   "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, url TEXT NOT NULL, title TEXT NOT NULL, " +
                   "description TEXT, imageUrl TEXT, siteName TEXT, faviconUrl TEXT, domain TEXT NOT NULL, " +
                   "readState TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                   "lastOpenedAt INTEGER, fetchError TEXT)"
           )
           db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_web_bookmarks_url ON web_bookmarks (url)")
           db.execSQL("CREATE INDEX IF NOT EXISTS index_web_bookmarks_createdAt ON web_bookmarks (createdAt)")
       }
   }
   ```
5. **`di/AppModule.kt`**：`addMigrations(...)`（62-95）追加 `DatabaseMigrations.MIGRATION_33_34`；提供 `WebBookmarkDao`、`OpenGraphFetcher`（`@Provides @Singleton fun provideOpenGraphFetcher(guard: SsrfGuard) = OpenGraphFetcher(guard)`，以 `OpenGraphFetcher.kt:318` 构造签名为准）、`WebBookmarkRepository`。
6. **迁移单测**：新增 `app/src/test/.../WebBookmarkMigrationTest.kt`（Robolectric + room-testing 已具备）：建 v33 → 跑 `MIGRATION_33_34` → 校验表/索引/列；**严禁 `fallbackToDestructiveMigration`**。
7. **新增** `shufang/feature/webbookmark/WebBookmarkRepository.kt` + `WebBookmarksViewModel.kt`：
   - `ingestUrl(url): WebBookmarkShareUiState`：`SsrfGuard.validate` → `OpenGraphFetcher.fetchAsync(url)`（`OpenGraphFetcher.kt:341`）→ 成功 `WebBookmarkEntity` upsert（同 URL 覆盖更新）→ 返回 `WebBookmarkShareUiState.Ready(uiModel)` / `Failed(reason,message)`；
   - `observeBookmarks()`、`onOpened(id)`、`delete(id)`、`refresh(id)`。

#### 4.2.2 分享入口（`ACTION_SEND` 文本链接 → OG 收藏）

- Manifest 已有 `ACTION_SEND` + `text/plain` 过滤器（`AndroidManifest.xml:325-340`），`text/markdown` 等也在同一 filter → 需要在代码里区分「有 `EXTRA_STREAM` 文件（走原导入）」vs「纯文本链接（走 OG）」。
- `MainActivity.kt`：
  - 注入 `@Inject lateinit var webBookmarkRepository: WebBookmarkRepository`；新增 `private var pendingWebBookmarkShare by mutableStateOf<WebBookmarkShareUiState?>(null)`；
  - 新增 `handleWebBookmarkShareIntent(intent)`（参照 `og-cards/INTEGRATION.md §5.2`）：仅 `intent.action == Intent.ACTION_SEND`、`intent.extractImportUris().isEmpty()`、`SharedIntentUrlReader.extractSharedUrl(intent)`（`WebBookmarkModels.kt:371`）非空时触发；
  - 在 `onNewIntent`（278-285）与 `onCreate` 冷启动（803-804）各调用一次（与 `handleImportIntent` 并列，**不要替换** `handleImportIntent`）。
- UI 反馈：在 `MainNavGraph` 顶层用 `MochiToast` / 收藏页顶部行展示 `Fetching/Ready/Failed`；成功后可让用户「保存并打开（MochiBrowserSheet）」或「仅收藏」。

#### 4.2.3 页面与入口（**满足浅层入口铁律**）

- **新增** `shufang/feature/webbookmark/WebBookmarksScreen.kt`（Compose，`ShufangTheme` 子树）：
  - 顶栏 `MainTabHeader`/`MochiLargeTitleScaffold`：「收藏」+ 右上「＋ 添加链接 / 分享提示」；
  - 列表 `LazyColumn` + `WebBookmarkCard(bookmark, onClick, onLongClick=…, showDescription=true)`（`WebBookmarkCard.kt:73,139`）；错误态卡片显示 `fetchError` + 重试；空态 `MochiEmptyState`；
  - 点击卡片：`onOpened(id)` + `browserState.open(bookmark.url)` → `MochiBrowserSheet`（§4.4）；
  - 长按：`MochiContextMenu`（重新抓取 / 存为离线文章 / 复制链接 / 删除）；
  - 页面底部留 Dock 避让（`bottom = 110.dp`）。
- **一级 Tab 接线（`NavGraph.kt`）**：
  - `NavGraph.kt:2057` 的 `dockTabs` 改为 `listOf(HOME, BOOKSHELF, FAVORITES, STATISTICS)`（**4 项**；`MochiTabBar` 的 `itemWidth` 从 77dp 调到 `68.dp` 或更小，`MochiTabBar.kt:220-231` 会按可用宽度 `min(available - searchSlot, itemWidth*n + padding)` 自动收窄，390dp 屏可容 4 项；若真机 360dp 过挤，退路：3 项 `HOME/BOOKSHELF/FAVORITES`，把「统计」保留在主页已有 `统计 ›` 入口 `HomeScreen.kt:448-453`）；
  - `ShufangBottomDock.onSelect`（2078-2085）把 `FAVORITES` 从 `Unit` 改为 `selectTab(3)`（若 4 项）或切到收藏页；
  - `MainTabsPager` 当前 3 个 page（1761-1855）：新增 `page == 3 -> WebBookmarksScreen(...)`（或 3 项方案时 page==2 即收藏，Statistics 挪到独立路由/Activity）。
- **必应轻搜**：
  - 底栏搜索圆钮提交（`NavGraph.kt:2086-2100`）已把 `bookshelfSearchRequest` 传给书架搜索；在 `BookshelfSearchOverlay`（`ui/bookshelf/BookshelfSearchOverlay.kt:314` 结果区顶部）追加一行：「在必应搜索『query』」→ `BingSearchHelper.buildRequest(query)`（`WebBookmarkModels.kt:413-449`，`https://cn.bing.com/search?q=…`）→ `webBrowserState.open(request.url)` 打开 `MochiBrowserSheet`；
  - 统一搜索 URL：`BingSearchHelper` 与 `CoverSearchEngine.buildWebSearchUrl`（`ui/bookshelf/CoverSearchEngine.kt:24-31`，当前是 `www.bing.com`）收敛：`CoverSearchEngine.BING` 改调 `BingSearchHelper.buildSearchUrl`（Host `cn.bing.com`）。
- **搜索无结果时**也可以直接显示「用必应搜索」行（even if local results empty）。

#### 4.2.4 安全与风险

- 全部复用 `SsrfGuard`（`shufang/net/SsrfGuard.kt`）+ `OpenGraphFetcher`（逐跳重定向校验、128 KB 限制、connect 5s/read 8s/call 15s、`use{}` 关闭流）。
- 风险：中（Room 迁移必须带单测；`MainActivity` DEX 方法数已接近上限——`ReaderScreen.kt:4666` 注释提到 near-limit DEX，新增逻辑放独立 class/Repository，避免往 `MainActivity` 砌函数）。
- 验收：单测 `OpenGraphFetcherTest` + 迁移测试 + 真机系统分享链接进 App 生成 OG 卡片 + 4 Tab 可切 + 必应轻搜在 `MochiBrowserSheet` 打开。

---

### 4.3 `web-clipper` —— 网页剪藏（存为纯净离线 `.md` 入库）

**现状**：`shufang/feature/webclipper/{ArticleExtractor.kt(2225),WebClipperModels.kt(448),WebClipperService.kt(946)}` + `assets/web_clipper/readability_bridge.js` 已在仓，**0 引用**；`WebClipperService` 无参可构造（`WebClipperService.kt:189-198`，默认 `SsrfGuard()`/`ArticleExtractor()`）。

#### 4.3.1 文件与 DI

1. `di/AppModule.kt` 追加 `@Provides @Singleton fun provideWebClipperService(): WebClipperService = WebClipperService(shufang.net.SsrfGuard())`（`MIGRATION_BLUEPRINT §1` 要求共用同一 `SsrfGuard` 实现，可注入同一实例）。
2. 新增 `shufang/feature/webclipper/WebClipRepository.kt`（或直接放在 ViewModel 调 `WebClipperService` + `BookImportPipeline`）。
3. 新增测试拷贝：把 `/workspace/shufang-modules/web-clipper/WebClipperTest.kt` 放 `app/src/test/java/app/shufang/reader/shufang/feature/webclipper/`（当前仓内 `app/src/test` 无此测试；`OpenGraphFetcherTest` 同样未拷贝）。
4. **可选**：`assets/web_clipper/Readability.js`（Mozilla Readability 0.5.0，Apache-2.0）— 不注入也能走「克隆 DOM → 去噪」回退（`readability_bridge.js` 头部说明）。

#### 4.3.2 剪藏流程（两条路径）

```
用户点「存为离线文章」（入口 3 处：① MochiBrowserSheet 叠层胶囊；② WebBookmarkCard 长按菜单；③ 收藏页/浏览器…菜单）
→ WebClipperService.fetchAndClipAsync(url, outputDirectory = File(cacheDir, "webclips/${UUID}"), downloadImagesOffline = true)
    → WebClipResult.Success(article: ClippedArticle, savedFile: File, warnings)
    → 写盘：<cacheDir>/webclips/<uuid>/<safe标题>.md + assets/<…>
→ 入库：BookImportPipeline.import(context, documents = [Document(uri=Uri.fromFile(savedFile), name=savedFile.name, localFile=savedFile, persistSourceUri=false, titleOverride=article.title, authorOverride=article.author, fallbackCoverPath=article.heroLocalAssetPath()?.let{File(savedFile.parentFile,it)}.takeIf{it.isFile}?.absolutePath)], copyIntoApp=true, targetFolderId=null, groupByAuthorizedSource=false)
    → MarkdownSnapshotStore.createWithMetadata() 复制 .md + assets/ → 书架出现 MARKDOWN 书籍（开箱由 md-engine 阅读，§4.1）
→ 成功：MochiToast「已存入书架」；失败：按 WebClipFailureReason 映射中文文案（INTEGRATION §3.3 表）
```

- **注意**：`md-engine` 不剥 YAML frontmatter；喂给 `ShufangMd.open` 时用 `article.markdownForReader()`（`WebClipperModels.kt:157`）；落盘 `.md` 仍保留 6 项 frontmatter（`toMarkdown()` 146）供 `MarkdownNativeParser.inspect()` 读 title/author。
- **落盘**：`BookImportPipeline.import` 对 MARKDOWN 调 `MarkdownSnapshotStore.createWithMetadata`，成功后删除临时 `clipDir`（`web-clipper/INTEGRATION.md §7.2`）。
- **SPA/强 JS 页面（路径 A）**：在 `MochiBrowserSheet` 的 WebView 上执行 `assets/web_clipper/readability_bridge.js` 源文本 `evaluateJavascript` → 返回 JSON 字符串 → `WebViewBridgeResultDecoder.decodeEvaluatedString(raw)`（`WebClipperModels.kt:382-420`）→ `WebClipperService.clipHtmlAsync(html=json.html, url=json.url, …)`。**现实约束**：`MochiBrowserState.webView` 是 `internal`（mochi 0.6.6，`MochiBrowserState.kt:80` 附近 `internal var webView`），官方 AAR 无公开取 WebView 的 API；`web-clipper/INTEGRATION.md §6.2` 给的反射 `getWebView$mochi_compose_release` 属**脆弱后门**：
  - 蓝图建议优先级：**B（直接联网 `fetchAndClipAsync`）为默认**；A 作为可选尝试（try-catch 反射，失败静默回退 B，且记录一条诊断日志），并要求在 `README/修改说明` 标注「mochi-compose 升级须复核反射名」；
  - **不推荐**为了取 WebView 去 fork mochi-compose。

#### 4.3.3 挂载到 `MochiBrowserSheet`「右下角 `…` 菜单」的现实方案（**先看 API 事实**）

- **API 事实（mochi-compose 0.6.6 源码核实）**：`MochiBrowserSheet(state, modifier, onDismiss, colors, behavior, onExternalUri)` 无 `topBarActions`/`menuItems`/插槽参数；`…` 菜单项写死在 `MochiBrowserSheet.kt:572-573` + `BrowserGlyphs.kt:298-315`，只有 4 项：`停止加载/刷新`、`复制链接`、`请求桌面网站`、`在默认浏览器中打开`，点击分发在 `MochiBrowserSheet.kt:625-631`（按 index 0..3）。
- **因此不能直接往官方 `…` 菜单里加项**。施工方案（推荐 A，零 fork）：
  - **A. 叠层胶囊按钮**（`web-clipper/INTEGRATION.md §6.1` 的 `WebClipBrowserHost`）：`Box { MochiBrowserSheet(state=…); if (browser.isVisible && browser.currentUrl.isNotBlank()) Box(Modifier.align(BottomEnd).navigationBarsPadding().padding(end=16.dp, bottom=84.dp)) { …「存为离线文章」胶囊… } }`。位置刚好在右下角 `…` 圆钮上方/左上，视觉上与 `…` 菜单同区；胶囊用 `ShufangTheme.colors.pillButton` 底 + `onPillButton` 字 + `MochiRoundedRectangle(22.dp)` + 0.5dp 描边，44dp 触控。`MochiSheet` 是普通 Compose overlay（不是独立 Window），Box 叠层可正常绘制在其上。
  - **B. 统一浏览器宿主 `ShufangBrowserHost`**（推荐长期）：把整个 App 的 `MochiBrowserState` 提升到 `MainNavGraph` 顶层（`rememberMochiBrowserState()`），全 App 共享一个 `ShufangBrowserHost(browser, onClip = …)`，它内部渲染 `MochiBrowserSheet` + 叠层胶囊 + `MochiToast` 结果提示。所有调用点只调 `browser.open(url)`。
  - **C.（可选）等 mochi-compose 上游升级**：跟踪 `MochiBrowserSheet` 未来是否新增 `menuItems`/`toolbarActions` 参数（0.6.6 无）；升级后把胶囊收进 `…` 菜单即可，不改业务。
- 成功后的落地：见 §4.3.2；同时更新 WebBookmark（若从收藏卡片剪藏，`markOpened`/不强制）。

#### 4.3.4 风险

- 风险：中高（WebView 反射脆弱 + `BookImportPipeline` 主线程/IO 切换 + 5 MB 图片总量限制）。必须把所有 `WebClipperService` 调用放 `Dispatchers.IO`（`*Async` 已自带），入库在 `lifecycleScope`/ViewModel 内完成；测试：20 个 Kotlin 单测 + 19 个 JS 断言（模块内已具备）+ 真机剪藏 3 类页面（微信公众号/知乎/普通新闻）并打开阅读。

---

### 4.4 `MochiBrowserSheet` —— 替换全仓外链 `ACTION_VIEW`

#### 4.4.1 官方 API（0.6.6 已核实，可直接用）

```kotlin
val browserState = rememberMochiBrowserState()            // ui.feice.mochi.basic.rememberMochiBrowserState
ProvideMochiBrowserUriHandler(browserState) { /* 子树内 LocalUriHandler.openUri(http/https) 自动在面板内打开 */ }
MochiBrowserSheet(
    state = browserState,
    onDismiss = { browserState.dismiss() },
    colors = MochiBrowserDefaults.colors(...),            // 可用 ShufangTheme 颜色覆盖 container/topBar/title/progress/divider
    behavior = MochiBrowserDefaults.behavior(
        dismissStyle = MochiBrowserDismissStyle.Close,
        externalPolicy = MochiBrowserExternalPolicy.Ask,
        showBottomBar = true, collapseBarsOnScroll = true, grabber = true, hideNavigationBar = true,
        javaScriptEnabled = true, domStorageEnabled = true, supportZoom = true
    ),
    onExternalUri = { uri -> /* 拦截非 http(s)（mailto/tel/intent）→ 返回 true 表示已处理 */ true }
)
// 状态：currentUrl / pageTitle / displayHost / progress / isLoading / canGoBack / canGoForward / lastError / desktopMode
// 方法：open(url) / openHtml(...) / dismiss() / goBack() / goForward() / reload() / stopLoading() / toggleDesktopMode()
```

- 表面样式三选一（`液态玻璃 / 磨砂(默认防透字) / 纯色`，`UI_GUIDELINES §5.2`）：0.6.6 的 `MochiBrowserSheet` 用 `MochiBrowserDefaults.colors(...)` 控制 flex（`resolveOpaqueBrowserSurface(colors.container)`），`glassOn(GlassRole.Control)` 由主题 `materials` 决定是否玻璃；**在阅读器/WebView 场景强制关玻璃**：用 `MochiMaterialsScope(MochiMaterials()) { MochiBrowserSheet(...) }`（mochi 源码 `theme/MochiMaterials.kt:59-66` 明确此用法）→ 纯色/磨砂实底，符合防透字死线。全局默认建议 `MochiMaterialsScope(MochiMaterials())` + `colors.container = ShufangTheme.colors.canvas`（白/黑），「液态玻璃」留给用户显式选择且在原生页才启用。
- **注意**：官方底栏是「左 `‹`/`›` 前进后退组 + 右侧 分享 / 在系统浏览器打开 / `…`」；用户规范的「Kelivo 三件套（左 `‹` + 中地址胶囊 + 右 `…`）」是 0.6.6 官方 Sheet **没有**的形态。若必须严格三件套：用 `MochiBrowserView(state, …)` 可独立嵌入自定义容器？但 `MochiBrowserView` 自身仍带官方顶/底栏；真正的三件套只能自绘容器 + 原生 WebView，这会失去官方导航/安全拦截。**建议蓝图采用官方 `MochiBrowserSheet`（首选 mochi 铁律）+ 叠层「存为离线文章」胶囊**；三件套作为后续对 mochi 上游的功能请求，不自行手搓（或在 `MiniBrowserBottomBar`/`ShufangReaderOverlay.kt:439` 已备好的组件上做 **P2 可选**替换）。

#### 4.4.2 全仓 13 处 `ACTION_VIEW` 导流表（逐点改写）

| # | 文件:行 | 触发场景 | 新行为 | 备注 |
|---|---|---|---|---|
| 1 | `ui/reader/ReaderScreen.kt:7176-7184`（`openExternalBookLink`，被 `ReaderExternalLinkDialog` 6660 调用） | 阅读器正文外链（EPUB/MD/TXT） | `browser.open(href)`（仅 http/https）；`mailto:`/`tel:` 保留系统 Intent | md-engine `reader:linkExternal` 也汇入此函数 |
| 2 | `ui/reader/LocalDictionarySheet.kt:348` | 词典条目来源链接 | `browser.open(entry.sourceUrl)` | 先过 `SsrfGuard`/scheme 校验 |
| 3 | `dictionary/DictionaryUi.kt:236` | 词典 UI 来源链接 | 同上 | 同上 |
| 4 | `ui/settings/SettingsDetailScreens.kt:2532` | 关于 → 「官方 QQ 群」（实为 GitHub issues） | 改名「问题反馈（GitHub Issues）」+ `browser.open`；PR #11 已重排关于页，核对合并 |
| 5 | `SettingsDetailScreens.kt:2543` | 关于 → `github_discussions`（同样指向 issues） | 删除（重复入口）或改名并 `browser.open` |
| 6 | `SettingsDetailScreens.kt:2554` | 关于 → GitHub 仓库 | `browser.open` |
| 7 | `ui/settings/SponsorActivity.kt:295` | 赞助链接 | `browser.open` |
| 8 | `ui/settings/FeedbackActivity.kt:202`（`openFeedbackUrl`） | 反馈页 GitHub issues | `browser.open` |
| 9 | `ui/components/AppUpdateDialog.kt:55` | 更新下载页 | `browser.open`（下载 APK 需 `onExternalUri` 放行到系统浏览器/下载器，避免 WebView 内下 APK） |
| 10 | `ui/settings/BundledPolicy.kt:25` | 旧版本条款回退链接 | `browser.open` |
| 11-13 | `MainActivity.kt:133,623`、`util/diagnostics/StartupTrace.kt:85` | 不是外链跳转：分别是 Intent 分类集合与日志字段 | **不改** |

- 推荐落地：把 `MochiBrowserState` 提升到 `MainNavGraph`（`val appBrowser = rememberMochiBrowserState()`），并 `CompositionLocalProvider(LocalAppBrowser provides appBrowser)`；`ShufangBrowserHost` 放在 `MainNavGraph` 最外层 `Box`（与 Dock 同级，zIndex 最高）。13 处中的 Activity（`FeedbackActivity`/`SponsorActivity`/`SettingsDetailScreens` 所在 `DetailActivity`）在 `MainNavGraph` 之外 → 这些 Activity 各自在 `ShufangTheme` 下创建局部 `rememberMochiBrowserState()` + `ShufangBrowserHost`，或把外链统一改为 `openAppBrowser(context, url)` 发一个 `Intent` 回 `MainActivity`（`singleTask`）走全局浏览器。推荐后者：**新增 `util/AppBrowser.kt`：`fun open(context, url)`：http/https 发 `Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_IN_APP_BROWSER).putExtra(EXTRA_URL,url)`，非 http(s) 才 `ACTION_VIEW`**；`MainActivity.onNewIntent` 里 `appBrowser.open(url)`。这样所有页面（含独立 Activity）共用同一个 `MochiBrowserSheet`，且不会为每个 Activity 复制一份浏览器状态。
- 风险：中（跨 Activity 路由 + `singleTask` 复用已有 `onNewIntent`；下载 APK 等特殊 scheme 要 `onExternalUri` 放行）；验收：逐点点击不跳出 App、返回键先退网页历史再关 Sheet、断网/失败有 `lastError` 提示。

---

## 5. 逐屏重构映射表（旧组件 → `mochi-compose` / M3E / `miuix`）

> 规则：**首选 mochi-compose 0.6.6 真实存在的 API**（已对照 `m1ui_build/mochi_src` 核对）；mochi 没有的用 **M3E（Material3 1.4.0：`ModalBottomSheet`、`ElevatedCard`、`FilterChip`、`NavigationRail`、`LinearProgressIndicator`、`PullToRefreshBox`、`Text/Icon` 等）**；`miuix` 仅在两者都搞不定时用（当前无依赖，**预计 0 处需要**）。风险评级：低 / 中 / 高（含回滚难度与回归面）。

### 5.1 全局与导航

| 屏 / 组件 | 保留业务逻辑 | 删除的旧 UI 壳 | 换成（首选 → 兜底） | 风险 |
|---|---|---|---|---|
| 主题根 | `ShufangTheme` 三态 token、`DataStoreManager` 读写 | `EBookReaderTheme` 的 `lumi/material3/liquid_glass/lumi_chan` 四主题、`LocalAppAccentColor` 砖红、`LumiLightWindowBackground` | `ShufangTheme(mode = fromDataStore)`（全 Activity 包覆）+ `MochiTheme(materials = mochiGlassMaterials(...))`；阅读器纸张色仍走 `ReaderColors` | 中 |
| 底部 Dock（竖屏） | `ShufangBottomDock` → 官方 `MochiTabBar` + 搜索圆钮 + TTS 附件条 | 死白纯色 `MochiTheme` 默认材质（PR #11 修） | `MochiTabBar`（已有）+ `mochiBackdropSource` + `MochiGlass(Regular, adaptive=false)` + **4 Tab（主页/书架/收藏/统计）** + `LocalMochiBackdrop` | 低-中 |
| 侧栏导航（横屏） | 切 tab + 导入入口 | `FloatingTabBar.kt`、`HomeBottomBar.kt`、Haze、`hazeState` | mochi `MochiNavigationRail`/`MochiTabBar(vertical=true)`（`navigation/MochiNavigationRail.kt`）或官方 `MochiTabBar` 复用同一配色；导入圆钮→`MochiFloatingActionButton` | 中 |
| 全局提示 | 导入/同步/剪藏结果 transient message | `NotificationBanner.kt`（含远程公告）、`Toast` 散落 | `MochiToastHost` / `MochiToast`（`basic/MochiToast.kt`） | 低 |
| 弹窗/确认 | 删除确认、退出确认 | `LiquidGlassDialog.kt`、`LiquidGlassAlertDialog`、`LiquidGlassDialogHost` | `MochiConfirmationDialog` / `MochiDialog`（`basic/MochiConfirmationDialog.kt:34`、`MochiDialog.kt:191`） | 低 |
| 底部 Sheet 基座 | 所有 Sheet 内容 | `AppBottomSheet.kt`、`LiquidGlassSurface` sheet 壳、`AdaptiveSheet` | `MochiSheet`（`basic/MochiSheet.kt:347`，顶圆 28 底方） | 中 |
| 弹出菜单基座 | 所有 `…` 菜单 | `AnchoredLiquidGlassMenu.kt`(1740 行)、`LiquidGlassMenuHost`、`AppDropdownMenu`、`TabMenuMorph` | `MochiDropdown`（`basic/MochiDropdown.kt:219`）+ `MochiContextMenu`（长按） | 中 |
| 开关/滑块/分段 | 设置项、阅读器 Aa | `LiquidGlassSwitch.kt`(372)、`PillSlider.kt`(466)、`LiquidGlassSegmentedControl.kt`(605) | `MochiSwitch`、`MochiSlider`/`MochiStepSlider`、`MochiSegmentedControl` | 中 |
| 按钮/圆钮 | 全站 | `LiquidGlassButton.kt`/`LiquidGlassIconButton.kt`、`LumiControls` | `MochiButton`、`MochiIconButton`、`MochiBarIconButton`、自绘 `GlassCircleButton`(38dp token) | 中 |
| 加载/空态 | 加载中/无结果 | `AppLoadingIndicator.kt`、`EmptyState.kt` | `MochiSkeleton`、`MochiActivityIndicator`、`MochiWavyProgressBar`、`MochiEmptyState` | 低 |

### 5.2 一级页面

| 屏 | 保留业务逻辑 | 删除的旧 UI 壳 | 换成 | 风险 |
|---|---|---|---|---|
| **主页** | `HomeViewModel`（继续阅读/最近/目标/周数据/连胜），`ContinueReadingHeroCard`/`RecentlyReadCompactCard`/`ReadingGoalGaugeCard`（M1 已有） | `AmbientGlow`（浅色）、旧 `ContinueReadingCard`(630-898)/`ReadingGoalCard`(914-996)/`ArcProgressBar`(997-1035)/`BooksReadGrid`(1101-1231) 死代码、`LumiDawn` 色 | `MochiLargeTitleScaffold`/`MainTabHeader`（按大标题 32sp 规范）；卡片 `MochiSurface`（Hero 卡已用）；阅读目标 `MochiGauge`/现有半圆仪表（`ReadingGoalGaugeCard`）；周签到 `MochiChip`；`EmptyState`→`MochiEmptyState`；背景纯 `ShufangTheme.colors.canvas`（`#F2F2F7`） | 中 |
| **主页-继续阅读容器** | `HomePullToResume`、`OverscrollBounce` | `ContinueReadingCardFrame.kt`(backdrop 3 行) | 去掉 `layerBackdrop`，改纯 Compose 卡片 | 低 |
| **书架** | `HomeViewModel` 书库数据、`BookshelfListing` 过滤/排序、文件夹层级、编辑多选、同步 banner | `AmbientGlow`（NavGraph 1724）、`LiquidGlass*` 头部/菜单/胶囊、`AddBookItem` 虚线框、`BookshelfTitle` 红「书库」、旧 `CoverFlowBookshelf`/`SpineBookshelf`/Tiles（建议下线） | 网格：`WordlessBookshelfGrid`（已有）；标题：`MochiLargeTitleScaffold`+系统无衬线；搜索/筛选：`MochiSearchBar`+`MochiChip`+`MochiDropdown`；导入：白底 0.5dp 卡 + `MochiLucideIcon("plus")` 或 `MochiFloatingActionButton`；列表视图：`MochiList`/`MochiListRow`；文件夹：`MochiSurface`/`MochiListDisclosure`；长按：`MochiContextMenu`；菜单：`MochiDropdown` | 中-高（4073 行大文件，分批切） |
| **书架搜索** | `filterBookshelfSearchResults`、结果卡片动作 | 全屏 morph 自绘壳、`LiquidGlass` 结果卡 | `MochiSearchBar`+`MochiList`；顶部新增「在必应搜索「query」」行（`MochiListRow`+`MochiLucideIcon("search")`） | 低-中 |
| **统计** | `StatisticsViewModel`、`ReadingInsights`、`prepareStatisticsCharts`、`BookReadingArchive` | `AmbientGlow`(109-111)、`InsightsCard`/`InsightSegmented`/`InsightsSkeleton`/`MetricTile`/`ActivityBars`/`ActivityCalendar`/`ReadListenRing`/`ReadingDaySheet` 的自绘壳 | `MochiLargeTitleScaffold`；卡片 `MochiSurface`/`MochiListCard`；分段 `MochiSegmentedControl`；图表 `MochiBarChart`/`MochiLineChart`/`MochiSectorChart`；进度 `MochiWavyProgressBar`/`MochiProgressRing`；骨架 `MochiSkeleton`；底部 Sheet `MochiSheet`；语义色改 `#007AFF/#34C759/#FF9500/#FF3B30`（保留状态语义） | 中 |
| **收藏（新增）** | `WebBookmarkRepository`、`OpenGraphFetcher`、`BingSearchHelper`、`WebClipperService` | — | `WebBookmarksScreen`：`MochiLargeTitleScaffold`+`MochiList`+`WebBookmarkCard`+`MochiEmptyState`+`MochiSheet`+`MochiToast` | 中（全新增） |

### 5.3 设置与二级页

| 屏 | 保留业务 | 删除旧壳 | 换成 | 风险 |
|---|---|---|---|---|
| 设置主页 | `SettingsViewModel`、`SettingsSearchCatalog`、全部设置项 | `CollapsingSettingsScaffold` 的 backdrop、`LiquidGlassSurface` 分类行、**右上公告历史钮（删）**、楷体标题 | `MochiLargeTitleScaffold`；行用 `MochiListSection`/`MochiListFormRow`/`MochiListDisclosure`；图标块 `MochiListIconTile`；搜索 `MochiSearchBar`；分组重排见 §6 | 中 |
| 显示与外观 | `SettingsViewModel.saveAppTheme/…`（改写为四态外观+双强调色） | `AppThemeGridSettingRow` 四主题网格（lumi/material3/liquid_glass/？）、`ThemeColorDialog` 自由选色盘（简化为 Apple 蓝/纯黑两枚） | `MochiSegmentedControl` 或 `MochiListPickerRow`（跟随系统/晨白/冷灰/OLED）；`MochiSwitch`；`MochiDropdown` | 中 |
| 关于应用 | GitHub/许可/更新检查/日志入口 | `LumiAboutHeader.kt`、`about_header*.webp`、QQ 群/讨论错位行 | PR #11 的 Apple 极简版 → 用 `MochiListCard`/`MochiListDisclosure` 重排；图标 `R.mipmap.ic_launcher` 88dp 圆角 22dp | 低 |
| 双日志诊断中心 | `LogCenterScreen`（已有 mochi 主题） | 自绘 canvas 的部分若与 mochi 重复可不动 | 保留 `ShufangTheme`+`MochiListSection`/`MochiSwitch`/`MochiDropdown` 校验；入口见 §6 | 低 |
| 反馈/诊断 | `FeedbackActivity`/`DiagnosticActivity` | `backdrop`、`DetailPage` 旧壳 | `MochiListSection`+`MochiListDisclosure`+`MochiSheet` | 低-中 |
| 阅读设置/阅读定制/预览 | `ReaderCustomizationScreens`、`ReaderSettingsPreviewActivity` | `CollapsingPageScaffold` backdrop | `MochiLargeTitleScaffold`+`MochiList*`+`MochiSlider` | 中 |
| 存储/备份/WebDAV/规则/语言/其他 | 各 ViewModel | backdrop 壳、暖色分类色 | `MochiListSection`+`MochiSwitch`+`MochiDropdown`+`MochiSheet` | 低-中 |
| 书籍详情/书评/笔记/批注流 | 各 ViewModel/Activity | backdrop、`SegmentedTabBar` 自绘、`#E85D5D` | `MochiLargeTitleScaffold`、`MochiListSection`、`MochiSegmentedControl`、`MochiSearchBar`、`MochiSheet` | 中 |

### 5.4 阅读器（WebView/正文之上 → 全部防透字实底，**零 backdrop 实时折射**）

| 部件 | 保留业务 | 删除旧壳 | 换成 | 风险 |
|---|---|---|---|---|
| 四角浮层 | `uiState.isMenuVisible`、书签/进度/返回上一位置/目录 | `ReaderTopBar`/`FloatingReaderMenu` 的 backdrop 胶囊、系统栏内 `AppColors.Accent` 高亮 | **`ReaderFourCornerOverlay`**（`shufang/ui/components/ShufangReaderOverlay.kt:146`，已写好 0 调用）+ `AppColors.Accent`→`#007AFF`；`OledSegmentedChapterProgress`（`ShufangReaderOverlay.kt:358`） | 中 |
| Aa 面板 | `ThemeSettingsSheet` 全部阅读主题逻辑（主题套件/背景/字体/排版/亮度/翻页/高级） | 5,169 行里的 `LiquidGlass*` 壳与 `backdrop` | `MochiSheet` + `MochiSlider`/`MochiStepSlider`/`MochiSegmentedControl`/`MochiSwitch`；`AdvancedSettingsSheet` 同样换 `MochiSheet`+`MochiListRow` | 高（体量大，需分 2-3 批） |
| 目录/搜索/书签/笔记/脚注 | `TocSheet`/`SearchSheet`/`NotesListSheet`/`ReaderFootnoteBubbleOverlay` 业务 | backdrop 壳 | `MochiSheet`+`MochiSearchBar`+`MochiList`；脚注卡防透字实底 | 中 |
| 选区菜单/放大镜 | 选区/划线/笔记/查词 | `SelectionMenuOverlay` 的 `LiquidGlass`、`GlassSelectionLens` backdrop | 防透字胶囊 + `MochiButton`/`MochiChip`；放大镜改普通 `Magnifier`/纯色 | 中 |
| 外链 | `ReaderExternalLinkDialog` | `ACTION_VIEW` | `MochiBrowserSheet`（§4.4） | 低 |
| PDF/CBZ 顶底栏 | `PdfTopBar`/`PdfBottomMenu`/转换 Sheet | `pdfGlassBackdrop` | `ReaderFourCornerOverlay`+`MochiSheet` | 中 |
| TTS 面板/全屏/TxtEditor | 全部 TTS/编辑业务 | backup 壳 | `MochiSheet`/`MochiSlider`/`MochiButton` | 中 |

> **miuix 使用结论**：以上 0 处必须用 `miuix`。mochi-compose 0.6.6 已覆盖 导航/标签栏/Sheet/Dropdown/ContextMenu/开关/滑块/分段/弹窗/Toast/Skeleton/图表/进度/键盘/头像/芯片/列表/大标题/浏览器；未覆盖的（如系统级分享、WebView 容器）用 Compose M3E/Android 原生即可。

---

## 6. 入口层级审计（用户追加铁律：常用/核心功能最多 1–2 次点击直达，禁止三层深埋）

> 统计口径：从「打开 App 后的任意一级页面」算起，`1 击 = 一次点击/一次触摸`（输入文字不计点击；搜索直达算 2 击内）。

### 6.1 五大核心功能入口现状 vs 目标

| 功能 | 基线 `6200f31` 入口与击数 | PR #11 后 | 新蓝图目标（≤2 击） | 具体施工改动 |
|---|---|---|---|---|
| **双日志诊断中心** | ① 主页→头像（1）→设置→**反馈**（2）→**日志中心**（3）＝**3 击**；② 设置内搜索「日志」→ 结果直达（2 击 + 打字） | 设置主页第二分组新增「日志中心」行（设置→日志＝**2 击**） | **2 击直达** + 设置搜索直达 | 保留 PR #11 的设置二级行；另外把「双日志诊断中心」放到 **设置搜索索引首屏**（已有 219-221）；长按主页头像（新增 `MochiContextMenu`：日志中心 / 设置 / 关于）→ 长按（1）+ 点（2）也是 2 击；**不得**删 `FeedbackActivity` 里的入口（保留旧路径） |
| **网页收藏 / 必应轻搜** | **不存在入口**（代码未接线） | 未接线 | **1 击进收藏 Tab；必应轻搜 1 击（搜索圆钮）+ 1 击结果行** | Dock 第 3 Tab「收藏」（`ShufangDockTab.FAVORITES` 已存在，`NavGraph.kt:2057,2083` 接通）＝1 击；Dock 右侧搜索圆钮＝1 击，打开搜索后首行即「在必应搜索『query』」＝第 2 击；系统分享 `ACTION_SEND` 直达收藏 |
| **字体与主题** | ① 应用外观：主页→头像（1）→设置→**显示与外观**（2）→页面顶部「应用外观」区（同在页内，无需再点）；② 阅读正文排版：阅读器内点中央（1）→底栏 `Aa`（2）；③ 全局字体：设置→显示与外观（2）→字体区 | PR #11 改了默认主题但入口未动 | **保持 2 击内**；阅读正文排版 1 击（`ReaderFourCornerOverlay` 的 `Aa` 直接打开）；应用主题在设置首页给快捷入口 | ① 设置主页第一分组把「显示与外观」置顶并加副标题显示当前外观（如「冷灰白」）；② **阅读器 Aa**：`ReaderFourCornerOverlay.onMore` 里把「Aa」放第一项（或长按正文直接开 Aa＝1 击）；③ 设置搜索索引保留 `ying yong zhu ti / shen se mo shi / zi ti` |
| **导入 / 文件夹直读** | ① 空书架主页 `ImportHint`（1 击）→ `ImportBooksActionSheet`（选择文件/授权文件夹/已授权文件夹/WebDAV/OPDS）；② 有书后主页无导入按钮 → 书架网格底部「+」卡片（切书架 1 击 + 点 + 1 击＝**2 击**，但长列表要滚到底）；③ 书架右上 `…` 菜单→导入（切书架 1 + 菜单 1 + 导入 1 = 3 击）；④ 设置→授权文件夹（2 击） | 未动入口 | **≤2 击** | ① 书架头部常驻 `＋导入` 圆形钮（`GlassCircleButton` 38dp，紧邻 `…`）→ 切书架 1 + 点 1 = **2 击**；② `ImportBooksActionSheet` 的「授权文件夹（直读）」保留第一屏第一项；③ 主页空态 `ImportHint` 保留；④ 删除「更多→导入」的重复项（或保留作为第 3 路径，不占主位） |
| **关于应用** | 主页→头像（1）→设置→**关于应用**（2）＝**2 击** | PR #11 重做关于页 | **2 击**（符合） | 保持第二分组「关于应用」；长按头像快捷菜单也提供「关于」；「关于」页内保留 GitHub/许可/日志/检查更新 |

### 6.2 其它次级入口（同样不得三层深埋）

| 功能 | 基线击数 | 新蓝图位置 | 目标击数 |
|---|---|---|---|
| 反馈 | 主页→设置→反馈 = 2 | 设置第二分组「反馈」保留 | 2 |
| 诊断采集 | 设置→反馈→诊断采集 = 3 | **并入「日志中心」顶部/反馈页首行**；或在设置二级组直接一行「诊断与日志」 | ≤2 |
| 备份与恢复 | 设置→备份与恢复 = 2 | 保持 | 2 |
| WebDAV / OPML 远程书库 | 设置→第三方服务→WebDAV 配置 = 3（或导入 Sheet 内直达 1 击） | 导入 Sheet 里已有 `onImportWebdav/onImportOpds`（`NavGraph.kt:2179-2180`）→ 保留 2 击内直达；设置里可保持 2-3 | ≤2（经导入 Sheet） |
| 隐藏书架（私密） | 书架 `…` 菜单→隐藏书架（2-3） | 书架头部隐私圆钮（1 击内）/保持 `…` 菜单项 | ≤2 |
| 阅读统计 | Dock「统计」Tab = 1；主页阅读目标卡「统计 ›」= 1 | 4 Tab 方案 = 1 击；3 Tab 方案靠主页/目标卡 = 1 击 | 1 |
| 听书 TTS 控制 | 阅读器点中央→播放 = 2；Dock 附件条 = 1 击展开/播放 | Dock 附件条（`ShufangDockAccessory` 已有）+ 阅读器控制 | 1-2 |
| 搜索（全库） | Dock 搜索圆钮 = 1 → 输入 | 不变 + 必应轻搜首行 | 1-2 |
| 公告历史 / 通知中心 | 设置右上聊天钮 = 2 | **删除，不设任何入口**（追加决定） | — |

### 6.3 设置页重构后的信息架构（一遍看懂，零深埋）

```
设置（SettingsScreen / MochiLargeTitleScaffold）
├─ 顶部个人卡（头像+昵称+当前外观摘要）        ← 点即改
├─ 快捷分组（第一眼可见，1 击进）：
│    [显示与外观]（当前：晨白/冷灰/OLED + 强调色）   [阅读设置]
│    [字体与排版]（全局字体/字号；阅读正文 Aa 也在阅读器 1 击可开）
│    [导入与授权文件夹]（直读 SA5F 文件夹 / 已授权列表）
│    [网页收藏]（也可从 Dock 收藏 Tab 1 击进）
│    [双日志诊断中心]（直链 LogCenterActivity）
├─ 分组二：语言 · 隐私（隐藏书架/归档）· 存储 · 备份与恢复
├─ 分组三：第三方服务（WebDAV/OPDS/翻译/TTS）· 反馈 · 关于应用 · 赞助
└─ 搜索框（全设置拼音/中英关键字，直达任意项）
```

**硬规则（验收 grep/走查）**：任何「一级功能」从主界面出发 ≤2 触摸可达；任何设置项在设置页内 ≤1 次点击（同一页滚动不算点击）；禁止「设置→分类→子分类→子页」三层；**公告/通知中心/远程运营弹窗 0 入口**（m2 瘦身删除后方可验收）。

---

## 7. 分阶段实施顺序（PR A–G，每步独立可编译过 CI、可回滚）

| PR | 主题 | 关键文件 | 依赖 | 验收 |
|---|---|---|---|---|
| **A** | 主题归一 + 暖色清零 | `ShufangTheme.kt`（接入 DataStore 外观模式、全 Activity 包覆：`SettingsActivity`、`DetailActivity`、`FeedbackActivity`、`LogCenterActivity` 等 28 处 `EBookReaderTheme` 收敛）；`AppAccentColor.kt:9`→`#007AFF`；`AppTokens.kt` `KaiTi`→界面无衬线；`AmbientGlow.kt` 浅色禁用；`LumiDawn.kt` 冷色；删 `LumiBackground.kt` 绘图层 + 2 张 PNG；7 处硬编码砖红；PR #11 合并后在此基础上 rebase | PR #11 合并 | `grep '#E85D5D\|#D92D3A'`=0；截图 7 张与 `UI_DESIGN_SPEC shots` 对拍无粉黄/砖红 |
| **B** | 导航/底栏收口 | `NavGraph.kt:2030-2106`（4 Tab + `mochiDockBackdrop` + 删除 `hazeState`）；删 `HomeBottomBar.kt`；`FloatingTabBar.kt` 侧栏换 mochi/删 Haze；`ListeningMiniPlayer` 去 Haze；删 `NotificationBanner.kt`+公告链（若 m2 未先做则本 PR 不做公告，等 m2） | A | `grep dev.chrisbanes.haze`=0；真机底栏玻璃通透、选中胶囊可见、4 Tab 可切 |
| **C** | 书架 + 主页 + 统计换壳 | 见 §5.2；先在 `BookshelfScreen` 内部把 `BookshelfCollection`/`BookshelfCapsuleHeader`/`MoreMenu` 的 `LiquidGlass*` 换 mochi；下线 CoverFlow/Spine/Tiles 布局（或保留代码不入口）；删除死代码 `ContinueReadingCard` 等 | A | 书架 2 列无字、白卡导入、`MochiDropdown`；主页三卡在冷灰白底；统计图表用 mochi chart；`grep backdrop` 在这 3 页=0 |
| **D** | md-engine 接线 | §4.1 全部：新增 `MarkdownEngineReader.kt`、`assets/md_engine/reader.html`、DataStore `md_engine_enabled`、`ReaderScreen` 分支；`SnapshotAssetsPathHandler`；`NOTICE-SHUFANG.md` 许可 | A | 离线长 MD 首屏 <1s、KaTeX/Mermaid 正常、刻度轨/微字/闪显可用、恢复进度 ±1 屏、外链进浏览器（需 F 先做或临时 Dialog） |
| **E** | og-cards 数据层 + 收藏页 + 必应轻搜 | §4.2：DAO、`MIGRATION_33_34` + 单测、Repository/VM、`WebBookmarksScreen`、`MainActivity.handleWebBookmarkShareIntent`、`NavGraph` 收藏 Tab、`BookshelfSearchOverlay` 必应行、`CoverSearchEngine` 统一 | B | 迁移单测 + `OpenGraphFetcherTest` 全绿；分享链接→收藏卡片→`MochiBrowserSheet` 打开；必应轻搜 2 击内 |
| **F** | MochiBrowserSheet 全仓替换 + web-clipper 接线 | §4.4 `AppBrowser`/`ShufangBrowserHost` + 13 处导流；§4.3 `WebClipRepository`、`WebClipBrowserHost` 叠层胶囊、`BookImportPipeline` 入库、SPA 反射可选；分享页/关于页外链全部收口 | D/E | 13 处 ACTION_VIEW 只剩 mailto/tel/非 http；剪藏 3 类网页入库并能用 md-engine 打开 |
| **G** | 设置/详情/阅读器浮层最后换装 + backdrop 清零 | 设置全套（含 §6 信息架构、关于页）、书籍详情/笔记/批注、`ReaderScreen` 四角浮层/Aa/Toc/Search/选区、`RasterReaderScreen` 顶底栏、`ThemeSettingsSheet`、`TxtEditor`、`Excerpt`、`BookShare`、`Space` 暖色适配 | A-C | `grep -rl 'import com.kyant.backdrop' app/src/main/java/app = 0`；`grep -rn "LiquidGlassSurface\|LiquidGlassButton"`=0（或仅剩待删文件）；`third_party:backdrop` 仅作为 mochi 运行时依赖保留（§3.1.2） |

> 每步都要过 `ci.yml` 静态检查门禁（`:app:compileReleaseKotlin` + lint + JVM 单测）并只编 `release` APK；字体/许可/合规文件（`LICENSE`、`NOTICE`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`）不得删。

---

## 8. 总验收清单（重构完成时逐项打勾）

### 8.1 静态门禁（grep，全部在仓库根执行）

```bash
# 1) 旧实时折射玻璃在 App 代码中清零（third_party 模块与 mochi 内部除外）
grep -rn '^[[:space:]]*import com\.kyant\.backdrop' app/src/main/java/app --include=*.kt | wc -l   # 期望 0
# 2) Haze 清零
grep -rn 'dev\.chrisbanes\.haze' app/src --include=*.kt | wc -l                                   # 期望 0
# 3) 砖红默认与硬编码清零
grep -rn 'E85D5D\|D92D3A\|FF6961\|B8D92D3A' app/src/main/java --include=*.kt | wc -l              # 期望 0
# 4) 旧吉祥物/头图资源引用清零
grep -rn 'about_header\|lumi_chan_background\|lumi_chan_secondary\|lumi_chan\b' app/src/main/java --include=*.kt | wc -l  # 期望 0（AppIconStyle.LUMI_CHAN 一并删）
# 5) 旧公告体系入口清零
grep -rn 'NoticeHistory\|ReceivedNotice\|RemoteNotice\|NotificationBannerHost' app/src/main/java --include=*.kt | wc -l # 期望 0（m2 完成后）
# 6) 外链 ACTION_VIEW 只剩非 http(s)（mailto/tel/下载/系统分享）
grep -rn 'ACTION_VIEW' app/src/main/java --include=*.kt
# 7) 4 模块真实通电
grep -rn 'md_engine\|ShufangMd' app/src/main/java --include=*.kt | wc -l        # >0
grep -rn 'MochiBrowserSheet\|rememberMochiBrowserState' app/src/main/java --include=*.kt | wc -l  # >0
grep -rn 'WebBookmarkDao\|WebBookmarksScreen\|WebBookmarkRepository' app/src/main/java --include=*.kt | wc -l # >0
grep -rn 'WebClipperService\|WebClipBrowserHost' app/src/main/java --include=*.kt | wc -l # >0
# 8) 设置页公告按钮/入口不存在
grep -n 'notice_history_title' app/src/main/java/app/shufang/reader/ui/settings/SettingsScreen.kt | wc -l  # 期望 0
```

### 8.2 真机走查（390×844 直板机 + OLED 暗色）

- [ ] 启动 / 主页 / 书架（2 列无字）/ 统计 / 设置 / 收藏：**无粉黄渐变、无砖红、无暖黄底块**；底栏 `MochiTabBar` 为真通透玻璃 + 清晰选中胶囊（或纯色模式时也非死白遮挡）。
- [ ] 书架无空 `lumi` 文件夹；导入框为白卡细线；有封面的书不显示书名，仅进度微字 + `…`。
- [ ] 阅读器（EPUB/MD/TXT/PDF）：正文上方所有浮层（四角、Aa、目录、搜索、脚注、选区）**完全不透字**（把正文放大截图/白底黑字下目检），无 backdrop 折射；OLED 纯黑 `#000000`。
- [ ] 4 事后：`.md` 打开，KaTeX 公式 / Mermaid 流程图 / 表格 / Callout / 脚注 / 代码高亮 / 右侧刻度轨 / 顶部 `§n 节名` 微字 / 恢复进度闪蓝线 全部可用。
- [ ] 系统分享一个链接 → 收藏页出现 OG 卡片 → 点击在 `MochiBrowserSheet` 内打开；搜索框输入词 → 必应轻搜在 Sheet 内出结果；`…` 附近「存为离线文章」→ 书架多出该文章并能离线阅读（断网）。
- [ ] 入口深度：日志中心 ≤2 击；收藏 ≤1 击；必应轻搜 ≤2 击；应用主题 ≤2 击；阅读 Aa 1 击；导入 ≤2 击；关于 ≤2 击；**无公告/通知中心入口**。
- [ ] `ci.yml` 全绿 + 仅 `release` APK。

### 8.3 已知风险与未决项（交给主 Agent 决策）

1. **`third_party:backdrop` 去留**：如 §3.1.2 所述，mochi-compose 0.6.6 仍引用 `com.kyant.backdrop`，App 侧清零后该模块仍需保留供 mochi 运行时使用；要彻底删模块需单开依赖治理 PR（换回 `io.github.kyant0:backdrop:1.0.6` 并验证 R8/无重复类）。本蓝图建议不混做。
2. **`MochiBrowserSheet` 菜单无法扩展**：0.6.6 无 `menuItems` 插槽，只能用叠层胶囊方案（§4.3.3）；若产品坚持「必须在 `…` 菜单内」，需向 mochi 上游提 feature request 或接受 fork（不推荐）。
3. **Tab 数量**：4 Tab（主页/书架/收藏/统计）在 390dp 屏可行（`MochiTabBar` 自动收窄）；若 360dp 屏过挤，退为 3 Tab（主页/书架/收藏）并把统计入口留在主页（已存在「统计 ›」）。
4. **上游戏隐藏玩法（LumiSpace / 记忆墙 / CoverFlow / Spine / Tiles / 订阅）**：默认关闭或未解锁；新蓝图不把它们放入一级导航，暖色 token 仅按需适配；是否随 `chore/m2-deep-slim-and-minsdk33` 删除，以该 PR 为准。
5. **`md-engine` 选区/笔记/TTS**：离线内核尚未桥接这三项（`md-engine/INTEGRATION.md §3.1` 只到 footnote/copy/link/locate），因此 PR D 必须保留 `MarkdownNativeReader` 回退开关直到 PR6 补齐。
6. **`lxgw_wenkai.ttf` 13.87 MB 已随 APK** 与 `ShufangFonts.kt` 注释「不随包」不一致：需统一口径（建议保留内置 + 修正文档，或按需下载 + 删除 res/font 文件并改 `AppTokens.kt:101` 等 8 处引用）。

---

## 附录 A · `com.kyant.backdrop` import 的 71 个文件全表（grep 原样，按路径排序）

> 复现：`grep -rc '^\s*import com\.kyant\.backdrop' app/src/main/java --include=*.kt | grep -v ':0' | sort`；合计 **71 文件 / 189 行 import**。类别：A=旧玻璃控件基座，B=导航/主题壳，C=书架/主页/统计/隐私/空间，D=设置/反馈/活动/工具，E=阅读器层。

### ui/components/（旧玻璃控件与通用组件）（16）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/components/AnchoredLiquidGlassMenu.kt` | 5 | A/B |
| `ui/components/AnnotationTagSheet.kt` | 1 | A/B |
| `ui/components/CollapsingPageScaffold.kt` | 2 | A/B |
| `ui/components/FloatingTabBar.kt` | 11 | A/B |
| `ui/components/GlassBitmapBackdrop.kt` | 1 | A/B |
| `ui/components/LiquidGlassDialog.kt` | 1 | A/B |
| `ui/components/LiquidGlassSegmentedControl.kt` | 6 | A/B |
| `ui/components/LiquidGlassSurface.kt` | 10 | A/B |
| `ui/components/LiquidGlassSwitch.kt` | 10 | A/B |
| `ui/components/LiquidMenuOptics.kt` | 5 | A/B |
| `ui/components/LumiCardSurface.kt` | 4 | A/B |
| `ui/components/NotificationBanner.kt` | 1 | 公告(随m2删) |
| `ui/components/PillSlider.kt` | 10 | A/B |
| `ui/components/ProgressiveTopBlur.kt` | 9 | A/B |
| `ui/components/SelectionMenuSettingsEditor.kt` | 1 | A/B |
| `ui/components/StatusGradient.kt` | 3 | A/B |

### ui/reader/（16）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/reader/EpubComicSwitchDialog.kt` | 1 | E/D |
| `ui/reader/HighlightRulesSheet.kt` | 1 | E/D |
| `ui/reader/ListeningResumePrompt.kt` | 1 | E/D |
| `ui/reader/LocalDictionarySheet.kt` | 3 | E/D |
| `ui/reader/PdfTextAnnotations.kt` | 1 | E/D |
| `ui/reader/PdfTextSelectionActions.kt` | 1 | E/D |
| `ui/reader/RasterReaderScreen.kt` | 3 | E/D |
| `ui/reader/ReaderAnnotationTagControls.kt` | 1 | E/D |
| `ui/reader/ReaderScreen.kt` | 3 | E/D |
| `ui/reader/ReaderSearchNavigation.kt` | 1 | E/D |
| `ui/reader/ThemeSettingsSheet.kt` | 2 | E/D |
| `ui/reader/TtsExitDialog.kt` | 1 | E/D |
| `ui/reader/TtsStartDialog.kt` | 1 | E/D |
| `ui/reader/TxtEditorActivity.kt` | 2 | E/D |
| `ui/reader/TxtEditorScreen.kt` | 1 | E/D |
| `ui/reader/finish/BookFinishPage.kt` | 1 | E/D |

### ui/home/（11）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/home/AuthorizedFolderBooksActivity.kt` | 1 | C |
| `ui/home/AuthorizedFolderBooksScreen.kt` | 3 | C |
| `ui/home/ContinueReadingCardFrame.kt` | 3 | C |
| `ui/home/HomeScreen.kt` | 3 | C |
| `ui/home/ImportBooksSheet.kt` | 2 | C |
| `ui/home/remote/RemoteBookDetailsScreen.kt` | 2 | C |
| `ui/home/remote/RemoteBottomBar.kt` | 1 | C |
| `ui/home/remote/RemoteBrowserScreen.kt` | 3 | C |
| `ui/home/remote/RemoteLibraryRoute.kt` | 1 | C |
| `ui/home/remote/RemoteSourceScreens.kt` | 1 | C |
| `ui/home/remote/RemoteThemedContent.kt` | 2 | C |

### ui/settings/（8）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/settings/AuthorizedFoldersActivity.kt` | 2 | D |
| `ui/settings/CollapsingSettingsScaffold.kt` | 3 | D |
| `ui/settings/ReaderCustomizationScreens.kt` | 3 | D |
| `ui/settings/ReaderSettingsPreviewActivity.kt` | 2 | D |
| `ui/settings/SelectionMenuSettingsScreen.kt` | 2 | D |
| `ui/settings/SettingsActivity.kt` | 2 | D |
| `ui/settings/SettingsDetailScreens.kt` | 2 | D |
| `ui/settings/SettingsSearchLayout.kt` | 2 | D |

### ui/bookshelf/（7）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/bookshelf/AnnotationFeedScreen.kt` | 2 | C |
| `ui/bookshelf/BookDetailsActivity.kt` | 2 | C |
| `ui/bookshelf/BookNotesScreen.kt` | 3 | C |
| `ui/bookshelf/BookReviewActivity.kt` | 2 | C |
| `ui/bookshelf/BookshelfScreen.kt` | 3 | C |
| `ui/bookshelf/CoverFlowBookshelf.kt` | 2 | C |
| `ui/bookshelf/spine/SpineBookshelf.kt` | 3 | C |

### ui/navigation · ui/theme · ui/brand（5）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/brand/LumiDawn.kt` | 2 | A/B |
| `ui/navigation/HomeBottomBar.kt` | 1 | A/B |
| `ui/navigation/MainTabsPager.kt` | 3 | A/B |
| `ui/navigation/NavGraph.kt` | 4 | A/B |
| `ui/theme/LumiBackground.kt` | 4 | A/B |

### 根 / 其它（2）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `MainActivity.kt` | 2 | D |
| `ui/listening/ListeningMiniPlayer.kt` | 1 | D/E |

### dictionary/（1）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `dictionary/DictionaryUi.kt` | 1 | E/D |

### ui/bookshare/（1）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/bookshare/BookShareActivity.kt` | 2 | D |

### ui/excerpt/（1）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/excerpt/ExcerptActivity.kt` | 2 | D |

### ui/privacy/（1）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/privacy/HiddenLibraryScreen.kt` | 2 | C |

### ui/space/（1）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/space/LumiSpaceHome.kt` | 2 | C |

### ui/statistics/（1）

| 文件（相对 `app/src/main/java/app/shufang/reader/`） | import 行 | 类别 |
|---|---:|---|
| `ui/statistics/StatisticsScreen.kt` | 2 | C |

## 附录 B · 41 个 Manifest Activity 清单（UI 换壳优先级映射）

| 组 | Activity | 处理阶段 |
|---|---|---|
| 主入口 | `.MainActivity` | A/B/C |
| 启动别名（无 UI） | `.ui.splash.{SplashLaunchActivity,SplashLauncherActivity,ClassicSplashLauncherActivity,ClassicDirectLauncherActivity,DirectLauncherActivity,DirectLaunchActivity,Lumi2AutoSplashLauncherActivity,Lumi2AutoDirectLauncherActivity,Lumi2DarkSplashLauncherActivity,Lumi2DarkDirectLauncherActivity,LumiChanSplashLauncherActivity,LumiChanDirectLauncherActivity}`（按 `LauncherActivities.kt` 实际清单为准） | m2 瘦身/图标统一 |
| 欢迎 | `.ui.welcome.WelcomeActivity` | A（去 LumiDawn 暖色） |
| 阅读器/工具 | `.ui.reader.{FullScreenTtsActivity,TxtEditorActivity,TxtTocRuleHelpActivity,ReplacementRuleHelpActivity}`、`.ui.excerpt.ExcerptActivity`、`.ui.bookshare.BookShareActivity` | G |
| 书架/详情 | `.ui.bookshelf.{BookDetailsActivity,BookNotesActivity,AnnotationFeedActivity,BookReviewActivity,BookshelfCategoriesActivity,BookshelfCategoryBooksActivity,CoverSearchActivity}` | G |
| 设置/日志 | `.ui.settings.{SettingsActivity,DetailActivity,FeedbackActivity,DiagnosticActivity,LogCenterActivity,AuthorizedFoldersActivity,ListeningPageSettingsActivity,ReaderSettingsPreviewActivity,SponsorActivity,WebViewActivity}` | A/G |
| 远程书库 | `.ui.home.remote.{RemoteLibraryActivity,RemoteBookDetailsActivity,RemoteSourceFormActivity}`、`.ui.home.AuthorizedFolderBooksActivity` | G |

## 附录 C · 参考资产（本次审计实际读取并核对的文件）

- 模块交付说明：`/workspace/shufang-modules/md-engine/INTEGRATION.md`、`og-cards/INTEGRATION.md`、`web-clipper/INTEGRATION.md`、`m1-ui/INTEGRATION.md`、`diagnostics/INTEGRATION.md`
- 设计规范：`/workspace/shufang-modules/UI_GUIDELINES.md`、`ui-prototype/UI_DESIGN_SPEC.md` + `ui-prototype/shots/01..07.png`
- 看板/蓝图：`/workspace/shufang-modules/HANDOFF.md`、`PARALLEL_BOARD.md`、`MIGRATION_BLUEPRINT.md`、`UPSTREAM_INVENTORY.md`
- mochi-compose 0.6.6 真源码（AAR 解包）：`/workspace/scratch/m1ui_build/mochi_src/{commonMain,androidMain}/ui/feice/mochi/…`（已核实 `MochiTabBar`、`MochiBrowserSheet`、`MochiBrowserState`、`MochiBrowserDefaults`、`MochiSheet`、`MochiDropdown`、`MochiContextMenu`、`MochiSwitch`、`MochiSlider`、`MochiSegmentedControl`、`MochiConfirmationDialog`、`MochiEmptyState`、`MochiSkeleton`、`MochiToast`、`MochiMaterialsScope`、`mochiGlassMaterials`、`MochiNavigationRail`、`MochiBarChart/MochiLineChart/MochiSectorChart`、`MochiKeypad` 等）
- 官方技能：`/workspace/design-skills/android-skills/`（`jetpack-compose`、`performance`、`navigation`、`security`、`testing`、`migration` 等）
- 真机截图证据（用户 12-20 21:30 发）：`/workspace/attachments/2026-12-20/1000129061-…jpg`（统计页粉黄+底栏）、`1000129062-…jpg`（书架 `书库 > lumi` + 虚线 `+`）、`1000129063-…jpg`（主页粉黄 + 砖红「日」/「导入」）
- 审计基线克隆：`/workspace/scratch/shufang-ui-audit`（`6200f31`，只读）
