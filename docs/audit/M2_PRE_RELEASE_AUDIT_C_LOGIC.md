# 随身书房 · M2 发版前独立三审 C：业务逻辑与运行时暗病深审报告

- **审计角色**：发版前独立业务逻辑审稿官 C（**只读审计**；未改 `origin` 任何代码、未提 PR、未触发 Release）
- **审计对象**：`ook826092-cloud/shufang-reader` · `origin/main` @ **`ef5a2de74fba981a5ab915a1967981dcf97f126d`**（2026-12-21，`chore(deps): upgrade Kotlin to 2.4.21 and align dependencies (#20)`）
- **审阅副本**：`/workspace/scratch/shufang-audit-c`（fresh `git clone --depth 1`，与 audit-a / audit-b 隔离；全程只读）
- **审计方法**：顺着真实运行时调用链做**代码级推演**——入口（`ACTION_SEND` / 导入 / 目录 / 阅读器 / 备份恢复 / WebDAV）→ 校验 → 解析/计算 → 数据库/文件持久化 → 回调 UI → 异常 / 取消 / 重试。未运行真机或模拟器；所有结论均给出 `文件路径:行号` 与可复现代码证据，凡属推断均标注。
- **审计时间**：2026-12-21 PM (Asia/Shanghai)
- **明确结论**：**BLOCK（不可发 M2）** —— 新挖出 **3 项阻断级**（md-engine 目录跳转大面积失效、Markdown「更新源内容」不刷新仍是旧稿、备份/恢复漏掉收藏表导致换机全丢）、**7 项高风险**、**8 项建议加固**。详见下方清单与第五节的必改清单。

---

## 0. 总览

| 级别 | 数量 | 摘要 |
|---|---:|---|
| **阻断级（真机必翻车/丢数据/假功能）** | **3** | C-01 md-engine 目录点击大面积无反应（parser slug 与引擎 slug 口径不同 + `headingIndex` 回退是死代码）<br>C-02 Markdown「更新源内容」确认后 md-engine 仍显示旧快照（WebView/AssetLoader 只按 `bookId` remember）<br>C-03 备份/恢复与 WebDAV 状态同步完全漏掉 `web_bookmarks`（收藏 Tab）与 Markdown 复选框状态：换机恢复后收藏全丢，同机恢复既不恢复也不清理 |
| **高风险（边界场景易炸）** | **7** | C-04 任务复选框按序号存 → 源更新/重排后串位，删书不清理<br>C-05 重复剪藏永远新建重复书籍（「书库里已有这篇文章」分支基本不可达）；剪藏按钮无并发防抖<br>C-06 收藏卡片图片/favicon 的 Coil 请求完全绕过 `SsrfGuard`（DNS_FAILURE 放行 + 302 重定向直达内网 + DNS 重绑定 TOCTOU）<br>C-07 重定向总超时未跨跳累计：分享/剪藏可被拖到 75–150 秒，取消也不中断 OkHttp 阻塞调用<br>C-08 多选导入里只要含一个「多 `.md` 且无 `index.md` 的 ZIP」，其余已选文件被静默丢弃；候选超过 6 个无法选<br>C-09 单文件 Markdown 走默认 `ACTION_GET_CONTENT` 选择器导入后，临时授权过期 → 每次打开阅读器都弹「源文件不可用」<br>C-10 ZIP 包内主入口带 `./`、`\` 或重复斜杠时，`sourceChanged` 永远判「源已更新」，每次打开都弹更新对话框（点更新后仍反复弹） |
| **建议加固（不阻断，但建议排入修复）** | **8** | C-11 删书级联缺 `reading_journal_events` / `book_highlight_*` 行，且 WebDAV 下载的 `webdav-<uuid>` Markdown 快照删书时只删 `document.md`（assets/manifest 残留）<br>C-12 剪藏标题含 `#` 时离线图片文件名带 `#`，Markdown 相对路径会被当 fragment 截断<br>C-13 Markdown 源更新后旧快照版本目录永不删除（每个版本 doc + assets 全量保留）<br>C-14 WebDAV 对 Markdown 只按 `document.md` 算内容身份：仅图片资产变化时不会重传<br>C-15 OG 抓取未把 `gb2312/gbk` 映射到 `GB18030`（剪藏已映射），老中文站点标题/摘要乱码<br>C-16 `SharedTextUrlExtractor` 对紧贴中文的 URL 不截断 CJK；同页不同 `#fragment` 重复收藏<br>C-17 纯链接 `ACTION_SEND` 入站只弹 Toast，不切到「收藏」Tab；离线失败不落库<br>C-18 `markOpened` 永远写 `READING`、从不置 `READ`；`WebBookmarksViewModel.message` 跨 Tab 残留 |

> 与审稿官 B 的重复项（B-01、B-02、S-01、S-02、S-04、B-06 等）不在上述计数内，见第三节交叉核对。

---

## 一、阻断级（发版前必修）

### C-01　md-engine 目录点击大面积无反应（parser slug ≠ engine slug，`headingIndex` 回退是死代码）【本次新挖出】

