# 随身书房 · M2 独立复审 C：业务逻辑与运行时暗病复核报告（Issue #29）

- **复审角色**：独立复审官 C（**只读审计**；未改 `origin` 任何代码、未提 PR、未动 Issue #29）
- **复审对象**：`ook826092-cloud/shufang-reader` · **`origin/main` @ `704545547f0b2560e856de43dd23727d3e543d6e`**（2026-12-21，含 PR #22 / #23 / #24 / #25 / #51 / #52）
- **只读快照**：`/workspace/scratch/shufang-reaudit-c`（由 GitHub tarball `7045455` 解出，与现有工作目录隔离）
- **对照依据**：`/workspace/shufang-modules/M2_PRE_RELEASE_AUDIT_C_LOGIC.md`（上一轮 C-01–C-18 原文）、GitHub Issue #29
- **方法**：按真实调用链逐项核对当前 `main` 源码（文件+行号），并重点复查 PR #22 × #23 合并接触面：`WebBookmarkCard.kt`、`WebBookmarksViewModel.kt`、`WebBookmarksScreen.kt`、`NavGraph.kt` 及 `PortableSnapshot*`/`Webdav*` 联动。未跑真机/模拟器。
- **复审时间**：2026-12-21（Asia/Shanghai）

---

## 0. 复审结论

> **结论：BLOCK（不建议直接发 M2）**
>
> 上一轮 3 项阻断（C-01–C-03）与 7 项高风险（C-04–C-10）**核心问题均已修复并带回归测试**；
> 但本轮按“拿真实文件+行号说话”复核 PR #22/#23 合并与 C-03 修复面时，**新发现 2 项阻断（N-01、N-02）+ 1 项高风险（N-03）**，且均落在 M2 新增/宣传中的「收藏」与 WebDAV 同步链路：
>
> 1. **N-01（阻断，假功能/丢状态）**：收藏 Tab 的「喜欢」心形与「喜欢」分段只存在 `WebBookmarksViewModel` 内存里，**杀进程/重启全部归零**，且不进备份/WebDAV；用户点过的心标等于没存。
> 2. **N-02（阻断，删了又复活）**：`web_bookmarks` 纳入 `PortableSnapshot` 后没有删除墓碑，WebDAV 合并按 URL 取并集、且状态同步以 `replace = false` 应用——**删掉一张收藏卡片，下一次同步又被远端并集写回**；另一台设备删不掉。
> 3. **N-03（高风险，跨设备错配）**：`remapWebdavBookIds()` 重映射了书籍/书签/笔记等全部 bookId 字段，**却漏了 `markdownTaskStates` 的 bookId key**——WebDAV 跨设备时 wire id ≠ 本地 id 的 Markdown 书，复选框状态挂到错误的书/丢失（C-04 修复成果在 WebDAV 路径上漏接线）。

另有 **4 项修复残留边角（R-01–R-04，非阻断）**：C-01 的 Setext/缩进/引用内标题索引对齐仍未处理；C-10 的 ZIP 读取失败仍会误判「已更新」；C-07 的图片循环缺协程取消检查；C-08 的外部“打开方式”多入口 ZIP 仍直接 `UNSUPPORTED`。

---

## 1. 逐项状态总表（可直接同步 Issue #29）

### 原阻断级（C-01–C-03）

