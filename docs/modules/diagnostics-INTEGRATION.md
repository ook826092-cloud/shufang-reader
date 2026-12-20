# 随身书房 · 双日志诊断中心（轨道 C）集成说明

> 目录：`/workspace/shufang-modules/diagnostics/`（独立模块；**未改动** `/workspace/shufang-reader/` 任何文件，避免与 M0 冲突）
> 包名占位：`com.huangder.lumibooks.shufang.feature.diagnostics`（与 M0-2 的 `shufang/feature/*` 迁移路径一致；如主仓最终包名不同，整包重命名即可）

---

## 1. 交付物清单

| 文件 | 作用 |
| --- | --- |
| `LogRetentionPolicy.kt` | 保留策略模型：总开关（默认关）、默认永久、按时间天数、按大小 MB、归一化与预设选项（7/14/30/90 天；50/100/200 MB） |
| `LogRetentionEngine.kt` | 纯 Kotlin 双通道持久化 + 保留引擎：零写入快速路径、NDJSON 分片（256 KB）、时间清理（含分片内裁剪）、大小 FIFO 清理、双开 OR、线程安全、I/O 错误只记 `lastError` 不崩业务 |
| `LogRedactor.kt` | 脱敏器（兼容上游 `DiagnosticRedactor`）：`hashIdentifier` 同算法；`sanitizeUrl`（保留域名路径、抹掉 query token）、`redactHeaders`（Authorization / Cookie / Set-Cookie / X-API-Key 等）、`sanitizeBody`、`sanitizeText`、`sanitizeStackTrace`（保留完整帧）、导出二次兜底 |
| `NetworkLogInterceptor.kt` | OkHttp 拦截器：method、脱敏 URL、状态码、耗时 ms、脱敏请求/响应头、可选响应体摘要（`peekBody` 不消费原流）、网络异常记录后原样抛出；`LargePayloadOmitter` 把 base64 图片/文件、二进制、长文本替换为占位符 |
| `CrashAndErrorLogger.kt` | 全局未捕获异常链式处理器（先落盘再转发原 handler，不吞崩溃）+ 协程 `CoroutineExceptionHandler` 工厂 + 业务 `recordError(tag, message, throwable)` + 面包屑 ring buffer（默认 64 条）+ 设备/App/Android 版本 |
| `LogExporter.kt` | JSON / TXT / Markdown 三格式导出生成器：结构化 meta（App 版本、设备、Android 版本、导出时间、保留策略、条数、跳过的损坏行）+ 两类日志全部再脱敏；`generate()` 返回文本、`exportToFile()` 流式写文件 |
| `LogCenterScreen.kt` | Jetpack Compose 极简 UI：顶部「日志」+ 返回/刷新/设置；「请求日志 / 应用报错」分段；概览卡片；请求行（方法标签 + 状态色点 + 状态码 + 耗时 + 域名路径）；报错行（来源标签 + 标签 + 消息 + 详情堆栈）；顶圆底方 MochiSheet「日志设置」；清空二次确认 |
| `LogCenter.kt` | 门面与接线：`ShufangLogCenter.getOrInit(context, appVersion)` 单例、`LogCenterController`（Compose 状态 + 动作）、`LogSettingsStore`（SharedPreferences 持久化）、安装全局异常处理器 |
| `LogRetentionAndExportTest.kt` | JUnit4 + Robolectric + MockWebServer 单测（21 个用例，覆盖下表全部验收点） |
| `INTEGRATION.md` | 本文件 |

---

## 2. 与上游 `util/diagnostics/` 的关系（只读参考，未改动）

上游现有：`DiagnosticRedactor` / `DiagnosticModels` / `DefaultDiagnosticLogger` / `DefaultDiagnosticSessionManager` / `StartupTrace`（`com.huangder.lumibooks.util.diagnostics`），服务于「问题反馈打包（会话 + 截图 + 诊断 zip）」。

本模块不重复造轮子也不抢职责：

