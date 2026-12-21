# 随身书房 · M2 发版前独立审稿 A（Apple HIG 全屏挑刺）

> 角色：发版前独立 UI 审稿官 A（只读审计，未改任何代码、未提 PR、未发版）
> 审计对象：`ook826092-cloud/shufang-reader` 最新 `origin/main`，精确提交 **`ef5a2de74fba981a5ab915a1967981dcf97f126d`**（`ef5a2de`，`chore(deps): upgrade Kotlin to 2.4.21 and align dependencies (#20)`），只读克隆于 `/workspace/scratch/shufang-audit-a`。
> 审计时间：2026-12-21（Asia/Shanghai）
> 对照基线：
> - 上游基线 tarball `huangder/Lumi_Books@b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`（按 `UPSTREAM.md` 记录拉取，仅做包名归一对比，用于「还有多少是上游」的量化）；
> - 本地规范：`design-skills/stringers/design-md/apple/DESIGN.md`（iOS 26 Liquid Glass）、`design-skills/apple-hig-ykswang/skills/apple-hig/SKILL.md`、`design-skills/apple-fluid-design/references/{motion-principles,animation-and-springs,human-interface-guidelines}.md`；
> - `mochi-compose 0.6.6` 完整源码（`/workspace/scratch/m1ui_build/mochi_src`）用于核对「是否真正接上 mochi」与「哪些能力被漏掉」。

---

## 0. 最终判决：**BLOCK（不可发 M2）**

一句话理由：**换皮只做到了「底色 + 几个新组件」这一层；主路径里书架（有文件夹时）、设置（开关/下拉/弹窗）、阅读器（98% 上游）、欢迎尾页仍是老安卓/上游；全 App 的 Ripple、Material Switch、Material AlertDialog、Material ModalBottomSheet、系统 Toast 都还在；硬编码简体中文 100+ 处；「检查更新 / 已是最新版本」提示仍在启动和关于页里；按代码行数实测只有约 11% 是真正新写或大幅重写的东西，离「80% 以上是我们自己的东西」差一个数量级。** 以「别人一看就觉得：这是 iPhone / Swift 应用吧」这把尺子量，当前版本是「冷灰白配色的 Android 应用」，不是 iPhone 原生应用。

### 必改清单（按优先级，全部可定位到代码）

| # | 必改项 | 核心证据 |
|---|---|---|
| B1 | **书架默认人像视图只在「没有任何文件夹」时才用新无字大书封**；有文件夹、编辑态、3 列、列表全部回落到上游 `BookGridItem`（3:4 灰底封面 + 书名作者在下 + 6dp 圆角），「默认 2 列无字大书封」名存实亡 | `ui/bookshelf/BookshelfScreen.kt:1973`（`folders.isEmpty()` 条件）、`:2010`、`:3165`、`:3514` |
| B2 | **设置页开关 / 下拉 / 弹窗 / 底部 Sheet 全部退回 Material 3 老安卓**：`LiquidGlassSwitch` 在 `lumi` 主题下直接画 M3 `Switch`；`LiquidGlassAlertDialog` 退回 M3 `AlertDialog`；`AppBottomSheet` 退回 M3 `ModalBottomSheet`；`AppDropdownMenu` 退回 M3 `DropdownMenu`。全仓 66 处 `LiquidGlassDialog/AlertDialog`、129 处系统 `Toast.makeText` | `ui/components/LiquidGlassSwitch.kt:103-116`、`ui/components/LiquidGlassDialog.kt:511-531`、`ui/components/AppBottomSheet.kt:42-55`、`ui/components/AppDropdownMenu.kt:33-46` |
| B3 | **阅读器主屏与阅读设置 97–99% 仍是上游代码**（仅把几处浮层底色换成 92%/94% 白/黑、加了 `frostedOverlay=true`）：`ReaderScreen.kt` 14,370 行只有 +148/-192；`ThemeSettingsSheet.kt` 5,219 行只有 15.5% 改动；`TtsPlayerPanel.kt` 几乎 0 改动 | `ui/reader/ReaderScreen.kt`（对照上游 diff）、`ui/reader/ThemeSettingsSheet.kt`、`ui/reader/TtsPlayerPanel.kt` |
| B4 | **「升级提示」残留**：关于页仍有「检查更新」胶囊按钮，点一下弹系统 Toast「目前已是最新版本」；仍有「更新通道」分段；`MainActivity` 每次启动仍在 `performStartupUpdateCheck()` 联网拉 `docs/app-config.json` 并可能弹 `AppUpdateDialog` | `ui/settings/SettingsDetailScreens.kt:2225-2233`、`:2277`、`:2759`；`res/values/strings.xml:260`；`MainActivity.kt:878`、`:1294` |
| B5 | **M2 新页面大量硬编码简体中文，不随语言切换**（App 支持 7 个 locale：简中/繁中 4 地/英/日/韩）：统计 48 处、收藏 24 处、日志中心 11 处、主页卡片 10 处、Dock 10 处、主页 8 处；用户本人就会切英文/繁体界面，必现 | `ui/statistics/StatisticsScreen.kt`、`shufang/feature/webbookmark/WebBookmarksScreen.kt:120-282`、`shufang/feature/diagnostics/LogCenterScreen.kt:43-47,59-61`、`shufang/ui/components/ShufangHomeCards.kt:210-300,370-380`、`shufang/ui/components/ShufangBottomDock.kt:55-58,125,180`、`ui/home/HomeScreen.kt:316,393,417` |
| B6 | **自研/重构占比实测约 11%（宽松口径 20%）**，远低于「80% 以上是我们自己的东西」铁律；阅读器/设置/书架/导入/隐私/书详情等仍是上游 | 见「专题二 · 自研占比实测估算」 |
| B7 | **新手引导最后一屏仍是上游「喜欢 随身书房？」致谢/赞助页**（不是 4 屏纯 Compose 故事的一部分），按钮在 `lumi` 主题下又手动 `LocalAppTheme provides "liquid_glass"` 强行开假玻璃；`WelcomeActivity` 还在往 WelcomeScreen 传已废弃的 `liquid_glass` 主题选项 | `ui/welcome/WelcomeScreen.kt:326-336`、`:362-366`、`:697-800`、`:860-880`；`ui/welcome/WelcomeActivity.kt:197-199`；`res/values/strings.xml:719-721` |
| B8 | **关键小字对比度不达 WCAG AA**：书架封面下 11sp 进度微字 `#8E8E93` on `#FFFFFF`=3.26:1 / on `#F2F2F7`=2.92:1；`#C7C7CC` 的 `…`（1.51–1.68:1）远低于 3:1 非文本控件线；「之前读过」副标题同样 3.26:1 | `shufang/ui/components/BookCoverHardcover.kt:79-80`、`:501`、`:520`；`shufang/ui/components/ShufangHomeCards.kt:572` |
| B9 | **冷灰白底上浮着一条采样纯灰的 Dock**：主页/书架/统计/收藏的滚动内容底部都留了 ≥96–140dp 空白（内容不会从 Dock 下方滑过），Liquid Glass 没有东西可折射，静止时和「一条实心浅灰胶囊」毫无区别；同时 88–92% 防透字分支 `frostedActive` 因为 `LocalAppTheme=="liquid_glass"` 永远为 false 而成死代码 | `ui/home/HomeScreen.kt:180-187,434`；`ui/bookshelf/BookshelfScreen.kt:288,1048-1050`；`ui/statistics/StatisticsScreen.kt:157-161`；`shufang/feature/webbookmark/WebBookmarksScreen.kt:108`；`ui/components/LiquidGlassSurface.kt:506`；`ui/theme/LiquidGlassCapability.kt:36-37` |
| B10 | **横屏 / 平板侧栏仍走上游旧 `FloatingTabBar` + 旧 `FloatingImportButton`**，不是新 `MochiTabBar`（只有竖屏底部 Dock 换新了） | `ui/navigation/NavGraph.kt:2043-2070`、`:2055` |
| B11 | **过度卡片化列表**：书架搜索/列表、文件夹、日志中心、笔记、批注流等每个列表项套独立圆角白卡 + 边框 + 8–12dp 灰缝，不是 Apple「单分组白卡 + 左缩进 0.5dp 细线」；`GroupedRowDivider` 起始缩进 16dp 与带图标行的文字列（60dp）错位 44dp | 见「八、过度卡片化列表排查」；`ui/components/GroupedList.kt:74-82`、`ui/bookshelf/BookshelfSearchOverlay.kt:664-700`、`shufang/feature/diagnostics/LogListSection.kt:179-215,290-330` |
| B12 | **与用户 3 张 iOS 参考图逐项差距**（圆返回/关闭钮、胶囊分段、淡灰搜索栏、纯白无框行 + 内缩细线、右侧淡色胶囊、2 列收藏卡片）未对齐 | 见「九、对照 3 张 iOS 参考图」 |
| B13 | **1dp 级 / 文案级 / 转场级挑刺**：热区 <44dp（统计翻页 38dp、书架编辑/更多 36dp、阅读器顶栏 36dp、关于页检查更新约 30dp）、CJK 字距为负/正、文案占位与歧义、行高 112dp 过胖、1dp 描边与 0.5dp 混用、10dp 图标阴影、居中标题基准不一致等 | 见「十、鸡蛋里挑骨头清单」 |

---

## 一、分屏逐项审计（三级问题 + 代码证据）

### 1. 主页（Home）

**通过的部分（如实记录）**
- 背景：`ShufangBackgroundHost` 走 `AppColors.WindowBg`＝浅色 `#F2F2F7` / OLED `#000000`（`ui/theme/ShufangBackground.kt:40`、`ui/theme/AppTokens.kt:113-125`）；`ShufangTheme` 三态 Token 正确（`shufang/design/ShufangTheme.kt:43-70,213-250`）。
- 吸色 Hero 卡：`ContinueReadingHeroCard` 使用 `resolveHeroCardColors` 把书封主色夹到冷色域（色相 185°–320°、饱和度 ≤0.55、文字对比度 ≥4.5:1），暖色/米黄直接回落深靛 `#1B2638`（`shufang/ui/components/ShufangHomeCards.kt:84-127,201-300`）——合规。
- 「之前读过」小卡 `RecentlyReadCompactCard` 用 `MochiSurface` + 0.5dp 细线、无脏阴影、不重复 Hero 书（`HomeReadingOverview.kt:23` 已 `drop(1)`）。
- `ReadingGoalSheet` 已换成 `MochiSheet` + `MochiProgressRing` + `MochiChip`（`ui/home/ReadingGoalSheet.kt:62-96`）。
- 无 `#E85D5D` 砖红、无粉黄渐变（全仓 grep 已确认，仅阅读器 sepia/green 阅读主题与高亮色例外）。
- 使用 `MainTabHeader`/`MainTabTitle` 与书架大标题同高（`ui/components/MainTabHeader.kt:16-62`）。

**阻断级**
- （无集中阻断项；主页主要问题已归入 B5/B8/B9 与下面强烈建议）

**强烈建议**
1. **Hero 卡副标题写死占位文案「继续上次位置」**，从来没显示真实章节名：`ui/home/HomeScreen.kt:316` `chapterTitle = "继续上次位置"`（`Book` 明明有章节/进度，统计页都拿得到），首页第一眼就是假数据。
2. **「设置每日目标」「统计 ›」是 Material `TextButton`**，带 M3 字体度量、48dp 行高与 Ripple：`ui/home/HomeScreen.kt:407-421`。应改为 `MochiButton(Text)` 或行内 iOS 风格链接（ink + chevron.right）。
3. **周打卡 `WeeklyCheckIn` 是上游手绘 Canvas 圆点**（`:611-676`），今日/达标/未达标用实心/空心圆，未对齐 Apple 风格，也没用 mochi 组件；且无 TalkBack 语义。
4. **空书库 `ImportHint` 是 `.clickable` 默认 Ripple 卡片**（`:535-585`，`:544`），按钮是 `Box+Text` 手搓胶囊（`:573-584`），非 `MochiButton`。
5. **`AmbientGlow` 仍留在页面上**：`HomeScreen.kt:251-256` 用 `if (false && LocalIsDarkTheme.current)` 屏蔽，死代码 + 未使用的 `avatarBackdrop`/`layerBackdrop` 分支（`:168-171,247-250`）；`AmbientGlow.kt` 整个文件仍在。违反「彻底拔掉」。
6. **`ReadingGoalGaugeCard` 的手绘半圆仪表**（`ShufangHomeCards.kt:480-522`）没接 `MochiGauge`；卡片浅色底用硬编码 `GoalCardLight = #FAFAFC`（`BookCoverHardcover.kt:94`）而非纯白或主题卡片色，和下方纯白「之前读过」卡片不是同一层级。
7. **`SectionHeader` 仍可能回落到楷体**（`HomeScreen.kt:592-601`：`resolveAppFontFamily(if (expressive) SansSerif else KaiTi)`），`globalFontMode=default` 时首页「之前读过」标题是霞鹜文楷，而主标题是系统无衬线——同一页两套字族，违反「App UI 用系统无衬线」与 DESIGN.md「No Kaiti」。
8. **右上头像不是菜单而是直接跳设置**（`HomeScreen.kt:511-530` → `SettingsActivity`）；未接任何「头像菜单」或玻璃圆钮（注释写「白底细线圆钮，无玻璃折射」），与「右上角 44pt 玻璃圆钮组」的 iOS 26 图标层不一致，且头像本身在浅灰底上也未居中到安全区。
9. **首页无搜索入口与导入入口**（竖屏），导入要「书架 → 右下… → 导入图书」或滚到书架最底部（见 IA 章）。

**细微抛光**
- `SectionHeader` 注释残留「继续阅读卡片 / 半圆弧进度条 / 星期打卡」的空壳分段（`:590-610`）。
- `AppSpace` 与 `AppType` 混用硬编码 11.5sp/12.5sp/23sp 等（`ShufangHomeCards.kt:214-258`）。
- 通知/「连续阅读 N 天」文本 `HomeScreen.kt:385` 拼字符串，没走 plurals/资源。

---

### 2. 底部悬浮导航 Dock（`ShufangBottomDock` / `MochiTabBar`）

**通过的部分**
- 竖屏：真用了官方 `MochiTabBar`（`ShufangBottomDock.kt:164`），`ShufangTheme` 给 `MochiTheme` 配了 `mochiGlassMaterials(MochiGlass(Regular, adaptive=false))`（`shufang/design/ShufangTheme.kt:358-361`），`NavGraph` 给页面内容盒挂了 `mochiBackdropSource(mochiDockBackdrop)`（`NavGraph.kt:1340,1384`）并把同一个 backdrop 传给 Dock（`:2155` 附近 `backdrop = mochiDockBackdrop`）；4 个 Tab「主页/书架/收藏/统计」+ 右侧独立放大镜（`NavGraph.kt:2069-2090,2091-2130`），选中胶囊 `#D1D1D6`/深色 `#3A3A3C`，是官方玻璃管线，含按压果冻、触觉与无障碍。
- 搜索提交会 `selectTab(1)` 并把 `bookshelfSearchRequest` 送进书架搜索遮罩（`NavGraph.kt:2109-2115`；`BookshelfScreen.kt:329-337` 有 `LaunchedEffect(searchRequestToken)` 消费）——链路通。

**强烈建议 / 细微**
1. **默认参数与真实运行不一致**：`ShufangBottomDock` 默认 `tabs` 只有 3 个（`ShufangBottomDock.kt:125`），注释和默认值都写「主页/书架/收藏」，只有 NavGraph 显式传 4 个；将来别处复用会少「统计」。应把默认值改成 4 Tab 或删掉默认值。
2. **静止时玻璃无内容可折射**（见 B9）：主页 `96dp`、统计/收藏 `140dp` 底部留白 + 每页实底背景，Dock 下方永远是纯 `#F2F2F7`。iOS 26 的做法是内容滚到玻璃底下（DESIGN.md §1「Content runs edge-to-edge underneath the top bar and tab bar」），否则玻璃退化成灰块。
3. **横屏/平板直接换成上游 `FloatingTabBar`**（`NavGraph.kt:2043-2070`）：旧组件 1,444 行（`ui/components/FloatingTabBar.kt`），仍在用 `LiquidGlassTabDragState`、`AppColors` 老逻辑，且左侧多一个 `FloatingImportButton`；与竖屏 Dock 两套交互/视觉。
4. **Dock 颜色注释与代码不一致**：注释写 `#E5E5EA`，代码是 `Color(0xFFD1D1D6)`（`ShufangBottomDock.kt:80-86`）。
5. **Dock 标签与搜索框全硬编码中文**（`ShufangDockTab` 枚举值 + `searchPlaceholder = "搜索书名、作者"`，`NavGraph.kt:2116`）→ 英文/繁体界面下 Dock 仍是「主页/书架/收藏/统计」。

---

### 3. 书架（Bookshelf）

**通过的部分**
- 新组件本身质量高：`HardcoverBookCover`（4dp 克制圆角、1dp 书脊折痕 + 1dp 微高光 + 2–7dp 淡暗过渡、顶部 6% 高光/底部 5% 压暗、1×2px 纸感细条纹瓦片、0.5dp 黑 16% 内描边 + 1dp 白 10% 内高光、双层贴地接触影）`shufang/ui/components/BookCoverHardcover.kt:104-265`；`WordlessBookshelfGrid` 2 列、列距 22dp、行距 12dp、水平 20dp、进度微字 + 44dp 热区 `…`（`:406-492`）。
- 空 `lumi` 文件夹清理已实现：`MainActivity.kt:852-866`（仅删子树里没有任何书籍链接的空文件夹，忽略大小写），逻辑正确。
- `AddBookItem`（网格）与 `AddBookListItem`（列表）已去掉丑虚线框，改为纯白圆角卡 + 0.5dp 细描边 + Apple 蓝书本图标（`BookshelfScreen.kt:3564-3641`）。
- 无旧 CoverFlow/Spine/Tiles 入口（菜单注释 `:2345`），旧布局文件已删除。

