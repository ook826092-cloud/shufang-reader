# 随身书房（Shufang Reader）可执行开发计划

> 版本：v1.0（2026-12-20）· 状态：开工版
> 配套主文档：[`随身书房_Android_完整开发文档_v1.0.md`](随身书房_Android_完整开发文档_v1.0.md)
> 上游基线：`huangder/Lumi_Books@b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`（Apache-2.0，合规二改；见根目录 `UPSTREAM.md`）
> 适用范围：Android 原生版（`app.shufang.reader`），单 `:app` 模块起步 + 沿用 `:benchmark` 与 `third_party/`。

---

## 0. 一页速览（开工先看这一页）

| 项 | 拍板口径 |
|---|---|
| 产品定位 | Android 原生、本地优先、零账号、零广告的个人阅读器；Apple Books 级极简高级感 + 工程稳健高性能 |
| 自研 / 改造预算 | 约 1.8–3.2 万行（不含上游与第三方）；能调库绝不重写 |
| 应用 ID / 品牌 | `app.shufang.reader` / 中文名「随身书房」/ 英文代号 `Shufang Reader` / 仓库 `github.com/ook826092-cloud/shufang-reader` |
| UI 主力 | `io.github.feice11:mochi-compose:0.6.6`（`mochi-icons` / `mochi-ios` 同版锁定）+ Jetpack Compose M3E 底座；`miuix` 仅辅助后备 |
| 色彩铁律 | 纯白 `#FFFFFF` / 冷灰白 `#F2F2F7` / OLED `#000000`；**严禁米黄、暖黄、灰纸壳、陶土红** |
| 视觉死线 | 阅读器浮层**禁止实时折射采样玻璃**，防透字（见 §2.7）；iOS 27.2 极简四角分工 |
| 推荐中文字体 | 阅读正文默认**霞鹜文楷 Regular（LXGW WenKai，SIL OFL 1.1，按需下载、不随 APK 打包）**，回退系统宋 / 黑；UI 默认系统无衬线 + 苹果味中文排版精调（标题 600 SemiBold、按钮 500 Medium、紧致字距、利落行高）；支持导入自定义 `.ttf/.otf`（见 §2.8） |
| 核心格式 | EPUB / PDF / Markdown / DOCX / TXT（+ MOBI/AZW3/FB2/CBZ 无 DRM）；`.zip` / `.html` 网页迷你应用 |
| 砍掉 | MinerU / 任何云端扫描 PDF 解析、上游闭源/付费模块、实时重玻璃、原生 Markdown 管线（Markwon 等） |
| CI 死线 | `ci.yml` 静态检查门禁全绿才允许编 APK；**只编 `release`，严禁 debug APK** |
| CI/CD 实测状态（2026-12-20） | 4/4 签名 Secrets 已配齐；`ci.yml` static-checks = `check-baseline.sh` + JDK 21（Robolectric SDK 36 沙箱要求，字节码目标 17）+ `./gradlew :app:compileReleaseKotlin :app:lintRelease :app:testDebugUnitTest`（release 编译 + Lint 静态检查，`app/lint-baseline.xml` 冻结上游既有 567 条 Lint Error，新增 Error 仍阻断；JVM 单元测试按上游配置运行 debug 单元测试变体，不产出 APK；static-checks 与 unit-tests 并行）；`release.yml` = `needs: static-checks` 强门禁 + 环境变量签名 + 只执行 `:app:assembleRelease` + `apksigner verify` + 上传 `shufang-reader-release.apk` + 自动发布 GitHub Release（附件挂载签名 APK，正文读取 `CHANGELOG.md` 对应版本章节） |

---

## 1. 产品定位与北极星

「随身书房」是一台装进口袋的私人书房：

- **本地优先、零账号、零广告、零追踪**：所有书籍、进度、笔记、迷你应用数据留在本机；Room 是唯一数据源；不接分析 / 广告 / 崩溃上报 SDK。
- **Apple Books 级极简高级感**：克制留白、层级清楚、动效轻而准；不做花哨皮肤与冗余按钮。
- **工程稳健高性能**：冷启动、翻页、长 Markdown 流式渲染与列表滚动逐帧流畅；沿用并扩展 `:benchmark` 与 Baseline Profile。
- **可接手性**：任何新贡献者按 `README.md` → 本文档 → 主文档即可在 30 分钟内定位目录、跑通门禁、开第一个 PR。

**北极星指标（M3 验收）**：中端机冷启动 ≤ 1.5s、书架滚动掉帧率 < 1%、10 万字 Markdown 首屏 < 1.2s、EPUB 翻页 p95 < 32ms、release APK 体积显著小于上游基线（目标 ≤ 18 MB，仅 `arm64-v8a` 单包）。

---

## 2. 已锁死的 UI 与体验铁律

> 以下为 2026-12-20 用户最新拍板口径；与旧文档冲突处以本节为准。

### 2.1 UI 框架与主题