1. **盐值共用**：`ShufangLogCenter` 优先读取上游的 `filesDir/diagnostics/redaction.salt`（存在即复用；不存在则用内存随机盐，不写盘，遵守「关闭零写入」）。因此 `hashIdentifier` 与上游同一算法 `sha256("$salt:$value").take(16)`，同一 `bookId` 在两个面板里哈希一致。
2. **规则兼容**：`LogRedactor.sanitizeText` 沿用上游规则（Bearer、`token|password|passwd|secret|api_key|cookie=…`、URL→`https://host/[REDACTED]`、路径→`[PATH]`、邮箱→`[EMAIL]`、IPv4→`[IP]`），仅在 URL 日志场景增加更精细的 `sanitizeUrl`（上游会把整条 URL 抹成 `https://host/[REDACTED]`，无法展示域名路径）。
3. **处理器链式兼容**：上游 `EBookReaderApp.installDiagnosticExceptionHandler()` 已经链式安装了原 handler；本模块 `CrashAndErrorLogger.install()` 只捕获「当前 default」并在记录后转发，因此两者共存：崩溃时先写新日志中心 → 再走上游 `recordCrashSynchronously` → 再走系统崩溃弹窗。**必须在 `installDiagnosticExceptionHandler()` 之后调用 `getOrInit`**。
4. **不替换上游**：反馈打包/会话/启动追踪保持原样；新日志中心负责两类运行日志的实时记录、保留策略、查看与三格式导出。若以后要并轨，可让 `DefaultDiagnosticLogger` 同步转发到 `LogRetentionEngine`（非本次范围）。

---

## 3. 数据布局与保留语义

```
filesDir/shufang/diagnostics/logs/
├── requests/00000001.ndjson   # 每行一条 RequestLogEntry JSON，首字段 "ts": epochMs
└── errors/00000001.ndjson     # 每行一条 ErrorLogEntry JSON，首字段 "ts": epochMs
```

* 分片上限 256 KB，追加写；分片内与跨分片均为时间 FIFO。
* **总开关关闭**：`append()` 在取锁前直接返回 `false`；不建目录、不写文件；报错记录器不采集设备信息、不记面包屑；拦截器直接 `chain.proceed`。`stored bytes` 不变。
* **开启且未设规则**：永久保留。
* **仅设天数**（如 14 天）：`ts < now - days` 的条目删除；时间分界落在分片中间时只裁剪旧行（临时文件 + `Files.move(REPLACE_EXISTING)` 原子替换）。
* **仅设大小**（如 200 MB）：总占用超过上限时，从全局最旧分片/最旧行开始 FIFO 删除，直到 `totalBytes <= maxSizeBytes`。
* **两项同时设**：每次 `append()` / `updatePolicy()` 后同时执行时间清理与大小清理（**OR 触发，哪个先达到按哪个删**）。
* 关闭总开关后改策略不会清理既有日志（不产生写入）；重新开启时立即按当前策略清理一遍。
* 清空（用户显式点击）在关闭状态下也可用。

---

## 4. 合入主仓 `shufang-reader` 接线清单

### 4.1 复制文件

```bash
# 源码（新建目录）
mkdir -p shufang-reader/app/src/main/java/com/huangder/lumibooks/shufang/feature/diagnostics
cp shufang-modules/diagnostics/{LogRetentionPolicy,LogRetentionEngine,LogRedactor,NetworkLogInterceptor,CrashAndErrorLogger,LogExporter,LogCenter,LogCenterScreen}.kt \
   shufang-reader/app/src/main/java/com/huangder/lumibooks/shufang/feature/diagnostics/

# 单测（新建目录）
mkdir -p shufang-reader/app/src/test/java/com/huangder/lumibooks/shufang/feature/diagnostics
cp shufang-modules/diagnostics/LogRetentionAndExportTest.kt \
   shufang-reader/app/src/test/java/com/huangder/lumibooks/shufang/feature/diagnostics/
```

依赖均已存在，**无需改 Gradle**：
* 运行时：`okhttp 4.12.0`、`compose-bom 2026.06.01`（foundation/material3）、`kotlinx-coroutines`、`androidx.activity:activity-compose`、`androidx.core`（FileProvider）、`org.json`（Android 内置）。
* 测试：`junit 4.13.2`、`robolectric 4.16.1`、`mockwebserver 4.12.0`（`app/build.gradle.kts` 已有）。

### 4.2 Application 初始化（`EBookReaderApp.kt` → `onCreate()`）

在 `installDiagnosticExceptionHandler()` **之后**加入：

```kotlin
val logCenter = ShufangLogCenter.getOrInit(applicationContext, BuildConfig.VERSION_NAME)
```

它会自动：
* 读取/初始化 `SharedPreferences("shufang_log_center")`（默认总开关 **关**、省略大载荷 **开**）；
* 创建引擎、拦截器、报错记录器、导出器；
* 安装链式全局未捕获异常处理器（关着时只转发，不落盘）。

