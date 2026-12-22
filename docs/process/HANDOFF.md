# 随身书房（Shufang Reader）· HANDOFF — 10 秒无缝接手

> **最后更新**：2026-12-22 16:42 CST · **代码基线 `main@c658d45`**（PR #101，44 连合入 #57–#101）；其后仅有的改动是本文件这次文档直推（`[skip ci]`）· 仓库 `https://github.com/ook826092-cloud/shufang-reader`（公开 · Apache-2.0 · 合规二改 `huangder/Lumi_Books@b9f734a`）
> 应用 ID `app.shufang.reader` · 包名/应用名：随身书房 / Shufang Reader · 纯简体中文单语 · `minSdk 34` / 仅 `arm64-v8a`

---

## ⚠️ 开工第一条：Apple HIG 中文版 Layout 指南（钉死在最顶部）

### **https://developer.apple.com/cn/design/human-interface-guidelines/layout**

**每次动 UI 前先对照**：8pt 网格与统一页边（主屏 24dp / 卡片内 16dp）、热区 ≥ **44dp**、留白呼吸感、对齐与视觉层级、渐进式披露（高频 1–2 击直达，低频收进 `…` 或二级区）。

**组件与配色硬规矩（`docs/process/UI_ENGINE_POLICY.md`）**：
- **首选 `mochi-compose 0.6.6`**（iOS 26+/27.2 Liquid Glass 门面：`MochiSheet` / `MochiDialog` / `MochiBarIconButton` / `MochiJoinedGlassCapsule` / `MochiSegmentedControl` / `MochiGlassPopupMenu`）；
- **兜底 `miuix 0.9.4`**（日常基础件：`ShufangMiuixCard/Arrow/SwitchRow/Button/TextField/Dropdown/Divider/SmallTitle/Dialog`，仅在没有对应 mochi 件时用；不要引入 `miuix-blur`，不要升 Kotlin 2.5.0）；
- **禁止新增裸 Material 3E 控件 / 裸 `Surface` / `Toast.makeText` / 大 `.shadow(` / 1dp 脏描边 / 中文负字距**；
- 底色：浅色冷灰 `#F2F2F7` + 纯白 `#FFFFFF`，夜间 OLED `#000000` + `#1C1C1E`；强调色 Apple 蓝 `#007AFF`；列表 **纯白通底 + 左缩进 `0.5dp` 细线 `#E5E5EA`**；禁米黄暖黄/粉黄渐变/砖红。
- 用户验收尺子：**UI 过关 ≥ 9.0 / 10，`v0.5.0-m3` 发版 ≥ 9.5**；自研比例及格 50–60%、目标 80%+。

---

## 0. 10 秒接手卡片（真实状态，截至 2026-12-22 16:35 CST）