| 编号 | 状态 | 一句话结论 | 关键证据（当前 main） |
|---|---|---|---|
| **C-01** | ✅ **已修复（有残留 R-01）** | 引擎 `slugify` 与原生 `MarkdownRenderer.slug` 完全对齐（NFC/小写/去标点/不截断/重名 `-2`），且点击目录改为 `goToAnchor(a) \|\| goToHeading(i)` 两段式回退，不再被 `when` 分支遮蔽 | `MarkdownEngineReader.kt:113-116,145-159`；`md-engine.js:37-49,691-707,1821-1836,2819-2824`；`MarkdownRenderer.kt:73-75`；`MarkdownDocument.kt:200-206`；测试 `MarkdownEngineReaderWiringTest.kt`（slug 对照 + 回退 JS） |
| **C-02** | ✅ **已修复** | `MarkdownEngineReader` 的 WebView / AssetLoader / `openedOnce` / `pageFinished` 全部改为 `remember(Triple(bookId, documentPath, contentRevision))` 并 `DisposableEffect(webView)` 重建销毁；`updateMarkdownSource()` 生成新快照后 `contentRevision + 1` | `MarkdownEngineReader.kt:500-501,517-520,522-531,640-664,666-671`；`ReaderViewModel.kt:4347-4370`；`ReaderScreen.kt:3600-3603`；测试 `rebuiltLoaderServesTheNewSnapshotDocumentAndAssets` |
| **C-03** | ✅ **已修复（核心）** | `PortableSnapshot` v2 新增 `webBookmarks` 与 `markdownTaskStates`；`capture` 读 `webBookmarkDao.getAll()`；`replace=true` 先 `clearAll()` 再按 URL upsert；`merge` 按 URL + `updatedAt` 取新；WebDAV 复用同套 capture/apply；旧版 v1 备份缺字段默认为空 | `PortableSnapshot.kt:89-92,127-130,136-139,176-184,450-480`；`PortableSnapshotManager.kt:199-202,288,367-376,379-382`；`PortableSnapshotMerger.kt:150-153`；测试 `PortableWebBookmarkBackupTest.kt`。**但引出 N-02 / N-03** |

### 原高风险（C-04–C-10）

| 编号 | 状态 | 一句话结论 | 关键证据（当前 main） |
|---|---|---|---|
| **C-04** | ✅ **已修复（残留 N-03）** | 复选框改内容锚点 `t:<规范化文本>#<同文本序号>`；引擎 `onTaskToggle` 发 `key`，原生存 `t:` 键；删书 `MarkdownTaskStateStore.clear()`；旧数字键自动丢弃 | `md-engine.js:590-601,1342-1350,2042-2055,2647`；`MarkdownEnginePrefs.kt:14-52`；`MarkdownEngineReader.kt:501-503,582-590`；`HomeViewModel.kt:2507-2513` |
| **C-05** | ✅ **已修复** | 剪藏入库带稳定 `sourceDocumentKey = "webclip:" + 规范化 URL`，重复剪藏命中 `DUPLICATE` → 提示「已剪藏过」；收藏页 `ClipInFlightGuard` 拦截同一卡/URL 并发连点 | `WebClipRepository.kt:61-84`；`BookImportPipeline.kt:128-140`；`AuthorizedBookMatching.kt:55-68`；`WebBookmarksViewModel.kt:105-136` |
| **C-06** | ✅ **已修复** | 收藏卡片封面与 favicon 改用专用 `WebBookmarkImageLoader`（`SsrfGuard` 连接期 DNS + `followRedirects(false)` + `SsrfRedirectInterceptor` 逐跳校验）；`sanitizeMediaUrl` 对任何 `Blocked` 一律丢弃（含 DNS_FAILURE）；md-engine 外链图也改为原生 guarded OkHttp 代取 | `WebBookmarkCard.kt:117,132-135,184,186-188`；`WebBookmarkImageLoader.kt:21-39`；`SsrfRedirectInterceptor.kt:14-45`；`OpenGraphFetcher.kt:606-620`；`MarkdownEngineReader.kt:314-405`（`MarkdownExternalImageFetcher`） |
| **C-07** | ✅ **已修复（有残留 R-03）** | OG 抓取与剪藏客户端移除单跳 `callTimeout`，改为 `deadlineNanos` 跨跳累计、每跳 `call.timeout().timeout(remainingMs)`；`fetchAsync/clipAsync` 用 `invokeOnCompletion(onCancelling=true)` 取消当前 `Call` | `OpenGraphFetcher.kt:333-356,412-418`；`WebClipperService.kt:203-236,673-674,725-737`；测试 `WebBookmarkHardeningTest.kt` |
| **C-08** | ✅ **已修复（主流程，残留 R-04）** | 多选导入时非歧义文件先 `importBooks`，歧义 ZIP 逐个排队选主入口（`remaining` 队列），不再吞掉其它已选文件；选项列表不再 `take(6)`，全部候选可点 | `NavGraph.kt:449-454,623-650,712-762` |
| **C-09** | ✅ **已修复** | 只有 `takePersistableUriPermission` 成功才写 `sourceUri`；`loadBook()` 对 `sourceChanged` 异常（授权失效/文件移走）静默跳过，不再每次打开弹「源文件不可用」 | `BookImportPipeline.kt:173-183,232`；`ReaderViewModel.kt:4420-4432` |
| **C-10** | ✅ **已修复（有残留 R-02）** | `sha256ZipEntry` 与 `extractZipSnapshot` 全部改为 `normalizeSnapshotPath(entry.name) == normalizedTarget` 匹配；`./book.md`、`docs\\ch1.md` 不再误报已更新；有回归测试 | `MarkdownSnapshotStore.kt:111-117,182-206`；测试 `MarkdownSnapshotZipEntryTest.kt`（`dotSlashAndBackslashZipEntriesDoNotReportPhantomUpdates`） |

