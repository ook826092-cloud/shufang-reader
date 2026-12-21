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
- **严禁挤牙膏式「先改重点」**：同一块 UI 或模块要么不动，动就一次性按目标标准彻底做干净，绝不留尾巴二次返工。

## 6. 「假绿灯」与运行时业务逻辑暗病（12-20～12-21 审稿 B/C 真实案例）

编译绿 + 单测绿不等于真机可用！合入前必查以下 6 类暗病：

1. **资源路径注册顺序截胡 404**：`WebViewAssetLoader` 若把宽泛 `/assets/` 注册在具体 `/assets/md_engine/assets/` 之前，离线图片在真机必 404。
2. **拦截器/组件写了却没挂载**：如 `NetworkLogInterceptor` 没挂进 `OkHttpClient` 导致日志永远为空、`MarkdownEditorLauncher` 写了却 0 调用。
3. **前后端/双模块契约失配**：如 TOC 目录生成一套 `slug`、正文锚点生成另一套 `slug`，导致目录点击大面积哑火。
4. **缓存 key 漏维度导致假刷新**：如 WebView 缓存只按 `bookId` 不含内容哈希/版本，「更新源内容」后仍显示旧快照。
5. **新表/新字段漏同步或只存内存**：
   - 喜欢红心曾只存内存，杀进程归零；
   - `web_bookmarks` 曾漏进 `PortableSnapshot` 与 WebDAV（换机归零），删除缺墓碑（同步后复活）；
   - `remapWebdavBookIds()` 曾漏重映射 `markdownTaskStates` 外层 `bookId` key。
6. **安全与边界绕过**：SSRF 防护只挡了业务请求却被 `Coil` 加载 `og:image` 绕过；重定向超时未跨跳累计；多选 ZIP 静默丢弃其他书。

## 7. 依赖升级、工具链与构建缓存大坑

- 当前核心基线：**Kotlin `2.4.21` / AGP `9.5.3` / Gradle `9.7.0` / Compose BOM `2026.12.00` / OkHttp `5.5.1`（`mockwebserver3`）/ Coil `3.7.0`（`io.coil-kt.coil3`）/ AboutLibraries `15.3.0` / `minSdk = 34` / 仅 `arm64-v8a` / `16 KB` 页对齐**。
- **禁止偷懒“暂缓”兼容的正式稳定版依赖**；只有真实撞上不可修复硬冲突并附报错日志才允许说明暂缓。
- **严禁给 CodeQL 的编译步骤加 `--build-cache`**：否则 autobuilder tracer 抓不到 AST，会导致静默漏扫安全漏洞！
- **依赖缓存与防 429 抖动**：4 个单测分片与 `Detekt` 必须统一复用 `gradle-deps-*` 缓存，缓存命中优先 `--offline` 离线起跑，避免多台免费 runner 齐刷刷去 Maven Central 抢包撞 HTTP 429。
- **CI 离线回退与大小写正则坑（2026-12-21 `PR #64/#68` 真实踩坑！）**：`gradle-retry.sh` 曾因 `grep -F` 区分大小写且漏配 `'was not found in any of the following sources'` / `'could not resolve plugin artifact'`，导致 `--offline` 缺 `foojay-resolver-convention:1.0.0` 时被误判为「非网络抖动失败」直接秒炸。规则：**任何离线回退/网络重试匹配必须不区分大小写（`grep -i`），并覆盖 Gradle 全部缺件/插件未找到措辞。**
- **上游已知抖动测试根因**：`ContinuousScrollReaderTest`（未 `waitUntil` 视口落位就逐帧拖动）、`CollapsingSettingsListTest`（Robolectric 同沙箱残留未捕获协程异常）——修确定性根因，绝不 `@Ignore`。

## 8. 品牌清理、审美红线与文档纪律（新人必背）