- **UI 主力**：`mochi-compose:0.6.6`（`MochiTheme` / `MochiIosTheme(pureBlackDark = true)` / `MochiBrowserSheet`），经 Mochi 桥接同源主题到 Jetpack Compose M3E。
- **辅助 / 后备**：`compose-miuix-ui/miuix` 默认不引入；仅个别场景按需借用（`miuix-blur` 仅 API 33+）。
- **色彩**：默认晨白纯白 `#FFFFFF` + 极浅冷灰白 `#F2F2F7`；OLED 纯黑 `#000000` 必做；**彻底禁止米黄 / 暖黄 / 灰纸壳 / 陶土红 / 脏阴影**。
- **两层结构**：内容层 / 控件层分离；阴影与玻璃只出现在悬浮控件白名单；WebView 绝不放入 `mochiBackdropSource`。
- **字体双轨**：Compose UI 全无衬线 + 苹果味中文排版精调（标题 600 SemiBold、按钮 500 Medium、紧致字距、利落行高）；阅读正文默认**霞鹜文楷 Regular**（按需下载），可切系统宋 / 黑或导入自定义 `.ttf/.otf`（见 §2.8）。

### 2.2 底部悬浮胶囊 TabBar

- 窄居中、微透玻璃（非折射采样）、**3 键极简**：**主页 / 书架 / 搜索**。
- 选中项为凸起小药丸 + 轻高亮；不常驻大底栏，不堆叠多余入口。
- 全量接入 **预测性返回手势**（`enableOnBackInvokedCallback` + `PredictiveBackHandler`）。

### 2.3 书架（默认视图）

- **默认一排 2 本大书封 + 无字模式**：真实封面不挂书名，只留**极小进度微字** + 右下 `…` 更多按钮。
- **虚拟精装书皮层**：
  - 左侧 1px 淡暗书脊折痕 + 1px 微高光；
  - 2%–3% 微纸质感柔光叠加（只作用于封面，不污染白底）；
  - 0.5dp 内描边，防白封面融底；
  - 双层贴地接触影（环境影 + 接触影）。
- **备选视图**：3 列封面网格、大呼吸感列表（封面 + 书名 + 进度 + 最近阅读），在书架右上切换。

### 2.4 主页

- Apple Books 风格「**继续阅读**」：吸书封主色的横向主卡（主色提取自封面，经 Palette 校验对比度）。
- 「**之前读过**」纯白小卡列表。
- **半圆弧阅读目标仪表**（今日 / 本周时长与进度）。
- **纯黑胶囊主按钮**（主操作：继续阅读 / 导入）。
- 设独立「**网页收藏 / 稍后读**」分区卡片墙入口（见 §2.6）。

### 2.5 阅读器

- **沉浸态**：无任何常驻按钮，正文满屏。
- **呼出态 = iOS 27.2 极简四角分工（绝不照搬上游 8–9 个控件遮满屏幕）**：
  - 左上：`×` 关闭
  - 右上：独立书签按钮
  - 左下：大号「返回上一位置」
  - 右下：Liquid Glass `…` 菜单（目录 / 字体 Aa / 主题 / 书签 / 标注 / 设置）
  - 底部：仅一条细进度条（可隐藏）
- **EPUB**：默认「**书版原排版**」+ 仿真卷曲翻页（复用上游 paper-curl）；可切「阅读器重排」。
- **Markdown**：强制**纯上下连续滚动**（禁止横向分页）+ **4 个克制空间锚点**：
  1. 右侧 2px 章节刻度轨；
  2. 顶部微章提示（当前章节名，滚动时淡入淡出）；
  3. 章节留白收束线；
  4. 切回 / 跳转后淡闪定位。
  引擎栈：`marked` + 脚注 + LaTeX 预处理 → **KaTeX** 离线公式；**Pele** Mermaid（点击打开原生全屏无损灯箱）；**highlight.js** 双主题；**DOMPurify** 清洗；Obsidian Callout；**分块流式渲染**。
- **PDF**：文字型做书级结构化重排（标题 / 正文 / 列表 / 去页眉页脚 / 跨页合行 / 插图按顺序插回，可与 EPUB 共用排版层），可一键切「原版画布」；扫描 / 图片型直接高清原版页移动适配。**彻底砍掉 MinerU 与任何云端扫描 PDF 解析。**
- **外链**：统一在 `MochiBrowserSheet` 内打开，不跳出应用。

### 2.6 新纳入特色功能

1. **OG 网页收藏卡片**
   - 系统分享（`ACTION_SEND` 文本链接）→ 后台抓取目标页 `<head>` 的 `og:title` / `og:description` / `og:image` / `favicon`（回落 `<title>` 与首段摘要）。
   - Coil 缓存图片；Room 存元数据（标题、摘要、URL、图、站点名、阅读状态、添加时间）。
   - 独立「**网页收藏 / 稍后读**」分区卡片墙；点开走内置 **`MochiBrowserSheet`**。
2. **必应轻搜**
   - 搜索框输入关键词直接弹出内置 `MochiBrowserSheet`，打开 `https://cn.bing.com/search?q=...`；本地书库搜索结果在同页上方展示。
3. **`.zip` / `.html` 离线网页迷你应用与离线迷你 PWA 沙盒容器**
   - 导入 `.zip` 包或单个 `.html`，进入书架「应用」分段；全屏沉浸或浏览器模式。
   - `WebViewAssetLoader` 独立虚拟 HTTPS 源 `https://app-{appId}.local/`；**绝不使用 `file://`**；默认离线、默认关闭 JSBridge；防 Zip Slip 与解压炸弹；数据存 `files/miniapps/{appId}/`。
4. **SAF 授权目录免复制直读 + 轻量 Web Markdown 编辑器**
   - `ACTION_OPEN_DOCUMENT_TREE` 持久授权，原位读取、原位写回（仅 Markdown）；编辑前自动快照。