### 原建议加固（C-11–C-18）

| 编号 | 状态 | 当前结论 | 关键证据（当前 main） |
|---|---|---|---|
| **C-11** | ❌ 未修 | 删书级联仍缺 `reading_journal_events` 与 `book_highlight_*`；`deleteAppManagedBookFile` 仍只认 `[a-f0-9]{64}`，WebDAV `webdav-<uuid>` 快照删书只删 `document.md`；`addSource` 对 `packageFile` 失败仍静默丢书本体 | `BookDao.kt:184-191`；`ReadingJournalDao.kt:48-49`（仍无调用）；`HighlightRuleDao.kt:86`（只有 exclusions 单条删除）；`FileUtils.kt:267-279`；`MarkdownSnapshotStore.kt:155-161`；`PortableSnapshotManager.kt:84-98,125` |
| **C-12** | ❌ 未修 | `ILLEGAL_CHARS` 仍不含 `#`/`%`；离线图片名仍 `${title}-NN.ext`；`SnapshotAssetsPathHandler` 仍 `substringBefore('#')` | `ArticleExtractor.kt:46`；`WebClipperService.kt:483-484`；`MarkdownEngineReader.kt:180,227` |
| **C-13** | ❌ 未修 | `MarkdownUpdateManager.update()` 生成新 sha256 版本目录并改 `filePath`，旧版本 doc+assets 仍不清理 | `MarkdownUpdateManager.kt:62-64,85`；`MarkdownSnapshotStore.kt:155-161` |
| **C-14** | ❌ 未修 | WebDAV 内容身份仍对 `book.filePath`（即 `document.md`）求 sha；仅 `assets/` 图片变化时身份不变不重传 | `WebdavSyncManager.kt:200`（指纹仅 doc mtime）、`:1668-1700`（`resolveContentIdentities` 只读 `book.filePath`）、`:1764,1832`（上传才打包 mdpack） |
| **C-15** | ❌ 未修 | OG 抓取 `resolveCharset` 仍直接 `Charset.forName(name)`，未做 `gb2312/gbk → GB18030` 映射 | `OpenGraphFetcher.kt:90-91,255-259` |
| **C-16** | ⚠️ 部分 | URL 正则与尾部标点未变（紧贴 CJK 仍会截进 URL）；`#fragment`/`utm_*` 去重未做（`OpenGraphPreview.url` 仍保留输入 URL 的 fragment，只有默认 favicon 去了 fragment） | `WebBookmarkModels.kt:312-344`；`OpenGraphFetcher.kt:223-225` |
| **C-17** | ❌ 未修 | 纯链接 `ACTION_SEND` 仍只 `Toast`，无 `DESTINATION_FAVORITES`；离线失败仍不落库 | `MainActivity.kt:191-196,305-330` |
| **C-18** | ⚠️ 部分 | `markOpened` 仍永远写 `READING`；`message` 已加 `consumeMessage()` 由收藏页消费（跨页残留改善），但仍是 VM 共享 StateFlow | `WebBookmarkRepository.kt:66-69`；`WebBookmarksViewModel.kt:34-35,138-140`；`WebBookmarksScreen.kt:88-96` |

---

## 2. 本轮新发现（PR #22 / #23 合并与修复面）

### N-01（新增阻断｜假功能）收藏 Tab「喜欢」只在内存里，重启即全丢