- **一句话**：Markdown 走 md-engine 阅读时，点目录里绝大多数章节名**没有任何反应**（目录 Sheet 直接关闭，页面不滚动），因为原生用「旧解析器 slug」去调引擎的 `goToAnchor`，而引擎按自己的 slug 规则生成 `h-N-slug`；即便带了 `headingIndex`，`when` 分支让它永远执行不到。
- **代码证据**
  1. 目录点击把 `entry.anchor` 与 `headingIndex` 一起交给 controller：
     - `app/src/main/java/app/shufang/reader/ui/reader/ReaderScreen.kt:4727-4731`
       ```kotlin
       if (isMarkdownNative && mdEngineActive) {
           val headingIndex = uiState.tocEntries.indexOfFirst {
               it.anchor == entry.anchor && it.title == entry.title
           }
           mdEngineController.goToAnchor(entry.anchor, headingIndex)
       ```
  2. `goToAnchor` 的 `when` 只要 `anchor` 非空就**只**调 `goToAnchor(anchor)`，`headingIndex` 回退分支永远不可达（目录条目的 `anchor` 恒非空）：
     - `app/src/main/java/app/shufang/reader/ui/reader/MarkdownEngineReader.kt:110-119`
       ```kotlin
       val js = when {
           !anchor.isNullOrBlank() ->
               "window.ShufangMd && window.ShufangMd.goToAnchor(${JSONObject.quote(anchor)},{smooth:true,flash:true})"
           headingIndex >= 0 ->
               "window.ShufangMd && window.ShufangMd.goToHeading($headingIndex,{smooth:true,flash:true})"
           else -> return
       }
       ```
  3. 目录 `anchor` 来自旧解析器 `MarkdownRenderer.slug`（而不是引擎的 slug）：
     - `app/src/main/java/app/shufang/reader/util/markdown/MarkdownRenderer.kt:73-75`（NFC → 小写 → 删除非 `[\p{L}\p{N}\p{M}\s_-]` 字符 → `[\s_]+` 变 `-`，**不限长度**）
     - `app/src/main/java/app/shufang/reader/util/markdown/native/MarkdownDocument.kt:201-206`（outline anchor 使用 `MarkdownRenderer.slug`）
     - `app/src/main/java/app/shufang/reader/util/parser/MarkdownParser.kt:84`（`tocEntries = parsed.toc.filter { it.level in 1..6 }`）
     - `app/src/main/java/app/shufang/reader/ui/reader/ReaderViewModel.kt:4658`（Markdown 的 `tocEntries` 直接取 `content.tocEntries`）
  4. 引擎自己的 slug 规则完全不同：
     - `app/src/main/assets/md_engine/md-engine.js:37-46`
       ```js
       .replace(/[`*_~\[\]()#>!]/g, '')
       ...
       s = t.replace(/[^\p{L}\p{N}]+/gu, '-').replace(/^-+|-+$/g, '');
       return s.slice(0, 30) || 'section';
       ```
     - 标题 id：`md-engine.js:691-698`（`id: 'h-' + idx + '-' + slug`）
     - 引擎匹配逻辑：`md-engine.js:1804-1816`（`x.id === key || x.slug === key || x.text === key`，不中即 `return false`，无 toast、无回调）
  5. 两边 slug 实测差异（按上述规则逐字符推演，常见中文标题就会中招）：
     | 标题 | 旧解析器 anchor | md-engine slug | 结果 |
     |---|---|---|---|
     | `第一章：概述` | `第一章概述` | `第一章-概述` | ❌ 点击无反应 |
     | `第一章 从鸦片战争到五四运动的历史转折（1840-1919）` | `第一章-从鸦片战争到五四运动的历史转折1840-1919` | `第一章-从鸦片战争到五四运动的历史转折-1840-1919`（且 >30 字符截断） | ❌ |
     | `foo_bar 的概念` | `foo-bar-的概念` | `foobar-的概念` | ❌ |
     | `A - B 结构` | `a---b-结构` | `a-b-结构` | ❌ |
     | `C++ 与 Rust：对比` | `c-与-rust对比` | `c-与-rust-对比` | ❌ |
     | 任意标题超过 30 个字符 | 完整长度 | 只保留前 30 字符 | ❌ |
     | 第二个同名标题 | `标题-2` | `标题`（`x.slug` 仍为 `标题`） | ❌ 找不到 |
  6. **额外**：引擎 `analyze()` 只识别行首 ATX 标题（`md-engine.js:676-704`），CommonMark 解析器还会识别 Setext 标题（`==`/`--` 下划线）、引用块内标题等；一旦源文里有这类标题，`readingHeadings` 与引擎 `state.headings` 的下标还会整体错位，`onRelocate` 的 `h-<N>` → `headingOffsetByIndex(N)`（`ReaderViewModel.kt:2877-2884`）也会对错标题。
- **复现路径**：导入任意含 `# 第一章：概述` 或长标题的 `.md`/Markdown ZIP → 打开（默认走 md-engine）→ 呼出菜单 → 目录 → 点该章节 → 目录面板关闭、页面不动。
- **影响**：Markdown 核心导航（目录跳转）对大量真实书籍失效，属于「用户点了没反应」的假功能；B 把 `ReaderScreen.kt:4727` 列为已通过只是核了「接线存在」，没核 slug 语义。
- **修法方向**（任选其一，建议同时做）：
  1. `goToAnchor` 原生侧改两段式：先 `evaluateJavascript` 调 `goToAnchor(anchor)` 并读返回值，返回 `false` 时再调 `goToHeading(headingIndex)`；或一次性生成 JS `ShufangMd.goToAnchor(a) || ShufangMd.goToHeading(i)`。
  2. 统一 slug：让引擎的 `slugify` 与 `MarkdownRenderer.slug` 完全一致（含不截断、`_`/全角标点规则），或接管 `onToc` 桥（当前 `MarkdownEngineReader.kt:404` 直接 `"onToc" -> Unit`）改用引擎返回的 `id`。
  3. 处理 Setext / 引用块内标题的索引对齐，或引擎只把 ATX 以外标题也计入（保证 `h-<N>` 顺序 = parser `readingHeadings` 顺序）。

---

### C-02　Markdown「更新源内容」确认后，md-engine 仍显示旧快照（假更新）【本次新挖出】

- **一句话**：用户在阅读器里点「更新源内容」后，`MarkdownUpdateManager.update()` 已经生成新快照并把 `book.filePath` 换成新路径、`contentRevision + 1`，但 `MarkdownEngineReader` 的 `WebView`、`WebViewAssetLoader`、`documentPath` 处理器全部是 `remember(bookId)` 捕获的**旧值**，`pageFinished`/`openedOnce` 也仍是 `true`，不会重新加载 / 重新 `openDocument` —— 屏幕继续显示旧文档、旧图片，直到退出重进。
- **代码证据**
  1. `MarkdownEngineReader` 中，只有 `documentFile`/`assetsDirectory` 会随新参数重算，真正干活的 `WebView` 只按 `bookId` remember：
     - `app/src/main/java/app/shufang/reader/ui/reader/MarkdownEngineReader.kt:345-348`
       ```kotlin
       val documentFile = remember(documentPath, contentRevision) { File(documentPath) }
       val assetsDirectory = remember(documentPath) { documentFile.parentFile?.let { File(it, "assets") } }
       var openedOnce by remember(bookId) { mutableStateOf(false) }
       var pageFinished by remember(bookId) { mutableStateOf(false) }
       ```
     - `MarkdownEngineReader.kt:364-394`
       ```kotlin
       val webView = remember(bookId) {
           WebView(context).apply {
               ...
               val assetLoader = WebViewAssetLoader.Builder()
                   .setDomain(BookRenderSession.ASSET_DOMAIN)
                   .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                   .addPathHandler("/assets/md_engine/assets/", SnapshotAssetsPathHandler(assetsDirectory))
                   .addPathHandler("/md-document/", MarkdownDocumentPathHandler(documentFile))
                   .build()
       ```
       闭包捕获的是首次组合时的 `documentFile` / `assetsDirectory`；`bookId` 不变 → `remember` 不重跑。
     - `MarkdownEngineReader.kt:473-479`：`onPageFinished` 里 `if (pageFinished) return; pageFinished = true; ... controller.openDocument(openPayload())`，之后没有任何 `LaunchedEffect` 监听 `documentPath` 或 `contentRevision` 去重新 `loadUrl` / `openDocument`（`LaunchedEffect` 只处理样式与外链图：`:509-518`）。
  2. `MarkdownUpdateManager.update()` 会生成新快照目录并把 `filePath` 指向新的 `document.md`：
     - `app/src/main/java/app/shufang/reader/util/markdown/MarkdownUpdateManager.kt:62-64, 85-92, 119-122`
     - `MarkdownSnapshotStore.commit()` 以 `sha256(manifest)` 作为版本目录名（`MarkdownSnapshotStore.kt:155-162`），所以新内容必然是新路径。
  3. `ReaderViewModel.updateMarkdownSource()` 把新 book 和新 `contentRevision` 交给 Compose，并且 `isLoading` 期间阅读器内容不会被卸载（`ReaderScreen.kt:3231` 只在 `!isLoading && loadError != null` 时提前 return；`readerPage()` 恒被调用 `:6152`），所以同一个 `MarkdownEngineReader` 实例被原地保留：
     - `app/src/main/java/app/shufang/reader/ui/reader/ReaderViewModel.kt:4347-4370`
     - `app/src/main/java/app/shufang/reader/ui/reader/ReaderScreen.kt:3592-3604`（`documentPath = uiState.book?.filePath.orEmpty()`、`contentRevision = uiState.contentRevision`）
  4. 附带：`contentRevision` 因高亮规则等变化时同样不会让 md-engine 重开；而 `assetsDirectory = remember(documentPath)` 即使以后 `contentRevision` 变而路径不变也无重算（但 `webView` 已先卡死，属于次要）。
