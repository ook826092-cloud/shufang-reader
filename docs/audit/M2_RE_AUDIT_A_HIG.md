# 随身书房 · M2 发版前独立复审 A（Apple HIG / SwiftUI 深度复评）

> 角色：发版前独立复审官 A（**只读审计**，未改任何代码、未提 PR、未发版）
> 审计时间：2026-12-21（Asia/Shanghai）
> 审计对象（两棵树，逐项分开注明）：
> 1. **`origin/main` = `704545547f0b2560e856de43dd23727d3e543d6e`**（`7045455`，已含 PR #22 `2139695` + PR #23 `e2054b1` + CI 提速 #25/#51/#52），只读快照 `/workspace/scratch/shufang-reaudit-a/main`；**下文的「行号」如无特别注明，均指 `7045455`。**
> 2. **PR #53 `feat/m2-ui-polish-final-tails` 最新 head `2ee88f303726494539f149c08c9c9ce4bb9e9166`**（`2ee88f3`，OPEN，CI 当前未绿：分片 0/1/2/3、静态检查、CodeQL java-kotlin 均为 fail），只读快照 `/workspace/scratch/shufang-reaudit-a/pr53w`，live patch 存 `/workspace/scratch/shufang-reaudit-a/pr53_live.patch`（70 files, +930/−752）。下称 **「PR #53 待合入」**。
>
> 对照基线：上一轮 A 审原文 `shufang-modules/M2_PRE_RELEASE_AUDIT_A_HIG.md`（4.0/10，B1–B13，基于 `ef5a2de`）、`design-skills/stringers/design-md/apple/DESIGN.md`（iOS 26 Liquid Glass）、仓库 `docs/ui/UI_FULL_AUDIT_AND_REBUILD_PLAN.md`（4 Tab 骨架）、上游源码树 `Lumi_Books@b9f734a9…`（做包名归一后的行级 diff）。

---

## 0. 最终判决：**BLOCK（不可发 v0.3.0-m2）**

> ### 最终分数：**5.2 / 10**（`origin/main@7045455` 实测）
> ### 若计入尚未合入的 PR #53：**5.6 / 10**（仍未达 9.0，且 PR #53 当前 CI 未绿、不构成可发状态）
> **门禁线：`≥ 9.0 / 10` 才 PASS → 判定：BLOCK。**

| 门禁维度（用户军令状口径） | 上一轮 `ef5a2de` | 本轮 `origin/main` `7045455` | 计入 PR #53 待合入 | 一句话依据 |
|---|---:|---:|---:|---|
| ① 像原生 iPhone / SwiftUI 应用（第一眼 + 主路径深度） | 4.0 | **5.5** | **6.0** | 四个一级 Tab 的外壳明显换血（无字书架/2 列收藏/Mochi 表单/开关/对话框/抽屉），但**开书后的阅读器主体仍是 90%+ 上游**，二级页大半没动，横屏还出现了新回归 |
| ② 信息架构：1–2 击直达、符合人类直觉 | 4.0 | **4.6** | **4.7** | 导入加了书架顶部 `+`（2 击）；但「收藏」仍指网页、分组/标签管理在 OSS 版不可达、笔记导出要先进书内笔记页、统计页头不统一、心形喜欢不持久 |
| ③ 动效与触觉（弹簧 / Sheet / 按压 / Haptics） | 4.5 | **5.5** | **6.1** | MochiDialog/MochiSheet/MochiSwitch/MochiSlider/MochiToast 真接线、全局去 Ripple；但 209 处 clickable 只有 46 处有按压缩放/染色（其余「按了没反应」），ThemeSettingsSheet 仍是自绘 in-window sheet |
| **三维均分（门禁口径）** | **4.2**→判 4.0 | **5.2** | **5.6** | 与 9.0 差 **3.4–3.8 分**，不是「补几处小刺」的距离 |

> 附：上一轮内部的六维表若按同样方法重算，本轮为：第一眼 5.5 / 静态视觉 6.3 / 动效 5.5 / IA 4.6 / 组件化 5.4 / 「80% 自研」1.5 → 均分 **4.8**（PR #53 计入 5.3）。**「像不像 iPhone 应用」从 4.0 只走到 5.5–6.0：进步真实，但离 9.0 只走了一小半。**

### 一句话理由

**PR #22 把「换皮」从「底色 + 几个样板间」推进到了「四个一级 Tab 的外壳 + 全 App 的开关/对话框/底部 Sheet/下拉菜单/日志中心」，PR #53 再把 Toast 清零、把阅读器目录/笔记/搜索抽屉换成 `MochiSheet`、把听书卡换成 Apple Music 风紧凑卡——这些都是真进步。但 (1) 用户 80% 时间的阅读器主体 `ui/reader` 89,026 行里新侧改动只有 2.4%（PR #53 计入也仅 2.5%），Aa 面板 5,218 行 80% 仍是上游；(2) B4「升级提示」一字未动；(3) 书架列表/搜索、笔记、批注流仍是 112dp 卡片流（B11）；(4) 自研/重写占比 11.2%，和上一轮完全持平（B6）；(5) B10 的「横屏统一」留下 `useSideNavigation` 的布局契约没删，横屏会左空出一条侧栏宽的空区、底部还会被 Dock 压住——这是新引入的回归。** 以「别人一看就觉得这是 iPhone / SwiftUI 应用」这把尺子量，当前是「换上了 Mochi 控件的安卓阅读器」，还不是 iPhone 原生应用。

---

## 1. 必改清单 B1–B13 逐项核验（可直接同步到 Issue #27）

> 图例：✅ 已解决｜🟡 部分解决｜❌ 未解决。「main」= `7045455`；「PR53」= `2ee88f3` 待合入。

- [ ] **B1 书架无字大书封常驻 —— 🟡 部分**
  - ✅（main）默认 2 列网格不再受 `folders.isEmpty()` 限制：`BookshelfScreen.kt:1976-2047` 条件为 `renderedMode == Grid && !isEditing && (books.isNotEmpty() || folders.isNotEmpty()) && gridReorder.draftOrder == null`，有文件夹时走 `WordlessBookshelfGrid`；文件夹长成一张白色分组卡 + 56dp 行 + 蓝色 Lucide `folder` + 尾部 `N 本` + 细 `chevron-right` + 0.5dp 左缩进细线（`BookCoverHardcover.kt:439-571`）；竖屏顶部新增 44dp `+` 导入圆钮（`BookshelfScreen.kt:2541-2551`，`BookshelfTitleActionSize=44.dp:2247`）；面包屑 ` > ` 文本换成 `MochiLucideIcon("chevron-right")`（`BookshelfScreen.kt:2219-2224`）。
  - ❌ 仍回落旧网格：**编辑态 / 拖拽排序 draft / 3 列 `CompactGrid` / 列表模式**（`BookshelfScreen.kt:1976,2051-2187`）→ `FolderGridItem` (`:3505`)、`BookGridItem` (`:3073-3370`：0.75 3:4 封面 + 灰底无封面 + 书名/作者/进度条/心形图钉云朵，6dp 圆角)、`BookshelfSearchResultItem` (`BookshelfSearchOverlay.kt:665`，20dp 卡片、`heightIn(min=112.dp)`、68×94 封面)。**进入/退出多选仍会整页版式跳变（4dp/164:236 无字 ↔ 6dp/3:4 有字）**。
  - PR53：未动。
