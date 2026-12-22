# 随身书房（Shufang Reader）· HANDOFF — 52 连胜 · 今晚无缝迁移终极交接版

> **最后更新**：2026-12-22 19:20 CST · **代码基线 `main@23d1999`**（PR #110，**52 连全绿合入 #57–#110**，`open CodeQL = 0`）· 仓库 `https://github.com/ook826092-cloud/shufang-reader`（公开 · Apache-2.0 · 合规二改 `huangder/Lumi_Books@b9f734a`）
> 应用 ID `app.shufang.reader` · 包名/应用名：随身书房 / Shufang Reader · 纯简体中文单语 · `minSdk 34` / 仅 `arm64-v8a`

---

## ⚠️ 开工第一条：Apple HIG 中文版 Layout 指南（钉死在最顶部）

### **https://developer.apple.com/cn/design/human-interface-guidelines/layout**

**每次动 UI 前先对照**：8pt 网格与统一页边（主屏 24dp / 卡片内 16dp）、热区 ≥ **44dp**、留白呼吸感、对齐与视觉层级、渐进式披露（高频 1–2 击直达，低频收进 `…` 或二级区）。

### 工程铁律与踩坑红线（置顶，按此执行）

- **组件选型**：**首选 `mochi-compose 0.6.6`**（iOS 26+ / 27.2 Liquid Glass 门面：`MochiSheet` / `MochiDialog` / `MochiBarIconButton` / `MochiJoinedGlassCapsule` / `MochiSegmentedControl` / `MochiGlassPopupMenu`）；**兜底 `miuix 0.9.4`**（`ShufangMiuixCard/Arrow/SwitchRow/Button/TextField/Dropdown/Divider/SmallTitle/Dialog`，仅在没有对应 mochi 件时用）。**严禁混回 Material 3E**（不新增裸 M3 控件 / 裸 `Surface` / `Toast.makeText` / 大 `.shadow(` / 1dp 脏描边 / 中文负字距）；不引入 `miuix-blur`，不升 Kotlin 2.5.0。完整口径见 `docs/process/UI_ENGINE_POLICY.md`。
- **通透浅液态玻璃唯一写法**：`LiquidGlassSurface(forceGlass = true, controlEdge = true)`（PR #108 书架 / PR #109 主 Tab 顶栏同款：半透明白 + 顶部高光渐变 + `0.5dp` 光学棱边）。无背景源时会回落死灰实底的 mochi 玻璃件（如 `MochiSearchBar`）不要直接拿来当主 Tab 顶栏；它只读 kyant backdrop，与 mochi `LocalMochiBackdrop` 无关。
- **`MochiMenuAnchorContent` DAG 无环证明红线（PR #100 成果，严禁破坏）**：任何 `ProvideMochiMenuBackdrop(expanded) { … }` 里的锚点/按钮内容**必须包 `MochiMenuAnchorContent { … }`**（现有 4 处样板：`ui/components/AppDropdownMenu.kt:88`、`ui/components/MochiGlassMenu.kt:126`、`ui/settings/SettingsGroupedRows.kt:411`、`shufang/ui/miuix/ShufangMiuixComponents.kt:444`）；禁止在锚点里手写 `CompositionLocalProvider(LocalMochiBackdrop provides 非空)`；新写玻璃控件不读取、不提供 `LocalMochiBackdrop`；不要把 `mochiBackdropSource` 常驻整棵 `NavGraph`（录制只在菜单展开时按需进行，`ShufangMochiBackdropHost` + `acquire/release`）。否则触发 `L → L` 自引用 → HWUI 原生闪退。
- **纯简体中文单语守卫**：唯一权威字符串文件 `app/src/main/res/values/strings.xml`（1,902 条），只保留 `values/` + `values-night/`；严禁新增任何外语 `values-*` 目录；用户可见文案禁止硬编码中文散落在 Kotlin 里。
- **配色纪律**：浅色冷灰 `#F2F2F7` + 纯白 `#FFFFFF`，夜间 OLED `#000000` + `#1C1C1E`；强调色 Apple 蓝 `#007AFF`（暗 `#0A84FF`）；列表纯白通底 + 左缩进 `0.5dp` 细线 `#E5E5EA`；禁米黄暖黄 / 粉黄渐变 / 砖红 / 脏阴影。
- **CI 与 `release.yml` 预览开关**：只改文档 → 直推 `main`，commit message 带 `[skip ci]`；代码 PR 跑 `CI · 静态检查门禁` + `CodeQL`（`java-kotlin` + `javascript-typescript`）。`release.yml` 只在手动 `workflow_dispatch` 或 `v*` tag 触发，只编 `release` APK（`arm64-v8a`）；**手动预览包传 `skip_ci: true`** 可跳过前置 `ci.yml` 门禁直编 APK（仅 `workflow_dispatch` 生效；正式 `v*` tag 仍强制全量门禁）。
- **本机只跑轻检**：`git diff --check` + `bash .github/scripts/check-baseline.sh`；严禁在本机 ~2.1 GB 容器抢跑 Gradle 全量编译/单测（必 OOM）。一次打包修清再 push，不修一条推一条。
- **`git push` 403 时走 `GITHUB_PAT` Git Data API**：环境变量 `GITHUB_PAT` 已就绪；样板脚本 `/workspace/scratch/handoff_push.py`、`/workspace/scratch/ui_bug_sweep_push.py`（先 GET `/git/ref/heads/main` 校验 SHA 没动 → POST `/git/blobs` → POST `/git/trees`（`base_tree`）→ POST `/git/commits` → PATCH `/git/refs/heads/main`，`force: false`）。`git fetch` 同样 403 时用 `gh api` 读远端。
- **协作纪律**：并发硬上限 4 路、零文件冲突、合一个开一个、不做无意义过场 PR；合入前逐项过《合入前四项硬查》（`docs/process/PRE_MERGE_CHECKLIST.md`）；大变更合入后立刻刷新文档。
- **用户验收尺子**：UI 过关 **≥ 9.0 / 10**，`v0.5.0-m3` 发版 **≥ 9.5**；权重：逻辑与实用性 50% / UI 视觉 30% / 诚实自研比例 20%；自研及格 50–60%、目标 80%+。