- **复现路径**：导入一个 Markdown 文件（`sourceUri` 可读）→ 打开阅读器 → 在外部修改源文件（例如在文件夹里改一行字）→ 重新进入/回到阅读器出现「源文件已更新」对话框 → 点「更新」→ 阅读区**内容不变**（新文字、新图片都不出现）；退出阅读器再进才看到新内容。若不退出，ViewModel 里的 `epubLocatorJson`/进度已按新文本计算，界面与进度错位。
- **影响**：M2 重点宣传的 Markdown「源内容更新」在默认 md-engine 路径上是假功能；用户会以为更新失败。
- **修法方向**：
  1. 把 `webView` 的 key 改为 `remember(bookId, documentPath, contentRevision)`（最直接：内容版本变化就销毁重建 WebView，`detach`/`destroy` 旧实例；`controller.attach` 会清队列），或
  2. 保持单 WebView，但在 `LaunchedEffect(bookId, documentPath, contentRevision)` 中重新 `loadUrl(READER_URL)` 并重置 `pageFinished/openedOnce`，同时把 `assetLoader` 改为读取可变引用（`rememberUpdatedState(documentFile)` / 每次创建时新路径）。
  3. 重建时保留 `taskStates` 与恢复进度；`openPayload()` 的 `restore` 用新 `initialRestoreRatio`。

---

### C-03　备份/恢复与 WebDAV 便携状态完全漏掉「收藏」表 `web_bookmarks`（及 Markdown 复选框状态）——换机恢复后收藏全丢【本次新挖出】

- **一句话**：`PortableSnapshot` 与 `PortableSnapshotManager` 的捕获/清空/恢复列表里**没有 `web_bookmarks`**，WebDAV 便携状态同步走的也是同一套 snapshot；结果：
  - **换机 / 卸载重装 / 恢复备份到新设备**：收藏 Tab 的网页收藏卡片 **全部丢失（0 条）**；
  - **同设备恢复旧备份**：既不把收藏回滚到备份时的状态，也不清掉现在的收藏（`replace=true` 时清空清单里没有它），处于「备份里没有、恢复时不管」的悬空状态；
  - **WebDAV 多设备同步**：收藏卡片完全不参与同步；
  - **Markdown 复选框状态**（`MarkdownTaskStateStore` 用 SharedPreferences `shufang_md_engine_tasks`）与 **LogCenter 设置**（SharedPreferences `shufang_log_center`）同样不在 `PortablePreference`（后者只导出 DataStore），恢复/换机后复选框勾选全丢、日志设置回默认。
  - **剪藏文章**本身是作为 `MARKDOWN` 书入库的：会随备份/同步走 `MarkdownSnapshotStore.packageFile` → mdpack 资产 → 恢复时 `unpack`（`PortableSnapshotManager.kt:123-125, 244`），**不会丢**（前提是快照带 `manifest.json`；见 C-11 末尾注意）。
- **代码证据**
  1. `PortableSnapshot` 字段清单无任何 web 收藏字段：
     - `app/src/main/java/app/shufang/reader/data/backup/PortableSnapshot.kt:61-88`（books/folders/bookmarks(书签)/notes/readingRecords/highlightRules/journalEvents/vocabulary/personalDictionary… 没有 `webBookmarks`）
  2. 捕获清单无 `webBookmarkDao()`：
     - `app/src/main/java/app/shufang/reader/data/backup/PortableSnapshotManager.kt:69-199`（`capture(...)` 的 snapshot 构造在 `:186-198`）
  3. `replace=true` 的清空清单同样没有 `web_bookmarks`：
     - `PortableSnapshotManager.kt:264-282`
       ```kotlin
       syncDao.clearBookmarks()   // 这是书籍内的阅读书签，不是 web_bookmarks
       ...
       database.vocabularyDao().deleteAll()
       ```
  4. 恢复路径只写回 `snapshot.books/...`，没有任何 `webBookmarkDao().upsert*`：
     - `PortableSnapshotManager.kt:205-372`（`apply` 全段无 `webBookmarkDao`）
  5. WebDAV 便携状态同步复用同一 capture/apply：`data/sync/WebdavPortableStateSync.kt`（调用 `PortableSnapshotManager.capture/apply`）；全仓 grep `web_bookmarks|WebBookmark` 在 `data/backup`、`data/sync` 下 **0 命中**。
  6. 复选框/日志偏好是 SharedPreferences，`exportPortablePreferences` 只读 DataStore：
     - `app/src/main/java/app/shufang/reader/util/markdown/MarkdownEnginePrefs.kt:7-31`（`shufang_md_engine_tasks`）
     - `app/src/main/java/app/shufang/reader/shufang/feature/diagnostics/LogCenter.kt:51-63`（`shufang_log_center`）
     - `app/src/main/java/app/shufang/reader/data/local/DataStoreManager.kt:3695-3726`