| 项 | 真实值（已核验） |
|---|---|
| 代码基线（最近代码提交） | **`c658d45007701e87fd24352d8417bcfa51c21338`**（`c658d45`，PR #101，2026-12-22 16:28 CST；其后仅文档提交） |
| 合入连胜 | **44 连合入**：PR `#57–#101`（`#66` 从未开过）；其中自 R4 基线 `c292cb6` 后合入 `#92–#101` 共 10 个 |
| R5 复审 | **8.5 / 10 — 未过 9.0 门禁（BLOCK）**：逻辑 **9.3** / UI **9.1** / 自研 **5.4**（5:3:2 加权 8.46）· 距 `v0.5.0-m3` ≥9.5 差 1.0 |
| 诚实自研 | 诚实 **37.7%**（75,649 / 200,900 行，R4 35.7%）· 宽松 **54.4%** · 全仓 Kotlin 诚实 29.5%（274,550 行） |
| 双引擎覆盖 | ui+shufang 651 文件 / 200,900 行：任一 mochi/miuix **119 文件 = 18.3% / 41.1% 行**（mochi 117 / miuix 14）；**532 文件（58.9% 行）两者都没用** |
| 66 页面分类 | A 类 Miuix/双引擎 **8（12.1%）** · B 类 Mochi+自绘 **48（72.7%）** · C 类旧壳 **10（15.2%）** |
| CodeQL | **open alerts = 0**（API 实测 `[]`） |
| 静态基线 | `config/detekt/detekt-baseline.xml` **8,597** 条 · `app/lint-baseline.xml` **1,416** 条 |
| 测试 | `app/src/test` **655 文件 / 3,707 个 `@Test`** |
| 字符串 | 纯简体中文单语，`values/strings.xml` 1,891 条（55 个 `values/*.xml`，仅 `values` + `values-night`） |
| 预览 APK | 最新 **`v0.2.9-preview-20261222-r7`**（15:58 CST，43,344,767 bytes；**基于 `75b32f1`（#98），不含 #99 / #100 / #101**） |
| 正式 Release | 仍未发 `v0.5.0-m3`（门禁未达） |
| 当前 CI | ⚠️ **`c658d45` 分片 0/4 红**：`CategorizedTagPickerTest.kt:54` Compose 1s 超时（**已在 `75b32f1` 与 `c658d45` 两次命中**，必须修测试根因）；分片 1/2/3 + Detekt + 轻量检查绿，静态检查/java CodeQL 收尾中。`#101` 合入前全绿；**PR #102 首轮分片 0 是 Maven 纯网络抖动，rerun 后其余全绿、分片 0 in_progress** |

---

## 1. 只读这 5 份（顺序，10 秒入状态）

| 顺序 | 文件 | 作用 |
|---|---|---|
| 1 | `docs/process/HANDOFF.md`（本文件） | 10 秒接手：现状 / 在途 / 三步路线 / 红线 |
| 2 | `/workspace/shufang-modules/M3_RE_AUDIT_R5.md`（仓内可对照 `docs/audit/` 的 M2 归档） | **R5 复审全文**：逐 PR 证据、`文件:行号`、S/L/U 账本与 ROI 清单（最新权威审计） |
| 3 | `docs/process/COMMON_PITFALLS.md` | 高频踩坑（CodeQL/WebView、Lint、单语言、假绿灯、启动屏死锁 §10） |
| 4 | `docs/process/UI_ENGINE_POLICY.md` | 双引擎分工、`ShufangMiuix*` 包装件、新页面 Checklist |
| 5 | `docs/process/TEAM_PLAYBOOK.md` + `docs/process/PRE_MERGE_CHECKLIST.md` | 五角色分工、并发硬上限 4 路、「合一个开一个」、**合入前四项硬查** |

> 旧文档 `docs/status/PARALLEL_BOARD.md` 与 `docs/README.md` 顶部日期停在 12-21，**以本文件 + R5 复审为准**；`docs/status/HANDOFF.md` 已改为指向本文件（防过期文档毒害）。

---

## 2. 在途 PR / 分支（接手先看一眼，别撞文件）

