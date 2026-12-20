# 轨道 F · 网页剪藏（存为纯净离线文章）模块 · 集成说明

> 目录：`/workspace/shufang-modules/web-clipper/`
> 版本：2026-12-20 · 适用主仓：`shufang-reader`（`com.huangder.lumibooks`，M0-2 后将重命名为 `app.shufang.reader`）
> 本目录完全独立，**未改动 `/workspace/shufang-reader/` 及其他轨道目录**（`git status` 为空）。以下接线步骤供 M0 绿灯后由主 Agent / M1 执行。

---

## 1. 交付清单

| 文件 | 作用 |
| --- | --- |
| `WebClipperModels.kt` | `WebClipLimits`（5 MB / 5 跳 / 2 MB 图片 / 12 MB 总量 / 32 张等上限）、`WebClipFailureReason`、`WebClipSource`、`ArticleImage`、`ClippedArticle`（`toMarkdown()` / `markdownForReader()` / `suggestedFileStem()` / `heroLocalAssetPath()`）、`WebClipRequest`、`SavedAsset`、`WebClipResult`、`WebClipText`（码点安全截断）、`YamlFrontMatter`（固定 6 项 frontmatter 双引号转义 + 解析/剥离）、`WebViewBridgeResultDecoder`、`SavedAtClock` |
| `ArticleExtractor.kt` | 纯 Kotlin + Jsoup 正文提取：`ArticleExtractor.extract()`、`ArticleExtractionResult`、`SafeFileName`（文件名安全清洗）、`ReadingTime`（阅读时长估算）、`ArticleUrls`（URL 绝对化 / 去跟踪参数 / 静态拒内网）、`MiniJson` + `JsonLdScanner`（JSON-LD）、`MarkdownConverter`（干净 HTML → Markdown：标题 / 段落 / 引用 / 代码块 / GFM 表格 / 列表 / 图片 / 外链 / figure 题注） |
| `WebClipperService.kt` | `WebClipSsrfGuard`（与轨道 B `SsrfGuard` 同规则、同常量，独立实现零跨轨耦合）、`readBodyLimitedStrict`、`HtmlCharsetDecoder`（BOM → HTTP charset → `<meta charset>` → UTF-8，兼容 GBK/GB18030）、`WebClipperService`（安全抓取 HTML、逐跳重定向校验、5 MB 硬上限、WebView HTML 入口、可选离线图片、`assets/` 下载、`.md` 原子写入） |
| `readability_bridge.js` | 可选增强：注入 `MochiBrowserSheet` WebView 的只读 DOM 提取脚本。检测到官方 Mozilla `Readability.js`（Apache-2.0）时优先用它提取；没有则回退为「克隆 DOM → 去噪 → 返回 HTML 快照」。返回 JSON 字符串，前端零网络请求 |
| `WebClipperTest.kt` | 20 个纯 JVM JUnit4 单测（不依赖 Robolectric / 外网 DNS）：新闻 / 技术博客提取、噪声剥离、代码块 / 表格 / 引用 / 列表 / 图片 / 外链转换、JSON-LD / 文档标题 / DOM 署名 / time 兜底、base href / 懒加载 / srcset / 跟踪像素、YAML frontmatter 转义、文件名清洗、阅读时长、SSRF 18+ 地址、重定向循环 / 超限 / 内网跳、GBK 与 meta charset、5 MB 上限、离线图片与图片 SSRF、WebView 桥接解包 |
| `INTEGRATION.md` | 本文档：接入 `WebBookmarkCard` 与 `MochiBrowserSheet`、保存后进 `md-engine` / 书架、安全对照表、自审清单 |

### 包路径与 M0-2 迁移

所有 Kotlin 文件包名为：

```kotlin
package com.huangder.lumibooks.shufang.feature.webclipper
```

与轨道 B `webbookmark` 平级；M0-2 全局重命名（`com.huangder.lumibooks` → `app.shufang.reader`）时整目录原子替换即可，不要只改一半。

---

## 2. 依赖与权限（零新增依赖）

| 用途 | 主仓已有依赖（`app/build.gradle.kts`） |
| --- | --- |
| HTTP 抓取 / 手动重定向 / DNS 校验 | `com.squareup.okhttp3:okhttp:4.12.0`（+ Okio 3.6.0，已有） |
| HTML 解析与转换 | `org.jsoup:jsoup:1.22.2` |
| 协程 `Dispatchers.IO` / `withContext` | `kotlinx-coroutines-core:1.9.0`（已有） |
| 单测 | `junit:4.13.2`、`com.squareup.okhttp3:mockwebserver:4.12.0`（已有） |

- **不需要改 Gradle 依赖、不需要新增权限**：`INTERNET` 已存在；落盘目录由调用方传入（建议 `context.cacheDir/webclips/<uuid>/` 或 `filesDir` 应用私有目录），不触碰外部存储；若未来要导出文章文件，走主仓已有的 `FileProvider`。
- **与轨道 B `OpenGraphFetcher.kt` 的关系**：本模块的 `WebClipSsrfGuard` 复刻了轨道 B `SsrfGuard` 的规则表（仅 http/https、凭据拒绝、IPv4 私网/回环/链路本地/CGNAT/保留、IPv6 `::1`/`fe80::/10`/`fc00::/7`/IPv4-mapped/6to4/Teredo/NAT64、`.local/.internal/.lan/.home.arpa`、DNS 多地址任一命中即拦截、连接期 DNS 二次校验），但**独立命名、独立文件**，因此 `web-clipper/` 可脱离轨道 B 单独编译和单测。合入主仓后可两者并存（互不冲突）；若要统一为一份实现，可把 `WebClipSsrfGuard.validate/validateHttpUrl` 委托给 `webbookmark.SsrfGuard`（注意失败原因枚举不同，需要做一次映射）。
- **Mozilla Readability.js 可选**：官方 `mozilla/readability`（Apache-2.0）未随本包附带；若想启用增强，把单文件 `Readability.js`（测试使用 0.5.0，来自 npm `@mozilla/readability` 或 GitHub `mozilla/readability` 发布页）放到 `app/src/main/assets/web_clipper/Readability.js`，并在 `assets/licenses/` 与 `NOTICE-SHUFANG.md` 登记 `Apache-2.0`（保留文件头版权声明）。

---

## 3. 运行时流程与产物