**阻断级**
1. **B1：无字大书封只在 `renderedMode == Grid && !isEditing && folders.isEmpty()` 时生效**（`BookshelfScreen.kt:1973`）。只要书库根目录/当前目录里有**任何分类文件夹**（用户自己建的也算，不只是 lumi），外层就走 `else` 分支的旧 `LazyVerticalGrid`＋上游 `BookGridItem`：
   - 封面比例 `aspectRatio(0.75f)` = 3:4（新无字网格是 164:236 ≈ 0.695）（`:3165`）；
   - 封面下堆书名（2 行）+ 作者 + 心形/图钉/云图标 + 2.5dp 进度条 + 状态徽章（`:3215-3315`），完全不是无字；
   - 无书脊折痕/微纸感/贴地影，回落成「灰底 + 标题」方块（`:3187-3210`）；
   - 编辑态、拖拽排序中、3 列紧凑网格、列表模式也都是旧 `BookGridItem`/`BookshelfSearchResultItem`。
2. **覆盖在内容之上的文件夹行/卡片仍是上游样式**：`FolderGridItem`/`FolderListItem`（`:3324-3560`）、`BookContextMenuOverlay`（`ui/bookshelf/BookContextMenuOverlay.kt`，仍是 614 行旧结构）、`BookshelfFolderSheets`（686 行，仅 37% 改动，仍是 `LiquidGlassDialog` + `AppSheetHeader` + `AppRoundedCornerShape` + M3 `RadioButton`，`:106,235,279,363,648`）。
3. **`BookshelfTitle` 面包屑用文本 `" > "` 拼**（`BookshelfScreen.kt:2199`），不是 `chevron.right` 图标；文件夹路径标题字号 20sp 粗体与 32sp 大标题挤在一行，窄屏必须横向滚动。

**强烈建议**
4. **`BookshelfCapsuleHeader` 用了 17 个手写参数、`LiquidGlassIconButton`/`LiquidGlassButton` 全套**（`:2430-2729`）：在 `lumi` 主题下它们退回 M3 `IconButton`/`TextButton`（见 `LiquidGlassIconButton.kt:66-86`、`LiquidGlassButton.kt:60-83`），即「编辑铅笔、删除、标签、隐藏、完成」全部是 Material 按钮 + Ripple。
5. **搜索启动条 `BookshelfSearchLauncher` 是自绘 48dp 胶囊里的假占位文本**（`BookshelfSearchOverlay.kt:124-182`），下方又有一个正式的 `MochiSearchBar`（Dock 展开搜索）——同一功能两套搜索框，且书架里的搜索入口不可输入，点开才弹遮罩。
6. **搜索遮罩 1,256 行、只改了 21%**（`BookshelfSearchOverlay.kt`）：仍 `LiquidGlassSurface` 壳 + `AppRoundedCornerShape(20.dp)` + `AppRoundedCornerShape(6.dp)` 封面，必应轻搜行 `:332-380` 是手绘 `bingeShape` 卡片。
7. **进度微字/省略号对比度不足**（见 B8）。
8. **导入入口藏太深**（详见 IA 章）：竖屏没有独立 `+` 按钮，只有 (a) 菜单里的「导入图书」`BookshelfScreen.kt:2283`，(b) 网格/列表末尾的 `AddBookItem/AddBookListItem`（`:1968,2162`）。
9. `ShufangCoverAspectRatio` 只在无字网格用；编辑态切旧网格时比例 0.75、圆角 6dp，会出现明显的**版式跳变**（`:3165` vs `BookCoverHardcover.kt:112` 的 4dp/164:236）。

**细微抛光**
- `BookshelfTitle` 大标题点击返回根目录的触控热区只有文字本身（`:2186-2194`）。
- 拖拽排序长按 `HOLD_GROW_GRID_SCALE=1.12f` 仍是旧手感（`:3645`）。

---

### 4. 收藏 Tab（Web Bookmarks）& 内置浏览器（MochiBrowserSheet）

**通过的部分**
- 收藏页全部是新代码（`shufang/feature/webbookmark/*`，~1,200 行）：OG 卡片墙、`MochiSearchBar` 轻搜 + 必应跳转（`WebBookmarksScreen.kt:155-220`）、`MochiContextMenu`（重抓/存为离线文章/默认浏览器/删除，`:298-322`）、`MochiSheet` 添加链接（`:341-409`）、`MochiToastHost`、`MochiEmptyState`。
- `WebBookmarkCard` 用 `MochiRoundedRectangle(26/12/4dp)`、0.5dp 细线、无阴影、图片失败显示域名首字母占位（`WebBookmarkCard.kt:50-188`）——Apple 味道最正的一屏。
- 内置浏览器：全 App 唯一宿主 `ShufangBrowserHost` 挂在 `NavGraph` 最上层 `zIndex(20f)`（`NavGraph.kt:2414-2418`）；`MochiMaterialsScope(MochiMaterials())` 强制关玻璃 + `colors.container = colors.canvas` 实底防透字（`ShufangBrowserHost.kt:74-104`）；右下「存为离线文章」`MochiButton Filled`（`:117-133`），剪藏成功/失败走 `MochiToastHost`（`:59-71`）。

**阻断级**
- **B5 硬编码中文 24 处**：`WebBookmarksScreen.kt:120`（"收藏"）、`:122`（"网页收藏 · 必应轻搜 · 离线剪藏"）、`:147`（"添加链接"）、`:156`、`:190-215`、`:238-280`、`:313-335`、`:362-384`、`:397-402` 等。

**强烈建议**
1. **标题排版没走统一的 `MainTabHeader/MainTabTitle`**：收藏页自己写 `windowInsetsPadding(WindowInsets.statusBars)` + `top 18dp` + 32sp/Bold 文本（`WebBookmarksScreen.kt:110-135`），与主页/书架（`MainTabHeader`：statusBar + 12dp + 固定 eyebrow 槽 + 32sp）**标题不齐、滚动行为不一致**；统计页同样问题（`StatisticsScreen.kt:163-186`）。
2. **卡片圆角一处违反自定纪律**：`WebBookmarksScreen.kt:66` `private val CardShape = RoundedCornerShape(20.dp)` 用于搜索行/抓取中/失败/空态卡片（`:176,197,224,272`），而同屏 OG 卡片是 `MochiRoundedRectangle(26.dp)`、文件头注释还写「圆角一律走 MochiRoundedRectangle」（`WebBookmarkCard.kt:10-11`）。应统一 26dp 连续圆角。
3. **图标混族**：收藏页用 `ControlIcon(AppIcons.Plus / Link / MagnifyingGlass / Bookmark / X)`（Fluent），同屏 `MochiButton`/`MochiSearchBar` 自带 Lucide；`AppIcons` 全部来自 Fluent UI（`ui/icons/AppIcons.kt:9-11`），Dock 与卡片是 Lucide（`ShufangBottomDock.kt:42,100`）——同一应用两套图标语言、笔画粗细不一致。
4. **搜索框与「添加链接」双入口重复**：右上角「添加链接」和搜索框粘贴链接都能收藏（`:140-170` vs `:341-409`），而搜索框的主要提示是「或输入关键词搜必应」——两个动作叠在一起，用户不清楚该点哪个。
5. **内置浏览器不是「磨砂表面」**：审计清单要求「表面样式默认磨砂」，但实现为**实色** `MochiMaterials()` + 不透明 canvas（`ShufangBrowserHost.kt:4-5,74-86`）。作为「防透字」取舍本身合理（HIG 也要求 WebView 正文上的浮层要可读），但应在规格里写成明确决定，并至少让顶栏/进度条与页面保持一致（当前顶栏也是 `colors.canvas` 平色）。
6. 收藏页错误文案「上次刷新失败：…」直接暴露内部异常字符串（`WebBookmarksScreen.kt:318`），应给可行动提示或戳一戳重试。

**细微抛光**
- 空态文案「点右上角「添加链接」…」（`:282`）写死中文且无英文/繁体。
- 卡片 `<section>` `…` 无长按提示；`MochiContextMenu` 只能从长按触发，无 `…` 按钮（iOS 常用长按+上下文菜单，可接受）。

---

### 5. 统计 Tab（Statistics）

**通过的部分**
- **主屏已全套换 mochi 图表**：`MochiLineChart`（月/全部，带 area + 选中）、`MochiBarChart`（周/年）、`MochiSectorChart`（阅读/听书构成，内径 0.68）、`MochiProgressRing`（目标达成）、`MochiSegmentedControl`（全部/周/月/年）、`MochiIconButton`、`MochiButton`（`StatisticsScreen.kt:210-250,300-430,470-560`）。`StatisticsCharts.kt` 已从 188 行砍到 108 行且无手绘图表调用（grep 已确认）。
- 背景 `#F2F2F7`/`#000000`（`:147`），卡片纯白 + 0.5dp 细线（`:569-579`）。

**阻断级**
- **B5：统计页硬编码简体中文 48 处**（`:223` "下一周期"、`:239` "正在整理阅读记录…"、`:250` "重试"、`:301-310` "阅读总览"/"日均…天…天"、`:326`、`:335-338` 图表标题、`:345-360`、`:410-445` "阅读与听书构成"、`:458-475` MetricTile 文案、`:486-495` "阅读最多的书"、`:519-556` "批注与书签/高亮/下划线/笔记/书签/常用标签/查看全部批注"）。切英文/繁体界面必现简体。

**强烈建议**
1. **标题与其它 Tab 不齐**：`WindowInsets.statusBars` + `top 18dp` + 自绘 32sp Bold（`:167-186`），不是 `MainTabHeader`；与主页/书架大标题的基准线不同，切 Tab 会看到标题上下跳。
2. **自绘 `StatCard` 用 `RoundedCornerShape(20.dp)` + clip/background 而非 `MochiRoundedRectangle`/`MochiSurface`**（`:102,569-579`）。
3. **四个指标卡图标重复**：「日均阅读」「最佳单日」「最长连续」全是 `AppIcons.ChartBar`（`:462-471`），视觉零区分；应换语义图标（calendar/clock/flame 等）。
4. **旧 `InsightsDesign.kt` 仍带脏阴影**：`insightsCardSurface` 默认 `shadow(elevation = 10.dp, …)`（`ui/statistics/InsightsDesign.kt:215-229`），被「单日详情」`ReadingDaySheet` 仍在用（`ReadingInsightsUi.kt:538-586`，`AppBottomSheet` + `AppSheetHeader` + `insightsCardSurface`），是「零脏阴影」红线里的漏网之鱼，且该 Sheet 在 `lumi` 主题下走 M3 `ModalBottomSheet`。
5. **选中某一天后的 `ReadingDaySheet` 仍调用 `BookDetailsActivity`/`BookShareActivity` 旧页面**（`ReadingInsightsUi.kt:576-579`），跳出去又是上游样式。

**细微抛光**
- 峰值 `formatReadingDuration(bars.maximum)` 与图表单位（分钟）文案不统一；`StatCard` 与 `WebBookmarkCard` 的 20 vs 26dp 圆角不一致。
- `ReadingDaySheet` 仍用旧文案资源，没接入新 Token。

---

### 6. 设置主列表 / 显示与外观 / 关于应用 / 开源许可 / 双日志中心

**通过的部分**
- 设置主列表结构是 iOS inset-grouped 白卡：头像卡 + 授权文件夹 + 6+5 个分类行（`SettingsScreen.kt:160-296`），「双日志诊断中心」已在主列表 1 击直达（`:275-283`）；「关于应用」在主列表 1–2 击可达（`:270-272`）。
- `DisplayDetail` 主题已收窄为两档：`随身书房 · 冷灰白` / `Material You`（`SettingsDetailScreens.kt:1065-1071`），用 `MochiSegmentedControl`（`:2930-2948`）；旧 `liquid_glass`/`lumi_chan` 入口已移除。
- `AboutDetail` 已重做为 Apple「关于本机」风格：居中图标 + 应用名 + `v0.2.0-m1` + 分组白卡（GitHub/更新日志/双日志/开源许可/隐私/条款）（`:2137-2285`）。
- `OssLicensesScreen` 新写：AboutLibraries 编译期清单 + 搜索 `MochiSearchBar` + 母字母分组 + `MochiSheet` 详情 + 外部声明分组（`shufang/feature/licenses/OssLicensesScreen.kt:50-400`，仅 1 处硬编码「可选本地词典」）。
- `AppIconStyleScreen` 已删「随身书房酱」入口，只剩随身书房 2（亮/暗/自动分段）+ 经典（`AppIconStyleScreen.kt:60-145`）。

**阻断级**
1. **B2：开关/下拉/弹窗/Sheet 全是 Material 3**：
   - 设置里 18 处 `SettingsSwitchRow(...)`（`SettingsDetailScreens.kt:2840-2842`）→ `ShufangSwitchRow`（`ShufangFormControls.kt:158-171`）→ `LiquidGlassSwitch` → `lumi` 下 `Switch(...)`（`LiquidGlassSwitch.kt:103-116`，Material3 52×32 M3 Switch、M3 thumb 曲线）。
   - 下拉 `DropdownSettingRow` → `SettingsDropdownControl` → `AppDropdownMenu` → M3 `DropdownMenu`（`SettingsDetailScreens.kt:2951-3040`、`AppDropdownMenu.kt:33-46`）。
   - 对话框 `LiquidGlassAlertDialog` → M3 `AlertDialog`（`LiquidGlassDialog.kt:511-531`，66 处调用）；`LiquidGlassDialog` fallback → 独立 `Dialog` + `Surface`，无 iOS 弹簧/缩放进出场（`:470-482`）。
   - 底部 Sheet `AppBottomSheet` → M3 `ModalBottomSheet`（`AppBottomSheet.kt:42-55`），用于阅读目标、导入、文件夹等。
2. **B4：升级提示残留**（见必改清单）。
3. **B5：`DisplayDetail` 主题选项硬编码中文**「随身书房 · 冷灰白」（`SettingsDetailScreens.kt:1067`）。

**强烈建议**
4. **「图标风格」页面在 UI 里完全不可达**：`DetailActivity.kt:169` 有 `"icon_style"` 路由，但 `SettingsScreen`、`DisplayDetail`、`SettingsSearchCatalog` 全都没有入口（grep 全区仅 `DetailActivity` 一处字符串）；同时 `AppIconStyle.SHUFANG_CHAN("lumi_chan")` 仍留在枚举（`domain/model/AppIconStyle.kt:5`）且清单里还有旧吉祥物图标组件与资源：`AndroidManifest.xml:123-143` 两个 `ic_launcher_shufang_chan` activity-alias、`res/mipmap-nodpi/ic_launcher_shufang_chan.png`。要么在「显示与外观」补入口并清掉 `SHUFANG_CHAN`/旧图标，要么整条路由删掉。
5. **设置二级页大半仍是上游旧页**：`SettingsDetailScreens.kt` 3,133 行里 63% 未动；阅读设置、存储、备份、语言、隐私、WebDAV、外部 TTS、翻译、规则管理、听书偏好、选择菜单等仍大量 `LiquidGlassButton/AlertDialog`（退 M3）与旧布局。主列表本身也只有 22 行新增（`SettingsScreen.kt` 507 行）。
6. **主列表图标使用 Fluent 彩色 Tile（`AppIcons.Tile.*` + `SettingsTileColors` 9 种系统色）但多个 tile 颜色与功能不对应**：例如「赞助」用 Pink、「反馈」用 Red（`SettingsScreen.kt:285-292`）——Red 在 iOS 语义里是 destructive；「授权文件夹」「显示与外观」同为 Blue；设置页与其它屏 Lucide 图标混族。
7. **关于页重复项过多**：双日志在设置主列表和关于页各一个入口（`:2253-2256`），检查更新/更新通道也在关于页底部（不是 Apple「关于」的内容；iOS 的「关于本机」只有版本/型号/序列与条款）。
8. **双日志中心（LogCenter）**：完全是新写（~1,300 行），但**没有用 mochi-compose**：
   - `LogCenterPalette` 自带一整套 23 个硬编码色（`:67-125`），**浅色 canvas 是 `#FFFFFF`**（`:77`），而全 App 默认画布是 `#F2F2F7` → 从设置点进去会突然「白一档」；
   - `IosSwitch` 手搓 50×30 盒 + 两段颜色、无动画无触觉（`LogCenterPalette.kt:151-174`）；
   - `SegmentedTabs` 手搓（`LogListSection.kt:36-77`），不是 `MochiSegmentedControl`；
   - `LogListSection` 全部 `RoundedCornerShape` 手写（14/12/10dp），无 `MochiRoundedRectangle`；
   - 文案硬编码「当前日志」「暂无线索」等（`LogCenterScreen.kt:43-47`、`LogListSection.kt:92-100`）；
   - 应改用 `ShufangTheme.colors` + `MochiSwitch` + `MochiSegmentedControl` + `MochiSheet`，并考虑 moot **`MochiLogView`**（库内已有，见专题三）。
9. **`SettingsActivity` 搜索**：搜索入口在共享 scaffold 里；搜索索引 `SettingsSearchCatalog.kt` 收录了绝大多数项（含部分已删除/已重命名路径的旧别名），但没收录「图标风格」「双日志诊断中心」的搜索词（`:252-268` 只收了显式添加的页）。加两条。