- [ ] **B2 淘汰 Material 3 老安卓控件 —— 🟡 部分**
  - ✅（main）`LiquidGlassSwitch.kt:105` → `MochiSwitch`（覆盖 `SettingsSwitchRow` 等 18 处设置开关）；`LiquidGlassDialog.kt:519-560` `LiquidGlassAlertDialog` → `MochiDialog`（~90 处调用零改动）；`AppBottomSheet.kt:43` → `MochiSheet`；`AppDropdownMenu.kt` 自绘 iOS 白底 0.5dp 细线 `Popup`；日志中心 `IosSwitch` → `MochiSwitch`（`LogCenterPalette.kt:162`）、`SegmentedTabs` → `MochiSegmentedControl`（`LogListSection.kt:50`）；`PillSlider.kt:67` 委托 `MochiSlider`；`ShufangTheme.kt:195-199,375-392` 把 `LocalIndication` 换成无涟漪 `ShufangPressIndication`。
  - ❌（main）系统 `Toast.makeText` **129 处**（上一轮 129，未减）；**裸 M3 调用仍在**：`WelcomeScreen.kt:508` `Switch`（语言/墨水屏引导页）、`ListeningResumePrompt.kt:174` `AlertDialog` + `:138,:149` `TextButton`、`ImportBooksSheet.kt:327` `ModalBottomSheet`、`ReaderScreen.kt:3263,3268` `TextButton`、`:7407` `Checkbox`、`EpubNavigationOverlay.kt:82,108,155-191` 7 处 `TextButton`、`ArchivedBooksScreen.kt:69,102` `TextButton`、`ShufangTimePicker.kt:51,54` `TextButton`、`AppDialogAction.kt:65` `TextButton`、`LiquidGlassButton.kt:55` / `LiquidGlassIconButton`（M3 `TextButton`/`IconButton`，~115 处调用）、`BookMetadataRepairSheet.kt:168` `Checkbox`，以及大量 M3 `CircularProgressIndicator`。
  - 🟡（PR53 待合入）`Toast.makeText` 129 → **2**（`service/FloatingSubtitleOverlayController.kt:323` 后台服务、`ui/reader/MarkdownEngineReader.kt:710`「已复制」按 PR #23 禁动文件暂留），新增 `ui/components/AppToast.kt`（`AppToastBus` + `AppMochiToastHost`），21+ Activity 挂 Host；**上述裸 M3 调用 PR53 未清**。
- [ ] **B3 阅读器主屏与阅读设置换装 —— ❌ 未解决**
  - 量化（对上游包名归一后内容 diff，非 CRLF 噪声）：`ui/reader` 214 文件 **89,026 行，新侧改动 2,152 行 = 2.4%**。分文件：`ReaderScreen.kt` 14,154 行（改 9.2%，只换了 `ReaderTopBar`/`FloatingReaderMenu` 外壳与把工具收进 `…`）、`ThemeSettingsSheet.kt` 5,219 行（16.4%）、`TtsPlayerPanel.kt` 582 行（7.3%）、`RasterReaderScreen.kt` 5,164 行（4.1%）、`EpubWebViewReader.kt` 4,717 行（1.7%）、`HighlightRulesSheet.kt` 1,534 行（1.2%）、`ReaderControlGrid.kt`、`LocalDictionarySheet.kt`、`SelectionMenuSettingsEditor.kt` 等 ≈0%。`ReaderScreen` 仍有 15 处 `LiquidGlassSurface`、`HighlightRulesSheet`/`LocalDictionarySheet`/`SelectionMenu` 仍旧壳。
  - （PR53 待合入）`TocSheet`/`NotesListSheet`/`SearchSheet` 外壳改 `MochiSheet`（`ReaderScreen.kt:10374,11316,13575`）+ `MochiSheetHeader` + `MochiSegmentedControl`；`TtsPlayerPanel` 去掉 3 处 `LiquidGlassSurface`/`LocalRippleConfiguration` 改纯白卡 + `MochiIconButton`/`MochiButton`；`ReaderScreen` 11.1%、`ThemeSettingsSheet` 19.4%。**但**：Aa 面板仍是 5,178 行，保留 `adaptiveSheetFrame` + `materialBottomSheetMotion` 的自绘 in-window sheet（`ThemeSettingsSheet.kt:430-465`，未真用 `MochiSheet`），正文 80% 是上游控件/圆角；`NetworkSearchSheet`/`ReplacementRulesSheet`/`ReaderSelectionNoteSheet` 仍 `LiquidGlassSheetContainer`（`ReaderScreen.kt:11575,12759,13410` 附近）；`RasterReaderScreen`/`EpubWebViewReader`/`HighlightRulesSheet`/词典/选字菜单未换。**B3 维持 ❌。**
- [ ] **B4 清除升级提示残留 —— ❌ 未解决（main 与 PR53 均未动）**
  - `MainActivity.kt:878` 每次启动 `performStartupUpdateCheck()` → `:1294-1320` 联网 `UpdateChecker.fetchUpdateConfig()`，弹 `AppUpdateDialog`（`:1168`）。
  - `SettingsDetailScreens.kt:2223` 关于页「检查更新」胶囊（30dp 高，热区仍 <44dp）+ `:2235` `renderUpdatePreviewControl()` + `:2275` `UpdateChannelSection`（`:2757-2810`）。
  - 相关文案 `res/values/strings.xml` `check_update` / `checking_update` / `update_channel_*` / `update_config_unavailable` 仍在。
- [ ] **B5 硬编码简体中文全部资源化 —— 🟡 部分**
  - ✅（main）统计/收藏/日志主屏/Dock/主页卡片/首页共 131 个键进 `values` + 7 套 locale；Dock 枚举改 `@StringRes`（`ShufangBottomDock.kt:54-64`）、`searchPlaceholder = stringResource(dock_search_placeholder)`。
  - ✅（PR53 待合入）`LogDetailSheet`/`LogExportSheet`/`LogListSection`/`SettingsDetailScreens`（`随身书房 · 冷灰白` → `ui_tail_theme_shufang_cool_white`）/`FeedbackActivity` 等再资源化 34 键（`ui_tail_*`），8 套 strings 对称校验通过（34 键全在用、无缺失）。
  - ❌（两棵树都残留）`ui/home/ReadingGoalSheet.kt:83-264` **17 处**（新写的 Mochi 阅读目标面板整张是简体写死：「阅读目标」「今日已读」「距离目标还差…」「已连续阅读…」「正在读《…》」「本周打卡」「每日目标」「当前目标…」「保存为每日…」）；`shufang/ui/components/BookCoverHardcover.kt:596-641` **8 处**（`"《$title》封面"`、`"打开《…》"`、`"《…》更多操作"`、兜底封面品牌字「随身书房」）；`shufang/ui/components/ShufangBrowserHost.kt` **5 处**（「已存入书架 / 书库里已有这篇文章 / 剪藏失败」）；`shufang/feature/diagnostics/LogCenter.kt` **6 处**（PR #23 禁动）；`ui/navigation/NavGraph.kt` **3 处**（Markdown 主入口选择对话框）；`ui/reader/ReaderScreen.kt` **2 处**（`"$currentPage / $total · 第${rightChapterIndex + 1}章 …"`、离线内核切回提示）；`ui/bookshelf/BookshelfSearchOverlay.kt` 1 处（「在必应搜索「…」」）；`shufang/feature/webclipper/*` 会把 `SsrfGuard`/`WebClipRepository` 的简体异常串直接 toast 出来。其余如 `SettingsSearchCatalog` 关键词、`WelcomeScreen` 语种自称、`TranslationSettingsScreen` 语言名属合理例外。