```text
用户点「存为离线文章」
├─ A. 普通网页（推荐默认）
│    WebClipperService.fetchAndClipAsync(url, outputDirectory = clipDir, downloadImagesOffline = true)
│      └─ SSRF 校验 → OkHttp 抓取（手动逐跳 302 校验，≤5 跳）→ 5 MB 流式上限 → 字符集解码
│         → ArticleExtractor（正文打分 + 清洗 + 元数据 + HTML→Markdown）
│         → 可选：图片再过 SSRF + 魔数识别 → 写入 assets/ + 改写为相对路径
│         → 原子写入 <安全标题>.md
└─ B. SPA / 强 JS 渲染页（MochiBrowserSheet）
     WebView 已渲染 DOM → 注入 readability_bridge.js → evaluateJavascript 得到 JSON 字符串
       → WebViewBridgeResultDecoder.decodeEvaluatedString(raw) → JSONObject
       → WebClipperService.clipHtmlAsync(html = json.html, url = json.url, outputDirectory = clipDir, …)
         （不再联网拉 HTML；仍做 URL 语法/静态内网校验、可选离线图片下载、原子落盘）
```

### 3.1 落盘目录布局（与主仓 `MarkdownSnapshotStore` 兼容）

```text
<clipDir>/                         # 调用方为每次剪藏准备独立目录，如 cacheDir/webclips/<uuid>/
├── 深度报道：城市里的夜班人.md      # 带 frontmatter 的完整文章
└── assets/
    ├── 深度报道：城市里的夜班人-01.jpg
    └── 深度报道：城市里的夜班人-02.png
```

- `assets/` 是相对 Markdown 文件所在目录的路径；主仓 `MarkdownSnapshotStore.createWithMetadata()` 会按 `document.md` 所在目录解析相对图片路径，自动复制到快照 `assets/` 中（`../` 路径会被 `safeRelativePath()` 拒绝，本模块只产出 `assets/<安全名>-NN.<ext>`）。
- 每次剪藏用独立目录可避免 `assets/` 冲突；文件名与资产名均由 `SafeFileName` 清洗（去 `/ \ : * ? " < > |`、控制字符、`..`、Windows 保留名，按码点截断 80 / 32 不劈 emoji）。
- 若 `.md` 标题含空格（如 "WebView 文章.md"），图片目标会以 `<assets/WebView 文章-01.png>` 尖括号形式写入 Markdown，这是 CommonMark 合法写法；主仓 `MarkdownRenderer.safeRelativePath()` 能正确处理空格。

### 3.2 YAML frontmatter（固定 6 项）

```markdown
---
title: "深度报道：城市里的夜班人"
author: "林舟"
source_url: "https://news.example.com/2026/12/20/night-shift"
site: "晨报网"
saved_at: "2026-12-20T18:30:05+08:00"
reading_minutes: 5
---

# 深度报道：城市里的夜班人

![头图](https://news.example.com/images/hero.jpg)

……
```

- **转义规则**：所有字符串值一律双引号包裹，转义 `\` 与 `"`，并把 CR/LF/TAB/控制字符压成单个空格——换行注入无法伪造新键；`reading_minutes` 为未加引号的整数。
- 主仓 `MarkdownNativeParser.inspect()` / `MarkdownRenderer` 用的 `commonmark-ext-yaml-front-matter` 会去掉双引号并还原 `\"` / `\\`，因此 `title` / `author` 可被直接读出（已用 commonmark 0.24.0 实测）。
- **md-engine 注意**：轨道 D 的 `md-engine.js` 用 marked 12 渲染，**不会剥离 YAML frontmatter**；喂给 `ShufangMd.open()` 时请传 `article.markdownForReader()`（仅正文，以 `# 标题` 开头），或 `YamlFrontMatter.strip(fullMarkdown)`。落盘文件仍保留 frontmatter 供主仓原生解析器使用。
- `publishedAt`（发布时间）、`excerpt`（摘要）、`heroImageUrl`、`images` 留在 `ClippedArticle` 模型中供 UI 展示，不塞进 frontmatter，保持 6 项固定契约。

### 3.3 失败原因（界面直接映射中文文案）

`WebClipResult.Failure(url, reason, message, httpStatus, cause)` 的 `reason` 取值：

| reason | 典型原因 | 建议文案 |
| --- | --- | --- |
| `INVALID_URL` / `UNSUPPORTED_SCHEME` | 空链接 / 非 http(s) / 带凭据 / 畸形 | 「这个链接无法剪藏」 |
| `BLOCKED_HOST` | 内网 / 回环 / 链路本地 / 重定向跳内网 / 图片 SSRF | 「出于安全考虑，不能访问该地址」 |
| `DNS_FAILURE` | 域名解析失败 | 「无法找到这个网站」 |
| `TIMEOUT` / `NETWORK_ERROR` | 连接 5s / 读取 12s / 总 25s 超时或断网 | 「网络不太好，请稍后再试」 |
| `HTTP_ERROR`（带 `httpStatus`） | 4xx / 5xx | 「网站返回 HTTP ${code}」 |
| `INVALID_REDIRECT` / `TOO_MANY_REDIRECTS` | 重定向循环 / 缺 Location / 超过 5 跳 | 「网页跳转异常，无法打开」 |
| `UNSUPPORTED_CONTENT_TYPE` | 不是 HTML（PDF、图片、JSON 等） | 「这不是一篇网页文章」 |
| `EMPTY_BODY` / `RESPONSE_TOO_LARGE` | 空响应 / 超过 5 MB | 「网页内容为空或过大」 |
| `PARSE_ERROR` / `EXTRACTION_FAILED` | HTML 损坏 / 没识别出正文（需登录或纯 JS 渲染） | 「没能识别出正文，可试试浏览器内剪藏」 |
| `SAVE_FAILED` | 目录不可写 / 原子写入失败 | 「保存失败，请检查存储空间」 |
| `UNEXPECTED` | 其他运行时错误（带 `cause`） | 「剪藏失败，请重试」 |

成功结果里的 `warnings: List<String>` 记录非致命问题（例如某张图片 404 / 超过 2 MB / 被 SSRF 拦截而保留原链接），建议转发到轨道 C 日志中心，不要静默丢弃。

---

## 4. 合入主仓：复制文件