- **复现路径**：收藏 Tab 里通过分享/粘贴保存 3 张卡片 → 设置 → 备份与恢复 → 备份 → 清除应用数据/换机安装 → 恢复备份 → 书架、书签、笔记都在，**收藏 Tab 为空**；若在同一台设备上恢复到更早的备份，收藏仍保留恢复前的 3 张而不是备份时的旧列表。
- **影响**：官方「备份与恢复」承诺覆盖用户数据；收藏是 M2 新增一级 Tab，漏表等于用户数据丢失/不一致。
- **修法方向**：
  1. `PortableSnapshot` 增加 `webBookmarks: List<WebBookmarkEntity> = emptyList()`（同步提升 `CURRENT_VERSION` 并保持旧备份可读），`WebBookmarkEntity` 增加 `toJson/fromJson`；
  2. `capture` 加 `database.webBookmarkDao().getAll()`；`apply` 在 `replace=true` 时加 `webBookmarkDao().clearAll()`，然后按 URL 唯一键 upsert（单机恢复注意保留/覆盖策略：建议 replace 时清空并还原，merge 时按 `updatedAt` 取新）；
  3. 若希望复选框与 LogCenter 设置也进备份：把 `shufang_md_engine_tasks` 序列化为一个 `PortablePreference` 或 snapshot 里的独立字段（按 bookId 映射），LogCenter 设置可选；
  4. WebDAV 的 `WebdavPortableStateSync` 无需额外代码，只要走 PortableSnapshot 即自动携带；注意 `remapWebdavBookIds` 不影响 web 收藏。

---

## 二、高风险（边界场景易炸）

### C-04　Markdown 任务复选框按「序号」持久化 → 源更新/重排后串位；删书不清理【本次新挖出】

- **代码证据**
  - 存储以 `bookId` 为 prefs key、**值是以任务序号为 key 的 map**：
    - `app/src/main/java/app/shufang/reader/util/markdown/MarkdownEnginePrefs.kt:7-31`
  - 序号由引擎 `preprocess()` 按出现顺序重编：`app/src/main/assets/md_engine/md-engine.js:592`（`%%SF_TASK_<n>%%` 注入）、`:1322-1335`（读 token 当作 taskId）、`:2628`（`open` 时取 `options.taskStates`）、`:2025-2036`（`toggleTask` 发 `{id, checked}`）
  - 原生在 `onTaskToggle` 里保存整个 map：`MarkdownEngineReader.kt:329-331, 414-420`
  - 源更新后 `bookId` 不变、内容已是新快照（`MarkdownUpdateManager.kt:62-124`），但 `MarkdownTaskStateStore` 里的旧序号 map 原样挂在新文档上
  - 删书路径 `HomeViewModel.kt:2497` → `BookRepositoryImpl.deleteBook` → `BookDao.deleteBookWithRelatedData`（`BookDao.kt:184-191`）没有任何地方删 `shufang_md_engine_tasks` 的 prefs 条目
- **复现路径**：打开带 `- [ ] 任务A / - [ ] 任务B` 的 Markdown → 勾选第 2 项（id=1）→ 更新源文件，在前面插入一个新任务 → 退出重进阅读器 → 新任务被错误勾上（原第 2 项变成未勾）。删书后 prefs 条目永久残留；重进、**改名不受影响**（bookId 不变，这点已确认）。
- **修法方向**：任务状态改按内容锚点（如任务文本规范化哈希或「所在标题 + 文本哈希」）存，并对同名重复项加序号后缀；或至少在快照更新时把旧序号状态清空/按文本重建；删除书籍时顺带清理 prefs 条目。

### C-05　重复网页剪藏永远新建重复书籍（`DUPLICATE` 分支基本不可达）；剪藏按钮无并发防抖【本次新挖出】

- **代码证据**
  - 剪藏产物 Markdown 每次带新的 `saved_at`（秒级 ISO）与 `reading_minutes` 写入 frontmatter，导致文件哈希每次必然不同：
    - `app/src/main/java/app/shufang/reader/shufang/feature/webclipper/WebClipperModels.kt:146-154, 296-306`
    - `app/src/main/java/app/shufang/reader/shufang/feature/webclipper/ArticleExtractor.kt:641, 655`
  - 入库时 `persistSourceUri = false`（不写 `sourceUri`）、URI 是随机临时路径 `cache/webclips/<uuid>/<stem>.md`、`file://` 取不到 documentKey：
    - `app/src/main/java/app/shufang/reader/shufang/feature/webclipper/WebClipRepository.kt:30-33, 54-86`
    - `app/src/main/java/app/shufang/reader/data/local/AuthorizedStorageManager.kt:143-147`（`DocumentsContract.getDocumentId(file://…)` 抛异常 → `null`）
  - `BookImportPipeline` 查重只看 `sourceDocumentKey` / `sourceUri` / `sourceSha256`；对 MARKDOWN 不走云端查重：
    - `app/src/main/java/app/shufang/reader/ui/home/BookImportPipeline.kt:126-167`
    - `app/src/main/java/app/shufang/reader/ui/home/AuthorizedBookMatching.kt:96-98`（`format == MARKDOWN` 直接返回 null）
  - 因此同 URL 第二次剪藏：sha256 不同、documentKey 为 null、sourceUri 为 null → 必然 `IMPORTED`，`DUPLICATE`→「书库里已有这篇文章」几乎只在同一秒内重复点才可能出现。
  - 并发：收藏页长按菜单触发 `WebBookmarksViewModel.clip(bookmark)` 没有 in-flight 检查（只有 `clippingIds` 用于显示文案），连点两次会并发跑两遍 `clipToLibrary`：
    - `app/src/main/java/app/shufang/reader/shufang/feature/webbookmark/WebBookmarksViewModel.kt:88-107`
- **复现路径**：收藏 Tab 长按同一张卡片 →「存为离线文章」成功；隔几秒再点一次 → 书架里出现两本同名剪藏书；连点两次也可能出现两本。
- **修法方向**：入库前按 `sourceUrl`（或 `title + site`）查重可复用已有 MARKDOWN 书并提示「已剪藏」；或剪藏 Markdown 的 `saved_at` 用「源 URL 稳定键」参与去重；`clipUrl` 进入时 `if (id != null && id in clippingIds.value) return`；`WebClipViewModel.clip` 已做得对，收藏页这条路径补齐即可。

### C-06　收藏卡片图片 / favicon 的 Coil 请求完全绕过 `SsrfGuard`（含 302 重定向直达内网、DNS_FAILURE 放行、DNS 重绑定）【本次新挖出】