- [ ] **B6 自研/重构占比 —— ❌ 未解决（与上一轮持平）**
  - 复现口径：上游 `Lumi_Books@b9f734a` 包名归一 `com.huangder.lumibooks → app.shufang.reader` 后按文件 `difflib` 行级 diff（脚本 `/workspace/scratch/shufang-reaudit-a/wip_ratio.py`）。
  - **main**：`ui/` 491 文件 / 168,067 行 + `shufang/` 36 文件 / 13,894 行 = **181,961 行**。
    - 诚实口径（`shufang/` 全量 + 全新 `ui/` 文件 + ≥40% 重写文件）= **20,272 行 = 11.1%**（上一轮 **11.2%**）
    - 宽松口径（再加 26 个 15–40% 中度改动文件整文件）= **40,532 行 = 22.3%**（上一轮 20.5%）
  - **PR #53**：**11.2%**（宽松 22.6%）。
  - 分区改动率（新侧改动行/总行）：`ui/reader` **2.4%**、`ui/settings` **3.9%**、`ui/bookshelf` **4.2%**、`ui/home` **4.9%**、`ui/components` 7.2%、`ui/statistics` 25.1%、`ui/welcome` 50.0%。PR #22 的 +3706/−3663 `BookshelfScreen` 是整体 CRLF→LF 造成的行数噪声，对上游的真实内容 diff 只有 **20.0%**（+250/−549）。
  - 详见 §3。
- [ ] **B7 引导流程尾页清理 —— ✅ 已解决（main）**
  - `WelcomeScreen.kt:334` `WelcomePage.SUPPORT -> LaunchedEffect(Unit) { onFinished() }`，`SupportProjectPage`/`SupportWelcomeButton` 已删；全文件无 `LocalAppTheme provides "liquid_glass"`；`WelcomeActivity.kt:197` 主题选项改 `["lumi", "material3"]`；`AnimatedContent` 改 `spring(dampingRatio=0.86f, stiffness=420f)`（`WelcomeScreen.kt:280-293`）。
  - 残留小刺：`WelcomePage.SUPPORT` 枚举与 `oss/.../EditionUi.kt:58 EditionWelcomeFinalPage` 死桩仍在（已无调用）；语言页的 `Switch` 还是 M3（归 B2）。
- [ ] **B8 关键小字对比度 —— 🟡 基本解决（差 1 个色值）**
  - ✅ `ShufangUiTokens.TextSecondary #8E8E93 → #636366`（`BookCoverHardcover.kt:85`）：对 `#FFFFFF` = **5.99:1**，对 `#F2F2F7` = **5.37:1**，封面下 11sp 进度微字与「之前读过」副标题（`ShufangHomeCards.kt:572`）达标；`GoalCardLight → #FFFFFF`（`:100`）。
  - ❌ 封面下 `…` 仍用 `TextTertiary #8E8E93`（`BookCoverHardcover.kt:86,637`）：对 `#F2F2F7` 画布 = **2.92:1**，低于 WCAG 非文本控件 3:1；需降到 ≤`#7C7C82` 或直接用 `#636366`。
- [ ] **B9 Dock 玻璃真实折射与防透字死分支 —— 🟡 部分**
  - ✅ `LiquidGlassSurface.kt:507,595-604` `frostedActive = frostedOverlay && !LocalEInkMode.current`，不再依赖已归一的 `liquid_glass`，92%/94% 实底 + 0.5dp 描边真正生效；`ReaderTopBar` 实底 92% 不糊字。
  - ❌ 内容仍不从 Dock 下滚过：`HomeScreen.kt:190` 底部 `+96.dp`、`StatisticsScreen.kt:162` `140.dp`、`WebBookmarksScreen.kt:350` `130.dp`（仅书架改 24dp：`BookshelfScreen.kt:294-297,1050-1054`）→ 主页/统计/收藏滚动到底时 Dock 下仍是一块冷灰白实底，玻璃无内容可折射，静态看就是「一条灰胶囊」。
  - 残留：`NavGraph.kt:1384-1394` `hazeState`/`hazeSource` 在 `lumi` 下不可达仍在计算。
- [ ] **B10 横屏 / 平板统一新 Tab 栏 —— 🟡 部分（新引入横屏布局回归）**
  - ✅（main）`NavGraph.kt:2050-2116` 全端只渲染 `ShufangBottomDock`（`MochiTabBar`），不再调用 `FloatingTabBar`/`FloatingImportButton`；`ShufangBottomDock` 默认 tabs 改 4 个（`ShufangBottomDock.kt:127-128`）；`onReselect` 接线（`NavGraph.kt:2089-2091`，主页回顶/书架重置 token）；`LocalMainNavigationInsets` 与 `mochiBackdropSource` 全场景挂接。
  - ❌ **回归**：`NavGraph.kt:667-700` 仍按 `useSideNavigation = usesSideChrome`（横屏手机、宽屏平板、折叠屏内屏都为 true，见 `ui/layout/AdaptiveWindowInfo.kt:48-52`）把 `MainNavigationInsets(start = sideNavigationReserve, bottomBar = false)` 下发，**但侧栏已不再绘制**：`sideNavigationReserve = 16dp + rail 厚 + 8dp ≈ 72dp`。结果：横屏下 Home（`HomeScreen.kt:258-263`）、统计（`StatisticsScreen.kt:154`）、书架（`BookshelfScreen.kt:1018,1552`）左侧平白空出一条侧栏宽的空白；`bottomBar=false` 又让统计/书架改用 64dp/24dp 底距，而 `ShufangBottomDock` 仍 `align(BottomCenter)` 浮在底部（`NavGraph.kt:2029`、`padding(top=32.dp,bottom=10.dp)`）→ 末项会被 Dock 压住。入场动画也仍走横向 `slideInHorizontally`（`:1982-1990`）。
  - 死代码：`ui/components/FloatingTabBar.kt`（1,444 行）、`ui/navigation/HomeBottomBar.kt`（129 行，`:49` 还 import `FloatingTabBar`）未删；`ui/components/AmbientGlow.kt` 仅剩定义无调用。