- **严禁遗留上游残留**：`Lumi` / `LumiCodename` / `LumiReader` / `LumiBooks` / `liblumi_kindle.so` / 旧 QQ 群跳转 / 上游赞助页 / `checkUpdate` 弹窗（`docs/app-config.json` 404 会固定弹网络错误）。
- **UI 审美红线**：
  - 浅色纯冷灰 `#F2F2F7` + 纯白 `#FFFFFF`、暗色 OLED 纯黑 `#000000` + `#1C1C1E`，**严禁米黄暖黄「AI 味」配色**；
  - 书架默认且唯一 **2 列大书封 + 无字模式**；
  - 列表拍平过度卡片化，统一 **纯白通底 + 左缩进 `0.5dp` 细线 `#E5E5EA`（暗黑 `#38383A`）**；
  - 顶圆底方 `MochiSheet`、唯一 `MainTabHeader`、4 Tab 页边距与圆角统一、零脏大阴影、零无意义描边。
- **并行与文档纪律**：
  - 多路并行先划死零冲突文件边界，严禁多路同时改同一份巨型文件或同一处 hunk；
  - 过期文档与过时注释会毒害后续判断，大变更合入后必须同步刷新文档（直推 `main` 带 `[skip ci]`）；
  - 仓库简介与 README 突出《随身书房》自身特色，开源致谢规范保留在 `NOTICE` / `UPSTREAM.md`。

## 9. 新人开工 30 秒自查清单（勾选完再写代码）

- [ ] 已核对文件边界，不撞并行分支
- [ ] 所有用户文案只写 `app/src/main/res/values/strings.xml`（纯简体中文）
- [ ] 新增功能/Launcher 同一轮已接真实 1–2 击 UI 入口，且符合使用频率分层
- [ ] 新 WebView 已复用安全配置 + `onRenderProcessGone`，无裸 `javaScriptEnabled` / `allowContentAccess` / `addJavascriptInterface`
- [ ] 零裸 M3（`Switch`/`AlertDialog`/`ModalBottomSheet`/`TextButton`/`IconButton`/`Toast`）、零脏阴影、零负字距中文
- [ ] 所有可点项热区 `≥ 44dp` 且自带克制按压反馈（`0.97f` spring 缩微）
- [ ] 新增持久化字段已同步备份、WebDAV 墓碑、ID 重映射与删书级联
- [ ] 本机只跑 `git diff --check` + `check-baseline.sh`，一次打包修清再 push 给云端 runner

## §10 启动屏死锁 & 上游代号漏网（2026-12-22 真机 P0 血泪教训）

- **真实事故**：M2 将 `mainTabRoutes` 改为 4 个 Tab 后，新增的第 3 Tab `WebBookmarksScreen` 漏接 `onStartupContentDrawn`，导致 `drawnStartupTabs.size` 永远停在 `3 != 4`；叠加 `BrandedSplashTiming.kt` 里 `contentReady.first { it }` 无超时，**100% 用户冷启动/覆盖安装/引导结束均永久死卡启动屏**。同时 `ShufangWordmark.kt:29` 漏网残留上游代号 `"Solstice"`。
- **硬规矩（以后每次必查）**：
  1. **增减顶层 Tab / 启动页**：必须同步核对 `mainTabRoutes.size` 与每个 Tab 是否都调用了 `onStartupContentDrawn`；
  2. **所有启动等待门禁**：禁止裸写 `flow.first { it }` 无限死等，一律包 `withTimeoutOrNull(...)` 兜底；
  3. **品牌改名后必全仓 `git grep`**：`Solstice` / `Lumi` / `LumiBooks` / `lumi_chan` / `lumi_reader` 等词不得出现在任何用户可见 UI 文本或开机屏；
  4. **预览 APK**：`release.yml` 已支持手动 `workflow_dispatch` 传 `skip_ci: true` 跳过重复 CI 直编 APK；正式 `v*` tag 发版仍强制全量门禁。