- **一句话**：`OpenGraphFetcher` 只用 `sanitizeMediaUrl` 对 `og:image`/`favicon` 做了一次「当时」的校验，随后 `WebBookmarkCard` 用 **Coil 默认全局 ImageLoader（无 SSRF Dns、默认跟随重定向）** 直接请求；攻击者页面可以借 `og:image` 让 App 自动访问内网/本机（无需用户点击）。
- **代码证据**
  1. `sanitizeMediaUrl` 对 `DNS_FAILURE` **原样放行**（注释写「绝不交给 Coil 请求内网」，实际相反）：
     - `app/src/main/java/app/shufang/reader/shufang/feature/webbookmark/OpenGraphFetcher.kt:563-579`（关键行 `:576`）
       ```kotlin
       is SsrfUrlSafetyResult.Blocked -> if (result.reason == SsrfBlockReason.DNS_FAILURE) parsed.toString() else null
       ```
  2. UI 直接用默认 Coil（无自定义 `OkHttpClient`、无 `guard.resolveForConnection`）：
     - `app/src/main/java/app/shufang/reader/shufang/feature/webbookmark/WebBookmarkCard.kt:165-171`（缩略图 `ImageRequest.Builder(context).data(imageUrl)`）
     - `WebBookmarkCard.kt:236-242`（favicon 同样）
     - `app/src/main/java/app/shufang/reader/EBookReaderApp.kt`（全局无自定义 `ImageLoader.Factory`；全仓 Coil `ImageLoader.Builder` 只出现在 `EpubImagePreview.kt:95` 等局部场景）
  3. `OpenGraphFetcher` 自己的抓取请求是安全的（手动逐跳校验 + guard Dns，`:327-334, :452-497`），但 Coil 的二次请求不受这套约束：
     - **向量 A（最稳定）**：`og:image = https://attacker.example/img`（公网合法）→ 服务器 302 `Location: http://127.0.0.1:8080/...`（或 `http://192.168.1.1/...`）→ Coil 默认 `followRedirects=true`，直接打内网；
     - **向量 B**：`og:image` 主机在校验时 DNS 返回 SERVFAIL（`DNS_FAILURE` 被放行），卡片展示时 Coil 重新解析到内网地址；
     - **向量 C**：校验时解析为公网，展示时 TTL=0 重绑定到内网（TOCTOU）。
  4. 同类 TOCTOU 也存在于 md-engine 外链图片：`MarkdownEngineReader.kt:459-466` 用 `guard.validate(raw, resolveDns=true)` 校验后 `super.shouldInterceptRequest` 让 WebView 用**它自己的 DNS**去连，校验与连接之间没有地址固定。
- **复现路径**：自建一个公网页面设置 `<meta property="og:image" content="https://…/redirect-to-internal.png">`，用系统分享给随身书房 → 卡片一出现即触发对内网地址的 GET；抓包或本地起 HTTP 服务即可看到请求。
- **修法方向**：
  1. `sanitizeMediaUrl` 不要对 `DNS_FAILURE` 放行；卡片图/图标显示改为通过 App 自建的、带 `guard.resolveForConnection` 且 `followRedirects(false)` + 逐跳校验（或仅允许同源/已校验地址）的 `ImageLoader`（Coil `OkHttpNetworkFetcherFactory` 注入 guarded client），并限制仅 https；
  2. 或最稳妥：抓取阶段就把 `og:image` 下载到本地（像剪藏那样过 `fetchBinary` + 魔数校验，≤ 2MB）缓存为封面，卡片只加载本地文件；失败则不显示缩略图；
  3. md-engine 外链图也应为 WebView 提供固定解析结果（拦截后由原生 guarded OkHttp 代取），而非校验后放行 `super.shouldInterceptRequest`。

### C-07　重定向「总超时」未跨跳累计：分享/剪藏可被拖 75–150 秒，取消也不中断 OkHttp【本次新挖出】

- **代码证据**
  - 两个客户端都设了单次 `callTimeout(15s / 25s)`，但重定向循环每一跳都是**新的 `client.newCall(request).execute()`**，`callTimeout` 只约束单跳：
    - `OpenGraphFetcher.kt:325-333`（`callTimeout(15s)`）、`:363-560`（while 循环里 `client.newCall(request).execute()` `:387`，最多 `MAX_REDIRECTS=5` 跳 `:452`）
    - `WebClipperService.kt:203`（25s）、`:656-900`（`fetchResourceSafe` 每跳新 call `:703`，5 跳 `:784`）
  - 注释宣称「整个调用（含逐跳重定向）硬上限 15s / 25s」（`WebBookmarkModels.kt:29-33`、`WebClipperModels.kt:45-49`），实际未实现：5 次重定向 × 每跳 15s ≈ 90s（剪藏 HTML 5×25s≈150s+）。
  - 分享入站 `MainActivity.kt:306-330` 是 `lifecycleScope.launch` 无取消入口；收藏页 `WebBookmarksViewModel.ingest` 的 `clearAddState` 只 `addJob?.cancel()`，协程里 `withContext(Dispatchers.IO)` 的阻塞 `execute()` 不会因协程取消而中断，线程被占住直到超时。
- **复现路径**：服务器返回 302 链，每跳先挂 7–8 秒再 302；分享链接后 Toast 长时间无响应；点「取消」后台请求仍在跑。
- **修法方向**：把 `OkHttpClient` 的 `callTimeout` 设为 0，改用 `System.nanoTime()` 在跳与跳之间计算剩余预算并作为下一跳 `callTimeout`（或 `withTimeout` + 取消 `Call`），累计到 15s/25s 硬停；在 `fetchAsync` 里用 `suspendCancellableCoroutine` 包装 `enqueue` 并在取消时 `call.cancel()`。

### C-08　多选导入含一个「多 `.md` 无 `index.md` 的 ZIP」→ 其余已选文件被静默丢弃【本次新挖出】

- **代码证据**
  - `handleImportSelection` 只要发现任意候选是 `needsPicker` 的 ZIP，就把**整批导入替换成只导这个 ZIP**；选中的其它书（以及其它 ZIP）既未提示也没导入：
    - `app/src/main/java/app/shufang/reader/ui/navigation/NavGraph.kt:710-747`
      ```kotlin
      val ambiguous = withContext(Dispatchers.IO) {
          candidates.firstNotNullOfOrNull { candidate ->
              ...
              if (inspection.needsPicker) candidate.uri to inspection.candidates else null
          }
      }
      if (ambiguous != null) {
          markdownZipPick = Triple(ambiguous.first, ambiguous.second, targetFolder)
      } else {
          homeViewModel.importBooks(uris = candidates.map { it.uri }, ...)
      }
      ```
  - 选择器最多显示 6 个候选（`zipCandidates.take(6)`，`NavGraph.kt:630`），第 7 个及以后的主入口无法选择。
  - 外部「打开方式」导入多 `.md` ZIP（`MainActivity.kt:504-514`）在 `preferredEntry == null` 时直接判 `UNSUPPORTED`，没有选择器入口。