- [ ] **B11 去过度卡片化列表 —— 🟡 部分**
  - ✅ `LogListSection.kt:176-310`：请求/报错列表改单一 16dp 白卡 + 0.5dp 缩进细线；`LogSettingsSheet` 4 项并一张白卡；`StatisticsScreen.kt:497,656-663`「阅读最多的书」行间 0.5dp 细线（startInset 24dp）；`BookDetailsActivity.kt:677-742` `DetailRow` 加 `detailHairline()`（但外层仍是 5 张 `LiquidGlassSurface` 卡，段间 16dp）；`GroupedRowDivider` 缩进已在多数设置行修正（`SettingsScreen.kt:499,506` 54dp / 16+30+14=60dp、`SettingsSearchLayout.kt:352` 等）。
  - ❌ `BookshelfSearchOverlay.kt:665-760` 搜索/列表行仍 20dp 圆角卡 + 0.5dp 边框 + `heightIn(min=112.dp)` + 列表项 `spacedBy(12.dp)`（`BookshelfScreen.kt:1837`）；`BookshelfScreen.kt:3362-3496` `FolderListItem` 仍 14dp 卡片、64dp、独立排布而非单白卡；`BookNotesScreen.kt:497,544,575-597,679-691` 仍 `spacedBy(AppSpace.sm)` + 卡片 + **1dp** 边；`AnnotationFeedScreen.kt:351` 同；`BookshelfFolderSheets.kt` 686 行未重做；`BookshelfScreen.kt:2453-2715` 书架第二行仍是「假搜索框 `BookshelfSearchLauncher` + 筛选胶囊 `BookshelfFilterCapsule`」，不是 `MochiSearchBar`/胶囊分段；`WebdavSyncStatusSheet.kt:183,192,199`、`PrivacySettingsScreen.kt:159`、`SettingsDetailScreens.kt:2828` 仍是 16dp 默认缩进。
  - PR53：未动这些列表。
- [ ] **B12 对照 3 张 iOS 参考图对齐 —— 🟡 部分**
  - ✅（main）收藏 Tab 已改 `MainTabHeader` + `MochiSegmentedControl`（全部/喜欢/最近）+ 淡灰 `MochiSearchBar` + **2 列 16:10 封面卡片墙**（`WebBookmarksScreen.kt:350` `GridCells.Fixed(2)`，间距 12dp/16dp 边距；`WebBookmarkCard.kt:52-188` 14dp `MochiRoundedRectangle`、无边框无阴影、左下 favicon+域名、右下心形；已收藏红 `#FF3B30`/未收藏空心）；`MochiSheet` 面板自带居中标题 + 44dp 圆钮（Toc/Notes/Search/AddLink/Log settings/OssLicenses）；日志中心 `IconCircleButton` 补了 44dp 白底 + 0.5dp 描边（`LogCenterPalette.kt:135-150`）；返回/书签/编辑/更多/翻页钮 44dp。
  - ❌ 统计页头仍是自绘 `statusBars + 18dp + 32sp`（`StatisticsScreen.kt:166-194`），未用 `MainTabHeader` → 与另外三 Tab 标题基准不齐；`…` 收藏心形只在内存（`WebBookmarksViewModel.kt:44-56` `MutableStateFlow(emptySet())`），杀进程即失，「喜欢」分段重启为空；Dock 与页头仍叫「收藏」（`strings.xml dock_tab_favorites`/`wb_title`），与书架的「收藏/`filter_favorites`」同名歧义；书架搜索/列表行、文件夹列表仍是卡片流（见 B11）；`BookshelfScreen.kt:2665-2715` 假搜索框；`BookDetailsActivity` 仍 `LiquidGlassSurface` 卡 + 无分组列表。
  - （PR53 待合入）LogCenter 顶栏已是白底描边圆钮；阅读器三抽屉已对齐参考图 1 的 Sheet 样式。
- [ ] **B13 1dp 级 / 文案级 / 转场级挑刺 —— 🟡 部分**
  - ✅ 44dp：统计翻页 `MochiIconButton(size=44.dp)`（`StatisticsScreen.kt:215-249`）；书架标题动作 `BookshelfTitleActionSize=44.dp`（`BookshelfScreen.kt:2247`）；阅读器 `ReaderTopBarButton` 44dp（`ReaderScreen.kt:7718`）；关于页图标 10dp 阴影、Insights 卡 10dp 阴影、`ShufangSegmentedControl` 2dp 阴影、笔记 FAB 8dp→2dp 均已清（`SettingsDetailScreens.kt`/`InsightsDesign.kt`/`ShufangFormControls.kt` 已无 `shadow(`）。
  - ❌ 仍在：
    - **CJK 字距**：`MainTabHeader.kt:60` 主标题 `letterSpacing = (-0.4).sp`；`ShufangHomeCards.kt:221,231,241,251,382,393,467,579,589` 有 `0.2/0.1/-1.6/-0.15/0.05` 混用（`ShufangTheme` 文字阶已归零，但这两处漏网）；`BookshelfSearchOverlay.kt:760` `(-0.2).sp`、`BookshelfScreen.kt:3433` `(-0.2).sp` 等仍压中文。
    - **阴影 33 处**：`FeedbackActivity.kt:182`(12dp)/`:733,761`(6dp)、`WelcomeScreen.kt:741`、`BookNotesScreen.kt:791`(2dp)、`BookFinishPage.kt:494`(10dp)、`SelectionMode.kt:147`(14dp)、`SelectionMenuSettingsEditor.kt:191`(8dp)、`ReaderScreen.kt:11281`(4dp)/`:13948`、`RasterReaderScreen.kt:3632`(16dp)、`FullScreenTtsScreen.kt:307`(24dp)、`TxtEditorScreen.kt:826`、`GroupedList.kt:155`(8dp)、`ReadingInsightsUi.kt:138`(3dp)、`SettingsScreen.kt:431`、`CoverSearchActivity.kt:590,627`、`BookshelfCategoriesActivity.kt:741,789`、`BookContextMenuOverlay.kt:231`、`BookshelfScreen.kt:3563`、`BookReviewActivity.kt:408`、`FeedbackActivity` 等。
    - **1dp 描边**：`BookNotesScreen.kt:597,691`、`SettingsScreen.kt:182`（头像圆框 1dp）、`ShufangFormControls.kt:322`、`ThemeSettingsSheet.kt:1927,2140,4571,4984,4985,5029,5196`、`TagTextField.kt:43`、`TagSelectionIndicator.kt:50`、`ShufangTimePicker.kt:62`、`LiquidGlassSwitch.kt:341,362`、`LiquidGlassIconButton.kt:59`、`NotificationBanner.kt:373`。
    - **<44dp 触控**：`BookshelfSearchOverlay.kt:1128,1199`（36dp）、`BookReviewActivity.kt:550`（36）、`CoverSearchActivity.kt:529`（36）、`ReaderScreen.kt:8557`（36）、`ThemeSettingsSheet.kt:1986,3852,3955,4113,4627`（36dp 胶囊/按钮）、`FullScreenTtsScreen.kt:472,531`（36dp）、`BookshelfScreen.kt:3666`（30dp）。
    - **圆角不统一**：`GroupedList.kt:44` `AppRadius.lg=18dp`、`ReadingGoalSheet.kt:52` `RoundedCornerShape(20.dp)`（非 `MochiRoundedRectangle`）、`BookshelfSearchOverlay.kt:677` 20dp、`StatisticsScreen.kt:102` 20dp、`WebBookmarkCard` 14dp、`LogListSection` 14/12/10dp、`LogCenterPalette.kt:241,266,293,352` 手写 `RoundedCornerShape(999/12/8)`。
    - **文案/占位**：`ReadingGoalSheet` 全中文；`SettingsDetailScreens.kt:2216-2221` 关于页版本号仍 Subhead(15sp) 偏大；`Strings` 「收藏」歧义；`AppType.Body=16sp`/`Caption=12sp`（未对齐 HIG 17/13）；`BookCoverHardcover.kt:521-526` 文件夹分隔线缩进 58dp 而文字列在 16+22+14=52dp，差 6dp；`BookshelfScreen.kt:2225` 面包屑 folder 字号 `AppType.Section`(20sp) 与 32sp 大标题同排；统计 2×2 `MetricTile` 仍 12dp 间距偏密。
    - **可访问性/转场**：全 App 209 处 `.clickable/combinedClickable` 仅 46 处配 `shufangPress`/`mochiPressIndication`/`lumiRowClickable`，Ripple 被全局关掉后剩余面板「按下无反馈」；`WeeklyCheckIn`（PR53 改 `MochiButton` 后 `onClick={}`，把只读打卡点变成可点按钮语义）；`ShufangBottomDock` 无 `onReselect` 已补；`WelcomeFeatureStories` 辅助文字 8.5–9sp。
    - **死代码/失联功能**：`icon_style` 路由（`DetailActivity.kt:169`）全 App 无入口、`SettingsSearchCatalog` 无收录；`AppIconStyle.SHUFANG_CHAN`（`domain/model/AppIconStyle.kt:5`）+ `LauncherComponentSelection.kt:6-52` + Manifest 旧 alias 仍在；`BookshelfCategoriesActivity` 全仓无启动点、`EditionTagManagementSettingsEntry`/`EditionTagManagementButton` 在 OSS 为 `Unit`（`oss/.../EditionUi.kt:12,34`）；`AmbientGlow.kt`、`HomeBottomBar.kt`、`FloatingTabBar.kt` 死文件；`haze` 依赖与 `hazeState` 仍在。