- **一句话**：收藏 Tab 新 UI 的右下心形「喜欢」与顶部「喜欢」分段只读写 `WebBookmarksViewModel.favorites` 这个 `MutableStateFlow`，全仓无任何 Room 列 / DataStore / 备份字段持久化；**杀进程或系统回收后所有心标归零，「喜欢」分段永远为空**，备份/恢复也不携带。
- **代码证据**
  - `shufang/feature/webbookmark/WebBookmarksViewModel.kt:37-50`
    ```kotlin
    /** 进程内「喜欢」集合：内存态，不改数据库 schema。 */
    val favorites: StateFlow<Set<Long>>
        field = MutableStateFlow<Set<Long>>(emptySet())

    fun toggleFavorite(id: Long) {
        val current = favorites.value
        favorites.value = if (id in current) current - id else current + id
    }
    ```
  - UI 仅消费该内存集合：`WebBookmarksScreen.kt:84`、`:140-142`（`1 -> bookmarks.filter { it.id in favorites }`）、`:158`、`:375`；`WebBookmarkCard.kt:154-176`（心形点击回调）。
  - `WebBookmarkEntity`（`WebBookmarkModels.kt:107-127`）无 favorite 字段；`PortableSnapshot` 的 `webBookmarkToJson/FromJson`（`PortableSnapshot.kt:450-480`）也没有。
  - 全仓搜索 `favorites` 仅命中上述 VM/Screen/Card 三处，无持久化实现。
- **复现**：收藏 Tab 点任意卡片右下心形 → 该卡片变红，切到「喜欢」分段可见 → 划掉最近任务/重启 App → 返回收藏 Tab：**心标全灰、「喜欢」分段为空**。
- **额外副作用**：`delete(id)` 删除卡片时不会从 `favorites` 移除该 id；SQLite rowid 复用后可能把旧“喜欢”状态错挂到新卡片上。
- **修法方向**：给 `web_bookmarks` 加 `isFavorite INTEGER NOT NULL DEFAULT 0`（需 Room 迁移 + 实体 + DAO + 备份 JSON 字段 + WebDAV merge 规则）；或退一步先把心形/「喜欢」分段从 M2 UI 隐藏，避免发布未完成功能。

### N-02（新增阻断｜WebDAV 删收藏被并集复活）`web_bookmarks` 无删除墓碑，合并永不删除

- **一句话**：C-03 把 `web_bookmarks` 加入 `PortableSnapshot` 后，删除只做 `DELETE FROM web_bookmarks`，没有写任何 `sync_tombstones`；WebDAV 便携状态同步的合并对 `webBookmarks` 按 URL 做**并集取新**，再以 `replace = false` 应用回本地——**本机删除的卡片会被远端旧快照的并集重新 upsert 回来**，多设备间永远删不掉。
- **代码证据**
  - 删除路径只删本地行：`shufang/feature/webbookmark/WebBookmarkRepository.kt:71-73` → `WebBookmarkDao.kt:28-29`（`DELETE FROM web_bookmarks WHERE id = :id`），无 `SyncTombstoneEntity` 写入。
  - 合并是并集：`data/backup/PortableSnapshotMerger.kt:150-152`
    ```kotlin
    webBookmarks = mergeLatest(
        local.webBookmarks, remote.webBookmarks, { it.url }, { it.updatedAt }, { it.domain }
    ).sortedByDescending { it.createdAt },
    ```
    （`mergeLatest` 按 key 取两侧并集，各自取 updatedAt 较新者，不存在“本地缺省即删除”。）
  - 应用不删只增：`PortableSnapshotManager.kt:367-376`（`replace=false` 时 `existingWebBookmarks = webBookmarkDao.getAll().associateBy { it.url }`，随后对快照中每张卡 `replace || existing == null -> upsert(copy(id = 0L))`）。
  - WebDAV 状态同步正是 `replace = false`：`data/sync/WebdavPortableStateSync.kt:95`（merge）、`:247-253`（`apply(..., replace = false, replaceAssetDirectories = false)`）；且 `selectForRemote`（`:307-344`）未对 `webBookmarks` 做任何删除/过滤。