### 4.3 OkHttp 接线（按需接到业务客户端）

```kotlin
val client = OkHttpClient.Builder()
    .addInterceptor(ShufangLogCenter.getOrInit(context, BuildConfig.VERSION_NAME).networkInterceptor)
    .build()
```

主仓现有客户端创建点（逐个接入或抽公共 builder）：
* `data/remote/RemoteHttp.kt`（`baseClient`，OPDS/远端库）
* `data/sync/WebdavClient.kt`
* `translation/TranslationHttpClient.kt`
* `tts/ExternalTtsHttpClient.kt`
* `dictionary/DictionaryRepository.kt`
* `data/github/GitHubContributorsClient.kt`
* `ui/home/remote/RemoteLibrarySupport.kt`

> 拦截器在总开关关闭时只做一次 `volatile` 布尔判断，开销可忽略。

### 4.4 协程异常接线

给需要入日志的 `CoroutineScope` 加上：

```kotlin
val logCenter = ShufangLogCenter.getOrInit(context, BuildConfig.VERSION_NAME)
val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + logCenter.errorLogger.coroutineExceptionHandler("sync"))
```

业务代码主动上报：

```kotlin
logCenter.errorLogger.recordError("webdav", "上传失败", throwable)
logCenter.recordBreadcrumb("进入书籍详情: ${book.title}")   // 关键操作埋点（总开关关时自动忽略）
```

### 4.5 页面入口

新增 Activity（或现有路由）挂载 Compose 屏幕：

```kotlin
class LogCenterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val controller = ShufangLogCenter.getOrInit(applicationContext, BuildConfig.VERSION_NAME)
        setContent {
            com.huangder.lumibooks.shufang.design.ShufangTheme {
                LogCenterScreen(controller = controller, onBack = { finish() })
            }
        }
    }
}
```

并在 `AndroidManifest.xml` 注册 `<activity android:name=".shufang.feature.diagnostics.LogCenterActivity" android:exported="false" />`（或直接放进现有设置导航）。设置页入口可放在 `FeedbackActivity.kt` 里 `DiagnosticActivity` 入口旁边（第 173 行附近），文案「日志」。

### 4.6 导出与分享

* 导出文件写入 `cacheDir/shufang-logs/shufang-logs-yyyyMMdd-HHmmss.{json|txt|md}`。
* 主仓 `res/xml/file_paths.xml` 已有 `<cache-path name="cache" path="." />`，`FileProvider` authority 为 `${applicationId}.fileprovider`，`LogCenterScreen` 默认用 `"${packageName}.fileprovider"` 直接 `ACTION_SEND` 分享，无需改配置。
* 如需替换分享行为，可改用无状态重载 `LogCenterScreen(state = ..., onExport = { format -> ... })` 自行处理。

### 4.7 可选：与 mochi-compose / ShufangTheme 进一步统一

* 本 UI 只用 Compose Foundation + Material3 `Text`，自带 `LogCenterPalette`（晨白 `#FFFFFF` / 冷灰白 `#F2F2F7` / OLED `#000000`，色值与 `ShufangPalette` 一致），不依赖 `mochi-compose` 内部 API，保证在任何主题外壳下都能编译渲染。
* 「日志设置」面板是本文件自绘的 `MochiLogSettingsSheet`：顶圆 26dp、底角 0dp 贴底、居中抓手、背景 `#F2F2F7`/`#111113`，与设计文档 §3.7 的「顶圆底方 MochiSheet」一致；若 M0 后要求换成 `ui.feice.mochi.basic.MochiSheet`，只需把 `AnimatedVisibility { MochiLogSettingsSheet(...) }` 替换为 `MochiSheet(state = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large)), ...) { /* 复用内部 Column */ }`，内容卡片无需改动。
* 若外层已套 `ShufangTheme`，可把 `rememberLogCenterPalette()` 的 `isDark` 改成 `ShufangTheme.colors.isDark` 传入。

---

## 5. 单测与验收点对应（`LogRetentionAndExportTest.kt`）