| 路 | 分支 / PR | 当前状态 | 改动范围（文件锁） |
|---|---|---|---|
| 🧱 **批 1 旧壳页迁 mochi-compose** | **PR #102** · `feat/migrate-legacy-screens-to-mochi-batch1` | OPEN · `MERGEABLE` · 首轮分片 0/4 FAILURE = Maven 纯网络抖动（`was not found in any of the following sources` 重试 3 次耗尽，非断言失败）；已 rerun：Detekt / 静态检查 / 分片 1/2/3 / CodeQL(js+java) 全 SUCCESS，**仅分片 0 in_progress** → 全绿即合（若撞 `CategorizedTagPickerTest` 超时先修测试） | `ui/home/AuthorizedFolderBooksScreen.kt`、`ui/home/AuthorizedFolderBooksActivity.kt`、`ui/privacy/HiddenLibraryScreen.kt`、`ui/privacy/HiddenLibraryHeader.kt`、`ui/privacy/ArchivedBooksScreen.kt`、`ui/components/CollapsingPageScaffold.kt`、`CollapsingSettingsScaffold.kt`、`BookPickerHeader.kt`、`BookPickerSelectionBar.kt`、`CloudBookUi.kt`、`RemoteBrowserControls.kt`（+1,270 / −700，11 文件） |
| ↪️ 批 2 旧壳页 | **PR #101 已合入** → `c658d45` | ✅ 已合（16:28 CST） | `BookShareActivity.kt`、`BookShareRenderer.kt`、`TxtEditorScreen.kt`、`TxtEditorActivity.kt`、`DictionaryUi.kt`、`PersonalDictionaryUi.kt` |
| 🎨 **阅读器 Aa 排版面板极简升级** | 本地分支 `feat/ios27-reader-aa-panel-polish` · worktree `/workspace/scratch/reader-aa-polish` | 🟡 **进行中，尚未 push / 未开 PR**（基线 `b183d1a`，需先 rebase 到 `c658d45` 再开 PR） | `ui/reader/ThemeSettingsSheet.kt`（3,965 行，最高频 Aa 面板；蓝本：点墨截图 `1000129237/1000129238` + Apple HIG Layout） |
| 📄 PDF 重排 #88 真机复测 | — | ❌ **未闭环**（无 #88 之后的真机记录） | 需用用户那本语文书真机复测并留截图 |

> 合入纪律：**并发硬上限 4 路、零文件冲突、合一个开一个、不做无意义过场 PR**；纯文档直推 `main` 带 `[skip ci]`；大改/核心 UI/迁移才开 PR 跑完整门禁。

---

## 3. 下一任直奔 `9.0 / 9.5` 的 3 步最短路线

先用算术看清：`总分 = 0.5·L + 0.3·U + 0.2·S`，现在 **9.3 / 9.1 / 5.4 = 8.46**。
- 即使 L=U=10，S=5.4 也只有 9.08 —— **不推自研比例，9.0 只能理论擦线**。
- **9.0 门禁组合**：L≈9.5 / U≈9.4 / **S≈7.1–8.1**（对应**诚实 50–60%**）。
- **9.5 发版线组合**：L≈9.7 / U≈9.5 / **S≈9.0**（对应**诚实 60–66%+**）+ 真机截图闭环。

### 第 1 步（1–2 天，把 L/U 顶到 9.4+）：合完在途 + 清掉余下旧壳页

1. **合 PR #102（批 1）**：rerun 分片 0/4（纯网络抖动）→ 全绿后合（核对：不回归文件选择/多选/隐藏/归档流程）。
2. **Aa 面板分支 `feat/ios27-reader-aa-panel-polish`**：rebase 到最新 `main` → 完成精雕（顶栏紧凑 + 圆形玻璃 `×`、Apple Books/点墨级分组白卡 + 4 格圆润分段胶囊 + 细轨圆球滑块、`0.5dp` 左缩进细线、既有调参 100% 保留）→ 开 PR 合入。
3. **余下旧壳页清零（C 类 10 → 0/1）**，按 ROI 拆 2 个 PR：
   - `ui/settings/ReaderSettingsPreviewActivity.kt`（2,331 行，Mochi 仅 1 处，**U 与 S 双重大头**）
   - `ui/settings/ReaderCustomizationScreens.kt`（1,133）
   - `ui/home/remote/RemoteSourceScreens.kt`（616）、`RemoteBrowserScreen.kt`（828）、`RemoteBookDetailsScreen.kt`（423）
   - `ui/excerpt/ExcerptActivity.kt`（220）、`ui/settings/WebViewActivity.kt`（219）
   - （PR #102 合入后 `AuthorizedFolderBooks` / `HiddenLibrary` / `ArchivedBooks` 3 页自动出列）