- **复现**（启用 WebDAV 同步）：A 机收藏 3 篇 → 同步成功 → 在 A 机长按删除其中 1 篇 → 触发同步（或按返回键触发自动同步）→ 该卡片重新出现在收藏 Tab；B 机同样无法让它消失。
- **修法方向**：为网页收藏建立 `web_bookmark` 墓碑命名空间（删除时写 `SyncTombstoneEntity("web_bookmark", url, deletedAt, deviceId)`），`PortableSnapshotMerger.mergeLive` 对该表按墓碑过滤；或在 `selectForRemote`/`merge` 中显式删除带墓碑的 URL。补一个 `WebdavReconciliationTest` 风格的删除同步回归测试。

### N-03（新增高风险｜C-04 在 WebDAV 路径漏接线）`remapWebdavBookIds` 未重映射 `markdownTaskStates` 的 bookId key

- **一句话**：`PortableSnapshot` 新增的 `markdownTaskStates` 以 `bookId` 为外层 key，但 `remapWebdavBookIds()` 只改了 `books/folders/links/bookmarks/notes/journalEvents/highlight.../tombstones/assets`，**漏改 `markdownTaskStates`**；WebDAV 同步上行/下行都做 wire id ↔ 本地 id 重映射，于是“本地 id ≠ wire id”的 Markdown 书在另一台设备上复选框状态会挂到不存在的 bookId（丢失）或残留旧 key（越积越多）。
- **代码证据**
  - 字段定义：`PortableSnapshot.kt:91-92`（`markdownTaskStates: Map<String, Map<String, Boolean>>?`），JSON 键为 bookId：`PortableSnapshot.kt:130,177-184,444-448`。
  - 应用时直接按 key 写 prefs：`PortableSnapshotManager.kt:379-382`（`replaceAll` / `mergeAll`）。
  - 重映射函数完整缺口：`data/sync/WebdavBookIdentity.kt:56-95`（`return copy(` 中无 `markdownTaskStates` 字段）。
  - WebDAV 上行 `localSnapshot = physicalSnapshot.remapWebdavBookIds(wireBookIds)`（`WebdavPortableStateSync.kt:76`），下行 `selectedPhysical = selected...remapWebdavBookIds(localBookIds)`（`:124-125`）。
- **复现**：A 机导入 `notes.md`（带任务复选框），勾选后同步；B 机从 WebDAV 拉取同一本书（B 机本地的书 id 与 A 机的 wire id 不同，走 `remapWebdavBookIds`）→ 打开该书，复选框勾选状态不出现。反向 B 机勾选同步回 A 机同理。
- **修法方向**：`remapWebdavBookIds` 同步重映射 `markdownTaskStates` 的 key（并把被 `withoutWebdavBookIds(unknownIds/shadowedIds)` 排除的 bookId 从 taskStates 中滤掉）；补跨设备 wire id 回归测试。

---

## 3. 修复残留边角（非阻断，建议排入同批/首轮）

