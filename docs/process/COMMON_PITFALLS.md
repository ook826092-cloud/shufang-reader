# 随身书房 · 高频低级坑避雷手册（COMMON_PITFALLS）

> 开工前必读。本手册由实际 CI / CodeQL / 独立复审踩过的血泪坑汇总而来——**同一类低级错误绝不犯第二次。**

---

## 1. CodeQL 安全告警坑（最容易整轮返工！）

- **WebView 三件套必踩红线**：
  1. `settings.javaScriptEnabled = true` → **High**（`java/android/websettings-javascript-enabled`）
  2. `settings.allowContentAccess = true`（或未显式关闭）→ **Medium**（`java/android/websettings-allow-content-access`）
  3. `addJavascriptInterface(...)` → **High**
- **铁律**：
  - 静态本地 HTML（隐私政策、条款、离线纯文档）一律全关：`javaScriptEnabled = false`、`allowContentAccess = false`、`allowFileAccess = false`、`allowFileAccessFromFileURLs = false`、`allowUniversalAccessFromFileURLs = false`。
  - 确实需要交互的阅读器 WebView，优先复用仓库已有共享配置 helper（如 `configureEpubWebViewSettings`），**严禁把旧 WebView 配置直接复制粘贴到新文件里**（CodeQL 会在新行号上重新标红阻断 PR！）。
  - 所有新建 WebView 必须实现 `onRenderProcessGone`（否则 Lint `MissingOnRenderProcessGone` 报错）。
  - `// codeql[...]` 行内注释在当前 GitHub 默认查询配置下**不会抑制**以上告警，别指望靠注释糊弄过关。

## 2. Lint / Detekt / Compose 编译器高频坑

- **`LocalContextGetResourceValueCall`**：在 `@Composable` 里严禁写 `context.getString(...)`，一律改用 **`stringResource(...)`** 或 **`LocalResources.current.getString(...)`**（提前预计算）。
- **Compose 函数参数顺序（`ComposeParameterOrder` / `ModifierParameter`）**：必选参数 → `modifier: Modifier = Modifier` → 其他可选参数 → 尾随 lambda（`content`）。
- **多发射 Composable**：同一个 `@Composable` 函数根部禁止并列发射多个节点而不包裹 `Column` / `Row` / `Box`。
- **缺 `import`**：批量替换 `Spring` / `sp` / `FontWeight` / `Mochi*` 时必须核对顶部 import 完整，禁止只改正文漏导包。
- **`UnusedResources` / `MaxLineLength`**：删掉旧 UI 卡片后同步删掉变成孤儿的字符串/图标资源；新写 Kotlin 单行控制 ≤ 120 字符。
- **Mochi 控件替代**：严禁在新代码中回写裸 M3 `Switch` / `AlertDialog` / `ModalBottomSheet` / `TextButton` / `IconButton` / `Toast.makeText` / 大 `.shadow(`（一律用 `Mochi*`、`AppToastBus`、`0.5dp` 左缩进细线）。
- **按压反馈与热区**：全局 `LocalIndication` 为空实现，任何保留 `.clickable` 的行/圆钮必须自带克制按压反馈（如 `0.97f` spring 缩微），热区 **≥ 44dp**。
- **中文排版**：禁止给中文标题或正文加负字距（如 `(-0.4).sp`），禁止低于 `4.5:1` 的低对比小字（避免把次级灰再叠 `0.55f` alpha）。

## 3. 字符串与多语言坑（已拍板：纯简体中文！）

- 全仓已锁定 **唯一权威字符串文件：`app/src/main/res/values/strings.xml`（纯简体中文）**。
- **严禁新增、修改或维护任何外语 `values-*` 目录**，彻底告别 248 条缺键和 XML 合并冲突。
- 用户可见文案禁止硬编码简体中文散落在 Kotlin 代码里（如错误 toast、对话框标题），统一写进 `values/strings.xml`。

## 4. 「做了功能忘了接 UI」孤岛坑

- **每新增一个功能/Activity/Launcher，必须在同一轮确认真实可点的 UI 入口**（如 `MarkdownEditorLauncher` 写完了却 0 调用 = 孤岛！）。
- 按真实使用频率分层摆放：
  - **高频 1 击露明**：继续阅读、书架无字大书封、搜索、书内翻页/目录/`Aa`/听书/书签；
  - **中频 2 击顺手**：书架 `+`（导入本地 / 剪藏 / 新建 Markdown）、长按/`…`（书籍详情 / 收藏红心 / 移动分组 / 导出笔记 / 元数据修复）；
  - **低频/专业收进设置二级页**：双日志诊断中心、OPDS / WebDAV、备份与恢复、开源许可、六维性能监测开关。

## 5. CI / 并发 / 本机内存坑

- **严禁在本机 `~2.1 GB` 容器里并发抢跑 `:app:compileReleaseKotlin` 或 Gradle 单测**（必 OOM 互相拖死！）；本机只做 `git diff --check` 与 `bash .github/scripts/check-baseline.sh`，一次打包修清再 push 给 GitHub 4 核 16 GB 虚拟机跑。
- **不要再开无意义的过场 PR**：纯文档 / 进度板 / 注释同步 / 小调整直接 push `main`（带 `[skip ci]`）；真正大功能、核心 UI 重构、数据库迁移才开 PR 跑完整门禁。
- **不要等人工提醒才查红灯**：出现单测或编译失败时，先拉全日志定位是代码真错还是 Maven 429 抖动，一次打包修全再推，**严禁修一条推一条反复烧 10 分钟**。
- **上游老抖动单测**：修根因（`waitUntil` 状态落位 + 协程异常清理），严禁 `@Ignore` 或删断言。
- **跨表/跨模块契约必对账**：新增 Room 表或持久化字段时，必须同步检查：① `PortableSnapshot` / 本地备份、② WebDAV 同步与删除墓碑、③ `remapWebdavBookIds()`、④ 删书级联清理。
- **Git 署名与发版**：署名锁定 `ook826092-cloud`；未达用户拍板的门禁分（UI `≥ 9.0`、发版 `≥ 9.5`）绝不发 Release。