```bash
# 在 shufang-reader 仓库根目录执行（假设轨道 F 目录与本仓库同级）
mkdir -p app/src/main/java/com/huangder/lumibooks/shufang/feature/webclipper
cp ../shufang-modules/web-clipper/WebClipperModels.kt \
   ../shufang-modules/web-clipper/ArticleExtractor.kt \
   ../shufang-modules/web-clipper/WebClipperService.kt \
   app/src/main/java/com/huangder/lumibooks/shufang/feature/webclipper/

mkdir -p app/src/test/java/com/huangder/lumibooks/shufang/feature/webclipper
cp ../shufang-modules/web-clipper/WebClipperTest.kt \
   app/src/test/java/com/huangder/lumibooks/shufang/feature/webclipper/

mkdir -p app/src/main/assets/web_clipper
cp ../shufang-modules/web-clipper/readability_bridge.js app/src/main/assets/web_clipper/

# 可选：官方 Mozilla Readability.js（Apache-2.0，测试使用 0.5.0）
# cp <已下载的 Readability.js> app/src/main/assets/web_clipper/Readability.js
```

DI 注册（与轨道 B 的 `provideOpenGraphFetcher` 并列）：

```kotlin
@Provides
@Singleton
fun provideWebClipperService(): WebClipperService = WebClipperService()
```

`WebClipperService` 无 Android 依赖，构造即用；朗读 / 图片下载在协程 `Dispatchers.IO` 内执行（`*Async` 方法已自带切线程）。

---

## 5. 接线一：`WebBookmarkCard` 加「存为离线文章」

轨道 B 的 `WebBookmarkCard.kt` 目前签名只有 `bookmark / onClick / modifier / showDescription`。推荐给卡片加一个可选动作参数，并在底栏右侧（域名行尾）放一个 44dp 触控热区的文字按钮；或者放进已有的长按 `MochiContextMenu`（复制链接 / 重新抓取 / **存为离线文章** / 删除）。以下是最小改动示例（保持 G2 圆角、无阴影、无徽章、三态色板取自 `ShufangTheme.colors`）：

```kotlin
// WebBookmarkCard.kt（轨道 B 文件，合入后按下例扩展；不改动其他视觉规范）
@Composable
fun WebBookmarkCard(
    bookmark: WebBookmarkCardUiModel,
    onClick: (WebBookmarkCardUiModel) -> Unit,
    modifier: Modifier = Modifier,
    showDescription: Boolean = true,
    onSaveOffline: ((WebBookmarkCardUiModel) -> Unit)? = null,
    offlineSaving: Boolean = false
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    // …原布局不变：把 Column 底部原有的 WebBookmarkFooter(...) 调用替换成下面这段 Row（保留原 Footer 组件，只把它放进 weight(1f) 左侧）…
    if (onSaveOffline != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = WebBookmarkCardTokens.FooterGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WebBookmarkFooter(
                domain = bookmark.domain,
                faviconUrl = bookmark.faviconUrl,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "存为离线文章",
                style = textStyles.labelSmall,
                color = colors.textPrimary,
                modifier = Modifier
                    .clip(MochiRoundedRectangle(12.dp))
                    .clickable(enabled = !offlineSaving, role = Role.Button, onClickLabel = "存为离线文章") {
                        onSaveOffline(bookmark)
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
    // 注：onSaveOffline == null 时保留原 WebBookmarkFooter 调用即可，不改其他布局。
}
```

> 注意：`WebBookmarkCard` 根布局本身有 `clickable`（打开内置浏览器）；内层按钮的 `clickable` 会消费点击事件，不会误触发打开网页。若想更克制，可把该动作只放进长按菜单。
> 需要 import：`androidx.compose.foundation.clickable`、`androidx.compose.ui.draw.clip`、`androidx.compose.ui.semantics.Role`、`androidx.compose.ui.unit.dp`、`ui.feice.mochi.shape.MochiRoundedRectangle`（与卡片既有写法一致）。

卡片墙 ViewModel 接线：

```kotlin
sealed interface OfflineClipUiState {
    data object Idle : OfflineClipUiState
    data class Saving(val url: String) : OfflineClipUiState
    data class Saved(val title: String, val readingMinutes: Int, val file: File) : OfflineClipUiState
    data class Failed(val reason: WebClipFailureReason, val message: String) : OfflineClipUiState
}

@HiltViewModel
class WebBookmarksViewModel @Inject constructor(
    private val bookmarksRepository: WebBookmarkRepository,
    private val webClipperService: WebClipperService,
    private val bookImportPipeline: BookImportPipeline
) : ViewModel() {
    private val _clipStates = MutableStateFlow<Map<Long, OfflineClipUiState>>(emptyMap())
    val clipStates: StateFlow<Map<Long, OfflineClipUiState>> = _clipStates.asStateFlow()

    fun saveOffline(context: Context, bookmark: WebBookmarkCardUiModel, targetFolderId: String? = null) {
        if (_clipStates.value[bookmark.id] is OfflineClipUiState.Saving) return
        viewModelScope.launch {
            _clipStates.update { it + (bookmark.id to OfflineClipUiState.Saving(bookmark.url)) }
            val clipDir = File(context.cacheDir, "webclips/${java.util.UUID.randomUUID()}").apply { mkdirs() }
            when (val result = webClipperService.fetchAndClipAsync(
                url = bookmark.url,
                outputDirectory = clipDir,
                downloadImagesOffline = true
            )) {
                is WebClipResult.Failure -> {
                    clipDir.deleteRecursively()
                    _clipStates.update {
                        it + (bookmark.id to OfflineClipUiState.Failed(result.reason, result.message))
                    }
                }
                is WebClipResult.Success -> {
                    val savedFile = result.savedFile
                    if (savedFile == null) {
                        _clipStates.update { it + (bookmark.id to OfflineClipUiState.Failed(WebClipFailureReason.SAVE_FAILED, "未生成离线文件")) }
                        return@launch
                    }
                    val heroLocal = result.article.heroLocalAssetPath()?.let { File(savedFile.parentFile, it) }
                    val document = BookImportPipeline.Document(
                        uri = android.net.Uri.fromFile(savedFile),
                        name = savedFile.name,
                        localFile = savedFile,
                        persistSourceUri = false,          // 临时剪藏目录不可持久保留 URI
                        titleOverride = result.article.title,
                        authorOverride = result.article.author,
                        fallbackCoverPath = heroLocal?.takeIf { it.isFile }?.absolutePath
                    )
                    val import = bookImportPipeline.import(
                        context = context,
                        documents = listOf(document),
                        copyIntoApp = true,
                        targetFolderId = targetFolderId,
                        groupByAuthorizedSource = false
                    )
                    if (import.imported == 1) {
                        clipDir.deleteRecursively()    // 快照已复制 .md 与 assets/，可清理临时目录
                        _clipStates.update {
                            it + (bookmark.id to OfflineClipUiState.Saved(
                                result.article.title, result.article.readingMinutes, savedFile
                            ))
                        }
                    } else {
                        val failure = import.outcomes.firstOrNull()
                        clipDir.deleteRecursively()
                        _clipStates.update {
                            it + (bookmark.id to OfflineClipUiState.Failed(
                                WebClipFailureReason.SAVE_FAILED,
                                failure?.failureMessage ?: "加入书架失败（${failure?.status}）"
                            ))
                        }
                    }
                }
            }
        }
    }
}
```