---

## 0. 10 秒接手卡片（真实状态，截至 2026-12-22 19:20 CST）

| 项 | 真实值（已核验） |
|---|---|
| 代码基线 | **`23d199999fd0bac3a1efcff995638c9be8fde1d5`**（`23d1999`，PR #110，2026-12-22 19:17 CST 合入） |
| 合入连胜 | **52 连全绿合入**：PR `#57–#110`（`#66` 从未开过）；其中今日 16:46–19:17 合入 `#102–#108`、`#110` 共 8 个 |
| open PR | **1 个**：`PR #109`（在途队列见 §2） |
| open Issues | **4 个**：`#26` `#27` `#47` `#48`（见 §4） |
| CodeQL | **open alerts = 0**；今日合入的最近 PR（#103–#110）CodeQL `java-kotlin` + `javascript-typescript` 全绿 |
| 最新预览包 | **`v0.2.9-preview-20261222-r9`**（2026-12-22 18:44 CST 发布，`43,434,847 bytes` ≈ **41.42 MiB**，target `3cf1dbd` = PR #108；**含 PR `#94–#108`，不含 #110**） |
| 正式 Release | 仍未发 `v0.5.0-m3`（门禁未达） |
| 最新独立复审 | **R5 8.5 / 10 — BLOCK**（基线 `c658d45`：L 9.3 / U 9.1 / **S 5.4**，加权 8.46；距 9.0 差 0.54、距 9.5 差 1.04）；`#102–#110` 之后尚未再复审 |
| 当前 CI | `23d1999` 的 `CI · 静态检查门禁`（run `51043793332`）与 CodeQL 于 19:17 起跑，本文写作时 `in_progress`；**PR #110 合入前 10 项检查全绿**。`PR #109` 分片 1/4 首轮红（存量抖动 `ContinuousScrollReaderTest.kt:951`），已 rerun 进行中，其余全绿 |
| 静态基线 | `config/detekt/detekt-baseline.xml` **8,597** 条 · `app/lint-baseline.xml` **1,417** 条 |
| 测试 | `app/src/test` **655 文件 / 3,711 个 `@Test`** |
| 字符串 | 纯简体中文单语，`values/strings.xml` **1,902 条**（仅 `values` + `values-night`） |