| 验收点 | 测试方法 |
| --- | --- |
| 总开关关闭不记录（零磁盘写入、不建目录；关闭后不再写文件） | `masterSwitchOff_writesNothingToDisk_andRecordsNothing`、`networkInterceptor_whenOmitOff_keepsBase64_andWhenSwitchedOff_logsNothing`、`uncaughtHandler_whenSwitchOff_stillChainsWithoutRecording` |
| 开启后默认永久保留 | `enabledPolicy_defaultsToPermanentRetention` |
| 仅按时间删（跨分片分界裁剪） | `timeOnlyRetention_purgesEntriesOlderThanDays`、`timeRetention_trimsPartialSegment_keepingNewerLines` |
| 仅按大小 FIFO 删（最新保留、最旧先删、总量不超上限） | `sizeOnlyRetention_deletesOldestEntriesFifo` |
| 双开 OR：时间先到按时间删 / 大小先到按大小删 | `bothRules_timeReachedFirst_purgesByTime`、`bothRules_sizeReachedFirst_purgesBySizeEvenWithinTimeWindow` |
| 策略归一化、关闭时不清理既有日志 | `policyNormalization_treatsNonPositiveAsDisabled`、`disabledPolicy_doesNotPurgeExistingLogs_evenIfRulesConfigured` |
| base64 / 二进制 / 长文本省略占位（开与关） | `largePayloadOmitter_replacesBase64BinaryAndLongTextWithPlaceholders`、`networkInterceptor_redactsHeadersAndQuery_andOmitsLargeBase64Payload`、`networkInterceptor_whenOmitOff_keepsBase64_andWhenSwitchedOff_logsNothing` |
| 拦截器：状态码/耗时/URL 脱敏/敏感头脱敏/不消费原响应体/异常记录后原样抛出 | `networkInterceptor_redactsHeadersAndQuery_andOmitsLargeBase64Payload`、`networkInterceptor_recordsIoFailureAndRethrows` |
| 未捕获异常记录后链式转发原 handler（不吞崩溃）+ 完整堆栈 + 面包屑 + 设备/版本 | `uncaughtHandler_recordsThenChainsToPreviousHandler`、`uncaughtHandler_whenSwitchOff_stillChainsWithoutRecording` |
| 协程异常处理器、业务 `recordError`、面包屑环形缓冲 | `businessErrorAndCoroutineHandler_recordWithSourceAndBreadcrumbs`、`breadcrumbRingBuffer_keepsOnlyRecentCapacity` |
| 三格式导出（JSON 可解析含 meta、TXT/MD 结构）、敏感头/query/token/邮箱/IP 全部清洗、完整堆栈保留、导出写文件、损坏行计数 | `exportThreeFormats_redactsSensitiveHeadersQueryAndText`、`exportScopeAndLimit_areRespected`、`redactor_urlHeaderAndTextRules` |
| 并发写入线程安全、每行完整可解析 | `concurrentAppends_areThreadSafe` |

运行方式（合入主仓后）：

```bash
cd shufang-reader
./gradlew :app:testOssDebugUnitTest --tests "com.huangder.lumibooks.shufang.feature.diagnostics.LogRetentionAndExportTest"
# 或全量：./gradlew :app:testOssDebugUnitTest
```

---

## 6. 逐行自审结果

> 环境限制：本工作区无 JDK/Gradle/Android SDK/Kotlin 编译器（`/workspace/.tools/jre` 仅 JRE，无 `javac`/`kotlinc`，主仓 `gradlew` 无法离线构建），因此**未在本机实际编译运行**；以下为逐文件人工 + 脚本静态审查结论，以及合入后必须跑一次 `:app:testOssDebugUnitTest` 的提示。