UI 提示建议：保存中仅把按钮文案换成「正在保存…」（不盖黑、不转圈）；成功用 `MochiToast` 提示「已存入书架 · 约 N 分钟」，并提供「去阅读」动作直接打开文章（见 §7）；失败按 §3.3 显示 `reason` 对应文案与 `message` 细节。

---

## 6. 接线二：`MochiBrowserSheet` 加「存为离线文章」

### 6.1 现状（mochi-compose 0.6.6）

`MochiBrowserSheet` 的公开签名为：

```kotlin
MochiBrowserSheet(
    state: MochiBrowserState,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    colors: MochiBrowserColors = MochiBrowserDefaults.colors(),
    behavior: MochiBrowserBehavior = MochiBrowserDefaults.behavior(),
    onExternalUri: ((Uri) -> Unit)? = null
)
```

0.6.6 **没有** topBarActions / toolbar 插槽；因此推荐用 `Box` 叠一枚极简胶囊按钮（底部右侧，避开底栏），视觉符合 `UI_GUIDELINES.md`：系统无衬线、`ShufangTheme.colors.pillButton` 底 + `onPillButton` 字、G2 胶囊圆角（`MochiRoundedRectangle(22.dp)`）、0.5dp 描边、无阴影无徽章、触控热区 ≥ 44dp：

```kotlin
@Composable
fun WebClipBrowserHost(
    browser: MochiBrowserState,
    webClipperService: WebClipperService,
    onSaved: (WebClipResult.Success) -> Unit,
    onFailed: (WebClipResult.Failure) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val colors = ShufangTheme.colors

    Box(modifier = modifier.fillMaxSize()) {
        MochiBrowserSheet(
            state = browser,
            behavior = MochiBrowserDefaults.behavior(
                dismissStyle = MochiBrowserDismissStyle.Close,
                externalPolicy = MochiBrowserExternalPolicy.Ask,
                showBottomBar = true,
                collapseBarsOnScroll = true
            )
        )
        if (browser.isVisible && browser.currentUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 84.dp) // 避开 showBottomBar
                    .clip(MochiRoundedRectangle(22.dp))
                    .background(colors.pillButton, MochiRoundedRectangle(22.dp))
                    .border(0.5.dp, colors.separator, MochiRoundedRectangle(22.dp))
                    .clickable(enabled = !saving, role = Role.Button, onClickLabel = "存为离线文章") {
                        val url = browser.currentUrl
                        scope.launch {
                            saving = true
                            try {
                                val clipDir = File(context.cacheDir, "webclips/${java.util.UUID.randomUUID()}").apply { mkdirs() }
                                // 优先尝试从 WebView 取渲染后的 DOM（SPA / 动态页更准）
                                val result = clipFromMochiBrowserOrNetwork(
                                    context = context,
                                    browser = browser,
                                    url = url,
                                    webClipperService = webClipperService,
                                    clipDir = clipDir
                                )
                                when (result) {
                                    is WebClipResult.Success -> onSaved(result)
                                    is WebClipResult.Failure -> onFailed(result)
                                }
                            } finally {
                                saving = false
                            }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (saving) "正在保存…" else "存为离线文章",
                    style = MochiTheme.textStyles.labelMedium,
                    color = colors.onPillButton,
                    maxLines = 1
                )
            }
        }
    }
}
```

### 6.2 路径 A：WebView 渲染后 DOM（SPA / 动态页）

`MochiBrowserState` 的 `webView` 在 mochi-compose 0.6.6 中是 Kotlin `internal` 属性（字节码名 `getWebView$mochi_compose_release`），公开 API 只暴露 `currentUrl` / `pageTitle` / `isLoading` 等。若必须读取渲染后 DOM，可用下面的反射适配器（失败时返回 null 并记录原因，自动回退联网抓取）；mochi-compose 升级后若内部访问器改名，也只是回退到路径 B，不会崩溃：

```kotlin
private fun mochiWebViewOf(state: MochiBrowserState): WebView? {
    return try {
        val method = state.javaClass.getMethod("getWebView\$mochi_compose_release")
        method.invoke(state) as? WebView
    } catch (e: ReflectiveOperationException) {
        android.util.Log.w("WebClipper", "MochiBrowserSheet 内部 WebView 访问器不可用，改用联网抓取", e)
        null
    } catch (e: SecurityException) {
        android.util.Log.w("WebClipper", "读取 MochiBrowserSheet WebView 被拒绝", e)
        null
    }
}

private fun readAssetText(context: Context, name: String): String? = try {
    context.assets.open("web_clipper/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
} catch (e: java.io.IOException) {
    android.util.Log.w("WebClipper", "缺少 asset/web_clipper/$name", e)
    null
}

private suspend fun clipFromMochiBrowserOrNetwork(
    context: Context,
    browser: MochiBrowserState,
    url: String,
    webClipperService: WebClipperService,
    clipDir: File
): WebClipResult {
    // 1) 先试 WebView 渲染后 HTML（脚本返回 JSON 字符串；evaluateJavascript 回调在主线程）
    val webView = mochiWebViewOf(browser)
    if (webView != null && !browser.isLoading) {
        val bridgeJs = readAssetText(context, "readability_bridge.js")
        if (bridgeJs != null) {
            val snapshot = readWebViewSnapshot(webView, bridgeJs, readAssetText(context, "Readability.js"))
            if (snapshot != null) {
                val html = snapshot.optString("html")
                val pageUrl = snapshot.optString("url").ifBlank { url }
                if (snapshot.optBoolean("ok") && html.isNotBlank()) {
                    val result = webClipperService.clipHtmlAsync(
                        html = html,
                        url = pageUrl,
                        outputDirectory = clipDir,
                        downloadImagesOffline = true
                    )
                    if (result is WebClipResult.Success) return result
                    // 提取失败则继续尝试联网抓取（有些页面 Readability/DOM 快照反而不完整）
                }
            }
        }
    }
    // 2) 回退：安全联网抓取原链接
    return webClipperService.fetchAndClipAsync(
        url = url,
        outputDirectory = clipDir,
        downloadImagesOffline = true
    )
}

/** 在 WebView 内执行提取脚本并同步等待回调结果（需在主线程调用，最多等 3 秒）。 */
private suspend fun readWebViewSnapshot(
    webView: WebView,
    bridgeJs: String,
    readabilityJs: String?
): org.json.JSONObject? = suspendCancellableCoroutine { cont ->
    fun finish(raw: String?) {
        val jsonText = WebViewBridgeResultDecoder.decodeEvaluatedString(raw)
        val parsed = if (jsonText == null) null else try {
            org.json.JSONObject(jsonText)
        } catch (e: org.json.JSONException) {
            android.util.Log.w("WebClipper", "WebView 快照 JSON 解析失败", e)
            null
        }
        if (cont.isActive) cont.resume(parsed)
    }
    try {
        if (readabilityJs != null) webView.evaluateJavascript(readabilityJs, null)
        webView.evaluateJavascript(bridgeJs) { raw -> finish(raw) }
    } catch (e: RuntimeException) {
        android.util.Log.w("WebClipper", "执行 WebView 提取脚本失败", e)
        if (cont.isActive) cont.resume(null)
    }
    cont.invokeOnCancellation { /* 页面关闭：忽略迟到的 evaluateJavascript 回调 */ }
}
```