4. **顺手尾巴 PR（小、零风险）**：删 `ui/components/AdaptiveSheet.kt`（`adaptiveSheetFrame` 已 0 调用）与 8 个 unused import（`ExcerptActivity.kt:39`、`LocalDictionarySheet.kt:56`、`ReaderSelectionNoteSheet.kt:55`、`ThemeSettingsSheet.kt:124`、`NetworkSearchSheet.kt:55`、`HighlightRulesSheet.kt:80`、`ReaderScreen.kt:342`、`ReaderCustomizationScreens.kt:112`）；17 处 M3 `Surface` 根背景 → `Box(background)`；负字距 3 处归零（`AppSheetHeader.kt:38`、`BookDetailsScreen.kt:456`、`ShufangWordmark.kt:88`）；**P0 修抖动测试 `CategorizedTagPickerTest.kt:54`**（`compose.waitUntil(timeoutMillis = 5_000) { dismissed }` 或 `waitUntilExactlyOneExists`；Compose 默认 1s 超时已在 `75b32f1` 和 `c658d45` 两次打红 main 分片 0，修前 main CI 记录为红）；`saveAppIconStyle` 孤岛（补入口或删）；`DetailActivity.kt:170` `"goal"` 死路由；`NavGraph.kt:660` haze 残留。
5. **书架 `…` 菜单从 14 项收成二级**（`BookshelfScreen.kt:1379-1404`：排序 5 / 布局 3 改 `排序 ⌄` / `布局 ⌄` 子菜单，主层 ≤7 项）。

### 整页骨架换装清单（每个旧壳页照做，6 步）

1. **包主题**：根子树 `ShufangMiuixTheme { … }`（写在 `ShufangTheme` 之内；不要塞进根主题，避免全局改掉无涟漪按压）。
2. **顶栏**：返回/关闭/主操作换 `MochiBarIconButton`（44dp 玻璃圆钮）；相邻两颗用 `MochiJoinedGlassCapsule`（`MochiBarGroup` 联体胶囊，不读 `LocalMochiBackdrop`）；删除 `CollapsingPageScaffold` 的旧返回钮 + 旧标题样式。
3. **内容**：分组白卡 `ShufangMiuixCard` + 行 `ShufangMiuixArrow` + 细线 `ShufangMiuixDivider`（0.5dp 左缩进 `#E5E5EA`）；开关/复选/输入/下拉/按钮/小标题分别用 `ShufangMiuixSwitchRow` / `ShufangMiuixCheckRow` / `ShufangMiuixTextField` / `ShufangMiuixDropdown` / `ShufangMiuixButton` / `ShufangMiuixSmallTitle`。
4. **弹层**：`MochiSheet`（`rememberMochiSheetState` + `MochiSheetHeader`；Medium 短面板 / Large 长面板）或 `ShufangMiuixBottomSheet`；确认框 `MochiDialog` / `ShufangMiuixDialog`；**禁止** `adaptiveSheetFrame`、`LiquidGlassDialog`、`SheetDialogCard`、`SheetOverlayCard`、1dp 脏描边、`.shadow(`。
5. **删旧**：`CollapsingPageScaffold` / `LiquidGlassButton` / `LiquidGlassIconButton` / `layerBackdrop` / `ProvideLiquidGlassBackdrop` / `LocalAppTheme.current == "liquid_glass"` 死条件（`Theme.kt:181,237,286`、`TxtEditorActivity.kt:109`、`RemoteThemedContent.kt:96`、`AuthorizedFolderBooksActivity.kt:125`、`WelcomeActivity.kt:169`）。
6. **验收**：文案只进 `app/src/main/res/values/strings.xml`（纯简中）；可点项 ≥44dp + 0.97f 弹簧按压（`ShufangMiuix*`/`mochi` 自带）；空态/有数据/搜索/列表/编辑态/横屏/平板全路径同一标准；`git diff --check` + `bash .github/scripts/check-baseline.sh`（本机不跑 Gradle）。

### 第 2 步（2–3 天，把 S 从 5.4 → 7.5–8.1，过 9.0）：43 个 medium 文件真重构跨 40%

实测 `ratio_r5.json`：43 个 medium 共 **33,583 行**，全部推过 40% 阈值只需**真实改动约 4,089 行** → 诚实 **37.7% → 54.4%**。优先序（缺口从大到小）：

