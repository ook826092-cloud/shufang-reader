# 随身书房（shufang-reader）

> **把整间书房，装进口袋。** —— Android 原生、本地优先、零账号、零广告的个人阅读器。

[![CI · 静态检查门禁](https://github.com/ook826092-cloud/shufang-reader/actions/workflows/ci.yml/badge.svg)](https://github.com/ook826092-cloud/shufang-reader/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-blue)](https://developer.android.com)

> **仓库当前状态（2026-12-20）**：已完成 **去上游品牌化清理 + 可执行开发计划 + M0 第一批推进**。`applicationId` 已切换为 `app.shufang.reader`，App 名称、字符串资源、隐私/条款/许可页、反馈与更新链接全部改为「随身书房」体系；上游官网静态 `docs/` 资源、多语种 `README.*.md`、上游赞助/QQ/官网/下载镜像链接已移除；**MinerU 源码/入口/文案/依赖注释已整批清理（零残留）**，已接入 `io.github.feice11:mochi-compose:0.6.6`（`mochi-icons` / `mochi-ios` 同版）与 `shufang/design` 设计地基（`ShufangTheme.kt` / `ShufangFonts.kt`），已接通环境变量 release 签名并升级 `ci.yml` / `release.yml` 为真实静态检查门禁（`:app:compileReleaseKotlin` + `:app:lintRelease` + JVM 单元测试） + 只编 release 的发布流水线；图标/启动页换装、重玻璃/原生 Markdown 等其余减负与内部包路径改名按 [`docs/DEVELOPMENT_PLAN.md`](docs/DEVELOPMENT_PLAN.md) 在 M0–M3 继续推进，并逐项登记到 [`SHUFANG_MODIFICATIONS.md`](SHUFANG_MODIFICATIONS.md)。

---

## 1. 项目定位

「随身书房」面向以 Android 手机为随身主力机的阅读者，是一台**本地优先、零账号、零广告**的个人书房：

- 阅读 **EPUB / PDF / Markdown / DOCX / TXT**，并顺带支持 **MOBI / AZW3 / FB2 / CBZ**（无 DRM）。
- 把用户自己的 **`.zip` 网页应用包（含离线迷你 PWA）** 与单个 **`.html`** 文件当作「网页迷你应用」装进书架，离线、隔离、安全地运行。
- 视觉对齐 Apple Books 式克制极简：**纯净白 `#FFFFFF` / 极浅冷灰 `#F2F2F7` / OLED 纯黑 `#000000`**，玻璃只用于悬浮控件层；**零米黄、零暖黄、零陶土红、零脏阴影**。
- 所有书籍、进度、笔记、迷你应用数据保存在本机；Room 是唯一数据源，无分析 / 广告 / 崩溃上报 SDK。

## 2. 合规声明（Apache-2.0 二改）

- 本仓库是 **基于公开仓库 `huangder/Lumi_Books`（Apache License 2.0，Copyright 2026 Huangder）的合规二改**，不是官方版，也不代表上游作者背书。
- 上游精确基线：commit [`b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`](https://github.com/huangder/Lumi_Books/commit/b9f734a9fd0b0497320144f2b961c2a0efa3fe5d)（2026-12-17），拉取日期 2026-12-20；详见 [`UPSTREAM.md`](UPSTREAM.md)。
- 上游根目录 `LICENSE`、`NOTICE`、`NOTICE.txt` **原样保留，未作删改**。上游 `NOTICE` 说明公开仓只含 base edition；本项目**不获取、不引用、不复原任何官方版闭源私有模块**。
- 修改内容与四象限改动计划逐项登记在 [`SHUFANG_MODIFICATIONS.md`](SHUFANG_MODIFICATIONS.md)；新增第三方的许可将在 M0 建立 `NOTICE-SHUFANG.md` 并随包附带全文。
- **品牌独立**：App 名称「随身书房」，`applicationId = app.shufang.reader`（M0 落实到代码）；不使用 Lumi 名称、图标、宣传素材冒充官方版。`applicationId = app.shufang.reader` 已落实；内部 Kotlin 包路径与 `namespace` 暂保留 `com.huangder.lumibooks`（避免无 Gradle 环境下改名造成断裂），计划在 M0-2 一次性原子重构，详见 [`docs/DEVELOPMENT_PLAN.md`](docs/DEVELOPMENT_PLAN.md) §5。
- 上游官网静态 `docs/` 资源已清理（仅保留本项目文档）；上游 `devdocs/` 技术文档保留作 M0 重构参考。

## 3. 核心特性与拍板口径

> 以下为已定稿的产品口径；完整规格、Token、页面细节与验收标准以 [`docs/随身书房_Android_完整开发文档_v1.0.md`](docs/随身书房_Android_完整开发文档_v1.0.md) 为准。

### 3.1 技术底座

| 层 | 选型 |
|---|---|
| 语言 / 构建 | Kotlin + Jetpack Compose，JDK 17；上游基线 AGP 8.13.2、Kotlin 2.3.10、`minSdk 26`、`compileSdk/targetSdk 37` |
| UI 主力 | `io.github.feice11:mochi-compose:0.6.6`（`mochi-icons` / `mochi-ios` 同版锁定，Apache-2.0） |
| 原生底座 | Jetpack Compose + Material 3 Expressive（M3E），经 Mochi 桥接同源主题 |
| 辅助 / 后备 | `compose-miuix-ui/miuix`（默认不引入；仅个别场景按需借用，`miuix-blur` 仅 API 33+） |
| 内容渲染核 | Android System WebView + `WebViewAssetLoader`（`androidx.webkit`），零 C/C++ 包袱 |
| 数据 / DI | Room、Hilt、DataStore、Android KeyStore、WorkManager（复用上游） |
| 正式基线 | `app.shufang.reader`（M0 落实） |

### 3.2 三大独家新增

1. **`.zip` / `.html` 离线网页迷你应用与离线迷你 PWA 沙盒容器**
   - 导入 `.zip` 包或单个 `.html`，统一进入书架（「应用」分段），可全屏沉浸或浏览器模式运行。
   - `WebViewAssetLoader` 独立虚拟 HTTPS 源 `https://app-{appId}.local/`；**绝不使用 `file://`**；默认离线、默认关闭 JSBridge；防 Zip Slip 与解压炸弹；数据存于 `files/miniapps/{appId}/`。
2. **纯上下滚动加强版 Markdown 引擎**
   - `marked` + 脚注 + 自写 LaTeX 分隔符预处理 → **KaTeX** 本地离线公式；**Pele**（obsidianmd/pele 1.13.0）Mermaid → 内联 SVG；**highlight.js** 双主题代码高亮；**DOMPurify** 清洗；Obsidian Callout；**流式分块渲染**（18 万字长文不卡死）。
   - 强制纯上下连续滚动，禁止横向分页；外链统一在 `MochiBrowserSheet` 中打开。
3. **原生 Compose 全屏 SVG / 图片灯箱 + 文字型 PDF 书级重排**
   - 灯箱：1–8× 无损捏合、惯性拖拽、双击、多图横向切换、保存 PNG / 分享原图、预测性返回收起。
   - PDF：文字型智能结构化「书级重排」（标题 / 正文 / 列表 / 去页眉页脚 / 跨页合行 + 插图与矢量图按顺序插回，可与 EPUB 共用排版层），并可一键切换「原版画布」；扫描 / 图片型直接高清原版页移动适配；**不接 MinerU 或任何云端扫描 PDF 解析**。

### 3.3 视觉规范（拍板口径）

- **色彩**：默认晨白纯白 `#FFFFFF` / 冷灰 `#F2F2F7`，OLED 纯黑 `#000000` 必做；彻底禁止 `#F4ECDC` 米黄、暖黄、`#9A3B2E` 陶土红、灰闷纸壳色块与脏阴影。
- **书架默认**：**2 列大书封** + **无字模式**（真实封面不挂书名，只留极小进度微字）+ **虚拟精装书皮层**（左侧书脊折痕、微高光、2%–3% 微纸质感叠加、0.5dp 描边、贴地双影）；可切 3 列 / 列表。
- **导航**：**悬浮玻璃胶囊 TabBar**（主页 / 书架 / 搜索口径；v1.0 文档细化为 `在读 / 书架 / 统计 / 设置` 四个 Tab + 右上角搜索玻璃圆钮，落地以 `docs/随身书房_Android_完整开发文档_v1.0.md` §3.2 为准）。
- **两层结构**：内容层 / 控件层分离；阴影与玻璃只出现在悬浮控件白名单；WebView 绝不放入 `mochiBackdropSource`。
- **字体双轨**：Compose UI 全无衬线；正文默认宋体（Noto Serif SC），可切黑体（Noto Sans SC）；中文行高 1.65–1.75、页边距 24–28dp。
- **阅读页**：沉浸态无常驻按钮；呼出态按 iOS 27.2 四角分工（`×` 左上、书签右上、返回左下、`…` 右下 + 底部细进度条）；全量预测性返回。
- **代码纪律**：UI 极简、工程稳健；自研 / 改造代码预算约 20,000–40,000 行（不含上游与第三方），单 `:app` 模块起步（沿用上游 `:benchmark`）；能调库绝不重写。

### 3.4 支持格式（实现目标）

| 格式 | 引擎 | 说明 |
|---|---|---|
| EPUB 2/3、MOBI/AZW3、FB2、CBZ | `foliate-js`（锁 commit） | EPUB 默认「书版原排版」，可切「阅读器重排」；仿真卷曲复用上游 paper-curl |
| PDF（文字型 / 扫描型） | `PDF.js 3.11.174` + 上游 PDFBox 基础 | 文字型书级重排 + 原版画布；扫描型原版高清适配 |
| Markdown | `marked` + `KaTeX` + `Pele` + `highlight.js` + `DOMPurify` | 纯上下滚动 + 流式分块；允许 SAF 原位编辑写回 |
| DOCX | `mammoth.js` | 语义 HTML + 白名单净化 |
| TXT | 自研编码探测 + 章节规则 | 分块注入 |
| `.html` / `.zip` 网页迷你应用 | System WebView + `WebViewAssetLoader` | 离线安全沙盒，详见第七章 |

> 明确不做：DRM（Adobe ADEPT / Kindle DRM / Readium LCP）、`CBR / DOC / RTF / MHTML`、OCR、云端 PDF 解析、AI 翻译服务。

## 4. 开发文档索引

完整索引见 [`docs/README.md`](docs/README.md)：

| 文档 | 内容 |
|---|---|
| [`docs/随身书房_Android_完整开发文档_v1.0.md`](docs/随身书房_Android_完整开发文档_v1.0.md) | **主文档（v1.0 定稿·开工版）**：定位、调研结论、红线、页面规格、Design Token、技术栈、WebView 协作、迷你应用沙盒、图表规范、性能指标、M0–M3 里程碑与验收清单 |
| [`docs/随身书房_Android_开发文档_资料索引.md`](docs/随身书房_Android_开发文档_资料索引.md) | 开工资料索引：上游底座、mochi 文档、引擎与许可证对照、已移除清单 |
| [`docs/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md`](docs/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md) | 145 张截图 / 45 个 App 的视觉调研、七大界面原语、三套 Token、Compose + WebView 落地蓝图 |
| [`docs/Android_Markdown_渲染方案对比调研_2026.md`](docs/Android_Markdown_渲染方案对比调研_2026.md) | Markdown 渲染路线对比、混合双轨选型、许可证合规（AGPL 隔离）与证据索引 |

上游多语种 README 与官网静态资源已清理；上游开发资料（`devdocs/design-spec.md`、`devdocs/reader-fluidity-validation.md`、`devdocs/original-layout-spreads.md`、`devdocs/STARTUP-DIAGNOSTIC.md`、`devdocs/technical-spec.md` 等）原样保留，M0 必读。

## 5. 接手 / 编译指南

### 5.1 环境要求

- JDK 17+（上游构建脚本使用 Java 17 目标）
- Android SDK：`compileSdk / targetSdk 37`（M0 换装时可依 mochi-compose 0.6.6 要求调整为 `compileSdk 36` 并保持 targetSdk 37）、`minSdk 26`
- Android Studio / Gradle Wrapper（仓库自带 `gradlew`）；NDK / CMake 仅上游 `third_party/libmobi` 等原生组件需要
- 无需任何上游私有模块；`app/src/premium/` 被 `.gitignore` 排除，公开 checkout 可独立构建

### 5.2 上手步骤

1. `git clone https://github.com/ook826092-cloud/shufang-reader.git && cd shufang-reader`
2. 先读 [`docs/随身书房_Android_完整开发文档_v1.0.md`](docs/随身书房_Android_完整开发文档_v1.0.md) 的 §0 一页速览、§5 技术栈与模块架构、§10 里程碑与开工第一步（M0 Check-list）。
3. 确认合规基线：`bash .github/scripts/check-baseline.sh`（与 CI 同一脚本）。
4. 本地开发按上游方式使用 Gradle（`gradlew` 已具备可执行权限），例如 `./gradlew :app:assembleRelease`；CI 门禁已接入 `./gradlew :app:compileReleaseKotlin :app:lintRelease :app:testDebugUnitTest`（release 编译 + Lint 静态检查；3,500+ JVM 单元测试沿用上游配置在 debug 单元测试变体运行，不产出 APK）。
5. 任何对上游文件的改动必须：文件头加 `Modified by 随身书房 (日期): 摘要` 注释，并在 [`SHUFANG_MODIFICATIONS.md`](SHUFANG_MODIFICATIONS.md) 登记。

### 5.3 仓库结构

```text
shufang-reader/
├── LICENSE / NOTICE / NOTICE.txt     # 上游 Apache-2.0 许可与声明（原样保留）
├── UPSTREAM.md                       # 上游仓库 / commit SHA / 日期 / 拉取方式
├── SHUFANG_MODIFICATIONS.md          # 二改计划、品牌变更、改动记录
├── README.md                         # 本文件
├── docs/                             # 本项目定稿开发文档 + docs/README.md 索引
│   └── DEVELOPMENT_PLAN.md         # 可执行开发计划（M0–M3）
├── devdocs/                          # 上游开发文档（M0 必读）
├── app/ benchmark/ gradle/ third_party/ tools/   # 上游基线源码（M0 起开始二改）
└── .github/
    ├── scripts/check-baseline.sh     # 合规基线与密钥泄露扫描脚本
    └── workflows/
        ├── ci.yml                    # 静态检查门禁（轻量、每次 push/PR）
        └── release.yml               # 仅手动 / v* tag；通过门禁后只编 release APK
```

## 6. CI/CD 门禁与 GitHub Actions 额度纪律

> 以下两条是项目死线要求，写入工作流结构与文档，任何后续改动不得放宽。

### 6.1 静态检查门禁（必须 `needs:` 通过）

- `.github/workflows/ci.yml` 的 `static-checks` job 是唯一门禁入口，在每次 `push`（`main`）与 `pull_request` 自动运行（同时作为 `workflow_call` 可复用工作流，供 `release.yml` 调用）：
  - **当前**：校验 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`、`README.md`、`docs/`（含 `DEVELOPMENT_PLAN.md`）存在且非空，校验上游许可标识与 XML 语法（`AndroidManifest.xml`、`res/xml/*.xml`、各 `strings.xml`），扫描品牌残留与常见密钥泄露模式。
  - **已接入（2026-12-20）**：在同一个 `static-checks` 门禁内配置 JDK 21（Robolectric SDK 36 沙箱要求，字节码目标仍为 17）+ Gradle 缓存，运行 `./gradlew :app:compileReleaseKotlin :app:lintRelease :app:testDebugUnitTest`（release 编译 + Lint 静态检查；JVM 单元测试按上游配置跑 debug 单元测试变体，不产出任何 APK），必须全绿。
- **任何 APK 编译 job 必须通过 `needs:` 强依赖静态检查 / 单元测试 job（全部通过才能触发编译）。** `release.yml` 中 `build-release` job 已写死 `needs: static-checks`，且 `static-checks` 通过 `uses: ./.github/workflows/ci.yml` 复用同一门禁，禁止绕过或缩窄分支保护。

### 6.2 只编译 `release` APK（严禁编无用的 debug APK）

- **GitHub Actions 中严禁运行 `assembleDebug` 等产出 debug APK 的任务**，以节省 Actions 额度；`ci.yml` 中 `testDebugUnitTest` 为纯 JVM 单元测试（不产出任何 APK），按上游 Compose/Robolectric 用例配置运行于 debug 单元测试变体。
- 发布构建只在 **手动 `workflow_dispatch`** 或 **推送 `v*` tag** 时触发（`.github/workflows/release.yml`），不随 `push` 到 `main` 自动运行。
- 编译命令只允许 `./gradlew :app:assembleRelease`；`release.yml` 已启用实际构建与签名校验步骤，产物整理为 `shufang-reader-release.apk`（通用包）+ ABI 拆分包 + `SHA256SUMS.txt` 上传，验签后自动发布为 GitHub Release 并挂载签名 APK；Release 正文读取 [`CHANGELOG.md`](CHANGELOG.md) 中与发布 tag 对应的版本章节（每次发版前必须先写好中文更新日志）。
- 两段式架构固定为：`ci.yml` = 静态检查门禁；`release.yml` = `static-checks`（`needs` 前置）→ `build-release`（只编 release）。

### 6.3 发布签名 Secrets（仅存于 GitHub Encrypted Secrets，绝不入库）

`release.yml` 通过以下 4 个 Encrypted Secrets 引用签名（名称固定）：

| Secret 名称 | 用途 |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | release keystore（`lumen-release.jks`）的 Base64（`base64 -w0`） |
| `SIGNING_STORE_PASSWORD` | keystore store password |
| `SIGNING_KEY_ALIAS` | 签名 key alias |
| `SIGNING_KEY_PASSWORD` | 签名 key password |

- **严禁**把 `.jks` / `.keystore` / `.p12`、`签名说明.txt`、`keystore.properties`、任何口令或 Base64 内容提交进仓库；`.gitignore` 已显式忽略这些文件。
- 当前状态（2026-12-20）：**4/4 已全部配置**——`SIGNING_KEYSTORE_BASE64`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD` 均已写入仓库 Encrypted Secrets；`app/build.gradle.kts` 从环境变量 `SIGNING_KEYSTORE_PATH` / `SIGNING_STORE_PASSWORD` / `SIGNING_KEY_ALIAS` / `SIGNING_KEY_PASSWORD` 读取签名配置（本地缺失时自动跳过签名，不影响同步与构建）。
- 本地构建如使用 `keystore.properties`，必须保持其未跟踪状态；CI 中由 `release.yml` 从 Secrets 还原到临时路径（`$RUNNER_TEMP`）并只在构建步骤使用。

## 7. 贡献与许可

- **许可**：本仓库沿用上游 **Apache License 2.0**（见 [`LICENSE`](LICENSE)）；第三方组件归属见 [`NOTICE`](NOTICE) 与 [`NOTICE.txt`](NOTICE.txt)。
- **贡献**：
  1. 改动前先读 [`docs/`](docs/README.md) 规格与 [`SHUFANG_MODIFICATIONS.md`](SHUFANG_MODIFICATIONS.md) 四象限清单，避免引入计划外模块或重写上游成熟代码。
  2. 修改上游文件必须在文件头注明 `Modified by 随身书房 (日期): 摘要`，并在 `SHUFANG_MODIFICATIONS.md` 登记。
  3. 新增依赖须与 Apache-2.0 兼容（MIT / BSD / Apache / MPL 双许可等），并登记到 `NOTICE-SHUFANG.md` 与 `app/src/main/assets/licenses/`。**禁止复制任何 AGPL-3.0 项目（如 `rikkahub`）的源码、样式或资源**，只可借鉴思路。
  4. 不得引入官方版闭源模块、MinerU / 云端扫描 PDF、任何分析 / 广告 / 崩溃上报 SDK。
  5. 提交前请确保：静态检查门禁通过；不提交 `build/`、`.gradle/`、临时缓存、截图包或任何密钥文件。
- **合规底线**：保留上游 `LICENSE` / `NOTICE` / `NOTICE.txt` 原文；不冒充 Lumi 官方版；所有对外发布物附来源署名与修改声明。