**细微抛光**
- `SettingsSwitchRow` 的 `subtitle`、`ShufangRow` 的 52dp 行高一众与 iOS 44pt 行高不一致；`GroupedCard` 半径 `AppRadius.lg=18dp`（`ui/components/GroupedList.kt:44`），本地 Apple 对照建议内容卡 26pt 连续圆角。
- `ShufangFormControls` 的 `ShufangSegmentedControl`（`:365-430`）自己 `shadow(2.dp, …)` 画选中块（`:412`），是「脏阴影/手搓」；`FontTypeRow`、`UpdateChannelSection`、`AppIconStyleScreen` 仍在用它。
- `AppIconStyleScreen` 用 `RoundedCornerShape(28/24dp)` 手写 + 旧选中描边，未使用 mochi 的形状 token。

---

### 7. 4 屏新手引导（WelcomeFeatureStories）与阅读器浮层

**通过的部分**
- `WelcomeFeatureStories`：4 屏（01 静阅 / 02 无字大书封 / 03 全能文档与 Markdown / 04 收藏与离线剪藏），**100% 纯 Compose 矢量 + 弹簧/错峰微动效，零位图**（`ui/welcome/WelcomeFeatureStories.kt:1-6,104-295`）；冷灰白/OLED 自适应、分段胶囊指示点（22dp/6dp 弹性）、`MochiButton Filled` 52dp 主按钮、支持减弱动效（`:122,257-295`）；文案全走 `stringResource`（`:93-115`）；卡片插画用词「3%」「MD」「KaTeX」、内置浏览器缩影与「存为离线文章」都与真实功能一致（`:624,795,819,950,1004`）——是本次审计里完成度最高的模块之一。
- 阅读器浮层防透字：`ReaderTopBar` 计算 `controlBackground = 0xEBFFFFFF / 0xF01C1C1E`（white 92% / #1C1C1E 94%，`ui/reader/ReaderScreen.kt:7587-7592`），并给 `ReaderTopBarButton`/`ReaderTitleCapsule`/目录胶囊/`ReaderTtsFloatingHost` 等传 `frostedOverlay = true`（`:5939,7799,7907,8001,8385,8506,8536,8720,8763`；`ReaderTitleCapsule.kt:47`）。在 `lumi` 主题下走 `else` 分支 `.clip(shape).background(fallbackColor)`（`LiquidGlassSurface.kt:620-624`），实际就是不透明/92% 实底，不糊字。

**阻断级**
1. **B7：欢迎流程最后一屏（`WelcomePage.SUPPORT`）在 OSS 版走 `EditionWelcomeFinalPage` → `SupportProjectPage`**（`WelcomeScreen.kt:326-336,697-800`）：上游文案「喜欢 随身书房？」「欢迎前往「设置 > 致谢与贡献者」了解参与贡献的朋友。」（`res/values/strings.xml:719-721`）——引导完 4 屏故事后突然掉回旧版「致谢/赞助」页（另有「查看致谢」按钮跳 `SponsorActivity`），而且不是本次重做的 4 屏之一。
2. **同一流程里 `WelcomeActionButton` / `SupportWelcomeButton` 在 `lumi` 主题下强行 `LocalAppTheme provides "liquid_glass"`**（`WelcomeScreen.kt:362-366,860-880`）——绕过主题归一，重新打开真实折射玻璃分支；此时没有 proper backdrop 会走灰度渐变 fallback，和全 App「扁平冷灰白」自相矛盾，也让 `LiquidGlassCapability` 归一形同虚设。
3. **`WelcomeActivity` 仍向 `WelcomeScreen` 传 `appThemeOptions` 含 `"liquid_glass"`**（`WelcomeActivity.kt:197-199`），而 `WelcomeScreen` 的 `WelcomeFeatureStoriesPage` 早已不接收主题选项（`WelcomeScreen.kt:220-224,320-323`）——死参数 + 旧选项残留，后续维护者会被误导。

**强烈建议**
4. **语言选择页 / 介绍页（`WelcomeIntroductionPage`）/ 致谢页仍是上游 70%**：`WelcomeScreen.kt` 979 行只有 23 行新增；只有 `FEATURES` 页被整页换新。首次安装用户会依次看到旧语言页 → 旧介绍页 → 新 4 屏故事 → 旧致谢页，前后割裂。
5. **阅读器顶栏/浮层仍强制白色 92% 实底，不随阅读纸色变化**：`ReaderScreen.kt:7587-7592` 只看 `contentColor == Color.White` 决定黑/白，sepia/green 日间主题下也是一块冷白浮层（旧代码 `capsuleBgColor` 的纸色系逻辑还在 `:3191-3215` 却只用在未被替换的路径上）。
6. **`LiquidGlassSurface.frostedOverlay` 的防透字分支已死**：`frostedActive = frostedOverlay && LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current`（`LiquidGlassSurface.kt:506`），归一后永远是 false；真正生效的是调用方自己传的 `fallbackColor`。任何新调用方若只传 `frostedOverlay = true` 而 `fallbackColor` 是半透明色，就会重新透字——建议把 88–92% 实底逻辑改为不依赖 `liquid_glass`，或删掉死分支并写清约束。
7. 阅读器里 `TtsPlayerPanel`、`LocalDictionarySheet`、`SelectionMenuSettingsEditor`、`ThemeSettingsSheet` 等仍是旧 `LiquidGlassSurface` + `AppRoundedCornerShape`，`lumi` 下全走纯色 fallback，其中部分 `fallbackColor` 是半透明/纸色，需逐个核对（见专题一清单）。

**细微抛光**
- `WelcomeFeatureStories` 辅助字号用到 8.5–9sp（`WelcomeFeatureStories.kt:793,946,1119,1132`），低于 iOS 最小 11pt 规范——纯装饰插画内文字可接受，但正文/按钮不要低于 11sp。
- 引导页第 3 页把「EPUB · PDF · FB2 · Markdown」写死英文（`:950`），其它语言一致可接受，但建议走资源。

---

## 二、专题一：「仍然像老安卓 / 像上游 / 没用 mochi-compose / 刺眼 / 拥挤 / 脏阴影」具体位置总表

| 类型 | 位置 | 说明 |
|---|---|---|
| 老安卓组件（Material 3） | `ui/components/LiquidGlassSwitch.kt:103-116` | 所有设置开关（18 处）退化为 M3 `Switch` |
| 老安卓组件 | `ui/components/LiquidGlassDialog.kt:511-531` | 66 处对话框退化为 M3 `AlertDialog` |
| 老安卓组件 | `ui/components/AppBottomSheet.kt:42-55` | 所有底栏 Sheet 退化为 M3 `ModalBottomSheet` |
| 老安卓组件 | `ui/components/AppDropdownMenu.kt:33-46` | 下拉菜单 M3 `DropdownMenu`（8 个文件引用 `material3.DropdownMenu`） |
| 老安卓组件 | `ui/components/LiquidGlassButton.kt:60-83`、`LiquidGlassIconButton.kt:66-86` | fallback 是 M3 `TextButton`/`IconButton` + Ripple；书架/设置/阅读器大量使用 |
| 老安卓组件 | `ui/home/HomeScreen.kt:407-421` | 首页两个 M3 `TextButton` |
| 系统 Toast | 全仓 129 处 `Toast.makeText`（设置/首页/shufang 51 处） | 应换 `MochiToastHost` |
| 默认 Ripple | `ui/home` 10 处、`ui/bookshelf` 25 处、`ui/settings` 27 处、`ui/reader` 45 处、`shufang` 23 处 `.clickable(` 无 `indication=null` | `ShufangTheme` 故意把宿主 `LocalIndication` 透传回来（`shufang/design/ShufangTheme.kt:350-352`），所以全 App 仍到处是 M3 涟漪 |
| 手搓控件 | `ui/components/PillSlider.kt:88`、`ui/reader/ReaderExpandingSliderRow.kt:21` | 自绘 Slider，库内 `MochiSlider / MochiIntensitySlider / MochiStepSlider` 0 使用 |
| 手搓控件 | `shufang/feature/diagnostics/LogCenterPalette.kt:151`、`LogListSection.kt:36` | 手搓 `IosSwitch` / `SegmentedTabs` |
| 手搓控件 | `shufang/ui/components/ShufangHomeCards.kt:480-522` | 手绘 Canvas 半圆仪表（未用 `MochiGauge`） |
| 手搓控件 | `ui/components/ShufangFormControls.kt:365-430` | 手搓 `ShufangSegmentedControl` + `shadow(2.dp)`，9 处使用 |
| 手搓控件 | `ui/components/LiquidGlassTabDragState.kt`（411 行） + `ui/components/FloatingTabBar.kt`（1,444 行） | 横屏侧栏仍用旧手搓 TabBar |
| 上游旧样式 | `ui/bookshelf/BookshelfScreen.kt:3165-3320,3324-3560` | 旧 `BookGridItem`/`FolderGridItem`/`FolderListItem` |
| 上游旧样式 | `ui/bookshelf/BookContextMenuOverlay.kt`（614 行） | 书籍长按菜单旧结构 |
| 上游旧样式 | `ui/bookshelf/BookshelfFolderSheets.kt:106,235,279,363,648` | 文件夹弹窗/移动 Sheet 旧样式 |
| 上游旧样式 | `ui/reader/ReaderScreen.kt`（14,370 行，+148/-192） | 阅读器主体旧 |
| 上游旧样式 | `ui/reader/ThemeSettingsSheet.kt`（5,219 行，15.5%） | Aa 主题面板旧 |
| 上游旧样式 | `ui/reader/TtsPlayerPanel.kt`（586 行，≈99% 不变） | 听书面板旧 |
| 上游旧样式 | `ui/welcome/WelcomeScreen.kt:326-336,697-800` | 引导前后仍是上游页 |
| 上游旧样式 | `ui/settings/SettingsDetailScreens.kt`（≈63% 不变）、`ui/settings/FeedbackActivity.kt`、`SponsorActivity.kt`、`SettingsViewModel.kt` | 设置二级页与反馈/赞助页 |
| 上游旧样式 | `ui/statistics/InsightsDesign.kt:215-229`、`ReadingInsightsUi.kt:538-586` | 旧「单日详情」Sheet + 10dp 脏阴影 |
| 上游旧样式 | `ui/home/RemoteLibrary*/RemoteBrowser*/RemoteSource*`、`ui/home/ImportBooksSheet.kt`、`ui/privacy/HiddenLibraryScreen.kt`、`ui/bookshelf/BookDetailsActivity.kt`、`BookNotesScreen.kt`、`AnnotationFeedScreen.kt`、`BookReviewActivity.kt`、`ui/excerpt/*`、`ui/bookshare/*`、`ui/listening/ListeningMiniPlayer.kt` | 大量仍为上游 1-in-1 原文件（diff <2%） |
| 脏阴影 | `ui/statistics/InsightsDesign.kt:228` | `shadow(10.dp)` 旧卡片 |
| 脏阴影 | `ui/components/ShufangFormControls.kt:412` | `shadow(2.dp)` 分段选中块 |
| 脏阴影 | `ui/settings/SettingsDetailScreens.kt:2205`（About 图标 `shadow(10.dp)`） | 关于页图标阴影偏重（Apple 不用投影） |
| 脏阴影 | `ui/reader/engine`、`ui/components/FloatingTabBar.kt`、`ui/components/NotificationBanner.kt` | 多处 `drawMochiShadow`/旧 `shadow(...)`（未逐个改） |
| 刺眼/不协调色 | `shufang/feature/diagnostics/LogCenterPalette.kt:77` | 日志中心浅色画布 `#FFFFFF` ≠ App `#F2F2F7` |
| 刺眼/不协调色 | `ui/excerpt/ExcerptActivity.kt:57` | 摘录分享默认底色 `0xFFF5F0E8`（米黄残留，fallback） |
| 刺眼/不协调色 | `ui/statistics/InsightsDesign.kt:178-186` | 旧 Insights 9 色盘（Orange/Pink/Yellow/Red…）仍被单日 Sheet 使用 |
| 字族不统一 | `ui/home/HomeScreen.kt:592-601` | SectionHeader 回落楷体 |
| 图标混族 | `ui/icons/AppIcons.kt:9-11`（Fluent）vs `ShufangBottomDock.kt:42,100` / `ShufangHomeCards.kt:44`（Lucide） | 同屏两种图标库 |
| 拥挤 | `ui/bookshelf/BookshelfScreen.kt:2199-2228` | 「书架 > 文件夹 > 子文件夹」和 32sp 大标题挤同一行、需横滚 |
| 拥挤 | `ui/bookshelf/BookshelfScreen.kt:2476-2550` | 标题行塞 edit + more 两个 36dp 圆钮，标题弱化 |
| 拥挤 | `ui/statistics/StatisticsScreen.kt:456-476` | 2×2 四个指标卡 12dp 间距，字 30/15/13sp 堆叠偏密（iPhone 402pt 下可读，但留白不足） |
| 留白/层级 | `shufang/ui/components/ShufangHomeCards.kt:362` | 目标卡 `#FAFAFC` 与白卡层级发灰 |
| 死代码/残留 | `ui/home/HomeScreen.kt:251-256`、`ui/components/AmbientGlow.kt` | `if (false)` 的 AmbientGlow |
| 死代码/残留 | `ui/navigation/NavGraph.kt:1378` | `hazeState` / `Modifier.hazeSource` 在 `lumi` 下已不可达（`isLiquidGlass` 恒 false），仍保留整条 `haze` 依赖与状态 |
| 死代码/残留 | `ui/theme/Theme.kt:177-182,200-260` | `liquid_glass`/`hdr` 一堆分支永不成立，仍参与组合与计算 |
| 死代码/残留 | `AndroidManifest.xml:123-143`、`AppIconStyle.kt:5`、`mipmap-nodpi/ic_launcher_shufang_chan.png` | 旧吉祥物图标 alias/资源/枚举 |
| 死代码/残留 | `ui/welcome/WelcomeActivity.kt:197-199` | 传 `liquid_glass` 主题选项但页面不用 |
| 死代码/残留 | `ui/theme/LiquidGlassCapability.kt:36-37` + 各 Activity 的 `normalizeShufangAppTheme` | 由统一归一造成的广泛死分支（建议后续一次性清理） |

> 说明：`haze`、`third_party:backdrop`、`androidx.recyclerview`、`androidx.compose.material3` 还留在依赖里；`LiquidGlass*` 旧组件仍占据 16,765 行 `ui/components`。M2 要「瘦身」，这些死代码是下一刀。

---

## 三、专题二：UI 层自研 / 重构占比实测估算（回应「80% 以上都是咱们自己的东西」）

### 3.1 量化口径（可复现）

方法：把上游基线 `Lumi_Books@b9f734a` 的全部 Kotlin 源码做**包名归一**（`com.huangder.lumibooks` → `app.shufang.reader`），再对本仓 `app/src/main/java/app/shufang/reader` 做 `git diff --no-index --ignore-cr-at-eol --numstat`，避免 CRLF 与包名噪声。本仓 UI 范围 = `ui/`（491 文件 / 168,460 行）+ `shufang/`（34 文件 / 13,543 行），合计 **182,003 行**。

| 桶 | 文件数 | 我们仓库内行数 | 占 `ui/` 行数 | 含义 |
|---|---:|---:|---:|---|
| 原封未动（仅包名） | 286 | 40,675 | 24.1% | 上游 UI 原样 |
| 改名/品牌字符串（<3% 行改动） | 83 | 72,807 | 43.2% | 上游 UI 原样，只是换字/换包 |
| 轻度改动（3–15%） | 78 | 31,219 | 18.5% | 仍以上游结构为主，插了几个 Token/判断 |
| 中度改动（15–40%） | 22 | 16,969 | 10.1% | 局部换新（如 `BookshelfScreen` 20%、`ThemeSettingsSheet` 15.5%、「`SettingsDetailScreens` 37%、`BookshelfFolderSheets` 37%） |
| 大幅重写（≥40%） | 12 | 4,640 | 2.8% | 真重写：`HomeScreen`(121%)、`WelcomeFeatureStories`(108%)、`StatisticsScreen`(106%)、`ReadingGoalSheet`(321%)、`ReadingInsightsUi`(42.5%)、`SponsorActivity`(78.7%)、`Navigation/HomeBottomBar`(148.8%)、`PagePushVisual`、`EpubNavigationOverlay`、`UpdateDownloadSheet`、`LockHaptics` |
| 全新 `ui/` 文件 | 10 | 2,150 | 1.3% | `MarkdownEngineReader`、`ShufangFormControls`、`ShufangDawn`、`ShufangTimePicker`、`ShufangWordmark`、`LogCenterActivity`、`ShufangCardSurface`、`ShufangBackground`、`ShufangControls`、`EbookContentPickerContract` |
| **全新 `shufang/` 包** | 34 | 13,543 | — | 全自写：Dock、HomeCards、Hardcover、WebBookmarks、WebClipper、OG、LogCenter、Licenses、Theme、BrowserHost |

**结论（诚实口径）**：
- 「明显是我们自己新写或大幅重写」的 UI 代码 ≈ `shufang/` 13,543 + 新 `ui/` 2,150 + 重写 4,640 = **20,333 行 / 182,003 行 ≈ 11.2%**。
- 把 22 个「中度改动」文件整文件都算成我们的（其实其中大半仍是从上游改），上限也只有 **37,302 行 ≈ 20.5%**。
- **即使按最宽松的「改过的文件都算自研」口径，也远低于 80%。** 当前真正能称得上重做的只有 5 块：底部 Dock（官方 `MochiTabBar`）、主页三卡 + 精装书封组件、统计主屏、收藏/浏览器、4 屏引导（外加关于/许可/日志三个新页）。

