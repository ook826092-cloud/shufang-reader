# 轨道 B · OG 网页收藏卡片 + 必应轻搜模块 · 合入说明

> 版本：2026-12-20 · 适用主仓：`shufang-reader`（`app.shufang.reader`，当前源码包名 `com.huangder.lumibooks`）
> 本目录独立于 `/workspace/shufang-reader/`，**未改动主仓任何文件**。合入时按下文逐段接线即可。

---

## 1. 交付清单

| 文件 | 作用 |
|---|---|
| `WebBookmarkModels.kt` | Room 实体 `WebBookmarkEntity`、预览 / 抓取结果 / UI 状态模型、文本规范化与安全截断、`SharedTextUrlExtractor`、`SharedIntentUrlReader`、`BingSearchHelper`、实体 ⇄ UI 映射 |
| `OpenGraphFetcher.kt` | 防 SSRF 抓取器：`SsrfGuard`（静态主机名 + DNS 逐地址校验 + OkHttp 连接期 DNS 二次校验）、逐跳重定向校验、128 KB 上限、connect 5s / read 8s、Jsoup 解析 OG / Twitter Cards / `<base href>` / 字符集 / favicon，结构化失败结果 |
| `WebBookmarkCard.kt` | Compose 极简卡片：纯白 / 冷灰白 / OLED（`ShufangTheme.colors`）、G2 圆角 26dp、左文右图 / 无图整行、底部小域名 + favicon，零徽章零阴影 |
| `OpenGraphFetcherTest.kt` | 纯 JVM 单测：OG 解析、Twitter / `<title>` / 首段兜底、`<base href>` 与相对路径、SSRF 内网 / 回环 / 链路本地 / IPv4-mapped IPv6、逐跳重定向、128 KB 上限、字符集、超长截断、必应 URL 编码、分享文本提取 URL、实体映射 |
| `INTEGRATION.md` | 本文档：合入步骤、DAO / Migration 片段、`ACTION_SEND` 接线点、`MochiBrowserSheet` 接线、安全说明与自审清单 |

### 包路径与 M0-2 迁移

所有 Kotlin 文件当前包名为：

```kotlin
package com.huangder.lumibooks.shufang.feature.webbookmark
```

- 与主仓当前源码包名一致（`app/src/main/java/com/huangder/lumibooks/...`）；
- **M0-2 全局重命名（`com.huangder.lumibooks` → `app.shufang.reader`）时**，把上述 package 与 import 一并原子替换为
  `app.shufang.reader.shufang.feature.webbookmark`（或 M0-2 拍板的最终映射），不要只改一半；
- 主仓目录建议放 `app/src/main/java/com/huangder/lumibooks/shufang/feature/webbookmark/`（与 DEVELOPMENT_PLAN 的 `shufang/feature/**` 分区一致）。

---

## 2. 依赖与权限（零新增依赖）

对照 2026-12-20 的 `app/build.gradle.kts`，本模块只用到主仓**已有**依赖，**不需要改 Gradle 依赖**：

| 用途 | 已有依赖 |
|---|---|
| HTTP / 重定向 / DNS 校验 | `com.squareup.okhttp3:okhttp:4.12.0` |
| HTML 元数据解析 | `org.jsoup:jsoup:1.22.2` |
| 卡片缩略图 / favicon | `io.coil-kt:coil-compose:2.7.0` |
| Compose / Mochi 形状与主题 | `compose-bom:2026.06.01`、`mochi-compose:0.6.6`、既有 `shufang/design/ShufangTheme.kt` |
| Room | `androidx.room:room-runtime/ktx/compiler:2.8.4` |
| 协程 | `kotlinx-coroutines-android:1.9.0` |
| 单测 | `junit:4.13.2`、`com.squareup.okhttp3:mockwebserver:4.12.0` |

权限：`AndroidManifest.xml` 已有 `android.permission.INTERNET`（第 12 行附近）。`ACTION_SEND` + `text/plain` 的过滤器**已经存在**（`MainActivity` 的第 324–339 行 `SEND` / `SEND_MULTIPLE` 过滤器，含 `text/plain`），因此系统分享菜单已经会把网页链接分享进随身书房，只差把 `EXTRA_TEXT` 接到本模块。