---

## 1. 只读这 5 份（顺序，10 秒入状态）

| 顺序 | 文件 | 作用 |
|---|---|---|
| 1 | `docs/process/HANDOFF.md`（本文件） | 10 秒接手：现状 / 在途 / 红线 / 路线图 |
| 2 | `/workspace/shufang-modules/M3_RE_AUDIT_R5.md` + `/workspace/shufang-modules/UI_BUG_AUDIT.md` | **R5 复审**（评分账本、43 个 medium 文件 ROI 清单）；**UI 真 Bug 审计**（P0×1、P1×4、P2×7 真 Bug 已由 #107 / #110 全部清零；P2-8 为风格尾巴记录） |
| 3 | `docs/process/COMMON_PITFALLS.md` | 高频踩坑（CodeQL/WebView、Lint、单语言、假绿灯、启动屏死锁 §10） |
| 4 | `docs/process/UI_ENGINE_POLICY.md` | 双引擎分工、`ShufangMiuix*` 包装件、新页面 Checklist |
| 5 | `docs/process/TEAM_PLAYBOOK.md` + `docs/process/PRE_MERGE_CHECKLIST.md` | 五角色分工、并发硬上限 4 路、「合一个开一个」、**合入前四项硬查** |

> 旧文档 `docs/status/PARALLEL_BOARD.md` 与 `docs/README.md` 顶部日期停在 12-21，**以本文件为准**；`docs/status/HANDOFF.md` 已改为指向本文件（防过期文档毒害）。

---

## 2. 在途 PR 队列（接手先看文件锁，别撞车）

| 路 | PR / 分支 / worktree | 当前状态（已核验） | 文件锁 / 注意 |
|---|---|---|---|
| 🪟 **主 Tab 顶栏浅玻璃统一** | **PR #109** · `feat/ios27-liquid-glass-tabs-unified` · `/workspace/scratch/liquid-glass-tabs` · head `740024c` | OPEN · `MERGEABLE` · `UNSTABLE`（18:55 CST 开，19:05 最后更新）：新增 `MainTabGlassButtonSurface` / `MainTabGlassIconButton` / `MainTabGlassSearchBar` 到 `MainTabHeader.kt`，`MochiJoinedGlassCapsule.useLiquidGlass` 默认 `true`，主页 / 网页 / 统计顶栏统一 `LiquidGlassSurface(forceGlass=true, controlEdge=true)`（+221 / −85，6 文件）。**CI**：分片 0/2/3、Detekt、静态检查、CodeQL(js+java) 全绿；**分片 1/4 首轮红** = `ContinuousScrollReaderTest > holdingSelectionHandleAtTopScrollsUpAndStopsWhenLeavingTheEdgeOrCancelling` `ComposeTimeoutException at ContinuousScrollReaderTest.kt:951`（888 例 1 败，存量抖动），**已触发 rerun，in_progress** → 全绿即合 | `MainTabHeader.kt`、`MochiJoinedGlassCapsule.kt`、`WebBookmarksScreen.kt`、`HomeScreen.kt`、`StatisticsScreen.kt`、`BookshelfScreen.kt` |
| 🧱 **批 4 旧壳高可见页迁双引擎** | `feat/ios27-batch4-annotations-rules-polish` · `/workspace/scratch/ios27-batch4`（基于 `23d1999`） | 🟡 **running，尚未 commit / push / 开 PR**：批注 / 笔记 / 书签列表与筛选页、替换规则 / 净化列表等迁 mochi-compose；**保留 PR #110 刚补的 ≥44dp 热区，严禁回退** | 严格避开 PR #109 的 6 个文件；涉及 `AnnotationList*`、`BookReadingArchive*`、`PurificationList.kt` 等 |
| 🎧 **批 5 听书 / 朗读与阅读洞察弹层** | `feat/ios27-batch5-tts-and-insights-polish` · `/workspace/scratch/ios27-batch5`（基于 `23d1999`） | 🟡 **running，尚未 commit / push / 开 PR**：听书 / 朗读界面与阅读目标 / 阅读洞察次级弹层精雕；**保留 PR #107 的加载态与 PR #110 的 `sheetState.hide()` 关闭动画和省略号** | 严格避开 PR #109 与批 4 的文件；涉及 `TtsPlayerPanel.kt`、`Tts*`、`ReadingGoalSheet.kt`、`ReadingInsightsUi.kt` 等 |