### 3.2 按核心屏幕估算「一眼自研占比」

| 屏幕/流程 | 核心文件 | 估算自研/重写占比 | 判断 |
|---|---|---:|---|
| 主页 | `HomeScreen.kt`(121% 重写) + `ShufangHomeCards.kt` + `BookCoverHardcover.kt` | ~60–65% | 主体三卡与 Dock 是新，但头部头像/两个 M3 TextButton/周打卡/ImportHint/楷体回落仍是旧的 |
| 书架 | `BookshelfScreen.kt`（+201/-543，约 80% 仍是上游）+ 新 `BookCoverHardcover`/`WordlessBookshelfGrid` | ~20–25%（**有文件夹时 ~10–15%**） | **最需整页重写**：header、筛选胶囊、旧网格/列表、文件夹行、拖拽、编辑态、多选条全旧 |
| 收藏 Tab | `shufang/feature/webbookmark/*`（全为新代码） | ~95–100% | 视觉最像 Apple，但需统一标题、圆角、图标族与文案资源 |
| 统计 Tab | `StatisticsScreen.kt`(106% 重写) + mochi 图表 | ~80–85% | 主屏新，`ReadingDaySheet`+旧 Insights 设计系统拖后腿 |
| 设置主列表 | `SettingsScreen.kt`(+22/-25) + `GroupedList.kt` | ~35–40% | 骨架是上游，分组卡片/图标可接受；开关/下拉/对话框全 M3 |
| 显示与外观 | `SettingsDetailScreens.kt`（本段重写） | ~55–60% | 主题分段是 mochi，字体/深色/其它行仍是旧 `DropdownSettingRow`/旧 Switch |
| 关于应用 | `SettingsDetailScreens.kt:2137-2285` | ~85% | 新布局 + 旧检查更新/更新通道残留 |
| 开源许可 | `shufang/feature/licenses/*` | ~100% | 新写，质量不错 |
| 双日志中心 | `shufang/feature/diagnostics/*` | ~100%（新写） | 但 0 mochi 组件、手搓开关/分段、独立色盘与 App 不一致 |
| 新手引导 | `WelcomeFeatureStories.kt`（108% 重写） | 故事 4 屏 ≈100%；整个 welcome 流程 ≈55–60% | 语言/介绍/致谢页仍是上游 |
| 阅读器（开书→翻页→菜单→Aa→TTS→目录/书签/笔记/搜索/选字） | `ReaderScreen.kt`、`ThemeSettingsSheet.kt`、`EpubWebViewReader.kt`、`RasterReaderScreen.kt`、`TtsPlayerPanel.kt`、`LocalDictionarySheet.kt`、`HighlightRulesSheet.kt` 等 ~89,000 行 | **~5–8%**（仅换了几处浮层底色/Token） | **最大短板、最需整页换装**：用户 80% 时间花在这里，却几乎全是上游 UI |
| 其它二三级页 | 书详情、笔记、批注流、书评、导入 Sheet、远程书架（OPDS/WebDAV）、隐藏书架、摘录分享、书籍分享、听书迷你条、错误反馈 | <10–20% | 全部仍是上游 |

### 3.3 最需要「整页重写」的清单（按优先级）
1. **阅读器整套 UI**（`ReaderScreen` / `ThemeSettingsSheet` / `TtsPlayerPanel` / 选字菜单 / 目录、书签、高亮、笔记、搜索浮层 / `LocalDictionarySheet`）——89,077 行 `ui/reader` 里 70%+ 是旧代码。
2. **书架 `BookshelfScreen` 全量**（header/筛选/文件夹/网格/列表/多选/拖拽/文件夹 Sheet/长按菜单/搜索遮罩）——把新无字网格变成唯一主形态，编辑态也复用同一书封组件，不能再回退 `BookGridItem`。
3. **设置二级页**（阅读设置、存储、备份、WebDAV、外部 TTS、翻译、语言、隐私、规则管理、听书偏好）——把 `LiquidGlass*` 旧组件换成 `Mochi*` / `ShufangFormControls`，统一对话框与 Sheet。
4. **导入与文件流程**（`ImportBooksSheet.kt` 1,149 行、`AuthorizedFoldersScreen.kt`、`BookPicker*`、`Remote*` 远程书架/浏览器）——用户导入书&管理文件的高频路径。
5. **书籍详情 / 笔记 / 批注 / 书评 / 摘录卡片 / 书摘分享 / 听书迷你播放条**——全是上游原文件，且分享页还会出米黄 fallback。
6. **欢迎流程的语言页、介绍页、致谢页**——要么把致谢并入 4 屏故事后的一个轻量尾页，要么删掉。

---

## 四、专题三：还有哪些高价值开源组件 / 现成能力被漏掉

`mochi-compose 0.6.6` 本身就内置了一大批能直接替掉手搓代码的组件，但当前使用率极低。对账结果（本仓 import 次数）：

| mochi 现成能力 | 本仓使用 | 被什么手搓/老组件顶着 | 建议 |
|---|---:|---|---|
| `MochiLogView` / `MochiLogViewDefaults` | 0 | 日志中心 ~1,300 行手写行/详情/分段 | 直接用 `MochiLogView` 做请求/报错列表（保留现有导出/脱敏逻辑） |
| `MochiSlider` / `MochiIntensitySlider` / `MochiStepSlider` / `MochiVerticalSlider` | 0 | `PillSlider.kt`、`ReaderExpandingSliderRow.kt`、主题面板滑杆、TTS 速度 | 阅读器亮度/字号/TTS 语速全部换 mochi 滑杆，一次消除拖动无阻尼/无触觉问题 |
| `MochiDropdown` | 0 | M3 `DropdownMenu`（8 文件）+ `SettingsDropdownControl` | 显示与外观/启动页/全局字体/字号等全部换 `MochiDropdown` |
| `MochiDialog` / `MochiConfirmationDialog`（+ `MochiAlert` 体系） | 0 | 66 处 `LiquidGlassDialog/AlertDialog`（退 M3 `AlertDialog`） | 删除/隐藏/覆盖确认、编辑信息、文件夹命名等统一换 mochi 对话框 |
| `MochiSwitch` | 1 文件（6 处，仅 `ThemeSettingsSheet`） | 设置 18 处开关走 `LiquidGlassSwitch`→M3 `Switch`；日志中心手搓 `IosSwitch` | 全部换 `MochiSwitch`（iOS 尺寸/颜色/弹簧） |
| `MochiCheckbox` / `MochiRadioButton` / `MochiTriStateCheckbox` | 0 | `ShufangCheckbox` 手搓、`BookshelfFolderSheets` 用 M3 `RadioButton` | 批量选择、文件夹单选、语言单选、规则项换 mochi |
| `MochiGauge` | 0 | 首页半圆仪表手绘 Canvas（`ShufangHomeCards.kt:480`） | 先核对 `MochiGauge` 支持半圆/刻度；不行也应用 mochi 动画 token 重画 |
| `MochiSkeleton` | 0 | `ShufangListSkeleton`+`ShimmerBox` 手写、旧 `Loading` | 加载态统一 |
| `MochiPullRefresh` | 0 | `OverscrollBounce` 自定义 | 可保留自研下拉续读（有特色）；列表刷新可评估 |
| `MochiLightbox` | 0 | 阅读器图片预览/封面裁剪/SVG 灯箱自研（`EpubImagePreview` 等） | 已在路线图里的全屏灯箱可直接评估 `MochiLightbox`（捏合/双击/页码） |
| `MochiShareSheet` | 0 | 摘录/书摘分享仍走系统分享/旧 `BookShareActivity` | 分享入口可用 `MochiShareSheet` 统一 iOS 味 |
| `MochiSearchBar` | 2 文件 | 书架搜索启动条 + 旧搜索遮罩手写 | 书架搜索遮罩/设置搜索统一用 mochi 搜索框 |
| `MochiToast`（`MochiToastHost`） | 2 文件 | **129 处系统 `Toast.makeText`** | 全量迁 `MochiToastHost`，这是「像不像 iOS」最廉价的一大步 |
| `MochiBadge` / `MochiChip` / `MochiAvatar` | 0 / 1 / 0 | 首页「想读」角标手画、设置头像 Box 手写 | 角标/头像/标签统一 |
| `MochiTabRow` / `MochiPageControl` | 0 | 收藏/日志/筛选胶囊手搓分段 | 替换手搓分段（另外 `ShufangSegmentedControl` 9 处也换 `MochiSegmentedControl`） |
| `MochiTaskProgressCard` / `MochiDownloadButton` | 0 | 导入进度/下载/剪藏状态手写 | 导入多本/远程下载/剪藏进度统一 |
| `MochiNotification` | 0 | `NotificationBanner` 自研（467 行） | 评估替换 |
| `MochiTooltip` / `MochiPopover` | 0 | `AnchoredLiquidGlassMenu` 1,740 行旧菜单体系 | 悬浮菜单/长按菜单可评估 `MochiPopover`/`MochiContextMenu` |
| `MochiEmptyState` / `MochiButton` / `MochiSurface` | 1 / 10 文件 / 2 | 首页空库、设置、阅读器还在自绘 | 继续扩面 |

其它现成能力/依赖层面的漏用：
1. **`androidx.compose.material3` 仍是大量页面的骨架**（`Switch`/`AlertDialog`/`ModalBottomSheet`/`DropdownMenu`/`TextButton`/`IconButton`/`CircularProgressIndicator`/`Checkbox`），包括 `ShufangTheme` 还刻意保留宿主 `MaterialTheme` 与 `LocalIndication`（`shufang/design/ShufangTheme.kt:350-352`）→ 全 App Ripple 的根因。要么在 `lumi` 主题里把 `LocalIndication` 换成 iOS 按压态（`lumiRowClickable`/`shufangPress` 那种透明度/缩放），要么全面换 mochi 控件。
2. **拖拽排序自研** `LazyGridReorderState`（255 行）+ `LazyListReorderState`（237 行）+ `BookDragGesture.kt`；可评估成熟库（如 Compose `reorderable` 系列）或至少保留一套并复用到文件夹/设置排序。
3. **Emoji / 手绘图标**：`AppIcons`（Fluent）与新代码 Lucide 混用；建议全 App 统一 `MochiLucideIcon`（`mochi-icons` 自带图标集，已依赖），并把 `AppIcons` 收缩为阅读器旧路径临时使用。
4. **系统分享与分享卡片**：`ExcerptActivity` / `BookShareActivity` 仍是上游自绘 + 米黄 fallback；可借 `MochiShareSheet` 与现有 `ExcerptRenderer` 重新做「分享为图片」的 iOS 预览页。
5. **已引入但几乎未用/可精简的重依赖**：`androidx.recyclerview`（旧列表）、`haze`（`lumi` 下永不走 `hazeSource`，见 `NavGraph.kt:1378`）、`third_party:backdrop` + `kyant0:shapes`（仅旧 `LiquidGlass*` 与 `MochiTabBar` 传递使用）、`androidx.palette`（仅旧 `rememberCoverColors`，其唯一调用点是死掉的 `AmbientGlow` 与 `heroPaletteColor`）。
6. **重复造轮子的实际用点**：`GroupedCard`/`ShufangRow`/`ShufangSegmentedControl`/`ShufangCheckbox`/`ShufangListSkeleton` 等都是上游时期的自造表单控件（`ui/components/ShufangFormControls.kt` 503 行）；现在 mochi-compose 已提供等价物，除非是为了保留 e-ink，否则应逐步换 mochi 并把 e-ink 特判收进主题层。

---

## 五、信息架构、渐进式披露与人类操作直觉审查

> 判据：Apple HIG「Lists group related items / progressive disclosure / frequent controls in the lower half / Reach / Search gets a primary position」（`apple-hig/SKILL.md`、`human-interface-guidelines.md`）。逐屏走查真实点击路径如下。

### 5.1 「藏太深 · 找半天找不到」的高频功能

| 功能 | 当前真实路径（竖屏） | 问题 | 建议提到 |
|---|---|---|---|
| **导入电子书** | ① 主页→底部「书架」Tab→右上「…」→菜单「导入图书」→导入 Sheet（**3 击+**）；或 ② 书架→一路滚到网格/列表最后→「导入图书」卡（**滚到底+1 击**）；③ 空书库时才有 Home 的 `ImportHint`（1 击）。横屏才有一个独立 `FloatingImportButton`（`NavGraph.kt:2055`） | 最高频动作在竖屏没有独立入口，藏在 overflow 菜单里；`showAddBook` 默认 true（`BookshelfScreen.kt:1683`）意味着每次书架底部都拖着一张卡 | 做成底部 Dock 右侧的玻璃 `+` 圆钮（与搜索钮成对）或主页右上 44pt 玻璃圆钮组之一；保留「…」菜单与空态卡 |
| **选择书籍并阅读中的「书签/目录/笔记」** | 开书→点屏幕中央呼出菜单→顶栏书签/目录/更多；笔记在书架长按书→「书签与笔记」→`BookNotesActivity`（旧页） | 阅读中「写笔记/看笔记」没有一眼可见入口（在「更多」里），书外又只能从长按书进入 | 阅读菜单给「笔记/批注」独立玻璃圆钮（与书签并列）；书籍详情页再放「笔记与书签」 |
| **书籍详情** | 书架长按封面（或点封面下 `…`）→上下文菜单第 1 项「书籍详情」→ `BookDetailsActivity`（旧页） | 详情在上下文菜单里，没有从封面进入的标准路径（iOS Books 点书=开书，长按/更多=详情，可接受，但当前 `…` 只有 11sp 且颜色对比度不足 1.51:1，几乎看不见） | 提高 `…` 对比度到 ≥3:1 并保持 44dp 热区；详情页本身要重做 |
| **双日志诊断中心** | 主页→头像→设置→「双日志诊断中心」（2 击）；或在关于页底部再有一个入口 | 2 击尚可，但 15 个设置分组里夹在第 2 组，没有搜索直达词（`SettingsSearchCatalog` 没收录）；另有 About 重复入口 | 保留设置 1 击入口；加搜索别名「日志 / 诊断 / log」；低端设备卡顿时才需要，平时属于低频高级项 |
| **外观 / 阅读设置（字号、字体、翻页、主题）** | 阅读中：点屏幕中央→菜单→「Aa」→`ThemeSettingsSheet`（5,219 行、层层分段，**3–4 击**）；全局：设置→显示与外观→深色/字体/字号（2 击，但每项都是下拉弹 M3 菜单） | 阅读时改字号是最常见操作，却要进一个超长 Sheet；「阅读设置」和「显示与外观」两个入口的边界对普通用户不清楚（App 字体 vs 阅读字体） | 阅读器 `Aa` 面板把字号/行距做成底部常驻滑杆（1 击），主题/字体/翻页折叠进分段；设置里把「显示与外观」改名「外观与字体」并把「阅读设置」入口放到阅读中 `Aa` 里直达 |
| **书签与笔记 / 批注** | 书架长按→「书签与笔记」（隐藏深）；另有「批注」（`AnnotationFeedActivity`）在书签笔记页或设置里？没有主入口 | 阅读后回顾批注是阅读类 App 的核心价值，入口却只藏在长按菜单与书内「更多」 | 主页「继续阅读」Hero 卡旁或下方放一张「最近的批注/笔记」入口卡（1 击）；统计页「批注与书签」卡的「查看全部批注」保持 |
| **收藏网页 / 离线剪藏** | 底部「收藏」Tab（1 击）→搜索框粘贴链接回车，或右上「添加链接」（2 击）→抓卡片→点卡打开浏览器→再点右下「存为离线文章」→等 toast | 「收藏」Tab 里没有直接「贴链接」的大输入框入口（搜索与添加两个入口并存）；从浏览器里「存为离线文章」要先进收藏页开浏览器 | 收藏 Tab 顶部放一个明显「粘贴链接」的 `MochiSearchBar`（现已有），把「添加链接」按钮去掉或改成「扫码/剪贴板」小圆钮；浏览器右下剪藏按钮在 URL 为非 http(s) 时不显示（现逻辑 OK） |
| **备份与恢复** | 设置→「备份与恢复」（2 击）；WebDAV 同步在「第三方服务」里（3 击）→另有 WebDAV 日志藏在 WebDAV 配置里 | WebDAV 初始化、自动同步开关在三级页，用户配置一次就要找半天 | 把「同步与备份」合并成一个设置分组首行；WebDAV 状态摘要直接显示在设置主列表行尾 |
| **搜索** | 底部 Dock 右侧放大镜→展开搜索框→输入→回车→跳到「书架」Tab 搜索叠加层；或书架里点不可输入的搜索启动条 | 同一功能两条路径、两套 UI；Dock 搜索只搜书名/作者（不搜书内全文、收藏网页、设置），但 placeholder 没说明范围 | 统一为一个搜索页（iOS 26 `.searchable` 行为）：可搜书名/作者/标签/收藏/设置，并显示范围分段；书架启动条与 Dock 搜索同源 |
| **设置搜索** | 设置页顶部搜索入口（`SettingsSearchLayout`）→搜拼音可直达二级项 | 未收录「图标风格」「双日志」等；且没有全局入口（只能先进设置） | 至少补齐搜索词；长期把设置搜索与全局搜索合并 |
| **「图标风格」** | 无入口（`icon_style` 路由在 `DetailActivity.kt:169`，全 App 无任何按钮/搜索项） | 功能彻底失联 | 放到「显示与外观」→「应用图标」，或删除 |
| **选书中的隐藏书库 / 分类** | 书架长按→「隐藏」/设置里的隐私；分类文件夹通过「…」菜单新建、顶部筛选胶囊浏览 | 新建文件夹藏在「…」菜单（`BookshelfScreen.kt:2325`），筛选胶囊与顶部横向滚动标题同时存在，概念重复（筛选 vs 文件夹 vs 标签三个维度） | 把「新建文件夹」放到文件夹选择 Sheet 顶部（已有「新建分类文件夹」行 `BookshelfFolderSheets.kt:373`），主界面只保留一条筛选入口 |