说明：

- `readWebViewSnapshot` 的 `finish` 可能从主线程回调触发；`suspendCancellableCoroutine` 可直接 `resume`，调用方在 `viewModelScope` / `rememberCoroutineScope` 中执行即可。需要 `import kotlin.coroutines.resume`、`kotlinx.coroutines.suspendCancellableCoroutine`。若主仓已有自己的 JS 桥回传封装，按同样逻辑替换即可。
- `evaluateJavascript` 返回的 JS 字符串会被 Android 再包一层 JSON 字符串字面量；必须先用 `WebViewBridgeResultDecoder.decodeEvaluatedString(raw)` 解包一次，再 `JSONObject(...)` 解析。
- `readability_bridge.js` 返回的 `html` 已经是「带 `<title>` / `<meta name="author">` / `og:site_name` / `article:published_time` / `og:image` 的包装 HTML」（Readability 模式）或「去噪后的完整 DOM 快照」（回退模式），直接传给 `clipHtmlAsync` 即可；`url` 字段保证 `source_url` 是页面真实地址而不是 `about:blank`。
- `MochiBrowserBehavior.javaScriptEnabled` 若被关闭，Readability 无法运行；对需要 JS 渲染的页面请在 `MochiBrowserDefaults.behavior(..., javaScriptEnabled = true)` 中显式开启（与页面加载本身一致）。
- 页面体积异常大时，桥接脚本最多返回 1.5M 字符并置 `truncated: true`；原生侧若 `truncated` 为 true 可提示「页面过大，已截取可读部分」。

### 6.3 路径 B：默认安全联网抓取

不需要 WebView，直接 `webClipperService.fetchAndClipAsync(url, outputDirectory = clipDir)`：对新闻站、博客（SSR / 静态 HTML）最稳定；遇到 `EXTRACTION_FAILED`（纯 JS 渲染页）再引导用户走路径 A 或提示「网页需要登录 / 动态渲染」。轨道 B 卡片墙的「存为离线文章」直接用路径 B 即可。

---

## 7. 保存后直接进 `md-engine` / 书架阅读

### 7.1 立即用 md-engine 阅读（霞鹜文楷）

轨道 D 的 md-engine 通过 `window.__shufangMd.invoke('open', payloadJsonString)` 打开文档（见 `md-engine/INTEGRATION.md §3.3`）：

```kotlin
fun openClippedArticleInMdEngine(webView: WebView, article: ClippedArticle, theme: String = "morning") {
    // 关键：md-engine 不解析 YAML frontmatter，必须传「仅正文」，否则 --- 会被渲染成水平线 + 一堆 key: value 文本
    val payload = JSONObject()
        .put("markdown", article.markdownForReader())
        .put("theme", theme)
    val arg = JSONObject.quote(payload.toString())   // 参数是 JSON 字符串，不是裸对象
    webView.evaluateJavascript("window.__shufangMd && window.__shufangMd.invoke('open', $arg)", null)
}
```

**离线图片在 md-engine 里的显示**：md-engine 对外链 `http(s)` 图片一律用占位卡「外链图片已离线拦截」，但会正常懒加载**相对路径 / `data:`** 图片。因此建议剪藏时 `downloadImagesOffline = true`，让正文图片变成 `assets/xxx-01.png` 相对路径；然后在阅读器 WebView 的 `WebViewAssetLoader` 上追加一个路径处理器，把 `/md_engine/assets/` 映射到当前文章的 `clipDir/assets/`（或书架快照的 `assets/` 目录）：

```kotlin
class ClipAssetsPathHandler(private val assetsDir: File) : WebViewAssetLoader.PathHandler {
    private val root: File = assetsDir.canonicalFile
    override fun handle(path: String): WebResourceResponse? {
        val decoded = Uri.decode(path).substringBefore('?').substringBefore('#')
        if (decoded.isBlank() || decoded.contains('\\') || decoded.startsWith('/')) return null
        val file = File(root, decoded).canonicalFile
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile) return null
        val mime = when (file.extension.lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            else -> return null
        }
        return WebResourceResponse(mime, null, file.inputStream())
    }
}

// WebViewAssetLoader.Builder() … 既有路径 …
//   .addPath("/md_engine/assets/", ClipAssetsPathHandler(File(clipDir, "assets")))
// 注意：多篇文章共用同一个阅读器 WebView 时，PathHandler 指向「当前打开文章」的目录即可；
// 或把每篇文章挂到独立前缀（/webclip/<id>/assets/），并在传给 md-engine 前把 `assets/` 改写为该前缀。
// 该 handler 只放行 png/jpg/jpeg/gif/webp/bmp，root 规范化后做前缀校验，拒绝 ../ 与任何非图片文件。
```

> 若使用主仓原生 Markdown 阅读器（`MarkdownParser` + `MarkdownSnapshotStore`）读，不需要额外 PathHandler：导入书架时快照已经把 `assets/...` 复制到快照目录并做校验。两条阅读路径二选一即可。