1. `ui/reader/ReaderScreen.kt` 14,374（差 **1,588**）
2. `ui/reader/RasterReaderScreen.kt` 5,109（差 **184**）
3. `ui/navigation/NavGraph.kt` 2,373（差 267）
4. `ui/settings/SettingsViewModel.kt` 1,565（差 249）
5. `ui/settings/ExternalTtsSettingsScreen.kt` 1,093（差 220）
6. `ui/home/AuthorizedFolderBooksScreen.kt` 1,023（差 260，批 1 换装顺手过线）
7. `BookFinishPage.kt` 794（差 119）/ `LiquidGlassSurface.kt` 732（差 179）/ `RuleManagementScreens.kt` 712（差 155）/ `TtsPlayerPanel.kt` 576（差 74）/ `AnnotationTagSheet.kt` 454（差 98）/ `SelectionMenuSettingsEditor.kt` 374（差 51）/ `Theme.kt` 348（差 27）/ `NoteTools.kt` 338（差 78）/ `EpubImagePreview.kt` 315（差 27）/ `PagePushVisual.kt` 314（差 9）……（42 个缺口 ≤500 行）

> 是真重构/重写（把 UI 换装、拆屏、删死分支做到位），不是刷注释/空行。每合一个 PR 用 `/workspace/scratch/shufang-audit-r5b/ratio_full.py` 复算诚实比例并更新。

### 第 3 步（1 天，冲 9.5 发版线）：S → 60%+、双引擎 → 99%、真机闭环

- **S → 60%+**：再重写/替换约 8k–12k 老内核行，优先 `ReaderSettingsPreviewActivity` 2,331（3.6%）、`ReaderCustomizationScreens` 1,133、`EpubPageTurnHost` 3,992（7.4%）、`EpubWebViewReader` 4,719（6.0%）、`EpubDocumentTransformer` 6,491（10.4%）、`ReaderViewModel` 7,897（2.7%）、`engine/ReadView` 4,046（0.1%）、`DataStoreManager` 3,989（7.8%）；能「删旧换新」缩分母比硬改更快。
- **双引擎 → 99%**：`AppColors.*` 直取 1,822 处 / 161 文件逐步收敛到 `ShufangTheme.colors` / `MiuixTheme.colorScheme`；新页面一律按 `UI_ENGINE_POLICY.md §5` checklist 准入。
- **真机闭环（用户拍板）**：书架/网页收藏极简、全局字体导入、PDF 语文书重排、PWA/图文包主导入、AES-256 备份恢复、Page Flip 未访问页、Markdown 编辑预览、Aa 面板、目录抽屉——逐项真机截图留档，无截图不计通过。
- **不再加新功能面**；`v0.5.0-m3` 发版前跑发版级独立三审 A/B/C（A 必须 ≥9.0，发版线 ≥9.5）。

### 🚨 红线：`MochiMenuAnchorContent`（每个玻璃菜单必守，零闪退根因）

- `ui/components/MochiMenuBackdrop.kt:1-140` 证明：`MochiPopoverBox`/`MochiDropdown` 面板画在 DecorView 的**兄弟 OverlayHost**（独立 ComposeView），不在页面录制层 `L` 内；唯一会回到 `L` 里的是**触发锚点**。若锚点里是 mochi 玻璃控件（`MochiBarIconButton` / `MochiBarGroup` / `MochiJoinedGlassCapsule` 等），在 `L.record { drawContent() }` 期间又 `drawLayer(L)` → `L → L` 自引用 → HWUI 原生闪退（`e5ef717` 前的真实事故）。
- **硬规矩**：
  1. 任何 `ProvideMochiMenuBackdrop(expanded) { … }` 里的锚点/按钮内容，**必须包 `MochiMenuAnchorContent { … }`**；现有 4 处样板：`ui/components/AppDropdownMenu.kt:88`、`ui/components/MochiGlassMenu.kt:126`、`ui/settings/SettingsGroupedRows.kt:411`、`shufang/ui/miuix/ShufangMiuixComponents.kt:444`。
  2. 不要在锚点里手写 `CompositionLocalProvider(LocalMochiBackdrop provides 非空)`；`MochiMenuAnchorContent` 会强制 `LocalMochiBackdrop = null`，玻璃锚点走实底 fallback。
  3. 新写玻璃控件（含 `MochiJoinedGlassCapsule`）**不读取、不提供 `LocalMochiBackdrop`**。
  4. 录制只在菜单展开时进行（`ShufangMochiBackdropHost` + `acquire/release`）；不要把 `mochiBackdropSource` 常驻整棵 `NavGraph`。