| 编号 | 对应项 | 问题 | 证据 | 建议 |
|---|---|---|---|---|
| **R-01** | C-01 | 引擎 `analyze()` 仍只认**行首 0 列** ATX 标题 `^(#{1,6})\s+`；原生 CommonMark 解析器还会产出 Setext 标题（`===`/`---`）、1–3 空格缩进 ATX、引用块/列表内标题并计入大纲；而 `enhanceTree` 直接按序把 DOM 的 `h1..h6` 与 `state.headings[chunk.headingStartIdx + hi]` 一一对应 → 一旦文档含这类标题，后续标题 id 整体错位，`goToAnchor` 命中错标题、`|| goToHeading(index)` 也跳到错位置 | `md-engine.js:691,818,1312-1324`；`MarkdownDocument.kt:99-103,200-207,246,260` | 让引擎标题枚举与 CommonMark 对齐（支持 Setext/缩进 ATX/引用内标题），或改由原生把 `outline` 的 `(id, title, anchor)` 通过桥接/`open` payload 传入引擎，别再独立 `analyze` 第二套口径 |
| **R-02** | C-10 | ZIP 源在权限失效/条目缺失时 `sha256ZipEntry` 返回 `null`，`sourceChanged` 以 `null != original` 判为「已更新」→ 每次打开仍弹更新框（与 C-09 同类误报，只是 ZIP 源）；非 ZIP 源是通过抛异常被 `loadBook` 吞掉才静默的 | `MarkdownSnapshotStore.kt:172-175,182-206`；`ReaderViewModel.kt:4422-4430` | 把 `sourceChanged` 改为可空三态（`true/false/null`）或让读取失败抛异常，由调用方静默跳过检查 |
| **R-03** | C-07 | `clipAsync` 的取消回调只 `cancel()` 当前那一个 `activeCall`；剪藏是同步循环逐张下载离线图（最多 32 张），若取消发生在第 k 张图之后，循环里没有 `ensureActive()`，后续新 `Call` 在回调触发后才创建、不会被取消，最多继续拖到后续图片各自 25s 超时 | `WebClipperService.kt:220-236,453-500,673-737`（全文件无 `ensureActive`） | 在每个资源下载前检查 `currentCoroutineContext().ensureActive()` / `Job.isActive`，或取消时设置 `cancelled=true` 原子标志让 `fetchResourceSafe` 入口直接返回 |
| **R-04** | C-08 | 外部“打开方式”收到“多 `.md` 且无 `index.md`”的 ZIP 仍直接 `UNSUPPORTED`（无主入口选择器入口）；主流程多选时点「取消」会丢弃 `remaining` 队列里的其它歧义 ZIP | `MainActivity.kt:508-514`；`NavGraph.kt:623-650` | 外部打开同样跳 `markdownZipPick`（MainActivity 发事件给 NavGraph）；取消时把 `remaining` 逐个按首候选导入或提示 |

---

## 4. PR #22/#23 合并接触面复核（重点）

1. **`WebBookmarksViewModel.kt`**：注入 `WebBookmarkRepository` + `WebClipRepository` 均被使用，无死构造；`ingest` 取消旧 job、`clipUrl` 的 `ClipInFlightGuard` 按 `id:` / `url:` 双键防并发（`:114-136`）；`message` 改成 `WebBookmarkMessage(@StringRes)` 且 `consumeMessage()` 由屏幕消费（`:34-35,138-140`，`WebBookmarksScreen.kt:88-96`）。**唯一问题即 N-01：favorites 仅内存，且 `delete(id)` 未清理旧 favorite id。**
2. **`WebBookmarkCard.kt`**：封面 `WebBookmarkCover` 与 `WebBookmarkFavicon` 都显式传入 `WebBookmarkImageLoader.get(context)`（`:117,184`），无一处退回默认全局 Coil；心形点击回调正常（`:159-170`）。无重复定义、无旧版函数残留。未发现漏接线。
3. **`NavGraph.kt`**：`mainTabRoutes = [Home, Bookshelf, Favorites, Statistics]`（`MainTabsPager.kt:68`）与 `ShufangDockTab` 枚举顺序 `HOME, BOOKSHELF, FAVORITES, STATISTICS` 一致（`ShufangBottomDock.kt:54-60`），`onSelect = { selectTab(tab.ordinal) }`（`NavGraph.kt:2085-2087`）下标对齐；`page == 2 -> WebBookmarksScreen`、`else -> StatisticsScreen`（`:1877-1888`）接线正确；PR #23 的 `markdownZipPick` / `handleImportSelection` 分支未被 #22 覆盖（`:607-650,712-762`）。`WebBookmarksScreen` 的 `visible` 只按 `segment` 过滤、不按本地 `query` 过滤属于设计（搜索框回车走抓取/必应搜索，不是本地筛选）。
4. **备份/WebDAV 联动**：`PortableSnapshotManager.apply` 的 web_bookmarks 写入位于 `database.withTransaction` 内（`:237,367-376`），异常可回滚；`PortableWebBookmarkBackupTest` 覆盖 v1 兼容、replace 清空回填、merge 取新；`WebdavPortableStateSync` 的 capture/merge/apply 自动携带 webBookmarks（`toJson` 含该字段，`webdavStateFingerprint` `:564-586` 未覆写该字段 → 指纹会随收藏变化），**但缺墓碑（N-02）与 taskStates 重映射（N-03）**。
5. **md-engine 外链图片 TOCTOU（上轮 C-06 附带）**：`MarkdownEngineReader.shouldInterceptRequest` 已改为 `MarkdownExternalImageFetcher.fetch(raw)` 由原生 guarded OkHttp 代取（`MarkdownEngineReader.kt:314-405,613-628`），不再“校验后放行 WebView 自连”；`SnapshotAssetsPathHandler` 改为先注册、再 `/assets/md_engine/` 收窄（`:121-133`），B-01 随之关闭。