### 5.2 「露太多 · 吵眼睛该收起」的低频 / 高级选项

| 位置 | 现在露出的东西 | 为什么该收 | 建议 |
|---|---|---|---|
| 设置主列表 | **两步之内**就能看到：授权文件夹（设置外人不用）、分区下 11 个彩色图标行（含「赞助」「反馈」「第三方服务」）、头像昵称编辑卡 | 设置首页信息密度高于 iOS；「赞助」「反馈」属于低频 | 保留 6 个常用域（阅读/外观/语言/隐私或存储/备份/关于），把第三方服务、赞助、反馈、诊断收进「高级」或关于页脚；头像卡保留（可编辑昵称很顺手，但要能点空白处） |
| 书架顶部 | 标题行 `书架 > 文件夹 > 子文件夹` + 编辑圆钮 + 「…」圆钮，第二行「假搜索框 + 筛选胶囊」；筛选胶囊点开是 `LiquidGlassMenuSpec` 浮层（`BookshelfScreen.kt:2560-2600`） | 标题行+筛选行+（可折叠时）固定头三段抢空间，32sp 标题被文件夹串挤小 | 文件夹路径改成 1 行可点面包屑（只显示末级 + `‹` 返回），筛选做成导航栏左侧下拉（iOS `Menu`），编辑并入「…」菜单 |
| 统计主列表（All 页） | 一次纵向堆：总览+进度环、折线图、「阅读与听书构成」环形+图例、2×2 四指标卡、阅读最多的书、批注与书签、查看全部批注 | 首页首屏已经只看到总览和半截图表；指标卡重复总览信息（阅读天数/日均在总览副标题已出现） | 总览合并指标卡；「阅读最多的书」「批注与书签」折叠到「查看全部统计」二级页或底部 2 张紧凑卡 |
| 主页 | 空书库引导、Hero 卡、之前读过、阅读目标大卡（半圆仪表+大计时+「继续阅读」按钮+「设置每日目标」「统计 ›」+周打卡）+ 底部留白 96dp | 单屏元素过多；「继续阅读」目标卡里的纯黑大按钮和顶部 Hero 卡重复（Hero 卡本身就是继续阅读） | 目标卡改成紧凑 1 行卡（环 + 今日分钟 + 目标），点击进 `ReadingGoalSheet`；去掉 Repeat 的继续阅读大按钮 |
| 收藏 | 「网页收藏 · 必应轻搜 · 离线剪藏」副标题 + 搜索框 + 添加链接 + 空态大卡 | 可接受，但「必应轻搜」在界面里多次出现（副标题/搜索提示/行动行） | 副标题去掉，只留搜索框 placeholder |
| 阅读器 `Aa` 面板 | 5,219 行、几屏的设置项：渲染模式/写作模式/字体/字号/行距/边距/背景/亮度/遮罩透明度/翻页动画/主题套装… | 全量暴露给所有用户，初次改个字号要翻半天 | 第一层只放：字号、亮度、背景、主题、翻页；其余（自定义主题、边距、排版细节、Writer 模式）收进「更多排版」二级页 |
| 关于页底部 | 「检查更新」胶囊 + 更新通道分段（稳定/预览） | 属于内测/高级项，普通用户误点会看到「目前已是最新版本」Toast | 删掉检查更新与更新通道（或只留一个版本号行，长按版本号进更新通道） |
| 导入 Sheet | 多个 tab/选项（复制入库/授权目录/文件来源等）一眼全展开 | 首次导入是低频但需要引导的流程 | 用 2 级 Sheet：先选来源（文件/文件夹/链接），再选导入方式 |

### 5.3 违反人类直觉的交互跳转 / 命名

1. **「今天已读 N 分钟 · 目标 30 分钟」与顶部 Hero 卡内的进度条重复却不同步**：Hero 卡显示书进度条，「目标卡」显示今日阅读目标进度环，两者相邻但含义不同，新手会以为都是「这本书读了多少」。（`ShufangHomeCards.kt:174-300` vs `ReadingGoalGaugeCard`）
2. **单击「继续阅读」大按钮 → 若当前没有在读的书，弹 `ReadingGoalSheet`**（`HomeScreen.kt:331-337`）：按钮叫「继续阅读」，点出来却是「设置阅读目标」，语义错位；没有在读的书时它会调用 `setShowGoalSheet(true)`。
3. **右上头像点击 = 设置**：头像通常是「个人资料/账户」，这里直接跳到完整设置页且顶部没有返回语义（是 activity push），用户会迷路；且设置页没有「个人资料」概念。
4. **「收藏」Tab 命名与内容**：底部 Tab 叫「收藏」，但里面是「网页收藏」，与书架的「已收藏/想读」完全是两件事；用户以为点了会看到自己收藏的书（星标书）。应改名「网页」/「剪藏」或与书架收藏合并入口。
5. **阅读器里「Aa」图标/入口语义模糊**：旧 `ThemeSettingsSheet` 是「文字显示」大面板，叫主题/Aa 混用；且「阅读设置」在设置二级页还有一套全局默认值，两处容易混淆（App 字体 vs 阅读字体）。
6. **书架的排序在「…」菜单的子菜单里**（`BookshelfScreen.kt:2286-2310`）：点击「排序」展开二级子菜单，是 iOS 少见模式；且 `sortBy` 当前值不显示在工具栏，每次都要进两层确认。
7. **书架的「编辑」与「多选」关系**：右上铅笔进入编辑（选中模式），底部才会出现全选/删除/移动/隐藏/导出；但「删除」在第一行左侧红色圆钮，和其他图标按钮排一起，且 disabled 状态很难看出。长按书也有「删除」，两条路径行为不一致（批量 vs 单本）。
8. **书架标题点击=回根目录**（`BookshelfScreen.kt:2186-2194`），但标题本身是静态文本样式，没有可点击视觉/语义（无 `role=Button`/chevron），用户不知道能点。
9. **统计页周期切换控件（上一周期/下一周期）与「全部/周/月/年」分段叠在一起**，选「全部」时分段 disappears（`StatisticsScreen.kt:205-208` `if (selection.scope != ALL)`），布局跳动。
10. **「搜索」语义分裂**：底部 Dock 搜索提交后强制跳到书架 Tab 且打开遮罩（`NavGraph.kt:2109-2115`），而在收藏 Tab 里也会出现「收藏页自己的搜索框」，用户以为搜的是当前页，结果跳页。
11. **对话框/按钮命名**：关于页把「开源许可」副标题写成 `about_license_attribution`（完整归属声明），点击进去是一个 594 行的长页；可以接受，但「更新日志」用 `changelog.md` 静态解析，遇到格式问题会 `EmptyState`「暂无内容」而没有说明。
12. **单手可达性**：主页/书架/收藏/统计的操作按钮都在顶部（`MainTabHeader` 右上角），底部只有 Dock；阅读中高频的「返回」在左上 28dp（`ReaderScreen.kt:7680-7690` `padding(start=28.dp)`），右手单手难触；iOS 26 工具栏已把返回放左上但热区至少 44pt（当前 `ReaderTopBarButton` 是 36dp 圆 + 44dp 外层? `ReaderScreen.kt:7789` `requiredSize(sideRailItemSize ?: DpSize(36.dp,36.dp))`，只有 36dp，**小于 44dp 规范**）。
13. **横屏/大屏**：侧栏 `FloatingTabBar`（旧） + `FloatingImportButton` 在左侧，与竖屏底部 Dock 位置/动画完全不同；旋转屏幕会看到两套设计。
14. **导入后的反馈**：导入书籍走 `ImportBooksSheet`→ 完成 toast（系统 Toast）→ 用户要自己切到书架找新书，没有「立即开始阅读」或封面过渡；Hero/书架过渡（`BookHeroWindowOverlay`）只对开书生效。

---

## 六、动效与交互手感审查（对照 SwiftUI 原生质感）

> 对照物：`design-skills/apple-fluid-design/references/motion-principles.md`（响应即时、1:1 跟手、可中断、速度接力、默认不过冲、按压 80–150ms、Sheet 300–450ms）与 `animation-and-springs.md`（spring.snappy 0.25/1.0、spring.default 0.35/1.0、spring.sheet 0.3–0.35/0.8–0.85、`bounce requires momentum`）。以及本地 `apple/DESIGN.md` 的 Liquid Glass 规范。

### 6.1 做得好的（保留并推广）
- **底部 Dock**：官方 `MochiTabBar` 玻璃胶囊，按压鼓胀/果冻/融球/触觉/滚动收起全是 mochi 官方弹簧与动画（`ShufangBottomDock.kt:164` + mochi 源码 `MochiGlassTabBar.kt`），水平切换有 `MainTabMotion` 7 段错峰跟手（`ui/animation/MainTabMotion.kt`，`MainTabsPager.kt:120-250`），`MainTabSelection` 切 Tab 是 crossfade（`MainTabSelection.kt:17-38`）——这一块最像 iOS。
- **4 屏引导**：分段弹性指示点、页面 `graphicsLayer` 淡入+位移+缩放随指尖进度变化、插画内部错峰出现、`MochiButton` 按压（`WelcomeFeatureStories.kt:201-295`，`:300-390`）。
- **书封组件**：按下 0.95 缩放 + 长按 1.12 弹起接管上下文菜单 + `HOLD_POP_VELOCITY` 速度接力（`BookshelfScreen.kt:3060-3140`；`BookCoverHardcover.kt:170-190`），接近 `matchedGeometryEffect` 手感（开书还有 `BookHeroWindowOverlay` 窗口过渡）。
- **对话框 Host**：`LiquidGlassDialogHost` 对居中/底部卡片有 fade 160–220ms + 弹簧/缩放进出场（`LiquidGlassDialog.kt:238-290`）。
- **减弱动效**：`LocalMotionEnabled`/`MotionPreference` 在 Dock/引导/统计/书封处都做了 `snap()/tween(0)` 分支，合规。

### 6.2 生硬瞬切 / 安卓老式动效 / 缺失的弹簧与触觉

| 位置 | 现状 | iOS 应该是什么 |
|---|---|---|
| `ui/components/LiquidGlassSwitch.kt:103-116` | 非玻璃主题下是 M3 `Switch`（M3 的轨道扩张、拇指尺寸曲线，偏 Google） | iOS 51×31pt 胶囊开关，拇指软弹簧 0.25/1.0，开启/关闭带 `sensoryFeedback(.selection)` |
| `ui/components/LiquidGlassDialog.kt:470-482,511-531` | 对话框 fallback 走独立 `Dialog` + `Surface` 无进出场动画；`LiquidGlassAlertDialog` 直接 M3 `AlertDialog`（Material 缩放/淡入 + 全大写按钮？实际是 M3 文字按钮） | iOS alert 居中卡片 270pt 宽、圆角 14pt、`spring.sheet` 缩放 0.95→1 + 背景模糊压暗；按钮垂直堆叠或并排，取消加粗 |
| `ui/components/AppBottomSheet.kt:42-55` | M3 `ModalBottomSheet`：Material 的底部滑入、`DragHandle` 默认横条、无分档 detent | iOS `.sheet`：顶圆底方、grabber 36×5pt、medium/large detent、可下拉 1:1 跟手、松手按 spring 0.32/0.82 吸附；`presentationDetents` |
| `ui/components/AppDropdownMenu.kt:33-46` | M3 `DropdownMenu`（位置在触发点附近弹出、Material 淡入） | iOS `Menu` / pull-down：从触发控件 morph 出来（`matchedGeometryEffect`），无过冲，250ms 内 |
| `ui/components/ShufangFormControls.kt:412` | 分段控件选中块 `shadow(2.dp)` + 弹簧 `dampingRatio=.8, stiffness=420`（偏硬） | iOS 26 分段胶囊：选中块是 ink 胶囊（不是白块阴影），滑动 spring 0.25–0.35/≈1.0，文字做 `contentTransition` 字重过渡 |
| `ui/home/HomeScreen.kt:407-421` | M3 `TextButton` Ripple | 文字按钮：按下 0.97 缩放 + 70% 透明度，无涟漪 |
| `ui/components/LiquidGlassButton.kt:60-83` / `LiquidGlassIconButton.kt:66-86` | 非玻璃退回 M3 `TextButton`/`IconButton`（Ripple + 48dp 水波） | iOS glass / plain 按钮：按下缩放 + 亮度，无涟漪 |
| 全 App `.clickable`（home 10 / bookshelf 25 / settings 27 / reader 45 / shufang 23 处无 `indication=null`） | 默认 M3 Ripple | iOS 没有涟漪；用 press opacity 0.7 / scale 0.97（已有 `lumiRowClickable`、`shufangPress` 工具却只用在少数控件） |
| `ui/settings/...` 129 处 `Toast.makeText` | 系统 Toast（屏幕底部灰黑胶囊、安卓字体） | iOS 用 `MochiToastHost` 顶部/底部胶囊 + `sensoryFeedback` |
| 设置页行点击（`ShufangRow`） | 看实现应无按压反馈（`ShufangRow` 使用 `.clickable`? 实际 `ShufangRow` 用默认或 `lumiRowClickable`——建议逐个核对） | iOS List row：点击时整行 background 变为 `systemGray4` 0.08–0.12，无 ripple |
| `ui/navigation/MainTabSelection.kt:29-36` | `state.scrollToPage(page)` 先**瞬切**到目标页，再对 `progress` 做 0→1 淡入（两页 crossfade）；切 Tab 时当前页面内容直接消失换成另一页 | iOS TabView 切换是**即时无动画**（系统默认），但如果做动效应是方向性/共享过渡；目前 crossfade 是一种折中，但会在 `scrollToPage` 那一帧「闪空」——得确认是否同时显示 `fromPage`/`toPage`（`visible` derivedStateOf 在 `selection.running` 时包含两页，可能不闪）。建议保留但把 `scrollToPage` 放在两页同时可见的帧内，或直接去掉动画学 iOS 原生 |
| `ui/reader/ThemeSettingsSheet.kt:711-718` | 面板内控件 `LiquidGlassSurface(fallbackColor = controlColor)` 在 `lumi` 下退实色，进出场依赖外层 Sheet 的 Material/旧动画 | Aa 面板应是可拖拽多档 Sheet + 背景实时预览（拖动滑杆实时改正文，已有 `onDragValueChange` 回调，保持） |
| 书封/打开书动画 | `BookHeroWindowOverlay` 开书窗口过渡 + `bookReaderTransition` 已有（`ui/animation/BookReaderSharedTransition.kt` 1,227 行，仅 15% 改动） | 已接近 `matchedGeometryEffect`；但文字/标题淡入和返回手势（edge-swipe back）在阅读器是否可用要真机核对（`ConfigurableNavBack` 有预测性返回，但阅读器旧全屏手势可能拦截边缘滑） |
| 触觉反馈 | 全仓 `performHapticFeedback` 51 处，集中在旧长按/滑杆；新页面里 Dock 官方有，`MochiButton`/设置开关/分段/选择 Tab 切换都没有显式 `HapticFeedback`（`ui/home`、`ui/statistics`、`shufang` 目录里 haptic 相关仅 10 处且基本来自旧组件） | iOS：Tab 切换 selection、开关 toggle、分段切换、长按菜单 impact、拖拽放置，都应 `sensoryFeedback(.selection/.impact)` 或 `MochiHaptics` |

### 6.3 「像不像原生 iPhone / Swift 应用」诚实打分

| 维度 | 分数（10 分制） | 依据 |
|---|---:|---|
| 第一眼「是不是 iPhone 应用」 | **4.0** | 只有 Dock、引导故事、收藏卡片、关于/许可是 iPhone 味；一进书架有文件夹、设置、阅读器立刻掉回 Android/上游 |
| 静态视觉（配色、留白、字体、图层） | **5.5** | 冷灰白/纯白/OLED 底色对了，mochi 卡片对了；但半页上游组件、图标混族、对比度不达标、留白/圆角不一致 |
| 动效与手感（弹簧、Sheet、过场、触觉） | **4.5** | Dock/引导/书封好；全 App Ripple、M3 弹窗/开关/底栏/Toast、缺少 selection haptics |
| 信息架构与渐进式披露（IA） | **4.0** | 导入、笔记、批注、详情、剪藏藏太深；设置/统计/书架裸露多；「收藏」Tab 名不副实；图标风格页失联 |
| 苹果味组件化程度（是否全程用 mochi/SwiftUI 级组件） | **3.0** | `MochiLogView`/`MochiSlider`/`MochiDropdown`/`MochiDialog`/`MochiSwitch`(设置)/`MochiCheckbox` 全没接；Material3 控件仍遍布 |
| 「80% 以上是我们自己的东西」 | **1.5** | 实测 11.2%（宽松 20.5%） |
| **总评** | **4.0 / 10（BLOCK）** | 距离「哇，一股 iOS 的味道诶」还有一次主路径级别的大改：至少把 B1–B10 全部打掉才有资格进入「像 iPhone 应用」的讨论 |

---