- **复现路径**：文件选择器同时勾选 `a.epub`、`b.pdf` 和一个含 `ch1.md` + `ch2.md`（无 `index.md`）的 `pack.zip` → 弹出主入口选择 → 选 `ch1.md` → 结果只有 `pack.zip` 入库，`a.epub`、`b.pdf` 没有任何提示地消失。
- **修法方向**：把「选中主入口」的 ZIP 单独走选择器，其余候选立即并行导入；选择完成后再把该 ZIP 追加导入；或把选择器做成可多选每 ZIP 入口的页面；`take(6)` 改为可滚动列表。

### C-09　单文件 Markdown 走默认 `ACTION_GET_CONTENT` 选择器导入后：授权过期 → 每次打开都弹「源文件不可用」【本次新挖出】

- **代码证据**
  - 默认导入入口是 `ACTION_GET_CONTENT` 多选（`EbookContentPickerContract.kt:19-25`），它给的 URI **无持久化授权**；`OpenMultipleDocuments` 才是持久授权的兜底。
  - Markdown 导入时试图拿持久化授权，异常被 `runCatching` 吞掉：
    - `app/src/main/java/app/shufang/reader/ui/home/BookImportPipeline.kt:173-175`
      ```kotlin
      if (format == BookFormat.MARKDOWN && document.localFile == null) {
          runCatching { context.contentResolver.takePersistableUriPermission(document.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      }
      ```
    随后 `sourceUri = incomingUri`（`:224`）仍被写进 book。
  - 每次打开阅读器，`loadBook()` 对 Markdown 有 `sourceUri` 的书调 `sourceChanged(...)` 再读源 URI；临时授权过期后 `openInputStream` 抛异常 → 被兜底成 Toast「源文件不可用」，但**快照本身完全可读**，是误报：
    - `app/src/main/java/app/shufang/reader/ui/reader/ReaderViewModel.kt:4418-4432`
    - `app/src/main/java/app/shufang/reader/ui/reader/ReaderScreen.kt:1439-1441`（Toast）
  - 另外，一旦源 URI 失效，该书的「更新源内容」也永远不可用（合理），但错误提示应当是「无法检查更新」而不是每次打开都弹的「源文件不可用」。
- **复现路径**：从书架「导入」经小米安全访问/系统选择器选一个 `.md` 文件 → 打开阅读器正常 → 划掉最近任务或重启手机 → 再打开该 Markdown 书 → 每次进入都弹 Toast「源文件不可用」。
- **修法方向**：单文件 Markdown 导入时把源文件（含同目录相对图片？单文件无法）复制一份「更新检测用」或直接不写 `sourceUri`（仅 Safari 文件夹/持久授权来源才保留 `sourceUri`）；或把 `sourceChanged` 的权限/文件不存在错误静默处理为「源不可用 = 不提示更新」，不要 Toast 打扰每次打开。

### C-10　ZIP Markdown 主入口带 `./`、`\` 或重复斜杠时，`sourceChanged` 永远判「已更新」，每次打开都弹更新框【本次新挖出】

- **代码证据**
  - 导入时 manifest 的 `zipEntry` 与 `preferredEntry` 都经过 `normalizeSnapshotPath`（`MarkdownSnapshotStore.kt:82, 109-117`；`MarkdownZipPackage.kt:69-74`），例如条目 `./book.md` 会存成 `book.md`、`docs\\ch1.md` 存成 `docs/ch1.md`。
  - 但更新检测里拿**原始条目名**和规范化后的目标比：
    - `app/src/main/java/app/shufang/reader/util/markdown/MarkdownSnapshotStore.kt:182-204`
      ```kotlin
      val normalizedTarget = MarkdownEnginePolicy.normalizeSnapshotPath(entryName, requireImageExtension = false) ?: return@runCatching null
      ...
      val entry = zip.entries().asSequence().firstOrNull { !it.isDirectory && it.name == normalizedTarget }
      ```
    对 `./book.md`：`normalizedTarget = "book.md"`，而 `it.name = "./book.md"` → 找不到 → 返回 `null` → `sourceChanged` 的第 175 行 `current != original` 永远为 `true`。
  - 点「更新」后 `MarkdownUpdateManager.update()` 重新生成快照（内容没变时 `commit()` 复用同目录，见 `MarkdownSnapshotStore.kt:159`），manifest 仍写规范化 `zipEntry`，下次打开还是判已更新 → 循环弹框。
  - `ZipInputStream` 分支（`:191-202`）同样用 `entry.name == normalizedTarget` 比较原始名，且对 content URI 的 zip 还会每次完整解压查找。