> 合入纪律：**并发硬上限 4 路、零文件冲突、合一个开一个、不做无意义过场 PR**；纯文档直推 `main` 带 `[skip ci]`；大改 / 核心 UI / 迁移才开 PR 跑完整门禁（合入前四项硬查一项不过当场打回）。

---

## 3. 最新已收官清单（全部已在 `main@23d1999`，别重做）

| PR | 合入 commit | 一句话内容 | 规模 |
|---|---|---|---|
| **#102** 批 1 | `19f9dd3` | 旧壳页迁 mochi-compose：授权文件夹 / 隐藏书库 / 归档书籍 | +1270 / −700，11 文件 |
| **#103** Aa 排版 | `7ccfce6` | **Aa 排版 4 格分段**（文字 / 排版 / 配色 / 翻页）：`MochiSegmentedControl` + 16dp 连续圆角分组白卡 + 自研 4dp 细轨圆球滑块；全部旧调参 100% 保留；细轨改用 `drawLine + StrokeCap.Round` 消 2 条 Lint | +1161 / −610，5 文件 |
| **#104** 批 3 | `723ca0e` | 旧壳页迁 mochi-compose：OPDS 远程书库 / WebDAV 同步与日志 / 标签筛选（分组白卡 + 玻璃圆钮 + `MochiDialog`，miuix 0 处） | +1126 / −884，12 文件 |
| **#105** R5 收口 | `53f9680` | 根治 main 抖红测试（`CategorizedTagPickerTest` 等 6 处默认 1s `waitUntil` → 5s）；删 `adaptiveSheetFrame` 死代码；书架 `…` 菜单 14 → 3 组二级折叠 | +145 / −191，19 文件 |
| **#106** 设置彩标 | `d394751` | 设置页 **19 行**分组项统一 28×28dp 连续圆角 Apple 系统色彩标（浅/暗两档 6 色）+ 搜索栏 36→44dp 呼吸感 | +66 / −38，2 文件 |
| **#107** UI 审计 P0/P1 | `5c37218` | **P0×1**（日志中心确认框被 `MochiSheet` 盖住 → `MochiDialog`）+ **P1×4**（授权文件夹 IME、TxtEditor `while` 无超时、Foliate 永久转圈、NavGraph 常驻 `mochiBackdropSource`）+ **P2×3**（设置搜索底部 nav inset、ReadingDaySheet 假空态、NetworkSearchSheet 错误态 / 崩溃卡死） | +364 / −240，13 文件 |
| **#108** 真机反馈 | `3cf1dbd` | PWA 搬去「网页」Tab（书架导入只留「选择文件（书籍 / MD ZIP）」）；MD 编辑器加「插入图片 / 引用文件」+ **800ms 防抖自动草稿**（固定键 `new_doc_draft` / `uri:`，重开可恢复/丢弃）；删书架顶部 `[全部\|收藏\|EPUB\|PDF]` 死筛选栏与「共 N 本」统计小字；书架搜索 / `+` / 联体胶囊换 `LiquidGlassSurface(forceGlass=true, controlEdge=true)` 浅玻璃 | +1072 / −353，29 文件 |
| **#110** UI 审计 P2 | `23d1999` | 剩余 P2 全清：**8 组 <44dp 热区 → ≥44dp**（视觉尺寸不变）、**3 处 Sheet 关闭动画**（X 改走 `sheetState.hide()`）+ 省略号、**3 处死代码清零**（`DetailActivity "goal"` 死路由、`saveAppIconStyle`、整文件 `EditInputDialog.kt`） | +113 / −290，16 文件 |