## 七、M2 放行前必做清单（按改动量/收益排序，建议直接作为下一轮工单）

1. **P0 · 干掉老安卓组件退路**（约 2–3 天）：`LiquidGlassSwitch→MochiSwitch`、`LiquidGlassAlertDialog/Dialog→MochiDialog/MochiConfirmationDialog`、`AppBottomSheet→MochiSheet`、`AppDropdownMenu→MochiDropdown`、`ShufangSegmentedControl→MochiSegmentedControl`、全量 `Toast→MochiToastHost`；`ShufangTheme` 里把 `LocalIndication` 从宿主 Material 换成 iOS 按压态（或在 `lumi` 主题里 `LocalIndication provides NoIndication` 并给需要的地方补 `shufangPress`）。
2. **P0 · 书架主形态统一**：让 `WordlessBookshelfGrid` 成为「标准网格」的唯一实现（含文件夹存在时、编辑态/拖拽态用同一 `HardcoverBookCover` 组件做选择态），删除/重写旧 `BookGridItem`、`FolderGridItem`、`FolderListItem`、`BookshelfCapsuleHeader` 的手写按钮、`BookshelfFolderSheets`、`BookshelfSearchOverlay`。
3. **P0 · 阅读器换装**：`ReaderScreen` 顶/底栏、`ThemeSettingsSheet`（用 `MochiSheet` + `MochiSlider`/`MochiSegmentedControl`/`MochiSwitch`）、`TtsPlayerPanel`、选字菜单、目录/书签/高亮/笔记/搜索面板、`LocalDictionarySheet` 全部按 `ShufangGlassTokens`（92% 白/94% 深）实底 + mochi 控件重做；返回按钮热区 ≥44dp。
4. **P0 · 删除升级提示**：About 页移除检查更新按钮与更新通道；`MainActivity` 移除 `performStartupUpdateCheck()` 的联网更新检查（如必须保留条款/隐私协议检查，单独只查 policy 不发版本弹窗）；保留 `changelog` 可读。
5. **P0 · 硬编码中文全部资源化**：统计/收藏/日志/主页卡片/Dock/首页等 100+ 条移入 `values-zh-rCN` 等 7 套资源；同步补 `values-en/ja/ko/zh-rTW/HK/MO`。
6. **P0 · 首页细节**：Hero 卡显示真实章节名（或最近读到的进度）；`AmbientGlow` 及 `if (false)` 删除；`TextButton` 换 mochi；`SectionHeader` 去楷体；对比度 token 修正（`ShufangUiTokens.TextSecondary` 至少 `#6B6B70`，`TextTertiary` 至少 `#8E8E93` 用于可交互 `…`）。
7. **P0 · 引导尾页**：用 4 屏故事的最后一屏「开始阅读」直接 `onFinished`（或做一个同风格极简致谢尾页），删掉 `SupportProjectPage`、`WelcomeActionButton` 的 `LocalAppTheme provides "liquid_glass"`、`WelcomeActivity` 的 `liquid_glass` 主题选项。
8. **P1 · 内容从 Dock 下滚过**：各主 Tab 把底部留白改为「Dock 高度 + 安全区」但让列表末项可滚到 Dock 上方（内容延伸进 Dock 区域），使玻璃真的有内容可折射；并把 Dock 下方的 `AppColors.PageBg` 实底改为背景可穿透。
9. **P1 · 统一页头**：收藏、统计改用 `MainTabHeader`（固定 eyebrow 槽 + 标题行），保证 4 Tab 标题同高；顺手统一 26dp 连续圆角与 Lucide 图标族。
10. **P1 · 日志中心 mochi 化 + 色板回归**：浅色 canvas 改 `#F2F2F7`、接 `ShufangTheme.colors`、用 `MochiSwitch`/`MochiSegmentedControl`/`MochiLogView`/`MochiSheet`。
11. **P1 · 清理残留**：旧吉祥物图标 alias/资源/`SHUFANG_CHAN` 枚举；`icon_style` 路由要么接入「显示与外观」要么删除并清理 `AppIconStyleScreen` 手写圆角；`MainActivity` 里 `isLiquidGlass` 死变量、`Theme.kt` 玻璃分支、`haze` 依赖、`LiquidGlassSurface.frostedOverlay` 死分支（改造成不依赖 `liquid_glass` 的实底逻辑）。
12. **P1 · 信息架构调整**：Dock 增加导入圆钮 / 或主页右上加 44pt 玻璃 `+`；笔记/批注入口前置；「收藏」改名「网页剪藏」；书架的编辑/排序/新建文件夹按 IA 章收敛；`…` 对比度提升。
13. **P2 · WiP 占比**：把 §五、§六、§七 的「整页重写清单」排进 M2.1–M3，按行数设门槛（每合并一个 PR 更新占比表）：**目标：`ui/` + `shufang/` 里我们自研/重写行数 ≥ 80%**，当前 11.2%。

---

### 附录 · 复现命令与口径备注
- 克隆：`git clone --depth 1 https://github.com/ook826092-cloud/shufang-reader.git /workspace/scratch/shufang-audit-a` → HEAD `ef5a2de`。
- 上游 tarball：`https://codeload.github.com/huangder/Lumi_Books/tar.gz/b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`（`UPSTREAM.md` 记录），包名归一后 `git diff --no-index --ignore-cr-at-eol --numstat`。
- 对比度按 WCAG 2.x 相对亮度公式计算：`#8E8E93` on `#FFFFFF` = 3.26:1，on `#F2F2F7` = 2.92:1；`#C7C7CC` on `#FFFFFF` = 1.68:1，on `#F2F2F7` = 1.51:1。
- 所有行号基于 `ef5a2de` 的只读克隆；`LiquidGlassCapability.kt:36-37` 的 `normalizeShufangAppTheme` 是整个审计里最关键的一条背景事实：**除 `material3` 外，所有页面 `LocalAppTheme.current` 都是 `"lumi"`**，因此全仓所有 `LocalAppTheme.current == "liquid_glass"` 分支（约 60 处）都是死分支，`LiquidGlass*` 组件全部落到 Material/纯色 fallback。

---

## 八、过度卡片化列表排查（「苹果的列表只有一条横线隔开」）

> 用户原话：「发现苹果的列表更多，只有一条横线给它隔开，感觉那种更高级诶。」
> Apple 写法（本地 `apple/DESIGN.md §5 Grouped list` + 3 张参考图 1/2）：**一组内容只有一张圆角白卡（或纯白通底），行与行之间只用 0.5dp 细线（`#E5E5EA`）分隔，细线从文字列起缩进（避开图标/封面），右侧不留黑缝；不逐行套圆角框、不加行边框、不加行阴影、不在行间拉大灰缝**。

### 8.1 必须回归「纯白通底 / 单一分组白卡 + 左缩进 0.5dp 细线」的页面清单

| 页面 / 组件 | 现状（证据） | 为什么错 | 应改成 |
|---|---|---|---|
| **书架列表模式 / 搜索结果** `BookshelfSearchResultCard` | 每条 = 20dp 圆角白卡 + 0.5dp 边框 + `heightIn(min=112.dp)`，列表项间 `spacedBy(12.dp)`（`ui/bookshelf/BookshelfSearchOverlay.kt:664-700`；`BookshelfScreen.kt:1835`） | 每本书一张「卡片」，行高 112dp 是 iOS 44–56pt 列表行的两倍；大灰缝把列表切碎 | 一个大白底容器（`#FFFFFF`）内通排列表行（行高 64–76dp），封面 48×68dp、文字列起 0.5dp `#E5E5EA` 细线，行与行无间隙、无外边框；选中态才加整行浅填充 |
| **书架文件夹列表** `FolderListItem` | 每个文件夹 20dp 圆角白卡 + 0.5dp 边框 + 112dp 高（`BookshelfScreen.kt:3343-3380`），且**没有尾部 `>` 或右侧数量** | 既是卡片堆叠，又缺少 iOS 文件列表的「可进入」提示 | 与书籍行同一白底列表：左侧 48dp 文件夹封套、标题 17sp、行尾 `N 本` 13sp 次要字 + 细 `chevron.right`，底部 0.5dp 细线缩进到文字列（对照参考图 2） |
| **文件夹移动 / 重定位 Sheet** `FolderDestinationRow` | 每行 16dp 圆角 + 0.5dp 边框的卡（`ui/bookshelf/BookshelfFolderSheets.kt:643-655`），`LazyColumn spacedBy(8.dp)`（`:381-386,518-523`） | Sheet 内的文件夹列表应像 iOS 文件夹选择器：一张白卡 + 细线 | 单一白卡 + `GroupedRowDivider` 缩进；行高 52dp；当前层 `checkmark` 放右侧 |
| **书架搜索/筛选行内“新建分类文件夹”** | 52dp 灰底 (`AppColors.BgGray`) + 16dp 圆角 + 0.5dp 边框卡片（`BookshelfFolderSheets.kt:360-375,506-512`） | 与两个 Sheet 的其他行材质不统一（一张灰卡 + 一堆白卡） | 归入同一白卡第一行，或纯文字动作行 |
| **双日志中心·请求日志 / 应用报错列表** `RequestLogRow` / 错误行 | 每条 14dp 圆角白卡 + 0.5dp 边框（`shufang/feature/diagnostics/LogListSection.kt:205-216,320-331`），`spacedBy(8.dp)`（`:179-183,290-294`） | 日志是纯浏览列表，逐条卡片 + 8dp 灰缝非常「安卓卡片流」 | 整页纯白底（浅色应为 `#F2F2F7` 画布上的一张纯白列表卡），行间 0.5dp 细线缩进 12dp，行高 56dp（展开详情内联在行下），日期分组标题仅作灰字小标 |
| **双日志·日志设置 Sheet** `SettingToggleCard` / `SettingChoiceCard` | 每个设置项一张 14dp 圆角 + 0.5dp 边框卡（`LogCenterPalette.kt:176-234`），`spacedBy(10.dp)`（`LogSettingsSheet.kt:109-140`） | Sheet 里 4 个设置项应当是一张分组卡 + 细线 | 一张白卡 → 4 行 + 3 条 0.5dp 细线，行高 ≥52dp |
| **笔记 / 书签 / 高亮列表** `BookNotesScreen` `HighlightNoteItem` / `BookmarkItem` | 每条 = `shufangCardSurface` 卡片 + **1dp** 边框（`AppColors.TextSecondary.copy(alpha=0.24f)`）+ 8dp 间距（`ui/bookshelf/BookNotesScreen.kt:497,544,565-590`） | ① 逐条卡片 + 灰缝；② 边框是 **1dp**，全 App 其它卡片是 0.5dp，粗细不统一；③ 卡片半径 12dp 与其它 18–26dp 混用 | 按日期/书分组一张白卡，单条内边距 16dp、0.5dp 细线；若保留摘录块，用内嵌 `#F2F2F7` 色块（无边框无圆角阴影） |
| **批注流** `AnnotationFeedScreen` | `LazyColumn spacedBy(AppSpace.sm)` + `HighlightNoteItem` 卡片（`ui/bookshelf/AnnotationFeedScreen.kt:347-360`） | 同上 | 同上；日期分组头部（`DayHeader` 13sp）保留 |
| **书籍详情页** `BookDetailsActivity` | `LazyColumn spacedBy(AppSpace.md=16.dp)`，每段一个 18dp `LiquidGlassSurface` 卡（`:349,460,470,532`）；`InfoCard` 中 `DetailRow` 仅 `padding(vertical = 14.dp)`，**行间完全无分隔线**（`:676-720`）；`MetricGrid` 也是单独一张卡 | ① 段间 16dp 灰缝偏大；② 同一张卡里 8 个 `DetailRow` 一条线都没有 → 信息糊成一片；③ 仍是旧 `LiquidGlassSurface` 壳 | 段间距 12dp；`InfoCard` 内每行加 0.5dp 细线（左缩进 16dp）；行高 52dp；详情页整体纳入 M2.1 重写 |
| **统计·阅读最多的书 / 批注与书签** | 卡片内列表行只有 `padding(vertical = 8.dp)`，无细线（`ui/statistics/StatisticsScreen.kt:480-517,536-556`） | 卡片里的多行列表缺分隔线，排名 1–5 挤在一起 | 行间 0.5dp 细线（左缩进 24dp，避开序号列），行高 56dp |
| **设置分组卡**（整体结构正确，但细线位置错） | `GroupedCard` 18dp 圆角白卡 + 0.5dp 外边框（`ui/components/GroupedList.kt:39-53`），行间 `GroupedRowDivider(startInset = AppSpace.md = 16.dp)`（`:74-82`） | 带 `SettingsIconTile` 的行，文字列从 `16 + 30 + 14 = 60dp` 开始（`ShufangFormControls.kt:113-121`、`GroupedList.kt:104-110`），细线却从 16dp 开始 → **缩进错 44dp**，一眼看出是手写对齐而不是系统原生 | 给 `GroupedRowDivider` 增加 `leadingInset`：有 30dp 图标行传 `16+30+14=60dp`，纯文字行传 16dp；无图标行保持 16dp；所有分隔线用 0.5dp `#E5E5EA`（已有 `AppColors.Divider`），统一不放右侧缩进（iOS inset grouped 线一直画到卡片右缘） |
| **设置首页头像卡 + 授权文件夹行 + 两个分组** | 头像卡单独一张 18dp 卡 + 16dp 卡片间距，随后还有独立 `AuthorizedFolders` 行、两个 `CategoryItem` 分组（`SettingsScreen.kt:160-296`） | 顶部「个人资料卡」与下方分组各是独立卡可以，但头像圆框用 **1dp**（`:196-198`）而卡片是 0.5dp；头像卡与下方嗅缝 `AppSpace.lg=24dp` 偏大 | 头像卡与第一组间距 16dp；圆框改 0.5dp；头像卡改为 iOS「大标题 + 头像/昵称」不带独立圆角卡（参考图 3 顶部干净标题栏） |
| **收藏 Tab** | 「网页收藏」是一列 26dp 圆角 + 0.5dp 边框的 `WebBookmarkCard`，12dp 间距（`WebBookmarksScreen.kt:108,286-333`；`WebBookmarkCard.kt:109-120`） | 半卡片化 + 单列大卡；与参考图 3 的 2 列卡片墙不同（见第九章） | 2 列卡片墙（#F2F2F7 画布、无边框无阴影、圆角 12–16dp、卡片间距 10–12dp）；如需列表模式，用纯白通底 + 0.5dp 细线 |
| **首页空书库 `ImportHint` / 阅读目标卡** | 20dp/26dp 白卡 + 0.5dp 边框，卡内又有黑胶囊按钮（`HomeScreen.kt:535-585`；`ShufangHomeCards.kt:330-410`） | 单张卡可以，但卡片内部再套一个全宽黑按钮，层级太多 | 空态直接 1 张白卡：图标 + 说明 + 一枚 `MochiButton Tonal`；目标卡做紧凑行卡（环 + 数值），点入 Sheet 设目标 |
| **文件夹/所选书计数条** `BookshelfFolderSheets.kt:140-170`（存储选择 radio 组） | `spacedBy(4.dp)` + 每行 16dp 圆角 + 0.5dp 边框（`:146-148`） | 同上 | 单选组一张白卡 + 细线；`MochiRadioButton` |
| **导入 Sheet** `ImportBooksSheet`（上游 1,149 行） | 仍大量卡片 + 圆角 + CircleShape 边框（`:635-660,817`） | 上游旧式；且条目间 `spacedBy(12.dp)` | 待重写，按单卡分组 + 细线 |
| **远程书架 / OPDS / WebDAV 列表** `RemoteLibrary*`（旧） | 旧卡片/渐变类型图标（`RemoteLibraryComponents.kt:110-115`、`ImportBooksSheet.kt:1119-1123` 有类型渐变封面） | 已是旧页，未纳入 M2 | M3 阶段统一 |

### 8.2 统一规格（建议写进 `docs/design.md` 供开发照做）
1. **单一分组卡**：圆角 `26.dp` 连续（`MochiRoundedRectangle(26.dp)`）或 iOS 经典 `10–12.dp`；底 `#FFFFFF`（深色 `#1C1C1E`）；0.5dp 外描边 `#E5E5EA`（可选）；**无外阴影**（至多 `shadow(black 0.05, r 18, y 8)`，设计稿里基本等于无）。
2. **行**：最小高 52dp（纯文字）/ 64–76dp（带封面或双行）；左右 16dp；主字 17sp regular（当前 `AppType.Body=16.sp` 差 1pt，见第十章）；副字 13sp `#6B6B70`。
3. **分隔线**：`0.5.dp`、`#E5E5EA`、左缩进 = 文字列起点（图标行 16+30+14=60dp；纯文字行 16dp），右端到卡片边（0pt）；**行间不留灰缝**（`spacedBy(0.dp)`）。
4. **分组间**：`spacedBy(16.dp)`（当前多处 24dp/16dp 混用）；分组标题 13sp `#6B6B70`，左缩进 `16+16=32dp`。
5. **例外**：只有可拖拽排序的卡片墙、数据可视化卡、首页主卡允许独立卡片；列表一律回归行 + 细线。

---

## 九、对照用户 3 张 iOS 参考图的逐项差距

参考图：`attachments/2026-12-21/1000129098-69c73f469bc84dfdb0423611f737b808.jpg`（App Store Sheet）、`...097-38bd59cf1a56400b967f770b01accdef.jpg`（GitHub 仓库文件列表）、`...096-8eca4136fb474baf8bd98afb0715e239.jpg`（2 列收藏夹卡片墙）。