| 文件 | 括号/引号/语法 | 线程安全 | 资源关闭 | 异常处理 | 其他检查 |
| --- | --- | --- | --- | --- | --- |
| `LogRetentionPolicy.kt` | 完整；数据类 + 计算属性 | 不可变 | 无 I/O | 无吞异常 | 默认 `enabled=false`；`normalized()` 处理 0/负数 |
| `LogRetentionEngine.kt` | 完整（已核对缩进/闭括号/`when` 分支） | `synchronized(lock)` 保护所有读写；`@Volatile currentPolicy/lastError`；关闭时无锁快速返回 | `FileOutputStream.use{}`、`File.useLines{}`、`Files.move` + `finally` 清理 `.tmp` | 仅捕获 `IOException/SecurityException` 并写入 `lastError`（不空吞、不向业务抛） | 无 Android 依赖，纯 JVM 可测；清理循环有 `guard` 防死循环；`segments` 仅锁内访问 |
| `LogRedactor.kt` | 完整 | 无状态（`Regex/Set` 不可变） | 无 I/O | 无吞异常 | 规则与上游对齐；`MessageDigest` 每次新建（线程安全）；`redactRequestEntry/redactErrorEntry` 导出兜底 |
| `NetworkLogInterceptor.kt` | 完整 | 拦截器无共享可变状态（`AtomicLong` 生成 id）；仅读 `engine.policy` | `peekBody(...).string()` 只读副本；不关闭/不消费原 body | 业务 `IOException` 记录后**原样抛出**；记录失败只打 stderr 不影响请求；`JSONException` 解析损坏行返回 null | `JSONObject(map)` 不带可空强转；总开关关闭零分配直通；`peekBody` 有 32 KB/128 KB 硬上限 |
| `CrashAndErrorLogger.kt` | 完整 | 面包屑 `synchronized`；`install/uninstall` 加锁；`engine` 自身线程安全 | `PrintWriter.use{}` + `StringWriter` | 处理器内记录失败打 stderr 后 `finally` 仍转发原 handler；协程处理器异常打 stderr 不击穿调度器 | `DeviceInfo.fromAndroid` 对非 Android 环境兜底；`install()` 幂等；`uninstall()` 恢复原 handler |
| `LogExporter.kt` | 完整；已修正所有 `Appendable.append(Int)` 为 `toString()` | 无共享可变状态（每次调用新建 `SimpleDateFormat`） | `FileOutputStream → OutputStreamWriter → BufferedWriter` 三层 `use{}` 全关；`exportToFile` 流式写 TXT/MD | 损坏 JSON 行计数到 `skippedCorruptLines`；设备信息 Provider 异常兜底并打 stderr | Markdown 围栏长度按正文最长反引号串自适应；表格/行内代码转义 `|` 与 `` ` ``；全字段再脱敏 |
| `LogCenter.kt` | 完整 | `ShufangLogCenter` 双重检查锁单例；控制器状态主线程更新 | 无手写流 | `IOException/SecurityException` 转 `state.message`；读盐失败打 stderr 回退默认盐 | `LogSettingsStore` `apply()` 异步落盘；`getOrInit` 幂等；`resetForTests` 仅 internal |
| `LogCenterScreen.kt` | 完整；全部 import 均为 Compose 1.7+/M3 稳定 API（无 `@OptIn(ExperimentalMaterial3Api)` 依赖） | UI 单线程；`remember/rememberSaveable` 状态 | 无 I/O | `shareLogFile` 分别捕获 `IllegalArgumentException`/`ActivityNotFoundException` 并 Toast | 未使用 `material-icons`（图标 Canvas 自绘）；`BackHandler` 处理返回键关闭设置/确认框；点击遮罩关闭；设置卡片/列表项有内容描述；OLED 纯黑配色；无米黄 |
| `LogRetentionAndExportTest.kt` | 完整；`@Config(sdk=[35], application=Application::class)` 与主仓现有 Robolectric 测试一致 | 并发用例验证 | MockWebServer `shutdown()`、OkHttp `Response.use{}` 全关 | `tearDown` 恢复全局 handler 并删临时目录 | 21 个用例，覆盖第 5 节全部验收点 |

自检脚本额外做了：全文件花括号/圆括号/方括号配平检查、`TODO/FIXME` 检查、`catch` 块非空检查（全部 catch 均有处理逻辑或注释 + `lastError`/stderr/返回）。

### 已知限制与后续可选项

1. **未实际编译运行**：合入主仓后请先跑第 5 节单测；若 Compose BOM 对个别 `clickable(onClickLabel=…)` 签名有变动，替换为 `clickable { … }` 即可（仅 3 处）。
2. 请求体（RequestBody）未记录，只记录响应体摘要（`RequestBody` 为 write-only，需另装缓冲拦截器；如需要可按同一 `LargePayloadOmitter` 扩展）。
3. JSON 报告全量在内存用 `JSONObject.toString(2)` 构建；上限 200 MB 的极端日志建议 UI 侧传 `exportAsync(format, limitPerChannel = 5000)` 或后续改流式 JSON 写入（TXT/MD 已是流式）。
4. 导出文件写在 `cacheDir/shufang-logs/`（受 FileProvider 覆盖）；系统清理缓存后自动消失，无需额外清除逻辑。
5. `hashIdentifier` 盐在首次使用且上游盐文件不存在时为进程内随机值（不写盘以遵守关闭零写入）；若需要跨进程稳定，可在打开总开关时把盐写入 `filesDir/diagnostics/redaction.salt` 与上游统一（当前优先读取上游盐文件已保证有此文件时一致）。