---

## 4. 已做完的关键事实（别重做 / 别写过期“待办”）

- **R4 点名的入口/暗病 P0 全部清零**（证据行号见 `M3_RE_AUDIT_R5.md §1.2`）：
  - Page Flip 未访问骨架页禁用点击（`PageFlipGridState.kt:30,96`；`PageFlipGridScreen.kt:195,199,307`；`ReaderScreen.kt:6421-6427`）；
  - PWA/图文包进主导入流（`ImportBooksEntryPolicy.kt:44-56`、`ImportBooksSheet.kt:304`、`BookImportPipeline.kt:312-355`）；
  - 主题调色器唯一入口（`SettingsDetailScreens.kt:982` → `EditionUi.kt:100-112` → `ThemePaletteLauncher.open`）；
  - 全局字体本地 `.ttf/.otf` 导入（`SettingsDetailScreens.kt:996-1007`、`CustomFontImporter.kt`、Aa 面板 `ThemeSettingsSheet.kt:3737`）。
- **弹层全面官方化**：26 处手搓纯白弹层 → **0**（`adaptiveSheetFrame` 0 调用；`SheetDialogCard/OverlayCard` 已删；`SheetAlertDialog` → `MochiDialog` 包装 `ReaderSheetChrome.kt:183-216`；`ThemeSettingsSheet`/`LogSettingsSheet` → `MochiSheet`）。
- **阅读器**：`…` 菜单 13→6（`ReaderScreen.kt:5841-5889`，低频进 Aa「辅助阅读与规则」`ThemeSettingsSheet.kt:943-957`）；TocSheet iOS 27 极简抽屉（书封头 + 玻璃 × + 目录/书签/笔记三段 + 当前章胶囊 + 等宽序号 + 正倒序/搜索 + 2 单测）；联体玻璃胶囊 `MochiJoinedGlassCapsule` + 封面吸色光晕 `CoverAmbientGlow`；菜单真折射零闪退（#100）。
- **诊断**：LogCenter 冷启动自动收集 Native 闪退/ANR 历史退出原因（`HistoricalExitReasonCollector.kt`，`EBookReaderApp.kt:98` 接线）；按天日志轮转 + 倒序读；6 维性能监测。
- **实验内核**：foliate-js 开关在设置→阅读→阅读内核实验室（默认关，EPUB/MOBI/AZW/AZW3/FB2，失败自动回退）；`shufang/feature/foliate/` 5 文件 1,508 行 + 313 KiB 资源。
- **M3 功能**（issue #36–#45、#50 全 CLOSED）：书籍详情页、原生 Markdown 编辑器、Page Flip、时光机、PDF 重排、PWA 容器、图文包、AES-256 加密备份、按天日志、2 本内置中文样书、主题调色器、工具箱、六维性能。
- **书架**：`MainTabHeader` + 玻璃 `+` + 联体胶囊（✏️ 新建 MD / `…`）；搜索框独占整行；分类进 `…` 首项；2 列无字大书封 + 横版封面 Fit；吸色光晕。
- **网页收藏**：无 eyebrow；单颗玻璃 `+`；1.91:1 Fit 缩略图；`AddLinkSheet` 走 `ShufangMiuixBottomSheet`；标题「网页」。
- **已知小尾巴（诚实清单）**：书架 `…` 仍 14 项平铺；PDF 重排真机未复测；Page Flip 仅文本书；`adaptiveSheetFrame` 死定义 + 8 unused import；`saveAppIconStyle` 无入口；`DetailActivity "goal"` 死路由；`NavGraph` haze 残留；`1dp/1.5dp` 描边 43 处、M3 `Surface` 17 处、负字距 3 处、`<11sp` 9 处；`ThemeSettingsSheet.kt` 仍 3,965 行、`ReaderScreen.kt` 14,374 行单文件；**`CategorizedTagPickerTest.kt:54` 超时已在 `75b32f1`（run `51003316004`）和 `c658d45`（run `51010843681`）两次打红 main 分片 0 —— 修测试前 `main` CI 记录为红**。