- **复现路径**：用 `zip -r pack.zip .` 或 Windows 工具把 `book.md` 打进包（条目名经常带 `./` 或 `\`），导入后每次打开都弹「源文件已更新」；点更新后退出重进仍弹。
- **修法方向**：`sha256ZipEntry` 与 `extractZipSnapshot` 统一用 `normalizeSnapshotPath(entry.name, requireImageExtension = false) == normalizedTarget` 匹配（与 `:114-116` 已有写法一致）；ZIP 源在 `sourceChanged` 前若权限失效等错误避免误判已更新。

---

## 三、建议加固（不阻断，但建议排进修复班次）

| 编号 | 事项 | 证据 | 说明/修法 |
|---|---|---|---|
| **C-11** | 删除书籍级联不完整 + WebDAV 下载的 Markdown 快照删书不清理 | `app/src/main/java/app/shufang/reader/data/local/dao/BookDao.kt:184-191`（只删 bookmarks/notes/reading_records/book_tag_cross_refs/books）；`ReadingJournalDao.kt:10`（`VISIBLE_BOOK = bookId NOT IN (SELECT id FROM books WHERE isHidden=1)`，已删书的 bookId 不在 books 表里 → 仍被统计/导出，`deleteByBook:48-49` 全仓无调用）；`FileUtils.kt:267-279` 的删除白名单只匹配 `[a-f0-9]{64}`，而 WebDAV 下载的 Markdown 用 `MarkdownSnapshotStore.commit(isolated=true)` 生成 `webdav-<uuid>` 目录（`MarkdownSnapshotStore.kt:157`，`WebdavSyncManager.kt:957-960`）→ 删书只删 `document.md`，`manifest.json` 与 `assets/` 残留；同样 `book_highlight_settings` / `book_highlight_rule_states` / `highlight_rule_exclusions` 无 `deleteByBook` | 在 `deleteBookWithRelatedData` 里加 `readingJournalDao.deleteByBook` 与高亮规则三表的按 bookId 清理；`deleteAppManagedBookFile` 放宽为 `document.md && bookDirectory.parent == markdownRoot` 即删整个 `bookDirectory`（或匹配 `(?:[a-f0-9]{64}|webdav-[0-9a-f-]{36})`）。另：`PortableSnapshotManager.kt:83-97` 的 `addSource` 对 `packageFile` 抛错（如历史遗留、无 `manifest.json` 的 Markdown 书）只是 `runCatching` 返回 null 静默跳过，备份里丢书本体、恢复后该书 `filePath` 为空；建议 capture 时对这类书写入可恢复的原文件或标记告警 |
| **C-12** | 剪藏标题含 `#` 时离线图片相对路径被 fragment 截断 | `ArticleExtractor.kt:46`（`ILLEGAL_CHARS` 未含 `#`、`%`）；`WebClipperService.kt:462`（`assetName = sanitizeStem(stem, 32) + "-NN.ext"`）；`WebClipperService.kt:486-498`（改写为 `assets/<stem>-01.jpg`）；`MarkdownEngineReader.kt:162`（`path.substringBefore('#')`） | 标题 `C# 教程` → `assets/c#-...-01.jpg`，WebView 请求在 `#` 处截断 404。`ILLEGAL_CHARS` 增加 `#%`（或 assetName 改用独立哈希/序号命名，不依赖标题）；此项与 B-01 叠加，修 B-01 后才会暴露 |
| **C-13** | Markdown 源更新后旧快照永不回收 | `MarkdownUpdateManager.kt:62-64, 85-92, 119-122`；`MarkdownSnapshotStore.kt:155-162` | 每次更新生成新 `sha256(manifest)` 版本目录并改 `book.filePath`，旧版本（doc + assets，单包上限 256MB）留在 `books/markdown/<bookId>/`，只有整书删除才清。更新成功后可删除 `oldPath.parentFile`（同 bookId 且无其他引用），或保留最近 N 版 |
| **C-14** | WebDAV 对 Markdown 只按 `document.md` 算身份：仅图片资产变化不重传 | `WebdavSyncManager.kt:1668-1700`（`resolveContentIdentities` 对 `book.filePath` 即 `document.md` 求 sha）；`WebdavSyncManager.kt:1745-1780, 1819-1837`（manifest 与上传都是 mdpack，含 assets）；`WebdavContentIdentity.kt:29-32` | 若用户只替换了 `assets/` 里的图片而正文不变，本地身份不变 → 不触发上传；另一台设备仍看旧图。可把 Markdown 的 verified 身份改为 `packageFile` 的哈希/大小（需同步改 `sync` 基线），至少记录 assets mtime 变化 |
| **C-15** | OG 抓取未映射 GB2312/GBK→GB18030（剪藏已做） | `OpenGraphFetcher.kt:251-255` 直接 `Charset.forName(name)` vs `WebClipperService.kt:135-146` 的映射表 | 大量老中文站点声明 `charset=gb2312` 但含 GBK 扩展字，OG 卡片标题/摘要出现 ``；直接复用 `HtmlCharsetDecoder.resolveCharset` 的映射 |
| **C-16** | URL 提取/去重小问题 | `WebBookmarkModels.kt:313-322, 337-343`（正则 `https?://[^\s<>"'\`]+` 会把紧贴 URL 的中文算进 URL）；`OpenGraphFetcher.kt:98-110` / `WebBookmarkRepository.kt:23-38`（`url` 保留 `#fragment` 与 `utm_*` 等跟踪参数） | 分享文本如 `看这个 https://b23.tv/abc好看` 会去抓 `…/abc好看`；同一文章带不同 `#section`/`utm_source` 分享会生成多张卡片。可去掉 URL 末尾 CJK、入库前 `fragment=null` 并剥 `utm_*` 等（剪藏已有 `ArticleUrls.buildSanitizedHttpUrl` 可复用） |
| **C-17** | 分享入站只弹 Toast + 断网失败不落库 | `MainActivity.kt:306-330`（不设置导航到「收藏」Tab；`requestedOpen...` 都没有收藏 Tab 目标）；`WebBookmarksViewModel.kt:37-62` + `WebBookmarkRepository.kt:23-46`（抓取失败不建记录，离线分享直接丢链接） | 冷启动/其它 Tab 下分享成功用户看不见收藏；建议 MainActivity 加 `DESTINATION_FAVORITES` 并在冷启动/分享后落到收藏 Tab；离线时可先存一条「待抓取」占位（`fetchError` 已有字段），联网后重试 |
| **C-18** | 收藏阅读状态小问题 | `WebBookmarkRepository.kt:66-69`（`markOpened` 永远写 `READING`）；`WebBookmarksViewModel.kt:28-29`（`message` 是 VM 共享 StateFlow，收藏页不可见时设置的 Toast 文案会在下次进入收藏页时补弹） | 阅读状态可加「打开后经过一次完整刷新/长按标记已读」置 `READ`；`message` 改为一次性事件或按屏消费 |

---

## 四、与审稿官 B 重复已知（仅交叉核对，不重复计数）

| B 编号 | 与本次链路的关系 |
|---|---|
| **B-01** | `WebViewAssetLoader` 先注册 `/assets/` 导致 `/assets/md_engine/assets/` 被截胡：**网页剪藏离线图片、Markdown ZIP/SAF Vault 相对图片**在真机全部 404。本次 C-12（`#` 文件名）是在 B-01 修好之后仍会剩的第二个问题；本次未把它算作新阻断项 |
| **B-02** | `NetworkLogInterceptor` 未挂到任何 OkHttpClient（LogCenter 请求日志空壳）。本次检查 `OpenGraphFetcher` / `WebClipperService` / `MarkdownExternalSvgFetcher` / `SsrfGuard` 自建 client 时也证实确无挂载 |
| **S-01** | FB2 在远端书库（OPDS / WebDAV 云端）仍被过滤（`RemoteBookFiles.kt:9-38`）。本次核查本地 FB2 导入→解析→阅读→备份路径可用，远端问题归 B |
| **S-02** | WebDAV 默认目录 `LumiBooks` 与文案「默认为 随身书房」不一致（`WebdavConfig.kt:12,36` 等）。本次核对 markdown/FB2 文件名后缀与同步逻辑时未见其它命名冲突 |
| **S-04** | `LocalShufangBrowserState` 只在 Host 内提供，收藏页点击卡片多绕一圈 `AppBrowser.open`→ `ACTION_OPEN_IN_APP_BROWSER` → 仍能打开；业务逻辑无影响 |
| **B-06** | `docs/app-config.json` 404 导致「检查更新」网络错误（非本次范围） |

---

## 五、本次已核查、未见新问题的部分（带证据结论，便于对照）