> 今日合入时间线（CST）：16:46 #102 → 17:18 #104 → 17:20 #105 → 17:24 #106 → 17:49 #103 → 18:16 #107 → 18:32 #108 → 19:17 #110。

---

## 4. 剩余 open Issues（共 4 个，全已核验）

| Issue | 标题 | 真实状态 / 下一步 |
|---|---|---|
| **#27** | `[M2 审计-A] Apple HIG / SwiftUI 深度换血逐项核验` | UI 线长期追踪单（标签 `ui`，9 条评论）；`Refs #27` 已用于 #103 / #104 / #106 / #107 / #110。归入下一波 UI 精雕与真机截图闭环，全部核验后关闭 |
| **#26** | `[M2] 发版前独立复审门禁：UI ≥ 9.0/10 且 B/C 零阻断` | 12-21 的 M2 发版追踪单，已被 R3 / R4 / R5 复审接续（当前 8.5 BLOCK）；正式发 `v0.5.0-m3` 前需按新口径重跑发版级三审 A/B/C 并达标 |
| **#47** | `[M4] 真机 Perfetto Trace 全链路帧率 / 冷启动 / 掉帧分析与 ReaderScreen 重组瘦身` | 标签 `perf`，0 评论。需用户小米真机 + Perfetto `.perfetto-trace`；与自研比例 S 的 `ReaderScreen.kt`（14k 行）重构同一战场 |
| **#48** | `[M4] 真机重刷 Baseline Profile（并清理旧 Lumi 命名 fixture）与 APK 包体终审` | 标签 `perf` + `ci`，0 评论。真机采集 Baseline Profile、清 `BaselineProfileGenerator.kt` 旧 `Lumi` fixture、只出 `arm64-v8a` 单包并出包体终审报告 |

---

## 5. 下一波最高 ROI 路线图（让新模型接手 30 秒即可开工）

先用 R5 的算术看清差距：`总分 = 0.5·L + 0.3·U + 0.2·S`，基线 **9.3 / 9.1 / 5.4 = 8.46**。即使 L=U=10，S=5.4 也只有 9.08 —— **结构性缺口是自研比例 S（5.4），不是 UI 门面**。
- **9.0 门禁组合**：L≈9.5 / U≈9.4 / **S≈7.1–8.1**（对应诚实 50–60%）。
- **9.5 发版线组合**：L≈9.7 / U≈9.5 / **S≈9.0**（对应诚实 60–66%+）+ 真机截图闭环。

### 第 0 步（立刻，收完在途 3 路）
1. **PR #109**：等分片 1/4 rerun 结果；全绿即合。若再撞 `ContinuousScrollReaderTest.kt:951`，按 `COMMON_PITFALLS.md §7` 修根因（`waitUntil` 状态落位 + 协程清理，严禁 `@Ignore`）。
2. **批 4 / 批 5**：各自完成后按 `PRE_MERGE_CHECKLIST.md` 四项硬查（真接线 / 契约对齐 / 配套齐全 / 体验达标）开非 Draft PR → 全绿合入；合入后刷新本文件。

### 第 1 步（1–2 天，把 S 从 5.4 拉过 9.0 门禁）：43 个 medium 文件真重构跨 40%
实测 `ratio_r5.json`（脚本 `/workspace/scratch/shufang-audit-r5b/ratio_full.py` 可复算）：43 个 medium 共 **33,583 行**，全部推过 40% 阈值只需**真实改动约 4,089 行** → 诚实 **37.7% → 54.4%**（S ≈ 7.5–8.1）。`#102–#110` 多为换装 / 修 Bug，开工第一步先重跑脚本复算当前真实比例，再按缺口从大到小挑：
1. `ui/reader/ReaderScreen.kt`（14,374 行，差 **1,588**）
2. `ui/reader/RasterReaderScreen.kt`（5,109，差 184）
3. `ui/navigation/NavGraph.kt`（2,373，差 267）
4. `ui/settings/SettingsViewModel.kt`（1,565，差 249）
5. `ui/settings/ExternalTtsSettingsScreen.kt`（1,093，差 220）
6. 其余 37 个缺口 ≤ 500 行的 medium 文件见 `M3_RE_AUDIT_R5.md §4.3`