### 9.1 参考图 1（顶圆底方 Sheet + 圆返回/关闭钮 + 胶囊分段 + 淡灰搜索胶囊 + 纯白无框行 + 淡蓝灰「打开」胶囊）vs 我们的 Sheet 与列表

| 参考图做法 | 我们 `ef5a2de` 的对应物 | 差距（必改建议） |
|---|---|---|
| 顶圆底方白底 Sheet，顶角大（≈ 28–32pt）且整块纯白无分割线 | `MochiSheet` 本身正确（`ReadingGoalSheet`、`WebBookmarksScreen` 添加链接、`LogCenter` 日志设置都用它）；但 **大多数二级 Sheet 仍是 `AppBottomSheet`→M3 `ModalBottomSheet`**（`AppBottomSheet.kt:42-55`）或 `LiquidGlassDialog`（`BookshelfFolderSheets.kt:106,235,363,648`） | 全 App Sheet 统一改用 `MochiSheet`（含 `SheetDetent.Medium/Large`、顶部 grabber），不再出现 M3 底部栏 |
| 顶部左右各一个 **44pt 圆钮**：白底 + 0.5–1pt 浅灰描边（不是纯白隐形、不是黑字无底），标题 **居中** 17sp semibold | `MochiSheetHeader` 已居中；但 `BookshelfFolderSheets` 用 `AppSheetHeader`（旧），`BookshelfSearchOverlay` 无 header，`LogCenter` 顶栏是 `IconCircleButton` **44dp 透明可点圆（无底、无描边）**（`LogCenterPalette.kt:137-148`；`LogCenterScreen.kt:243-265`） | LogCenter 返回/刷新/设置三个圆钮补白底 + 0.5dp 描边；文件夹 Sheet 换 `MochiSheetHeader` + `MochiBarIconButton` |
| 胶囊分段控件：浅灰轨道 + 选中白色胶囊 + 轻阴影；文字 15sp medium | 设置「显示与外观」主题用了 `MochiSegmentedControl`（对）；但 **日志中心三段/两段是手搓**（`LogListSection.kt:36-77`）、`ShufangSegmentedControl` 仍在 9 处（含更新通道、图标外观、字体）；收藏没有分段 | 全部换 `MochiSegmentedControl`；收藏页可增加「全部 / 离线 / 最近」分段（对齐参考图 3） |
| 淡灰搜索胶囊（`#F2F2F7` 底、圆角全胶囊、放大镜 + 占位 17sp 灰字 + 右侧麦克风），**紧贴分段控件下方** | `MochiSearchBar` 已有，但 `WebBookmarksScreen` 放在标题下第一项、没有分段；书架搜索是自绘假胶囊（不可输入）；设置搜索在顶栏 | 搜索统一 `MochiSearchBar`，固定在分段控件下方；`MochiSearchBar` 若有尾按钮（清空/语音）补上 |
| 列表行：**纯白通底、无卡片框**；48–54pt 图标圆角 12pt；主标题 17sp regular/medium；副标题 13sp 灰；**0.5pt 内缩细线从文字列开始** | 搜书/文件夹/日志/笔记全是逐行 112dp 卡片（见第八章）；细线 `GroupedRowDivider` 从 16dp 起而非文字列（`GroupedList.kt:74-82`） | 按第八章表逐页改；细线缩进对齐文字列 |
| 右侧动作是**淡蓝灰胶囊**（`#F2F2F7` 底、`#007AFF` 文字、44×28pt、全胶囊），而非纯色黑/蓝实心块 | 收藏「添加链接」是 `MochiButton Tonal`（OK），但行内动作（书籍「继续阅读」、目标卡「继续阅读」）是**全宽纯黑实心胶囊**（`ShufangHomeCards.kt:405-440`）；书详情/设置多行用纯文字按钮 | 行级动作改次胶囊；全屏唯一黑胶囊保留给「继续阅读」主行动（符合参考图克制比例） |
| 分组间靠 16pt 留白 + 细线，不靠一张张圆角卡 | 设置分组已经是一张张卡（对），但其他列表是卡片墙 | 同上 |
| Sheet 内部横向边距 16–20pt，搜索胶囊左右留有 16pt | `WebBookmarksScreen` 搜索框 `fillMaxWidth()` 外由 LazyColumn `PaddingValues(start=20,end=20)` 包着（对）；`MochiSheetContent` 内边距检查（`OssLicensesScreen.kt:350` 12dp 间距） | 统一 Sheet 内边距 20pt，列表卡片贴边距 16pt |

### 9.2 参考图 2（GitHub 仓库文件列表：圆返回钮 + 三段胶囊 + 淡灰筛选框 + 干净行 + 右侧灰字与细箭头）vs 我们的书架/文件夹/列表页

| 参考图做法 | 我们的对应物 | 差距 |
|---|---|---|
| 顶栏：左圆返回钮（白底描边）+ 居中标题 17sp semibold，无右上大按钮堆叠 | 书架顶栏是 `MainTabHeader`（大标题 32sp + 右铅笔 + 右… 两个 36dp 钮，`BookshelfScreen.kt:2190-2430,2224`）；子文件夹时标题变成 `书架 > A > B` 横滚（`:2199`） | 子文件夹页应切换为**居中导航栏**（返回圆钮 + 当前文件夹名 + 右侧 `…`），大标题只在根目录出现；文件夹路径不再用 `" > "` 文本，改 `‹` 返回 + 单行末级标题，`BookshelfScreen.kt:2199` 删掉 |
| 三段胶囊「README / 源码 / 动态」放在标题正下方，全宽等分 | `BookshelfCapsuleHeader` 第二行是「假搜索框 + 筛选胶囊」两件套（`BookshelfScreen.kt:2560-2610`），筛选藏在弹出菜单里；没有分段 | 抽屉式筛选不清爽：书架第二行改为「搜索胶囊（可点开） + 分段（全部/在读/读完/收藏）」或直接去掉筛选胶囊 |
| 极淡灰筛选条「筛选本层文件」单独一行、圆角 10pt、灰字，不抢眼 | 我们没有「本层筛选」；搜索是假胶囊 + 放大镜在右（`BookshelfSearchOverlay.kt:124-182`） | 若保留搜索启动器，用 `MochiSearchBar` 只读态（放大镜左置、无边框、`#F2F2F7` 底） |
| 行：左 24–28pt 图标（蓝色文件夹/文件线稿）+ 17sp 名称；右侧灰字「21 项 / 25 字节」+ 细 `chevron.right`；行高 44–48pt；**0.5pt 细线从图标后（文字列）起** | `FolderListItem` 112dp 卡、68×94dp 封面缩略图、无尾部计数/箭头（`BookshelfScreen.kt:3343-3415`）；`BookshelfSearchResultCard` 同样 112dp 无箭头、无右侧次要信息（`BookshelfSearchOverlay.kt:664-760`） | 文件夹/列表行改 52–56dp 行：左 28dp 文件夹 glyph，右 `N 本` + 细 `chevron.right`；有封面缩略图时最多 44×60dp；细线缩进到文字列 |
| 子目录页大标题消失，只保留导航栏（减少层级噪音） | 我们子文件夹仍是 32sp 大标题 + 横滚面包屑（`BookshelfScreen.kt:2190-2228`） | 按行 1 建议做 |
| 空/次级信息用 13sp 灰字对齐右侧，不另外做胶囊按钮 | 书架计数是 eyebrow 一行（`MainTabHeader` 的 eyebrow 槽，对），但行尾没有次要信息 | 行尾补 `N 本 / 3%` 等灰字，字号 13sp、颜色 `#6B6B70`（不是 `#8E8E93`） |
| 整页白底、无分组卡片、无阴影 | 书架网格无卡片（对），但列表/搜索是卡片流（见第八章） | 逐页改 |

### 9.3 参考图 3（2 列大封面卡片「收藏夹」：顶部胶囊分段 + 封面图 + 标题 2 行 + 左下 favicon/来源 + 右下红心/空心心）vs 我们的「收藏」Tab

| 参考图做法 | 我们 `ef5a2de` 的对应物 | 差距（必改建议） |
|---|---|---|
| 顶部固定导航栏：左菜单/返回、居中标题「收藏夹」17sp semibold、右放大镜；没有 32sp 大标题 | `WebBookmarksScreen` 自己写 32sp 大标题「收藏」+ 右「添加链接」胶囊（`WebBookmarksScreen.kt:113-150`），不是 iOS 导航栏 | 改为 17sp 居中标题（或改用 `MainTabHeader` 与其它 Tab 统一）；放大镜=`MochiSearchBar` 触发，右上改为小圆钮 `…` |
| 标题下**全宽胶囊分段**（收藏 / 喜欢 / GitHub Star） | 没有分段控件 | 增加 `MochiSegmentedControl`：「全部 / 离线 / 最近」，并让「离线」筛选出已剪藏文章的书 |
| **2 列卡片墙**：每张卡 = 顶部 16:10 大图 + 下方白色文字区（标题 2 行 15sp semibold + 底部 favicon 14pt & 域名 12sp 灰 + 右下心形 20pt），卡片圆角 12–16pt，**无边框无阴影**，卡片间距约 10–12dp，画布 `#F2F2F7` | 单列横向卡：左文字（标题 2 行 + 摘要 2 行 + 域名）+ 右 84dp 缩略图，26dp 圆角 + 0.5dp 边框 + 12dp 间距（`WebBookmarkCard.kt:109-188`；`WebBookmarksScreen.kt:108,286-333`） | 首屏改 2 列 `LazyVerticalGrid`（GridCells.Fixed(2)，间距 12dp，横向 padding 16dp）；卡片去边框去阴影，圆角 14dp；缩略图置顶 16:10；标题在图上白底区；底部 favicon+域名居左、收藏心形居右；点击整卡用 `MochiBrowserSheet` 打开 |
| 心形：已收藏＝实心红 `#FF3B30`，未收藏＝细线空心灰；点击即切换（乐观更新） | 没有「喜欢/收藏」开关，只有 `MochiContextMenu` 的删除（`WebBookmarksScreen.kt:298-315`） | 卡片右下加心形按钮（`MochiButtonStyle` 图标），写入 `WebBookmarkEntity.favorite` 字段（若无字段先在 M2.1 加列）；不要把它藏在长按菜单里 |
| 卡片标题最多 2 行，不显示长摘要；来源域名一行小字 | 我们的卡片显示摘要 2 行（有图时）+ 域名（`WebBookmarkCard.kt:127-147`） | 2 列模式下省略摘要（仅在点开详情/长按预览时显示） |
| 底部标签栏：中间大 `+` 圆钮（44pt 红/黑胶囊）+ 四 Tab | 我们的 Dock 是 4 Tab + 右侧搜索圆钮，没有中间 `+`（符合我们自己的产品设计，不必照搬）；但「收藏」Tab 名易误解（见 §5.3） | Dock 保留；「收藏」Tab 改名「剪藏/网页」；导入/新增可用 Dock 的 `+`（与 §5.1 一致） |
| 封面图用 `AsyncImage Crossfade`，失败时显示灰底占位（不显示蓝字） | 我们的缩略图失败显示域名首字母（`WebBookmarkCard.kt:163-176`）—— 这点保留，好于参考图 | 保留 |

---

## 十、鸡蛋里挑骨头清单（1dp 级 / 文案级 / 转场级 / 多余点击）

> 用户要求：「像鸡蛋里挑骨头一样……哪怕是一丝丝的不合理，都得给他挑出来」。以下按文件行号列出全部能定性为「不合理」的小点，宁严勿松。**

### 10.1 热区 < 44dp（Apple HIG 最小 44×44pt）
1. 统计页周期「上一周期 / 下一周期」按钮 `MochiIconButton(size = 38.dp)`：`ui/statistics/StatisticsScreen.kt:216,247`（38dp，差 6dp）。
2. 书架大标题行「编辑铅笔」「更多」按钮 `BookshelfTitleActionSize = 36.dp`：`ui/bookshelf/BookshelfScreen.kt:2224-2225,2528-2529`（36dp，差 8dp）；`BookshelfHeaderActions` 同样 36dp（`:2407-2408`）。
3. 阅读器顶栏返回/听书/书签/更多：`requiredSize(sideRailItemSize ?: DpSize(36.dp, 36.dp))`（`ui/reader/ReaderScreen.kt:7796`）——36dp，且左 padding 28dp（`:7679`）把拇指最难够的左上角又往中间推。
4. 关于页「检查更新」胶囊：文字行 + `padding(horizontal = 18.dp, vertical = 8.dp)`（`ui/settings/SettingsDetailScreens.kt:2224-2234`）→ 实际高约 30dp，<44dp。
5. 书架封面下的 `…` 有 44dp 热区（`BookCoverHardcover.kt:491-500`，对），但同行的进度文字不可点；书封本身触控区 = 封面（对）。
6. 收藏卡片长按菜单无 `…` 可见按钮，触控目标只有整卡（OK）但无长按提示（iOS 长按菜单也不带提示，可接受）。
7. `LogCenter` 顶栏 `IconCircleButton` 是 44dp（对），但其内部没有背景/描边（见 §9.1），视觉上像 20dp 图标。

### 10.2 间距 / 圆角 / 线宽 / 阴影 的 1dp 级不一致
8. **细线缩进错 44dp**：`GroupedRowDivider(startInset = AppSpace.md)` 默认 16dp（`ui/components/GroupedList.kt:74-82`），而带 30dp 图标块的行文字列在 16+30+14=60dp（`ShufangFormControls.kt:113-121`）→ 每条细线都长错一截。
9. **线宽混用**：卡片描边 0.5dp（`GroupedList.kt:49`、`WebBookmarkCard.kt:113`），但笔记卡是 1dp（`BookNotesScreen.kt:585`）、设置头像圆框 1dp（`SettingsScreen.kt:196-198`）、图标样式选中框 2dp（`AppIconStyleScreen.kt:180`）→ 全 App 应统一 0.5dp 细线，选中态才 2dp。
10. **圆角混用**：`AppRadius.lg = 18dp` 设置卡（`GroupedList.kt:44`）；收藏搜索卡 20dp（`WebBookmarksScreen.kt:66`）；统计卡 20dp（`StatisticsScreen.kt:102`）；OG 卡 26dp（`WebBookmarkCard.kt:50`）；笔记卡 12dp（`BookNotesScreen.kt:574`）；书架行卡 20dp、文件夹 20dp（`BookshelfScreen.kt:3348`）→ 建议统一 token：列表卡 12dp（或 26dp 连续）、内嵌块 10–12dp、胶囊全圆。
11. **行高过胖**：`BookshelfSearchResultCard` / `FolderListItem` 最小高 112dp（`BookshelfSearchOverlay.kt:682`、`BookshelfScreen.kt:3352`）——iOS 列表行 52–76dp；`ShufangRowMinHeight = 52.dp` 对，但 `BookDetails` `DetailRow` 用 `vertical=14.dp` 无最小高（`BookDetailsActivity.kt:685`）。
12. **阴影偏重**：关于页图标 `shadow(10.dp, ambient/spot = CardShadow)`（`SettingsDetailScreens.kt:2206`）——Apple「关于本机」图标完全无投影；笔记页 FAB `shadow(elevation=8.dp, black 0.14/0.18)`（`BookNotesScreen.kt:791-800`）太黑太重；`insightsCardSurface` 10dp（`InsightsDesign.kt:228`）；`ShufangSegmentedTrack` 2dp（`ShufangFormControls.kt:412`）。
13. **卡片背景不是纯白/纯冷灰**：`GoalCardLight = #FAFAFC`（`BookCoverHardcover.kt:94`）在 `#F2F2F7` 画布上是一块「偏蓝灰的假白」，与旁边纯白 `RecentlyReadCompactCard` 不是同一色温。
14. **图标尺寸不统一**：Dock Lucide 20dp（`ShufangBottomDock.kt:102`）；书封 `…` 18dp（`BookCoverHardcover.kt:517`）；顶栏返回/听书 18dp（`ReaderScreen.kt:7804`）；设置 `ShufangRow` 22dp（`ShufangFormControls.kt:118`）；统计 `MochiIconButton` 17dp（`StatisticsScreen.kt:219`）；首页导入图标 26dp（`HomeScreen.kt:553`）→ 应统一 SF Symbol 等价的 17pt（行内）/20pt（工具栏）两档。
15. **导航/内容左右边距不一致**：`AppSpace.lg = 24.dp` 用于首页卡片与设置卡片（`GroupedList.kt:42`），但收藏/统计用 20dp（`WebBookmarksScreen.kt:107`、`StatisticsScreen.kt:157`）——DESIGN.md 建议卡片 16pt、自由文字 20pt；三套（24/20/16）并存。
16. **首页 Hero 卡与目标卡圆角/内边距不同**：Hero `MochiRoundedRectangle(26.dp)` + 20dp 内边距（`ShufangHomeCards.kt:54,270`），目标卡也是 26dp 但内边距 18dp（`:369`）——并排时视觉重心不同。
17. **Dock 选中块颜色文档/实现不一致**：注释写 `#E5E5EA`，代码 `0xFFD1D1D6`（`ShufangBottomDock.kt:80-86`）。
18. **Dock 默认 Tab 列表 3 个、运行时 4 个**（`ShufangBottomDock.kt:125` vs `NavGraph.kt:2069-2090`）。
19. **首页底部 `96.dp` vs 统计/收藏 `140.dp`** 的留白不一致（`HomeScreen.kt:186`、`StatisticsScreen.kt:160`、`WebBookmarksScreen.kt:108`）。
20. **关于页版本号用 Subhead（15sp）**（`SettingsDetailScreens.kt:2216-2221`）——Apple 关于本机版本号用 13pt 次要灰；26sp 应用名 + 15sp 版本差太大。
21. **`AppType.Body = 16.sp`** 而 HIG 默认正文 17pt（`AppTokens.kt:187`），`AppType.Caption = 12.sp` 而 HIG 最小舒适 13pt（`:191`）——全 App 列表行细看偏小一档。
22. **首页 Hero 卡标题行高 27.6sp / 23sp**（`ShufangHomeCards.kt:216-224`）——23sp 对 26dp 圆角卡是合适，但 27.6sp 行高对 1 行标题无意义，多行时又会挤。
23. **`FloatingTabBar.kt:359` 浅蓝底色 `#EAF6FF`**——横屏侧栏仍留着上游的淡蓝高亮，不是 Apple 蓝/墨色。
24. **`SwipeRevealItem.kt:195` 删除动作 `#E53935`**（Material red 600），与全 App `#FF3B30` iOS red 不同。
25. **`HighlightRulesSheet.kt:144-146,730-734,826`** 仍用 Google Material 调色板（`#E53935`、`#EF6C00`、`#1976D2`…）——个人高亮色盘可保留，但 UI 控件（删除/警示）不应混用 Material 色。
26. **`LogCenterPalette.kt:96,118`** `scrim = 0x47000000` / dark `0x8C000000` 与其它页面 `Color.Black.copy(alpha=0.20f)` 不一致。