### 7.2 存入书架（`BookImportPipeline` + Room）

`BookEntity.format = "MARKDOWN"` 已受主仓支持（`BookFormat.MARKDOWN`）。把 §5 里 `saveOffline` 的导入段单独看：

```kotlin
val heroLocal = result.article.heroLocalAssetPath()?.let { File(savedFile.parentFile, it) }
val document = BookImportPipeline.Document(
    uri = Uri.fromFile(savedFile),
    name = savedFile.name,              // 以 .md 结尾，BookFormat.fromExtension = MARKDOWN
    localFile = savedFile,              // 主仓直接读该本地路径
    persistSourceUri = false,           // 临时目录，不持久化 sourceUri
    titleOverride = result.article.title,
    authorOverride = result.article.author,
    fallbackCoverPath = heroLocal?.takeIf { it.isFile }?.absolutePath
)
val import = bookImportPipeline.import(
    context = context,
    documents = listOf(document),
    copyIntoApp = true,
    targetFolderId = null,              // 或传入「网页剪藏」文件夹 id
    groupByAuthorizedSource = false
)
if (import.imported == 1) clipDir.deleteRecursively()
```

- `BookImportPipeline.import()` 对 `MARKDOWN` 会调用 `MarkdownSnapshotStore.createWithMetadata(context, bookId, readableLocation, …)`：读取本地 `.md`，`MarkdownNativeParser.inspect()` 读出 frontmatter 的 `title` / `author`，把相对路径 `assets/...` 一并复制进快照并做 SHA-256 清单；`BookEntity` 入库后出现在书架。
- `source_url` 在 frontmatter 里保留原文出处；如需「同一链接重复剪藏不重复入库」，可在 ViewModel 里用 `bookRepository.getAllBooks().first()` 查 `sourceUri`/`sourceDisplayName`，或后续给 `BookEntity` 加 `sourceUrl` 列（本模块不强行侵入主仓 schema）。
- `fallbackCoverPath` 只在有离线化成功的头图时传入；没有头图时主仓会使用默认封面逻辑，不会产生裂图。
- 入库成功后 `clipDir` 可删：快照目录已完整复制 `.md` 与 `assets/`。

---

## 8. 安全底线对照表（plan.md → 实现 → 测试）

| 要求 | 实现位置 | 行为 | 对应测试 |
| --- | --- | --- | --- |
| 仅允许 http/https | `WebClipSsrfGuard.validate/validateSyntax`、`ArticleUrls.cleanHttpUrl/cleanLinkUrl` | `file:` / `ftp:` / `javascript:` / `data:` / `intent:` 等拒绝；带用户名密码/空链接/超 4096 字符 → `INVALID_URL` | `ssrfGuardBlocks…`、`articleUrlsClean…`、`resolvesBaseHref…` |
| 防内网 / 回环 / IPv6 / 链路本地 | `WebClipSsrfGuard`（与轨道 B 同规则表） | 拒绝 `127/8`、`10/8`、`172.16/12`、`192.168/16`、`169.254/16`、`100.64/10`、`0/8`、`198.18/15`、`224+`、`192.88.99`、文档/基准段；IPv6 `::1`、`::`、`fe80::/10`、`fc00::/7`、`fec0::/10`、`ff00::/8`、`2001:db8::/32`、`2002::/16`、`2001::/32`、NAT64、IPv4-mapped / compatible；`localhost`、`*.local`、`*.internal`、`*.lan`、`*.home.arpa`、zone id；DNS 多地址任一命中即拦截 | `ssrfGuardBlocks…` |
| 连接期 DNS 二次校验（防 rebinding） | `WebClipperService` 的 OkHttp `Dns` → `guard.resolveForConnection` | 连接前再次校验地址；解析器被篡改/记录变化即抛 `WebClipBlockedHostException` | `ssrfGuardBlocks…`（规则 + `resolveSyntax` 不发起 DNS） |
| 逐跳重定向校验，最多 5 跳 | `WebClipperService.fetchResourceSafe` | 关闭自动重定向；`301/302/303/307/308` 手动解析 `Location`（支持相对路径），每跳 `guard.validateHttpUrl`（含 DNS）；循环检测、缺 Location、超 5 跳都返回结构化失败 | `serviceEnforcesResponseLimit…`（内网跳、循环、6 跳） |
| 响应体上限 5 MB | `WebClipLimits.MAX_RESPONSE_BYTES` + `readBodyLimitedStrict` | 先看 `Content-Length`，再按解压后字节流严格读 `maxBytes+1`；溢出立即停止并 `ResponseBody.close()`，返回 `RESPONSE_TOO_LARGE` | `serviceEnforcesResponseLimit…`（断言常量 = 5×1024×1024 并用 1024 字节上限验证） |
| 字符集解码 | `HtmlCharsetDecoder` | BOM → HTTP `Content-Type` charset → `<meta charset>` / `<?xml encoding>`（前 8 KB）→ UTF-8；`gb2312/gbk` 统一映射 GB18030；`CodingErrorAction.REPLACE` 不抛异常 | `serviceFetchesHtmlWithRedirectGbkCharset…`（HTTP 头 + meta 嗅探） |
| 超时 | `WebClipperService` OkHttpClient | connect 5s / read 12s / write 5s / call 25s；`SocketTimeoutException` 与 `InterruptedIOException` 均归为 `TIMEOUT` | 代码路径覆盖（未做慢测试） |
| 全部资源流关闭 | `response.use { … }` + `readBodyLimitedStrict` 内 `input.use` + `FileOutputStream.use` | 成功、重定向、错误、解析失败、图片失败所有分支都关闭；临时文件 `finally` 清理 | 全量用例 + 自审 |
| 本地 `.md` 原子写入 | `WebClipperService.writeBytesAtomically` | 同目录 `.文件名.<uuid>.tmp` 写完 → `fd.sync()` → `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`；不支持原子移动时退回 `REPLACE_EXISTING` | `serviceFetchesHtml…`（落盘、覆盖、无 `.tmp` 残留） |
| 零空 catch / 结构化失败 | 全部 Kotlin 文件 | 无空 catch；所有网络/解析/落盘失败均带 `reason` + 具体 `message`（+ `httpStatus` / `cause`）；可选图片失败进入 `warnings` | 静态扫描 + 所有失败用例 |
| 先剥 `<script>/<style>/<iframe>/nav/footer/aside/广告/跟踪像素` | `ArticleExtractor.cleanDocument` + `cleanInsideContent` | 标签/role/隐藏样式/广告 class 或 id 正则/`data-ad`/`ins.adsbygoogle`/1×1 或 tracker 图片；对包住大半正文的容器做保守保护；容器内再过一遍 + 链接密度清洗 | `extractsChineseNewsArticle…`、`extractsTechBlog…`、`resolvesBaseHref…` |
| 正文提取 | `selectContentRoot` | 段落长度 + 标点密度给父/祖父节点打分；`article/main/[itemprop=articleBody]` 加分；正负 class 权重；链接密度惩罚；向 `<article>/<main>` 结构容器提升（合并多 `<section>`）；JSON-LD `articleBody` 与整页 body 兜底 | 新闻 / 技术博客 / JSON-LD / 文档标题用例 |
| 标题 / 作者 / 站点 / 时间 / 头图 / 插图 | `collectMeta` + `JsonLdScanner` + `resolveTitle/Author/PublishedAt/Excerpt` + `buildImageList` | OpenGraph、Twitter Cards、JSON-LD（`@graph`/数组/Person/ImageObject）、`<title>` 去站点后缀、`h1`、`[rel=author]`、`.byline`、`<time datetime>`；`og:image`/JSON-LD 与正文首图共同决定头图 | `extractsChineseNewsArticle…`、`extractsJsonLd…`、`extractsTitleFromDocumentTitle…` |
| HTML → Markdown 保真 | `MarkdownConverter` | 标题（h1 降 h2，唯一 H1 文章标题，重复标题剥离）、段落、引用（多段）、代码块（语言、围栏自适应、`<br>` 保真、空行保留）、GFM 表格（`colspan/rowspan` 网格展开、对齐、`|` 转义）、嵌套/有序/任务列表、图片（懒加载属性、`srcset`、`base href`、协议相对、figure 题注）、外链（仅 http/https/mailto/tel） | 技术博客 / 表格 / 代码块 / base href 用例 |
| 图片绝对 URL 清洗 | `ArticleUrls.cleanMediaUrl` + `resolveImageSource` | 相对转绝对、去 fragment 与常见跟踪参数、拒绝 `data:`/`javascript:`/`blob:`/内网字面量/占位图/跟踪像素；不信任服务器 Content-Type，按魔数只收 PNG/JPEG/GIF/WebP/BMP（拒 SVG 防脚本） | `resolvesBaseHref…`、`serviceReadsHtmlFromWebView…`、`serviceSkipsImage…` |
| 离线图片安全 | `WebClipperService.downloadOfflineImages` | 每张再过 `guard.validateHttpUrl`（含 DNS）；单张 2 MB、总量 12 MB、最多 32 张；写 `assets/` 同样原子；失败保留绝对 URL 并写 `warnings` | `serviceReadsHtmlFromWebView…`、`serviceSkipsImage…` |
| YAML frontmatter 注入防护 | `YamlFrontMatter.quote/render` | 全部字符串双引号 + 反斜杠/引号转义 + 换行/控制字符压成空格；固定 6 键顺序；`reading_minutes` 数值校验 ≥1 | `frontMatterEscapes…`、`savedAtClock…` |
| 文件名安全清洗 | `SafeFileName` | 剔除 `/ \ : * ? " < > |`、控制字符；`..` 折叠；去首尾点/空格；Windows 保留名加 `_`；按 Unicode 码点截断不劈 emoji | `safeFileNameSanitizes…` |
| WebView / JS 桥接安全 | `readability_bridge.js` + `WebViewBridgeResultDecoder` | 只读 DOM、不发网络请求、不修改页面；克隆后去噪；HTML 上限 1.5M 字符并置 `truncated`；返回值经 JSON 编码/解码；最终仍由 `ArticleExtractor` 二次净化后才成为 Markdown | Chromium 离线实测 19/19 + `webViewBridgeResultDecoder…` |