---

## 3. 合入主仓：复制文件

```bash
# 在 shufang-reader 仓库根目录执行（假设轨道 B 目录与本仓库同级）
mkdir -p app/src/main/java/com/huangder/lumibooks/shufang/feature/webbookmark
cp ../shufang-modules/og-cards/WebBookmarkModels.kt \
   ../shufang-modules/og-cards/OpenGraphFetcher.kt \
   ../shufang-modules/og-cards/WebBookmarkCard.kt \
   app/src/main/java/com/huangder/lumibooks/shufang/feature/webbookmark/

mkdir -p app/src/test/java/com/huangder/lumibooks/shufang/feature/webbookmark
cp ../shufang-modules/og-cards/OpenGraphFetcherTest.kt \
   app/src/test/java/com/huangder/lumibooks/shufang/feature/webbookmark/
```

> `WebBookmarkCard.kt` 依赖既有 `com.huangder.lumibooks.shufang.design.ShufangTheme` / `LocalShufangThemeColors`（提供纯白 / 冷灰 / OLED 三态色板）；如果 M0 期间该文件路径调整，只需同步改这一处 import。

---

## 4. Room：DAO、实体与 Migration

### 4.1 `WebBookmarkDao.kt`（新建，建议放 `data/local/dao/WebBookmarkDao.kt`）

```kotlin
package com.huangder.lumibooks.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.huangder.lumibooks.shufang.feature.webbookmark.WebBookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class WebBookmarkDao {

    @Query("SELECT * FROM web_bookmarks ORDER BY createdAt DESC")
    abstract fun observeAll(): Flow<List<WebBookmarkEntity>>

    @Query("SELECT * FROM web_bookmarks WHERE readState != 'UNREAD' ORDER BY createdAt DESC")
    abstract fun observeRead(): Flow<List<WebBookmarkEntity>>

    @Query("SELECT * FROM web_bookmarks WHERE url = :url LIMIT 1")
    abstract suspend fun findByUrl(url: String): WebBookmarkEntity?

    @Query("SELECT * FROM web_bookmarks WHERE id = :id LIMIT 1")
    abstract suspend fun findById(id: Long): WebBookmarkEntity?

    @Query(
        "SELECT * FROM web_bookmarks WHERE title LIKE '%' || :query || '%' " +
            "OR description LIKE '%' || :query || '%' OR domain LIKE '%' || :query || '%' " +
            "ORDER BY createdAt DESC"
    )
    abstract fun search(query: String): Flow<List<WebBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insert(entity: WebBookmarkEntity): Long

    @Update
    abstract suspend fun update(entity: WebBookmarkEntity)

    /** URL 唯一索引：已存在则保留原 id / createdAt / lastOpenedAt 更新元数据；不存在则插入。 */
    @Transaction
    open suspend fun upsert(entity: WebBookmarkEntity): Long {
        val existing = findByUrl(entity.url)
        return if (existing == null) {
            insert(entity)
        } else {
            update(entity.copy(id = existing.id, createdAt = existing.createdAt, lastOpenedAt = existing.lastOpenedAt))
            existing.id
        }
    }

    @Query("UPDATE web_bookmarks SET readState = :state, updatedAt = :now WHERE id = :id")
    abstract suspend fun updateReadState(id: Long, state: String, now: Long)

    @Query("UPDATE web_bookmarks SET lastOpenedAt = :now, readState = :state, updatedAt = :now WHERE id = :id")
    abstract suspend fun markOpened(id: Long, now: Long, state: String)

    @Query("UPDATE web_bookmarks SET fetchError = :message, updatedAt = :now WHERE id = :id")
    abstract suspend fun recordFetchError(id: Long, message: String, now: Long)

    @Query("DELETE FROM web_bookmarks WHERE id = :id")
    abstract suspend fun deleteById(id: Long)
}
```

### 4.2 `AppDatabase.kt` 改动（当前 `version = 33`）

1. imports 增加：
   ```kotlin
   import com.huangder.lumibooks.shufang.feature.webbookmark.WebBookmarkEntity
   import com.huangder.lumibooks.shufang.feature.webbookmark.WebBookmarkDao
   ```
   （DAO 若按上文放 `data.local.dao`，则 import DAO 即可，实体 import `com.huangder.lumibooks.shufang.feature.webbookmark.WebBookmarkEntity`。）