### 10.3 中文文案 / 排版 / 字距
27. **CJK 负字距**：`ShufangTheme.shufangTextStyles` 给所有中文样式加了负字距（titleLarge −0.35sp、titleMedium −0.25sp、bodyLarge −0.1sp…，`shufang/design/ShufangTheme.kt:297-329`），`MainTabTitle` `letterSpacing = (-0.4).sp`（`MainTabHeader.kt:58`）、Hero 卡却用正字距 `0.2.sp`（`ShufangHomeCards.kt:224-226`）——本地 `apple/DESIGN.md §3` 明言「**Keep CJK tracking at 0 / Never letter-space Chinese**」。应仅对拉丁字符生效或在中文语料上归零。
28. **楷体残留**：`SectionHeader` 用 `resolveAppFontFamily(if (expressive) SansSerif else KaiTi)`（`HomeScreen.kt:592-601`）；`resolveAppFontFamily` 在 `globalFontMode=default` 时返回传入的 `KaiTi`（`AppTokens.kt:92-104`）。主界面默认会出霞鹜文楷，与 DESIGN.md「No Kaiti」冲突。
29. **首页阅读目标卡副标题带重复空格/「连续阅读 N 天」缺资源**：`text = "连续阅读 " + stringResource(R.string.streak_days, ...)`（`HomeScreen.kt:392-395`）——中英混拼 + 字符串拼接，其它语言会冒出空格错位。
30. **Hero 卡占位文案「继续上次位置」`（`HomeScreen.kt:316`）——不是章节名，也不是书名，一眼假。
31. **「已读 ${percent}%」与「约 N 小时读完」硬编码在 Composable 内**（`ShufangHomeCards.kt:203-212`）→ 未走资源。
32. **`recentBookSubtitle` 硬编码「已读完」「已读 %」「M月d日」**（`HomeScreen.kt:671-682`）。
33. **「统计数据」 vs「统计」**：`MainTabTitle` 用 `R.string.stats_title`（「统计」），但首页 TextButton 用 `R.string.statistics_title + " ›"`（`HomeScreen.kt:415-420`）拼接 `›` 字符而非 chevron，且两个字符串可能不一致。
34. **「收藏」Tab 名不副实**（内容是网页收藏，与书籍收藏混淆）——见 §5.3。
35. **「查看全部批注」/「批注与书签」**：`StatisticsScreen.kt:536-553` 里「高亮/下划线/笔记/书签」四个计数并排 `Arrangement.SpaceBetween` 无单位/无高亮色块；普通用户分不清「高亮」与「下划线」的区别。
36. **「继续阅读」按钮与「继续上次位置」两处动词同义反复**：`ShufangHomeCards.kt:405-425` + `HomeScreen.kt:316`。
37. **「阅读与听书构成」环形图例文案「阅读」「听书」用 `AppleBlue`/`IndigoAccent` 圆点**，但 `CompositionLegend` 文字 13sp 灰（`StatisticsScreen.kt:586-601`）——Apple Charts 的图例文字是 label 色 13pt，不该全灰。
38. **「在必应搜索「…」」** 里 `「」` 与书名号混用（`WebBookmarksScreen.kt:213`），全 App 又有 `《》`（书架/卡片）——书名用《》、搜索词用「」可，但这行「使用内置浏览器打开 Bing」中英文混排（Bing 应叫「必应」，与上行一致）。
39. **`ShufangBottomDock` 文案「搜索书名、作者」**（`NavGraph.kt:2116`）——只搜书架，不搜收藏/正文；提示范围误导。
40. **设置「显示与外观」里主题选项硬编码「随身书房 · 冷灰白」「Material You」**（`SettingsDetailScreens.kt:1067-1068`），而其它行全走资源——切英文后这行是中文。
41. **「赞助」「反馈」用 Pink/Red 图标底色**（`SettingsScreen.kt:285-292`）——Apple 红只表示 destructive/error。
42. **`LogCenterScreen.kt:43-47` 枚举 `LogCenterTab.label` 中文硬编码在枚举构造里**——切语言函数拿不到资源。
43. **`WelcomeFeatureStories.kt:950` 固定英文「EPUB · PDF · FB2 · Markdown」**、`:1123` 固定「example.com」——插画可接受，但若做多语言最好用资源。
44. **`WelcomeScreen` 上游文案「喜欢 随身书房？」里有多余空格**（`res/values/strings.xml:719`）——「喜欢 随身书房？」中间那个空格在中文里刺眼（应为「喜欢随身书房？」或「喜欢随身书房 吗？」）。
45. **「已是最新版本」Toast 文案**（`res/values/strings.xml:260`：「目前已是最新版本」）——「目前」多余，且这句话本身就不该出现（B4）。
46. **`HomeScreen.kt:316` 硬编码「继续上次位置」**、`:392` 硬编码「连续阅读」——同 #29/#30。

### 10.4 转场 / 动画 / 多余点击的小毛病
47. **×2 多余点击：切 Tab 后再点一次当前 Tab**：`MochiTabBar` 有 `onReselect` 回调（mochi `MochiTabBar.kt` 参数），但 `ShufangBottomDock` 未接线，也没有把 `onReselect` 传出来（`ShufangBottomDock.kt:164-176`）——iOS 惯例再点当前 Tab 滚回顶部，现在没有任何反应（且 `HomeScreen` 已有 `listState`，接起来是 5 行代码）。
48. **切 Tab 的 crossfade 不跟手**：`MainTabSelection.select` 先 `state.scrollToPage(page)` 再动画 `progress`（`MainTabSelection.kt:27-36`）——点击后页面内容在 1 帧内瞬移，只是透明度补动画；要么像 iOS 直接切（无动画），要么与 `MainTabMotion` 的速度接力联动（它已存在但仅用于滑动/入场）。
49. **Dock 搜索提交强制 `selectTab(1)`**（`NavGraph.kt:2109-2115`）——在收藏 Tab 点搜索回车会先跳到书架再打开遮罩，多一次整页切换；且 `Dock` 搜索框 placeholder 只写书名作者。
50. **筛选胶囊点开是居中浮层而非从锚点 morph**（`BookshelfScreen.kt:2580-2600` 使用 `LiquidGlassMenuSpec`）；`LiquidGlassMenuHost` 在 `lumi` 下退化为普通 `Popup` 样式，没有 `matchedGeometry` 那种从按钮长出来的 morph。
51. **编辑态切换有材料闪变**：书架点「编辑」后，网格立刻从 `WordlessBookshelfGrid`（4dp 圆角/164:236/无字）换成旧 `BookGridItem`（6dp 圆角/3:4/带书名、作者、进度条）（`BookshelfScreen.kt:1973` 条件绕开新网格）→ **每一次进入/退出多选都会看到整页卡片重排、比例和文字瞬间冒出/消失**，这是最刺眼的转场 bug。
52. **`AnimatedContent` 欢迎页转场**（`WelcomeScreen.kt:270-300`）：语言页→介绍页→故事页用 `slideInHorizontally(tween 520)` + `slideOutHorizontally`，是**线性时间曲线而非 spring**，且出屏只退 `it/4`（不跟手、不可中断）；iOS 的 push/pop 有交互式返回手势 `interactivePopGesture`，这里 `ConfigurableBackHandler` 只支持预测性返回，没有跟手 swipe-back。
53. **`OverscrollBounce` 下拉「松手继续阅读」阈值**（`HomeScreen.kt:223-240`）没有触觉反馈提示到达阈值（`HOLD_POP_VELOCITY` 类）；用户不知道拉到哪算触发。
54. **拖拽排序的落下无触觉**：`commitBookOrder`（`BookshelfScreen.kt:3655-3680`）落位后无 `HapticFeedbackType` 提示（只有长按 lift 有 `:1064`）。
55. **书封按压 0.95 缩放用的是 `combinedClickable(indication=null)` 手写 `interactionSource` 收集 Press（`BookGridItem`），但新的 `HardcoverBookCover` 版（`WordlessBookshelfGrid`）没有按压缩放/长按触觉（`BookCoverHardcover.kt:170-198` 只有 `combinedClickable` + 长按 haptic）**→ 无字网格与旧网格手感不一致：新网格点按无 0.95 缩放，旧网格有。
56. **设置行按下反馈**：`ShufangRow` 用 `lumiRowClickable`（按下 7% 黑 alpha，40→260ms tween，`ShufangFormControls.kt:61-74`）——这是对的方向，但反馈是**颜色 fade 无缩放**；和 iOS List 行一致（浅灰填充），可接受；问题在其它屏大量 `.clickable` 仍是 Ripple（见 §二）。
57. **`MochiSheet` 之外的手写 Sheet 动画**：`PolicyBottomSheet` 自己用 `Animatable` 位移（`WelcomeScreen.kt:887+`），`LiquidGlassDialog` 自己 `tween(160/220)`——不同 Sheet 的时长（160/220/250/300/420）散落各处，没有统一 `MochiSheet` detent/spring。
58. **`StatisticsScreen` 周期切换后内容 `dim` 用 `graphicsLayer alpha = stale`（0.55→1）动画**（`:136-137,290`）——内容闪灰再亮，像加载失败；应保留旧数据并做交叉淡入或局部 shimmer。
59. **`ReadingGoalGaugeCard` 大计时器 `fontFeatureSettings = "tnum"` 对（Apple 规范 tabular numerals 对），但 `String.format(Locale.US, ...)` 写死 locale**（`ShufangHomeCards.kt:522-534`）——不用本地化数字格式（虽为数字，可接受但多余）。
60. **缺触觉反馈的面**：全 App 的 `MochiSwitch` 在设置里没接线（因为还不是 mochi）；`MochiSegmentedControl`（主题切换）无 selection haptic；Dock 官方有；`WelcomeFeatureStories` 点分页圆点/下一步无 haptic；`Bookshelf` 切筛选无 haptic（`ui/home`、`ui/statistics`、`shufang` 目录里 `Haptic` 引用仅约 10 处，几乎都来自旧组件）。

### 10.5 状态 / 语义 / 可访问性小刺
61. `MainTabTitle` 的 `maxLines = 1, overflow = Ellipsis`（`MainTabHeader.kt:60-61`）——英文/大字号下「Bookshelf」等会被截断且没有 accessible 完整标签（Text 仍可读全名给 TalkBack，但视觉截断）。
62. `BookshelfScreen.kt:2186-2194` 大标题可点击回根目录但**没有任何「可点」提示**（无 chevron、无 role、无按压反馈 `indication = null`）→ 不知道能点。
63. `ShufangBottomDock` 的 `ShufangDockAccessory` 44dp 播放按钮（`ShufangBottomDock.kt:257-275`）位于「继续阅读」迷你条里——同一行有两个点击目标（整行打开书 + 右侧播放），没有分隔，误触高。
64. `HardcoverBookCover` 无封面兜底文字 `compact=true` 时用 8.sp（`BookCoverHardcover.kt:322-327`）——低于 11pt 最小字号。
65. `WebBookmarkCard` 标题 `textStyles.titleMedium`（17sp）但摘要 `bodySmall`（13sp）、域名 `labelSmall`（11sp）——11sp 刚好踩最低线且用 `#6B6B70` 可读，但 `WebBookmarkCard` 用的 `ShufangUiTokens`？不，用的是 `colors.textSecondary`（`#6B6B70`，`ShufangTheme.kt:57`）；而书架的 `ShufangUiTokens.TextSecondary` 是 `#8E8E93`——**两套 secondary 色 token：`ShufangTheme.colors.textSecondary=#6B6B70`（合格）与 `ShufangUiTokens.TextSecondary=#8E8E93`（不合格）并存**，后者用在书架进度字/「之前读过」副标题/统计旧卡（`BookCoverHardcover.kt:79` vs `ShufangTheme.kt:57`）。
66. `HomeScreen` 的 `ReadingGoalGaugeCard` 对学生/新用户 `goalMinutes=0` 时圆环只画起点蓝点，文案「今日已读 0 分钟 · 未设目标」——OK，但 `progress=0` 时没有行动提示（可见性低）。
67. `SettingsScreen` 的 `CategoryItem` `showRuleBadge = true`（`SettingsScreen.kt:238`）——红点徽标含义不明、无数字、没有内容时不消失？检查 `CategoryItem` 徽标逻辑（略）。
68. `SettingsScreen` 设置搜索入口：`SettingsSearchLayout` 里的搜索框点击后才展开（`:127` 仍引用 dead glass `backdrop = rememberLayerBackdrop().takeIf { LocalAppTheme.current == "liquid_glass" ... }`，永远是 null——死代码）。
69. `LiquidGlassDialog` 遗留 `DialogCorner = 32.dp`（`AppPresentation.kt:12`）——即使将来用回旧对话框，32dp 圆角对 iOS alert（14pt）也过大；且 `AlertMaxWidth = 320.dp` 对（iOS 270pt）可接受。
70. `ShufangTheme` 里 `MochiTheme(systemBarAppearance = false)`（`ShufangTheme.kt:364`）——状态栏图标深浅由外层 `EBookReaderTheme` 的 SideEffect 设置，OK；但 `ShufangTheme` 内 `pureBlackDark = resolvedMode == OLED_BLACK` 与外层 `EBookReaderTheme(darkTheme=...)` 有可能出现两套深色判断（`eInkMode` 时 `ShufangThemeMode.MORNING_WHITE` vs `effectiveDarkTheme=false`，一致）。
71. **最近读过行** `recentCompactBooks.take(2)`（`HomeScreen.kt:176-179`）——永远横排 2 张卡，屏幕 >600dp 时右侧空白（无自适应列数）；宽度 ± 高度在窄屏 360dp 时两卡各 ~156dp、40×56 封面 + 文字，副标题「已读完 · 12月18日」11.5sp 可能截断。
72. **`Row` 里的标题** `HomeScreen.kt:379-396` 「阅读目标」标题用 20sp Bold 但不与区块标题 `SectionHeader` 共用组件（两套实现，一个 20sp bold + 一个 `AppType.Section=20sp` Bold + KaiTi 回落）——同一页两种小节标题。
73. **`ShufangHomeCards` 的 `ContinueReadingHeroCard` 语义描述** `contentDescription = "继续阅读《$title》，$chapterTitle"`（`:262`）——会把「继续上次位置」读给 TalkBack；且子元素里的「继续阅读」kicker/标题/章节/进度/箭头没有 `mergeDescendants`/`clearAndSetSemantics`，TalkBack 可能重复朗读（MochiSurface onClick 有无合并语义需真机核对）。
74. **`Statistics` 的四张 `MetricTile`** 背景/边框（`:604-628`）：如果它是独立圆角小卡，就有 2×2 小卡墙（又是卡片化）；若是透明格，则缺分隔线 → 二者选一。
75. **`WebBookmarksScreen` 的 `SearchActionRow` 两行**（`:399-421`）：`clickable(onClick=onClick)` 默认 M3 Ripple，且没有分隔线、没有 trailing `chevron.right`；同行 `SearchActionRow` 与周围卡片 20dp 圆角不搭。

---

### 结语（审稿官 A 的个人判断）

这份代码不是没有品味——Dock（官方 MochiTabBar + 真玻璃管线）、`ShufangHomeCards`（冷色域吸收 + 对比度自适应）、`HardcoverBookCover`（书脊/纸纹/贴地影）、`WelcomeFeatureStories`（4 屏纯矢量）、`WebBookmarkCard`（26dp 连续圆角 + 无阴影）、`OssLicensesScreen` 都证明团队知道「好」长什么样。问题在于**只把这些好东西放在了几块样板间里，而用户 80% 的时间（开书、翻页、调字号、看目录、选书、导入、翻设置、写笔记、分享摘录）仍然住在 2025 年的上游老楼里**，并且为了兼容旧组件，全 App 保留了 Material 3 的 Ripple / Switch / AlertDialog / ModalBottomSheet / DropdownMenu / Toast——这六样东西任意一样出现在屏幕上，就足够让任何人说出「这是安卓应用」。

**最终判决维持：BLOCK。** 把 B1–B13 清完、并按第八章把「过度卡片化」改回「一张白卡 + 一条 0.5dp 缩进细线」之后，再喊我看一次；那时我们才能认真讨论「是不是 iPhone 应用」这句话。