5. **全格式系统分享 / 用其他应用打开**
   - 补齐 `ACTION_VIEW` / `ACTION_SEND` / `ACTION_SEND_MULTIPLE`（EPUB / PDF / MD / TXT / DOCX / MOBI / AZW3 / CBZ / `.zip` / `.html`）。
6. **预测性返回手势全量接入**（所有页面与浮层）。

### 2.7 阅读器浮层防透字死线（源自上游真机翻车实测）

> 上游 `Lumi_Books` 真机截图暴露的致命硬伤：`third_party:backdrop` 液态玻璃直接在 WebView 正文上方做实时采样折射，胶囊里的按钮、进度条、图标与底下的黑色汉字**严重糊成一团无法辨认**；同时呼出态控件过密（顶 3 + 右 3 + 底 2 长条 + 底 3 胶囊）。

**死线规则（任何 PR 不得放宽）：**

1. **彻底废弃上游 `third_party:backdrop` 与实时折射采样玻璃**：在 WebView 文字高频对比区必然灾难性透字，且吃 GPU。M0 从依赖与源码中删除/断链。
2. **`mochi-compose:0.6.6` 浮层覆盖在 WebView 正文之上时，严禁过度透明折射**：
   - 浅色主题：高可读磨砂底（**white 88%–92%**）+ `0.5dp` 细描边 + 轻投影；
   - OLED / 深色主题：同口径深色高可读磨砂底（黑 84%–90%）+ `0.5dp` 浅描边，确保底下汉字绝不与图标 / 进度条打架；
   - 浮层内文字与图标对比度 ≥ 4.5:1（WCAG AA）；禁止以「透明玻璃」为名把正文透到按钮上。
3. **严格执行 iOS 27.2 极简四角分工**（§2.5）：呼出态最多 4 个功能控件 + 1 条细进度条，不照搬上游顶 + 右 + 底共 8–9 个控件遮满屏幕。
4. **验收**：真机浅色 / 深色 / OLED 三态截图（正文为高对比黑字时呼出浮层），任何按钮文字缺笔、图标与汉字重叠即判不通过；`:benchmark` 监测 WebView 上方浮层帧耗时。

### 2.8 Aa 排版面板与字体规格

- **Aa Sheet 必含**：字号滑杆、行距（中文 1.65–1.75）、段距、页边距（24–28dp）、字体选择、对齐、主题（晨白 / 冷灰 / OLED 纯黑 / 跟随系统）、亮度与深色遮罩。
- **默认字体**：阅读正文默认 **霞鹜文楷 Regular（LXGW WenKai）**；按需下载到应用私有字体目录并校验 SHA-256 后离线可用（首次使用前与下载失败时回退系统宋体 Noto Serif SC / 系统黑体 Noto Sans SC）；UI 全无衬线 + 苹果味中文排版精调（标题 600 SemiBold、按钮 500 Medium、紧致字距、利落行高）。
- **默认阅读字体：霞鹜文楷（LXGW WenKai / 屏幕阅读版 LXGW WenKai Screen）**
  - 开源 **SIL Open Font License 1.1**，用户已拍板接入作为阅读正文默认字体；在 `NOTICE-SHUFANG.md` 与 `assets/licenses/` 合规保留字体版权声明与 OFL 全文。M0 已在 `app/src/main/java/com/huangder/lumibooks/shufang/design/ShufangFonts.kt` 记录规格与下载点：`LXGWWenKai-Regular.ttf` v1.530 为 25,928,940 字节（≈24.7 MiB，SHA-256 `2d73eea94ad808999d90c0000c239a84a33b09d4bc6ab6c5b8bbf1eda8a7fc8b`），**不随基础 APK 打包**（`bundledInApk = false`）。
  - 为控制 release APK 体积：**默认只内置系统宋 / 黑 + 字体列表展示「霞鹜文楷（推荐）」一键按需下载**（下载后缓存到应用私有字体目录并做 SHA-256 校验；离线可用、可删除重下），**不把完整 TTF/OTF 直接打进基础 APK**。
  - 同时支持用户**导入自定义 `.ttf` / `.otf`**（SAF 选择，复制到应用私有目录，按家族名登记到 Aa 面板）。
  - WebView 正文与 Compose 预览共用同一字体解析器（`@font-face` / 本地缓存路径映射），保证所见即所得。

---

## 3. 分阶段里程碑与 PR 拆解