---

## 5. 工程 / CI / 发版状态

- **门禁命令**：只改文档 → 直推 `main` 带 `[skip ci]`；代码 PR 跑 `CI · 静态检查门禁`（轻量检查 / 静态检查与合规基线 / Detekt / JVM 单测 4 分片）+ `CodeQL`（`java-kotlin` + `javascript-typescript`）。`release.yml` 只在手动 `workflow_dispatch` 或 `v*` tag 触发，只编 `release` APK（`arm64-v8a`），不进 debug。
- **本机只跑轻检**：`git diff --check` + `bash .github/scripts/check-baseline.sh`（严禁在本机 ~2.1 GB 容器抢跑 Gradle 全量编译/单测，会 OOM）。一次打包修清再 push，不修一条推一条。
- **`c658d45`（#101，run `51010843681`）CI**：⚠️ **分片 0/4 failure** = `CategorizedTagPickerTest > choosesAcrossCategoriesAndOnlyCommitsOnConfirm` `ComposeTimeoutException at CategorizedTagPickerTest.kt:54`（958 例 1 败，08:37 UTC，**同一处第二次命中**）；分片 1/2/3、Detekt、轻量检查、CodeQL(js) success；静态检查、CodeQL(java-kotlin) 16:40 CST 时仍在收尾。
- **`b183d1a`（#99）**：CI run `51008514858` **completed success**（4 分片 + Detekt + 静态检查全绿）；CodeQL(java-kotlin) 被 #101 新提交取消（cancelled）；`3bea12c`（#100）CI + CodeQL 全绿。
- **PR #102（批 1）**：首轮分片 0/4 红 = 纯网络抖动（`was not found in any of the following sources` 重试 3 次耗尽），不是代码失败；已 rerun，其余全绿、分片 0 尚在 in_progress；若 rerun 再撞 `CategorizedTagPickerTest` 超时，先修测试再合。
- **发版配置**：`versionCode`/`versionName` 见 `app/build.gradle.kts`；`v0.5.0-m3` 待发（跳过 `0.4.0`）；M4 只剩 `#47`/`#48` 两张性能单。
- **开源合规**：保留 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 与第三方许可（霞鹜文楷 OFL 1.1、mochi-compose、miuix Apache-2.0、foliate-js MIT 等）；**严禁打包苹方等闭源字体**；严禁提交任何 Secret / Keystore / PAT。
- **本地参考**：`/workspace/shufang-modules/`（`M2_M3_RE_AUDIT_R3.md`、`M3_RE_AUDIT_R4.md`、`M3_RE_AUDIT_R5.md`、`COMMON_PITFALLS.md`、`UI_ENGINE_POLICY.md`、`TEAM_PLAYBOOK.md` 等）；`/workspace/design-skills/android-skills/`（Google 官方 Android skills）。

---

## 6. 交接物清单（本轮新增/更新）

- `docs/process/HANDOFF.md`（本文件，直推 `main`，`[skip ci]`）
- `docs/status/HANDOFF.md`（旧版 12-21 已过期 → 改为指向本文件的跳转）
- `/workspace/shufang-modules/HANDOFF.md`（同文同步）
- `/workspace/shufang-modules/M3_RE_AUDIT_R5.md`（R5 独立复审全文，8.5/10 BLOCK）