---

## 2. 分屏/分区复评（只看与上一轮的差异与新增证据）

### 2.1 底部 Dock / 导航（`ShufangBottomDock` / `NavGraph`）
- main：竖屏 4 Tab + 右侧放大镜搜索，官方 `MochiTabBar`（玻璃、果冻、触觉），`onReselect` 已接线（主页 `reselectToken` 回顶、书架重置搜索 token）；搜索提交仍强制 `selectTab(1)` 再开书架遮罩（`NavGraph.kt:2100-2106`）——在收藏/统计 Tab 回车会先跳页，属于「多余一次整页切换」，仍未改。
- **横屏回归（新）**：见 B10。`useSideNavigation` 的 `start=72dp` / `bottomBar=false` 契约与「只有底部 Dock」的现实不符。
- `ShufangDockTab` labels 走资源（`dock_tab_home/bookshelf/favorites/statistics`），`dock_search_placeholder`「搜索书架」比上一轮更准确，但只搜书架，不搜收藏/全文/设置。

### 2.2 主页（`HomeScreen.kt`）
- ✅ Hero 卡章节副标题从写死的「继续上次位置」改为 `stringResource(home_read_percent, …)`（`:314`）；两个 `TextButton` 换 `MochiButton(Text)`（`:405-430`）；`AmbientGlow` 调用已删（只剩死文件）；`SectionHeader` 去楷体（`:604-613` 固定 `FontFamily.SansSerif`）；空书库 `ImportHint`（PR53 待合入）去掉整卡 `clickable`、按钮换 `MochiButton Filled`（`pr53 HomeScreen.kt` diff）；`WeeklyCheckIn`（PR53）改为 `MochiButton Filled/Tonal` 34dp。
- ❌ 目标卡 `ReadingGoalGaugeCard` 仍是手绘半圆仪表（未接 `MochiGauge`）且底部大按钮仍是全宽黑胶囊；`ReadingGoalSheet`（新 Mochi 面板）整张中文写死（§1 B5）；底部留白 96dp（B9）。

### 2.3 书架（`BookshelfScreen.kt` 3,706 行）
- ✅ 默认 2 列无字大书封 + 文件夹白卡 + `+` 44dp + 面包屑 chevron；列表文件夹行补了尾部 `N 本` + chevron（`BookshelfScreen.kt:3457-3477`）；`BookshelfFolderSheets` 未动。
- ❌ 编辑态/拖拽/3 列/列表仍回旧网格；第二行仍是假搜索框 + 筛选胶囊；列表/搜索仍是 112dp / 64dp 卡片；`BookContextMenuOverlay`（614 行）/`FolderContextMenuOverlay` 未换；文件夹分隔线缩进差 6dp；编辑态「完成/删除/标签/隐藏/更多」仍是 `LiquidGlassButton/IconButton`（M3 `TextButton`/`IconButton` + `shufangPress`）——虽是 46dp，但观感是 Material 按钮。

### 2.4 收藏 Tab（`shufang/feature/webbookmark`）
- ✅ 参考图 3 对齐度最好的一屏（2 列 16:10、14dp 连续圆角、无边框无阴影、favicon+域名、心形喜欢、胶囊分段、搜索胶囊、`MochiToastHost`）。
- ❌ 喜欢不落库（内存 `Set<Long>`）；点卡直接 `browser.open(url)` 进 `ShufangBrowserHost` 属正常；`AddStateCard` 出错仍直接吐内部异常串（task 归 B/C）；`SearchActionRow`/「粘贴链接」和搜索框动作仍叠在一起。

### 2.5 统计（`StatisticsScreen.kt`）
- ✅ Mochi 图表/分段/环图/`TextSecondary` 全部资源化（上一轮 48 处硬编码清零）；翻页 44dp；「阅读最多的书」加 0.5dp 细线；`ReadingDaySheet` 仍走旧 `InsightsDesign`（卡片阴影已去）。
- ❌ 页头没走 `MainTabHeader`；`ReadingDaySheet` 仍 `AppBottomSheet`（→`MochiSheet`）但内部仍是 `AppSheetHeader` + 旧设计；StatCard 20dp `RoundedCornerShape`；`批注与书签` 四计数无单位/色块；2×2 MetricTile 仍 12dp。

### 2.6 设置（`SettingsScreen.kt` / `SettingsDetailScreens.kt` / `DetailActivity`）
- ✅ 主列表仍是 iOS inset grouped 白卡 + 0.5dp 线；开关/下拉/弹窗/Sheet 已全走 Mochi（间接）；`ShufangTheme` 的 `LocalIndication` 无涟漪 + `lumiRowClickable` 行按压染色（设置行有反馈）；二级页硬编码（PR53）已资源化。
- ❌ `SettingsDetailScreens.kt` 3,131 行仍 3.9% 改动；设置主列表「赞助」Pink /「反馈」Red 语义色仍不对；头像 64dp 圆框 1dp；设置首页仍 11 个彩色 tile 混排；`icon_style` 失联（B13）。