> 每个 PR 单一职责、可独立回滚；合入前必须过 `ci.yml` 静态检查门禁。`✅` = 一期必做。
>
> **M0 首批已落地（2026-12-20）**：① MinerU 整批清理（`mineru/**`、`MineruPdfConversionWorker.kt`、`MineruSettingsScreen.kt`、`MineruEpubBuilderTest.kt` 删除；ReaderViewModel / RasterReaderScreen / SettingsViewModel / PdfConversionManager / DataStore / PortableSnapshotManager / 8 语言字符串 / 隐私条款页 / 备份规则 / baseline profile 引用清零）；② 接入 `io.github.feice11:mochi-compose:0.6.6` + `mochi-icons` + `mochi-ios`，新建 `app/src/main/java/com/huangder/lumibooks/shufang/design/ShufangTheme.kt` 与 `ShufangFonts.kt`；③ `app/build.gradle.kts` 环境变量 release 签名；④ `ci.yml` / `release.yml` 升级并在 GitHub Actions 实测（首轮实测发现上游 Compose/Robolectric 单测依赖 debug 的 `ui-test-manifest` 与 `BuildConfig.DEBUG` 追踪、SDK 36 沙箱需 Java 21，故静态检查 = `compileReleaseKotlin` + `lintRelease`，JVM 单元测试跑 `testDebugUnitTest`，仍不产出任何 APK）。M0 其余项（backdrop / haze / LiquidGlass / 原生 Markdown 管线、`premiumEdition` 门控、`NOTICE-SHUFANG.md`、M0-2 包路径原子重命名、图标启动页换装）见下文与 `SHUFANG_MODIFICATIONS.md`。
>
> **M0 大瘦身与大版本门槛（2026-12-20，`chore/m2-deep-slim-and-minsdk33`）**：整根移除 Lumi Space 隐藏手帐墙（`ui/space/**` 全部源码、Room 表与 DAO、备份快照/WebDAV 同步字段、8 语言 `space_*` 字符串、贴纸资产与 Space 专属测试），删除上游吉祥物旧图（`lumi_chan_background.png`、`lumi_chan_secondary_background.png`、`excerpt_reading.png`，合计约 4.4 MB）与无用运营残留，**`minSdk` 26 → 34（Android 14+）** 并清理全部 Android 8–13 兼容死代码（仅保留 API 35/36+ 判断）；`app/build.gradle.kts` 与 `release.yml` 改为只编译单一 **`arm64-v8a`** release APK（移除 `armeabi-v7a` / `x86` / `x86_64` 拆分与通用包）。

### M0 · 基线清理与工程骨架（第 1 周，约 4–6 个 PR）

**前置条件**：当前仓库（已导入上游基线 `b9f734a` + 合规文档 + CI 骨架）。

| PR | 工作项 | 涉及目录 | 验收标准 |
|---|---|---|---|
| M0-1 ✅ | 品牌与上游残留清理收尾：补齐 M0 删除项（MinerU 源码/Worker/Token/入口文案、`third_party:backdrop`、`haze`、原生 Markdown 依赖 `commonmark/markwon/prism4j/jlatexmath`、老格式 DOC/RTF/MHTML；`premiumEdition` 门控） | `app/build.gradle.kts`、`settings.gradle.kts`、`app/src/main/java/**`、`app/src/main/res/**`、`third_party/` | 全仓 grep 零残留（合规保留文件除外）；`./gradlew lint test` 全绿 |
| M0-2 ✅ | 内部包路径 `com.huangder.lumibooks` → `app.shufang.reader` 原子重命名（Kotlin/Java 包、Manifest 相对类名、Hilt、Room schema、proguard、baseline-prof、JNI 符号 `Java_com_huangder_lumibooks_*`、assets 内引用） | 全 `app/src/**`、`app/src/main/cpp/**`、`app/proguard-rules.pro` | 一次提交完成、无半吊子引用；`./gradlew lint test` 全绿；沿用 Room 迁移兼容旧库（可选） |
| M0-3 ✅ | 建立 `NOTICE-SHUFANG.md` 与 `assets/licenses/`（mochi、foliate-js、PDF.js、marked、KaTeX、Pele、highlight.js、DOMPurify、mammoth、JSZip、LXGW WenKai OFL） | 根目录、`app/src/main/assets/licenses/` | 许可证全文随包；`check-baseline.sh` 校验通过 |
| M0-4 ✅ | 接入 `./gradlew lint test` 到 `ci.yml` 的 `static-checks` job；`release.yml` 读取 4 个 Secrets 配置签名（从环境变量，不落盘到仓库） | `.github/workflows/ci.yml`、`release.yml`、`app/build.gradle.kts` | `static-checks` 全绿；release 构建仅在门禁后运行 |
| M0-5 ✅ | 图标 / 启动页 / 主题换装骨架：新建 `shufang/design`（MochiTheme 桥接、三套 Token：纯白 / 冷灰 / OLED 纯黑）、替换 `ui/theme/**` 旧皮肤入口；移除 `ic_launcher_lumi*` 旧品牌图标资源 | `ui/theme/**`、`res/mipmap*/**`、`res/drawable/*lumi*`、Manifest | 启动无品牌残留；浅 / 深 / OLED 三态截图通过 |

### M1 · 阅读核心与 Mochi 换装（第 2–4 周，约 8–12 个 PR）

**前置条件**：M0 完成，`./gradlew lint test` 门禁生效。