2. `@Database(entities = [...])` 末尾追加 `WebBookmarkEntity::class`；
3. `version = 33` → `version = 34`（若 M0 期间版本号已被别的改动推进，以合入时最新版本 `N` 为准，写成 `N + 1` 并对应下面的 Migration）；
4. 抽象方法追加：
   ```kotlin
   abstract fun webBookmarkDao(): WebBookmarkDao
   ```

### 4.3 `DatabaseMigrations.kt` 追加（与实体字段逐列一致）

```kotlin
/** OG 网页收藏（M2-1）：web_bookmarks 表 + 唯一 URL 索引 + createdAt 索引。 */
val MIGRATION_33_34 = object : Migration(33, 34) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `web_bookmarks` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`url` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`description` TEXT, " +
                "`imageUrl` TEXT, " +
                "`siteName` TEXT, " +
                "`faviconUrl` TEXT, " +
                "`domain` TEXT NOT NULL, " +
                "`readState` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`lastOpenedAt` INTEGER, " +
                "`fetchError` TEXT)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_web_bookmarks_url` ON `web_bookmarks` (`url`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_web_bookmarks_createdAt` ON `web_bookmarks` (`createdAt`)")
    }
}
```

> 注意：实体里 `readState` 是普通 `String` 列（不是 Room enum 转换），`readingState` 是实体类外的只读扩展属性，不会生成额外列；迁移 SQL 不要加 `DEFAULT`（实体未声明 `@ColumnInfo(defaultValue=...)`，加了会触发 Room 迁移校验不一致）。

### 4.4 `di/AppModule.kt` 注册

```kotlin
// addMigrations(...) 末尾追加
DatabaseMigrations.MIGRATION_33_34,

// 新增 provider
@Provides
@Singleton
fun provideWebBookmarkDao(database: AppDatabase): WebBookmarkDao = database.webBookmarkDao()

@Provides
@Singleton
fun provideOpenGraphFetcher(): OpenGraphFetcher = OpenGraphFetcher()
```

### 4.5 仓库层 `WebBookmarkRepository`（新建，建议放 `shufang/feature/webbookmark/WebBookmarkRepository.kt`）

```kotlin
@Singleton
class WebBookmarkRepository @Inject constructor(
    private val dao: WebBookmarkDao,
    private val fetcher: OpenGraphFetcher
) {
    val bookmarks: Flow<List<WebBookmarkEntity>> = dao.observeAll()

    /**
     * 分享文本 -> 抽 URL -> 抓取 OG -> 入库。全程不抛异常，返回结构化 UI 状态。
     */
    suspend fun ingestSharedText(text: CharSequence?): WebBookmarkShareUiState {
        val url = SharedTextUrlExtractor.extractFirst(text)
            ?: return WebBookmarkShareUiState.Failed(null, OpenGraphFailureReason.INVALID_URL, "没有在这段分享文字里找到 http/https 链接")
        return ingestUrl(url)
    }

    suspend fun ingestUrl(rawUrl: String): WebBookmarkShareUiState {
        val url = SharedTextUrlExtractor.extractFirst(rawUrl)
            ?: return WebBookmarkShareUiState.Failed(rawUrl, OpenGraphFailureReason.INVALID_URL, "链接格式无效")
        val existing = dao.findByUrl(url)
        return when (val result = fetcher.fetchAsync(url)) {
            is OpenGraphFetchResult.Success -> {
                val entity = result.preview.toEntity(existing = existing)
                val savedId = dao.upsert(entity)
                WebBookmarkShareUiState.Ready(
                    bookmark = entity.copy(id = savedId).toUiModel(),
                    reusedExisting = existing != null
                )
            }
            is OpenGraphFetchResult.Failure -> {
                if (existing != null) {
                    dao.recordFetchError(existing.id, "${result.reason}: ${result.message}", System.currentTimeMillis())
                }
                WebBookmarkShareUiState.Failed(url, result.reason, result.message)
            }
        }
    }

    suspend fun markOpened(id: Long) {
        dao.markOpened(id, System.currentTimeMillis(), WebBookmarkReadingState.READ.stored)
    }

    suspend fun markRead(id: Long, state: WebBookmarkReadingState) {
        dao.updateReadState(id, state.stored, System.currentTimeMillis())
    }

    suspend fun delete(id: Long) = dao.deleteById(id)
}
```

> 说明：`reusedExisting` 为 true 时保留原 `id` / `createdAt` / `lastOpenedAt`，卡片墙不会出现重复卡片。抓取失败时返回 `Failed`（界面显示明确原因与重试）；已存在的卡片仅记录 `fetchError`，不覆盖标题与摘要。

---

## 5. `ACTION_SEND` 接线点（MainActivity）

### 5.1 现状

- `MainActivity` 是 `launchMode="singleTask"`、`exported="true"`，Manifest 的 SEND 过滤器已包含 `text/plain`（第 324–339 行）；
- `onNewIntent`（第 282 行）已经 `setIntent(intent)` 后调用 `handleNavigationIntent(intent)` 与 `handleImportIntent(intent)`；
- `onCreate` 冷启动在约第 799 行同样调用 `handleNavigationIntent(intent)` 与 `handleImportIntent(intent)`；
- `extractImportUris()` 只处理 `EXTRA_STREAM` / `ClipData` 的文件 URI；纯文本链接分享的 URI 列表为空，`handleImportIntent` 直接 return。

### 5.2 新增 `handleWebBookmarkShareIntent`

在 `MainActivity` 注入（已有 `@AndroidEntryPoint`）：

```kotlin
@Inject lateinit var webBookmarkRepository: WebBookmarkRepository
private var pendingWebBookmarkShare by mutableStateOf<WebBookmarkShareUiState?>(null)
```

新增函数（放在 `handleImportIntent` 附近）：

```kotlin
/**
 * 处理「分享网页链接到随身书房」（ACTION_SEND + text/plain）。
 * 不转发 Intent、不读取 EXTRA_STREAM、不启动嵌套 Intent；只把 EXTRA_TEXT 当纯文本抽 URL。
 */
private fun handleWebBookmarkShareIntent(intent: Intent?) {
    if (intent == null) return
    if (intent.action != Intent.ACTION_SEND) return
    // 文件分享（EPUB/PDF/TXT 等带 EXTRA_STREAM 的）继续走 handleImportIntent，不抢管。
    if (intent.extractImportUris().isNotEmpty()) return
    val sharedUrl = SharedIntentUrlReader.extractSharedUrl(intent) ?: return
    pendingWebBookmarkShare = WebBookmarkShareUiState.Fetching(
        url = sharedUrl,
        domain = android.net.Uri.parse(sharedUrl)?.host?.removePrefix("www.").orEmpty()
    )
    lifecycleScope.launch {
        pendingWebBookmarkShare = webBookmarkRepository.ingestUrl(sharedUrl)
    }
}
```

在**两处**调用（与 `handleImportIntent` 并列）：

```kotlin
// onNewIntent(...) 内
handleNavigationIntent(intent)
handleImportIntent(intent)
handleWebBookmarkShareIntent(intent)   // 新增

// onCreate(...) 冷启动处（约第 799 行）
handleNavigationIntent(intent)
handleImportIntent(intent)
handleWebBookmarkShareIntent(intent)   // 新增
```

> 为什么 onCreate 与 onNewIntent 都要调：与 android-intent-security skill 的「热启动必须复用同一套校验」一致；`singleTask` 下从别的 App 再次分享会走 `onNewIntent`。

### 5.3 安全要点（对应 `android-intent-security` skill）

- **只读纯文本**：`SharedIntentUrlReader` 校验 `action == ACTION_SEND`、MIME 为 `text/*`，只读 `EXTRA_TEXT` / `ClipData` 文本 / `EXTRA_SUBJECT`；不读 `EXTRA_STREAM`，不消费 URI 授权；
- **不转发、不嵌套**：本模块从不调用 `startActivity(intent)`、`Intent.parseUri` 或处理嵌套 `Intent` extra；因此无需 `IntentSanitizer`。若未来新增「从分享内容打开某组件」的能力，必须先对嵌套 Intent 使用 `IntentSanitizer` 白名单（AndroidX Core ≥ 1.9.0 已在依赖内）；
- **不可信 extra 容错**：`getCharSequenceExtra` / `getStringExtra` 遇到恶意类型会抛 `RuntimeException`，`SharedIntentUrlReader` 按「不可信输入」捕获并回落到下一种文本来源，不让页面崩溃；空分享 / 无链接分享返回 null，界面不弹假卡片；
- **URL 再校验**：进入 `OpenGraphFetcher` 前再走一次 `SsrfGuard`（仅 http/https、拒绝内网 / 回环 / 链路本地 / 凭据链接），入库前 URL 已被规范化为 `HttpUrl.toString()`；
- **打开动作**：卡片点击只调 `MochiBrowserState.open(url)`（内置 `MochiBrowserSheet`），绝不 `Intent.ACTION_VIEW` 踢出应用；URL 打开前同样先过 `OpenGraphFetcher` 的 `SsrfGuard().validate(url) is Allowed`。

### 5.4 分享状态 UI 片段（Compose）

```kotlin
pendingWebBookmarkShare?.let { state ->
    when (state) {
        WebBookmarkShareUiState.Idle -> Unit
        is WebBookmarkShareUiState.Fetching -> {
            // 极简文本占位：不转圈、不盖黑；例如在「网页收藏」区域顶部显示「正在抓取 ${state.domain}…」
        }
        is WebBookmarkShareUiState.Ready -> {
            WebBookmarkCard(bookmark = state.bookmark, onClick = { bookmark ->
                // 1) 入库已由仓库完成；2) 点击走内置浏览器
                openInMochiBrowser(bookmark.url)
            })
        }
        is WebBookmarkShareUiState.Failed -> {
            // 明确展示 state.reason + state.message，提供「重试」与「用内置浏览器打开原链接」
        }
    }
}
```

---

## 6. 卡片墙与 `MochiBrowserSheet` 接线

### 6.1 卡片墙（「网页收藏 / 稍后读」分区）

```kotlin
@Composable
fun WebBookmarksScreen(
    viewModel: WebBookmarksViewModel,
    browser: MochiBrowserState
) {
    val items by viewModel.bookmarks.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().mochiSheetBackdrop(browser.sheetState)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(items, key = { it.id }) { entity ->
                WebBookmarkCard(
                    bookmark = entity,
                    onClick = { bookmark ->
                        viewModel.onOpened(bookmark.id)
                        // 入库 URL 已通过 SsrfGuard；这里直接走官方 MochiBrowserSheet
                        browser.open(bookmark.url)
                    }
                )
            }
        }
    }
    MochiBrowserSheet(
        state = browser,
        behavior = MochiBrowserDefaults.behavior(
            dismissStyle = MochiBrowserDismissStyle.Close,
            externalPolicy = MochiBrowserExternalPolicy.Ask,
            showBottomBar = true,
            collapseBarsOnScroll = true
        )
    )
}
```

- 卡片背景：`ShufangTheme.colors.card`（晨白 `#FFFFFF` / 冷灰模式纯白 / OLED `#1C1C1E`），页面底 `colors.groupedBackground`（冷灰白 `#F2F2F7` / OLED 纯黑 `#000000`）；
- 卡片 26dp G2 连续圆角，无阴影、无徽章；缩略图 84dp / 12dp 圆角；底部 favicon 14dp + 小域名；
- 图片 / favicon 由 Coil 加载，`OpenGraphFetcher` 已把指向内网 / 链路本地的 `og:image` / favicon 置空，Coil 不会请求这些地址；
- 如果希望把 Coil 的 DNS 也接入同一防线（防 DNS rebinding），可在主仓给 Coil 配置一个 `OkHttpClient`，其 `dns` 委托给 `SsrfGuard.resolveForConnection`（`internal`，可在同模块包内使用；或对外暴露一个 `fun lookupForConnection(host: String)`）。

### 6.2 搜索页「必应轻搜」

搜索框输入关键词后，本地书库结果留在同页上方，轻搜行点击/回车时：

```kotlin
val request = BingSearchHelper.buildRequest(query) ?: return   // 空白查询 -> null，不打开空白页
browser.open(request.url)
// request.url 形如：https://cn.bing.com/search?q=kotlin%20%E5%8D%8F%E7%A8%8B
```

- `BingSearchHelper.buildSearchUrl(query)` 生成 `https://cn.bing.com/search?q=...`（UTF-8 百分号编码，空格 `%20`，`&` / `=` / `+` 正确转义，关键词折叠空白并截断至 400 字符）；
- `BingSearchHelper.isBingSearchUrl(url)` 可用于「搜索框回填 / 标题显示」判断；
- 同样在 `MochiBrowserSheet` 内打开，不跳出应用。

---

## 7. 安全底线对照表（plan.md → 实现）

| 要求 | 实现位置 | 行为 |
|---|---|---|
| 仅允许 `http` / `https` | `SsrfGuard.validate` / `validateHttpUrl` | `file:` / `ftp:` / `javascript:` / `intent:` / `content:` 等返回 `UNSUPPORTED_SCHEME`；无协议头/畸形/带用户名密码/超 4096 字符返回 `INVALID_URL` |
| 解析 DNS 并拒绝内网 / 回环 / 链路本地 | `SsrfGuard.validateHttpUrl` + `resolveForConnection` | 拒绝 `127/8`、`10/8`、`172.16/12`、`192.168/16`、`169.254/16`、`100.64/10`、`0/8`、`198.18/15`、组播/保留/广播；IPv6 `::1`、`::`、`fe80::/10`、`fc00::/7`、`ff00::/8`、`2001:db8::/32`、`2002::/16`、`2001::/32`、NAT64、IPv4-mapped / IPv4-compatible；`localhost`、`*.localhost`、`*.local`、`*.internal`、`*.lan`、`*.home.arpa`、带 zone id 主机名 |
| 混合地址 | `validateHttpUrl` | DNS 返回多个地址时**任一**命中禁用范围即整体拦截 |
| 连接期二次校验 | `OpenGraphFetcher` 的 OkHttp `Dns` | 连接前再次调用 `guard.resolveForConnection`，降低 DNS rebinding / 记录变化风险 |
| 逐跳校验重定向 | `OpenGraphFetcher.fetch` | 关闭 OkHttp 自动重定向；`301/302/303/307/308` 手动解析 `Location`（支持相对路径），每跳 `guard.validateHttpUrl(nextUrl)`，最多 5 跳；循环检测与缺 `Location` 均返回结构化失败 |
| 最多读取前 128 KB | `readBodyLimited` + `WebBookmarkLimits.MAX_RESPONSE_BYTES` | 从解压后的字节流最多读 `131072` 字节即停止，`truncated` 标记写进 `OpenGraphPreview`；不抛「过大」错误，直接解析已读前缀 |
| 超时 connect 5s / read 8s | `OpenGraphFetcher` OkHttpClient | `connectTimeout=5s`、`readTimeout=8s`、`writeTimeout=5s`、`callTimeout=15s`；超时归类 `TIMEOUT` |
| 正确关闭 `ResponseBody` 与流 | `response.use { ... }` + `input.use { ... }` | 成功、重定向、错误、解析失败所有分支都由 `use` 关闭；不提前 return 泄漏 |
| 解析失败返回结构化结果 | `OpenGraphFetchResult.Failure(url, reason, message, httpStatus, cause)` | 13 种 `OpenGraphFailureReason`；`message` 含具体域名 / 状态码 / 原因，`cause` 保留底层异常，零空 catch |
| 分享 URL 解析合规 | `SharedIntentUrlReader` + `SharedTextUrlExtractor` | 只读 `ACTION_SEND` 的纯文本；不转发 Intent / 不读嵌套 Intent / 不消费 URI 授权；`onNewIntent` 与 `onCreate` 同一校验 |
| 媒体 URL 防 SSRF | `OpenGraphFetcher.sanitizeMediaUrl` | `og:image` / `twitter:image` / favicon 入预览前再过一遍校验；指向内网 / 本机 / 链路本地 / 非 http(s) 直接置 null，Coil 永远不会请求 |
| 文本截断不劈 emoji | `WebBookmarkText.truncate` | 按 Unicode 码点计数，`offsetByCodePoints` 截断 + 「…」；标题 120、摘要 240、站点名 60 |
| 字符集 | `OpenGraphParser.decodeHtml` | 优先级：BOM → HTTP `Content-Type` charset → `<meta charset>` / `http-equiv` 嗅探（前 8 KB）→ UTF-8；解码器 `CodingErrorAction.REPLACE`，GBK / GB2312 正常 |

---

## 8. 自审清单与结果

逐行检查所有 Kotlin 文件后确认：

- [x] **括号 / 花括号 / 引号**：四个 Kotlin 文件全部平衡（脚本核验 + 人工复读）。
- [x] **imports 与引用**：无未解析引用；不依赖主仓之外的类；`WebBookmarkModels.kt` / `OpenGraphFetcher.kt` 不含 Android UI 依赖，可在纯 JVM 单测直接运行。
- [x] **空安全**：`body`、`selectFirst`、`description`、`imageUrl`、`faviconUrl`、`lastOpenedAt`、`existing` 全部显式判空；`test` 中用 `requireNotNull` / 非空断言只在已断言成功之后。
- [x] **资源释放**：`response.use` 覆盖所有响应分支；`readBodyLimited` 用 `input.use` 关闭流；OkHttpClient 常驻可复用；ByteArrayOutputStream 无常驻资源。
- [x] **SSRF 边界**：protocol-relative、IPv4 字面量、IPv6 字面量（含方括号 / zone id / mapped / compatible / NAT64 / 6to4 / Teredo）、主机名后缀、混合 DNS 结果、重定向每一跳、图片 / favicon 二次校验均已覆盖。
- [x] **异常处理**：无空 `catch`；每个失败分支都带 `reason` + 具体 `message`（+ `cause` / `httpStatus`）；`SharedIntentUrlReader` 的 `RuntimeException` 捕获是针对不可信 Intent extra 的类型容错，且回落来源明确。
- [x] **Room**：实体字段与 Migration SQL 列一一对应；`readingState` 为类外扩展属性不会产生额外列；索引名与 `@Entity(indices = ...)` 显式一致；DAO `upsert` 用 `@Transaction` 解决 URL 唯一冲突。
- [x] **Compose**：无 `RoundedCornerShape`（全部 `MochiRoundedRectangle`）；不写死暖色 / 米黄；无阴影；三态颜色读 `ShufangTheme.colors`；文本样式读 `MochiTheme.textStyles`；图片失败有占位、无图时不占空框；`onClickLabel` 与 `Role.Button` 保证无障碍语义。
- [x] **测试**：21 个测试覆盖 plan.md 要求的 7 类 + 字符集 / 重定向 / 状态码 / 媒体地址清洗 / 实体映射；无外网依赖（MockWebServer 本机回环 + 可注入 resolver）。独立环境已真实编译并跑通：`OK (21 tests)`。
- [x] **未改动主仓**：`/workspace/shufang-reader/` 未被本任务写入（仅只读参考）。

### 8.1 合入后验证命令

```bash
# 主仓根目录；CI 使用 release 单测，本地两者都可
./gradlew :app:testReleaseUnitTest --tests "com.huangder.lumibooks.shufang.feature.webbookmark.OpenGraphFetcherTest"
./gradlew :app:compileReleaseKotlin
./gradlew :app:lintRelease
```

若 M0-2 已完成包重命名，把命令里的包名换成重命名后的 `app.shufang.reader.shufang.feature.webbookmark.OpenGraphFetcherTest`。

---

## 9. 合入注意事项 / 已知边界

1. **本目录不是独立 Gradle 工程**：`shufang-modules/og-cards/` 只是待合入源码，不能单独 `./gradlew test`；合入主仓后按 §8.1 编译与跑测。
   - 独立环境实测（2026-12-20）：
     - **纯 JVM 单测**：使用 Kotlin 2.0.21 编译器 + 主仓同版本依赖（OkHttp 4.12.0 / Okio 3.6.0 / Jsoup 1.22.2 / Coroutines 1.9.0 / MockWebServer 4.12.0 / JUnit 4.13.2），以最小桩替代 Room 注解与 Compose `@Immutable`，**真实编译并通过 `WebBookmarkModels.kt` + `OpenGraphFetcher.kt` + `OpenGraphFetcherTest.kt` 全部 21 个单测（`OK (21 tests)`）**。
     - **卡片组件编译**：使用 Kotlin 2.3.21 + Compose 编译器插件，对 `WebBookmarkModels.kt` + `WebBookmarkCard.kt` + 主仓只读的 `ShufangTheme.kt` 配合真实 `compose runtime/ui/foundation/material3 1.11.4`（material3 1.4.0）、`mochi-compose 0.6.6`、`coil-compose 2.7.0` 的 classes.jar 进行编译，**零 error**（仅 Room `@PrimaryKey` 在 Kotlin 2.3 下的常规注解目标 warning，与主仓既有实体写法一致）。
     - 仍需合入主仓后以 `./gradlew :app:compileReleaseKotlin`、`lintRelease`、`testReleaseUnitTest` 为最终验收（含 Room KSP 生成与真机渲染）。
2. **M0-2 包迁移**：见 §1；全部文件同一个 package，迁移时整目录替换即可。
3. **M2-1 页面归属**：本文档给出卡片墙与 ViewModel 接线骨架；`WebBookmarksViewModel` / 导航入口 / 主页分区卡片由 M1-2 / M2-1 对应 PR 负责接线（本模块不强行侵入主仓导航）。
4. **Coil 与 DNS rebinding**：`og:image` / favicon 已在本模块先校验并丢弃内网地址；Coil 自己的图片请求仍走系统 DNS。若后续要求更严格，可按 §6.1 末尾给 Coil 的 `OkHttpClient` 挂同一个 `SsrfGuard` DNS。
5. **重定向 `Location`**：允许 http→https 与 https→http（均重新过 SSRF 校验）；如需禁止降级，可在 `fetch` 重定向分支追加 `currentUrl.isHttps && !nextUrl.isHttps` 判断并返回 `INVALID_REDIRECT`。
6. **`og:image` 优先级**：`og:image` → `og:image:url` → `og:image:secure_url` → `twitter:image` → `twitter:image:src` → `twitter:image:url` → `link[rel=image_src]`；favicon 优先级 apple-touch-icon（≥120 优先）→ SVG / `sizes=any` → apple-touch-icon → icon → 默认同源 `/favicon.ico`。
7. **分享失败不丢原文**：`SharedIntentUrlReader` 找不到 URL 时返回 null；如果产品希望保留「纯文字也收藏」，可在 ViewModel 用 `WebBookmarkShareUiState.Failed` 的提示引导，或另存为笔记（本模块范围外）。

---

## 10. Security hardening and alignment update（按 android-intent-security skill 模板）

- **Security alignment area**：不可信 Intent 输入校验（ACTION_SEND 纯文本）、SSRF 防护、重定向逐跳校验、媒体 URL 二次清洗。
- **Improvement Description**：分享入站仅按 `ACTION_SEND` + `text/*` 读取纯文本并抽取 `http(s)` URL，不转发 Intent、不读取嵌套 Intent、不消费 URI 授权；抓取出站统一经 `SsrfGuard`（静态规则 + DNS 全地址校验 + 连接期 DNS 二次校验 + 逐跳重定向校验），并以 128 KB 上限与 5s/8s 超时约束资源消耗。
- **Priority Level**：High（SSRF / 内网探测面）；Medium（Intent 恶意 extra 健壮性）。
- **Alignment Action**：新增 `SharedIntentUrlReader`、`SsrfGuard`、`OpenGraphFetcher`、`WebBookmarkCard`、`OpenGraphFetcherTest`；主仓接线见 §4–§6。
- **Files modified**：仅本目录新增 5 个文件（`WebBookmarkModels.kt`、`OpenGraphFetcher.kt`、`WebBookmarkCard.kt`、`OpenGraphFetcherTest.kt`、`INTEGRATION.md`）；主仓 `/workspace/shufang-reader/` 无改动。
- **Testing and verification**：合入后执行 §8.1 单测与 lint；单测覆盖 OG / Twitter / `<title>` / 首段兜底、`<base href>`、相对协议链接、18 个 SSRF 拦截 URL、DNS 混合地址与解析失败、重定向跳数 / 循环 / 链路本地跳拦截、128 KB 截断、GBK 字符集、超长截断与 emoji 代理对、必应 URL 编码、分享文本提取 URL。