### 2.7 阅读器（`ReaderScreen.kt` 14,154 行 + `ThemeSettingsSheet` 5,219 行 + …）
- ✅ main：顶栏重做（左 44dp 圆返回 + 居中标题 + 右 44dp 书签圆钮 + 92% 实底，`ReaderScreen.kt:7590-7722`）；底 HUD 重做（3dp 进度条 + 章节/进度 + 44dp `…` 圆钮 + `…` 菜单收拢全部旧入口，`:7980-8220`）；`frostedOverlay` 实底真生效；`TtsPlayerPanel` 去掉暖棕；PR53：目录/笔记/搜索抽屉 → `MochiSheet`+`MochiSheetHeader`+`MochiSegmentedControl`，听书卡片 Apple Music 风，Toast→MochiToast。
- ❌ 其余仍是上游：Aa 面板 80% 上游（字体/行距/边距/主题卡/背景图/翻页/遮罩/亮度/写作模式几百行旧控件，`LiquidGlass*` 壳，in-window 自绘 sheet）；选字菜单与 `SelectionMenuSettingsEditor` 旧；`HighlightRulesSheet`（1,534 行，1.2%）、`LocalDictionarySheet`、`ReaderControlGrid`、`ReplacementRulesSheet`、`NetworkSearchSheet`、`EpubImagePreview`、`RasterReaderScreen`（5,164 行，4.1%，PDF/漫画主路径）旧样；`ReaderScreen` 仍 15 处 `LiquidGlassSurface`。

### 2.8 引导（`WelcomeScreen` / `WelcomeFeatureStories`）
- ✅ 4 屏故事 100% 纯 Compose、弹簧进出、无赞助尾页、无假 glass 开关、资源化。
- ❌ 语言/墨水屏页的 `Switch` 仍是 M3（`WelcomeScreen.kt:508`），引言页仍是上游；`WelcomeActionButton` 仍 M3 `Button`（`WelcomeScreen.kt:344-395` 的 `Button(...)`），不是 `MochiButton`。

---

## 3. 专题：UI 层自研 / 重构占比实测（B6）

### 3.1 方法与结果（`origin/main@7045455`）

对上游 `Lumi_Books@b9f734a` 做 `com.huangder.lumibooks → app.shufang.reader` 归一，与 `app/src/main/java/app/shufang/reader` 逐文件 `difflib` 行级比较：

| 桶 | 文件数 | 行数 | 占总量 | 上一轮（`ef5a2de`）参考 |
|---|---:|---:|---:|---:|
| 原封未动（仅包名） | 281 | 39,128 | 21.5% | 24.1% |
| 改名/品牌字（<3%） | 80 | 57,647 | 31.7% | 43.2% |
| 轻度（3–15%） | 81 | 44,654 | 24.5% | 18.5% |
| 中度（15–40%） | 26 | 20,260 | 11.1% | 10.1% |
| 大幅重写（≥40%） | 13 | 4,061 | 2.2% | 2.8% |
| 全新 `ui/` 文件 | 10 | 2,317 | 1.3% | 1.3% |
| 全新 `shufang/`（36 文件） | — | 13,894 | 7.6% | 13,543 行 |
| **总计** | **527** | **181,961** | 100% | 182,003 |

- **诚实口径**：`shufang/` 13,894 + 新 `ui/` 2,317 + 重写 4,061 = **20,272 行 = 11.1%**（上一轮 **11.2%**）。
- **宽松口径**（+全部中度 26 文件）：**40,532 行 = 22.3%**（上一轮 20.5%）。
- **PR #53 待合入**：**11.2%** / 宽松 **22.6%**（362 行净变化全在旧文件里改，占比不动）。
- 对比「80% 以上是我们自己的东西」：**差 7 倍以上**；PR #22 之后依然靠 `shufang/` 的 1.4 万行撑住全部家底。

### 3.2 按核心文件的真实改动率（新侧改动行 / 文件行数，vs 上游）

| 文件 | 行数 | 改动率（main / PR53） |
|---|---:|---:|
| `ui/reader/ReaderScreen.kt` | 14,154 | 9.2% / 11.1% |
| `ui/reader/ThemeSettingsSheet.kt` | 5,219 | 16.4% / 19.4% |
| `ui/reader/TtsPlayerPanel.kt` | 582 | 7.3% / ~23% |
| `ui/reader/RasterReaderScreen.kt` | 5,164 | 4.1% / 4.1% |
| `ui/bookshelf/BookshelfScreen.kt` | 3,706 | 20.0% |
| `ui/bookshelf/BookshelfSearchOverlay.kt` | 1,256 | 22.8% |
| `ui/settings/SettingsDetailScreens.kt` | 3,131 | 32.4% |
| `ui/welcome/WelcomeScreen.kt` | 784 | 28.0% |
| `ui/home/HomeScreen.kt` | 699 | 74.4% |
| `ui/statistics/StatisticsScreen.kt` | 717 | 263.7%（重写） |
| `ui/welcome/WelcomeFeatureStories.kt` | 1,178 | 462%（重写） |

---

## 4. 信息架构：用户点名的 8 个高频入口实测（1–2 击？）

> 计数自 **主页** 起（竖屏默认配置；「击」= 一次点击/Tab 切换）。

| 功能 | 实际路径 | 击数 | 判定 |
|---|---|---:|---|
| **导入** | 主页 Dock「书架」→ 顶部 `+`（44dp）→ 导入 Sheet | **2** | ✅ 达标（PR #22 新增 `+`；空库时主页 `ImportHint` 1 击） |
| **分组 / 标签** | 书架 → 第二行筛选胶囊 →「浏览分类」面板（`BookshelfScreen.kt:680-711,2715`） | **3** | 🟡 可达但藏；**独立 `BookshelfCategoriesActivity` 在 OSS 全仓无启动点**，`EditionTagManagementSettingsEntry/Button` 在 `oss/.../EditionUi.kt:12,34` 为 `Unit` → 「标签管理」实际不可达 |
| **OPDS / 远程库** | 设置页（主页头像）→ 向下滚到「服务与同步」→ OPDS 远程书库 / WebDAV 远程书库 | **2**（需滚动） | 🟡 达标但不在设置首屏；设置搜索可搜「opds」直达 |
| **笔记导出** | 书架 → `…` → 书籍详情/书签与笔记 → `BookNotesScreen` → 导出按钮；或统计 → 批注与书签 → 查看全部批注（导出按钮在 OSS 为 `Unit`） | **4–5** | ❌ 藏太深；批注流导出在 OSS 被 edition 桩屏蔽；`BookNotesScreen` 也仍是旧卡片流 |
| **划词查词** | 开书 → 长按选字 → 选区菜单「词典」→ `LocalDictionarySheet` | **3（含长按）** | 🟡 语境合理（选区菜单即 iOS 习惯），但选区菜单本身是上游样式，本地词典设置入口在 设置 → 第三方服务/本地词典（3 击） |
| **双日志中心** | 设置 → 双日志诊断中心（主列表第 2 组第 3 行）；关于页也有重复入口 | **2** | ✅ 达标（main 1 行入口，PR23 后仍保留；搜索别名仍缺） |
| **外观（显示与外观）** | 设置 → 显示与外观（主列表第 1 组第 2 行） | **2** | ✅ 达标（主题/字体/字号/深色，两档主题 + Mochi 分段） |
| **备份（备份与恢复）** | 设置 → 备份与恢复（主列表第 1 组第 6 行） | **2** | ✅ 达标（WebDAV 另在 2 击之内的「服务与同步」段） |