| PR | 工作项 | 涉及目录 | 验收标准 |
|---|---|---|---|
| M1-1 ✅ | 悬浮玻璃胶囊 TabBar（3 键：主页 / 书架 / 搜索）+ 导航图重构 + 预测性返回全量接入 | `shufang/navigation/**`、`ui/navigation/**` | 3 键可切；预测性返回动效顺滑；不常驻首页入口冗余 |
| M1-2 ✅ | 主页重做：继续阅读吸色横卡 + 之前读过纯白小卡 + 半圆弧目标仪表 + 纯黑胶囊主按钮 | `shufang/feature/home/**` | Apple Books 式层级；封面主色对比度校验；无暖色残留 |
| M1-3 ✅ | 书架重做：默认 2 列大书封 + 无字模式 + 虚拟精装书皮层（书脊折痕 / 微高光 / 纸感柔光 / 0.5dp 内描边 / 双层贴地影）+ 3 列与列表备选 | `shufang/feature/bookshelf/**` | 白封面不融底；滚动 60fps；无字模式只留极小进度微字 + `…` |
| M1-4 ✅ | 阅读器 Compose chrome：沉浸态 + 呼出态 iOS 27.2 四角分工（`×` / 书签 / 返回 / `…` + 细进度条）；防透字浮层（§2.7） | `shufang/reader/**`、`ui/reader/**` 外观层 | 三态截图无透字；控件数 ≤ 4 + 1 进度条；返回手势正确 |
| M1-5 ✅ | Aa 排版面板：字号 / 行距 / 段距 / 边距 / 主题 / 亮度 / 对齐；字体双轨 + 霞鹜文楷按需下载缓存 + 自定义 `.ttf/.otf` 导入 | `shufang/reader/settings/**`、`shufang/fonts/**` | 下载可离线、校验 SHA-256、可删除；WebView 与预览字体一致 |
| M1-6 ✅ | EPUB 阅读器换装：默认「书版原排版」+ 仿真卷曲翻页（复用 paper-curl）；阅读器重排可切；书签 / 标注 / 目录 / 搜索保持 | `ui/reader/Epub*`、`assets/reader/**` | 翻页 p95 < 32ms；页码 / 进度同步 |
| M1-7 ✅ | Markdown 纯上下滚动引擎：`marked` + KaTeX + Pele Mermaid（点击原生全屏灯箱）+ highlight.js + DOMPurify + 4 个空间锚点 + 分块流式渲染 | `assets/reader/markdown/**`、`shufang/markdown/**` | 18 万字文档不卡死；KaTeX / Mermaid 离线可用；无横向分页 |
| M1-8 ✅ | 原生 Compose 全屏 SVG / 图片灯箱（1–8× 捏合、双击、多图切换、保存 / 分享、预测性返回） | `shufang/reader/lightbox/**` | 无损缩放；返回手势收起 |
| M1-9 ✅ | 文字型 PDF 书级重排 + 原版画布切换 + 扫描型原版页适配；确认 MinerU 彻底下线 | `shufang/pdf/**`、`ui/reader/Raster*` | 章节结构 / 去页眉页脚 / 跨页合行正确；无任何云端上传 |

### M2 · 特色功能（第 5–7 周，约 6–9 个 PR）

**前置条件**：M1 阅读核心稳定，浮层防透字与四角分工通过真机验收。

| PR | 工作项 | 涉及目录 | 验收标准 |
|---|---|---|---|
| M2-1 ✅ | OG 网页收藏：`ACTION_SEND` 分享链接抓取 `og:title/description/image/favicon` → Coil 缓存 + Room 元数据 → 「网页收藏 / 稍后读」卡片墙 → `MochiBrowserSheet` 打开 | `shufang/webfavorites/**`、`data/local/**` | 离线可看已缓存摘要 / 图；卡片墙不混入书架书封 |
| M2-2 ✅ | 必应轻搜：搜索页关键词直接弹出 `MochiBrowserSheet` 打开 `cn.bing.com/search?q=...` | `shufang/feature/search/**`、`shufang/web/**` | 本地结果与轻搜分层清晰；外链不跳出 |
| M2-3 ✅ | `.zip` / `.html` 离线网页迷你应用 + 离线迷你 PWA 沙盒容器（虚拟 HTTPS 源、Zip Slip / 解压炸弹防护、默认离线、禁 `file://`） | `shufang/miniapp/**`、`shufang/web/**` | 恶意 zip 测试用例被拒；离线运行；数据隔离于 `files/miniapps/{appId}/` |
| M2-4 ✅ | SAF 授权目录免复制直读 + Markdown 原位写回 + 轻量 Web Markdown 编辑器 | `shufang/saf/**`、`shufang/editor/**` | 外部修改检测 / 快照；写回失败有提示；不重复复制文件 |
| M2-5 ✅ | 全格式系统分享 / 用其他应用打开（`ACTION_VIEW` / `ACTION_SEND` / `ACTION_SEND_MULTIPLE`）补齐 | `AndroidManifest.xml`、`shufang/import/**` | 各格式从文件管理器 / 分享菜单可直达 |
| M2-6 ✅ | 统计 / 设置 / 欢迎页 / 关于页 Mochi 化；关于页显著署名「基于 Lumi_Books（Copyright 2026 Huangder，Apache License 2.0）的合规二改」 | `shufang/feature/statistics/**`、`settings/**`、`welcome/**` | 无旧皮肤残留；关于页合规署名清晰 |

### M3 · 性能调优、Baseline Profile 与正式发布（第 8–9 周，约 4–5 个 PR）

**前置条件**：M2 功能冻结，无 P0/P1 缺陷。

| PR | 工作项 | 涉及目录 | 验收标准 |
|---|---|---|---|
| M3-1 ✅ | 性能包：启动、书架滚动、WebView 首屏、翻页、长文分块渲染剖析与修复 | `app/src/main/**`、`:benchmark` | 达标 §1 北极星指标；无新增 ANR |
| M3-2 ✅ | Baseline Profile 重新生成并接入 `release` 构建 | `app/src/release/generated/baselineProfiles/**`、`benchmark/**` | 冷启动与关键路径可测改善 |
| M3-3 ✅ | 体积与资源治理：单一 `arm64-v8a` ABI、未用资源 / 语言裁剪、字体按需下载验证 | `app/build.gradle.kts`、`res/**` | release APK 目标 ≤ 18 MB（单一 `arm64-v8a` 包） |
| M3-4 ✅ | 发布准备：版本号、变更日志、`v1.0.0` tag 触发 `release.yml`、签名 Secrets 四位齐全 | `.github/workflows/release.yml`、`docs/**`、`README.md` | Actions `static-checks` → `build-release` 全绿，产出已签名 release APK |
| M3-5 ✅ | 接手交接：更新 `README.md`、`SHUFANG_MODIFICATIONS.md`、`docs/README.md` 与本文档 | 根目录文档、`docs/README.md` | 新人 30 分钟可跑通门禁与构建 |