---

## 9. 测试与实测验证

### 9.1 本机实际执行的验证（2026-12-20）

- **Kotlin 真实编译 + JUnit 4 单测（纯 JVM）**
  - 编译器：Kotlin `2.0.21`（`kotlin-compiler-embeddable`，Temurin JRE 17.0.21）。
  - 依赖版本与主仓一致：OkHttp `4.12.0`、Okio `3.6.0`、Jsoup `1.22.2`、kotlinx-coroutines-core-jvm `1.9.0`、MockWebServer `4.12.0`、JUnit `4.13.2`、Hamcrest `1.3`。
  - 命令结果：`OK (20 tests)`（`WebClipperTest`，0 failures，约 1.1s）。
  - 覆盖：新闻提取与去噪、技术博客代码块/引用/嵌套与任务列表/GFM 表格/图片 srcset/figure/外链清洗、Readability 开头 h2 标题去重、JSON-LD 元数据与 articleBody 兜底、文档标题 + DOM 署名 + `<time>`、colspan/rowspan 表格、`base href` + 懒加载 + AMP 图 + 危险 URL、frontmatter 转义与 round-trip、保存时间时区与非法时区回落、文件名清洗、阅读时长、WebView 回调解包、SSRF 18+ 地址与 DNS 混合/失败、URL 清洗、重定向 + GBK + meta 嗅探 + 原子覆盖、WebView HTML 不拉页面 + 离线图片下载 + 缺图警告、5 MB/类型/404/空响应/重定向循环/超跳/内网跳、图片 SSRF 跳过与警告、代码围栏空行保留与 `<pre><br>`。
- **`readability_bridge.js` 实测**
  - `node --check` 语法通过（Node v26.15.1）。
  - Chromium headless（Playwright，`context offline=True`，390×844）真实页面 + `setTimeout` 动态注入正文，**19/19 断言通过**：
    - 未注入 Readability：`engine = "dom-snapshot"`，抓到动态渲染后的正文，去掉 nav / footer / script / 广告 / 评论，保留 og 元数据，零 console error / pageerror；
    - 注入官方 Mozilla `Readability.js 0.5.0`（Apache-2.0，仅测试用，未随包发布）：`engine = "readability"`，`title / byline / siteName / html` 正确；
    - 两种 payload 的 `html` 再用本模块 `ArticleExtractor` 提取，均得到正确标题 / 作者 / 站点 / 发布时间 / 头图与干净正文。
- **静态自审**：全文件扫描无空 `catch`、无 `TODO/FIXME`；`shufang-reader` 的 `git status` 保持干净（未写入任何文件）。