其它 IA 问题（上一轮遗留，仍未改）：
- 「收藏」Tab 名指网页收藏，与书架 `filter_favorites`（收藏的书）同名歧义；`dock_tab_favorites = 收藏`。
- 统计页头未统一 `MainTabHeader`（4 Tab 标题基准不齐）。
- 书籍详情的入口仍只能长按/`…`→「书籍详情」，`BookDetailsActivity` 仍是旧页。
- `icon_style`（应用图标风格）路由存在（`DetailActivity.kt:169`）但**全 App 无入口、设置搜索未收录** → 失联功能。
- 书架排序仍在 `…` 菜单的子菜单里（两层）；编辑/多选与长按单本菜单并存。
- Dock 搜索提交强制跳书架 Tab（`NavGraph.kt:2100-2106`）。

---

## 5. 动效与触觉（对照 SwiftUI / Apple Fluid）

**做到的**：`MochiDialog`（弹簧缩放 + 预见式返回）、`MochiSheet`（多档 detent、跟手、grabber、弹簧吸附）、`MochiSwitch`（弹簧拇指 + 触觉）、`MochiSlider`（`PillSlider` 委托，拖动预览/单次提交契约保留）、`MochiTabBar` 全套、`MochiSegmentedControl`（LogCenter/收藏/统计/显示页）、`MochiToastHost`（PR53 全量替换可交互 Toast）、`ShufangTheme` 去 Ripple、`shufangPress`（0.965 缩放）与 `mochiPressIndication`、`lumiRowClickable`（按压 7% 黑 40/260ms）、Welcome 4 屏弹簧错峰、书封按下 0.95 + 长按 1.12 接管菜单。

**仍差**：
1. **去 Ripple 去过头**：全 App 209 处 `.clickable/combinedClickable`，只有 46 处配了 `shufangPress`/`mochiPressIndication`/`lumiRowClickable`，其余（`HomeScreen`、`StatisticsScreen` 图表卡、`WebBookmarksScreen` 的 `AddStateCard`、`BookshelfScreen` 列表/搜索行、`BookshelfFolderSheets`、`BookDetails`、`BookNotes`、`SettingsDetailScreens` 大量行…）现在按下**零视觉反馈**——比之前的 M3 Ripple 更不像 iOS。应给全局 `LocalIndication` 换成「press 态淡填充/0.97 缩放」的 Indication 或逐处接 `shufangPress`。
2. `ThemeSettingsSheet` 的进出场仍是自绘 `adaptiveSheetFrame` + `materialBottomSheetMotion`，不是 `MochiSheet` 的弹簧/分档/拖拽。
3. 触觉覆盖：新增触觉集中在 `MochiSwitch`/`MochiButton`/书封长按/收藏心形（用的是 `TextHandleMove` 而非 Toggle 语义，建议 `LongPress`/`ContextClick` 或 `MochiHaptics`）；`MochiSegmentedControl` 切段/统计周期切换/筛选胶囊/Tab 搜索提交等无显式 Haptic。
4. `MainTabSelection` 切 Tab 仍 `scrollToPage` + 透明度（且 `selectTab` 另有动画）；`WeeklyCheckIn`（PR53）把只读圆点改成可点按钮（`onClick={}`），语义倒退。
5. `WelcomeScreen.kt:741`、`FeedbackActivity.kt:182` 等旧阴影残留（§1 B13）。

---

## 6. 「还差哪几刀能直上 9.0+」（按收益/工程量排序，直接可当下一轮工单）

> 现实预估：把下面 1–6 刀全做完，分数约到 **7.5–8.2**；要真到 **9.0+**，还必须把 7（二级页全量 + 旧组件删除）一起做掉。

1. **P0 · 阅读器整套换装（最大权重，`ui/reader` 89k 行）**
   - `ThemeSettingsSheet`（5,219 行）**整页重写**：外壳真接 `MochiSheet`（`Medium/Large` 双档 + grabber + 预见式返回 + 跟手），正文只留首屏（字号 / 亮度 / 背景 / 主题 / 翻页）用 `MochiSlider`/`MochiSegmentedControl`/`MochiSwitch`/`MochiButton`，其余收进 `MochiSheet` 二级（「更多排版」）；删除 inside-window `materialBottomSheetMotion`/`LiquidGlass*` 壳。
   - `ReaderScreen` 的选字菜单、`LocalDictionarySheet`、`HighlightRulesSheet`（1,534 行）、`ReplacementRulesSheet`、`NetworkSearchSheet`、`ReaderSelectionNoteSheet`、`ReaderControlGrid` 全部改 `MochiSheet`/`MochiContextMenu`/`MochiButton` + 92%/94% 实底 + 44dp 热区；`RasterReaderScreen`（PDF/漫画）同步换壳。
   - 阅读器顶栏/底栏与正文的 safe-area 避让、返回手势、`page turn` 反馈重审。
2. **P0 · 书架全量重写（`BookshelfScreen.kt` 3,706 行）**
   - `WordlessBookshelfGrid` 成为唯一网格/编辑态实现（编辑态用同一 `HardcoverBookCover` + 选择角标，不再跳回 `BookGridItem` 3:4/6dp）；删除 `BookGridItem`/`FolderGridItem`/`AnimatedBookGridItem`。
   - 列表与搜索：一个大白底（或 `#F2F2F7` 画布上一张白卡）+ 64–76dp 行 + 0.5dp 左缩进细线（文字列起），删除 20dp/112dp 卡片流；文件夹/书籍同一列表。
   - 第二行改「`MochiSearchBar`（只读触发）+ `MochiSegmentedControl`（全部/在读/读完/收藏）」；删除 `BookshelfCapsuleHeader` 手写按钮、`BookshelfFolderSheets`（686 行）、`BookContextMenuOverlay`/`FolderContextMenuOverlay` 重写为 `MochiContextMenu`；修文件夹分隔线 6dp 错位。
3. **P0 · B4 一刀清（`MainActivity` + About）**
   - 删 `performStartupUpdateCheck()`、`AppUpdateDialog`、关于页「检查更新」胶囊与 `UpdateChannelSection`（或只保留 64dp 版本行 + 长按进通道）；保留政策更新弹窗（如果有合规需要）。