---

## 4. CI/CD 与工程可维护性死线

1. **静态检查门禁**：`.github/workflows/ci.yml` 的 `static-checks` job 为唯一门禁入口（`push main` / `pull_request` / `workflow_call` / `workflow_dispatch`）。先执行 `.github/scripts/check-baseline.sh`（合规文件、来源记录、CI 结构、签名文件、密钥泄露模式、**品牌残留扫描与 XML 语法校验**），再配置 JDK 21 + Gradle 缓存并运行 `./gradlew :app:compileReleaseKotlin :app:lintRelease :app:testDebugUnitTest --continue`（release 编译 + Lint 静态检查；3,500+ JVM 单元测试沿用上游配置跑 debug 单元测试变体，不产出任何 APK）。
2. **只编 `release` APK**：`release.yml` 仅 `workflow_dispatch`（可选 `tag` 输入，留空自动取 `versionName` 加 `v`）或 `v*` tag 触发；`build-release` 以 `needs: static-checks` 强依赖门禁（并 `uses: ./.github/workflows/ci.yml`）；只执行 `./gradlew :app:assembleRelease`；**严禁 `assembleDebug` 等 debug APK 构建任务**（`ci.yml` 的 `testDebugUnitTest` 仅 JVM 单元测试，不产出 APK）；产物只来自 `app/build/[oss|official]/outputs/apk/release/*.apk`（自定义 buildDirectory，脚本自动定位），且只允许单一 `arm64-v8a` APK，整理为 `shufang-reader-release.apk` + `SHA256SUMS.txt`，验签后自动发布 GitHub Release 并挂载附件，正文读取 `CHANGELOG.md` 最新对应版本章节（发版前必须先更新 `CHANGELOG.md`）。
3. **签名 Secrets 管理**：仅存 GitHub Encrypted Secrets——`SIGNING_KEYSTORE_BASE64`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`（**2026-12-20 已 4/4 配齐**）；`app/build.gradle.kts` 从环境变量 `SIGNING_KEYSTORE_PATH` / `SIGNING_STORE_PASSWORD` / `SIGNING_KEY_ALIAS` / `SIGNING_KEY_PASSWORD` 读取签名配置（本地缺失时跳过签名）；keystore 只在 runner 临时目录 `$RUNNER_TEMP` 还原，步骤末尾 `if: always()` 删除，绝不写入仓库文件或日志；`.gitignore` 禁止 `*.jks` / `*.keystore` / `*.p12` / `签名说明.txt` / `keystore.properties`。
4. **锁版本纪律**：Gradle 依赖与版本目录统一锁定；前端资源（foliate-js、PDF.js、marked、KaTeX、Pele、highlight.js、DOMPurify、mammoth、JSZip）锁精确版本并抄录到 `assets/reader/versions.json` 与 `NOTICE-SHUFANG.md`；禁止使用 `+` 动态版本与 `SNAPSHOT`。
5. **改动登记**：凡改上游文件，文件头加 `Modified by 随身书房 (YYYY-MM-DD): 摘要`，并在 `SHUFANG_MODIFICATIONS.md` 追加记录；Apache-2.0 的 `LICENSE` / `NOTICE` / `NOTICE.txt` 永不删改。
6. **接手清单**：读 `README.md` §5 → 本文档 §0/§2 → 主文档 §0/§5/§10 → 跑 `bash .github/scripts/check-baseline.sh` → 认领 M0/M1 未勾选 PR → 提 PR 过门禁。
7. **禁止事项**：不得引入官方版闭源模块 / MinerU / 云端扫描 PDF / 分析广告崩溃 SDK；不得复制 AGPL-3.0 项目（如 `rikkahub`）源码、样式或资源（只可借鉴思路）；不得放宽 `needs:` 与只编 release 规则。

---

## 4.5 基于真实源码盘点的复用 / 改造 / 新增清单

> 2026-12-20 对 `app/src/main/java/com/huangder/lumibooks/` 逐目录实测盘点（禁止不看源码就拍脑袋造轮子）：先复用上游已验证的底座，再换 UI 壳，最后才新增。

### A. 上游已实现，直接复用 / 仅换壳（不重写）

| 领域 | 现有源码位置（实测） | 处理方式 |
|---|---|---|
| 字体管理与自定义字体导入 | `util/FontDownloadManager.kt`、`util/ReaderFontFileFormat.kt`、`domain/model/CustomFontPreset.kt`、`ui/reader/ThemeSettingsSheet.kt`（`importedFontName`）、`ui/reader/ReaderViewModel.kt`（`importFont`）、`ui/reader/HighlightRulesSheet.kt` | **直接复用下载/校验/导入管路**，只把「霞鹜文楷」加入预设推荐源（按需下载），Aa 面板换 Mochi 外壳 |
| 书架 / 书脊视图 | `ui/bookshelf/BookshelfScreen.kt`、`ui/bookshelf/spine/{BookSpine,SpineBookshelf,SpineLayout,SpineDrop}.kt`、`ui/bookshelf/CoverFlow*.kt`、`domain/model/BookshelfLayout.kt` | 保留书脊与文件夹底座；仅把默认视图改为 2 列大书封 + 无字模式 + 虚拟精装书皮层 |
| 阅读器 / EPUB 引擎 | `ui/reader/EpubWebViewReader.kt`、`ui/reader/engine/{CurlPageAnim,PaperCurlGeometry,PaperCurlRenderer,PaperCurlShaderRenderer}.kt`、`util/epub/**`、`EpubSpread*`、`EpubPreloadScheduler.kt` | 直接复用书版原排版与 paper-curl 仿真卷曲；只重做 Compose chrome 与浮层 |
| 导入管线 | `ui/home/BookImportPipeline.kt`、`ImportBooksSheet.kt`、`MainActivity.kt`（`ACTION_VIEW`/`ACTION_SEND`）、`util/BookFileAccess.kt`、`util/zip/**` | 直接复用；M2 仅补 `.zip`/`.html` 迷你应用分支与全格式分享入口 |
| SAF 授权目录 | `util/AuthorizedStorageManager.kt`、`util/AuthorizedFolderSnapshot*.kt`、`ui/home/AuthorizedFolder*.kt`、`ui/settings/AuthorizedFolders*.kt`（已用 `ACTION_OPEN_DOCUMENT_TREE` + 持久授权） | **免复制直读已存在**，直接复用；M2 补 Markdown 原位写回与轻量 Web 编辑器接入 |
| 备份与同步 | `data/backup/{BackupArchiveManager,PortableSnapshotManager,ScheduledBackupWorker,...}.kt`、`data/sync/Webdav*.kt`、`data/remote/Webdav*.kt` | 直接复用；云端/WebDAV 仅保留用户自配服务器 |
| TTS 听书 | `tts/**`（`TtsController`、`ExternalTts*`、`FloatingSubtitle*`）、`service/TtsForegroundService.kt` | 直接复用；外观随 Mochi 换装 |
| 标注 / 笔记 / 摘录 / 统计 | `highlight/**`、`ui/bookshelf/BookNotes*`、`ui/excerpt/**`、`reading/**`、`ui/statistics/**` | 业务逻辑复用；统计与摘录 UI 换 Mochi 外壳 |
| 词典 / 生词本 / 替换净化 | `dictionary/**`、`vocabulary/**`、`replacement/**` | 保留可用；下载源待 M0 评估镜像 |
| 阅读设置模型 | `domain/model/Reader*Settings.kt`、`ReaderThemeSuite.kt`、`ReaderPageAnimationSettings.kt` | 复用数据模型，接入新 Aa 面板与主题 Token |
| 性能基准 | `benchmark/**`、`app/src/release/generated/baselineProfiles/**`、`util/performance/**` | 复用并扩充 M3 指标 |

### B. 上游半成品 / 需改造

| 领域 | 现有源码位置 | 改造点 |
|---|---|---|
| 主题与外观层 | `ui/theme/**`（旧皮肤、`LumiBackground*`、`LiquidGlass*` 实时采样玻璃） | 换为 `shufang/design` 的 MochiTheme 三套 Token；拆除实时折射玻璃与旧品牌背景图 |
| 导航 / 首页 / 设置 / 欢迎 / 启动页 | `ui/navigation/**`、`ui/home/HomeScreen.kt`、`ui/settings/**`、`ui/welcome/**`、`ui/splash/**`、`ui/brand/**` | 换悬浮胶囊 TabBar（3 键）、Apple Books 式主页、Mochi 列表；M0-5 替换图标启动页 |
| 原生 Markdown 管线 | `util/markdown/**`、`res/raw/replacement_regex_ai_prompt.txt` 等 | 用 System WebView 引擎（marked + KaTeX + Pele + highlight.js + DOMPurify + 分块流式）整体替换；空间锚点为新增 |
| 阅读器浮层控件 | `ui/reader/ReaderScreen.kt`、`ThemeSettingsSheet.kt`、`RasterReaderScreen.kt` | 按 iOS 27.2 四角分工重排；落实 §2.7 防透字；移除呼出态冗余控件 |
| PDF 管线 | `RasterReaderScreen.kt`、`pdfconversion/**`、`mineru/**` | 删除 MinerU / 云端路径，保留本地 PDFBox 基础并加文字型书级重排 |
| 外观定制 | `ui/settings/AppIconStyleScreen.kt`、`domain/model/AppIconStyle.kt` | 去除 Lumi 图标风格命名与素材，仅保留随身书房自有图标 |
| 更新检查 | `util/UpdateChecker.kt` + 上游 `docs/app-config.json` | 配置源已改本仓库；M0 补一份干净的随身书房 `docs/app-config.json` 或下线手动检查入口 |

### C. 上游没有，需新增

| 功能 | 新增目录（计划） |
|---|---|
| OG 网页收藏 / 稍后读卡片墙 | `shufang/webfavorites/**` + Room 新表 + Coil 缓存 + `MochiBrowserSheet` |
| 必应轻搜 | `shufang/feature/search/**`（搜索框直弹 `MochiBrowserSheet` 打开 `cn.bing.com/search?q=...`） |
| `.zip` / `.html` 离线网页迷你应用与离线迷你 PWA 沙盒 | `shufang/miniapp/**`、`shufang/web/**`（WebViewAssetLoader 虚拟 HTTPS 源、防 Zip Slip / 解压炸弹） |
| 原生全屏矢量 / 图片灯箱（Mermaid 点击全屏） | `shufang/reader/lightbox/**` |
| 文字型 PDF 书级重排 | `shufang/pdf/**` |
| Markdown 原位写回 + 轻量 Web 编辑器 | `shufang/editor/**`（挂在现有 SAF 直读之上） |
| 霞鹜文楷按需下载预设 | 挂在现有 `FontDownloadManager` 预设列表 + `assets/licenses/` OFL 声明 |

## 4.6 上游更新与功能冲突裁决准则（长期）

上游 `huangder/Lumi_Books` 未来若有新功能（如知识导入、字体下载、新排版能力）或与自研实现冲突，按以下顺序逐项对比打分，**不预设立场**：

1. **代码干净度**：是否引入额外依赖 / 原生 C++ / 全局状态 / 与 `shufang` 架构耦合；改动面是否可控、可测试、可回滚。
2. **性能 / 功耗**：冷启动、滚动、WebView 浮层帧耗时、内存与 GPU 占用、APK 体积（尤其禁止实时采样玻璃与无谓大字体直打包）。
3. **UI 克制与 Apple Books 对齐**：是否符合纯白 / 冷灰 / OLED 纯黑、四角分工、防透字、无字书架等已锁死铁律；多一个控件都要有理由。
4. **安全与协议合规**：是否上传用户文件（禁云端扫描 PDF）、权限最小化、防注入 / Zip Slip、许可证与 Apache-2.0 / OFL / AGPL 边界。

**裁决规则**：
- 上游写得更好 → **直接吸收 / 替换**我们对应的实现（cherry-pick 或移植，按 `UPSTREAM.md` §4 记录新旧 SHA 与取舍理由，并在 `SHUFANG_MODIFICATIONS.md` 登记）。
- 我们写得更好（更干净 / 更快 / 更克制 / 更合规）→ **保留我们的实现**，只吸收上游有价值的缺陷修复与安全补丁。
- 两者各有优劣 → 取「代码干净度 + 性能功耗 + UI 克制 + 安全合规」总分更高者；拿不准时写一页对比（数据 / 证据 / 回归风险）由主 Agent 与用户裁决，不静默推翻已锁死铁律。
- 每次评估结果（吸收 / 拒绝 / 部分移植 + 理由）都写入 `SHUFANG_MODIFICATIONS.md`，避免下次重复争论。

---

## 5. 待办与风险清单

| # | 事项 | 现状 / 风险 | 负责人 / 下一步 |
|---|---|---|---|
| 1 | ✅ 签名 Secrets（4/4） | 2026-12-20 已全部配置：`SIGNING_KEYSTORE_BASE64`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`；`app/build.gradle.kts` 已从环境变量接入 `signingConfigs.release`，`release.yml` 还原临时 keystore 并校验 `apksigner verify`。 | 运行 `release.yml`（手动触发或 `v*` tag）产出已签名 `shufang-reader-release.apk` |
| 2 | ✅ 内部 Kotlin/Java 包路径与 `namespace` | **已完成（2026-12-20 M0-2，PR #9）**：内部包路径、Gradle `namespace`、Manifest、JNI 符号、ProGuard、Baseline Profile 与 lint baseline 已一次性原子切换为 `app.shufang.reader`，旧源码包名零残留；仅 `LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` 保留 Apache-2.0 合法归属声明。 | 保持现状，新代码一律使用 `app.shufang.reader` |
| 3 | `Lumi_Books` 公开仓与闭源版边界 | 仅使用 Apache-2.0 公开基线；`app/src/premium/` 被 `.gitignore` 排除；不得获取 / 复原 / 引用官方版私有模块；上游 `NOTICE` 声明公开仓只含 base edition。 | 所有 PR 遵守；合规脚本持续校验 |
| 4 | 开发文档附录 E 待确认小项 | 主文档 [`随身书房_Android_完整开发文档_v1.0.md`](随身书房_Android_完整开发文档_v1.0.md) 附录 E 中仍有若干待用户确认的交互细节（如书摘卡片导出样式、TTS 默认引擎等）。 | 开发中按默认值推进，遇到阻塞项由主 Agent 与用户确认 |
| 5 | 更新检查与词典源仍指向可配置状态 | 本轮已把 `UpdateChecker` 指向本仓库 `docs/app-config.json`（该上游配置已删除，当前检查返回空 → 不弹更新）；内置词典 `assets/dictionaries/catalog.json` 的词库下载地址仍指向上游 GitHub Releases（功能数据，非品牌）。 | M0 评估自建更新配置与词典镜像，或在保留文件头注明来源 |
| 6 | 上游 `devdocs/` 技术参考文档 | 保留作 M0 重构参考（内含上游内部设计与旧品牌字样），不作为对外文档；品牌扫描已将其列入「合规 / 参考保留」白名单。 | M0 完成后评估归档或删除 |
| 7 | 实时玻璃回归风险 | 任何 PR 重新引入 `haze` / `backdrop` 折射采样或把 WebView 放入 `mochiBackdropSource` 都可能导致 §2.7 透字翻车。 | Code Review + 品牌/依赖门禁 + 三态截图验收 |
| 8 | 霞鹜文楷字体体积 | 完整字库体积大，直接打包会膨胀 APK。 | 按 §2.8 采用按需下载 + 自定义导入；M3 实测体积 |