### 9.2 合入主仓后的最终验收命令

```bash
# 主仓根目录（M0-2 包重命名后把包名替换为 app.shufang.reader.shufang.feature.webclipper）
./gradlew :app:testReleaseUnitTest --tests "com.huangder.lumibooks.shufang.feature.webclipper.WebClipperTest"
./gradlew :app:compileReleaseKotlin
./gradlew :app:lintRelease
```

真机 / 模拟器手测清单：

1. 网页收藏卡片点「存为离线文章」→ 出现「正在保存…」→ 成功后书架出现新书，封面为头图（若有），打开后正文使用霞鹜文楷，无广告/导航/评论；
2. `MochiBrowserSheet` 内打开一个 SPA / 动态页 → 点悬浮「存为离线文章」→ 若 Readability 已注入走 `readability`，否则 `dom-snapshot`，断网后仍能读正文与本地图片；
3. 打开 `http://192.168.1.1/`、`http://10.0.0.1/`、`http://[::1]/`、`http://169.254.169.254/`、重定向到内网的短链 → 全部提示安全拦截，无任何网络连接；
4. 找一篇 > 5 MB 的网页 → 提示内容过大并中止；PDF 链接 → 提示不是网页文章；
5. 断网后阅读已存文章：正文、本地 `assets/` 图片、代码块高亮、表格、引用正常；md-engine 顶部微字与刻度轨正常（见 md-engine `INTEGRATION.md §4`）。

---

## 10. 自审清单与结果

- [x] **括号 / 花括号 / 引号**：Kotlin 由 `kotlinc 2.0.21` 真实编译通过（0 error）；JS 由 `node --check` + Chromium 实测通过。
- [x] **零空 catch**：脚本逐 catch 扫描 + 人工复读确认，每个 catch 都有返回值 / 回落分支 / 结构化失败；没有 `catch (_: Exception) {}`。
- [x] **全部资源流关闭**：`response.use`、`readBodyLimitedStrict` 内 `input.use`、`FileOutputStream.use`、asset `bufferedReader().use`；OkHttpClient 复用同一实例；无悬空线程 / 连接。
- [x] **无 Android / Compose / Room 依赖**：三个 Kotlin 主文件仅依赖 JDK、Jsoup、OkHttp、Coroutines，可在 JVM 单测直接跑；UI 接线全部留给主仓 Compose 层。
- [x] **防 SSRF / DNS rebinding / 重定向跳 / DNS 混合地址**：与轨道 B 同规则，额外覆盖 `validateSyntax`（WebView 离线 HTML 不强制联网 DNS）与图片下载逐张校验。
- [x] **响应体上限**：5 MB 常量 + 流式 `maxBytes+1` 检测 + `Content-Length` 预检；图片同理（2 MB / 张、12 MB / 篇）。
- [x] **原子落盘**：`.md` 与图片均为「同目录临时文件 → 原子 move」，失败清理临时文件，不破坏已有旧文件；测试验证覆盖写与无 `.tmp` 残留。
- [x] **YAML frontmatter 注入防护**：换行/控制字符压平 + 双引号转义；测试覆盖 `---` / `reading_minutes: 99` 注入串与 emoji。
- [x] **文件名路径穿越**：`../`、`..`、非法字符、保留名、超长 emoji 均有测试；`assets` 相对路径不涉及目录穿越。
- [x] **Unicode 码点安全**：标题 / 作者 / 站点 / 摘要 / 文件名全部按码点截断，不劈代理对。
- [x] **噪声剥除**：script / style / noscript / iframe / svg / form / nav / footer / aside / 广告类名 / `data-ad` / 隐藏样式 / 1×1 跟踪像素 / 评论 / 相关推荐 / 分享条 / 空节点；类名 `download-note` 等不被 `ad` 正则误杀。
- [x] **图片安全与离线化**：绝对 URL 清洗、懒加载属性、srcset 最大图、`base href`、协议相对、figure 题注；离线图片按魔数识别且不收 SVG；失败的图片保留绝对链接并进入 `warnings`。
- [x] **Markdown 保真**：代码围栏语言与反引号自适应、代码块空行保留、`<pre><br>` 换行保真、表格 colspan/rowspan 展开、对齐、管道转义、嵌套/有序/任务列表、多段引用。
- [x] **与 md-engine 的契约**：明确 `markdownForReader()` 不含 frontmatter；离线图片相对路径 + `ClipAssetsPathHandler` 映射方案已给出。
- [x] **未改动主仓与其他轨道**：`/workspace/shufang-reader/` 只读参考，`git status --short` 为空；未触碰 `og-cards/`、`md-engine/`、`diagnostics/`、`ui-prototype/`。

### 已知限制 / 后续可增强

1. **纯 JS 渲染页**：仅靠 OkHttp 抓静态 HTML 可能拿不到正文（返回 `EXTRACTION_FAILED`，消息会提示）；需走 §6.2 WebView 快照 / Readability 路径。
2. **正文打分是启发式**：极端版式（超长评论、论坛帖、聚合页）可能漏选或选多；已有 JSON-LD `articleBody` 与整页 body 两级兜底。可后续按真实站点样本扩充正负 class 词表。
3. **视频 / 音频 / iframe**：按 plan.md 一律剥除，离线文章只保留文字与图片。
4. **SVG 图片**：为避免脚本注入不收；需要时可单独做 SVG 清洗后用 `<img>` 引用。
5. **`MochiBrowserState.webView` 为 mochi-compose 0.6.6 内部成员**：通过反射访问，升级库版本后可能失效，已设计为自动回退联网抓取（并记录日志）；长期建议向 mochi-compose 提议公开 `evaluateJavascript` 或 `onWebViewCreated` 钩子。
6. **md-engine 不解析 frontmatter**：见 §3.2 / §7.1；如果希望直接传完整 `.md` 文本，可在合入时给 `md-engine.js` 的 `preprocess()` 开头加 4 行剥离逻辑（`if (/^---\n/.test(text)) { const end = text.indexOf('\n---', 4); if (end > 0) text = text.slice(end + 4).replace(/^\n+/, ''); }`），本模块未改动轨道 D 文件。
7. **与轨道 B 的 `SsrfGuard` 重复**：两份规则表当前手工保持一致；若后续修改安全规则（如新增保留网段），需同步两处，或按 §2 的适配器方案合并。

---

*文档结束 · 轨道 F · 2026-12-20*