4. **P0 · M3 清零 + 旧玻璃组件退场**
   - 清掉 B2 列出的全部裸 M3：`WelcomeScreen` Switch / `WelcomeActionButton` Button、`ListeningResumePrompt` AlertDialog+TextButton、`ImportBooksSheet` ModalBottomSheet（1,149 行整页顺便重写）、`ReaderScreen` 2 处 TextButton / Checkbox、`EpubNavigationOverlay` 7 处 TextButton、`ArchivedBooksScreen`、`ShufangTimePicker`、`AppDialogAction`、`BookMetadataRepairSheet` Checkbox、所有 `CircularProgressIndicator` → `MochiActivityIndicator`。
   - `LiquidGlassButton`/`LiquidGlassIconButton`（115 处调用）→ `MochiButton`/`MochiBarIconButton`；`LiquidGlassSurface`（76 处调用）→ `MochiSurface`/纯卡片；删 `FloatingTabBar.kt`(1,444 行)、`HomeBottomBar.kt`、`AmbientGlow.kt`、`haze`、`LiquidGlass*` 死代码与 `liquid_glass`/`lumi_chan` 分支。
   - 给剩余 `.clickable` 接按压反馈（或改全局 `LocalIndication` 为 press 指示）。
5. **P0 · 修 B10 横屏回归 + B9 Dock 折射**
   - `NavGraph.kt:667-700`：要么删 `useSideNavigation` 的 `sideNavigationReserve`/`bottomBar=false` 旧契约（横屏也用底部 Dock 的底部安全区），要么真正用 mochi 的 `MochiNavigationRail` 渲染侧栏；横屏入场回垂直或按方向处理。
   - 主页/统计/收藏底部留白从 96/140/130 改为「Dock 高 + 安全区」并让列表/卡片可滚动穿过 Dock 之下（书架已是 24dp 范例），玻璃真的采样到内容。
6. **P1 · 文案 / 对比度 / 一处不落**
   - 资源化 `ReadingGoalSheet` 17 处、`BookCoverHardcover` 8 处、`ShufangBrowserHost` 5 处、`LogCenter.kt` 6 处、`NavGraph` 3 处、`ReaderScreen` 2 处、`BookshelfSearchOverlay` 1 处、`WebClipper`/`SsrfGuard` 用户可见错误串；8 套 locale 同步。
   - `TextTertiary` 改 ≤`#7C7C82`；`MainTabTitle` 与 `ShufangHomeCards` CJK 字距归零；剩余 33 处 `shadow(`、1dp 描边、36dp 热区全扫；`ReadingGoalSheet` 换 `MochiRoundedRectangle`。
   - 修 `icon_style` 失联（接回显示与外观或删路由/枚举/alias）；`BookshelfCategoriesActivity` 接入口或删；`WeeklyCheckIn` 恢复只读语义（不挂 `MochiButton` 假点击）。
7. **P1 · 二级页与全仓重写（把 B6 从 11% 拉上 80%）**
   - 按文件行数优先：`SettingsDetailScreens.kt`(3,131 行)、`ImportBooksSheet.kt`(1,149 行)、`ReaderScreen.kt`(14,154 行)、`RasterReaderScreen.kt`(5,164 行)、`ThemeSettingsSheet.kt`(5,219 行)、`EpubWebViewReader.kt`(4,717 行)、`BookDetailsActivity`/`BookNotesScreen`/`AnnotationFeedScreen`/`BookReviewActivity`/`SelectionMenuSettingsEditor`/`LocalDictionarySheet`/`HighlightRulesSheet`/`RemoteLibrary*`/`Excerpt*`/`BookShare*`/`ListeningMiniPlayer` 等。
   - 建立「每合并一个 PR 更新自研占比表」；**门禁：`ui/`+`shufang/` 自研/重写行数 ≥ 80%**。
8. **P1 · 信息架构收口**
   - 「收藏」→「网页剪藏」（8 语同步）；喜欢状态落 Room（加列/迁移）；统计页头换 `MainTabHeader`；笔记导出入口前置到书详情/长按菜单；书架 `…` 排序出二级；Dock 搜索提交不跳 Tab（或搜索页统一）；搜索范围说明正确。
9. **P2 · 细节**
   - 设置主列表「赞助/反馈」tile 色改中性/系统灰；头像圆框 0.5dp；关于页版本号改 13pt 次灰；`AppType.Body` 16→17sp、Caption 12→13sp；统计 2×2 指标卡留白/字号；`MetricTile` 图标语义化。

---

## 7. 给主代理的结论摘要

- **最终分数 5.2 / 10（main `7045455`）**；把 **PR #53 待合入** 算进去 **5.6 / 10**；**上一轮 4.0** → 有实打实的进步（+1.2～1.6），但**距 9.0 门禁仍差 3.4～3.8 分**。
- **判定：BLOCK**。`v0.3.0-m2` 不得按当前 `main` 发布；PR #53 合入也**不足以**关门（它只清掉 Toast、三个阅读器抽屉、听书卡与 34 条文案——不触碰 B3/B4/B6/B10/B11 核心缺口，且当前 CI 未绿）。
- B1–B13 全表见 §1，可直接同步到 Issue #27；**仅 B7 一项已彻底勾掉**，B3/B4/B6 三项完全未动，其余为部分。
- 若需「直上 9.0+」的最小充分集：§6 的 1–7 条（阅读器整套、书架全量、B4、M3/旧玻璃清零、横屏与 Dock、文案/对比度/热区、二级页重写把自研占比拉到 ≥80%）——这实际上是 **M2.1–M3 的体量**，不是一轮 hotfix。

---

### 附录 · 复现命令与口径

- main 快照：`git -C /workspace/scratch/shufang-ui-tails-final archive 7045455 app/src docs gradle | tar -x -C /workspace/scratch/shufang-reaudit-a/main`
- PR #53 快照：同仓 `git archive HEAD app/src`（head `2ee88f3`，与 live worktree 比对 0 差异）+ `git diff 7045455 > pr53_live.patch`
- 上游基线：`/workspace/scratch/lumi-upstream-tree/Lumi_Books-b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`
- 自研占比：`python3 /workspace/scratch/shufang-reaudit-a/wip_ratio.py <root>`（包名归一后 `difflib.SequenceMatcher`，按新增/删除行计，阈值 <3% / 3–15% / 15–40% / ≥40%）
- 对比度按 WCAG 2.x：`#636366` on `#FFFFFF` = 5.99:1、on `#F2F2F7` = 5.37:1；`#8E8E93` on `#F2F2F7` = **2.92:1**、on `#FFFFFF` = 3.26:1。
- 计数口径：`Toast.makeText` 按 `--include=*.kt` 行前缀（main 129 / PR #53 2）；Mochi 调用点 `grep -rhoE '\bMochiX\('`（main → PR53：`MochiSheet` 4→7、`MochiDialog` 2→2、`MochiSwitch` 8→8、`MochiSegmentedControl` 9→9、`MochiButton` 34→37、`MochiIconButton` 4→5、`MochiToastHost` 2→3、`MochiSlider` 1→1）。
- 所有行号基于 `7045455`（除标注 PR #53 处为 `2ee88f3`）；审计全程只读，未触碰 `shufang-ui-tails-final` 工作树与任何远端。