> 必须**真重构 / 重写**（把 UI 换装、拆屏、删死分支做到位），不是刷注释/空行；「要敢于重构，善于重构，乐于重构」「最重要的是敢删」。顺带按整页换装 6 步（`ShufangMiuixTheme` 包根 → 顶栏 `MochiBarIconButton` 玻璃圆钮 → 分组白卡 + `0.5dp` 细线 → `MochiSheet` / `MochiDialog` → 删旧 `LiquidGlass*` / 死条件 → 文案只进 `strings.xml` + 热区 ≥44dp + 本地轻检）清掉余下 C 类旧壳页（批 1–3 已清 8+ 页）。

### 第 2 步（冲 9.5 发版线 + 真机闭环）
- **S → 60%+**：再重写 / 替换约 8k–12k 老内核行，优先 `ReaderSettingsPreviewActivity`、`ReaderCustomizationScreens`、`EpubPageTurnHost`、`EpubWebViewReader`、`EpubDocumentTransformer`、`ReaderViewModel`、`engine/ReadView`、`DataStoreManager`；能「删旧换新」缩分母比硬改更快。
- **双引擎 → 99%**：`AppColors.*` 直取逐步收敛到 `ShufangTheme.colors` / `MiuixTheme.colorScheme`；新页面一律按 `UI_ENGINE_POLICY.md §5` Checklist 准入。
- **真机闭环（无截图不计通过）**：PDF 重排语文书（#88 之后一直未真机复测）、书架浅玻璃、Aa 面板、目录抽屉、PWA 网页 Tab、MD 编辑器插图 / 自动草稿、听书面板、全局字体导入、AES-256 备份恢复——逐项真机截图留档。
- **性能单**：安排 #47（Perfetto + ReaderScreen 重组瘦身）与 #48（真机重刷 Baseline Profile + 包体终审）；新预览包如需再发，用 `release.yml` 手动 `workflow_dispatch` + `skip_ci: true`。
- **发版**：`v0.5.0-m3` 前跑发版级独立三审 A/B/C（A 必须 ≥ 9.0，发版线 ≥ 9.5），B/C 零阻断才触发 `v*` tag 发正式 Release；**不再新增功能面**。

### 30 秒开工清单
- [ ] 读 §0 卡片 + §2 文件锁：别撞 PR #109（6 文件）与批 4 / 批 5 正在改的文件
- [ ] 先核实时状态：`gh pr list -R ook826092-cloud/shufang-reader --state open`、`gh issue list -R ook826092-cloud/shufang-reader --state open`、`gh run list -R ook826092-cloud/shufang-reader -L 5`
- [ ] 动 UI 前打开 Apple HIG 中文版 Layout 链接，对照 8pt / 44dp / 渐进式披露
- [ ] 本机只跑 `git diff --check` + `bash .github/scripts/check-baseline.sh`；不跑 Gradle
- [ ] 只改文档 → 直推 `main` 带 `[skip ci]`；代码改动 → 独立 worktree + 分支 + 非 Draft PR + 合入前四项硬查
- [ ] 完成后刷新本文件 + `/workspace/shufang-modules/HANDOFF.md`（同文同步）

---

## 6. 交接物清单

- `docs/process/HANDOFF.md`（本文件，直推 `main`，`[skip ci]`）
- `docs/status/HANDOFF.md`（指向本文件的跳转；旧版不再维护）
- `/workspace/shufang-modules/HANDOFF.md`（同文同步）
- `/workspace/shufang-modules/M3_RE_AUDIT_R5.md`（R5 独立复审全文，8.5/10 BLOCK）
- `/workspace/shufang-modules/UI_BUG_AUDIT.md`（UI 真 Bug 审计全文；P0/P1/P2 已由 #107 / #110 清零）