---

## 5. 已逐项核对、未发现新问题的部分

- **WebView 重建生命周期**：`viewedKey = Triple(bookId, documentPath, contentRevision)` 变化时新建 `WebView`，`DisposableEffect(webView)` 对旧实例 `controller.detach(webView)` + `destroy()`，`controller.attach` 清空 pending 队列，不会把旧命令队列带到新文档（`MarkdownEngineReader.kt:500-520,662-671`）。
- **C-01 的 `goToAnchor` 返回值语义**：`md-engine.js:1821-1850` 所有失败分支 `return false`，`jumpToHeading` / 元素滚动成功 `return true`（`:1816-1819,1860`），JS `(anchorCall) || headingCall` 短路正确；`JSONObject.quote` 安全转义。
- **C-03 的 JSON/校验**：`webBookmarkToJson/FromJson` 与 `WebBookmarkEntity` 13 个列一一对应（含 `lastOpenedAt` 可空、`fetchError` 可空）；`validateSnapshot` 校验 URL 非空且唯一（`PortableSnapshotManager.kt:482-486`）；`schemaVersion = 2`，`fromJson` 接受 `1..2`（`PortableSnapshot.kt:136-139`）。
- **C-06 的 Coil 细节**：`ImageLoader.Builder(...).components { add(OkHttpNetworkFetcherFactory(guardedClient(SsrfGuard()))) }` 只影响收藏卡片（`WebBookmarkImageLoader.kt:21-26`），未污染全局单例；`SsrfRedirectInterceptor` 只跟随 GET/HEAD 且最多 3 跳、每跳 `validateHttpUrl(resolveDns = true)`（`SsrfRedirectInterceptor.kt:14-45`）。
- **C-07 的 `ThreadLocal` 传递**：`clipAsync` 在同一 `withContext(IO)` 协程线程内同步调用 `clip → fetchResourceSafe`，`callHolder.get()` 能拿到同一个 `AtomicReference<Call?>`（`WebClipperService.kt:218-236,673`）；OG 路由同理（`OpenGraphFetcher.kt:346-356`）。
- **C-05 去重键**：`ArticleUrls.canonicalSourceUrl` 会去掉 fragment 与 `utm_*`/跟踪参数（`ArticleExtractor.kt:167-185`），剪藏键 `webclip:<sourceUrl>` 在 `BookImportPipeline` 的 `directDuplicate` 第一优先命中（`BookImportPipeline.kt:128-140`），且重剪时 `WebClipOutcome.Success(imported=false)` 文案为 `wb_msg_already_clipped`（`WebBookmarksViewModel.kt:121-126`）。

---

## 6. 必改清单与最终裁决

### 结论：**BLOCK**

**原阻断项复验：3/3 已修复（C-01 有边角 R-01）；原高风险项复验：7/7 主问题已修复（C-07/C-08/C-10 各有非阻断残留）。**

**但本轮新增以下发版前必须处置项：**

1. **N-01（阻断）**：`WebBookmarksViewModel.favorites` 仅内存，重启归零、备份/同步不携带——补持久化字段（迁移+实体+DAO+备份/WebDAV），或本版隐藏「喜欢」心形与分段。
2. **N-02（阻断）**：`web_bookmarks` 缺删除墓碑，WebDAV 合并（并集）会让已删收藏复活——补 `web_bookmark` 墓碑与 `mergeLive` 过滤，并加删除同步测试。
3. **N-03（高风险）**：`remapWebdavBookIds()` 补重映射 `markdownTaskStates` 的 bookId key（含 `withoutWebdavBookIds` 清理），否则 WebDAV 跨设备复选框状态错配。