1. **Room 迁移链**：`AppDatabase` version 35 与 `DatabaseMigrations.kt` 的 `MIGRATION_1_2 … 34_35` 连续无缺口，`AppModule.kt:70-98` 全部注册，无 `fallbackToDestructiveMigration`；`MIGRATION_34_35` 建表/两个索引与 `WebBookmarkEntity`（`WebBookmarkModels.kt:101-127`）列名、可空性、类型、唯一索引一一对应（与 B 的结论一致，复核通过）。
2. **`SsrfGuard` 本体**（`shufang/net/SsrfGuard.kt`）：逐条核对 IPv4 保留段（0/8、10/8、100.64/10、169.254/16、172.16/12、192.0.0/24、192.0.2/24、192.88.99/24、198.18/15、198.51.100/24、203.0.113/24、224+）、IPv6（`::ffff:` 映射、`::`/`::1`、IPv4-compatible、NAT64 `64:ff9b::/96`、6to4 `2002::/16`、Teredo `2001::/32`、ULA `fc00::/7`、链路本地/site-local、文档段、组播）、主机名（`localhost`/`.local`/`.internal`/`.lan`/`.home.arpa` 与 `%` zone id）、`OkHttp Dns` 连接期二次解析并返回已校验地址、逐跳重定向 + 循环检测；fetcher 侧核心链路正确。**缺口只在外部下游（C-06 的 Coil/WebView）**。
3. **OpenGraph / WebClipper 抓取器**：`followRedirects(false)` + 手动每跳 `guard.validateHttpUrl` + 最多 5 跳 + 循环检测；HTML 128KB/5MB 读取上限、图片 2MB/12MB/32 张、魔数识别（不收 SVG）、临时文件原子 move、`ResponseBody`/流 `use` 关闭；`WebClipRepository` `finally` 清理临时目录；`BookImportPipeline` 失败/取消时 `NonCancellable` 回滚 DB 行 + 文件 + 封面（`BookImportPipeline.kt:262-274`）——**未发现孤儿 DB 记录**。
4. **剪藏入库后的备份/读取**：剪藏文章以 `MARKDOWN` 书入库，`MarkdownSnapshotStore.packageFile` 打包 manifest + document.md + assets，恢复时 `unpack` 校验版本、`sourceSha256`、条目路径、assets sha 与未声明文件（`MarkdownSnapshotStore.kt:236-271`），链路正确（C-03 的问题是 `web_bookmarks` 表，不是剪藏书）。
5. **Markdown ZIP / SAF Vault 快照路径安全**：`normalizeSnapshotPath` 与 `safeRelativePath` 均拒绝绝对路径、`..`、`\`、`:`、NUL、超长；ZIP 解包 `canonicalFile` 前缀校验；UTF 文本解码在读取前做大小上限——未发现穿越。
6. **WebDAV 同步主干**：`fullSync` 3 次 `ManifestConflict` 重试、`commitVersionedJson` 优先强 ETag 条件写（412 → 冲突重试）、无强校验器时先下载指纹比对；Markdown mdpack 下载 `unpack(..., isolated=true)` 失败时 `finally` 删除临时 destination/version 目录；删除远端文件前重读 manifest 防误删正在被其它设备引用的文件（`WebdavManifestCommit.kt`、`WebdavSyncManager.kt:110-163, 950-1010, 1560-1610, 2220-2230`）。
7. **阅读器生命周期/进度**：`saveProgress` 的 `progressWriteMutex` + `progressWriteVersion` 防旧写覆盖、`scheduleProgressSave` 防抖、`ON_PAUSE → onAppBackgrounded → saveProgress`；旋转因 `MainActivity` manifest `configChanges` 声明不会重建 Activity；`MarkdownEngineReader`/`EpubWebViewReader` 均在 `DisposableEffect` 中 `destroy()`；预测性返回 `ConfigurableBackNavigation.kt:96-130` 的 `PredictiveBackHandler` 取消时回弹、完成时只回调一次；TTS 前台服务对 `playbackState` 的 `collect` 同步 MediaSession/通知/唤醒锁、`IDLE` 自停、`onTaskRemoved` 中断——抽查未见新的确定性缺陷（未在真机实测）。
8. **静默失败扫描**：`shufang/**` 下 `catch {}` 空块 0 处，`runCatching` 9 处（外部 `startActivity`、JSON 解析、asset 读取等非关键路径）；`SettingsDetailScreens.kt:2027,2038` 的空 catch 外层由 `SettingsViewModel.backup/restore` 写入 `backupStatus` 错误信息，用户仍可见失败原因。核心导入/剪藏/收藏链路都有结构化失败反馈。

---

## 六、必改清单与结论

### 结论：**BLOCK —— 当前 `origin/main`（`ef5a2de`）不可发 M2。**

**发版前必须修（阻断级 3 项）**

1. **C-01** md-engine 目录跳转：统一 slug 或让 `goToAnchor` 返回 `false` 时真正回退 `goToHeading(headingIndex)`（当前 `when` 分支永远走不到）；处理 Setext/引用块标题的索引对齐。
2. **C-02** Markdown「更新源内容」后刷新 md-engine：WebView/AssetLoader 需随 `documentPath/contentRevision` 重建或重新 `loadUrl + openDocument`。
3. **C-03** 把 `web_bookmarks` 纳入 `PortableSnapshot`（+ 版本兼容、`replace` 清空与合并策略），并决定 Markdown 复选框（`shufang_md_engine_tasks`）是否纳入备份；不修则换机恢复收藏全丢、同机恢复状态不一致。

**强烈建议同批修（高风险，顺序按用户可感知度）**

4. **C-05** 剪藏去重（按 `sourceUrl`/已有标题）+ 收藏页剪藏 in-flight 防抖。
5. **C-04** Markdown 复选框状态改内容锚点（或更新时重建），删书清 prefs。
6. **C-08** 多选导入中的 ZIP 主入口选择不要吞掉其它已选文件；候选列表不限 6 项。
7. **C-06** 收藏卡片图片/favicon 的 Coil 请求纳入 SSRF 防护（禁用 `DNS_FAILURE` 放行、用 guarded ImageLoader 禁重定向或抓取期本地缓存）。
8. **C-07** 重定向总超时跨跳累计，并让取消能 `call.cancel()` 中断 OkHttp。
9. **C-09** 单文件 Markdown 的临时授权来源不要每次打开都弹「源文件不可用」（仅持久授权/可读源才写 `sourceUri`）。
10. **C-10** ZIP 主入口条目匹配统一走 `normalizeSnapshotPath`，消除每次打开误弹更新框。

**可排入发版后首轮**：C-11 ～ C-18（删书级联、WebDAV 快照清理、`#` 文件名、旧快照回收、Markdown 资产变更同步、GB18030 映射、URL 细节、分享落点、阅读状态）。

---

> 备注（审计局限）：本报告为只读静态审计 + 调用链推演，未在真机/模拟器复跑；C-01 的 slug 差异用与 Java/Kotlin 正则等价的逐字符推演核对（`\p{L}\p{N}` 分类、`\s`、`_`/`-`、30 字符截断），C-02/C-03/C-05 等均有明确源码行为链。若修复后需要我复审 diff，可基于新的 `origin/main` 再做一次针对性核验。