**建议同批（非阻断）**：R-01（Setext/缩进/引用标题索引对齐）、R-02（ZIP 源读取失败三态）、R-03（图片循环 `ensureActive`）、R-04（外部打开多入口 ZIP 选择器 + 取消不丢队列）；C-11–C-18 仍可按原计划排入发版后首轮（其中 C-18 已因 `consumeMessage` 部分改善）。

---

## 7. Issue #29 可直接勾选的状态清单

```markdown
## 阻断级（C-01–C-03）— PR #23 复验结果
- [x] **C-01** 已修复（slug 统一 + `goToAnchor || goToHeading` 回退；残留 R-01：Setext/缩进/引用内标题索引对齐未处理，非阻断）
- [x] **C-02** 已修复（WebView/AssetLoader/openedOnce/pageFinished 随 `bookId+documentPath+contentRevision` 重建）
- [x] **C-03** 已修复（`PortableSnapshot` v2 纳入 `webBookmarks` + `markdownTaskStates`，replace/merge/WebDAV 全链路；⚠ 引出 N-02/N-03）

## 高风险（C-04–C-10）— PR #23 复验结果
- [x] **C-04** 已修复（内容锚点 `t:<text>#<occurrence>`；删书清 prefs；⚠ WebDAV 重映射残留 N-03）
- [x] **C-05** 已修复（`webclip:<规范化URL>` 去重 + `ClipInFlightGuard` 防连点）
- [x] **C-06** 已修复（收藏卡片/favicon 走 `WebBookmarkImageLoader` + `SsrfRedirectInterceptor`；md-engine 外链图原生代取）
- [x] **C-07** 已修复（跨跳累计 deadline + 取消 `call.cancel()`；残留 R-03：图片循环无 ensureActive）
- [x] **C-08** 已修复（多选其余文件先导入、歧义 ZIP 排队选入口、不截 6 项；残留 R-04：外部打开多入口 ZIP 仍 UNSUPPORTED）
- [x] **C-09** 已修复（持久授权成功才存 `sourceUri`；失效静默跳过检查）
- [x] **C-10** 已修复（ZIP 条目统一 `normalizeSnapshotPath` 匹配 + 回归测试；残留 R-02：读取失败仍判已更新）

## 建议加固（C-11–C-18）— 本次复审状态
- [ ] **C-11** 未修（删书级联缺 journal/highlight；webdav-<uuid> 删书残留；addSource 静默丢书本体）
- [ ] **C-12** 未修（ILLEGAL_CHARS 仍无 `#`/`%`；SnapshotAssetsPathHandler 仍 substringBefore('#'）)
- [ ] **C-13** 未修（源更新后旧快照版本目录不回收）
- [ ] **C-14** 未修（WebDAV 内容身份仍只按 document.md 哈希，assets-only 变化不重传）
- [ ] **C-15** 未修（OG 抓取仍无 gb2312/gbk→GB18030 映射）
- [ ] **C-16** 部分（URL 正则/尾标点未改；#fragment/utm 去重未做）
- [ ] **C-17** 未修（分享入站仍只 Toast、不切收藏 Tab、离线不落库）
- [ ] **C-18** 部分（`markOpened` 仍恒写 READING；message 已有 `consumeMessage` 改善）

## 复审 C 新发现（PR #22/#23 合并与修复面）
- [ ] **N-01**（阻断）收藏「喜欢」只存 `WebBookmarksViewModel.favorites` 内存，重启/换机全丢，未进备份 —— 需持久化或隐藏该 UI
- [ ] **N-02**（阻断）`web_bookmarks` 无删除墓碑，WebDAV 并集合并 + `replace=false` 会把已删除收藏复活 —— 需 `web_bookmark` tombstone + merge 过滤
- [ ] **N-03**（高风险）`remapWebdavBookIds()` 漏重映射 `markdownTaskStates` 的 bookId key —— WebDAV 跨设备复选框状态错配/丢失
- [ ] **R-01–R-04**（非阻断残留）：C-01 Setext 索引对齐 / C-10 ZIP 读取失败三态 / C-07 图片循环取消检查 / C-08 外部打开多入口 ZIP

## 关门条件
- [ ] **复审 C 零阻断后关单**（需先处置 N-01、N-02，并建议同批修 N-03；修复后可基于新 main 再做一次针对性复审）
```
