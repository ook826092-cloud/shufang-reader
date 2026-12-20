# 随身书房 · Android 完整开发文档 v1.0

> **把整间书房，装进口袋。**
> 一份可以直接照着立项、建仓、排期、验收的 Android 原生工程开发文档。

| 项目 | 内容 |
|---|---|
| 文档名称 | 《随身书房 Android 完整开发文档》 |
| 版本 | **v1.0（定稿·开工版）** |
| 编制日期 | 2026-12-20（Asia/Shanghai） |
| 适用产品 | 随身书房 Android 原生版（包名建议 `app.shufang.reader`，M0 定死） |
| 目标平台 | Android 14+（API 34+）～ Android 16/17（API 36–37，`targetSdk 37`，Mochi 要求 `compileSdk 36`）；release 仅支持 `arm64-v8a`；手机竖屏优先，平板/横屏二期适配 |
| 主语言 | Kotlin 2.3.x + Jetpack Compose（AndroidX） |
| 文档状态 | 已吸收 2026-12-20 用户全部拍板决策与后续补充修订：Lumi_Books（Apache-2.0）合规二改总路线、网页迷你应用（.zip/.html + 离线迷你 PWA + 沉浸/浏览器双模式）、预测性返回手势、全屏媒体/SVG 灯箱、代码预算校准（20k–40k 行 + UI 极简·工程稳健）、EPUB 书版原排版（默认）与仿真卷曲、文字型 PDF 书级重排、Markdown 富文本全家桶与分块流式渲染、SAF 授权目录直读与 Markdown 原位写回、Web Markdown 编辑器、AGPL（rikkahub）隔离 |
| 配套现行产物 | 纯 Web 版 v0.3（`/workspace/随身书房_Web版/`）仅作交互与内容参考，**本期不改其代码** |
| 读者 | Android 主程、UI/动效工程师、前端（WebView 阅读核）工程师、测试与验收人 |

---

## 阅读指南

- **第一章到第四章**回答「做成什么样」：定位、调研结论、红线、页面规格、Design Token。
- **第五章到第七章**回答「怎么造」：模块、数据库、Compose × WebView 桥接、网页迷你应用安全沙盒。
- **第八章到第十章**回答「怎么验收、怎么排期、怎么不翻车」：图表与加载规范、性能功耗指标、里程碑与风险。
- 文中的 `✅` 表示一期 MVP 必须交付；`🔶` 表示一期可选/二期；`⛔` 表示明确不做或禁止。
- 所有对前期资料的引用均使用工作区相对路径，便于直接 `read_file` 对照。

### 目录

- [0. 一页速览（给赶时间的人）](#0-一页速览给赶时间的人)
- [1. 文档信息与产品定位](#1-文档信息与产品定位)
- [2. 调研精华速览与视觉红线](#2-调研精华速览与视觉红线)
- [3. 信息架构与核心页面规格](#3-信息架构与核心页面规格)
- [4. Design System 与精确 Design Token](#4-design-system-与精确-design-token)
- [5. 技术栈与模块架构](#5-技术栈与模块架构)
- [6. Compose × Android System WebView 深度协作设计](#6-compose--android-system-webview-深度协作设计)
- [7. 特色专章：网页迷你应用（.zip / .html）运行与安全沙盒设计](#7-特色专章网页迷你应用zip--html运行与安全沙盒设计)
- [8. 统计图表与加载反馈规范](#8-统计图表与加载反馈规范)
- [9. 性能、功耗与稳定性指标](#9-性能功耗与稳定性指标)
- [10. 开发里程碑、验收清单与风险对策](#10-开发里程碑验收清单与风险对策)
- [附录 A：依赖版本与 `libs.versions.toml` 模板](#附录-a依赖版本与-libsversionstoml-模板)
- [附录 B：JSBridge 消息契约完整 Schema](#附录-bjsbridge-消息契约完整-schema)
- [附录 C：工程目录与文件命名规范](#附录-c工程目录与文件命名规范)
- [附录 D：前期资料索引](#附录-d前期资料索引)
- [附录 E：待定事项（Open Questions）](#附录-e待定事项open-questions)

---

## 0. 一页速览（给赶时间的人）

**产品一句话**：一台 Mac/PC + 一台 Android 随身主力机用户的**本地优先、零账号、零广告**书房——读 EPUB / PDF / Markdown / DOCX / TXT（外加 MOBI / AZW3 / FB2 / CBZ），还能把 `.zip` 网页应用包（含离线迷你 PWA）与单个 `.html` 文件当作「网页迷你应用」装进书架，用 `mochi-compose` 官方内置浏览器 Sheet 跑起来；它既是**离线迷你 PWA 容器**，也是顺手的**本地 HTML 阅读器**。

**架构四层（严格写死优先级）**

| 优先级 | 角色 | 选型 | 关键理由 |
|---|---|---|---|
| 1 | **UI 主力** | `io.github.feice11:mochi-compose:0.6.6`（Apache-2.0，`mochi-icons` / `mochi-ios` 同版） | `MochiTheme` + `MochiIosTheme` 原生纯冷白 / OLED 纯黑（`pureBlackDark`）；G2 连续曲率、iOS 弹簧动效、预测性返回跟手转场；自带 Safari 级 `MochiBrowserSheet` / `MochiBrowserView`、`MochiBarChart` / `MochiLineChart` / `MochiSectorChart`、`MochiWavyProgressBar` / `MochiWavyProgressRing` / `MochiSkeleton`；0.6.6（2026-12-20）起 CI 做公开 API 稳定性检查，0.6.0 起零破坏性改动 |
| 2 | **原生底座 / 性能补充** | Jetpack Compose（AndroidX）+ Material 3 Expressive（M3E） | Android 渲染管线亲儿子；Baseline Profile、Macrobenchmark 一等公民；补足 Mochi 未覆盖的 M3E 组件（经 `MochiMaterialTheme` 桥接同源主题） |
| 3 | **辅助 / 后备** | `compose-miuix-ui/miuix` | **不重度绑定**；只在个别场景按需借用（如轻量渐进模糊或某个稳妥兜底组件）。注意 `miuix-blur` 硬性 `minSdk 33`、仅 API 33+ 可用；`miuix-glass` API 33 以下降级为不透明容器 |
| 4 | **内容与迷你应用渲染核** | Android System WebView + `WebViewAssetLoader`（`androidx.webkit`） | 白嫖系统 Chromium，零 C/C++ 包袱，APK 轻巧；安全沙盒用独立虚拟 HTTPS 源 `https://app-{appId}.local/` |

**最高工程原则（用户 2026-12-20 拍板并校准）：UI 极简，工程稳健；不臃肿，也绝不因刻意压行数而牺牲成熟度**

> 「反正咱们就是要把代码量减到最小，工程量减到最小……尽量使用第三方开源组件进行简单的修改制作……我要做的是精致的东西，而不是代码量堆砌的产物。」
> 「整体 UI 效果就做 Apple Books 那样子极简的，但是代码量极简，并不代表它一定就是个更成熟的产品。最主要的是做性能优化以及渲染引擎的优化。」

- **代码预算（校准版）**：自研核心代码以 **约 20,000–40,000 行**（精干、可维护的成熟成品规模，不含第三方依赖源码）为合理参考区间——**绝不**无意义堆到 10–20 万行或造轮子；也**绝不**硬卡 1 万行而省掉 **WebView 渲染引擎优化（预热池、按需回收、滚动节流、离线缓存、字库注入、大文件分片）、异常处理、安全沙盒、兼容性降级、性能基准（`:benchmark`）与自动化测试**。预算表见 §5.1。
- **UI 极简**：视觉与交互严格对齐 Apple Books 的克制；不堆功能卡片、不加装饰。
- **工程稳健**：代码花在看不见但决定成熟度的地方——性能、渲染、稳定性、安全、兼容、测试。
- **单模块起步**：只有 `:app` 一个业务模块，包内清晰分层；**禁止**提前拆十几个 Gradle 子模块；确实需要跑 Baseline Profile / Macrobenchmark 时加 `:benchmark`（这是预算内必须花的钱）。
- **能调库绝不重写**：`mochi-compose:0.6.6` 的导航 / Sheet / 浏览器 / 图表 / 加载 / 主题 / 列表，`foliate-js` / `PDF.js` / `marked` + `obsidianmd/pele` / `mammoth.js`，Room / Hilt / DataStore / Coil / WorkManager——全部直接调用或只做极薄适配；**禁止**造无用抽象层、**禁止**自研排版引擎。
- **`obsidianmd/pele` 明确保留**：用户在纯 Web 版里实测 Pele 的 Mermaid 流程图渲染「非常满意」；Android 版原样沿用同一版本 Pele 与同一套主题化 SVG 样式，不另找替代、不降低渲染质量。

**工程路线总定位（用户 2026-12-20 最终拍板）：基于 `huangder/Lumi_Books`（Apache License 2.0）进行合规二改，不再从零重写业务底座。**

- **直接复用**：上游 Room 数据库与 DAO（BookEntity/BookmarkEntity/NoteEntity/ReadingRecordEntity…）、Hilt DI、DataStore、Android KeyStore、SAF 文件选择器/书库导入/授权目录、`ACTION_VIEW`/`ACTION_SEND`、EPUB 双排版逻辑、高亮/划线/书签/笔记/摘录卡片、独立解析纸张卷曲翻页（paper-curl）、TTS 听书与后台控制、WebDAV/本地 ZIP 备份、`subsampling-scale-image-view`、Baseline Profile & `:benchmark`。
- **彻底替换 UI 层**：拆掉 Lumi 吃 GPU 的默认全屏实时液态玻璃（`third_party:backdrop` / Haze / miuix 子集）与旧皮肤；换装 `mochi-compose:0.6.6` 主力 + Jetpack Compose M3E 底座 + `miuix` 后备，像素严格对齐 145 张 iOS 截图档案。
- **精简删除**：MinerU/云端扫描 PDF、`CBR`/`DOC`/`RTF`/`MHTML` 等老格式、无必要的分析与冗余模块、重复/过重的全屏实时模糊。
- **全新叠加（三大独家）**：① `.zip`/`.html` 离线网页迷你应用与迷你 PWA 安全沙盒容器；② 加强版纯上下滚动 Markdown 引擎（`marked` + `KaTeX` + `Pele` + `highlight.js` + `DOMPurify` + Callout + 脚注）；③ 原生 Compose 全屏媒体/SVG 灯箱 + 文字型 PDF 书级重排（含插图提取）。
- **Apache 2.0 合规专条**：保留上游 `LICENSE` 与 `NOTICE`（含 `NOTICE.txt`），新增 `SHUFANG_MODIFICATIONS.md` 逐项标明改动范围与第三方归属；**不使用 Lumi 商标/图标冒充官方版**（`applicationId` 改为 `app.shufang.reader`，App 名「随身书房」）；**只基于公开 Apache-2.0 仓库**，不触碰、不假设、不重建任何官方版闭源私有模块（上游 `NOTICE` 明确写明 public checkout 仅含 base edition）。

**格式引擎**

| 格式 | 引擎 | 说明 |
|---|---|---|
| EPUB 2/3、MOBI、AZW3（无 DRM）、FB2、CBZ | **`foliate-js`**（锁 commit / 子模块） | **默认「书版原排版」**（完整保留出版方 CSS/字体/SVG/首字下沉/弹出脚注，仅安全覆盖主题与字号缩放），一键切换「阅读器重排」；原生 `epub:type="noteref"` 弹出脚注；配 CSP 禁书内脚本 |
| PDF | **`PDF.js`**（锁版本） | **文字型 → 智能结构化「书级重排」**（标题/正文/列表/去页眉页脚/跨页合行 + 抽取内嵌插图/矢量图按原顺序插回 + 语义章节 HTML → 与 EPUB 完全相同的阅读排版层），可一键切回「原版画布」；**扫描/图片型 → 直接以原版高清页面打开**（移动端适配：自适应宽、可选切白边、双指无损缩放/双击缩放、顺滑翻页、点击全屏灯箱预览）。**不接 MinerU 或任何云端扫描 PDF 解析** |
| Markdown | **`marked`**（GFM 全套 + 脚注）+ **`KaTeX`**（本地离线公式）+ **`obsidianmd/pele`**（Mermaid → SVG，用户实测非常满意，原样保留）+ **`highlight.js`**（代码高亮）+ **`DOMPurify`**（清洗） | **纯上下连续滚动，禁止横向分页**；**Pele 是 Mermaid 渲染器，不是电子书引擎**；Obsidian Callout 兼容 |
| DOCX | **`mammoth.js`** | DOCX → 语义 HTML，再做白名单净化 |
| TXT | 自研（`juniversalchardet`/ICU 编码探测 + 章节正则） | UTF-8 / UTF-16 / GB18030 自动识别；按章分块 64KB 注入 |

**九条不可谈判的红线**

1. **底色**：默认纯净白 `#FFFFFF` / 极浅冷灰 `#F2F2F7` + **OLED 纯黑 `#000000`**；**彻底禁止**米黄 `#F4ECDC`、暖黄、陶土红 `#9A3B2E`、灰闷纸壳色块、脏阴影、无脑乱加圆角。
2. **玻璃只给悬浮控件层**：滚动/沉浸阅读自动收起；低端与老系统自动降级为 `rgba(255,255,255,0.88)` + `0.5dp` 发丝线；**绝不**把 `WebView` 放进 `mochiBackdropSource`（Vulkan 崩溃），含 WebView 的页面用 `MochiNavHost(windowGlass = false)` 或 `MochiMaterialsScope(MochiMaterials())` 隔离。
3. **内容层 / 控件层两层结构**：书架与阅读正文是平面；阴影只在「悬浮白名单」（TabBar、悬浮按钮、菜单、Sheet、滑块拇指）。
4. **网页迷你应用沙盒**：绝不用 `file://`；`WebViewAssetLoader` 独立虚拟 HTTPS 源；禁 `allowFileAccess` / `allowContentAccess` / `allowFileAccessFromFileURLs` / `allowUniversalAccessFromFileURLs`；防 Zip Slip 与解压炸弹；JavascriptInterface 默认关闭。
5. **阅读页无任何常驻按钮**：呼出态严格按 Apple Books iOS 27.2 四角分工——`×` 左上、书签右上、返回左下、`…` 右下 + 底部细进度条。
6. **一号字体双轨**：Compose UI 全无衬线；WebView 正文默认宋体（Noto Serif SC），可切黑体（Noto Sans SC）；中文行高 `1.65–1.75`、页边距 `24–28dp`。
7. **预测性返回全量接入**：`android:enableOnBackInvokedCallback="true"`；返回优先级逐层定义（见 §3.11、§6.10）。
8. **本地优先**：Room 是唯一数据源；WebView 只是投影；`DataStore` 存设置；Android KeyStore 存密码/密钥；无分析/广告/崩溃上报 SDK。
9. **数据与内容分离**：导入的 `.zip`/`.html` 永远解压到私有目录 `files/miniapps/{appId}/`，与 `files/books/{bookId}/` 严格分仓。

**里程碑总览**：`M0 骨架`（W1–W2）→ `M1 阅读核心`（W3–W6）→ `M2 网页迷你应用`（W7–W9）→ `M3 统计/同步/打磨`（W10–W12）。每个里程碑的退出标准与勾选清单见第十章。

---

## 1. 文档信息与产品定位

### 1.1 为什么要做 Android 原生版

前期工作已经产出两样东西：

1. **纯 Web 版 v0.3**（`/workspace/随身书房_Web版/`，3.5MB，15 个文件，Zip 945KB）：EPUB 3（含弹出脚注）、PDF 双模式、Markdown（Pele 流程图）、DOCX、TXT、书内搜索、四套主题、localStorage/IndexedDB 持久化全部跑通；但它是浏览器页面壳，缺少原生手势、系统返回、文件选择器、后台任务、真正的系统级字体渲染与玻璃控件层，一眼仍能被认出「网页」。
2. **iOS 顶级阅读器调研档案**（`research/ios_readers_ui/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md`）：145 张真实截图、45 个 App、6 大品类 + Apple Books 三代专题，提炼出 7 条高级感纪律、三套精确 Design Token、字体策略、正文 CSS 与 bridge 契约，并给出了 Android 落地路线。

v1.0 的任务：以 **`huangder/Lumi_Books`（Apache-2.0）公开仓为上游底座做合规二改**（保留并升级其读、注、听、同步、备份、性能基准的成熟业务实现），拆掉它吃 GPU 的全屏实时液态玻璃与旧皮肤，换装 **mochi-compose 0.6.6 原生外壳 + Jetpack Compose/M3E 底座 + Android System WebView 内容核**，把 v0.3 验证过的纯白/冷灰/OLED 视觉与 Markdown/Pele 体验拉齐到 iOS 档案水平，并全新叠加两个别家没有的王炸：**① 导入 `.zip` 网页应用包（含离线迷你 PWA）与纯 `.html` 的网页迷你应用安全沙盒容器；② 原生全屏灯箱 + 文字型 PDF 书级重排（含插图提取）**。

### 1.2 目标用户与使用场景

| 维度 | 画像 |
|---|---|
| 主力设备 | Mac / PC 办公与创作；**Android 手机是随身主力机**（高刷 OLED 直屏/曲屏，代表机型如 Redmi Turbo 4 Pro：1.5K 120Hz OLED、骁龙 8s Gen4、澎湃 OS） |
| 阅读内容 | 自制与精排 EPUB 3（含弹出脚注、SVG、配图）、PDF（论文/扫描书）、Markdown 长文与小说（含 Pele/Mermaid 流程图、表格、代码块、公式）、DOCX、TXT；个人书库规模 10–2,000 本 |
| 特色需求 | 把自己写的单文件 `.html` 小工具/小游戏（例如工作区里已有的 `魔方求解器.html`、`鹈鹕骑自行车.html`、`下潜.html`）与 `.zip` 网页应用包（Vite `dist/`、单页应用）装进书房，离线、隔离、安全地运行，像 App 一样出现在书架里 |
| 审美要求 | 「高级感」= 纯白 / 冷灰 / 纯黑 + 极克制色彩 + iOS 级弹簧与预测性返回 + 不装饰。**对米黄、暖黄、陶土红零容忍** |
| 隐私要求 | 无账号、无广告、无分析 SDK；书籍、进度、笔记、迷你应用数据全部在本机；联网只发生在用户主动触发的可选功能（WebDAV 同步 / 在系统浏览器打开外链 / 内嵌浏览器访问外链） |
| 性能环境 | 主力机 120Hz；需要照顾 2–3 年前的中低端机（玻璃自动降级，功能完整） |

### 1.3 产品原则

1. **本地优先（Local-first）**：所有数据先落本机；同步是可选增强，不是依赖。
2. **纯白 / 冷灰 / 纯黑三主题**：默认「晨白 Daylight」；暖色永远只作为 Aa 面板里可选预览格，默认不选。
3. **一屏一个视觉焦点**：在读主屏焦点是当前书封；书架焦点是封面墙；阅读页焦点是正文。
4. **原生画「看得见 App」的层，WebView 只画「排版内容」**：底栏、悬浮工具、Sheet、菜单、转场、触感、图表、加载——全 Compose；EPUB/PDF/MD/DOCX/TXT 正文与网页迷你应用——WebView。
5. **可以降级，不能缺功能**：低端机只简化昂贵的渲染（液态玻璃、模糊、变形），手势与功能结果不变（`LocalMochiReduceMotion` 同样尊重）。
6. **安全默认关闭**：网页迷你应用默认**不联网**、**不启用 JSBridge**、**不弹系统权限**；需要什么由用户在应用信息页授权。
7. **零 C/C++ 包袱**：不引入 NDK、CREngine、MuPDF、SQLite 自编译；APK 体积目标 ≤ 38MB（arm64 分包 ≤ 28MB）。
8. **UI 极简，工程稳健；不臃肿，也不刻意压行数**：自研/改造核心代码预算 20,000–40,000 行（精干成熟成品规模，不含上游 Lumi 既有源码与第三方依赖）；单模块 `:app` + `:benchmark` 起步；库能解决的一律不写、不造抽象层、不自研排版引擎；但 WebView 渲染优化、异常处理、安全沙盒、兼容降级、性能基准与自动化测试**一分都不能省**。预算表与反过度工程化规则见 §5.1，验收见 §10.5。
9. **合规二改，不重写底座**：基于 Lumi_Books Apache-2.0 公开仓，保留 LICENSE/NOTICE 与改动声明；不冒充官方版、不取用闭源模块；能复用上游的成熟业务一律复用，只把力气花在「换 UI、加三大独家、做减负」上。

### 1.4 一期 MVP 与二期边界

| 能力 | 一期 MVP（M0–M3） | 二期（v1.x / v2.0） | 备注 |
|---|---|---|---|
| 书架 | ✅ 封面墙（**默认 2 列大书封** + 书脊微物理折痕/贴地影 / 可切 3 列 / 列表）、全部·书籍·应用过滤、排序、导入、删除/归档 | 🔶 收藏集、标签、书脊/封面流布局 | 用户拍板对齐 Apple Books「一排 2 本大书封 + 书脊质感」，3 列降为备选密集视图 |
| 在读主屏 | ✅ 当前书封主角、刻度进度条、继续阅读、连续阅读卡、待读队列卡 | 🔶 年度目标环、桌面小组件（Glance） | iOS 27.x Home 借鉴，不做书城运营卡 |
| 阅读器 EPUB | ✅ foliate-js；**「书版原排版」（默认）** 完整保留出版方 CSS/字体/SVG/首字下沉/弹出脚注，一键切「阅读器重排」；分页/滚动、目录、书内搜索、书签、高亮五色、笔记、CFI 进度 | 🔶 双语对照、TTS 朗读、简繁转换、焦点模式 | 书版原排版只安全覆盖主题背景/文字反色（OLED 下避免白底图刺眼）与字号缩放比例，不粗暴洗掉精品排版（借鉴 Lumi_Books 与 Apple Books Original） |
| 阅读器 MOBI/AZW3/FB2/CBZ | 🔶 同引擎顺带支持（M1 末）；CBZ 可配可选大图组件 | 🔶 漫画双页/卷轴 | foliate-js 原生覆盖，验收单独列 |
| 阅读器 PDF | ✅ **文字型：智能结构化书级重排**（提取文字块+坐标/字号层级 → 识别标题/正文/列表/去页眉页脚/跨页合行 → 抽取内嵌插图/矢量图高清化并按原阅读顺序插回 → 语义章节 HTML，与 EPUB 共用同一阅读排版层）；✅ **扫描/图片型：原版高清页面移动适配**（自适应宽、可选切白边、双指无损缩放/双击缩放、顺滑翻页、点击全屏灯箱）；✅ 文字型保留「原版画布 / 书级重排」一键切换 | 🔶 Kotlin/PDFBox-Android 后台预处理缓存（超大文件）、`subsampling-scale-image-view`（超大图兜底） | 复杂公式/表格页出错时一键回原版画布；扫描件不假装可识别文字；**不接 MinerU 或任何云端扫描 PDF 解析** |
| 阅读器 Markdown（重中之重） | ✅ **纯上下连续滚动（禁分页）**；GFM 全套（标题/列表/任务列表/窄屏横向滚动表格/删除线/引用/分割线/脚注 `[^1]` 弹出预览卡）；**KaTeX 本地离线公式**（行内 `$…$`/`\(…\)`、块级 `$$…$$`/`\[…\]`、长公式横向滚动）；**Pele Mermaid → 点击原生 Compose 全屏无损灯箱**；**highlight.js 双主题代码高亮**（语言标签+一键复制+横向滚动）；Obsidian Callout（note/tip/warning/info）；**DOMPurify 清洗**；外链弹 `MochiBrowserSheet`；相对路径图片懒加载+点击灯箱；标题大纲抽屉；精确滚动进度持久化 | 🔶 自定义 CSS 片段、导出 Markdown/HTML | 明确 Pele 只是渲染器；脚注不跳丢位置 |
| 阅读器 DOCX / TXT | ✅ mammoth 转语义 HTML（白名单净化）；TXT 编码探测 + 章节正则 | 🔶 TXT 自定义分离规则（参考 Lumi 替换净化思路，不改原文件） | |
| Aa 排版面板 | ✅ 4 张主题小卡（晨白/冷灰/深石墨🔶/OLED 黑）、字号 14–24（书版原排版为比例 80–160%）、宋/黑双体、行高 1.5–2.2、页宽 4 档、边距、**EPUB 翻页 5 模式（滚动/左右平移/覆盖/渐变/仿真卷曲）**、对齐、缩进、字体加粗；EPUB 排版模式「书版原排版（默认）｜阅读器重排」 | 🔶 自定色、字重微调 | 默认晨白 + OLED 黑必做；仿真卷曲合规改编 Lumi_Books（Apache-2.0） |
| 统计与存储 | ✅ 阅读时长柱状（周/月）、日均、连续天数、格式分类堆叠/并排、存储圆环（书籍/迷你应用/缓存/其他）+ 分段条、单应用占用 | 🔶 热力图、年度报告、阅读目标 | 全部用 `mochi-compose` 图表组件原生绘制 |
| 网页迷你应用 | ✅ `.zip` / `.html` 导入、限额校验、防 Zip Slip/炸弹、`app-{id}.local` 沙盒、Safari 级容器、统一书架、图标/封面、清缓存/导出/卸载、存储占用 | 🔶 可选 JSBridge 扩展能力、局域网分享安装包、应用内更新 | 本期核心差异化，见第七章 |
| 导入中心 | ✅ SAF 选文件、`ACTION_VIEW`/`ACTION_SEND` 接收、拖拽（外接键鼠/DeX 🔶）、批量队列、错误明文提示、重复检测（SHA-256）；`ACTION_VIEW` 的 `.zip`/`.html` 自动分流到迷你应用 | 🔶 OPDS、Calibre 无线 | 复用上游导入管线并加分流 |
| **SAF 授权目录直读**（继承并扩展上游） | ✅ 一键授权本地目录（Obsidian Vault、电子书文件夹、网页迷你应用目录）；**免复制直读** `EPUB/PDF/Markdown/DOCX/TXT/HTML/.zip`；监听变更自动刷新索引（新增/删除/修改）；已授权 Markdown **原位回写保存**（自动草稿 + 写前原子备份 + 冲突检测） | 🔶 多根目录分组、WebDAV 同理索引 | 上游 `AuthorizedFolder*` + `BookEntity.sourceUri/sourceDocumentKey/sourceLastModified` 已打底 |
| **内置 Markdown 编辑器**（新增） | ✅ System WebView 轻量 Web 编辑器（cherry-markdown 或同级轻量，移动工具栏精简、冷白/OLED 黑统一主题）；SAF/私有文件直连；实时预览（`KaTeX`/`Pele`/highlight.js）；安全保存回原文件 | 🔶 大纲跳转、表格快捷插入、协作/合并视图 | 形成「阅读 → 一键编辑 → 预览 → 安全写回」闭环；详细规格 §3.14/§6.15 |
| 设置 | ✅ 外观主题、阅读默认、存储与缓存、备份导出/导入（ZIP）、关于/开源许可、WebView 版本自检 | 🔶 数据迁移到新机、崩溃日志本地导出 | |
| 同步与备份 | ✅ 本地备份 ZIP 导出/导入（数据库+设置+封面+书籍+迷你应用清单） | 🔶 WebDAV 同步（书、进度、标注、笔记）、自动同步、KeyStore 存密码 | Lumi_Books 已验证 WebDAV 路线 |
| 预测性返回 | ✅ 全 App 统一接入（详见 §3.11） | — | 用户实测 mochi 支持「非常好，效果非常震撼」 |
| 平板 / 横屏 | 🔶 列表-详情双栏（≥840dp） | ✅ 双页阅读、双栏 | Mochi `MochiNavHost` 宽屏自适应 |
| 由 App 外打开 | ✅ 系统「打开方式」→ 导入并进入；分享 → 导入 | 🔶 仅预览不入库 | |

### 1.5 支持的格式与能力矩阵

| 格式 | 引擎 | 解析位置 | 目录 | 脚注 | 高亮/笔记 | 进度定位 | 一期 |
|---|---|---|---|---|---|---|---|
| EPUB 2 / 3 | foliate-js | WebView（JS） | ✅ `nav`/`NCX` | ✅ `noteref` 原生弹出 | ✅ CFI Range | CFI + percent | ✅ |
| MOBI / AZW3（无 DRM） | foliate-js | WebView | ✅ | 🔶 随书 | ✅ | CFI | 🔶 |
| FB2 / CBZ | foliate-js | WebView | ✅ | — | 🔶 | CFI / page | 🔶 |
| PDF（文字型） | PDF.js → 结构化书级重排（+ 原版画布） | WebView + Worker（可选原生后台预处理） | ✅ 大纲 → 章节 | — | ✅ 文本 Range | 章节 + 块 + 偏移 | ✅ |
| PDF（扫描/图片型） | PDF.js 原版高清页面（自适应宽/切白边/无损缩放） | WebView 分页画布 | — | — | — | 页码 + 缩放 + 阅读百分比 | ✅ |
| Markdown `.md/.markdown` | marked + 脚注扩展 + KaTeX + Pele + highlight.js + DOMPurify | WebView（纯连续滚动） | ✅ 标题树 | ✅ `[^1]` 原生预览卡 | ✅ 文本 Range | 标题锚点 + scrollRatio | ✅ |
| **Markdown 编辑**（授权目录内原文件原位回写 / 私有副本另存） | cherry-markdown 或同级轻量 Web 编辑器（WebView） | WebView（`editor.html`） | — | — | 实时预览同阅读管线 | 编辑前草稿 + 写后校验 | ✅ |
| DOCX | mammoth.js（browser build） | WebView | ✅ 标题树 | — | ✅ 文本 Range | scrollRatio | ✅ |
| TXT | 自研 | 原生探测 + WebView 分块 | ✅ 正则/自定义 | — | ✅ 文本 Range | 章节 + 字符偏移 | ✅ |
| HTML / `.htm`（单文件网页/长文） | System WebView + `WebViewAssetLoader` | WebView（迷你应用容器） | — | — | — | 页面历史栈 + 最后 URL | ✅ |
| 网页迷你应用 `.zip` / `.html`（离线迷你 PWA） | System WebView + `WebViewAssetLoader` | WebView（迷你应用容器） | — | — | — | 页面历史栈 + 最后 URL | ✅（特色） |

> **明确砍掉/不接**：`CBR`（只支持 `CBZ`）、`DOC`（只支持 `DOCX`）、`RTF`、`MHTML` 等老格式；`MinerU` 或任何云端扫描版 PDF 解析；DRM（Adobe ADEPT / Kindle DRM / Readium LCP）；自研排版引擎、OCR、AI 翻译服务。扫描/图片型 PDF 直接以原版高清页面做好移动适配即可。

> DRM 保护（Adobe ADEPT / Kindle DRM / Readium LCP）明确不支持。

### 1.6 前期材料与依据（摘要）

| 材料 | 路径 | 本报告用法 |
|---|---|---|
| iOS 顶级阅读器调研档案（145 张截图、45 App、7 纪律、三套 Token、CSS、bridge） | `research/ios_readers_ui/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md` | 第 2、3、4、6 章主要依据 |
| 145 张原始截图 | `research/ios_readers_ui/screenshots/` | 像素核对与视觉验收对照 |
| Android 本地 EPUB 保底选型报告（Anx Reader 等外部 App） | `Android_EPUB_阅读器保底选型报告_2026.md` | 仅作「自研延期时先用什么顶着」的外部保底，不进入技术栈 |
| mochi-compose 真机截图：内嵌浏览器弹出菜单 | `attachments/2026-12-20/1000128992-d49e45fdd885417aba9d3b9880686581.jpg` | §3.9、§7.5 容器 UI 规范 |
| mochi-compose 真机截图：内嵌浏览器底部双胶囊 | `attachments/2026-12-20/1000128991-6c560d21d14d4db79eead8a9241bcc7c.jpg` | §3.9、§7.5 容器 UI 规范 |
| mochi-compose 真机截图：原生 iOS 风格图表 | `attachments/2026-12-20/Screenshot_2026-12-20-14-20-50-213_ui.feice.mochi.demo-90ac4408f7a74d7794dc6f872ff3a1ba.jpg` | §8 图表规范 |
| mochi-compose 真机截图：原生加载组件 | `attachments/2026-12-20/Screenshot_2026-12-20-14-21-53-107_ui.feice.mochi.demo-6742e777956840d988709a5180bd9819.jpg` | §8 加载与反馈规范 |
| 纯 Web 版 v0.3（现行产物） | `随身书房_Web版/`、`随身书房_Web版.zip`、`随身书房_shots_v3/` | 功能基线、内置样书、交互既有约定 |
| 现有视觉验收截图 | `attachments/2026-12-20/01_在读主屏_纯冷白_手机.png`、`02_书架封面墙_手机.png`、`04_阅读呼出控件_手机.png`、`05_阅读三点菜单_手机.png`、`06_Aa排版面板_手机-2.png`、`07_OLED纯黑夜间_手机.png`、`05_Pele流程图_手机.png` | 冷白定本基线 |
| `huangder/Lumi_Books` 工程参考 | https://github.com/huangder/Lumi_Books（Apache-2.0） | 第 5、9 章工程经验 |
| `feice11/mochi-compose` 0.6.6 | https://github.com/feice11/mochi-compose（Apache-2.0） | 主力 UI 库 |

### 1.7 术语表

| 术语 | 含义 |
|---|---|
| Mochi | `io.github.feice11:mochi-compose` 组件库 |
| M3E | Material 3 Expressive（AndroidX Compose Material3 的表现力设计体系） |
| G2 连续曲率 | Apple 式连续圆角（squircle），Mochi 用 `MochiRoundedRectangle` / `MochiCapsule` / `MochiConcentric` 提供 |
| CFI | EPUB Canonical Fragment Identifier，章节内精确位置 |
| noteref | EPUB 3 `<a epub:type="noteref">` 脚注引用，点击应弹出而非跳页 |
| `MochiBrowserSheet` | mochi 内置 Safari 级模态内嵌浏览器 Sheet（`ui.feice.mochi.basic`） |
| 网页迷你应用 | 用户导入的 `.zip` 网页应用包或单个 `.html` 文件，在独立虚拟源中运行的离线 Web 应用 |
| Zip Slip | 通过 `../` 等路径穿越解压写到目标目录之外的攻击 |
| 解压炸弹 | 高压缩比/海量条目在解压时耗尽磁盘或内存的恶意包 |
| 预测性返回 | Android 13+ 的 Predictive Back Gesture，手势过程中实时预览返回目标页面 |
| TTFD | Time To First Draw（首帧可绘制） |
| PSS | Proportional Set Size，Android 进程内存口径 |

---

## 2. 调研精华速览与视觉红线

> 完整证据链见 `research/ios_readers_ui/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md`；145 张截图在 `research/ios_readers_ui/screenshots/`。本章只抽干结论，供开工直接对照。

### 2.1 调研规模与可信度

- **145 张**真实高清截图，全部通过 Pillow 完整性校验；覆盖 **45 个 App / 6 大品类 + Apple Books 专题 35 张**（iOS 18 / iOS 26 / iOS 27.2）。
- 来源：App Store 官方预览原图（`mzstatic.com` 2000×4320）、Apple 支持文档图（含 Wayback 快照）、9to5Mac / BetaProfiles / Apfelpatient 真机图、Reeder / Readwise / Matter / GoodLinks 官网原图、Readest / Anx 等 GitHub README 原图。
- 局限（档案第 3.5、8 节已如实标注）：Marvin 3 / Hyphen / Omnivore 无在架条目；微信读书、豆瓣阅读、掌阅的「正文阅读页」不在 App Store 预览中；Apple Books 的 Contents/书签弹层原图未获取（按 iOS `NavigationStack` 标准结构推断）。

### 2.2 Apple Books 三代演进（必须吃透的三张图）

| 版本 | 时间 | 关键变化 | 对照截图（相对 `research/ios_readers_ui/screenshots/`） |
|---|---|---|---|
| iOS 18 | 2024-09 | 经典扁平 + **实色底栏**；阅读页呼出：右上玻璃小圆 `X`、右下菜单；Themes & Settings 底部圆角面板 | `applebooks_ios18_guide_library_01.png`、`applebooks_ios18_guide_reader_01.png` |
| iOS 26 | 2025-09-15 | **Liquid Glass**：底栏变悬浮胶囊玻璃条，右侧独立搜索圆钮；内容从玻璃下穿过；顶栏按钮圆形玻璃化；Library 封面下出现 `3%` 进度 | `applebooks_ios26_guide_library_01.png`、`applebooks_ios26_guide_reader_01.png`、`applebooks_ios26_home_01.png` |
| **iOS 27.2** | 2026-10-26（build 24B119） | **阅读页四角分工**：`X` 左上、书签右上（独立）、返回左下（更大）、`…` 右下（标准 Liquid Glass 三点菜单）；底部细进度条；为 iPhone Duo 折叠屏铺路 | `applebooks_support_reader_01.png`、`apple-books-ios-27-2-b3.jpg`、`apple-books-ios-27-2-betas.jpg`、`applebooks_ios27_2_betaprofiles_menu_01.jpg` |
| Themes & Settings（当前版） | 2026-12 | 半透明上滑面板、顶圆 24dp、居中抓手；标题行左 32dp 圆 `X`；一行胶囊分段（字号 / 滚动-翻页 / 外观）；亮度滑杆；3×2 六主题色板（真实 `Aa` 预览，**选中态 2.5pt 黑描边非彩色**）；通栏 `Customize` 才展开高级滑杆 | `applebooks_support_themes_01.png` |

**直接采纳的 Apple Books 硬规则**

1. 默认阅读主题 = 纯白；暖色只能作为可选主题，默认不选中。
2. 阅读页只有文字：无常驻按钮、无页边框、无卡片装饰。
3. 呼出态四角分工 + 底部细进度条（见 §3.7）。
4. 面板顶部圆角 24dp（G2 连续曲率）；选中态黑色描边；按钮 44dp 热区。
5. Library 封面圆角 2–4dp，封面下最多一行 13sp 灰字 + 行尾 `…`；全屏唯一红色只给「试读/SAMPLE」。
6. 底栏 = 悬浮胶囊玻璃条（滚动收缩，回滚展开）。

### 2.3 红榜 / 独门绝技 / 避坑榜（浓缩版）

#### 🏆 红榜 · 最值得像素级抄的 10 家

| 排名 | App | 最该抄的 1–3 个细节 | 不要抄 |
|---|---|---|---|
| 1 | **Apple Books** | 四角分工 + 纯白阅读页 + 黑描边主题选中态 + 13pt 灰进度 | 书城运营卡 |
| 2 | Readest（foliate-js 亲儿子） | 选区下方色点排；脚注 popover 不离开当前页；翻译侧栏对照 | 营销粉蓝渐变 |
| 3 | Anx Reader | 长按取词浮条（翻译/复制/高亮/笔记/查询）+ 5 色点；Reading Style 实时预览 | AI/统计塞进阅读主流程 |
| 4 | Yomu | 单页 Preferences 分组表单；批注编辑页（日期/位置/摘录/Note） | 绿色胶囊值控件 |
| 5 | Readwise Reader | 高亮上白色胶囊菜单（一行 5 个 24dp 图标，高 40dp）；深色底栏悬浮条 | 所有入口堆 Home |
| 6 | Matter | 纯黑 `#000000` Queue 一屏一条；四行定式 | 仅深色出色 |
| 7 | Reeder（新版） | 统一时间线卡片；Saved 分组 | 暖纸 `#F4F1EC` 底色 |
| 8 | GoodLinks | 长按系统毛玻璃菜单；阅读页纯白极少 top bar | — |
| 9 | Libby | 纯白 + 首字下沉（英文书）+ 页眉书名/章节 + 底部 `2% · 时间` | 借阅红金主色 |
| 10 | Bear / Obsidian | 纯白文档 + 三级字重；Obsidian 面包屑 + 标签 pill；暗色真 `#000000` | 常驻底部紫图标 |

#### 💎 独门绝技 · 本期采用清单

| 绝技 | 出处 | 在随身书房的落点 |
|---|---|---|
| 高亮上悬浮白胶囊 | Readwise Reader | 原生 `MochiContextMenu` 锚定选区 rect，一行：高亮 5 色点 + 笔记 + 复制 + 搜索；高 40dp |
| 选区下方色点排 | Readest / Anx | 胶囊第一行 5 个 20dp 圆点（黄 `#F8E8A0` / 绿 `#C9E9C0` / 蓝 `#BFD9FF` / 粉 `#F8C8DC` / 紫 `#DCC8FF`），选中 2dp 外圈 |
| 脚注 popover | Readest | `noteref` → bridge `onFootnoteTap` → 原生底部圆角卡片（不跳页、不丢位置） |
| 六主题色板 + 黑色描边 | Apple Books | Aa 面板 4 张带真实 `Aa` 的主题卡；选中 2.5dp 黑/白描边 |
| 亮度 + Tone 同屏 | Kobo | Aa 面板第一行放亮度滑杆；色温折叠进「主题」 |
| 焦点模式 | iA Writer | WebView 内 `.focus-mode p { opacity: .25 } .focus-mode p.current { opacity: 1 }`（🔶 二期） |
| 阅读目标环 | Apple Books | 在读主屏右上 28dp 环 `3/15`（🔶 二期；一期只显示连续天数） |
| 朗读与正文并置 | Kindle / Matter | 底部 56dp 播放条 + 当前句高亮（🔶 二期） |
| 本章说气泡 | 起点读书 | ⛔ 不做（社区属性，不适合本地书） |
| 双语逐段对照 | Anx Reader | 🔶 二期（自备翻译接口） |

#### ⛔ 避坑榜 · 永不采用

| 反面模式 | 证据 | 结论 |
|---|---|---|
| **随身书房 v0.3 早期**：`#F4ECDC` 暖米黄占屏 60% + `#9A3B2E` 陶土红贯穿 + CSS 纹理假封面 + 每封 3 枚彩色角标 + 卡片阴影叠层 + 阅读首屏 1/3 被标题/引用框占掉 | `随身书房_shots/01_书架_手机.png`（旧版） | 全部禁掉；底色、强调色、封面、角标、阴影、首屏结构逐条改（见 §2.6 对照表） |
| 多看阅读：橙渐变顶栏 + 暖米黄 `#FEF8F1`/`#EAC9A6` 书页 | `duokan_store_02.png`、`duokan_store_04.png` | 只参考多格式导入能力 |
| 番茄小说：粉紫/橙渐变营销 + 3 列漫剧封 + 拥挤档案卡 | `qieman_store_02.jpg`、`qieman_store_04.jpg` | 不参考视觉 |
| 掌阅：蓝渐变 + 半透明导入卡叠书架 | `zhangyue_store_03.jpg` | 功能保留、视觉全换 |
| 豆瓣阅读：深紫蓝海报式详情页 | `doubanread_store_01.png` | 不参考 |
| Craft：奶油暖黄渐变底 | `craft_store_01.jpg` | 只抄「白卡 + 圆形玻璃钮」结构 |
| MapleRead CX / KyBook 3 / FBReader：皮革/亚麻/木纹拟物 | `maplereadcx_store_01.png`、`kybook3_store_02.png`、`fbreader_store_02.png` | 历史反面教材 |
| Everand / Hoopla / NOOK / Play Books：营销拼贴、渐变 banner | `everand_store_02.png` 等 | 平台卖书界面，不适用本地书库 |
| 一切「无脑圆角」：卡片 20dp+、封面 12dp+、表格圆角、嵌套圆角、胶囊按钮套圆角卡片 | 用户多次点名批评 | 圆角纪律见 §4.4；Mochi Lint 会对圆形/未授权阴影/嵌套卡片报 `Mochi*` 警告 |

### 2.4 七条高级感纪律（可执行版）

| # | 纪律 | 本项目的硬性执行 |
|---|---|---|
| 1 | **底色纪律**：纯白 / 纯黑，颜色只属于内容 | 应用页底 `#F2F2F7`（冷灰分组底）+ 卡片 `#FFFFFF`；阅读页 `#FFFFFF`；OLED `#000000` + `#1C1C1E` 卡；强调色只出现在链接/选区/高亮与唯一主按钮 |
| 2 | **两层结构**：内容层 + 悬浮控件层 | `Box { 内容层; 控件层(glass) }`；每屏最多一个悬浮控件组；玻璃不碰卡片、列表行、正文 |
| 3 | **字体双轨**：正文衬线，UI 无衬线 | Compose 全 `MochiTheme` 无衬线（Noto Sans SC / 系统）；正文 `Noto Serif SC`（默认）可切 `Noto Sans SC`；标题最多 Bold，不用 300 细体 |
| 4 | **留白与光学比例** | 正文起始线 ≤ 屏高 10%（页眉 11sp 书名）；左右边距 24–28dp；中文行高 1.65–1.75；章节标题 ≤ 正文 1.5 倍且无装饰线 |
| 5 | **图标与热区**：一套线宽、一个尺寸、四角分工 | `MochiLucideIcon`（Lucide，mochi-icons），24dp 画布、线宽 1.5–1.75dp、圆头圆角；命中区 ≥ 44dp（默认 48dp）；选中态用填充或加粗，不只靠颜色 |
| 6 | **微交互**：弹簧、可中断、有触感 | 全部由 `MochiSprings` 驱动，可中途反向/再点继续；呼出 chrome 轻震 `TextHandleMove`，高亮/书签 `Confirm`，到达书末 `LongPress`；连续滑动不震 |
| 7 | **不装饰**：一屏只留一个重点 | 不加装饰短线/点阵/横线；封面下最多 2 行信息、最多 1 个角标（仅「试读」红胶囊）；列表/卡片无投影；空状态 = 大标题 + 一句话 + 一个主按钮 |

### 2.5 视觉红线（零妥协，验收一票否决）

| 红线 | 允许值 | 明确禁止 |
|---|---|---|
| 主底色 | `#FFFFFF`（阅读/晨白）、`#F2F2F7`（冷灰分组底/冷灰主题）、`#000000`（OLED 阅读/页面底）、`#1C1C1E`（OLED 卡片）、`#2C2C2E`（OLED 输入/行底） | `#F4ECDC`、`#FCF7EA`、`#FEF8F1`、`#EAC9A6`、`#F4F1EC`、任何米黄/暖黄/奶油纸壳色作为默认底色或大面积色块 |
| 强调色 | 系统蓝 `#007AFF`（暗色 `#0A84FF`，仅链接/选区/进度/主按钮）；系统红 `#FF3B30`（仅删除/试读）；系统绿 `#34C759`（仅成功） | 陶土红 `#9A3B2E`；橙金渐变；粉紫渐变；红环选中态；彩色角标堆叠 |
| 阴影 | 仅悬浮白名单：TabBar/悬浮轨外框、FAB、菜单/弹出层、模态/Toast、开关/滑块拇指、拖拽项；最重 `raised` | `Modifier.shadow` 给卡片/列表/封面；双层阴影；彩色投影；「灰脏」大模糊 |
| 圆角 | 封面 4dp；卡片/列表组 26dp（Mochi `MochiListCard`）；Sheet 顶角 = `max(physicalRadius, 32dp) − floatingInset`（上限 48dp），贴底两角方；输入框 10dp；胶囊全圆；按钮 10–12dp；缩略图标 G2 22% | 封面 ≥ 12dp；卡片 ≥ 28dp；表格/分割线圆角；嵌套圆角；正文容器圆角；无脑给正方形加圆角 |
| 玻璃 | 只给悬浮控件层；`MochiGlass`（Regular / Thick / Frosted）或降级 `rgba(255,255,255,0.88)` + `0.5dp` 发丝线 | 列表行/封面/正文/卡片底玻璃；整屏实时模糊；`WebView` 放进 `mochiBackdropSource` |
| 分割线 | 0.5dp 内缩（`mochiListDivider(inset)`，左缩 16dp 对齐文本）或 `MochiSurface` 自带 | 1dp 通栏粗线；装饰性左边色条（除高亮列表 3dp 色条） |

### 2.6 mochi-compose 真机截图吸收（2026-12-20 用户新发）

#### A. 内嵌浏览器 Sheet（两张，14:17 实拍）

输入图：`attachments/2026-12-20/1000128992-d49e45fdd885417aba9d3b9880686581.jpg`、`attachments/2026-12-20/1000128991-6c560d21d14d4db79eead8a9241bcc7c.jpg`

| 观察到的画面 | 规范化为本项目要求 |
|---|---|
| **顶圆底方模态 Sheet**：顶部 G2 大圆角 + 居中抓手；下方内容铺满到屏幕底、底角贴边为方；背后母页（GitHub 页）整体缩退约 **0.93×** 并露出边缘 | 迷你应用容器 = `MochiSheet` 的 `Large` 全高 detent；母页根容器挂 `Modifier.mochiSheetBackdrop(state)`（`ShrinkBackdrop = true`） |
| **顶部一行**：左正圆 44dp 玻璃 `×` 按钮；中间 🔒 锁标 + `github.com` 域名（`displayHost`，自动去 `www.`）；右正圆 44dp 玻璃 `↻` 刷新 | 迷你应用：左 `×`（关闭半屏/全高 Sheet）、中 🔒 + **`app-{appId}.local`** 虚拟域名（或应用名 + 「本地应用」副标，锁标保留）、右 `↻` |
| **底部工具栏**：左胶囊含 `<` `>`（不可用时置灰）；右胶囊含 分享（方框上箭头）、在浏览器打开（指南针）、`…`（三点） | 迷你应用：左胶囊 `<` `>` 网页历史后退/前进；右胶囊 `分享 / 导出`、`应用信息`（ⓘ）、`…`；`在默认浏览器中打开` 对本地应用**禁用/隐藏**（外部浏览器无法访问本地虚拟源） |
| **透明菜单**（从 `…` 弹出，离入口最近一侧展开）：白色高不透明度磨砂面板，圆角约 20dp；分组内 0.5dp 分割线；每项「左线性图标 + 17sp 文字」：刷新 / 复制链接 / 请求桌面网站 / 在默认浏览器中打开 | 迷你应用 `…` 菜单项改为：刷新、复制应用标识（不复制真实路径）、应用信息、清空应用数据、导出备份、卸载（红色 `#FF3B30`）；**无**「请求桌面网站」「在默认浏览器中打开」；菜单用 `MochiDropdown` / 同源玻璃材质，从触发按钮处生长（可打断弹簧） |
| 页面滚动时底栏自动收起、向上滚回展开；内容延伸至透明系统导航栏后方 | `collapseBarsOnScroll = true` 语义；迷你应用 WebView 同样延伸 edge-to-edge，底部内边距只给 body |

#### B. 原生 iOS 风格图表（14:20 实拍）

输入图：`attachments/2026-12-20/Screenshot_2026-12-20-14-20-50-213_ui.feice.mochi.demo-90ac4408f7a74d7794dc6f872ff3a1ba.jpg`

见 §8.2–§8.4 的逐像素规范。核心结论：冷灰分组底 `#F2F2F7` + 纯白大圆角卡；大标题 + 分组小标题；卡内「分段切换（本周/本月）→ 主读数（日均 9,411 步）→ 图表 → 底部说明小字」；柱状/平滑面积折线/堆叠-并排柱/圆环储存空间全部原生 `mochi-compose` 图表，**零 WebView 图表**。

#### C. 原生加载组件（14:21 实拍）

输入图：`attachments/2026-12-20/Screenshot_2026-12-20-14-21-53-107_ui.feice.mochi.demo-6742e777956840d988709a5180bd9819.jpg`

见 §8.5–§8.6。花瓣菊花转圈（4 尺寸/着色）、App Store 式「获取」按钮内嵌下载进度（点中心方块停止）、圆环进度（67%）、线性/分段进度条、M3E 波浪进度环与波浪线（暂停或 100% 收平为正圆/直线）、骨架占位。

### 2.7 从 v0.3 到 v1.0：逐项整改对照

| v0.3 早期问题（纯 Web） | v1.0 处方 | 验收依据 |
|---|---|---|
| 整屏 `#F4ECDC` 暖米黄 | 应用页底 `#F2F2F7` + 卡 `#FFFFFF`；阅读 `#FFFFFF`；OLED `#000000` | §4.1 Token 表 |
| `#9A3B2E` 陶土红占据选中/滑杆/装饰线 | 强调只留 `#007AFF`；选中态黑/白描边 2.5dp；滑杆拇指白/黑 | §4.2、§4.4 |
| CSS 纹理「假封面」+ 3 枚彩色角标 | 真实书封（首图/抽取封面/规范占位）；最多 1 枚单色角标 | §3.4 |
| 每张封面压阴影 + 卡片阴影叠层 | 封面默认无阴影（至多 `0 1dp 2dp rgba(0,0,0,.08)`）；列表/卡无阴影 | §4.5 |
| 阅读首屏 1/3 被标题/引用框吃 | 页眉 11sp 书名；正文起始 ≤ 10% 屏高；引用去底色 | §3.7 |
| 底部 Sheet 停在「网页抽屉」层面 | 原生 `MochiSheet`：顶圆底方、母页缩退、抓手、`MochiSheetHeader` 44dp 同心圆钮 | §3.7.5 |
| 无预测性返回、无触感 | 全量接入 Predictive Back + Mochi 转场 + 触感表 | §3.11、§4.7 |
| 无图表、无加载语言 | 原生 `MochiBarChart/LineChart/SectorChart` + 加载组件规范 | §8 |

---

## 3. 信息架构与核心页面规格

### 3.1 信息架构总图

```text
随身书房 (App)
├── 在读 Home ─────────────── 继续阅读（主焦点）/ 连续阅读 / 待读队列
│     ├── 顶部：搜索圆钮 → 搜索页（共享工具栏 morph）
│     └── 顶部：＋ 导入圆钮 → 系统文件选择器 → 导入中心 Sheet
├── 书架 Library ───────────── 分段：全部 / 书籍 / 应用；视图：默认 2 列大书封 / 3 列 / 列表
│     ├── 长按书封/应用图标 → MochiContextMenu（预览 + 操作）
│     ├── 点书籍 → 阅读器 Reader（从封面原位 morph 打开）
│     └── 点网页迷你应用 → 迷你应用容器 Sheet（MochiBrowserSheet 派生壳）
├── 搜索 Search ───────────── 最近搜索 / 书架即时过滤（书名、作者、格式）
├── 统计与存储 Stats ───────── 阅读时长 / 趋势 / 分类占比 / 存储空间圆环 / 分段条
├── 设置 Settings ─────────── 外观 / 阅读默认 / 存储与缓存 / 导入与备份 / 隐私 / 关于
│
├── 阅读器 Reader（全屏路由，push from=cover-{bookId}）
│     ├── 沉浸态：正文 + 11sp 页眉/页脚
│     ├── 呼出态：四角分工（× / 书签 / 返回上一位置 / …）+ 底部细进度条
│     ├── … 菜单 → 目录 / 书内搜索 / Aa 外观与排版
│     ├── Aa Sheet（MochiSheet）
│     └── 目录 / 书签 / 高亮 Sheet（MochiSheet + 分段）
│
├── 网页迷你应用容器（MochiSheet 模态，全高 Large）
│     ├── 顶栏：× / 🔒 app-{appId}.local / ↻
│     ├── 底栏：‹ › 胶囊 + 分享·信息·… 胶囊
│     └── … 菜单：刷新 / 复制应用标识 / 应用信息 / 清空应用数据 / 导出备份 / 卸载
│
└── 导入中心 Sheet（Medium / Large）：队列、进度、错误、重复处理
```

### 3.2 导航模型与 Tab 结构

- **根容器**：`MochiTheme`（启用 `mochi-ios` 的 iOS 外观，`pureBlackDark = true`）→ `ProvideMochiOverscroll` → `rememberMochiNavigator(root = "tabs")` → `MochiNavHost`（`predictiveBack = true`，默认继承 `LocalMochiPredictiveBack`）。
- **底部 TabBar（`MochiTabScaffold` + `MochiTabBar`，4 项）**：`在读`、`书架`、`统计`、`设置`。选中指示使用 `MochiDefaults.selectedIndicator()`，不自定义彩色；`rememberMochiTabScaffoldState().select(i)` 切页；每 Tab 独立保存滚动位置；再次点当前 Tab 回顶（`MochiTabReselectHandler`）。
- **宽屏（≥600dp）**：`MochiTabScaffold` 自动切换为 `MochiNavigationRail`（`DefaultPreset`）；≥840dp 时书架/搜索用列表-详情双栏（🔶 一期末）。
- **搜索不在 TabBar 里**：由「在读」「书架」右上角 44dp 圆形玻璃按钮进入 `search` 路由（`nav.push("search")`，共享工具栏 `navId` 与圆形按钮 morph）。
- **阅读器**：`nav.push("reader/{bookId}", from = "cover-{bookId}")`；封面卡片挂 `Modifier.mochiNavSource(key, radius, color)`；整页（含顶栏）从卡片 G2 变形展开，返回时收回封面（350ms 大小/圆角、375ms 位置、收回轻微回弹）。
- **含 WebView 的路由**：`MochiNavHost(windowGlass = false)` 或把 WebView 区域包进 `MochiMaterialsScope(MochiMaterials())`；**永不**把 WebView 放入 `mochiBackdropSource`（Vulkan 读取崩溃）。
- **覆盖层顺序**（从底到顶）：Tab 内容 → 路由页 → `MochiSheet`（Aa / 目录 / 导入中心）→ 迷你应用容器 Sheet → `MochiContextMenu` / `MochiDropdown` / `MochiDialog` → `MochiToastHost`。
- **不安装与 `MochiNavHost` 竞争的页面级 `BackHandler`**；覆盖层各自用 Mochi 的返回生命周期（见 §3.11）。

### 3.3 在读 Home

| 区块 | 规格 |
|---|---|
| 页容器 | `MochiDefaults.groupedBackground()`（晨白下 `#F2F2F7`）；内容贴画布，不整页套卡；水平安全轨道 `MochiDefaults.PageHorizontalPadding`（16dp），大块间距 `MochiDefaults.SectionSpacing`（28dp） |
| 头部 | 左：问候语 13sp `onSurfaceVariant`（早上好/下午好/晚上好，按本地时段）+ **大号衬线日期** 34sp Bold（如「12月20日 星期日」，Noto Serif SC）；右：44dp 圆形玻璃「搜索」+ 44dp 圆形玻璃「＋ 导入」 |
| 主焦点「当前在读」 | 书封居中：宽 = min(屏宽 × 46%, 196dp)，2:3，圆角 4dp，**至多一层** `0 1dp 2dp rgba(0,0,0,0.08)` 或极轻冷色投影；下方书名 22sp Serif Bold 居中（最多 2 行）；副行 13sp `#8E8E93`「作者 · 格式 · 当前章节」 |
| 刻度尺进度条 | 继承 v0.3 定本：整行细密刻度（当前进度左侧加深），当前页由一根 2dp 宽蓝色（`accent`）指针标出；下方 13sp「已读 xx%」+ 11sp `tertiary`「第 x / y 页」（分页）或「共 N 章」（滚动） |
| 主按钮 | 48dp 高胶囊「继续阅读 ›」：晨白下黑底白字（`#0B0B0D`），OLED 下白底黑字；点击 `nav.push("reader/{id}", from="cover-{id}")` → 直接进入上次位置 |
| 两张并排小卡 | 各占一半宽，白底（OLED `#1C1C1E`）圆角 26dp `MochiListCard` 或等效容器，高 ≥ 104dp，无阴影：左「**阅读连续**」大数（连续天数）+ 近 7 天 7 个圆点（读过实心、今天 2dp 蓝环）；右「**待读队列**」3 张迷你封面叠放 + 第一本待读书名 + 13sp「待读 N 本」，点按 → 切到书架并筛「待读」 |
| 加载态 | 首次进 App 用 `MochiSkeleton` 复刻封面 + 两行文字 + 两张小卡骨架；`MochiSkeleton` 在 `rememberMochiNavSettled()` 之后才被真实内容替换 |
| 空状态 | 封面位置换成 `MochiEmptyState`：大标题「书房还是空的」+ 一句「导入电子书，或把网页迷你应用装进书架」+ 主按钮「导入书籍」+ 次按钮（tonal）「导入网页迷你应用」 |
| 底部留白 | 列表底部 `contentPadding` ≥ TabBar 高度 + 16dp（`MochiTabScaffold` 自动下发给安全区） |

**交互细节**：切回「在读」Tab 不重载封面；读完一本书（≥99.5%）自动把主焦点换到「待读队列」第一本，并在队列卡显示「刚读完《X》」。下拉不设花哨刷新；连续天数卡点按进入统计页。

### 3.4 书架 Library

| 区块 | 规格 |
|---|---|
| 顶部 | `MochiLargeTitleScaffold`（滚动时大标题折叠为紧凑标题）；右：44dp 圆形玻璃「视图/排序」(`MochiIconDropdown`) + 44dp 圆形玻璃「＋ 导入」；长按视图钮直接切回 2 列大书封 |
| 过滤分段 | 标题下方一行 `MochiSegmentedControl`：`全部｜书籍｜应用`（2–5 项内联选择，高 36–40dp，选中白色胶囊 + 轻阴影，底 `#EFEFEF`/OLED `#2C2C2E`）|
| 网格参数 | **默认 2 列大书封（Apple Books 模式）**：左右 20dp，列距 18dp，行距 32dp，封面 `aspectRatio(2/3)`、圆角 **4dp**，叠加**虚拟精装书皮层**（左侧 1px 淡暗书脊折痕 + 1px 微高光 + **2%–3% 极轻纸质感柔光叠加** + 0.5px 内描边防白封面融底 + 双层贴地接触影）；3 列密集视图：列距 12dp、行距 28dp（备选）；迷你应用图标 `aspectRatio(1/1)`、**G2 22% 连续圆角**（`MochiRoundedRectangle` 22%）、无边框；列表：行高 ≥ 64dp，左 44×64 封面缩略 + 标题 17sp + 副行 13sp `#8E8E93` |
| 封面下信息 | **书架网格默认不显示书名**（对齐 Apple Books 与 kinpome 海报墙——真实封面本身就是书名，避免重复文字污染视线；无封面 TXT/MD 则把书名排在默认冷灰素净封面内）。封面下方仅一行 13sp Regular `#8E8E93`——书籍显示「3%」（未读可留空或极淡显示），应用显示「本地应用 · 12 MB」（迷你应用因无书封文字，保留 1 行短应用名）；行尾 `…` 18dp `#8E8E93`；**最多 1 个角标**：只有「试读/样张」用红底白字小胶囊（高 18dp、11sp、圆角全圆）。**列表视图**才完整展示书名与作者 |
| 封面来源 | 书籍：EPUB 封面图（`cover-image` / meta cover / 首图）→ 提取缓存 512×768 WebP；PDF：第 1 页缩略 → 缓存；MD/TXT/DOCX：默认精致封面（冷灰纸感渐变 + 书名首字/格式角标，**单色**，不做纹理噪点）；迷你应用：`manifest.json`（PWA）icons（优先 512/192）→ `<link rel="icon">` / `apple-touch-icon` → zip 根 `favicon.ico` / `icon.png` → 默认冷灰 G2 图标（格式字形） |
| 排序 | 最近阅读（默认）/ 最近导入 / 书名 / 作者 / 阅读进度；存 DataStore |
| 点按 | 书籍：封面原位 morph 进阅读器；迷你应用：打开容器 Sheet（从图标 G2 形变展开，`browser.open("https://app-{appId}.local/")`） |
| 长按 | `MochiContextMenu` 带 `MochiWebPreviewCard` 预览（书籍：封面+书名+进度；应用：图标+名称+版本+大小）：开读 / 继续阅读 / 应用信息 / 清空应用数据 / 导出备份（应用）/ 归档 / 删除（红） |
| 删除 | `MochiConfirmationDialog`：「删除《书名》？将同时移除进度、书签、高亮与原文件，不可恢复」确认后清 Room + 文件目录；Toast 带「撤销」？删除文件不可撤销——不提供撤销，提供二次确认 |
| 批量选择 | 长按菜单「选择」进入选择模式：顶部标题变「已选 N 项」，底部/顶栏操作：归档、删除、（应用）清空数据；返回键先退出选择模式 |
| 分段「应用」 | 只显示网页迷你应用网格（1:1 图标，4 列可选？默认 3 列 1:1 图标 + 名称）；顶部一行小字说明「离线沙盒运行 · 各应用数据独立」 |
| 空状态 | 全部：`MochiEmptyState`「书架空空如也」+ 主按钮「导入书籍」+ 次按钮「导入网页迷你应用」；应用分段空：「还没有网页迷你应用」+「导入 .zip 或 .html」+ 一句安全说明「在独立沙盒中离线运行」 |
| 导入入口 | 系统 SAF `OpenMultipleDocuments`（MIME 白名单：`application/epub+zip`、`application/pdf`、`text/markdown`、`text/plain`、`application/vnd.openxmlformats-officedocument.wordprocessingml.document`、`application/zip`、`text/html`、`application/octet-stream`（国产 ROM 常见未知 MIME，靠扩展名兜底））；同时注册 `ACTION_VIEW` / `ACTION_SEND`（singleTask / 多文件 `ClipData`） |

**为什么默认 2 列大书封**：用户 2026-12-20 对比 Apple Books 截图后明确拍板「一排就两本书最好，3 本太多显得拥挤廉价」——2 列大封能完整呈现封面排版细节与情绪，配合左侧书脊微物理折痕与贴地软影，留白宽阔高级；3 列与列表保留在视图切换菜单中作为密集备选。封面圆角统一为 `MochiRoundedRectangle` 4dp。

### 3.5 搜索 Search

| 区块 | 规格 |
|---|---|
| 入口 | 在读 / 书架右上角圆形搜索钮 → `nav.push("search")`，共享工具栏 morph 到大标题「搜索」+ 返回钮 `MochiBackButton` |
| 搜索框 | `MochiSearchBar`（灰底 `#F2F2F7` / OLED `#2C2C2E`，圆角 10dp，高 40dp），自动聚焦弹出 IME；`imePadding()` 顶起结果列表 |
| 输入前 | 两段式：①「最近搜索」最多 5 条（可单条清除/全部清除）；②「书架快查」按格式 chips：EPUB / PDF / Markdown / DOCX / TXT / 迷你应用 |
| 输入时 | 即时过滤（150ms debounce）：书名、作者、应用名匹配；高亮命中片段；结果行 64dp：缩略图 44×64 + 标题 17sp + 副行 13sp「作者 · EPUB · 已读 32%」；右侧 `chevron.right`；点按书籍直接进阅读器（记录搜索来源以便返回定位），点按应用打开容器 Sheet |
| 空结果 | `MochiEmptyState`「没找到“xxx”」+ 一句「试试书名、作者或格式」；不塞推荐/广告 |
| 全文检索 | 🔶 二期：本地 FTS（Room FTS4/5）索引 EPUB/MD/TXT 文本；一期书内搜索在阅读器内完成 |
| 键盘 | 搜索框聚焦时 `MochiTabBar` 隐藏（`Modifier.mochiHideWhenCovered()` 语义）；返回键先收键盘，再退出搜索页 |

### 3.6 统计与存储 Stats

完整图表规范见第八章。页面结构：

| 区块 | 规格 |
|---|---|
| 顶部 | `MochiLargeTitleScaffold(title = "统计")` |
| 分段 | `本周｜本月` `MochiSegmentedControl`（作用于阅读时长卡与分类卡） |
| ① 阅读时长卡 | 白卡（OLED `#1C1C1E`）；顶部「日均 42 分钟」大读数（`MochiCounterText` 滚动数字）；副行「周一至周日」13sp 灰；**`MochiBarChart`** 7 根蓝柱（`#007AFF`），右侧刻度 0 / 30 / 60 / 90 分钟，浅灰虚线横格；底部说明「按住柱子左右滑动查看单日时长」 |
| ② 连续与趋势卡 | 标题「连续阅读 12 天 · 最长 21 天」；**`MochiLineChart`** 平滑折线 + 渐变阴影面积；chips：`平滑`（开）`阴影`（开）；说明「点折线查看当日数据」 |
| ③ 格式分类卡 | 分段「堆叠｜并排」；图例：小说（蓝）/ 非虚构（靛紫 `#5856D6`）/ 文档（灰）/ 迷你应用（浅蓝）；**`MochiBarChart`** 堆叠/并排；说明「切换堆叠或并排对比每日时长」 |
| ④ 存储空间卡 | **`MochiSectorChart`** 圆环（4 段，段间留白缝），中心「已用空间 / 1.24 GB / 共 64 GB(设备)」；下方 2 列图例：书籍 820 MB（蓝）/ 网页迷你应用 36 MB（靛）/ 缓存 210 MB（灰）/ 其他 174 MB（浅蓝）；**点扇区高亮占比，再点恢复总览**；说明「点扇区查看占比，再点一次恢复总览」 |
| ⑤ 存储明细 | 列表：书籍占用（按大小 Top 5 + 全部）、迷你应用占用列表（图标 + 名称 + 大小 + 滑动清除/卸载）、缓存「清理缓存」按钮（`MochiButton` tonal） |
| ⑥ 分段存储条 | 「书籍｜迷你应用｜缓存｜其他」四段条（`MochiWavyProgressBar` 的静态分段形态或 `MochiSegmentedControl` 同源分段条），用于卡内紧凑展示 |

数据来源：`reading_sessions`（本地时区 `localDate` 聚合）+ Room 聚合查询 + 文件系统 `FileUtils` 统计（书籍目录、迷你应用目录、cache 目录）+ StatFs 设备总量。**无任何埋点上报**。

### 3.7 阅读器 Reader（核心页面）

#### 3.7.1 打开与转场

- 从书封 `mochiNavSource` + `push("reader/{id}", from="cover-{id}")` 展开；进度恢复完成前显示 `MochiSkeleton` 版式占位（页眉线 + 3–4 行文字条），**禁止**白屏或先闪渲染第 1 页再跳。
- 进入后 1 帧内完成 WebView 挂载与首章 HTML 注入；WebView 创建独立于转场（`AndroidView` 放在 `MochiNavHost(windowGlass = false)` 的页面内）。

#### 3.7.2 沉浸态（默认）

- 只有正文：上下 `safeDrawing` padding；页眉 11sp `tertiary` 居中书名（滚动后换当前章节名）；页脚 11sp `tertiary` 居中「第 x / y 页 · 3%」（分页）或「3%」（滚动）。
- 左右边距 24–28dp（由 Aa 面板 `--margin-x` 控制，默认 24dp）；中文行高 1.7；正文起始线 ≤ 屏高 10%。
- 无任何常驻按钮；底部与顶部不设渐隐遮罩（仅呼出时出现）。
- 点击正文：呼出/收起 chrome（触感 `TextHandleMove` 一次）；长按选词；点击链接/脚注由 WebView 命中，不触发呼出。

#### 3.7.3 呼出态 —— Apple Books iOS 27.2 四角分工

| 位置 | 控件 | 规格 | 行为 |
|---|---|---|---|
| 左上 | `×` 关闭 | 44dp 正圆玻璃（`MochiBarIconButton` / `MochiGlassSurface`），图标 24dp | 退出阅读器回到来源页；先 flush 进度（`onPause` 同）；预测性返回预览显示缩退到封面 |
| 右上 | 书签 | 44dp 正圆玻璃；已收藏=填充蓝（`#007AFF`）+ `Confirm` 触感；未收藏=线性书签 | 一键切换当前页/CFI 书签，写 Room，Toast 轻提示「已添加书签」 |
| 左下 | 返回上一位置 | **48dp** 正圆玻璃，弧形左转箭头（比旧版更大，拇指热区） | 在跳转历史栈（脚注、目录、搜索、书签跳转）中回退一步；栈空时置灰禁用；超过 20 条 LRU |
| 右下 | `…` 更多 | 44dp 正圆玻璃 | 打开 Liquid Glass 菜单（见下） |
| 底部 | 阅读进度条 | 高 2dp、圆角 1dp；轨道 `ink 20%`，已读 `ink 60%`（OLED 下白 20%/60%）；距安全区 8dp；左右与正文同边距 | 可点按/拖动跳转；拖动时拇指上方浮出 11sp 气泡「第 x 页 · 12%」；拖动结束 150ms debounce 跳转 |
| 背景 | 上下极淡冷白渐隐 | 顶部/底部各 72dp 线性渐变 `canvas → transparent`（60% 不透明起）；OLED 为黑→透明 | 呼出时 200ms 淡入，收起 160ms 淡出；不影响正文点击 |

**右下 `…` 菜单**（`MochiDropdown` / 玻璃材质，从触发按钮处生长，圆角 20dp；每项 44dp 高、左 22dp 线性图标 + 17sp 文字 + 右侧灰字/箭头）：

1. **目录** —— 副标当前章节名 + `37%`
2. **书内搜索**
3. **Aa 外观与排版**
4. **排版模式** —— 副标「书版原排版 / 阅读器重排」（EPUB 等流式格式）或「原版 / 书级重排」（PDF），点按就近切换
5. **翻页方式** —— 副标当前模式（`上下滚动 / 左右平移 / 覆盖 / 渐变 / 仿真卷曲`；仅 EPUB/MOBI/AZW3/FB2 等电子书可选；Markdown/TXT/DOCX 固定连续滚动不可选）；点按展开 5 项单选
6. **书签与高亮** —— 副标「12 处」
7. **导出笔记**（🔶 二期；一期置灰或隐藏）

#### 3.7.4 点击分区与手势

| 手势 | 分页/电子书翻页模式 | 滚动模式（默认） |
|---|---|---|
| 单击中间 60% | 呼出/收起 chrome | 呼出/收起 chrome |
| 单击左 20% / 右 20% | 上一页 / 下一页（按当前翻页方式播放：平移/覆盖/渐变/仿真卷曲；可关，对应「两侧边距翻页」） | 上一屏 / 下一屏（按可视高度 85% 平滑滚动）；可在 Aa「更多排版」关闭；Markdown 仅上下滚动 |
| 左右滑动 | 跟手翻页（平移 / 覆盖 / 渐变 / 仿真卷曲；由引擎分页器 + 原生/Canvas 卷曲渲染，不截图翻页） | 横向不翻页（留给预测性返回） |
| 长按 | 选词 → `onSelection` → 原生胶囊菜单 | 同左 |
| 双指缩放 | 仅 PDF 原版/扫描页（`supportZoom`）；EPUB 禁止（字号由 Aa 控制） | EPUB 禁止；Markdown 禁止（字号由 Aa 控制） |

**阅读模式铁律（用户 2026-12-20 拍板）**

1. **Markdown（含 `.md` / `.markdown` / 长文 `.html`）强制「纯上下连续滚动」**：严厉禁止对 Markdown 做强制横向分页。体验像浏览高质量现代网页——顺滑上下滑（`scroll-behavior` 原生、`overscroll-behavior: none`、`content-visibility: auto`）；保留：精确滚动进度持久化（`scrollRatio` + 最近标题锚点）、标题大纲抽屉、代码块横向滚动与一键复制、精致表格（V 0.5 分割线、无圆角容器、横向可滑）、`<a>` 外链弹 `mochi-compose` 官方 Safari 级浏览器 Sheet（§6.7）、`Pele` Mermaid SVG 单击→原生全屏无损缩放灯箱（§3.12）。长文 HTML 走迷你应用容器时同样固定上下滚动（不开分页）。
2. **EPUB / 电子书翻页（含仿真卷曲）**：提供 5 种模式——**上下滚动**、**左右平移**（slide）、**覆盖**（cover）、**渐变**（fade）、**仿真卷曲（Paper Curl）**。仿真卷曲**合规复用/改编 `huangder/Lumi_Books`（Apache License 2.0）的独立解析纸张卷曲渲染器**（保留 Apache 2.0 NOTICE 与源文件署名，不修改许可证文字），直接使用其解析弯曲曲面与跟手交互，**无需从零手搞数学曲面**；实现方式：分页模式下捕获当前页/下一页位图（WebView 分页快照缓存 ≤ 2 张，长边 ≤ 屏高×1.5）→ 由卷曲渲染器（适配 TS Canvas 或原生 Canvas 层）跟手绘制 → 松手过阀值提交引擎翻页并丢弃位图。低端机 / 省电 / `LocalMochiReduceMotion` 时自动降级为「渐变」，设置页允许用户手动选。切模式保持当前进度（CFI/percent）。

#### 3.7.5 `Aa` 外观与排版 Sheet（`MochiSheet`）

顶部 G2 大圆角、贴底两角方、居中抓手；`MochiSheetHeader`（左 32dp 圆形 `×` + 标题「外观与排版」17sp Semibold，同心内缩 `max(12dp, topRadius − 22dp)`）；内容包在 `MochiSheetContent`。从上到下：

0. **排版模式分段（EPUB/MOBI 等流式格式显示）**（`MochiSegmentedControl`）：**`书版原排版`（默认）｜`阅读器重排`**；切换即调 bridge `setLayoutMode({ mode: 'original' | 'reflow' })`，保持当前阅读位置（CFI 映射），重排后呼出一次轻提示「已切换为阅读器重排」/「已恢复书版原排版」。PDF 不显示此段（其切换在阅读器顶部胶囊，见 §3.7.8）
1. **分段行**（`MochiSegmentedControl`）：`A  A`（字号小/大）｜`翻页方式`（下拉/循环，仅电子书可用）｜`浅色 / 深色 / 跟随系统`
2. **亮度滑杆**（`MochiSlider`）：左小太阳/右大太阳 16dp；轨道 4dp；拇指 28dp 白色圆片 + 轻阴影；只调当前窗口亮度（`Window.attributes.screenBrightness`，退出恢复），不申请系统写设置权限
3. **主题色板**（2×2 四卡，`MochiRoundedRectangle` 14dp）：**晨白** `#FFFFFF`、**冷灰** `#F2F2F7`、**深石墨** `#1C1C1E`（🔶）、**OLED 纯黑** `#000000`；每格中部真实 `Aa` 大预览（正文衬线 28sp）+ 底部 13sp 名称；选中态 **2.5dp 黑描边**（暗色主题下 2.5dp 白描边），不用彩色环
4. **字体**（`MochiSegmentedControl` 或列表）：`宋体`（Noto Serif SC，默认）/ `黑体`（Noto Sans SC）/ `系统默认`（🔶）；下方 13sp 灰预览「字体的样子 Aa 永」
5. **滑杆组**（`MochiListSliderRow`）：字号 14–24（步进 1，默认 19）、行高 1.5–2.2（步进 0.05，默认 1.7）、页边距 16–40dp（默认 24）、段间距 0–1.5em（默认 0.75）
6. **更多排版**（`MochiListDisclosure` 展开）：两端对齐开关、首行缩进开关（中文默认 2em；英文默认关）、加粗正文开关、焦点模式（🔶）、恢复默认按钮（`MochiButton` tonal 居中小胶囊，不拉满宽）
7. 底部「完成」不需要——实时生效，下滑关闭

**书版原排版下的控件状态（重要）**：第 4、5、6 项（字体、行高、页边距、段间距、对齐、缩进、加粗）**置灰禁用**并在组尾显示 13sp 灰说明「书版原排版保留出版方字体与版式；切到「阅读器重排」可自定义」。**仍然可用**：排版模式切换、字号（此时为**字号缩放比例 80%–160%**，默认 100%，通过 `WebView.settings.textZoom = scale × 100` 等比缩放全部文字）、亮度、主题（安全覆盖背景/文字反色）、翻页方式。PDF「书级重排」模式等同于「阅读器重排」，全部控件可用；PDF「原版」模式仅亮度可用。

**实时联动**：所有改动写入内存 `ReaderStyle` → 通过 bridge `applyStyle(payload)` 节流 16–32ms 推给 WebView；松手后 300ms 写 DataStore（全局默认）+ 本书覆盖（可选）；滑动过程不重建 WebView、不重载书。

#### 3.7.6 目录 / 书签 / 高亮与笔记 Sheet

`MochiSheet`（`Large` 为主，长列表用 `MochiLazySheetScaffold`）；header 左 `×` + 标题（当前 Tab 名）+ 右搜索图标（进入书内搜索）。顶部 `MochiSegmentedControl`：`目录｜书签｜高亮`。

| Tab | 行规格 | 操作 |
|---|---|---|
| 目录 | 章行 44dp：标题 15sp + 右侧页码/百分比 13sp `tertiary`；当前章 15sp Semibold + 右侧蓝色 `checkmark`；子章缩进 16dp；卷/部灰标题 13sp | 点按 → bridge `goTo(locator)`，关闭 Sheet，目标位置蓝闪 1s 淡出（`haptic Confirm`） |
| 书签 | 行 ≥ 64dp：章节名 13sp 灰 + 摘录（该位置前后 ~60 字）15sp 2 行 + 时间 11sp 灰；右侧蓝色书签图标 | 点按跳转；左滑 `MochiSwipeRow` 删除（红） |
| 高亮 | 行 ≥ 72dp：左侧 3dp 高亮色竖条 + 引用文字 15sp 2 行 + 备注 13sp 灰 + 章节/时间 11sp 灰 | 点按跳转并闪显；左滑删除；点备注区进入编辑（`MochiDialog` 带多行输入）|
| 空状态 | `MochiEmptyState`：目录空（「本书没有目录」）；书签空（「还没有书签」+ 一句「阅读时点右上书签即可收藏本页」）；高亮空（「长按正文即可高亮」） | — |

#### 3.7.7 书内搜索

- 呼出 `MochiSheet` 或顶部滑入 `MochiSearchBar`：输入 300ms debounce → bridge `search(query)`（EPUB 用 foliate search；PDF 仅文字型：书级重排检索结构化文本、原版检索文本层；扫描型不可搜；MD/DOCX/TXT 用 DOM 文本）。
- 结果行：章节名 13sp 灰 + 命中片段（命中词蓝底/蓝字）15sp 2 行 + 右侧百分比；最多返回 200 条，超过提示「仅显示前 200 条」。
- 点结果 → `goTo(cfi/page)` → 关闭搜索；上下箭头在结果间跳转（底部小工具条 `MochiSelectionToolbar`）。
- IME：搜索框聚焦时 `imePadding()` 顶起，`MochiSheet` 已修复残留键盘高度（0.5.10+）；系统导航栏与键盘都不遮输入框。

#### 3.7.8 排版模式：EPUB「书版原排版」与 PDF「原版 / 书级重排」

##### A. EPUB / MOBI / AZW3 / FB2：书版原排版（默认）↔ 阅读器重排

| 模式 | 行为 | 保留什么 | 覆盖什么 |
|---|---|---|---|
| **书版原排版（默认）** | foliate-js 按出版方 `opf`/CSS 原样渲染；不注入阅读器排版 CSS，不替换字体族 | 出版方 CSS、嵌入/引用字体、SVG、首字下沉、分栏/艺术字、`noteref` 弹出脚注、目录、书签、高亮、笔记、CFI 进度全保留 | **仅**：① 主题背景（`html/body` 背景 = 画布色）与文字反色（OLED/深石墨下对比度不足的文字改为 `#EDEDED`，保留足够亮的出版方彩色）；② 字号**缩放比例** 80%–160%（`textZoom`）；③ 深色下对图片/SVG 降亮度 `filter: brightness(.84)` 避免白底图刺眼（灯箱内按原亮度查看）；④ 阅读器 chrome |
| **阅读器重排** | 注入 §6.6 阅读 CSS（`!important` 重置出版方排版）+ 内置双轨字体 | 书的结构、图片、脚注、目录 | 字体、字号 14–24、行高、页边距、段距、缩进、对齐、加粗全由读者掌控 |

- 两个模式共享**同一个位置（CFI）、进度、书签、高亮、笔记**；切换时调用 `setLayoutMode` 后按 CFI `goTo` 回原位，不丢进度。
- 呼出态顶部不常驻胶囊；通过右下 `…` 菜单「排版模式」或 Aa 面板第 0 段切换（切换后 1.2s toast 轻提示当前模式）。
- 书版原排版下主题反色必须走「审计脚本」：`onReady` 渲染后扫描 `p, div, span, li, td, th, h1–h6, blockquote, figcaption` 的 `getComputedStyle().color`，与当前画布色计算对比度 < 4.5 时加 `sf-ink-fix` 类改 `#EDEDED`（浅色主题下改 `#000`）；**不修改** `svg` 内部图形与 `img` 像素颜色。
- 借鉴 Lumi_Books「书版排版 / 阅读器排版」与 Apple Books「Original」主题：**默认必须是书版原排版**，让精排 EPUB 的精品排版原样呈现。

##### B. PDF：文字型「书级重排」（默认）↔ 原版画布；扫描/图片型直接原版高清 + 移动适配

- 呼出态顶部中央（状态栏下 8dp）悬浮 `MochiSegmentedControl` 两段，带 `MochiGlass` 材质，**仅文字型 PDF 显示**：**`原版｜书级重排`**（默认 `书级重排`）。扫描/图片型不显示模式切换（没有可重排的文字），只在呼出态底部/顶部显示 13sp 灰字「扫描件 · 原版高清」。
- **原版画布**：PDF.js canvas 逐页懒渲染（可视页 ±1 预取，DPR 上限 2.0，缩放 100%–300%，双指缩放）；文字型用文本层透明覆盖支持选词/高亮/搜索；页间 12dp 冷灰间隔（OLED 8dp `#1C1E1E`）。
- **书级重排（仅文字型，硬指标：与 EPUB 完全一致的书级体验）**：
  1. 结构化管线（详 §6.5.3）：PDF.js Worker 提取文字块 + 坐标/字号层级 → 识别标题/正文/列表 → 去页眉页脚/页码 → 跨页断行合并 → **抽取页面内嵌插图/矢量图并高清化，按原阅读顺序插回正文** → 生成带章节的语义 HTML；
  2. 交给**与 EPUB 完全相同的阅读排版层**：同一套主题（晨白/冷灰/石墨/OLED）、字号 14–24、行高、页边距、宋/黑双体、对齐缩进、长按高亮五色/笔记、书签、目录、书内搜索、弹出预览（脚注/图片卡片）、进度记忆全部通用；
  3. 呼出态同样以四角分工 + 细进度条呈现，Aa 面板全功能可用；
  4. 打开时若尚未预处理，显示 `MochiWavyProgressRing`（「正在解析 PDF 第 12 / 240 页」）边解析边读（先出前几章）；解析结果按「PDF SHA-256 + 算法版本」缓存到 `files/books/{id}/reflow/`，二次打开秒开；
  5. **保底**：识别到公式、多栏表格等低置信度块时，该块以高清裁剪图占位并在块右上角提供 20dp「原版查看」小胶囊 → 点按切回原版画布并定位到该页；随时可一键切回「原版」画布。
- **扫描/图片型 PDF（自动识别：有效字符 < 40 字/页且主体页 ≥ 70%）——直接以原版高清页面打开 + 移动端适配**：
  1. **自适应宽**：默认 fit-width（页面宽 = 屏宽，高按比例）；不要求横屏，竖屏可读；
  2. **可选切白边**：呼出态小胶囊开关「裁剪白边」（每书记忆，默认关）；开启后自动检测页面非背景包围盒（边缘采样最亮色为底、向内找内容 bbox、四周留 2% 余量）并裁剪显示，提升小屏可读面积；
  3. **双指无损缩放 / 双击缩放**：捏合 1×–5×（以手指中心为锚）；缩放过程 GPU 变换跟手，**松手后按新缩放级别重新栅格化当前可视区域**（更高 DPR / 原分辨率瓦片，不是把低清位图硬拉大）确保清晰；双击在 1×↔2.2×（以双击点居中）切换；放大后可惯性拖拽平移（边界回弹）；
  4. **顺滑翻页**：默认横向滑动翻页（follow-the-finger + 弹簧落位，预取 ±1 页）；可选垂直连续滚动；页间 8dp `#1C1E1E`/`#F2F2F7` 缝；
  5. **点击全屏灯箱预览**：单击页面（非双指、非拖拽）→ `media:openLightbox`（`kind:'image'`，当前页高清图，1–8× 捏合、保存 PNG、分享；灯箱内可左右滑切相邻页）；
  6. 页面渲染缓存 `cacheDir/pdf` LRU 200MB；`onTrimMemory` 释放不可见页；大文件（> 100MB）提示「文件较大，已分块加载」。
- **不做 OCR、不接 MinerU、不接任何云端扫描版 PDF 解析**；扫描件不假装可识别文字。
- 切换模式仅文字型可用，按页百分比双向映射。

#### 3.7.9 阅读状态持久化与生命周期

- `onRelocate`（节流 500ms）+ `onPause` / `onStop` / 返回手势提交前 → `progressRepository.save(bookId, locator)` 写 Room；写操作失败不阻断 UI，内存保留最后状态。
- 阅读会话统计：进入阅读页开始计时，每 60s 心跳累加；`onStop` / 退出提交 `reading_sessions`（前台且屏幕亮才计时；静止超过 5 分钟无交互暂停计时，可选开关）。
- 退出阅读器 2s 内释放 WebView（`destroy()` + 从容器移除 + `WebView` 引用置空），更新 `books.lastOpenedAt`。

### 3.8 网页迷你应用容器 Sheet（概览，完整安全设计见第七章）

- **形态**：直接复用 `mochi-compose:0.6.6` 官方内置浏览器 Sheet 的 Safari 级形态（§7.5）：全高 `MochiSheetDetent.Large`；顶圆底方；母页（书架/在读）挂 `Modifier.mochiSheetBackdrop(state)`，展开时缩退到 **0.93×** 并连续插值圆角。
- **两种打开模式（交互分流）**：
  - **全屏沉浸模式（`IMMERSIVE`）**：**含 `manifest.json` 的离线迷你 PWA 默认**。隐藏顶栏/底栏，内容 edge-to-edge 铺满（尊重 `env(safe-area-inset-*)`）；只保留预测性返回 + 轻手势/极简悬浮退出菜单（右下 32dp 半透明玻璃小圆点，3s 无操作淡出；点按展开迷你控制条：`×` 退出 / `↻` 刷新 / `ⓘ` 应用信息 / `…` 更多，更多里可「切到浏览器模式」）。像独立小应用一样使用。
  - **浏览器模式（`BROWSER`）**：**普通本地 `.html` 文章/文档默认**，或用户在 `…` 菜单手动切回时显示顶底栏（下两条）。
  - 每次打开按 `mini_apps.openMode` 读取；用户在 `…` 菜单切换后写库记住。
- **浏览器模式顶栏（56dp 最小高，仅 `BROWSER` 模式显示）**：左 44dp 正圆玻璃 `×`；中 🔒 锁标 + 域名（**`app-{appId}.local`**，或应用名 + 11sp「本地应用」）；右 44dp 正圆玻璃 `↻`；底边 0.5dp 发丝分割线；顶部 2.5dp 加载进度线（页面加载时）。
- **底部双玻璃胶囊（仅 `BROWSER` 模式显示）**（滚动下滑自动收起、上滑/到底展开）：
  - 左胶囊：`‹`（`canGoBack` 可用时高亮，否则灰禁用）+ `›`（`canGoForward`）
  - 右胶囊：`分享/导出`（导出备份或系统分享文本）、`ⓘ 应用信息`、`…`
- **`…` 菜单**（透明磨砂，圆角 20dp，从入口生长）：刷新 / 复制应用标识 / 应用信息 / 清空应用数据 / 导出备份 / 卸载（红）。**不含**「请求桌面网站」「在默认浏览器中打开」（本地虚拟源外部浏览器打不开）。
- **交互**：单指顶部下拉到 `WebView.scrollY == 0` 后继续下拉 → 交回 `MochiSheet` 跟手下移，松手按位移与速度停在半屏或关闭（`Medium+Large` 二段可选；迷你应用默认仅 `Large` 一段，避免误触半屏）。
- **返回**：三层优先级见 §3.11 与 §7.5.4（全屏视频 → 网页历史 `canGoBack()` → `MochiSheet` 预测性缩退关闭）。
- **加载/错误**：首次加载显示 `MochiSkeleton` 或内容区居中花瓣转圈 + 「正在启动应用」；加载失败显示 `MochiEmptyState`「无法打开这个应用」+ 错误码 + 「重试」/「应用信息」。
- **图标色**：`theme-color` / manifest `themeColor` 仅用于顶栏底部 1px 进度线颜色（可选），不把整页染色。

### 3.9 导入中心

- **触发**：书架/在读 `＋` 圆钮、空状态按钮、系统 `ACTION_VIEW` / `ACTION_SEND`、设置页「从备份恢复」以外的所有导入都进同一队列（Room `import_jobs`）。
- **UI**：`MochiSheet`（`Medium` 起，可拉到 `Large`）；header 标题「导入」+ 右全部取消；队列每行：左格式图标/应用图标 40dp + 文件名 15sp（中间省略）+ 类型与大小 13sp 灰 + 右侧状态；运行中行下方一条 4dp 进度（**`MochiWavyProgressBar`** 或线性 `MochiWavyProgressBar` 不确定态）+ 右侧百分比 13sp；成功后行变 `checkmark` 绿并 1.2s 后淡出；失败行红字错误原因 + 「重试」小胶囊。
- **迷你应用导入**：显示两步进度——「校验中」（解析 zip 目录、限额检查，不确定态波浪）→「解压中 x%」（确定态波浪/圆环）；超过限额立即失败并写明「文件数 3,000 超过上限 2,048」等具体原因。
- **重复处理**：对书籍先算 SHA-256，已存在同哈希 → `MochiDialog`：「书房里已有同一本书《X》」：`使用已有`（不重复导入，若新文件是新版本则「替换」）/ `仍然保留两份` / `取消`。迷你应用按 `sourceHash` 或同名 + 版本提示。
- **错误文案**：禁止只显示「导入失败」。固定错误码表（`E_FORMAT`、`E_ENCRYPTED`、`E_DRM`、`E_TOO_MANY_FILES`、`E_TOO_LARGE`、`E_RATIO`、`E_BAD_PATH`、`E_NO_ENTRY`、`E_IO`、`E_OUT_OF_SPACE`…）映射到中文一句话 + 可选「详情」。
- **后台**：解压/哈希用 WorkManager（`expedited` 前台通知可选；文件 < 50MB 直接前景协程，离开页面时转 WorkManager 继续）；通知渠道「导入」低优先级，仅长任务显示进度。

### 3.10 设置 Settings

`MochiLazyCompactTitleScaffold(title = "设置")`（有分组小标题时用紧凑标题）+ `MochiListSection` 分组卡（白底 26dp 圆角，行高 ≥ 52dp，0.5dp 内缩分割线）。

| 分组 | 行 | 说明 |
|---|---|---|
| **外观** | 主题：跟随系统 / 晨白 / 冷灰 / OLED 纯黑 | `MochiListPickerRow` → `MochiWheelPicker` 或 sheet 单选；切换用 `MochiThemeRevealHost` 整体揭示动画 |
| | 默认阅读字体：宋体 / 黑体 | 新建书默认；已有书覆盖在阅读器内单独调 |
| | 字体大小 14–24（默认 19） | 同 Aa |
| | 动效：完整 / 减弱 | 对应 `LocalMochiReduceMotion`，跟随系统减弱动态效果 |
| | 玻璃效果：自动（默认）/ 始终降级 | 自动=按 API 与低电量降级；降级=`rgba(255,255,255,.88)`+发丝线 |
| **阅读** | 翻页方式：上下滚动 / 左右平移 / 覆盖 / 渐变 / 仿真卷曲（仅 EPUB 等电子书） | 全局默认；Markdown/TXT/DOCX 固定连续滚动 |
| | 两侧边距翻页 开关 | 仅电子书分页模式 |
| | 阅读计时 开关 | 控制 `reading_sessions` 记录 |
| **存储与缓存** | 存储空间概览 | 显示圆环小缩略 + 已用；点按 → 统计页存储卡 |
| | 清理阅读缓存 | 清 `cache/reader`、`cache/pdf`，显示释放大小 toast |
| | 清理全部网页数据 | 清所有迷你应用缓存（保留应用本体与 localStorage？→ 弹 Dialog 让选「仅缓存」或「缓存+应用数据」） |
| **导入与备份** | 本地备份导出（.zip） | 生成 `shufang-backup-YYYYMMDD-HHmm.zip` 到 SAF 位置；内容见 §5.6 |
| | 从备份恢复 | 选择备份 zip，校验版本后合并/覆盖（二次确认） |
| | WebDAV 同步（🔶 二期） | 占位行显示「规划中」或隐藏 |
| **隐私** | 本地优先说明 | 静态说明页：零账号、零广告、零分析；列出所有会联网的可选功能 |
| | 权限说明 | 无存储全盘权限；仅 INTERNET（外链/可选同步/WebView）与通知（导入进度） |
| **关于** | 版本 / 构建号 | 连点 5 次开启调试日志（仅 debug） |
| | WebView 内核版本 | 读取 `WebSettings.getDefaultUserAgent()` / `WebViewCompat.getCurrentWebViewPackage()`，低于最低版本（Chrome 105 / 23.x）时显示黄色提示 + 「去更新 WebView」按钮 |
| | 开源许可 | 自动生成列表（mochi-compose Apache-2.0、foliate-js MIT、PDF.js Apache-2.0、marked MIT、Pele MIT、mammoth BSD-2、Lucide ISC、Noto OFL、Literata OFL 等） |

### 3.11 预测性返回手势（Predictive Back）与返回栈总规范

> 用户实测：`mochi-compose` 对预测性返回支持极好、效果震撼。本节为强制规范，所有页面与容器必须遵守。

#### 3.11.1 全局接入

1. `AndroidManifest.xml` 的 `<application>` 上显式声明 **`android:enableOnBackInvokedCallback="true"`**（Android 13+ 生效；targetSdk 36 默认开启也显式写出，便于回看与 lint）。
2. 根 `MochiNavHost` 使用默认 `predictiveBack = LocalMochiPredictiveBack.current`（开启）；**不安装**与 `MochiNavHost` 竞争页面级 `BackHandler`。独立浮层（菜单、对话框、Sheet）按各自返回生命周期先消化返回。
3. 所有 Mochi 转场天然可中断：推送页跟手至宿主宽度 **90%** 后按松手速度继续退出；从来源卡片打开的页面向 `backScale` 缩小并带轻微边缘/垂直跟随，提交时缩回来源卡片，取消时用 `spec.cancel` 弹簧回弹。
4. 三键导航或 `predictiveBack = false`（兼容关闭预测动画）时，仍必须播放提交后的退出转场，不允许「无反应直接闪退」。
5. 自建/派生的迷你应用容器（§7.5，派生自 `MochiBrowserSheet` 0.6.6）保留其 **三层返回优先级**，不额外叠加 `BackHandler`。
6. 阅读器内的浮层（`MochiSheet`、`MochiDropdown`、`MochiDialog`、选区胶囊、脚注卡）各自接管返回：先关浮层，不退出阅读器。

#### 3.11.2 返回优先级（从高到低）

| 优先级 | 现场 | 返回动作 | 预测性预览 |
|---|---|---|---|
| 1 | `MochiDialog` / `MochiConfirmationDialog` 打开 | 关闭对话框（等同取消） | 对话框淡出，不发生页面退场 |
| 2 | 选区胶囊 / 脚注卡 / 更多菜单（`MochiDropdown`）/ Toast 可撤销 | 关闭最上层浮层 | 无页面位移 |
| 3 | 阅读器内 `Aa` / 目录 / 书签与高亮 / 书内搜索 Sheet 打开 | 关闭 Sheet | Sheet 跟手下滑 / 缩退，页面不退出 |
| 4 | 批量选择模式 / 搜索页有输入焦点 | 先退出选择模式 / 先收键盘，再退搜索页 | 对应页面元素跟手 |
| 5 | **网页迷你应用容器**：HTML5 全屏视频中 | 先退出全屏视频，恢复网页滚动位置 | 视频容器退出 |
| 6 | **网页迷你应用容器**：`WebView.canGoBack() == true`（含 SPA `pushState`/`replaceState` 历史） | **优先网页后退 `goBack()`**，不动 Sheet | 网页内容跟手右滑预览上一页（Mochi 浏览器实现） |
| 7 | **网页迷你应用容器**：已在初始历史条目（`canGoBack() == false`） | 触发 `MochiSheet` 预测性缩退/下滑关闭：跟手向 **90%** 缩放（或下移），松手提交关闭；取消弹簧回弹；关闭动画结束后才卸载 WebView | 整张 Sheet 缩退，背后母页放大回 1.0 |
| 8 | **阅读器正文**（无任何浮层） | 预测性跟手退回来源页（书架/在读/搜索）：从封面 morph 收回或侧推返回；同时在**手势开始即同步 flush 阅读进度**（`progressRepository.saveNow()`），并把当前阅读会话时长落库 | 页面跟手缩退回封面/来源卡片；取消回弹 |
| 9 | 子路由页（搜索、设置子页、书籍详情等） | `nav.pop()` 回上一页；共享工具栏控件随页面配对 morph 回位 | 跟手侧推 / 卡片收回 |
| 10 | 根 Tab 页（在读/书架/统计/设置）且当前不是「在读」Tab | 先切回「在读」Tab（不退出 App） | 轻量交叉淡出 |
| 11 | 「在读」根页 | 交还系统（回桌面）；Android 14+ 预览桌面 | 系统桌面预览 |

#### 3.11.3 阅读器返回的进度一致性（硬要求）

- 进入返回手势（`PredictiveBackHandler` 的 `onStart` / Mochi 页面跟手开始）→ 立即把 `ReaderViewModel` 当前 `locator/percent` 写入 Room（`Dispatchers.IO`，用 `NonCancellable` + `runBlocking` 上限 50ms 的快速路径，或先写 DataStore 临时快照再异步落 Room）；取消手势不重复写。
- 退出提交后更新 `books.lastOpenedAt` 与 `reading_progress.updatedAt`；重新进入必须先恢复「手势开始时」的位置，而非旧值。
- 自动化测试：`adb shell input keyevent KEYCODE_BACK` 与手势注入各测一遍；杀进程后重进，进度误差 ≤ 0.1%。

#### 3.11.4 验收要点

- [ ] `<application android:enableOnBackInvokedCallback="true">` 已在 Manifest 中。
- [ ] Android 13/14/15/16 真机（或模拟器）开启手势导航：打开阅读器跟手缩退回书架、取消回弹；取消后进度不丢；提交后进度已落库。
- [ ] 迷你应用内点击两个链接后返回：第一次返回网页后退，第二次返回网页后退，第三次才缩退关闭 Sheet；取消缩退时停在原页面。
- [ ] Aa Sheet、目录 Sheet、`…` 菜单、删除确认框、脚注卡打开时按返回，只关闭最上层浮层。
- [ ] 三键导航模式下返回仍走相同优先级、转场正常无闪烁。
- [ ] 无任何页面出现「按返回直接退出 App」或「双返回栈同时弹两次」。

### 3.12 全屏媒体 / 图表 / SVG 灯箱预览器（强制标配）

> 用户反馈：「你这个 Mermaid 在手机这么小的一个屏幕内，居然不搞个点击放大的动作。它不就是渲染成 SVG 了吗？……弄个专门的点开预览功能吧。」——**凡是正文里的 SVG / 图片，单击即全屏灯箱；严禁把复杂 Mermaid 图表死嵌在窄屏卡片里只靠 `+` / `−` 小按钮苟且缩放而不给全屏预览入口。**

#### 3.12.1 覆盖对象与触发入口

| 对象 | 触发 | 发给原生的内容 |
|---|---|---|
| **Markdown 的 Pele（Mermaid）流程图 SVG** | WebView 内**单击任意 Pele 输出的 `<svg>`**（根节点由引擎打 `data-pele-svg` 标记） | bridge 事件 `media:openLightbox`，`kind: "svg"`，`svg` 原文（序列化后 ≤ 512KB），`title`（图所在章节 + 序号），`anchor`（当前滚动锚点） |
| **EPUB 插图**（`<img>` / 内联 `<svg>` / `<image>`） | 单击图片（不含被 `<a>` 包裹的链接图片；链接由链接逻辑处理） | `kind: "image"`，`src`（虚拟源内 `https://reader.local/books/{id}/…` 安全相对引用，不传 `file://`），`alt`/`figcaption` 作 `title` |
| **Markdown / DOCX / TXT 内嵌图片与 SVG** | 同上 | 同上 |
| PDF 原版（文字型）/ 扫描页 | 文字型：文本层选词；**扫描/图片型：单击页面**（非拖拽/非双指） | 扫描页：`kind: "image"`，当前页高清渲染引用 + 页码 + 标题；文字型原版：双击缩放，不接灯箱 |
| **网页迷你应用** | 不接（容器自有交互） | — |

- 单击与「呼出 chrome」的区分：点击命中 `img`/`svg` 时消费事件（不触发 `onTap('center')`）；长按 SVG/图片仍可进入系统选词/复制（不冲突）。
- 视觉提示：图片与 Pele SVG 外框**不加**常驻按钮；首次渲染 Pele 图时在图右下角淡入 1.2s 的 16dp 极简 `maximize-2` 角标（一次性提示后可点），不改变卡片圆角与留白。
- 禁止：在正文卡内放 `+` / `−` 浮动缩放按钮把大图硬塞进窄屏；图表宽度超过正文宽度时按比例缩到 100% 宽（`max-width:100%`），由灯箱负责看清细节。

#### 3.12.2 原生全屏灯箱（Jetpack Compose，非 WebView）

- **宿主**：Compose 全屏覆盖层（`Dialog`/`Box` 顶层，`MochiNavHost` 之外的全屏 `MochiDialog` 同源容器），不新开 Activity；背景色：随当前阅读主题 `bgCanvas`（OLED 纯黑 `#000000` / 晨白 `#FFFFFF` / 冷灰 `#F2F2F7`），四周内容隐藏；进入/退出 260ms `MochiSprings` 淡入 + 缩放（0.92→1.0）。
- **矢量 SVG 无损缩放**：优先原生矢量渲染（把 SVG 字符串经 `androidsvg` 或 `Coil` SVG 解码为 `Picture`/`ImageVector`；失败时回退 WebView 离屏渲染或直接显示引擎已渲染的位图降级）。缩放范围 **1×–8×**，双指捏合（follow-the-finger，中心点锚定）、惯性拖拽（fling + 边界回弹）、双击在「适应屏幕 ↔ 2.5× 双击点」间切换、长按不触发菜单。
- **图片**：Coil 加载虚拟源资源（带 `WebViewAssetLoader` 对应文件或内存中已捕获的 data URL），同样 1×–8× 捏合 + 惯性拖拽 + 双击缩放。
- **横向切换**：若当前章节/文档有多张可预览媒体，左右滑（`HorizontalPager`）在当前图与相邻图之间切换，底部小圆点 `MochiPageControl` 指示；单图时无圆点。
- **顶部栏**：左上 44dp 正圆玻璃 `×`（关闭并回到原滚动位）；中间 13sp `onSurfaceVariant` 标题（如「架构流程图 · 2/3」）；无其他按钮。
- **右下角精简操作**（竖排 44dp 正圆玻璃按钮，距安全区 12dp；三项）：
  1. **保存高清 PNG** —— 按 3× 或 ≥ 2048px 长边渲染为 PNG，写入 `MediaStore.Pictures/随身书房`（`minSdk 34` 起统一走 MediaStore，免存储权限）；成功后 Toast「已保存到相册」
  2. **分享** —— 「分享原 SVG」优先（FileProvider 临时授权 `.svg`，MIME `image/svg+xml`）；位图/EPUB 插图分享原图文件（`image/png|jpeg`）；走系统 Sharesheet（`MochiShareSheet` 可选）
  3. **适应屏幕** —— 复位缩放与位移到 fit-center（`1×`），图标 `scan` / `minimize-2`
- **预测性返回**：灯箱层注册返回回调——**预测性返回收起灯箱**（跟手下移/缩小 + 背景淡出，取消回弹，提交后关闭并恢复阅读器滚动锚点，不退出阅读器、不触发页面返回）。命中灯箱时返回优先级高于阅读器（§3.11.2 优先级 2 的「浮层」一类）。
- **无障碍**：`contentDescription = "架构流程图，可双指缩放，8 倍以内失真小"`；操作按钮中文标签；`LocalMochiReduceMotion` 下只做淡入淡出。

#### 3.12.3 验收要点

- [ ] Markdown 中 Pele 流程图单击 → 原生全屏灯箱打开（非 WebView 内弹层），图完整适应屏幕，清晰无锯齿。
- [ ] 双指捏合 1×–8× 跟手、不跳变；拖拽有惯性且不出界；双击放大再双击复位。
- [ ] 多图横向切换流畅（120Hz）；关闭后阅读位置与滚动锚点不变。
- [ ] 「保存高清 PNG」在 Android 10+ 无需存储权限即写入相册；「分享原 SVG」可用；「适应屏幕」复位。
- [ ] 预测性返回能跟手收起灯箱，取消回弹；灯箱关闭后继续按返回才作用到阅读器。
- [ ] 屏幕宽度 360dp 下正文内图/流程图完整显示不被裁切，且**没有任何** `+` / `−` 小按钮替代全屏入口。

### 3.13 SAF 授权目录直读（继承并扩展 Lumi_Books）

> 用户不想「为了看书/看笔记再复制一份」——直接把 Obsidian Vault、电子书文件夹、网页迷你应用目录授权给书房，**原位直读、变更自动刷新、Markdown 可原位写回**。

#### 3.13.1 授权与索引

- **入口**：设置 →「书库与授权目录」→「添加文件夹」→ 系统 SAF `ACTION_OPEN_DOCUMENT_TREE`（`takePersistableUriPermission` 持久化读写权限）；或首页/书架 `＋` 导入菜单里选「授权文件夹（免复制）」。
- **支持直读格式**：`EPUB`、`PDF`、`Markdown(.md/.markdown)`、`DOCX`、`TXT`、`HTML/.htm`、`.zip`（网页迷你应用）；其余文件忽略。
- **免复制**：书库项标记「本地授权目录」小字；`BookEntity.sourceUri/sourceParentUri/sourceDocumentKey/sourceLastModified/sourceDisplayName/sourceSha256`（上游已有）直接记录树 URI 与文档 ID；阅读时经 `ContentResolver` 流式读。**只有封面缓存与必要变换（如 UTF-8 转码、PDF 重排缓存）落私有缓存**，原文件不拷。
- **书架展示**：授权目录来源的书籍/应用与导入副本同架；封面下副行可多一个「本机」弱标识（13sp `tertiary`，不是彩色角标），不再堆其他徽章。
- **变更监听与自动刷新索引**：
  1. `ContentResolver.registerContentObserver(treeUri, true, observer)`（API 26+ 对文档树通知；部分文件提供商不回调时兼顾下述轮询）；
  2. `ON_RESUME` + 700ms debounce 增量扫描（按 `lastModified + size` 变化）；
  3. 每日一次 WorkManager 增量扫描（可选，仅充电时）；
  4. 扫描结果：新增文件 → 入索引；删除 → `isMissing=true`（灰显、可「移除记录」）；修改 → 更新 `sourceLastModified/sha`，失效封面/目录/重排缓存；HTML/.zip 迷你应用源变化 → 标记 `needsReimport`（首次打开时从原 URI 重新校验解压，**保留同 appId 与 localStorage**）。
- **权限撤回/拔卡/目录移除**：捕获 `SecurityException`，项变 `isMissing` 并给一行提示「授权已失效，重新授权后恢复」；设置里可移除授权目录（只删索引，不动原文件）。
- **隐私边界**：只读取用户亲手授权的目录树；不申请 `MANAGE_EXTERNAL_STORAGE`；不上传任何内容。

#### 3.13.2 已授权 Markdown 的原位回写（安全链）

只有「授权目录内的 `.md/.markdown` 原文件」且授权可写时才允许原位写回；私有副本/导入副本可编辑但只能「另存副本/导出」。回写四道锁：

1. **自动草稿（防丢）**：编辑器内每次变更后 2s debounce（或每 5s）把全文写入 `files/md_drafts/{docKey}.draft`（带 `baseSha256`、`savedAt`、`sourceUri`）；返回/切后台/杀进程都不丢。重开时若草稿存在：`baseSha` 与当前源文件一致 → 提示「恢复上次未保存的草稿？」（恢复/丢弃）；不一致 → 进入冲突流程。
2. **写前原子备份**：用户点保存 → 先读原文件全量字节并算 `baseSha256` → 原文件写入 `files/md_backups/{docKey}/{yyyyMMdd-HHmmss}.md`（保留最近 10 份，最多 20MB）；同时尝试在同目录通过 SAF `createDocument` 生成一个临时备份 `name.shufang-bak`（失败不阻断，私有备份必成功）。
3. **冲突检测**：重新读取源文件当前 `lastModified/sha256` 与 `baseSha256` 对比；若外部已修改（例如 Obsidian/同步盘刚写入）→ `MochiDialog`：「文件已在别处被修改」：`用我的版本覆盖`（先做备份）/ `放弃我的修改` / `另存副本`（不碰原文件）。
4. **安全写回 + 校验**：新内容转 UTF-8（保留原换行风格 CRLF/LF），写入私有临时文件并 fsync → `ContentResolver.openOutputStream(uri, "wt")` 覆盖原文档（部分提供商支持 `openFileDescriptor(uri, "rwt")` 则用 fd）→ 写完后重新打开读取：字节数一致且 `sha256(新) == sha256(临时文件)` → 成功：清草稿、保留备份索引、toast「已保存」；失败或校验不符 → **立即从私有备份回写恢复**，保留草稿并提示「保存失败，已恢复原文件，草稿已保留」。
5. 保存成功后刷新书架/阅读器缓存（阅读器重新载入新内容并保持 `scrollRatio`）；`baseSha256` 更新为新哈希，连续编辑第二次保存基于新哈希。

#### 3.13.3 验收要点

- [ ] 授权一个含 EPUB/PDF/MD/DOCX/TXT/HTML/.zip 的目录；全部出现在书架/应用列表，`files/books/` 下**不产生副本**（可看目录大小验证）；断网可读。
- [ ] 用文件管理器在授权目录新增/删除/修改文件，回到 App（或等待 ≤ 2s）索引自动刷新，`isMissing`/新封面/新进度正确。
- [ ] 授权目录内 Markdown 在 App 内修改并保存后，用外部 Obsidian/文本编辑器打开原文件内容一致；原 URI 未变。
- [ ] 编辑中断（杀进程/返回）后重开，草稿恢复且写前冲突提示正常；外部同时修改时出现冲突三选一。
- [ ] 写回失败模拟（模拟存储拒绝/中途取消）：原文件能从私有备份自动恢复，无损坏。
- [ ] 撤回授权后，相关条目变 `isMissing` 且不崩溃；移除授权目录不动原文件。

### 3.14 内置轻量 Web Markdown 编辑器（阅读 → 编辑 → 预览 → 写回 闭环）

> 只在需要改字的时候出现：阅读页里点「编辑」即进入，不另起 App 打断上下文；同一套 KaTeX / Pele / highlight.js / DOMPurify 渲染，所见即所得与阅读视图一致。

#### 3.14.1 入口与适用文件

| 来源 | 是否可编辑 | 保存行为 |
|---|---|---|
| SAF 授权目录内的 `.md/.markdown`（授权可写） | ✅ | 原位写回原文件（§3.13.2 四道锁） |
| 私有副本（导入或备份恢复的 `.md`） | ✅ | 保存回私有文件 + 私有备份；可「导出为 .md」到 SAF |
| 其他格式（EPUB/PDF/DOCX/TXT/HTML/迷你应用） | ⛔ | 不显示「编辑」入口 |

- **入口**：阅读器呼出态右下 `…` 菜单首项 **「编辑」**（手写笔图标，仅 Markdown 显示；也可在呼出态左下返回键上方出现 44dp 圆形玻璃「编辑」小钮）；title 显示文件名 + 「已保存/未保存」11sp 状态。
- **页面形态**：同一 Reader WebView 内切换到 `https://reader.local/editor/index.html`（不新开 Activity；ReaderViewModel 暂存 `scrollRatio/anchor`）；顶部原生条（56dp，`MochiToolbar` 风格）：左 `×`（返回阅读，若有未保存变更弹「保存 / 不保存 / 取消」）、中文件名 + 状态点、右「预览切换」（分屏预览 / 仅编辑 / 仅预览）与「保存」主按钮（`MochiButton` 小胶囊，仅 dirty 时启用）。
- **移动端精简工具栏**（编辑器内底部，随键盘上浮；高 44dp，图标 22dp 线性 Lucide）：`H1/H2`、`B`、`I`、`S`、`列表 / 任务 / 引用`、`代码`、`链接`、`表格`、`公式`、`图`（Mermaid 插入模板）、`撤销 / 重做`；右侧 `…` 展开更多（脚注、分割线、Callout 模板）。按钮只插入/包裹 Markdown 语法，不造富文本模型。

#### 3.14.2 编辑器选型与主题

- **选型（M0 Spike 2 选 1，均宽松许可证、纯离线打包进 `assets/editor/`）**：
  - 首选：**`cherry-markdown`**（腾讯开源，Apache-2.0，TypeScript，自带源码/预览模式与工具栏扩展；体积较大，需裁剪到仅核心编辑 + 移动工具栏 + 关闭其内置 Mermaid/外链 CDN 资源）；
  - 备选：**CodeMirror 6**（MIT，极轻，自建 Markdown 高亮与工具栏；预览仍用我们的 marked+KaTeX+Pele 管线）。
  - 决策标准：600KB 级 18 万字文档打开 ≤ 400ms 可编辑、内存增 ≤ 60MB、离线包 ≤ 800KB。选哪套都在 `NOTICE` 登记许可证。
- **主题**：编辑器区域严格用 §4.1 Token——晨白 `#FFF/#000`、冷灰 `#F2F2F7`、石墨 `#1C1C1E`、OLED `#000/#EDEDED`；代码等宽 `ui-monospace`；工具栏背景纯色 `bgGrouped` + 0.5dp 发丝线（不滥用玻璃）；选中/光标 `accent`。
- **预览**：与阅读器共用 `marked + 脚注扩展 + KaTeX + Pele + highlight.js + DOMPurify`（`window.__md.renderChunk`），**实时预览只重渲染当前视口附近块**（§6.5.2 流式分块），300ms debounce；图表/公式懒水合。

#### 3.14.3 编辑交互与安全

- **输入**：WebView 内 `<textarea>`/contenteditable（由编辑器库管理）；支持外接键盘快捷键（Ctrl/Cmd+S 保存、Ctrl+B/I/E）；中文输入法组合期间不触发重渲染布局抖动。
- **实时字数**：底栏 13sp `tertiary`「1,284 字 · 约 5 分钟读完」（中文按字符、英文按词）；不弹统计卡。
- **草稿**：`editor:autosave` 每 5s（或变更后 2s 空闲）推全文到原生写草稿（§3.13.2 第 1 步）；离开前强制落盘一次。
- **安全**：编辑 WebView 与阅读器同源策略（`reader.local`）、无文件访问权限，读写全部经 bridge 白名单（§6.15）；预览 HTML 每次 DOMPurify 清洗；粘贴内容视为纯文本/原始 Markdown，不执行 HTML；外链点击在预览里走 §6.7（`MochiBrowserSheet`），编辑模式下不自动打开。
- **不做的**：不做 WYSIWYG 富文本、不做图片上传/图床、不做云同步自动提交、不动原文件 front-matter（YAML）的字节顺序（编辑全文原样回写，仅正文改动）。

#### 3.14.4 验收要点

- [ ] 授权目录 Markdown 阅读页点「编辑」→ 进入编辑器，2 屏首屏 ≤ 300ms 可编辑；退出返回阅读保持原滚动位置。
- [ ] 输入 `$E=mc^2$`、`$$\int_0^1 x^2dx$$`、mermaid 代码围栏、代码块、Callout 后实时预览 300ms 内更新；公式/图表/高亮与阅读视图一致。
- [ ] 修改后点保存 → 原文件 URI 不变、外部编辑器打开内容一致、生成私有备份；再次打开无草稿残留提示。
- [ ] 编辑中杀进程 → 重开提示恢复草稿；外部同时修改 → 冲突三选一，选「另存副本」不动原文件。
- [ ] 冷白/OLED 黑两套主题下编辑器、工具栏、预览无刺眼白块/黑块，键盘弹起不遮光标与工具栏。

---

## 4. Design System 与精确 Design Token

> 所有 Token 有来源：`research/ios_readers_ui/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md` §4 原语 7、mochi-compose 真机截图取色、v0.3 冷白定本验收稿。**落地原则**：取色与形状从 `MochiTheme` / `MochiDefaults` 读取，不写散落魔数；连续圆角一律 `MochiRoundedRectangle` / `MochiCapsule` / `MochiConcentric`，**不直接用 `RoundedCornerShape`**（需 `./gradlew lint` 的 `Mochi*` 检查通过）。

### 4.1 四套主题色板（三套必做 + 一套可选）

> 应用界面采用 mochi / iOS 分组风格：**冷灰分组底 + 纯白卡片**（两层冷灰白）；阅读页采用**单层画布**。OLED 下全部真黑。

| Token | 晨白 Daylight（默认） | 冷灰 Cool Gray | 深石墨 Graphite 🔶 | OLED 纯黑（必做） | 用途 / 依据 |
|---|---|---|---|---|---|
| `bgGrouped`（应用页底） | `#F2F2F7` | `#F2F2F7` | `#1C1C1E` | `#000000` | 在读/书架/统计/设置底；iOS 分组底实测 `#F2F2F7`；mochi 示例图取色 |
| `bgCard`（卡片/分组行） | `#FFFFFF` | `#FFFFFF` | `#2C2C2E` | `#1C1C1E` | 两张小卡、图表卡、设置分组卡；Panels/ReadKit 深色实测 `#1C1C1E`–`#1E1E1E` |
| `bgCanvas`（阅读页画布） | `#FFFFFF` | `#F2F2F7` | `#1C1C1E` | `#000000` | Apple Books 阅读页实测 `#FFFFFF`；Matter/Obsidian/Black 实测 `#000000` |
| `surface2`（输入框/行内底） | `#F2F2F7` | `#E5E5EA` | `#3A3A3C` | `#2C2C2E` | 搜索框、分段底、行进度条；iOS systemGray6/gray5 |
| `surface3`（按下态） | `#E5E5EA` | `#D1D1D6` | `#48484A` | `#3A3A3C` | 列表按下、芯片按下 |
| `textPrimary` | `#000000` | `#000000` | `#FFFFFF` | `#FFFFFF`（正文 `#EDEDED`） | 标题/正文；OLED 正文略降亮不刺眼 |
| `textSecondary` | `#6C6C70` | `#6C6C70` | `#AEAEB2` | `#98989D` | 关键副信息（作者、章节、说明）；iOS secondaryLabel |
| `textTertiary` | `#8E8E93` | `#8E8E93` | `#8E8E93` | `#8E8E93` | 弱信息（封面进度、时间戳、11sp 页码） |
| `separator` | `#E5E5EA` / `rgba(60,60,67,.29)` | `#D1D1D6` | `#38383A` | `#38383A` | 列表内缩分割线、顶栏发丝线 |
| `accent` | `#007AFF` | `#007AFF` | `#0A84FF` | `#0A84FF` | 链接、选区、进度指针、主强调；iOS systemBlue |
| `accentSoft` | `#E5F1FF` | `#E5F1FF` | `#0A2540` | `rgba(10,132,255,.22)` | 蓝色浅底（进度气泡底、当前章高亮底） |
| `danger` | `#FF3B30` | `#FF3B30` | `#FF453A` | `#FF453A` | 删除、错误、试读胶囊（Apple 实测约 `#E83838`） |
| `success` | `#34C759` | `#34C759` | `#30D158` | `#30D158` | 成功勾、已读圆点 |
| `warning` | `#FF9500` | `#FF9500` | `#FF9F0A` | `#FF9F0A` | 版本过低提示、扫描件提示 |
| `hlYellow` | `#F8E8A0` | `#F8E8A0` | `#6E6230` | `rgba(248,232,160,.32)` | 默认高亮色（Readest 实测 `#F8E8A0`） |
| `hlGreen` | `#C9E9C0` | `#C9E9C0` | `#3D5A38` | `rgba(201,233,192,.30)` | 高亮 2 |
| `hlBlue` | `#BFD9FF` | `#BFD9FF` | `#2E4B73` | `rgba(191,217,255,.30)` | 高亮 3 |
| `hlPink` | `#F8C8DC` | `#F8C8DC` | `#6B3E50` | `rgba(248,200,220,.30)` | 高亮 4 |
| `hlPurple` | `#DCC8FF` | `#DCC8FF` | `#4C3D6B` | `rgba(220,200,255,.30)` | 高亮 5 |
| `selection` | `rgba(0,122,255,.22)` | 同左 | `rgba(10,132,255,.30)` | `rgba(10,132,255,.36)` | 文本选区 |
| `glassBar` | `rgba(255,255,255,.72)` + 背景模糊 24dp | 同左 | `rgba(44,44,46,.72)` | `rgba(28,28,30,.66)` | **仅悬浮控件层**；由 `MochiGlass` 生成 |
| `glassStroke` | `rgba(255,255,255,.60)` 0.5dp 高光 | 同左 | `rgba(255,255,255,.14)` | `rgba(255,255,255,.10)` | 玻璃外圈发丝线 |
| `glassFallback` | `rgba(255,255,255,.88)` + `0.5dp rgba(0,0,0,.06)` | 同左 | `rgba(44,44,46,.92)` | `rgba(28,28,30,.88)` + `rgba(255,255,255,.08)` | 降级/低端机材质 |
| `sheetBg` | `#F7F7FA` | `#F2F2F7` | `#1C1C1E` | `#1C1C1E` | 底部 Sheet 面；Apple Books 面板实测 |
| `scrim` | `rgba(0,0,0,.40)` | 同左 | `rgba(0,0,0,.55)` | `rgba(0,0,0,.60)` | Sheet 背后压暗 |
| `selectedStroke` | `#000000` 2.5dp | 同左 | `#FFFFFF` 2.5dp | `#FFFFFF` 2.5dp | 主题小卡选中描边（不用彩色环） |
| `skeletonBase` | `#E8E8ED` | `#E1E1E6` | `#3A3A3C` | `#242426` | `MochiSkeleton` 底 |
| `chart1..5` | `#007AFF` / `#5856D6` / `#8E8E93` / `#64D2FF` / `#FF9F0A` | 同左 | 同左 | 同左（圆环/堆叠在深色自动加亮或沿用） | 图表主色，见 §8.4；与 mochi 图表截图取色一致（蓝/靛紫/灰/浅蓝） |

**Mochi 主题映射（硬规则）**

- 根入口一次挂载：`mochiEnableEdgeToEdge()` → `MochiTheme(colors = …, materials = …)`，iOS 外观经 `mochi-ios` 的 `MochiIosTheme` / `iosMaterials(...)` 启用；**暗色 `pureBlackDark = true`（原生默认 OLED 纯黑）**，若未来暴露关闭开关也固定为开，不允许回退到发灰的 `#1C1C1E` 当阅读底。
- 明暗：`ThemeMode = FOLLOW_SYSTEM | DAYLIGHT | COOL_GRAY | GRAPHITE | OLED`；切换在根上 `animateMochiColorScheme` + `MochiThemeRevealHost`（整体揭示，不在各屏判断）。
- 组内位置、外框、键盘聚焦环用 `MochiConcentric` 从实时间距同心推导（`outer = inner + gap`）。
- 深色切换：全 App 只有一个主题源头；阅读器 WebView 通过 bridge `applyStyle` 同步同样的 `canvas/ink/accent/hl` 值，不维护第二套颜色名。

### 4.2 字体策略与字号阶梯

#### 4.2.1 双轨字体

| 轨道 | 字体 | 来源 | 说明 |
|---|---|---|---|
| **Compose UI（无衬线）** | `Noto Sans SC`（中文）+ 系统英文无衬线（Roboto/SF 风格） | mochi 示例自带子集；或随 `mochi-icons`/系统默认 | `MochiTheme.textStyles` 统一定义；**导航/按钮/设置标签永远无衬线** |
| **阅读正文 · 宋体（默认）** | `Noto Serif SC` Regular 400 + Bold 700（子集 woff2） | `assets/reader/fonts/notoserifsc-400.woff2`（约 4–6MB）、`-700.woff2` | `@font-face` + `font-display: swap`；先渲染系统 `serif` 兜底再切换，避免白屏 |
| **阅读正文 · 黑体** | `Noto Sans SC` Regular 400 + Bold 700（子集 woff2） | `assets/reader/fonts/notosanssc-400/700.woff2` | 用户可在 Aa 切换 |
| **英文 / 西文衬线** | `Literata`（SIL OFL）Regular/Italic/Bold | `assets/reader/fonts/literata-*.woff2`（约 0.6MB） | 英文书默认；不与中文宋体抢字形（`unicode-range`） |
| **标题可选衬线（App 内）** | `Noto Serif SC` | 复用上面 400/700 | 仅「在读」大号日期与当前书名；Library/设置大标题可走无衬线（Mochi default）或衬线，二选一后全 App 统一（建议：**在读日期/书名用衬线，其余大标题无衬线**，保持 iOS 感） |
| **等宽（代码块）** | `JetBrains Mono` / 系统 `monospace` | 不必内置（系统等宽即可） | Markdown 代码块 |

**体积纪律**：只内置 **2 套中文 + 1 套西文** 字体，全部 woff2 子集（GB2312 + 常用标点 + 书名常用字），字体资源总预算 ≤ 12MB；字体许可证（OFL）随「开源许可」页展示。**禁止**同时给 10 个字体选项。

#### 4.2.2 Compose 字号阶梯（`MochiTheme.textStyles`）

| 样式 | 字号 sp | 行高 | 字重 | 字距 | 用途 |
|---|---|---|---|---|---|
| `displayLarge` | 34 | 41 | Bold 700 | −0.4 | 在读大日期 / Library 大标题（衬线可选） |
| `title1` | 28 | 34 | Bold 700 | −0.3 | 应用信息/书详情大标题 |
| `title2` | 22 | 28 | Bold 700 | −0.2 | 「在读」当前书名、大读数 |
| `headline` | 17 | 22 | Semibold 600 | 0 | 列表主标题、Sheet 标题、菜单项 |
| `body` | 17 | 24 | Regular 400 | 0 | UI 正文、搜索输入 |
| `subhead` | 15 | 20 | Regular 400 | 0 | 封面下书名、卡片标题 |
| `footnote` | 13 | 18 | Regular 400 | 0 | 封面副信息、设置副文案、图例 |
| `caption` | 11 | 13 | Regular 400 | 0.1 | 页眉/页码、图表轴刻度、SAMPLE |
| `tab` | 10 | 12 | Medium 500 | 0.1 | TabBar 标签 |
| `reading` | 19（14–24 可调） | ×1.7（1.5–2.2） | Regular/Bold | 0 | **仅 WebView 正文**（CSS 变量注入） |

#### 4.2.3 阅读排版变量（CSS 端，和 Compose 一一对应）

| CSS 变量 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `--fs` | `19px` | 14–24 | 由 Aa 面板注入；CSS px ≈ sp 数值（WebView 保持 `textZoom = 100`，系统 fontScale 以 `min(fontScale, 1.3)` 乘入） |
| `--lh` | `1.7` | 1.5–2.2 | 中文默认 1.7（1.65–1.75 区间）；英文 1.55 |
| `--ps` | `0.75em` | 0–1.5em | 段间距 |
| `--margin-x` | `24px` | 16–40 | 左右页边距（dp≈px） |
| `--indent` | `2em`（中文）/ `0`（英文） | 开关 | 首行缩进；`p:first-of-type, h1 + p` 不缩进 |
| `--font-reading` | `"Noto Serif SC", "Literata", serif` | 宋/黑 | 正文 |
| `--font-sans` | `"Noto Sans SC", system-ui, sans-serif` | — | 图注/表头/UI 性质文本（脚注编号等） |
| `--font-mono` | `ui-monospace, "JetBrains Mono", monospace` | — | 代码块 |
| `text-align` | `justify`（中文）/ `left`（英文） | 开关 | 两端对齐可关 |
| 字重 | 正文 400；强调 700 只加粗不变色 | — | 不用 300 细体（Android 发虚） |

### 4.3 间距刻度

| 名称 | 值 | 用途 |
|---|---|---|
| `xs` | 4dp | 图标与文字间距、徽标内边距 |
| `sm` | 8dp | 行内元素间距、标题下间距 |
| `md` | 12dp | 紧凑卡内间距、网格列距（3 列） |
| `rail` | **16dp** | `MochiDefaults.PageHorizontalPadding` 全局水平轨道（Mochi 组件默认） |
| `lg` | 20dp | 封面墙左右边距（档案 Apple Books 实测 20dp；与 16dp 轨道兼容时以 Mochi scaffold 的 16dp 为内容轨，书架网格可额外 `padding(horizontal = 4dp)` 达 20dp） |
| `xl` | 24dp | 卡片内大间距、阅读页边距默认 |
| `section` | **28dp** | `MochiDefaults.SectionSpacing` 分组间 |
| `stage` | 36dp | `MochiDefaults.StageSpacing` 主舞台上下 |
| `sheetTop` | 24dp | Sheet 抓手区 |
| `hit` | **44dp** | 最小命中区（Mochi 按钮默认 44/48dp） |

### 4.4 圆角纪律表（用户点名「别在不该加圆角的地方加圆角」）

| 对象 | 圆角 | 实现 | 说明 |
|---|---|---|---|
| 书封（网格/卡片） | **4dp** | 4dp | 档案 Apple Books 实测 2–4dp（v0.3 为 6px，收紧到 4dp） |
| 迷你应用图标 | **G2 22%**（1:1） | `MochiRoundedRectangle(22% )` | 系统 Squircle 观感 |
| 列表组 / 内容卡 / 图标卡 | **26dp** | `MochiListCard` / `MochiListSection` | Mochi 默认 26dp；不再手写 20/24dp |
| 图表卡 / 大内容卡 | 26dp | `MochiListCard` | 与分组卡同一体系 |
| 内嵌小图/预览图 | 10–14dp | `MochiRoundedRectangle` | 不嵌套圆角 |
| 输入框 / 搜索框 | 10dp | Mochi 自带 | |
| 文本按钮 / 填充按钮 | 10–12dp 或全胶囊 | `MochiButton` 默认 | 同一组按钮形状一致；不一个方一个圆 |
| 圆形图标按钮 | 正圆 | `MochiCapsule` / circular | 44/48dp 正圆 |
| 底部 Sheet | **顶角 = max(物理屏圆角, 32dp) − floatingInset（上限 48dp）；贴底两角 = 0（完全展开时）**；半高浮动时底角随 G2 轮廓 | `MochiSheet` | **顶圆底方、贴边直角**——用户明确要求；绝不四角圆 |
| 菜单 / 下拉 / 弹出层 | 20dp | `MochiDropdown` / `MochiContextMenu` | 从入口生长 |
| 对话框 | Mochi 默认（26dp） | `MochiDialog` | |
| 高亮色点 / 色板 swatch | 色点全圆；色板 14dp | `MochiCapsule` / `MochiRoundedRectangle(14.dp)` | |
| 进度条轨道 / 柱状图柱 | 全圆 / 柱顶 4dp | Mochi 图表默认 | 柱状图柱不画成胶囊 |
| **禁止** | — | — | 表格加圆角；分割线圆角；正文/代码块容器圆角；封面 ≥ 12dp；卡片 ≥ 28dp；嵌套圆角（卡中卡）；给正方形控件乱加圆角；用 `RoundedCornerShape` 绕过 Mochi 连续曲率 |

### 4.5 阴影与 `0.5dp` 内缩分割线

- **阴影白名单（只有这些能投影，且只能用 `MochiTheme.shadows` / `drawMochiShadow`）**：
  1. TabBar 与悬浮导航轨外框
  2. `MochiFloatingActionButton`（若启用）
  3. 菜单 / 弹出层 / 对话框 / Toast / Lens 浮层
  4. 开关、滑块、取色器的拇指
  5. 拖拽排序被拎起的项
  6. （仅此一处内容）在读主屏当前书封：至多 `0 1dp 2dp rgba(0,0,0,.08)` 或极轻冷色投影，单层，不叠
- **明确禁止**：`Modifier.shadow` / `shadowElevation` / 手写阴影数学；卡片、列表行、按钮、分段控件、Tab 选中指示器不加阴影；不加装饰性 0.5/1dp 边框（清单卡与系统自带发丝线除外）。
- **分割线**：列表内 `mochiListDivider(inset = 16.dp)`（左侧内缩对齐文字，0.5dp，`separator`）；顶栏底部 0.5dp 通栏；Sheet 顶部无投影，只用 0.5dp 顶部分割线或表面色差；正文 `<hr>` 1px `currentColor 12%`。

### 4.6 图标规范

- **唯一图标源**：`io.github.feice11:mochi-icons:0.6.6` → `MochiLucideIcon("book-open")`（Outline 为默认，Filled 只用于选中/实心书签）。禁止 Material Icons、手绘 path、emoji 充当图标。
- 画布 24dp，线宽 1.5–1.75dp，圆头圆角；尺寸档：18（行尾更多）/22（菜单行）/24（标准）/28（主操作）；命中区 ≥ 44dp（默认 48，四角阅读器 44，左下返回 48）。

| 语义 | Lucide 名 | 用在 |
|---|---|---|
| 在读 | `book-open` | TabBar |
| 书架 | `library` / `books` | TabBar |
| 统计 | `chart-column` | TabBar |
| 设置 | `settings` | TabBar |
| 搜索 | `search` | 顶部圆钮、搜索框 |
| 导入 | `plus` | 顶部圆钮、空状态 |
| 关闭 | `x` | 呼出左上、Sheet 头、迷你应用顶栏 |
| 刷新 | `refresh-cw` | 迷你应用顶栏 / 菜单 |
| 锁 | `lock` | 虚拟域名地址提示 |
| 后退/前进 | `chevron-left` / `chevron-right` | 迷你应用底栏胶囊 |
| 书签 | `bookmark` | 阅读器右上（选中 Filled 蓝） |
| 返回上一位置 | `undo-2` / `corner-up-left` | 阅读器左下 48dp |
| 更多 | `ellipsis` | 阅读器右下、迷你应用右下、封面行尾 |
| 目录 | `list` / `list-tree` | 菜单、抽屉分段 |
| 字体/排版 | `type` | Aa 菜单、分段 A A |
| 书内搜索 | `search` | 菜单、抽屉头 |
| 高亮/笔记 | `highlighter` / `notebook-pen` | 书签与高亮 |
| 分享/导出 | `share` / `square-arrow-out-up-right` | 迷你应用底栏、导出笔记 |
| 应用信息 | `info` | 迷你应用底栏/菜单 |
| 删除/卸载 | `trash-2` | 菜单红项、确认框 |
| 导入成功/失败 | `check` / `circle-alert` | 导入中心 |
| 月亮/太阳/亮度 | `moon` / `sun` / `sun-medium` | 主题与亮度 |
| 向下/下载 | `arrow-down-to-line` / `download` | 导出/备份 |
| 锁/离线 | `wifi-off` | 应用信息「离线运行」提示 |

### 4.7 动效与触感反馈

| 场景 | 曲线/时长 | 实现 |
|---|---|---|
| Sheet 开合 / Tab 切换 | `spring(dampingRatio = 0.82f, stiffness = 380f)`，可中断 | `MochiSheet` / `MochiTabBar` / `MochiNavHost` 默认 |
| 封面 → 阅读页（source morph） | 大小与圆角 **350ms**、位置 **375ms**，收回轻微回弹 | `mochiNavSource` + `nav.push(route, from = key)`（0.5.10 恢复 0.4.0 弹簧与帧时钟） |
| 普通侧推 push / 返回手势 | 跟手至 90% 宽度，按松手速度提交；取消 `spec.cancel` 弹簧回弹 | `MochiNavHost`（`IosPush` 默认） |
| 菜单/下拉/长按 | 从入口生长，约 **220ms**，可打断；入口不被覆盖时用分离/融球颈动画 | `MochiDropdown` / `MochiContextMenu`（0.5.10） |
| TabBar 滚动收缩 | 200ms 高度 56→44dp，标签淡出；回滚展开 | `MochiTabBar` + `mochiScrollIndicator` |
| 呼出 chrome | 200ms 淡入 / 160ms 淡出 | `AnimatedVisibility` + `MochiSprings` |
| 高亮创建 / 书签 | 300ms 飞入列表（可选）；图标 Filled 切换用 `MochiMorphIcon` | `MochiMorphIcon` |
| 数值变化（统计大读数） | `MochiCounterText` 滚数 | mochi |
| 主题切换 | `MochiThemeRevealHost` 整体揭示 260ms | mochi |
| 内容出现/消失 | `MochiBlurVisibility` / `MochiBlurCrossfade`，不在 `if(loading) Spinner else Content` 硬切 | mochi |
| 减弱动态 | `LocalMochiReduceMotion`（跟随系统「移除动画」/ 设置开关）→ 只保留淡入淡出，不降功能 | mochi |

**触感反馈表**（`HapticFeedbackType` / `View.performHapticFeedback`）

| 事件 | 触感 |
|---|---|
| 呼出/收起阅读 chrome | `TextHandleMove`（轻） |
| 添加书签 / 创建高亮 / 删除确认 | `Confirm` |
| 到达书末 / 首页越界 | `LongPress` 或 `GestureEnd` |
| 长按选词起始 | `TextHandleMove` |
| Sheet detent 落位、Tab 切换 | `ContextClick`（极轻）或不下发 |
| 连续滚动 / 拖动进度条 | **不震动**（除进度条到 0%/100% 边界一次 `GestureEnd`） |

### 4.8 玻璃材质与性能降级矩阵

**允许使用玻璃的地方（全清单，白名单）**：TabBar 外框、悬浮圆形按钮（四角/顶栏圆钮）、菜单/下拉/弹出层、底部 Sheet（顶部玻璃头）、对话框、迷你应用顶栏与底部双胶囊、导入中心头的浮层按钮、Toast。  
**禁止**：列表行、卡片、封面、正文、代码块、图表卡、设置分组卡、大段背景。

**`mochi-compose` 自动分档（每一档功能完整，仅渲染简化）**

| 系统 | 玻璃表面 | 色彩与动效 | 本项目动作 |
|---|---|---|---|
| Android 13+（API 33+） | AGSL 折射与融合（液态玻璃 beta） | 壁纸取色 + 系统模糊 | 默认开启；`MochiIosTheme` 冷白/纯黑，不用壁纸动态色染脏书房 |
| Android 12–12L（API 31–32） | 系统模糊霜面 | 壁纸色 + 系统模糊 | 允许；`legacyFullLiquidGlass` 保持 `false` |
| Android 10–11（API 29–30） | GLSL 模糊霜面 | 种子色板 + GLSL | 允许；`MochiGraphics.glslEnabled = true` |
| Android 14+（API 34+） | AGSL 折射 / 系统模糊（按机型能力分流） | 种子色板 / 壁纸取色 | 当前 `minSdk 34`，已无 Android 8–13 兼容分支 |

**本项目额外降级开关**（一次根上配置，不在各屏 if-else）：
1. 设置「玻璃效果：始终降级」→ `MochiGraphics.glslEnabled = false` 且 materials 用 fallback；老机型用户手动选项。
2. 省电模式 / 低电量（`BatteryManager` < 20% 且非充电）→ 暂停滚动边缘模糊与菜单折射，仅保留系统 blur 或实色。
3. `LocalMochiReduceMotion` → 关闭变形/弹性，留淡入淡出。
4. 性能红线：**同时活跃模糊 surface ≤ 2**；阅读/滚动时控件层自动收起，模糊 surface 归零；**永不**把 `WebView` 放进 `mochiBackdropSource`；含 WebView 的页面 `MochiNavHost(windowGlass = false)` 或 `MochiMaterialsScope(MochiMaterials())`；在启用液态玻璃首次进入时用 `MochiDialog` 告知「液态玻璃会带来额外 GPU 与电量开销」并记住选择（遵循 mochi 接入建议）。
5. `MochiBrowserSheet` / `MochiBrowserView` 自带 Vulkan 安全的离屏快照方案（`isHardwareAccelerated == false` 的 `0.25×` 缩略软件栅格、双缓冲、0ms/帧 CPU 捕获），派生容器必须保留该机制，不得改回硬件 `RenderNode` 捕获。

### 4.9 无障碍（Accessibility）

- 所有可点目标 ≥ 44dp（Mochi 默认 48dp）；图标 `contentDescription` 用中文动宾短语（例：「关闭阅读器」「添加书签」「刷新页面」）。
- 文字放大：Compose `sp` 随系统 `fontScale`；阅读正文 `--fs` 乘 `min(fontScale, 1.3)`；最大字号下检查书架副行不截断成单字、两卡不溢出（两卡在 `fontScale > 1.3` 时纵向堆叠）。
- 对比度：正文 `#000` on `#FFF`、`#EDEDED` on `#000`；`textSecondary #6C6C70` on `#FFF` ≈ 5.3:1；`textTertiary #8E8E93` 仅用于非关键弱信息（进度/时间戳）。
- 语义：书架项 `contentDescription = "《书名》，作者，已读 32%"`；图表 `contentDescription` 提供文字摘要（「本周日均阅读 42 分钟，周六最长 95 分钟」）；迷你应用容器域名带「安全连接，本地应用」说明。
- 键盘/外接：DeX / 外接键盘 Tab 焦点环用 `Modifier.mochiFocusRing`；Esc = 返回。
- 动效减弱：见 §4.8。

### 4.10 根主题接入代码骨架（参考实现，非最终源码）

```kotlin
// 根 Activity：只写一次
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        mochiEnableEdgeToEdge()          // 必须在 super.onCreate 之前
        super.onCreate(savedInstanceState)
        setContent {
            val settings by appSettingsViewModel.themeMode.collectAsStateWithLifecycle()
            AppTheme(mode = settings) {
                ProvideMochiOverscroll {
                    val nav = rememberMochiNavigator(root = "tabs")
                    MochiNavHost(navigator = nav, windowGlass = false) { route ->
                        // windowGlass=false：全 App 绝大多数页面含 WebView，统一关闭窗口级玻璃捕获
                        when {
                            route == "tabs" -> TabsScreen(nav)
                            route == "search" -> SearchScreen(nav)
                            route.startsWith("reader/") -> ReaderScreen(nav, route.removePrefix("reader/"))
                            route.startsWith("settings/") -> SettingsChildScreen(nav, route)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    // mochi-ios：iOS 外观；暗色固定 pureBlackDark = true（真 OLED 黑）
    val ios = MochiIosTheme(
        darkMode = mode.isDark,
        pureBlackDark = true,
        // 自定义 seed：系统蓝 #007AFF；不启用壁纸动态色
    )
    MochiTheme(
        colors = ios.colorScheme(),
        shapes = ios.shapes(),           // G2 连续曲率
        textStyles = ios.textStyles(),   // §4.2.2 阶梯
        materials = iosMaterials(       // 玻璃与回退
            glass = MochiGlassStyle.Regular,
            menu = MochiGlassStyle.Thick,
            blur = mode.glassEnabled,
        ),
        content = content,
    )
}
```

> 具体签名以 0.6.6 文档为准（`docs/guide/ios-theme.md`、`docs/guide/theme.md`、`docs/guide/getting-started.md`）；`mochi-ios` 与主库**必须同版本 0.6.6**。升级时先读 CHANGELOG 的 API stability 说明并跑 `./gradlew lint`。

---

## 5. 技术栈与模块架构（基于 Lumi_Books Apache-2.0 合规二改）

### 5.1 工程原则与代码预算（校准版）

> **UI 极简，工程稳健；不臃肿，也绝不因刻意压行数而牺牲成熟度。**
> 「整体 UI 效果就做 Apple Books 那样子极简的，但是代码量极简，并不代表它一定就是个更成熟的产品。最主要的是做性能优化以及渲染引擎的优化。」

**路线总定位（用户 2026-12-20 最终拍板）**：**基于 `huangder/Lumi_Books`（Apache License 2.0）公开仓做合规二改**，不再从零重写整套业务底座。上游已经验证的 Room/Hilt/DataStore/KeyStore、导入、EPUB 双排版、标注、卷曲翻页、TTS、WebDAV、备份、`:benchmark` 一律复用；本项目只做「换 UI、加三大独家、做减负」。

**代码预算（校准版）**：本项目**自研/改造代码**（新增 + 替换 + 精简 diff；**不含**上游 Lumi_Books 既有源码与第三方依赖源码）以 **约 20,000–40,000 行**（Kotlin 为主 + 少量 TypeScript 引擎胶水）为合理参考区间。**绝不**无意义堆到 10–20 万行或造轮子；也**绝不**硬卡 1 万行而省掉 **WebView 渲染引擎优化（预热池、按需回收、滚动节流、离线缓存、字库注入、大文件分片）、异常处理、安全沙盒、兼容性降级、性能基准（`:benchmark`）与自动化测试**。

| 预算区域（本项目新增/改造） | 预计行数 | 包含内容 | 省钱/复用做法 |
|---|---|---|---|
| **数据层增量**：笔记/进度/书签/阅读记录/字典/标签全部复用上游 | 800–1,500 | 仅 `MiniAppEntity` + `MiniAppJobEntity` + Migration + 对应 DAO + 备份扩展 | 上游 `data/local/**` 原样复用；只加两张表 |
| **上游减负与清理 diff**：删 MinerU/老格式/重玻璃/原生 MD | 500–1,000 | 删除、依赖调整、编译修复 | 以删除为主；旧页面文件整体移除而非改写 |
| **UI 换装（Mochi）**：在读 / 书架 / 搜索 / 统计 / 设置 / 导入中心 / 导航/Tab | 5,500–9,000 | `shufang/design`、`shufang/navigation`、`shufang/feature/**` 的 Compose 页面 + ViewModel 绑定上游仓库 | 全部用 mochi 组件（`MochiTabScaffold`、`MochiLargeTitleScaffold`、`MochiListSection`、`MochiSheet`、`MochiBrowserSheet`、`MochiBarChart/LineChart/SectorChart`、`MochiWavyProgress*`、`MochiSkeleton`、`MochiLucideIcon`），**零自绘基础控件、零自绘图表** |
| **阅读器 Mochi 外壳**：四角 chrome、Aa、目录/书签/高亮、搜索、选区胶囊、脚注卡、PDF 模式胶囊、预测性返回对接 | 2,000–3,500 | `shufang/reader/**`；翻页/卷曲/分页直接接上游 `EpubWebViewReader`、`EpubPageTurnHost`、paper-curl | 卷曲渲染器**直接复用上游**，不自研数学曲面 |
| **最小补丁 ×2**：官方 `MochiBrowserSheet` 加 AssetLoader 钩子（微型应用容器）；上游 Markdown 路由改为 WebView 引擎 | 500–1,000 | 内联官方 `MochiBrowserSheet` 一文件 + 2 个参数；Markdown adapter 接入上游打开路径 | 其余 99% 用官方/上游源码 |
| **新叠加 ①：网页迷你应用与迷你 PWA 沙盒** | 2,500–4,000 | `shufang/miniapp/**`：导入校验、Zip Slip/炸弹防护、PWA manifest 解析、图标封面、容器两种模式（沉浸/浏览器）、应用信息/清数据/导出/卸载、DB 与备份 | 容器外观复用官方 `MochiBrowserSheet`；解压用 JDK `ZipInputStream` + 限额流式写 |
| **新叠加 ②：WebView 阅读引擎胶水（TS/CSS）**：Markdown（marked + KaTeX + Pele + highlight.js + DOMPurify + Callout + 脚注 + 分块流式渲染）、PDF 书级重排、灯箱事件、链接分流、**Web 编辑器宿主** | 4,000–6,800 | `app/src/reader-src/**`（TS）、`assets/reader/**`、`assets/editor/**`（cherry-markdown 或同级）、`shufang/markdown/**` | 库全部直接调用；只写薄适配、分块调度与重排算法；编辑器库离线打包 |
| **新叠加 ③a：原生 Compose 全屏灯箱** | 800–1,400 | SVG/图片 1–8× 捏合、惯性拖拽、双击、横向切换、保存 PNG/分享原 SVG、预测性返回收起 | AndroidSVG + Coil + `detectTransformGestures` |
| **新叠加 ③b：文字型 PDF 书级重排增强（含插图/矢量图提取）** | 1,200–2,200 | 在 Lumi `pdfconversion/`（PDFBox 文本提取）基础上补齐：标题/列表/去页眉脚、跨页合行、图形簇裁剪高清化、语义章节 HTML 缓存、与 EPUB 同层排版 | 复用上游 `PdfTextExtractor`/PDFBox 缓存路径；不重写 PDF 解析 |
| **WebView 宿主与桥接**：预热池、按需回收、AssetLoader、安全配置、`ReaderJsBridge`、崩溃恢复 | 1,500–2,500 | `shufang/web/**` | 单通道 `postMessage` + `invoke` |
| **运行优化与兼容**：滚动节流、字库注入、离线缓存、大文件分片、低端降级 | 800–1,500 | 见 §6.12、§9 | **预算内不能省** |
| **测试与基准**：单测（Zip 安全、PWA 清单、重排分组、定位器、章节正则）+ 仪器测试（导入、沙盒、预测性返回、灯箱）+ `:benchmark` 扩展 | 1,000–2,000 | `app/src/test`、`app/src/androidTest`、`benchmark/` | 复用上游已有测试基础设施与 Baseline Profile |
| **合计（合理区间）** | **≈ 21,100–36,400 → 锚定 20k–40k** | 精干、可维护的成熟成品规模 | — |

**反过度工程化规则（写进 Code Review Checklist）**

1. **上游已有的，绝不重写**：Room/DAO/迁移、Hilt、DataStore、KeyStore、导入管线、授权目录、EPUB 双排版、标注/书签/笔记/摘录卡片、paper-curl、TTS、WebDAV、ZIP 备份、`subsampling-scale-image-view`、`:benchmark`——直接复用；改造只发生在接口接缝处。
2. **能直接调 mochi-compose:0.6.6 的，绝不自绘**：导航、TabBar、Sheet、内嵌浏览器、图表、加载、骨架、主题、列表、对话框、菜单、分段、开关、滑杆、搜索栏、图标——一律用库组件。只有 Mochi 没有的（阅读四角 chrome、灯箱、迷你应用安全钩子）才写自研。
3. **能用成熟开源库的，绝不重写**：`foliate-js` / `PDF.js` / `marked` + `obsidianmd/pele` / `KaTeX` / `highlight.js` / `DOMPurify` / `mammoth.js` / AndroidSVG。**不自研排版引擎、不自研 PDF 解析、不自研图表、不自研 blur/glass、不自研沙盒容器外观、不自研卷曲数学**。
4. **单模块 + 上游已有 `:benchmark`**：业务代码全部留在上游 `:app` 模块内（新增包 `com.huangder.lumibooks.shufang.*`）；**不再拆十几个模块**；`:benchmark` 沿用上游模块并补充新场景。
5. **不造抽象**：不为「将来可能换实现」写接口；不写通用 `BaseViewModel`/万能 `Result` 包装；不造事件总线（用 `Flow`）。
6. **减负优先**：能删的旧代码不改造（MinerU、重玻璃、老格式转换、原生 Markdown 渲染、旧皮肤）；删掉依赖后同步清理未用资源与 ProGuard 规则。
7. **编译与 lint 门槛**：`./gradlew lint` 必须通过 `mochi-compose` 自带的 `Mochi*` Lint；上游已有单元/仪器测试必须全绿。
8. **省下的行数花在哪里**：WebView 预热池与回收、滚动节流、离线缓存与字库注入、大文件分片、异常处理与自恢复、安全沙盒、版本兼容降级、`:benchmark` 性能基线、自动化测试。**一分不能省。**

### 5.2 技术栈清单（上游基线 + 本项目增量）

> 上游快照（2026-12-20，`huangder/Lumi_Books@main`）：`compileSdk/targetSdk 37`、`minSdk 26`、Compose BOM `2026.06.01`、Room `2.8.4`、Hilt `2.58`、DataStore `1.1.1`、androidx.webkit `1.16.0`、WorkManager `2.10.0`、PDFBox-Android `2.0.27.0`、Coil `2.7.0`、AndroidSVG `1.4`、profileinstaller `1.4.0`、OkHttp `4.12.0`、Jsoup `1.22.2`、re2j `1.8`、palette-ktx `1.0.0`、`:third_party:subsampling-scale-image-view`、`:third_party:word-converters`。以下为二改后的最终清单。

| 层 | 组件 | 处置 | 说明 |
|---|---|---|---|
| 语言 / 构建 | Kotlin 2.3.x（须满足 mochi 0.6.6 要求，若上游 Kotlin 版本低则随之上调）、AGP、JDK 17+ | 保留并升级 | `compileSdk = 36/37`（按 mochi 0.6.6 要求 `compileSdk 36`，上游 37 兼容）、`targetSdk = 37`、`minSdk = 34`（Android 14+）；`applicationId = "app.shufang.reader"`，`namespace` 已切换为 `app.shufang.reader`（M0-2 完成，来源署名见 §5.3）；release 仅编 `arm64-v8a` |
| Compose | `androidx.compose:compose-bom:2026.06.01`、Material3（M3E） | 保留 | M3E 仅补缺；经 `mochi-material3` 桥接同源主题 |
| **UI 主力（新增，锁版）** | `io.github.feice11:mochi-compose:0.6.6`、`mochi-icons:0.6.6`、`mochi-ios:0.6.6`（+ 可选 `mochi-material3:0.6.6`）、`kotlinx-collections-immutable` | **新增** | `MochiTheme` + `MochiIosTheme`（`pureBlackDark = true`）、`MochiNavHost`、`MochiTabScaffold`、`MochiSheet`、`MochiBrowserSheet`、`MochiBarChart/LineChart/SectorChart`、`MochiWavyProgressBar/Ring`、`MochiSkeleton`、`MochiDownloadButton`、`MochiLucideIcon` |
| 辅助 / 后备 | `compose-miuix-ui/miuix`（`miuix-blur` 等） | **默认不引入** | 后备；仅 M3 评审确有需要时按单个子库引入（`miuix-blur` minSdk 33） |
| 数据 / DI | Room 2.8.4（KSP）、Hilt 2.58、DataStore Preferences 1.1.1、Android KeyStore、kotlinx-serialization-json、WorkManager 2.10.0 + hilt-work | **保留上游** | 上游加密（`WebdavTokenStore` 等）直接复用 |
| WebView | Android System WebView + `androidx.webkit:webkit:1.16.0` | 保留 + 增强 | `WebViewAssetLoader`、`WebViewCompat`；上游已有 AndroidX WebKit 阅读内核 |
| 图片 | Coil 2.7.0（coil-compose/coil-svg）、AndroidSVG 1.4、palette-ktx 1.0.0 | 保留 | 封面/图标/灯箱 SVG |
| 文档 / 转换 | PDFBox-Android 2.0.27.0、`:third_party:word-converters`（**只保留 DOCX 路径**）、`:third_party:subsampling-scale-image-view`、OkHttp 4.12.0、Jsoup 1.22.2、re2j 1.8 | 保留（word-converters 精简） | 上游 PDF 文本提取、DOCX 转换、超大图/漫画底座；**删 CBR/DOC/RTF/MHTML 路径** |
| PDF.js（新增，锁版） | `pdfjs-dist 3.11.174`（放 `assets/reader/vendor/`） | **新增** | 前端 PDF 原版画布/扫描页高清渲染/书级重排抽取（与上游 PDFBox 产出同一结构化缓存，M0 由基准二选一为默认，另一保留） |
| 阅读引擎（WebView 内，新增，锁版） | **`marked 12.0.2`** + 脚注扩展 + **`KaTeX 0.16.x`**（含本地 woff2）+ **`Pele 1.13.0`**（obsidianmd/pele，原样保留）+ **`highlight.js 11.x`**（core+common 子集）+ **`DOMPurify 3.x`** + mammoth 1.8.0 + JSZip 3.10.1 | **新增**（Markdown/轻量引擎）+ 上游 EPUB 内核保留 | 全部放 `assets/reader/vendor/` 离线零 CDN；Pele 用户实测非常满意 |
| 字体 | Noto Serif SC / Noto Sans SC（子集 woff2）+ Literata（OFL）；上游已自带 `lxgw_wenkai.ttf`（霞鹜文楷，OFL）可保留为可选字体 | 增大字体预算 ≤ 12MB | `@font-face` `font-display: swap` |
| **Web Markdown 编辑器（新增，锁版）** | 首选 `cherry-markdown`（腾讯开源，Apache-2.0，裁剪移动工具栏/关闭外部 CDN 资源）或备选 `CodeMirror 6`（MIT）；M0 Spike 2 选 1；全部离线打包 `assets/editor/` | **新增** | 预览仍用自有 marked+KaTeX+Pele+highlight.js+DOMPurify 管线；见 §3.14、§6.15 |
| TTS / 听书 | 上游 `tts/**`、`service/Tts*`、系统 TTS + 外部 OpenAI 兼容接口（自备 Key，KeyStore 存） | **保留上游** | 听书、悬浮字幕、锁屏媒体控制全部保留，UI 由 Mochi 化 |
| 同步 / 备份 | 上游 `data/sync/**`（WebDAV）、`data/backup/**`（本地 ZIP 备份） | **保留并扩展** | 备份加 `miniapps/` 清单与文件；WebDAV 二期可选包含迷你应用元数据 |
| 性能基准 | 上游 `benchmark/`（Baseline Profile + Macrobenchmark）、`profileinstaller 1.4.0` | **保留并扩展** | 补：Mochi 导航启动、阅读器打开、Markdown 滚动、迷你应用打开 |
| 测试 | 上游 `app/src/test`、`app/src/androidTest`（含 `DatabaseMigrationsTest` 等）+ JUnit/Truth/Turbine/Compose UI Test | 保留并扩展 | 见 §10.5 |
| **删除依赖** | `dev.chrisbanes.haze:haze:1.1.1`、`:third_party:backdrop`（Kyant0 AndroidLiquidGlass 派生）、`io.github.kyant0:shapes`（若仅 backdrop 使用）、miuix 渐进模糊子集、`io.noties.markwon:core` + `prism4j`、`ru.noties:jlatexmath-android`、`commonmark*`（原生 Markdown 管线随 `util/markdown/native` 删除）、LiteRT / `premiumEdition` 闭源开关 | **删除** | 轻量、合规、减 GPU 负担 |

**明确不引入**：NDK / CREngine / MuPDF / Readium Kotlin、Retrofit、任何统计/广告/崩溃上报 SDK、任何云端 PDF 解析 SDK（MinerU 等）。

### 5.3 四象限改造矩阵与 Apache 2.0 合规专条

#### 5.3.1 四象限改造矩阵（路径以 2026-12-20 上游 `main` 为准）

| 象限 | 上游路径 / 模块 | 处置说明 |
|---|---|---|
| **① 直接复用 / 保留（业务底座）** | `data/local/**`（`AppDatabase`、`DatabaseMigrations`、`BookDao`、`BookmarkDao`、`NoteDao`、`ReadingRecordDao`、`FolderDao`、`TagDao`、`VocabularyDao`、`DataStoreManager`、`WebdavTokenStore` 等） | 原样保留；新增两张迷你应用表走同一 Migration 机制 |
| | `di/AppModule.kt`、Hilt、Room、DataStore、Android KeyStore | 原样保留 |
| | 导入：`ui/home/BookImportPipeline.kt`、`ImportBooksSheet.kt`、`AuthorizedFolder*`、`ui/home/remote/**`、Manifest `ACTION_VIEW`/`ACTION_SEND` | 保留引擎与 Data 逻辑；外壳 UI 可 Mochi 化（保留行为） |
| | EPUB 双排版：`ui/reader/EpubWebViewReader.kt`、`EpubReaderFontResolver.kt`、`EpubPageTurnHost.kt`、`EpubSpread*`、`EpubCurlInputGate.kt`、`EpubPreloadScheduler.kt`、`util/epub/**`（`EpubPackageReader`、`EpubDocumentTransformer`、`EpubCssIndex`、`EpubOpeningChapterCache`、`MobiRenderSession`…） | **核心保留**；书版原排版/阅读器重排沿用上游并默认「书版原排版」；卷曲翻页直接复用；只替换外层 chrome |
| | 标注：`highlight/**`、`ui/reader/HighlightAnchorResolver.kt`、`BookmarkDao/NoteDao`、`ui/bookshelf/BookNotes*`、`ui/excerpt/**`（摘录卡片）、`BookReview*` | 数据与导出逻辑保留；选择菜单/抽屉外观 Mochi 化 |
| | 卷曲翻页（独立解析渲染器）、TTS：`tts/**`、`service/Tts*`、`ui/reader/FullScreenTts*`、`ui/listening/**` | 原样保留；听歌式 UI 外壳逐步 Mochi 化（不阻塞 MVP） |
| | 同步与备份：`data/sync/**`（WebDAV）、`data/backup/**`（本地 ZIP 备份、计划备份 Worker）、`data/remote/**` | 保留；备份归档扩展 `miniapps/` |
| | 大图：`:third_party:subsampling-scale-image-view`；PDF：`pdfconversion/PdfTextExtractor.kt`、`PdfConversionManager.kt`（**剔除 MinerU Worker**） | 保留；书级重排增强见 §6.5.3 |
| | 统计底层：`reading/**`（`ReadingActivityTracker`、`ReadingJournal*`）、`ui/statistics/ReadingInsights*`（数据计算） | 数据保留；图表 UI 换 Mochi |
| | 性能：`benchmark/**`、`profileinstaller`、`util/performance/**`、`util/diagnostics/**` | 保留并扩展 |
| | 字典/生词本/替换净化：`dictionary/**`、`vocabulary/**`、`replacement/**`、`util/parser/**` | 保留（不影响主流程；后续按需 Mochi 化入口） |
| **② 彻底替换（UI 表现层）** | `ui/theme/**`（`Theme.kt`、`Color.kt`、`Type.kt`、`AppTokens.kt`、`LumiBackground*`、`LiquidGlass*`） | 删除玻璃/旧皮肤；换 `shufang/design`（`MochiTheme` + `MochiIosTheme`、三套 Token、`MochiShapes`） |
| | `ui/navigation/**`、`ui/bookshelf/**`（含 CoverFlow、ContextMenu、Search）、`ui/home/**`、`ui/statistics/StatisticsScreen.kt` + `StatisticsCharts.kt`、`ui/settings/**`、`ui/welcome/**`、`ui/splash/**`、`ui/brand/**` | 页面级重写为 `shufang/feature/**`（Mochi 组件 + Axe 对齐 §2–§4）；上游旧页面文件删除（不是并存） |
| | `ui/reader/**` 中 Compose chrome/菜单/Sheet（`EpubNavigationOverlay`、`EpubSpreadFadeAnimation` 等视觉层） | 由 `shufang/reader/**`（四角分工、Aa Sheet、目录/书签/高亮、搜索、预测性返回）替换；引擎层文件保留 |
| | `util/markdown/**`（`MarkdownRenderer.kt`、`native/MarkdownDocument.kt`、CommonMark/Markwon/JLatexMath 原生渲染） | 删除；替换为 WebView Markdown 引擎（`shufang/markdown/**` + `assets/reader/**`） |
| | 自定义统计图表 `StatisticsCharts.kt` | 删除；用 `MochiBarChart/LineChart/SectorChart` |
| | 选字菜单/弹层外观（`handoff-custom-selection-menu` 相关 UI） | 换成 `MochiContextMenu` 同源白色胶囊（锚点数据逻辑保留） |
| **③ 精简删除（减负）** | `mineru/**`（全部）、`pdfconversion/MineruPdfConversionWorker.kt`、`MineruTokenStore`、设置里 MinerU 入口/字符串/权限 | **整包删除**；不接任何云端扫描 PDF |
| | 老格式：`CBR` 解析（如有）、`DOC` 转换、`RTF`、`MHTML`、`BookFormat.DOC`；`third_party:word-converters` 中非 DOCX 路径 | 删除/裁剪；格式白名单见 §1.5 |
| | 重型实时玻璃：`:third_party:backdrop`、`haze`、miuix blur 子集、`ui/theme/LiquidGlass*`、`LumiBackground*` 玻璃采样、`glass-sampling.md` 引用 | 全部移除；Mochi 自动分档玻璃替代 |
| | 闭源/分析/多余：`edition/**` 付费门控与 `premiumEdition`/LiteRT 分支、`data/github/**`（仅更新/封面用途时）、联网翻译直连接口（保留本地词典） | 删除或默认关闭（不引入任何分析/上报 SDK） |
| | 旧首页/空间等与书房主线无关的实验模块：`ui/space/**`、`Space*Entity` 相关（若编译依赖则保留表但隐藏入口） | 评估后删；删除前跑迁移测试 |
| **④ 全新叠加（三大独家）** | ① 网页迷你应用 / 迷你 PWA：`shufang/miniapp/**`、`shufang/web/**`、内联官方 `MochiBrowserSheet` + AssetLoader 钩子 | 见第七章 |
| | ② Markdown 引擎（纯上下滚动 + GFM + KaTeX + Pele + highlight.js + DOMPurify + Callout + 脚注 + 外链弹 MochiBrowserSheet） | 见 §6.5.2 / §6.7 |
| | ③a 原生 Compose 全屏灯箱（SVG/图片，1–8×、保存 PNG/分享 SVG）；③b 文字型 PDF 书级重排（含插图抽取） | 见 §3.12 / §6.5.3 |
| | 其他新增：`assets/reader/**`、`reader-src/**`、`SHUFANG_MODIFICATIONS.md`、`UPSTREAM.md`、`THIRD_PARTY_NOTICES` 增补、`:benchmark` 新场景、自动化测试 | 见 §5.4、附录 A–C |

#### 5.3.2 Apache 2.0 合规专条（必须全部做到）

1. **上游标识**：Fork 时在 `UPSTREAM.md` 记录上游仓库 URL、fork 的 commit SHA 与日期；每个被改动的上游文件在文件头加一行 `// Modified by 随身书房 (2026-12-20): <一句话>`（Kotlin/TS/CSS/XML 用对应注释）。
2. **许可证与 NOTICE**：仓库根目录原样保留上游 `LICENSE`（Apache-2.0 全文）、`NOTICE`、`NOTICE.txt`；新增 `NOTICE-SHUFANG.md` 列出新增第三方（mochi-compose、foliate-js、PDF.js、marked、Pele、KaTeX、highlight.js、DOMPurify、mammoth、Lucide、Noto、Literata 等）的版权与许可证全文（并随 APK 打入 `assets/licenses/`，设置→开源许可可查）。
3. **改动声明**：`SHUFANG_MODIFICATIONS.md` 按四象限列出删/改/增的文件与原因，注明日期与版本；发布 APK 时随包（或关于页链接）提供。
4. **不冒充官方**：App 名称改为「随身书房」，`applicationId = app.shufang.reader`，更换应用图标与启动页品牌（删除 `ui/brand` 中的 Lumi 标志与「Lumi」文案）；不得使用 Lumi 名称/Logo 暗示官方背书。内部包名已切换为 `app.shufang.reader`（M0-2 完成），仅在 `LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` 与关于页保留 Apache-2.0 合法归属声明「基于 Lumi_Books（Copyright 2026 Huangder，Apache License 2.0）的合规二改」。
5. **只用公开 Apache-2.0 内容**：上游 `NOTICE` 明确 public checkout 仅含 base edition，官方版的私有 checkout（`premiumEdition` / 阅读报告付费模板等）不在公开仓库。**禁止**尝试获取、复原或引用任何闭源私有模块；删除 `upload`/官方版门控代码路径。
6. **许可证兼容审计**：新增依赖必须与 Apache-2.0 兼容——mochi-compose（Apache-2.0）、foliate-js（MIT）、PDF.js（Apache-2.0）、marked（MIT）、Pele（MIT）、KaTeX（MIT）、highlight.js（BSD-3-Clause）、DOMPurify（Apache-2.0 或 MPL-2.0，按上游声明文本）、mammoth.js（BSD-2-Clause）、AndroidSVG（Apache-2.0）；**不引入 GPL/AGPL**；随上游删除 `jlatexmath-android`（GPL-2.0-or-later + linking exception）后更干净。CI 增加许可证清单检查（`./gradlew` 依赖报告 + `licenses/` 校验）。
7. **商标与素材**：不使用上游 `docs/` 中 Lumi 宣传图与名称作为本产品宣传；字体均为 OFL，未改字体名（如改子集须遵守 OFL 保留字体名规则——子集化不改名或改名时遵守 OFL）。
8. **AGPL 隔离（`rikkahub/rikkahub`）**：`rikkahub` 为 **AGPL-3.0 强传染协议**，**严禁直接复制其任何源码、样式、脚本或资源**进入本项目（以免污染 Apache-2.0 代码库，也不得作为 git submodule/子依赖引入）。只借鉴其公开思路：离线 HTML 脚手架集成 **`KaTeX`（MIT）+ `highlight.js`（BSD-3-Clause）+ `Pele`（MIT）**；**LaTeX 分隔符预处理（`$…$` / `$$…$$` / `\(…\)` / `\[…\]`）由本项目独立编写并配单元测试**，不拷贝其实现；CI 可加 grep 检查禁止 `rikkahub` 代码片段/文件头特征入仓（文档/致谢可提名称）。

### 5.4 仓库结构与包分层（在上游 `:app` 内二改）

```text
随身书房/  (fork 自 huangder/Lumi_Books@main)
├── LICENSE  NOTICE  NOTICE.txt  NOTICE-SHUFANG.md             # 上游原文保留 + 新增声明
├── UPSTREAM.md  SHUFANG_MODIFICATIONS.md                       # 上游 SHA / 改动清单
├── settings.gradle.kts        # include(":app", ":benchmark", ":third_party:subsampling-scale-image-view",
│                              #         ":third_party:word-converters")  —— 删除 :third_party:backdrop 等
├── app/
│   ├── build.gradle.kts        # applicationId app.shufang.reader；namespace app.shufang.reader；minSdk 34；仅 arm64-v8a；
│   │                           # +mochi-* 0.6.6, kotlinx-collections-immutable；-haze,-backdrop,-markwon,-jlatexmath…
│   ├── proguard-rules.pro      # 上游 + JSBridge keep（附录 A）
│   └── src/
│       ├── main/AndroidManifest.xml   # enableOnBackInvokedCallback、usesCleartextTraffic=false、保留上游 ACTION_VIEW/SEND
│       ├── main/java/app/shufang/reader/
│       │   ├── data/ di/ domain/ highlight/ reading/ service/ tts/ dictionary/ vocabulary/ replacement/  # 上游保留
│       │   ├── util/epub/  pdfconversion/（剔除 MinerU） util/zip/ util/parser/  …                       # 上游保留
│       │   ├── ui/…（仅保留被引擎/服务直接引用的非视觉文件；旧页面文件随替换删除）
│       │   └── shufang/（本项目新增，全部 Kotlin）
│       │       ├── design/       AppTheme.kt（MochiIosTheme + pureBlackDark）、Tokens.kt、IconMap.kt、Haptics.kt
│       │       ├── navigation/   Routes.kt、AppNavHost.kt（MochiNavHost windowGlass=false）、TabsScreen.kt
│       │       ├── feature/      home/ library/ search/ stats/ settings/ importcenter/（Mochi 页面 + VM）
│       │       ├── reader/       ReaderRoute.kt、MochiChrome.kt、AaSheet.kt、TocSheet.kt、SelectionMenu.kt、
│       │       │                 FootnoteCard.kt、PdfModePill.kt、TurnModeSheet.kt、ExternalLinkSheet.kt
│       │       ├── lightbox/     LightboxOverlay.kt、SvgRenderer.kt、LightboxActions.kt
│       │       ├── markdown/     MarkdownHost.kt、MarkdownOpenRouting.kt
│       │       ├── miniapp/      MiniAppImporter.kt、ZipSafety.kt、PwaManifestParser.kt、MiniAppContainerSheet.kt
│       │       │                 （内联官方 MochiBrowserSheet + webViewConfigurer/assetLoader 两参数）、
│       │       │                 MiniAppViewModel.kt、MiniAppInfoSheet.kt、MiniAppBackup.kt、MiniAppIcons.kt
│       │       └── web/          WebViewWarmPool.kt、SafeWebViewFactory.kt、WebViewAssetHost.kt、OriginGuard.kt、
│       │                         ReaderJsBridge.kt、MiniAppJsBridge.kt、WebViewErrorMapper.kt、Http403Handler.kt
│       ├── main/assets/
│       │   ├── reader/           index.html、css/reading.css、css/md.css、css/theme-layer.css、
│       │   │                     js/reader-engine.js（由 reader-src 打包）、vendor/（foliate-js｜pdfjs｜marked｜pele｜
│       │   │                     katex｜highlight｜dompurify｜mammoth｜jszip）、fonts/（NotoSerifSC-400/700、NotoSansSC-400/700、Literata）
│       │   ├── licenses/         # 上游 + 新增许可全文
│       │   └── miniapp/          # 默认图标/占位页（无外部请求）
│       ├── reader-src/           # 新增 TypeScript 源（esbuild → assets/reader/js/reader-engine.js）
│       │   ├── bridge.ts engine.ts epub-adapter.ts？（EPUB 主路由走上游）pdf-adapter.ts pdf-reflow.ts
│       │   ├── md-adapter.ts media.ts selection.ts theme-audit.ts
│       ├── test/                 # 上游单测保留 + 新增 ZipSafety/PwaManifestParser/ReflowGrouping/LocatorCodec/ChapterRegex 测试
│       └── androidTest/          # 上游仪器测试保留 + 新增迷你应用导入、沙盒、预测性返回、灯箱测试
├── benchmark/                    # 复用上游 + 新增场景（Mochi 启动、阅读打开、Markdown 滚动、迷你应用打开）
├── third_party/
│   ├── subsampling-scale-image-view/   # 上游保留
│   └── word-converters/                # 上游保留但仅走 DOCX 路径（裁掉 DOC/RTF/MHTML）
└── docs/ devdocs/                      # 保留上游文档作参考；对外宣传稿与 Lumi 品牌素材不随 APK 分发
```

**包依赖纪律（同模块内）**：`shufang/feature → shufang/design + 上游 repo/data`；`shufang/reader → 上游 ui/reader 引擎 + shufang/web + shufang/lightbox + 上游 repo`；`shufang/miniapp → shufang/web + 上游 data`；`shufang/web` 不依赖 `shufang/feature`。新增代码不得反向依赖将被删除的旧 `ui/theme/**`、`util/markdown/**`。

### 5.5 数据层：复用上游 Room，仅增量两张表

> **不重建上游数据库。** 上游 `data/local/database/AppDatabase.kt`（Room 2.8.4，含 `DatabaseMigrations` + `DatabaseMigrationsTest`）是唯一数据源；本项目只新增迷你应用相关两张表并沿用上游迁移测试框架。逻辑需求与上游实体映射如下（字段以仓库代码为准，M0 核对）：

| 本项目逻辑概念 | 上游实体（表） | 复用说明 |
|---|---|---|
| 书籍/文档 | `BookEntity`（`books`） | `id,title,author,filePath,coverPath,format,lastReadTime,readingProgress,locatorJson,createdAt,isFavorite,isPinned,isArchived,wantToReadAt,sourceSha256,isMissing,isHidden…` 直接复用；新增格式仅走 `BookFormat`（删除 `DOC`，保留 EPUB/PDF/TXT/MOBI/CBZ/MARKDOWN/AZAW/AZW3/DOCX，加 `HTML` 归入迷你应用而非 `books`） |
| 阅读进度 | `BookEntity.readingProgress` + `locatorJson` + `lastReadTime` | 上游已有；返回手势前强制落库（§6.10） |
| 书签 | `BookmarkEntity`（`bookmarks`：`bookId,chapterIndex,position,locatorJson,title,remark,createdAt,syncId…`） | 直接复用（含 WebDAV 同步字段） |
| 高亮/划线/笔记 | `NoteEntity`（`notes`：`bookId,chapterIndex,start/endPosition,start/endLocatorJson,selectedText,note,color,type,isNote,bookProgress,photoIds…`） | 直接复用；五色高亮映射到 `color` 字符串（yellow/green/blue/pink/purple） |
| 阅读记录/统计 | `ReadingRecordEntity`（`reading_records`：`bookId,date,duration,startTime,endTime,listeningDuration…`）+ `ReadingJournalEventEntity` | 直接复用；统计页由 Mochi 图表读同一查询 |
| 文件夹/标签/收藏集 | `FolderEntity`、`TagEntity`、`BookTagCrossRefEntity`、`BookFolderCrossRefEntity`… | 直接复用（首页/书架筛选按需暴露，不新造） |
| 词典/生词/替换规则 | `VocabularyWordEntity`、`PersonalDictionaryEntryEntity`、`HighlightRuleEntities`… | 直接复用 |
| 同步状态 | `SyncStateEntity` | 直接复用（WebDAV） |
| **网页迷你应用** | **新增 `MiniAppEntity`（`mini_apps`）** | 见下表 |
| **迷你应用导入任务** | **新增 `MiniAppJobEntity`（`mini_app_jobs`）** | 仅迷你应用/备份导入；书籍导入沿用上游 `BookImportPipeline`（不新建） |

**新增 `MiniAppEntity`（`mini_apps`）字段**

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | TEXT PK | `appId`：12 位小写 hex（48bit 随机 + 冲突重试）→ 虚拟源 `app-{id}.local`；对应目录 `files/miniapps/{id}/` |
| `name` / `shortName` | TEXT | `manifest.short_name` → `manifest.name` → HTML `<title>` → 文件名（去扩展名） |
| `version` | TEXT | `manifest.version` 或源哈希前 8 位 |
| `type` | TEXT | `ZIP` / `HTML` |
| `isPwa` | INTEGER | 0/1：解析到有效 `manifest.json` 或 `<link rel="manifest">` |
| `openMode` | TEXT | `IMMERSIVE`（全屏沉浸，PWA 默认）/ `BROWSER`（顶底栏浏览器，普通本地 HTML 默认）；用户可切换并持久化 |
| `displayMode` | TEXT | manifest `display`（信息展示） |
| `entryPath` / `startUrl` | TEXT | 相对应用根的入口（校验在根内）；实际加载路径 |
| `themeColor` | INTEGER | manifest `theme_color` / `<meta name="theme-color">` → 顶栏进度线/图标点缀 |
| `iconPath` / `iconColor` | TEXT / INTEGER | 归一化图标 `files/miniapps/{id}/.shufang/icon.webp`（192×192）+ 主色占位 |
| `sourceName` / `sourceSha256` / `sourceBytes` | TEXT/TEXT/INTEGER | 原始文件名、哈希（重复检测）、大小 |
| `sizeBytes` / `fileCount` | INTEGER | 解压后占用与文件数（存储圆环/分段条） |
| `manifestJson` | TEXT | 归一化 PWA 清单 JSON（name/short_name/icons/start_url/theme_color/background_color/display） |
| `permissions` | TEXT | CSV，一期仅 `network`（默认空=离线）；`bridgeEnabled` 独立布尔（默认 0） |
| `readingEnhance` | INTEGER | 默认 0；单文件 HTML 可选「阅读增强」（🔶） |
| `createdAt` / `updatedAt` / `lastOpenedAt` / `lastUrl` | INTEGER/TEXT | 排序、恢复上次页面 |
| `status` | TEXT | `READY` / `ERROR`（导入中的 staging 不进表） |

**新增 `MiniAppJobEntity`（`mini_app_jobs`）**：`id TEXT PK`、`kind(CREATE|IMPORT_BACKUP)`、`sourceUri`、`displayName`、`status(QUEUED|VALIDATING|EXTRACTING|HASHING|SUCCESS|FAILED|CANCELLED)`、`progress(0–100)`、`errorCode`、`errorMessage`、`targetAppId`、`createdAt`、`finishedAt`。完成记录保留 24h 或最多 20 条。

**迁移与测试（沿用上游机制）**

```kotlin
// 追加到 DatabaseMigrations.kt（版本号以 M0 上游当前 version 为准，记为 N → N+1）
val MIGRATION_N_N1 = object : Migration(N, N + 1) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `mini_apps` (
            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `shortName` TEXT, `version` TEXT,
            `type` TEXT NOT NULL, `isPwa` INTEGER NOT NULL DEFAULT 0, `openMode` TEXT NOT NULL DEFAULT 'BROWSER',
            `displayMode` TEXT, `entryPath` TEXT NOT NULL, `startUrl` TEXT NOT NULL, `themeColor` INTEGER,
            `iconPath` TEXT, `iconColor` INTEGER, `sourceName` TEXT, `sourceSha256` TEXT NOT NULL,
            `sourceBytes` INTEGER NOT NULL DEFAULT 0, `sizeBytes` INTEGER NOT NULL DEFAULT 0,
            `fileCount` INTEGER NOT NULL DEFAULT 0, `manifestJson` TEXT, `permissions` TEXT NOT NULL DEFAULT '',
            `bridgeEnabled` INTEGER NOT NULL DEFAULT 0, `readingEnhance` INTEGER NOT NULL DEFAULT 0,
            `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `lastOpenedAt` INTEGER,
            `lastUrl` TEXT, `status` TEXT NOT NULL DEFAULT 'READY', PRIMARY KEY(`id`))""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mini_apps_lastOpenedAt` ON `mini_apps` (`lastOpenedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mini_apps_sourceSha256` ON `mini_apps` (`sourceSha256`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `mini_app_jobs` (...)""")   // 字段同上表
    }
}
```

- `AppDatabase` `@Database(entities = [上游全部实体…, MiniAppEntity::class, MiniAppJobEntity::class], version = N + 1)` + `addMigrations(…, MIGRATION_N_N1)`；在 `DatabaseMigrationsTest` 追加 N→N+1 迁移测试（建表/索引/默认值）。
- DAO（`MiniAppDao`）：`observeAll(): Flow<List<MiniAppEntity>>`、`getById(id)`、`countByHash(sha)`、`updateOpenState(id, lastOpenedAt, lastUrl, openMode?)`、`setOpenMode`、`setPermissions`、`updateSize`、`deleteById`；`MiniAppJobDao` 同上游导入任务风格。
- **不做**：不新建 `books` 相关表/字段（进度、书签、笔记、阅读记录全部用上游）；不为迷你应用建权限多对多表（一期只有 `network` 一个开关，CSV 足够）；不把迷你应用混入 `BookEntity`（避免污染书籍统计）。

### 5.6 DataStore / KeyStore / 文件存储分工（沿用上游 + 增量）

| 数据 | 存放 | 说明 |
|---|---|---|
| 书籍/进度/书签/笔记/阅读记录/标签/词典/迷你应用/任务 | **Room**（上游 `AppDatabase`，新增 2 表） | 唯一事实来源 |
| 外观/阅读设置 | **DataStore Preferences**（上游 `DataStoreManager`） | 复用上游键；新增/映射见下表 |
| WebDAV 密码、外部 TTS Key | **Android KeyStore**（上游 `WebdavTokenStore`、`ExternalTtsTokenStore`） | 不落明文、不进备份 |
| 书籍文件/封面/缓存 | 上游既有布局（`BookEntity.filePath` 等） | 不迁移、不改目录结构 |
| 迷你应用 | `files/miniapps/{appId}/` + `.shufang/meta.json`、`.shufang/icon.webp` | 新增；与书籍目录严格分仓 |
| 阅读引擎缓存（PDF 页、灯箱位图、重排） | `cacheDir/pdf`、`cacheDir/images`、`files/books/{id}/reflow/`（或上游 PDF 缓存目录） | 受 LRU 与 `onTrimMemory` 管理 |

**新增/映射 DataStore 键**

| Key | 类型 | 默认 | 说明 |
|---|---|---|---|
| `sf_theme_mode` | String | `FOLLOW_SYSTEM` | `FOLLOW_SYSTEM\|DAYLIGHT\|COOL_GRAY\|GRAPHITE\|OLED`（映射到 Mochi 主题；暗色固定 `pureBlackDark=true`） |
| `sf_glass_mode` | String | `AUTO` | `AUTO\|FALLBACK`（还原上游玻璃通透度设置项为两档，删连续滑杆） |
| `sf_epub_layout_default` | String | `ORIGINAL` | 书版原排版（默认）/ `REFLOW`（上游双排版字段若已有则复用并改默认） |
| `sf_pdf_mode_default` | String | `AUTO` | 文字型→书级重排，扫描型→原版高清 / `ORIGINAL` |
| `sf_pdf_crop_white` | Bool | false | 扫描 PDF 裁剪白边（可按书覆盖） |
| `sf_turn_mode` | String | 上游现值 | 若上游已有卷曲/翻页设置则复用；新增选项仅 `SCROLL\|SLIDE\|COVER\|FADE\|CURL` 归一到电子书 |
| `sf_reader_timer` / `sf_reduce_motion` / `sf_recent_searches` 等 | — | — | 上游已有则复用，无则新增（≤5 条最近搜索） |

**文件布局（新增部分）**

```text
filesDir/
├── books/…（上游既有：source、cover、cache；不改）
├── miniapps/{appId}/                 # 解压后的应用根（虚拟源根）
│   ├── index.html …（start_url 指定）
│   └── .shufang/{meta.json, icon.webp}
├── exports/                          # 导出临时（7 天清理）
cacheDir/
├── pdf/        # PDF 原版/扫描页位图 LRU 200MB
├── images/     # Coil 磁盘缓存 128MB
└── reader/     # 引擎临时
```

**缓存与配额**：`cacheDir/pdf` ≤ 200MB LRU；`cacheDir/images` ≤ 128MB；迷你应用每应用解压 ≤ 256MB、总占用 > 2GB 给黄色提示不自动删；低存储（< 500MB）禁缓存并提示。上游如已有缓存配额逻辑则接入同一处。

**本地备份扩展（✅ 一期，基于上游 `data/backup/**`）**：在上游备份 ZIP 归档中新增 `miniapps/` 目录（每应用本体 + `.shufang/meta.json`）与 `backup_miniapps.json`（清单）；恢复时对 `miniapps/**` 走与导入相同的 §7.3 安全解压流水线（防 Zip Slip/炸弹、限额、哈希校验），先解到 staging 再事务写入 DB；不包含任何 KeyStore 密钥/WebDAV 密码。上游 `PortableSnapshotManager` 的版本号与 `LegacyBackupImporter` 保持兼容（旧备份可导入）。

### 5.7 DI、异步与权限（沿用上游）

- **Hilt**：沿用上游 `di/AppModule.kt` 与各 ViewModel 注入；新增 `ShufangWebModule`（`WebViewWarmPool`、`WebViewAssetHost`、`MiniAppImporter` 单例）。
- **协程**：解压/哈希/重排走 `Dispatchers.IO` / 上游 WorkManager 基础设施；长任务通知沿用上游渠道（导入与备份，低优先级，可关）。
- **WorkManager**：迷你应用大包解压（> 50MB）用 `MiniAppImportWorker`；其余前台协程 + 进度 StateFlow。阅读器预处理（PDF 重排）优先复用上游 `PdfConversionWorker` 基础设施。
- **AndroidManifest 增量**（在上游 Manifest 上合并）：`android:enableOnBackInvokedCallback="true"`、`android:usesCleartextTraffic="false"`、`android:windowSoftInputMode="adjustResize"`；保留上游 `ACTION_VIEW`/`ACTION_SEND` 并在 `BookImportPipeline` 入口加入 `.zip`→迷你应用分流（按魔数/内容判断 zip 是网页应用还是 CBZ/EPUB：先看是否 EPUB `mimetype`/OPF、是否 CBZ 纯图片，再判是否含 HTML 入口 → 迷你应用；`.html/.htm` 直接进迷你应用容器）。删除 MinerU 相关 activity/service/权限与任何广告/分析权限。

---

## 6. Compose × Android System WebView 深度协作设计

> 一句话分工：**凡是「看起来像 App」的层（底栏、四角、Sheet、菜单、灯箱、图表、加载、转场、触感）全部 Compose 原生画；只有「排版内容」（EPUB/PDF/MD/DOCX/TXT 正文 + 网页迷你应用）交给 System WebView。** 原生是唯一数据源（Room/DataStore），WebView 只是投影与渲染器。

### 6.1 分层架构与一条数据流

```text
┌──────────────────────────── Compose 原生壳（mochi-compose 0.6.6 + M3E 补位）────────────────────────────┐
│ ReaderScreen（路由 reader/{bookId}）                                                                   │
│   ├─ ReaderChrome（四角 × / 书签 / 返回上一位置 / …、底部细进度条、上下渐隐）                            │
│   ├─ AaSheet / TocSheet / SearchSheet / SelectionMenu / FootnoteCard（MochiSheet / MochiDropdown）     │
│   ├─ PdfModePill（原版｜书级重排）  LightboxOverlay（全屏 SVG/图片灯箱）                                │
│   ├─ ExternalLinkBrowser（官方 MochiBrowserSheet 0.6.6，外链专用）                                     │
│   └─ ReaderViewModel（StateFlow<ReaderUiState>；唯一状态机）                                            │
│         ▲ 事件（throttled）           │ 命令（JSON）                                                  │
│         │                             ▼                                                                │
│   ReaderJsBridge（@JavascriptInterface，白名单方法，主线程派发，节流/限额）                            │
└─────────┼────────────────────────────┼────────────────────────────────────────────────────────────────┘
          │                            │
┌─────────┴────────────────────────────▼────────────────────────────────────────────────────────────────┐
│ Android System WebView（单实例，ReaderEngineHost：AndroidView + 预热池取出 + 安全 WebViewClient）     │
│   https://reader.local/engine/index.html   （assets/reader，本地资产，CSP 严格）                      │
│   reader-engine.js  ── 格式路由 ──▶ epub-adapter (foliate-js) │ pdf-adapter (PDF.js)                   │
│                                    md-adapter (marked+Pele)   │ docx-adapter (mammoth) │ txt-adapter   │
│   渲染 DOM / foliate iframe ── 选区/链接/脚注/媒体(Tap→灯箱) ──▶ bridge 事件                          │
└────────────────────────────────────────────────────────────────────────────────────────────────────────┘
          ▲ 只读文件
┌─────────┴────────────────────────────────────────────────────────────────────────────────────────────────┐
│ 私有存储：files/books/{id}/（source、extracted、reflow 缓存）   assets/reader/{vendor,css,fonts}         │
│ Room（books/progress/bookmarks/highlights/sessions）   DataStore（ReaderStyle、theme…）                │
└──────────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

**硬规矩**

1. **单实例**：同一时刻只允许 1 个 Reader WebView + 1 个迷你应用容器 WebView（外链 `MochiBrowserSheet` 官方 Sheet 仅在点击外链时短暂存在）。离开阅读器 2s 内释放/回池。
2. **数据方向**：WebView 永不直接读数据库；所有持久化经 bridge → ViewModel → Repository；节流（relocate 500ms、style 16–32ms、selection 即时）。
3. **安全方向**：一切来自网页的字符串（cfi、href、HTML 片段、SVG）都视为不可信输入：长度上限 + 结构校验 + 只当文本/受控渲染（`MochiDialog` 不开 WebView 渲染外来 HTML）。
4. **不把 WebView 放进 `mochiBackdropSource`**；含 WebView 页面 `windowGlass = false` / `MochiMaterialsScope(MochiMaterials())`（防 Vulkan 捕获崩溃，mochi 接入规范明确要求）。

### 6.2 WebView 实例策略：预热池、复用、回收、防崩

#### 6.2.1 为什么需要池与回收

System WebView 创建 + Chromium 初始化首帧约 150–500ms（中端机），占内存 PSS 约 80–160MB。「首次打开书白屏 1 秒」是阅读器最差的第一印象。策略：**一次预热、一池一件、按需回收、前台优先**。

| 阶段 | 行为 | 资源约束 |
|---|---|---|
| App 启动首帧后 1.5s（Home 已绘制、`rememberMochiNavSettled()` 后，且非省电模式） | `WebViewWarmPool.warmUp()`：在主线程创建一个空白安全配置 WebView（不 attach），加载 `about:blank` 预热 Chromium 进程 | 仅 1 个；App 退后台 30s 销毁 |
| 打开阅读器 | `acquire()`：从池取出预热实例（或池空/过期/内核崩溃后新建），attach 到 `AndroidView`，加载引擎页 | 取出后池为空；离开时 `release()` 还给池（重置到 `about:blank` + 清 JS 变量） |
| 离开阅读器 | `ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool` 之外手动管理：**2s 后**若未返回阅读则 `release()`（池已有 1 个则直接 `destroy()`） | 不留在 composition 里吃内存 |
| 打开迷你应用容器 | **不复用阅读器池**（安全配置与 profile 不同：迷你应用 `blockNetworkLoads=true` 等）；首次现建，关闭动画完成后 2s `destroy()` | 同时最多 1 个 |
| `onTrimMemory(UI_HIDDEN \| COMPLETE)` / `onLowMemory` | 销毁池与空闲置实例；销毁所有 `extracted` 大缓存引用；`webView.clearCache(false)` 不强行（仅 COMPLETE 时考虑） | 回桌面后 PSS 回落 |
| 省电模式 / 可用内存 < 300MB | 不预热（启动不创建池） | 打开稍慢但稳 |
| 池实例寿命 | 预热后 60s 未被取用则销毁 | 避免长期闲置内存 |

#### 6.2.2 安全配置工厂（两套 Profile：Reader / MiniApp）

```kotlin
// SafeWebViewFactory.kt（示意，最终以 androidx.webkit 稳定 API 为准）
fun createReaderWebView(ctx: Context): WebView = WebView(ctx).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true          // reader 引擎本地状态（少量）
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setSupportMultipleWindows(false)  // target=_blank 同页处理
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.setGeolocationEnabled(false)
    settings.mediaPlaybackRequiresUserGesture = true
    settings.builtInZoomControls = false
    settings.displayZoomControls = false
    settings.saveFormData = false
    settings.cacheMode = WebSettings.LOAD_DEFAULT
    settings.textZoom = 100                     // 阅读缩放由引擎 CSS 或 textZoom 控制，见 §6.6
    if (Build.VERSION.SDK_INT >= 29) settings.forceDark = WebSettings.FORCE_DARK_OFF
    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
    CookieManager.getInstance().setAcceptCookie(false)                  // reader 不需要 cookie
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
    // 仅调试：webViewClient 允许 chrome://inspect；release 关闭
}

fun createMiniAppWebView(ctx: Context, app: MiniAppEntity): WebView = WebView(ctx).apply {
    // 与上面相同的基础关闭项，差异：
    settings.blockNetworkLoads = app.permissions.contains("network").not()   // 默认离线：DNS/网络全断
    settings.textZoom = 100
    // webViewClient：MiniAppWebViewClient（§7.6：only app-{id}.local，其余 403 + onRenderProcessGone 恢复）
    // webChromeClient：MiniAppChromeClient（§7.6：权限一律拒绝/按白名单）
    // JSBridge（仅当 app.bridgeEnabled）：addJavascriptInterface(MiniAppJsBridge(appId), "__shufang")
    if (Build.VERSION.SDK_INT >= 29) settings.forceDark = WebSettings.FORCE_DARK_OFF
}
```

> **关于 `WebView.setDataDirectorySuffix`**：同一进程只能调用一次且必须在任何 WebView 创建前；本项目不依赖它做隔离，而是用**每应用不同虚拟源（scheme+host）** 实现 `localStorage`/`sessionStorage`/`IndexedDB`/Cache Storage 的天然分区（§7.6）。**Reader 与 MiniApp 不共享 DOM 存储**（不同 host：`reader.local` vs `app-*.local`）。

#### 6.2.3 渲染进程崩溃与自恢复

```kotlin
override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
    // 1) 立即把这个 WebView 从视图树移除并 destroy()，从池中剔除（返回 true 表示已处理，避免系统杀 App）
    // 2) 记录本地崩溃日志 ring buffer（最近 50 条，仅本机，设置→关于可导出）
    // 3) Reader：用新实例重建，恢复 locator（来自 ViewModel 内存/室，非网页）；若 30s 内连续 2 次崩溃，降级显示错误卡「渲染引擎异常」+ 重试/回书架
    // 4) MiniApp：显示「应用渲染异常」空状态 + 重试（重新 createMiniAppWebView）；不触碰其他应用数据
    host.onRendererGone(reason = detail.reason(), didCrash = detail.didCrash())
    return true
}
```

- 加载失败（`onReceivedError` 主框架 / `onReceivedHttpError` 主框架）：不展示 Chromium 默认错误页；显示 Compose 侧 `MochiEmptyState`（错误码 + 重试）。
- 加载超时（15s 主文档未 finish）：`stopLoading()` + 错误卡（保留重试）。
- OOM / 内存：`onTrimMemory` → `readerEngine.trim()`（JS `releaseUnused()` 释放 PDF 页 canvas、EPUB iframe 缓存、大图 objectURL）。

### 6.3 资源加载：`WebViewAssetLoader` 虚拟源（绝不用 `file://`）

| 内容 | 虚拟源 | 实际目录 | PathHandler | 说明 |
|---|---|---|---|---|
| 阅读引擎页/JS/CSS/字体/vendor | `https://reader.local/`（assets） | `assets/reader/` | `AssetPathHandler("/")` 映射 `assets/reader` | `index.html` 入口 `https://reader.local/engine/index.html` |
| 书籍资源（EPUB 解包、PDF、重排图片、字体） | `https://reader.local/book/{bookId}/` | `files/books/{bookId}/extracted/`、`/reflow/` | `ContainedFileHandler(root = files/books)`（自定义） | 路径必须规范化后仍在 root 内；不存在返回 404 |
| 网页迷你应用 | `https://app-{appId}.local/` | `files/miniapps/{appId}/` | 每应用一个 `WebViewAssetLoader.Builder().setDomain("app-${id}.local").addPathHandler("/", ContainedFileHandler(appRoot))` | 高危内容，独立 host 隔源 |

> `WebViewAssetLoader.shouldInterceptRequest(uri)` 只处理 `https://<domain>/...`；其他 host 返回 `null`。**绝不能把 `null` 透传给网络**——统一在 `shouldInterceptRequest` 里先判 origin：非本域一律返回 `403` 空响应（reader 引擎不需要任何外网请求）。

**响应头与 MIME（关键）**

```kotlin
// ContainedFileHandler.handle(path): 先 URLDecode、拒绝 \0 / .. / 绝对路径 / 反斜杠；canonicalFile 必须 startsWith(root)
val mime = when (ext) {
    "html", "htm" -> "text/html"
    "js", "mjs" -> "text/javascript"
    "css" -> "text/css"
    "svg" -> "image/svg+xml"
    "wasm" -> "application/wasm"
    "woff2" -> "font/woff2"
    "png" -> "image/png"; "jpg","jpeg" -> "image/jpeg"; "webp" -> "image/webp"
    "json" -> "application/json"; "webmanifest" -> "application/manifest+json"
    else -> "application/octet-stream"
}
val headers = mapOf(
    "X-Content-Type-Options" to "nosniff",
    "Cache-Control" to if (noCache) "no-store" else "public, max-age=86400",
)
WebResourceResponse(mime, if (mime.startsWith("text") || mime == "image/svg+xml" || mime == "application/json") "utf-8" else null,
    if (mime == "text/html") 200 else 200, "OK", headers, inputStream)
```

**CSP（两道：引擎页 + 书/迷你应用 HTML 响应头）**

- 引擎页 `assets/reader/index.html` 内 `<meta http-equiv="Content-Security-Policy">` 与响应头双保险：

```text
default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; style-src 'self' 'unsafe-inline';
img-src 'self' data: blob:; font-src 'self' data:; media-src 'self' data: blob:;
connect-src 'self'; frame-src 'self' blob: about:; object-src 'none'; base-uri 'none';
form-action 'none'
```

  > foliate-js 需要 `blob:` iframe（书页）与 `allow-scripts`；`frame-src 'self' blob: about:` 覆盖。**书内容自身的脚本一律不执行**：EPUB XHTML 进 iframe 前由 foliate 消毒/或 iframe sandbox 不含 `allow-same-origin`（foliate 的 `makeBook` 文档自带处理；我们再加 `script-src 'none'` 到书页 iframe 的 CSP 层）。
- 书籍资源：EPUB 内 XHTML 经引擎消毒后进 `srcdoc`/blob；外部 `http(s)` 图片/字体默认阻止（离线）。
- 迷你应用：响应头 CSP 由 `MiniAppWebViewClient.shouldInterceptRequest` 注入（§7.6），默认禁外网 `connect-src 'none'`。

### 6.4 阅读引擎页（`assets/reader/index.html`）

```html
<!doctype html>
<html lang="zh-CN" data-theme="daylight">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover, user-scalable=no" />
  <meta http-equiv="Content-Security-Policy"
        content="default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; frame-src 'self' blob: about:; object-src 'none'; base-uri 'none'; form-action 'none'" />
  <link rel="stylesheet" href="/css/reading.css" />
</head>
<body>
  <!-- 阅读器重排 / MD / DOCX / TXT / PDF 书级重排 的正文容器 -->
  <main id="sf-flow" class="sf-flow" hidden></main>
  <!-- foliate-js 的视图容器（书版原排版 / 阅读器重排 都由它渲染） -->
  <div id="sf-foliate" class="sf-foliate" hidden></div>
  <!-- PDF 原版画布 / 书级重排 -->
  <div id="sf-pdf" class="sf-pdf" hidden></div>
  <!-- 全局启动遮罩（由原生骨架覆盖，这里只兜底） -->
  <div id="sf-boot" class="sf-boot" aria-hidden="true"></div>
  <script src="/vendor/…" defer></script>   <!-- foliate-js 模块、pdf.min.js、pdf.worker.min.js、marked、pele.global.js、mammoth、jszip -->
  <script src="/js/reader-engine.js" defer></script>
</body>
</html>
```

- 引擎启动：`DOMContentLoaded` → 绑定 `window.__shufangNative`（By Native 注入 `addJavascriptInterface` 名为 `ShufangNative`）→ 发 `onReady({engineVersion, webviewUA, capabilities})`；随后 Native 调 `__reader.open({type, url, locator, style, layoutMode, pdfKind…})`。
- 所有 JS 入口只在 `reader.local`；引擎 JS 暴露单一 `window.__reader`（见 §6.8 / 附录 B）。
- 顶部不设 WebView 滚动条、不设选中高亮默认色（由 CSS 控制）；`overscroll-behavior: none` 防下拉刷新/边缘发光（由原生处理）。

### 6.5 格式引擎适配（文档与格式引擎规范）

#### 6.5.0 统一 `FormatAdapter` 接口（TS）

```ts
export type BookKind = 'epub' | 'mobi' | 'azw3' | 'fb2' | 'cbz' | 'pdf' | 'md' | 'docx' | 'txt';
export type LayoutMode = 'original' | 'reflow';      // EPUB 等流式格式：书版原排版 / 阅读器重排
export type PdfMode = 'original' | 'reflow'; // PDF：原版画布 / 书级重排（扫描型仅 original 高清适配）

export interface FormatAdapter {
  open(ctx: OpenContext): Promise<OpenResult>;
  applyStyle(style: StylePayload): void;
  setLayoutMode?(mode: LayoutMode): Promise<void>;     // epub
  setPdfMode?(mode: PdfMode): Promise<void>;           // pdf
  goTo(locator: Locator | null): Promise<void>;
  nextPage(): void; prevPage(): void;
  search(q: string): Promise<SearchHit[]>;
  clearSearch(): void;
  setHighlight(id: string, locator: string, color: HighlightColor): void;
  removeHighlight(id: string): void;
  getSelection(): SelectionInfo | null;
  destroy(): void;
}
export interface OpenContext {
  bookId: string; kind: BookKind; url: string;            // https://reader.local/book/{id}/...
  locator: Locator | null; style: StylePayload; layoutMode: LayoutMode;
  pdf?: { kind: 'TEXT' | 'IMAGE' | 'MIXED'; mode: PdfMode; reflowBase?: string };
  txt?: { encoding: string; chunkBytes: number };
}
```

#### 6.5.1 EPUB / MOBI / AZW3 / FB2 / CBZ —— `foliate-js`

- **版本**：锁 commit（M0 时记录到 `NOTICE`；官方 README 声明 API 不稳定）。只用公开入口：`makeBook(url)` → `book.load()`（拿到 `metadata`、`toc`、`spine`、`resources`）→ `makeView(book)` → `view.open(book, lastLocation)` → 事件 `relocate` / `load` / `create-overlay`。
- **适配层只做 5 件事**：① 包装为 `FormatAdapter`；② 书版原排版 / 阅读器重排切换；③ 注入主题层与缩放；④ 把 foliate 的 `relocate` 事件映射为统一 `Locator`；⑤ 把 `noteref` / 外链 / 图片点击接到统一事件（§6.7、§6.9）。
- **书版原排版（默认，`layoutMode = 'original'`）**：**不向书页 iframe 注入阅读器 CSS**、不替换字体族、不清除出版方样式；只注入一段**低侵入主题层**（`<style id="sf-theme-layer">`，仅在 shadow/iframe 的 document 里追加在书样式之后）：
  - 画布：`html, body { background-color: var(--sf-canvas) !important; }`（浅色主题为 #FFF/#F2F2F7；OLED 为 #000）
  - 文字反色：OLED/石墨下运行 **主题审计**（`theme-audit.ts`）：读 `getComputedStyle(el).color` 转相对亮度，与 `--sf-canvas` 对比度 < 4.5 的文本元素加 `sf-ink-fix`（`color: #EDEDED !important`）；浅色主题下仅对近白文字加 `sf-ink-fix`（`color:#000 !important`）。保留出版方装帧色（足够亮的红/蓝标题等在 OLED 下若对比达标则不动）。
  - 图片刺眼：`@media` 不适用，由 JS 切换 `html.sf-dim-media` → `img, svg, image { filter: brightness(.84) }`（仅深色主题）；灯箱里按原亮度显示。
  - 链接：见 §6.7（对比度不足的链接改为 `--sf-accent` 并加下划线；合格的保留原样）。
  - 缩放：`WebView.settings.textZoom = 100 × scale`（80%–160%），不触发 CSS 重写；切换主题/缩放用 `view.renderer.setStyles?.()`? **不**——书版原排版直接操作 `view` 所在 iframe document 的 style 标签（foliate 暴露 `view.renderer.insertStyle`? 若无则通过 `iframe.contentDocument` 追加，需 foliate 的 iframe 与主页面同源 `blob:`；M0 验证；退路：给 foliate 的 `setStyles` 传仅含主题层的最小 CSS 字符串）。
- **阅读器重排（`layoutMode = 'reflow'`）**：向 foliate-js 注入 §6.6 完整阅读 CSS（带 `!important` 重置出版方排版）+ 内置字体；行为等同 v0.3 的精排（与当前 Web 版阅读体验一致：宋体 19px / 1.7 / 24px 边距）。
- **翻页方式（EPUB / MOBI / AZW3 / FB2 等电子书；`reader_turn_mode`）**：
  | 模式 | 实现 | 手势 | 说明 |
  |---|---|---|---|
  | `SCROLL` 上下滚动（默认） | foliate-js scrolled 流；原生滚动 | 上下滑，点击左右 20% 上一屏/下一屏 | 与 Markdown 同款顺滑连续滚 |
  | `SLIDE` 左右平移 | foliate paginated；页面水平跟手侧推 | 左右滑 / 点击左右边距 | 最轻的横向翻页 |
  | `COVER` 覆盖 | foliate paginated；下层静止、上层随手指滑出露出下一页 | 左右滑 / 点击边距 | 层叠感 |
  | `FADE` 渐变 | 翻页时 180ms 交叉淡入淡出 | 点击边距 / 短滑 | 低端机 / 减弱动态自动降级至此 |
  | `CURL` 仿真卷曲（Paper Curl） | **合规复用/改编 `huangder/Lumi_Books`（Apache-2.0）的独立解析纸张卷曲渲染器**（保留 Apache 2.0 NOTICE 与源文件头署名，不修改许可证） | 跟手拖动页面角/边缘卷起 | 见下条 |
- **仿真卷曲实现要点**：分页模式下捕获当前页/下一页位图（WebView 不能可靠读像素时，用原生 `PixelCopy`/快照缓存，长边 ≤ 屏高×1.5，≤ 2 张）→ 卷曲渲染器（把 Lumi 的解析弯曲曲面逻辑适配到 TS Canvas 或原生 Canvas 层，不重写数学）→ 手指拖着卷起、松手过阈值提交引擎翻页并丢弃位图，未过阈值弹簧回弹 → 换页后重新捕图。**不自研数学曲面**；`LocalMochiReduceMotion`/省电/低端机（RAM ≤ 4GB 或掉帧检测）自动降级为 `FADE`，设置页可手动锁定。切换翻页方式用 CFI 保持原位。
- **安全**：EPUB XHTML 进 iframe 前剥离 `<script>`、事件属性（`on*`）、`javascript:` URL、`form`；iframe `sandbox="allow-same-origin allow-popups-to-escape-sandbox"` 不含 `allow-scripts`（书内脚本零执行；foliate 若依赖书页脚本，M0 实测后以「CSP `script-src 'none'` + 不 sandbox」等价实现）。书内远程资源（http/https 图片/字体/CSS）一律被 `shouldInterceptRequest` 拦截（reader.local 之外 403）。
- **位置**：`relocate` 事件给 `cfi`（`epubcfi(...)`）与 `fraction`、`tocItem`、`pageItem`；适配层组装 `Locator{type:'EPUB_CFI', value: cfi, percent: fraction, chapterIndex, chapterTitle, page, totalPages}`。启动时 `view.open(book, locator.value)` 精准恢复。
- **切换模式**：`setLayoutMode` → 销毁/重建 `view`（或 foliate 支持时改样式重排）→ 以当前 CFI `goTo` 回原位 → 保留 `ReaderStyle` 中该模式可用的字段 → 发 `onLayoutModeChanged({mode})`。
- **脚注**：foliate 默认对 `noteref` 弹其内建 popover；我们**接管**：拦截 `noteref` 点击 → 读取目标 `aside`/`li` 的净化文本与 `href` → 发 `onFootnoteTap({href, html: sanitizedText, title})` → 原生卡片（§3.7）；不改变页面位置。若目标在另一章（跨文件脚注），仍发给原生卡片显示文本（引擎先取目标资源文本），不跳页；卡片内「在原书查看」可选 → `goTo(href)`。
- **MOBI/AZW3/FB2**：foliate `makeBook` 同一入口自动识别；CBZ 走 foliate 漫画视图（每页图）；🔶 大图/漫画可选 `subsampling-scale-image-view` 仅当 foliate 内存超预算时替换（不预装）。
- **安全**：EPUB XHTML 进 iframe 前剥离 `<script>`、事件属性（`on*`）、`javascript:` URL、`form`；iframe `sandbox="allow-same-origin allow-popups-to-escape-sandbox"` 不含 `allow-scripts`（书内脚本零执行；foliate 若依赖书页脚本，M0 实测后以「CSP `script-src 'none'` + 不 sandbox」等价实现）。书内远程资源（http/https 图片/字体/CSS）一律被 `shouldInterceptRequest` 拦截（reader.local 之外 403）。

#### 6.5.2 Markdown —— 重中之重：纯上下连续滚动 + GFM 全家桶 + KaTeX + Pele + highlight.js + DOMPurify

> **铁律**：Markdown（`.md` / `.markdown` / 长文 `.html`）**强制纯上下连续滚动，禁止任何强制横向分页**。体验目标是「像浏览一篇排版精良的现代网页」——顺滑上下滑、任何富文本元素都精致可读、任何图表/图片都能点开全屏看。

**依赖（全部本地离线，放 `assets/reader/vendor/`，锁版本写 `NOTICE`）**

| 组件 | 版本 | 体积预算 | 用途 |
|---|---|---|---|
| `marked` | 12.0.2（与 v0.3 同） | ~40KB | GFM 解析（标题/列表/任务列表/表格/删除线/引用/分割线） |
| 脚注扩展 | `marked-footnote` 或自写 ≤ 80 行 tokenizer/renderer（GFM 脚注规范） | ~3KB | `[^1]` 引用与文末脚注定义 |
| **`katex`** | 0.16.x（`katex.min.js` + `katex.min.css` + woff2 字体本地） | ~1.3MB（含字体） | 本地离线 LaTeX 数学公式 |
| **`obsidianmd/pele`** | 1.13.0（与 v0.3 同） | ~200KB | Mermaid → 内联 SVG（**只是 Mermaid 渲染器，不是电子书引擎**；用户实测非常满意，原样保留） |
| **`highlight.js`** | 11.x（core + common 语言子集打包，约 35 种） | ~180KB | 轻量离线代码高亮（纯白 / OLED 黑双主题） |
| **`dompurify`** | 3.x | ~22KB | HTML/SVG 安全清洗（防 XSS、事件属性、`javascript:`） |
| JSZip | 3.10.1 | ~100KB | （非 MD 必需，置于公共 vendor） |

**渲染管线（顺序固定，逐步可单测）**

```text
源文本（来自 files/books/{id}/source.md，按 64KB 分块注入，超长文滚动到边界追加）
  │
Step 1 预处理：保护代码 ↔ 抽取公式
  ├─ 先转义/占位：fenced code ```lang ... ``` 与行内 code `...` 原样保留（后续不参与公式识别）
  ├─ 块级公式：$$...$$ 与 \[...\]（可跨行）→ 占位符 %%SF_MATH_B_{n}%%
  ├─ 行内公式：\(...\) 无条件；$...$ 需满足 (a) 开 $ 后无空白 (b) 闭 $ 前无空白 (c) 同一行内闭合 (d) 非 "$5" 货币误判（"$5" 后无闭合 $ 则保留原样）→ %%SF_MATH_I_{n}%%
  └─ Obsidian Callout：匹配 `^>\s*\[!(note|tip|warning|info|danger|success|question|bug|example|quote)\]([+-]?)\s*(.*)$` 的引用块，打标记待 Step 3 转换（未知类型降级 note）
Step 2 marked（GFM + 脚注扩展）→ HTML
  └─ gfm:true, breaks:false, headerIds（slug），footnote { superscript: true }；标题生成稳定 id（h-{n}-{slug}）
Step 3 HTML 后处理（DOMParser，纯函数）
  ├─ 标题 → 收集 toc（h1–h4：{id, text, level}）+ 注入 <a class="sf-heading-link"> 的锚点
  ├─ 列表/任务列表：<input type=checkbox disabled> 改为只读 span.sf-task（✓/空圈，CSS 绘制）
  ├─ 表格：外包 <div class="sf-table-wrap">（overflow-x:auto，无圆角容器）
  ├─ 引用 → 普通 blockquote；Callout → <aside class="sf-callout" data-type="note"> 头部（16dp 线性图标 + 类型名 13sp）+ 正文
  ├─ 脚注：<sup><a class="sf-fnref" data-sf-fn="1" href="#fn-1" id="fnref-1">1</a></sup>；
  │        文末 <section class="footnotes"><ol><li id="fn-1" data-sf-fn-body="1">…</li></ol></section>
  │        → 点击 fnref 不发锚点跳转，而是由委托监听发 bridge onFootnoteTap({href:"#fn-1", html:<li> 净化文本, title:"脚注 1"})
  │        → 原生 FootnoteCard 弹出预览卡（与 EPUB noteref 同一张卡片组件，§3.7.4），不丢阅读位置
  ├─ 代码块：<div class="sf-code" data-lang="ts"><div class="sf-code-bar"><span class="sf-code-lang">TypeScript</span>
  │          <button class="sf-copy-btn" data-sf-copy>复制</button></div><pre><code class="hljs language-ts">…</code></pre></div>
  │        → highlight.js 高亮（语言自动探测，未知语言按 plaintext）；横向滚动；复制按钮 → bridge onCopyText
  ├─ 图片：<figure class="sf-figure"><img loading="lazy" decoding="async" data-sf-media="image" alt="…" src="…"><figcaption>…</figcaption></figure>
  │        → 相对路径基于 https://reader.local/book/{id}/extracted/ 解析；外链 http(s) 图片离线策略下显示占位卡（不联网）
  ├─ 链接：<a href> 保留；http(s) 外链加 data-sf-ext="1"；内部 #anchor 加 data-sf-anchor；见 §6.7
  └─ Mermaid 代码块：<div class="sf-mermaid-src" data-sf-mermaid> 暂存源码（隐藏），Step 5 替换
Step 4 DOMPurify 安全清洗
  └─ DOMPurify.sanitize(html, { ALLOWED_TAGS: [GFM+结构标签+button+input? 任务列表已换 span], ALLOWED_ATTR: [href,src,alt,title,class,id,data-sf-*,colspan,rowspan,start,type,disabled,open], ALLOW_DATA_ATTR: false 改为显式允许 data-sf-*, ADD_ATTR: ['target'], FORBID_TAGS: ['script','style','iframe','object','embed','form','link','meta'], FORBID_ATTR: ['onerror','onclick',…] })
  └─ 剥离所有 on* 属性、javascript:/data:text/html 的 href；http(s) 链接保留 href 作为展示，但由原生拦截统一开内嵌浏览器
Step 5 注入受信任库产物（各自再净化）
  ├─ 公式占位符替换为 katex.renderToString(tex, {displayMode, throwOnError:false, strict:'ignore', output:'htmlAndMathml'})
  │    → 块级 <span class="katex-display"> 外层套 .sf-math-block（overflow-x:auto，横向可滑；不换行拆散）
  │    → 解析失败（throwOnError:false）原样显示红色等宽源码 + 源码文本，不留空白
  ├─ ```mermaid 源码 → Pele.render()/toSVG() → 得内联 <svg>（同 v0.3 主题化样式）
  │    → DOMPurify.sanitize(svg, {USE_PROFILES:{svg:true, svgFilters:true}, FORBID_TAGS:['script','foreignObject']})
  │    → <figure class="sf-diagram"><svg data-pele-svg data-pele-index="n" role="img" aria-label="…">…</svg></figure>
  │    → 渲染失败：显示等宽源码卡 + 「查看源码」折叠，不显示空白
  └─ 在 #sf-flow 上的**事件委托**（点击/长按由统一 selection.ts 处理）：
       单击 [data-pele-svg] / img[data-sf-media] → media:openLightbox（§3.12）
       单击 .sf-fnref → onFootnoteTap（原生脚注卡）
       单击 a[data-sf-ext] → onLinkExternal（原生 MochiBrowserSheet）
       单击 a[data-sf-anchor] → 平滑滚动到目标标题（scrollIntoView smooth + 1.2s 蓝色闪显），不改地址栏
       单击 .sf-copy-btn → onCopyText（原生剪贴板）
Step 6 进度与大纲
  ├─ 滚动进度：scrollRatio = scrollTop / (scrollHeight - clientHeight) + 最近标题 id（每 500ms 或滚动停止 300ms 发 onRelocate）
  ├─ 恢复：document.fonts.ready 后再按 locator {scrollRatio, headingId} 重新定位（防字体 swap 高度变化）
  └─ 大纲抽屉：由 toc 数组上报原生（目录 Sheet）
```

**长文流式 / 分块渐进渲染（防 18 万字长文卡死，硬要求）**

> 严禁对长篇 `.md`（10–20 万字小说或数百公式的技术文档）一次性全量同步解析、全量 `innerHTML` 挂载。目标：**18 万字 / 约 600KB 的 `.md` 真机冷开不卡死，首屏 < 300–500ms 可读，滚动无明显掉帧。**

```text
Step 0 取文本：原生从 SAF/私有文件流式读第一段（前 64KB）先行；全文 ≤ 4MB 一次性交给编辑/Worker（超 4MB 提示「文档过大，将以只读分块模式打开」）
Step 1 Web Worker 分块（reader-worker.js，module worker，不阻塞主线程）
  ├─ 轻量扫描器按「顶层块」切分：空行边界 / ATX 标题行 / fenced code 围栏 / $$…$$ 与 \[…\] 块级公式 / 表格块 / 列表块（保持围栏与公式不被切碎）
  ├─ 产出 BlockIndex: [{id, start, end, kind:"heading|para|code|math|mermaid|table|list|quote|hr", headingId?, estLines}]
  │   与预估高度 estPx（按 字符数 / 每行字数 × 行高 + 类型附加），用于占位撑高
  ├─ Worker 内完成首屏块（1–2 屏，约 12–24 块或 until estPxSum ≥ 2×viewportH）的 marked 解析
  └─ postMessage({type:"blocks", first:[{id, html}], index})   ← 首屏只传最小数据
Step 2 首屏挂载（主线程，单次 rAF）
  ├─ #sf-flow 插入首屏块 HTML（DOMPurify 清洗）
  ├─ 其余块以 <div class="sf-slot" data-block="id" style="contain-intrinsic-size:auto {estPx}px; content-visibility:auto"> 占位（不解析、不挂载真实 HTML）
  └─ 立即发 reader:relocate（首屏可读）→ 首个 reader:relocate 即视为 TTFP 达成
Step 3 按需懒水合（IntersectionObserver rootMargin: "150% 0px" 提前 1.5 屏）
  ├─ 占位块进入预警区 → 从 Worker 取/现场 marked 解析该块 → DOMPurify → 替换占位内容（一次 6–12 块，避免长任务 > 16ms）
  ├─ 块内重型语法（KaTeX 公式、Pele Mermaid SVG、highlight.js 代码高亮）**先以源码/占位显示**，
  │   在该块进入视口前 1.5 屏时经 requestIdleCallback({timeout:200}) 或 MessageChannel 分片执行水合：
  │     · KaTeX：动态 import /vendor/katex（首次才加载，不阻塞首屏）→ 逐公式 renderToString → 替换占位
  │     · Pele：动态加载 pele.global.js → 逐图转 SVG（单次 ≤ 2 图/空闲片）→ 加 data-pele-svg 绑定灯箱
  │     · highlight.js：动态加载 → 只高亮当前块代码（单块 > 2000 行先折叠为「显示全部」按钮，按需高亮）
  └─ 水合完成后校正占位高度（ResizeObserver 仅对当前块），避免滚动跳动；锚点恢复按 block id 优先于 scrollRatio
Step 4 滚动进度与恢复
  ├─ onRelocate（节流 300ms）：scrollRatio + 最近已挂载标题 headingId + 最近 block id
  └─ 恢复：先按 block id 挂载到该块（Worker 可只解析目标块前后窗），再按 scrollRatio 微调；字体 ready 后再校正一次
Step 5 编辑器的实时预览复用同一渲染器
  └─ window.__md.renderChunk(mdBlocks[])：仅渲染当前视口附近块 + 懒水合，做到「输入不卡、预览 300ms 内更新」
Step 6 内存与上限
  ├─ 已挂载 DOM 块数不设硬上限，但每块 content-visibility:auto；离开阅读器 destroy 时释放 Worker 与动态库引用
  └─ 单块 > 64KB（例如超大表格/代码）自动再切子块；公式/图表单块超过 40 个公式或 10 张 Mermaid 时插入「点击渲染剩余」按钮
```

- **首屏库延迟**：`marked`（小）随首屏 Worker 加载；`KaTeX`、`PeLe`、`highlight.js`、`DOMPurify` 解析不阻塞首屏；`marked` 在 Worker 中运行（内含脚注扩展），DOM 相关清洗与插入在主线程。
- **降级**：若 `Worker` 创建失败（极旧 WebView）→ 退回主线程 `requestIdleCallback` 分片（每片 ≤ 8ms）解析；仍保持分块挂载。
- **参考与合规说明（重要）**：总体思路参考了 `https://github.com/rikkahub/rikkahub` 的 Markdown/LaTeX 渲染架构（离线 HTML 脚手架 + 本地 KaTeX/highlight.js/Pele + 分隔符预处理），但 **rikkahub 为 AGPL-3.0 强传染协议，严禁复制其任何源码/样式/脚本进入本项目**；我们只借鉴公开思路，全部使用宽松许可依赖（KaTeX MIT、highlight.js BSD-3、Pele MIT、marked MIT、DOMPurify Apache-2.0/MPL-2.0），LaTeX 分隔符预处理（`$…$` / `$$…$$` / `\(…\)` / `\[…\]`，代码区保护、货币 `$5` 误判规避）由本项目**独立编写并单元测试**（见附录/测试清单）。

**Markdown 专用样式（在 §6.6 reading.css 基础上追加，`md.css` 约 120 行）**

```css
/* 任务列表：只读自定义勾选 */
.sf-task { display:inline-flex; width:1.05em; height:1.05em; margin-right:.4em; vertical-align:-.15em;
  border:1.5px solid var(--sf-muted); border-radius:4px; align-items:center; justify-content:center; }
.sf-task[data-checked="1"] { background:var(--sf-accent); border-color:var(--sf-accent); }
.sf-task[data-checked="1"]::after { content:""; width:.28em; height:.55em; border:solid #fff; border-width:0 1.8px 1.8px 0; transform:rotate(42deg) translateY(-.05em); }
li.sf-task-item { list-style:none; margin-left:-1.2em; }
/* Callout：无底色，2dp 左侧色条 + 13sp 标题（图标内联 SVG） */
.sf-callout { margin:1em 0; padding:.15em 0 .0 12px; border-left:2px solid var(--sf-callout-color, var(--sf-accent)); }
.sf-callout__title { display:flex; align-items:center; gap:6px; font-family:var(--sf-font-sans);
  font-size:.76em; font-weight:600; letter-spacing:.02em; color:var(--sf-callout-color, var(--sf-accent)); text-transform:uppercase; margin:.2em 0 .35em; }
.sf-callout__title svg { width:15px; height:15px; }
.sf-callout[data-type="note"]    { --sf-callout-color:#007AFF; }
.sf-callout[data-type="info"]    { --sf-callout-color:#6C6C70; }
.sf-callout[data-type="tip"]     { --sf-callout-color:#34C759; }
.sf-callout[data-type="warning"] { --sf-callout-color:#FF9500; }
.sf-callout[data-type="danger"]  { --sf-callout-color:#FF3B30; }
/* 表格横向滚动容器：方角、无阴影、无卡片底 */
.sf-table-wrap { overflow-x:auto; -webkit-overflow-scrolling:touch; margin:1em 0; }
.sf-table-wrap table { display:table; width:max-content; min-width:100%; margin:0; }
/* 公式：块级横向滚动；行内不换行拆开 */
.katex { font-size:1.02em; }
.katex-display { margin:.9em 0; padding:2px 0; overflow-x:auto; overflow-y:hidden; }
.sf-math-error { font-family:var(--sf-font-mono); color:#FF3B30; font-size:.86em; white-space:pre-wrap; }
/* 代码块：语言标签 + 复制按钮 + 横向滚动；hljs 双主题 */
.sf-code { margin:1em 0; background:#F6F6F8; overflow:hidden; }
.sf-code-bar { display:flex; align-items:center; justify-content:space-between; padding:6px 10px 4px 12px;
  font-family:var(--sf-font-sans); font-size:11px; color:var(--sf-muted); }
.sf-copy-btn { border:0; background:transparent; color:var(--sf-accent); font-size:12px; padding:6px 8px; min-height:28px; font-family:var(--sf-font-sans); }
.sf-code pre { margin:0; background:transparent; padding:4px 12px 12px; overflow-x:auto; }
/* highlight.js 主题映射（不引外部主题 css，直接覆盖变量） */
.hljs { color:#1C1C1E; background:transparent; }
.hljs-keyword,.hljs-selector-tag,.hljs-literal { color:#9B2393; }
.hljs-string,.hljs-attr,.hljs-template-tag { color:#C41A16; }
.hljs-number,.hljs-built_in { color:#1C00CF; }
.hljs-comment { color:#6C6C70; font-style:italic; }
.hljs-title,.hljs-function { color:#326D74; }
.hljs-type,.hljs-class { color:#5C2699; }
html[data-theme="graphite"] .sf-code, html[data-theme="oled"] .sf-code { background:#1C1C1E; }
html[data-theme="graphite"] .hljs, html[data-theme="oled"] .hljs { color:#EDEDED; }
html[data-theme="graphite"] .hljs-keyword, html[data-theme="oled"] .hljs-keyword { color:#FF7AB2; }
html[data-theme="graphite"] .hljs-string, html[data-theme="oled"] .hljs-string { color:#FF8170; }
html[data-theme="graphite"] .hljs-number, html[data-theme="oled"] .hljs-number { color:#D9C97C; }
html[data-theme="graphite"] .hljs-comment, html[data-theme="oled"] .hljs-comment { color:#98989D; }
html[data-theme="graphite"] .hljs-title, html[data-theme="oled"] .hljs-title { color:#6BD5E1; }
html[data-theme="graphite"] .hljs-type, html[data-theme="oled"] .hljs-type { color:#D9A0FF; }
/* 脚注引用与脚注区（脚注正文默认折叠为原生卡，末尾区保留给导出/回看） */
.sf-fnref { color:var(--sf-accent); text-decoration:none; font-size:.72em; vertical-align:super; padding:0 .18em; }
.footnotes { font-size:.86em; color:var(--sf-muted); border-top:1px solid rgba(60,60,67,.18); margin-top:2em; padding-top:.8em; }
.footnotes li { margin-bottom:.5em; }
/* 标题锚点闪显 */
@keyframes sf-flash { 0% { background: rgba(0,122,255,.22); } 100% { background: transparent; } }
.sf-flash { animation: sf-flash 1.2s ease-out; border-radius:2px; }
/* 长文性能 */
#sf-flow > * { content-visibility: auto; contain-intrinsic-size: auto 48px; }
```

- **进度持久化**：`Locator{type:'DOM_RANGE', value: JSON{"scrollRatio":0.412,"headingId":"h-12-第3章","block":37,"offset":0}, percent}`；`percent` 直接取 `scrollRatio`（或按标题字数加权，取简单可靠的前者）。
- **Copy**：点击复制按钮 → `onCopyText(text)`（截断到 64KB）→ 原生 `ClipboardManager` + `MochiToast`「已复制」；ie button 文案 1.2s 变「已复制」。
- **安全**：DOMPurify 是最后一道闸；所有 `data-sf-*` 属性只作事件路由，原生侧不信任其中的任何 HTML；脚注 `html` 仅纯文本/受控富文本，原生 `AnnotatedString`/`SelectionContainer` 渲染，不回注 WebView。
- **与 v0.3 的关系**：保留《随身书房架构与功能指南》与旧样张的 Pele 两张流程图测试用例，逐张对照 v0.3 截图 `attachments/2026-12-20/05_Pele流程图_手机.png` 确认 Android 版观感不降级。

#### 6.5.3 PDF —— `PDF.js 3.11.174`：文字型「书级结构化重排」+ 原版画布；扫描/图片型原版高清移动适配

**识别（导入时 + 首次打开前 2s 快速探测）**
- 用 PDF.js `getDocument` 取前 3 页 `getTextContent()`：若「有效字符（非空白）中位 < 40 字/页」且文本覆盖 bbox 面积 < 页面面积 2% → `IMAGE`（扫描/图片型）；否则 `TEXT`（文字型，含插图/矢量图也走 TEXT 管线，图块单独抽）。结果写入 `books.metaJson`（`pdfKind`、`pageCount`）。
- **文字型**：呼出态顶部胶囊 `原版｜书级重排`（默认 `书级重排`）；**扫描/图片型**：不显示切换胶囊（没有可重排文字），直接以原版高清页面打开，呼出态仅显示 13sp 灰字「扫描件 · 原版高清」。**不接 MinerU 或任何云端扫描 PDF 解析，不做 OCR。**

**原版画布（文字型）**：`page.render({canvasContext, viewport})` 懒渲染（可视页 ±1 预取，DPR 上限 2.0，默认适应宽，缩放 100%–300% 双指）；`getTextContent` 叠透明文本层（选词/高亮/搜索）；页间 12dp 冷灰缝（OLED 8dp `#1C1C1E`）；切页 150ms 内出图（缓存上一页位图）。

**扫描/图片型 PDF（原版高清页面 + 移动端适配）**
- **自适应宽**：默认 fit-width（页面宽 = 屏宽，高按比例）；竖屏可读。
- **可选切白边**：呼出态小胶囊开关「裁剪白边」（每书记忆，默认关）；开启后采样页面边缘最亮色为底色，向内求非背景内容包围盒并四周留 2% 余量，按此裁剪渲染，提升小屏文字占比。
- **双指无损缩放 / 双击缩放**：捏合 1×–5×（以手指中心为锚）；缩放过程用 GPU 变换跟手，**松手后按新缩放级别重新栅格化当前可视区域**（更高 DPR / 原分辨率瓦片，不把低清位图硬拉大）；双击在 1×↔2.2×（以双击点居中）切换；放大后惯性拖拽平移 + 边界回弹；缩放 > 1× 时横向拖拽用于平移，不触发翻页。
- **顺滑翻页**：默认横向滑动翻页（follow-the-finger + 弹簧落位，预取 ±1 页）；可选垂直连续滚动；页间 8dp `#1C1C1E`/`#F2F2F7` 缝。
- **点击全屏灯箱预览**：单击页面（非拖拽、非双指）→ `media:openLightbox`（`kind:'image'`，当前页高清图；1–8× 捏合、保存 PNG、分享；灯箱内左右滑切相邻页，§3.12）。
- **缓存**：页面渲染位图 / WebP 进 `cacheDir/pdf` LRU 200MB；`onTrimMemory` 释放不可见页；超大文件（> 100MB）提示「文件较大，已分块加载」。

**书级结构化重排管线（文字型，硬指标：与 EPUB 完全一致的书级体验）**

```text
输入：PDF.js pdf 文档（Worker 中）+ 基础 URL https://reader.local/book/{id}/reflow/
Step 1 逐页提取（Worker，可分片让出主线程）
  ├─ page.getTextContent() → items: { str, transform[6], width, height, fontName, hasEOL }
  │     ├─ 基线 y 聚类成 line；x 间距 > 0.35 × 字高 判词间/栏间距
  │     └─ styles[fontName] → fontFamily（serif/sans/mono/italic/bold）+ 近似字号（transform 缩放）
  ├─ page.getOperatorList() → 收集 paintImageXObject / constructPath / paintInlineImageXObject 的变换矩阵与 bbox
  │     └─ 合并重叠 bbox（并查集/间隔 < 6pt）→ 图形簇（cluster）；剔除全页背景矩形、细长分隔线（< 2pt）、页眉页脚区
  └─ page.getViewport({scale}) → 页面宽高（pt）
Step 2 清洗与结构化（纯函数，可单测）
  ├─ 页眉/页脚剔除：位于页顶/底 6% 区；且（≥ 50% 页面重复出现 归一化文本）或 纯页码（"12" / "- 12 -" / "第 12 页"）→ 丢弃
  ├─ 跨页断行合并：行末连字符（英文）去连字；行尾非句末标点 且 下一行首字母小写 → 合段；中文无空格直接拼接
  ├─ 段落合并：同一栏内，行距 < 1.25 × 行高、左缩进一致、上一行未到栏右缘 85% → 同一段
  ├─ 字号统计：按字符数加权取众数 = 正文字号 bodySize；≥ bodySize × 1.2 或（加粗且短行且上下空白大）→ 标题
  │     └─ 标题级别：按字号聚类（H1..H3），连续同字号同页封顶 3 级
  ├─ 列表：行首匹配 • · ▪ ◦ - – — * 或 1. / 1) / (1) / （1） / ① → ul/ol；连续同前缀样式归同列表
  ├─ 引用/图注：字号 < bodySize×0.92 或 居中短行紧邻图形簇 → figcaption / blockquote
  ├─ 多栏检测：同页出现 2 个稳定 x 簇（每簇宽 ≥ 页面 35%）→ 先左栏自上而下再右栏（仅当文字非跨栏标题）
  └─ 表格/公式低置信块：检测到多列对齐（≥3 列 x 位置跨 ≥3 行对齐）或数学符号密度高 → 标为 lowConfidence 图形块（不强行还原）
Step 3 图形/插图按原顺序插回
  ├─ 对每个页面的图形簇：把 page 以 scale = clamp(1600px / 页宽pt, 2.0, 3.0) 离屏 canvas 渲染一次
  ├─ 按 cluster bbox（扩展 4pt 留白）裁剪 → PNG 编码 → 上传保存在 reflow/img/{page}_{idx}.webp（长边 ≤ 2048；纯矢量也可转 PNG 即「高清图片」）
  ├─ 跳过 < 24×24pt 的小图形（项目符号、装饰线、脚注分隔线）与 与正文文字 bbox 重叠 > 70% 的水印
  └─ 按 (页, y, x) 排序 → 在正文流中插入 <figure><img data-sf-media="image" src="reflow/img/page_idx.webp" alt="第 p 页插图"><figcaption>…</figcaption></figure>
Step 4 组装语义章节 HTML
  ├─ 章节：优先 pdf.getOutline()（标题 + dest → page + y 坐标映射到 block 锚点）；无大纲则按 H1/每 new page 的首个 H1 切章；再否则每 8–12 页或每个 H1 一组
  ├─ 输出：reflow/manifest.json {algoVersion, sha256, pageCount, chapters:[{title,page,anchor,href}], stats}
  │        reflow/ch_0001.html …（每章结构化 HTML，含 data-sf-block 稳定 ID：page-lineIndex 哈希）
  └─ 每块 <section class="sf-rf" data-sf-page="17" data-sf-block="…">
Step 5 交给统一阅读排版层
  └─ PDF 书级重排复用与 EPUB「阅读器重排」完全相同的 #sf-flow 容器、reading.css、主题、字号 14–24、
     行高、页边距、宋/黑双体、对齐缩进、长按高亮五色/笔记、书签、目录、书内搜索、图片灯箱、进度记忆；
     Aa 面板全功能可用；「原版查看本页」小胶囊挂在 lowConfidence 块右上角。
```

- **性能与体验**：Worker 里按页产出，**边解析边读**——先渲染前 2–3 章（≤ 400ms 首批可读），后续章节后台继续写入 `files/books/{id}/reflow/`；进度用 bridge `onReflowProgress({phase, done, total})` 驱动原生 `MochiWavyProgressRing`（仅首次）；完成后写 `metaJson.reflowReady=true`，二次打开直接读缓存（< 150ms 首屏）。图片生成用 `createImageBitmap` + `OffscreenCanvas.convertToBlob({type:'image/webp', quality:.86})`。
- **可信度兜底**：识别到表格/公式等低置信块 → 该块渲染为**高清裁剪图**（视觉保真）并在右上角提供 20dp「原版查看」小胶囊（点击切回原版画布并跳到该页）；呼出态顶部 `原版｜书级重排` 一键切换；切换按页百分比映射并保留当前 `PDF_RF` 定位（`page` → 原版页码）。
- **缓存失效**：`algoVersion` 变化或源文件 sha256 变化 → 重跑并覆盖 `reflow/`；清理缓存时一同清。
- **可选原生预处理（🔶 二期）**：`ReflowPreprocessWorker` 用 PDFBox-Android 在后台对超大 PDF（> 150MB 或页数 > 800）做同样的结构提取并缓存，WebView 启动时直接读结果；一期 PDF.js Worker 已足够。
- **定位器 `locatorType = PDF_RF`**：`value = JSON {"page":17,"block":"b_17_3","offset":42,"chapter":4,"percent":0.32}`；书签/高亮用同结构 + `range:{"startBlock","startOffset","endBlock","endOffset"}`；由于重排结果由「算法版本 + 源 hash」确定，缓存重建后定位稳定。选区高亮渲染在同一 `#sf-flow` DOM 上，与 MD/DOCX/TXT 共用一套 `DOM Range` 序列化逻辑。

#### 6.5.4 DOCX —— `mammoth.js 1.8.0`

- `mammoth.convertToHtml({arrayBuffer})` → 得到语义 HTML（标题/列表/表格/图片 base64）→ **白名单净化**：只保留 `h1–h6,p,ul,ol,li,blockquote,table,thead,tbody,tr,td,th,img,strong,em,code,pre,figure,figcaption,a,br,hr,sup,sub,span`；剥离所有 `on*`、`style`（保留 `font-weight`? 统一由阅读 CSS 控制，直接剥离）、`javascript:`；`img` 的 base64 转 blob 并存 `extracted/media`，`data-sf-media="image"` 可点灯箱。图片单张 > 8MB 压缩为 WebP；无图片/超大（> 50MB）提示。
- 输出进入 `#sf-flow`（与 MD 共用阅读排版 CSS），目录取 h1–h3，定位器 `DOM_RANGE`（`chapter:block:offset`，块 ID 由 DOMParser 后按顺序生成 + 内容哈希短码，保证确定）。
- 失败兜底：提示「DOCX 解析失败，可在电脑端转 PDF/EPUB 后导入」；不弹乱码。

#### 6.5.5 TXT —— 编码探测 + 章节规则 + 分块注入

- **编码**：先看 BOM（UTF-8 / UTF-16LE / UTF-16BE）→ 再 `juniversalchardet` 探测（GB18030 / Big5 / Shift_JIS / EUC-KR / Windows-1252）→ 校验：UTF-8 严格解码失败则回退探测结果 → 统一转 UTF-8 存 `files/books/{id}/utf8.txt`（或内存分块流式转码）。无法解码时用 `GB18030` + `REPLACEMENT` 并提示。
- **章节规则（内置预设按顺位）**：
  1. `^\\s*(第[零一二三四五六七八九十百千万两〇0-9]+[章节回卷集部篇])(\\s|$|[：:·.、])`
  2. `^\\s*(序章|序言|楔子|引子|前言|后记|尾声|番外[一二三四五六七八九十0-9]*)(\\s|$|[：:])`
  3. `^\\s*(Chapter\\s+\\d+|CHAPTER\\s+\\d+|Part\\s+[IVXLC0-9]+|卷[零一二三四五六七八九十百0-9]+)`
  4. `^\\s*[0-9]{1,4}[、.．]\\s*\\S`（仅当行短于 30 字且前后空行）
  - 一行匹配且长度 ≤ 40 字 → 章标题；用户可在目录 Sheet 底部「章节规则」里选预设（🔶 自定义正则，借鉴 Lumi TXT 目录规则思路）。
- **分块注入**：按章切分后，每章按 **64KB** 切块；正文容器只保留当前块 ±1 块，滚动到边界时通过 `onRelocate` 指示追加下一块（`IntersectionObserver`），避免一次渲染 10MB 单章卡死；目录/进度用 `chapterIndex + charOffset`；定位 `TXT_POS = {"chapter":12,"offset":1840,"percent":0.31}`。
- **排版**：与 MD 共用 `#sf-flow` 阅读 CSS（首行缩进 2em、段距 0.75em、标题居中 1.4em）。

#### 6.5.6 引擎版本与更新策略

- `foliate-js`：M0 锁 commit（写 `NOTICE`），每季度评估一次升级；升级必须跑 EPUB 回归样本集（见 §10.5 测试书单：弹出脚注、SVG、竖排/配图、复杂 CSS、大书 10MB）。
- `PDF.js 3.11.174`：与纯 Web 版一致，已验证在旧 WebView 可用；不盲目升 4.x（ESM + `Promise.withResolvers` 对老内核不友好）。
- `marked 12.0.2`、`Pele 1.13.0`、`mammoth 1.8.0`、`JSZip 3.10.1`、**`KaTeX 0.16.x`**、**`highlight.js 11.x`**、**`DOMPurify 3.x`**：与 v0.3 `vendor/` 同源的直接复用（附许可）；KaTeX 字体 woff2 随包本地化（无外网）。
- **WebView 最低版本门槛**：`WebViewCompat.getCurrentWebViewPackage()` 主版本 < 105（Chromium 105）→ 启动提醒 + 设置页黄色提示「请更新 Android System WebView」（或 Chrome）。理由：`Array.prototype.at` 等现代 API（foliate-js 旧内核坑 `#146`）、CSS `:has`/`content-visibility` 等；最小版本以 M0 实测为准，写进常量 `MinWebViewMajor = 105`。

### 6.6 阅读排版 CSS 规范（阅读器重排 / MD / DOCX / TXT / PDF 书级重排共用）

> 文件：`assets/reader/css/reading.css`。由 `ReaderStyle` 注入 CSS 变量；**书版原排版模式不加载本文件的规则**（只注入 §6.5.1 的主题层）。

```css
/* ===== 变量（由 bridge applyStyle 写 <html style="--sf-*"> 或 style 标签） ===== */
:root {
  --sf-canvas: #FFFFFF;      /* 晨白 #FFF / 冷灰 #F2F2F7 / 石墨 #1C1C1E / OLED #000 */
  --sf-ink: #000000;         /* OLED 下 #EDEDED */
  --sf-muted: #6C6C70;       /* 副信息/图注 */
  --sf-accent: #007AFF;      /* 链接/选区/指针（OLED #0A84FF） */
  --sf-hl-yellow: #F8E8A0;   /* 其余四色同 §4.1 */
  --sf-font-reading: "Noto Serif SC", "Literata", "Songti SC", serif;
  --sf-font-sans: "Noto Sans SC", system-ui, sans-serif;
  --sf-font-mono: ui-monospace, "JetBrains Mono", monospace;
  --sf-fs: 19px;
  --sf-lh: 1.7;
  --sf-ps: 0.75em;
  --sf-margin-x: 24px;
  --sf-indent: 2em;
  --sf-letter-spacing: 0;
}

@font-face { font-family: "Noto Serif SC"; src: url("/fonts/NotoSerifSC-400.woff2") format("woff2"); font-weight: 400; font-display: swap; }
@font-face { font-family: "Noto Serif SC"; src: url("/fonts/NotoSerifSC-700.woff2") format("woff2"); font-weight: 700; font-display: swap; }
@font-face { font-family: "Noto Sans SC";  src: url("/fonts/NotoSansSC-400.woff2")  format("woff2"); font-weight: 400; font-display: swap; }
@font-face { font-family: "Noto Sans SC";  src: url("/fonts/NotoSansSC-700.woff2")  format("woff2"); font-weight: 700; font-display: swap; }
/* Literata 同理（unicode-range 只覆盖拉丁，不抢中文） */

html, body { margin: 0; padding: 0; background: var(--sf-canvas) !important; color: var(--sf-ink) !important; }
body {
  font-family: var(--sf-font-reading);
  font-size: var(--sf-fs);
  line-height: var(--sf-lh);
  padding: 10px var(--sf-margin-x) calc(28px + env(safe-area-inset-bottom));
  -webkit-text-size-adjust: 100%; text-size-adjust: 100%;
  font-kerning: normal; font-feature-settings: "palt" 1;
  line-break: strict; overflow-wrap: break-word; hyphens: auto;
  text-align: justify;
  letter-spacing: var(--sf-letter-spacing);
  overflow-x: hidden;
  overscroll-behavior: none;
}
/* 标题：≤ 正文 1.5 倍、无装饰线、居中一章标题 */
h1, h2, h3, h4, h5, h6 { font-family: var(--sf-font-reading); text-indent: 0; color: var(--sf-ink); }
h1 { font-size: 1.5em; line-height: 1.35; font-weight: 700; text-align: center; margin: 1.2em 0 .8em; }
h2 { font-size: 1.24em; line-height: 1.4; font-weight: 700; margin: 1.15em 0 .6em; }
h3 { font-size: 1.1em; font-weight: 700; margin: 1.0em 0 .5em; }
p { margin: 0 0 var(--sf-ps); text-indent: var(--sf-indent); orphans: 2; widows: 2; }
p:first-of-type, h1 + p, h2 + p, h3 + p, li p, blockquote p, figcaption { text-indent: 0; }
.sf-left { text-align: left; }
blockquote { margin: 1em 0; padding: 0 0 0 14px; border-left: 2px solid var(--sf-muted); opacity: .82; text-indent: 0; }
hr { border: 0; height: 1px; background: currentColor; opacity: .12; margin: 1.6em 0; }
img, svg, video, canvas { max-width: 100%; height: auto; }
figure { margin: 1.1em 0; text-align: center; }
figcaption { font-family: var(--sf-font-sans); font-size: .78em; line-height: 1.5; color: var(--sf-muted); margin-top: .5em; }
/* 链接：清晰强调色 + 下划线 + 足够热区 */
a { color: var(--sf-accent); text-decoration: underline; text-decoration-thickness: 1px; text-underline-offset: 2px;
    cursor: pointer; -webkit-tap-highlight-color: transparent; touch-action: manipulation;
    padding: .12em 0; }
a:active { opacity: .55; }
/* 选区/高亮 */
::selection { background: rgba(0, 122, 255, .22); }
.sf-hl { background: var(--sf-hl-yellow); border-radius: 2px; }
.sf-hl[data-color="green"] { background: #C9E9C0; } /* OLED 用 0.30 alpha 版本 */
.sf-hl-note { border-bottom: 1.5px dotted var(--sf-accent); }
/* Markdown 代码块/表格/公式 */
pre { font-family: var(--sf-font-mono); font-size: .82em; line-height: 1.55; background: #F6F6F8; color: #1C1C1E;
      padding: 12px 14px; overflow-x: auto; margin: 1em 0; tab-size: 2; }
code { font-family: var(--sf-font-mono); font-size: .88em; }
:not(pre) > code { background: #F2F2F7; padding: .1em .35em; border-radius: 4px; }
table { border-collapse: collapse; width: 100%; font-size: .9em; margin: 1em 0; display: block; overflow-x: auto; } /* 无圆角容器 */
th, td { border-bottom: 1px solid rgba(60,60,67,.18); padding: 8px 10px; text-align: left; vertical-align: top; }
th { font-weight: 600; }
th:first-child, td:first-child { padding-left: 0; }
/* Pele 流程图：透明底、不加卡、可点开灯箱 */
figure.sf-diagram { margin: 1.2em 0; }
figure.sf-diagram svg { display: block; margin: 0 auto; background: transparent; }
/* 图片可点灯箱的首帧提示 */
[data-sf-media] { -webkit-user-drag: none; }
/* 焦点模式（🔶） */
.sf-focus p { opacity: .25; transition: opacity .18s; }
.sf-focus p.sf-current { opacity: 1; }
/* 深色主题（石墨/OLED）下：代码块/行内代码同步反色；白底图片降亮度 */
html[data-theme="graphite"], html[data-theme="oled"] { color-scheme: dark; }
html[data-theme="graphite"] pre, html[data-theme="oled"] pre { background: #1C1C1E; color: #EDEDED; }
html[data-theme="graphite"] :not(pre) > code, html[data-theme="oled"] :not(pre) > code { background: #2C2C2E; }
html[data-theme="graphite"] th, html[data-theme="oled"] th,
html[data-theme="graphite"] td, html[data-theme="oled"] td { border-bottom-color: rgba(255,255,255,.14); }
html.sf-dim-media img, html.sf-dim-media svg { filter: brightness(.84); }
/* 首字下沉（仅英文书，reflow 模式） */
p.sf-dropcap:first-letter { float: left; font-size: 3.2em; line-height: .9; padding-right: 6px; font-weight: 600; }
```

- **字体切换**：`--sf-font-reading` 改成 `"Noto Sans SC", sans-serif` 即黑体；`font-display: swap` 先显示系统 `serif`。
- **主题层变量映射**（Native 写 `<html data-theme>` + CSS 变量）：晨白 `canvas #FFF / ink #000`；冷灰 `#F2F2F7 / #000`；石墨 `#1C1C1E / #FFF`；OLED `#000 / #EDEDED`；`hl` 色在深色下用 0.30 alpha。
- **书版原排版主题层（`theme-layer.css`，约 40 行，与上面分开）**：只含 `html, body` 背景、`.sf-ink-fix`、`html.sf-dim-media img/svg`、`.sf-link-fix`（对比度不足时 `color: var(--sf-accent) !important; text-decoration: underline`）；**不含**任何字体/字号/边距/缩进/行高规则。
- **禁止**在正文加：卡片底色、圆角、阴影、装饰线、悬浮 `+`/`−` 缩放按钮（灯箱替代，§3.12）。

---

### 6.7 书内与 Markdown 超链接统一分流（硬规范）

> 原则：**正确渲染所有 `<a>`（清晰强调色 + 下划线 + 足够点击热区），按链接类型精确分流，绝不让外链把用户踢出阅读器、打断阅读进度。**

| 链接类型 | 判定（引擎 DOM） | 行为 | 阅读状态 |
|---|---|---|---|
| **书内锚点**（`#fn-1`、`#note3`、`#chapter2`） | `href` 以 `#` 开头且同文档 | 引擎 `scrollIntoView({behavior:'smooth', block:'start'})`，目标元素加 `.sf-flash` 1.2s 蓝色淡出；不改地址栏、不重载 | 原地平滑跳转；「返回上一位置」栈压入跳转前位置 |
| **EPUB `noteref` 脚注**（`<a epub:type="noteref">` / `role="doc-noteref"`） | `epub:type` 含 `noteref` 或 `role=doc-noteref` | 阻止默认跳转 → 引擎取目标脚注净化文本 → `reader:footnoteTap{href, html, title}` → **原生底部脚注预览卡**（§3.7.3，与 Markdown 脚注共用）；卡片「在原书查看」可选 → `goTo(href)` | 不跳页、不丢位置；关闭卡片回到原段落 |
| **Markdown 脚注 `[^1]`** | 点击 `.sf-fnref` | 同上：`reader:footnoteTap{href:"#fn-1", html:<li id="fn-1"> 净化文本, title:"脚注 1"}` → 原生预览卡 | 同上 |
| **书内跨章链接**（EPUB 指向另一 spine 文档 / Markdown 相对 `.md` 锚点） | 同源 `reader.local` 且属于本书资源 | 引擎内部 `goTo(href)`；无目标时 Toast「本书没有这个跳转」 | 压入「返回上一位置」栈 |
| **外部联网 `http(s)://` 链接**（书内、Markdown、DOCX、TXT、长文 HTML 中均同） | 引擎/原生识别非本书、非内部源 | **JSBridge `reader:linkExternal{href, text}` → 原生 `MochiBrowserState.open(href)` 打开 `mochi-compose` 官方 Safari 级 `MochiBrowserSheet`**（顶圆底方、母页缩退 0.93×、锁标域名、`×` / `↻` / 底部 `< >` 与 分享/浏览器打开/`…` 双玻璃胶囊，`…` 菜单含 刷新 / 复制链接 / 请求桌面网站 / 在默认浏览器中打开）。**绝不直接 `Intent.ACTION_VIEW` 踢回外部浏览器**。阅读器保持挂载在 Sheet 之后（不销毁 WebView、不停表、不重载书） | 关闭 Sheet 后回到原句原位置；进度不变 |
| **非 http(s) 协议**（`mailto:`、`tel:`、`intent://`、自定义 scheme） | 其他协议 | 引擎不直接导航；发 `reader:linkExternal{scheme}` → 原生 `MochiDialog` 确认「要在系统应用中打开吗？」→ 允许才 `Intent`（`mailto/tel` 仅白名单，`intent://` 一律拒绝） | 取消即原地 |
| **图片链接**（`<a><img></a>`） | `a` 包裹媒体 | 优先按链接分流；灯箱只响应不在 `<a>` 内的图片/ SVG（外链图片链接点击 → 浏览器 Sheet；内部锚点图片 → 平滑跳转） | — |
| **`javascript:` / `data:text/html`** | 任何 | 引擎与 DOMPurify 双重剥离，永不执行 | — |

**引擎侧拦截（示意，delegated listener，捕获阶段）**

```ts
flow.addEventListener('click', (e) => {
  const t = e.target as Element;
  const fn = t.closest<HTMLElement>('.sf-fnref');
  if (fn) { e.preventDefault(); bridge.emit('reader:footnoteTap', footnotePayload(fn)); return; }
  const media = t.closest<SVGElement | HTMLImageElement>('[data-pele-svg], img[data-sf-media]');
  const anchor = t.closest<HTMLAnchorElement>('a[href]');
  if (media && !anchor) { e.preventDefault(); bridge.emit('media:openLightbox', mediaPayload(media)); return; }
  if (!anchor) return;
  const href = anchor.getAttribute('href') || '';
  if (href.startsWith('#')) { e.preventDefault(); smoothGotoAnchor(href); return; }
  if (/^https?:\/\//i.test(href)) { e.preventDefault(); bridge.emit('reader:linkExternal', { href, text: anchor.textContent?.slice(0, 120) ?? '' }); return; }
  if (href.startsWith('javascript:')) { e.preventDefault(); return; }
  // 其余（mailto/tel/相对跨章等）交给 adapter 判断
  e.preventDefault(); routeOtherLink(href, anchor);
}, true);
```

**原生侧（阅读器路由内，官方 `MochiBrowserSheet` 原样调用）**

```kotlin
@Composable
fun ReaderScreen(bookId: String, nav: MochiNavigator) {
    val browser = rememberMochiBrowserState()               // 官方 0.6.6 状态
    val vm: ReaderViewModel = hiltViewModel()
    Box(Modifier.mochiSheetBackdrop(browser.sheetState)) {  // 母页缩退 0.93×
        ReaderContent(vm = vm, onOpenExternal = { url, title ->
            browser.open(url)                               // https://… → Safari 级内嵌浏览器 Sheet
        })
    }
    MochiBrowserSheet(
        state = browser,
        behavior = MochiBrowserDefaults.behavior(           // 默认即符合截图：底栏双胶囊 + 更多菜单
            dismissStyle = MochiBrowserDismissStyle.Close,
            externalPolicy = MochiBrowserExternalPolicy.Ask, // intent:// 等一律弹确认或拦截
            showBottomBar = true,
            collapseBarsOnScroll = true,
        ),
        onDismiss = { vm.onExternalBrowserDismissed() },
    )
}
```

- 外链 Sheet **不销毁阅读 WebView**；`onDismiss` 仅记录（不重载）。阅读计时在外链浏览期间可暂停（`kind=EXTERNAL` 不计入 `reading_sessions`），返回继续。
- **书版原排版下的链接样式**：默认保留出版方链接样式；仅当链接色与当前画布对比度 < 3:1 或未带下划线时，加 `.sf-link-fix{color:var(--sf-accent)!important;text-decoration:underline}` 确保可识别。阅读器重排/Markdown/DOCX/TXT 一律用 §6.6 `a` 样式（`--sf-accent` + 1px 下划线 + 0.12em 纵向 padding 热区）。
- 原生层 `MochiBrowserSheet` 的 `ProvideMochiBrowserUriHandler` 同时包住阅读器里的 Compose 文本链接（脚注卡里的 URL 等），保证所有 `http(s)` 同源处理。
- **验收**：任意 EPUB/MD 外链点击 → 官方 `MochiBrowserSheet` 弹出（不是系统浏览器）；`…` 菜单含刷新/复制链接/请求桌面网站/在默认浏览器打开；关闭后回到原句；进度、书签、高亮均未丢。

### 6.8 JSBridge 消息契约（Kotlin ⇄ JS 唯一通道）

**通道与命名**

- 双向都走**单一入口**，减少 `@JavascriptInterface` 暴露面与 ProGuard 规则：
  - Web → Native：`window.ShufangNative.postMessage(jsonString)`（`@JavascriptInterface fun postMessage(msg: String)`），信封 `{v:1, type:"<domain>:<event>", payload:{…}}`。
  - Native → Web：`window.__reader.invoke(method, payloadJsonString)`（经 `evaluateJavascript("window.__reader&&window.__reader.invoke('${method}', ${JSON.stringify(payload)})", null)`，结果可选回调 `window.__onInvokeResult(callId, ok, err)`）。
- 只注册在 `reader.local` 引擎 WebView 上；迷你应用有独立 `MiniAppJsBridge`（§7.6，默认不注册）。
- 所有入口在 `ReaderJsBridge` 内做：**origin 校验**（`webView.url` 必须 `https://reader.local/` 开头或为空初始加载）、**信封校验**（`v==1`、`type` 白名单）、**长度限额**、**每类事件最小间隔**、**主线程 `Dispatchers.Main` 派发**、**try/catch 全包并记本地日志**。
- 字符串上限：`selection.text ≤ 8KB`、`footnote.html ≤ 32KB`、`svg ≤ 512KB`（超过则拒绝并提示「图过大，无法预览」）、`search query ≤ 128 字符`、`toc/results ≤ 500 条`、`lightbox.src` 必须是 `https://reader.local/` 下相对路径引用或 `data:image/…`（≤ 8MB）或 `blob:` 不传（改为传资源路径）。
- JSON 用 `kotlinx.serialization`（`ignoreUnknownKeys = true`、`coerceInputValues = true`），DTO 放 `web/bridge/ReaderDtos.kt`。

#### 6.8.1 Web → Native 事件表

| `type` | payload 关键字段 | 限频 | Native 处理 |
|---|---|---|---|
| `reader:ready` | `{engineVersion, webviewMajor, capabilities:[…]}` | 一次 | 置 ready；下发 `open(bookCtx)`（若尚未下发）；启动预热后的首章注入 |
| `reader:relocate` | `Locator{type, value, percent, chapterIndex, chapterTitle, page, totalPages, pdfPage?}` | 250–500ms | 更新 `ReaderUiState` 进度条/页脚；`ProgressRepository.saveThrottled`；**返回手势开始/commit 时强制 flush** |
| `reader:toc` | `{items:[{id,label,level,href,page?,percent?}]}` | 一次/模式切换 | 存 `books.metaJson` 缓存 + 目录 Sheet |
| `reader:selection` | `{text, rect:{x,y,w,h}(CSS px), cfiRange?, color?}` | 即时（合并 16ms） | 原生选区胶囊锚定（§6.9）；无选区发 `reader:selectionCleared` |
| `reader:footnoteTap` | `{href, html(纯文本/受控), title, source:"epub"\|"md"}` | 200ms | 弹原生 `FootnoteCard`；压入返回位置栈 |
| `reader:linkExternal` | `{href, text?}` | 200ms | 阅读器内 `browser.open(href)` → 官方 `MochiBrowserSheet` |
| `reader:linkInternal` | `{href, locator?}` | 200ms | 引擎已处理则仅压栈记录返回位置 |
| `media:openLightbox` | `{kind:"svg"\|"image", svg?:string, src?:string, title, anchor:{scrollRatio}, index, total, page?}` | 300ms | 原生全屏灯箱（§3.12）；关闭回原 anchor |
| `reader:searchResults` | `{queryId, items:[{excerpt(highlighted spans plain), locator, chapterTitle, percent}]}` | — | 搜索 Sheet 列表 |
| `reader:copyText` | `{text}`（≤ 64KB） | 300ms | `ClipboardManager` + `MochiToast`「已复制」 |
| `reader:layoutModeChanged` | `{mode:"original"\|"reflow"}` | — | 更新 UI 状态 + toast |
| `reader:pdfModeChanged` | `{mode:"original"\|"reflow"}` | — | 更新顶部胶囊 + 保存 `reading_progress.mode` |
| `reader:reflowProgress` | `{phase:"extract"\|"images"\|"html", done, total}` | 100ms | `MochiWavyProgressRing` / 小进度条；完成后隐藏 |
| `reader:annotationTap` | `{id}` | — | 高亮/笔记编辑 |
| `reader:error` | `{code, message, fatal:boolean}` | 1s | 非致命 toast；致命 → 错误空状态 + 重试 |
| `reader:capabilities` | `{formats:[…], features:{katex:true, pele:true, curl:…}}` | 一次 | 诊断/设置页 |

#### 6.8.2 Native → Web 方法表

| `method` | payload | 说明 |
|---|---|---|
| `open` | `{bookId, kind, url, locator, style, layoutMode, pdf?:{kind, mode}, txt?:{encoding, chunkBytes}, highlights:[…]}` | 打开一本书；引擎返回 `reader:ready` 后调用一次 |
| `applyStyle` | `StylePayload{theme:"daylight"\|"coolGray"\|"graphite"\|"oled", canvas, ink, accent, fontSize, lineHeight, paragraphSpacing, marginX, fontFamily:"serif"\|"sans", justify, indent, bold, pageTurnMode, focusMode, textZoom?}` | 16–32ms 节流；书版原排版只应用 canvas/ink/accent/textZoom（+审计） |
| `setLayoutMode` | `{mode:"original"\|"reflow"}` | EPUB 等：在原位重建 view 并回 CFI |
| `setPdfMode` | `{mode:"original"\|"reflow"}` | 仅文字型 PDF |
| `setPdfCropWhite` | `{enabled:boolean}` | 扫描型 PDF 切白边 |
| `goTo` | `{locator}` | 目录/书签/搜索/脚注「在原书查看」 |
| `nextPage` / `prevPage` | `{}` | 点击边距/翻页动画提交（跨模式共用） |
| `search` / `clearSearch` | `{queryId, query}` / `{queryId}` | 结果以 `reader:searchResults` 回 |
| `setHighlight` / `removeHighlight` | `{id, locator, color}` / `{id}` | 创建/更新/删除高亮（引擎渲染持久 overlay） |
| `setSelectionAction` | `{action:"copy"\|"highlight"\|"note"\|"dismiss", color?}` | 原生选区胶囊执行后同步引擎状态 |
| `viewPdfPage` | `{page}` | 「原版查看本页」/ PDF 模式切换映射 |
| `trim` | `{level:"uiHidden"\|"complete"}` | 释放不可见页 canvas/位图/objectURL |
| `destroy` | `{}` | 页面卸载前 teardown（remove listeners、blob revoke） |

#### 6.8.3 契约 TypeScript（`reader-src/bridge.ts`，与附录 B 同源）

```ts
export type ThemeName = 'daylight' | 'coolGray' | 'graphite' | 'oled';
export type HighlightColor = 'yellow' | 'green' | 'blue' | 'pink' | 'purple';
export type PageTurnMode = 'scroll' | 'slide' | 'cover' | 'fade' | 'curl';

export interface Locator {
  type: 'EPUB_CFI' | 'PDF_RF' | 'PDF_PAGE' | 'DOM_RANGE' | 'TXT_POS';
  value: string; percent: number; chapterIndex: number; chapterTitle: string;
  page: number; totalPages: number; pdfPage?: number;
}
export interface StylePayload {
  theme: ThemeName; canvas: string; ink: string; accent: string;
  fontSize: number; lineHeight: number; paragraphSpacing: number; marginX: number;
  fontFamily: 'serif' | 'sans'; justify: boolean; indent: boolean; bold: boolean;
  pageTurnMode: PageTurnMode; focusMode: boolean; textZoom?: number;
}
export interface SelectionInfo {
  text: string; rect: { x: number; y: number; w: number; h: number };
  cfiRange?: string; startId?: string; startOffset?: number; endId?: string; endOffset?: number;
}
export interface LightboxPayload {
  kind: 'svg' | 'image'; svg?: string; src?: string; title: string;
  index: number; total: number; page?: number; anchor: { scrollRatio: number };
}
export interface NativeToWebApi {
  invoke(method: 'open' | 'applyStyle' | 'setLayoutMode' | 'setPdfMode' | 'setPdfCropWhite'
    | 'goTo' | 'nextPage' | 'prevPage' | 'search' | 'clearSearch' | 'setHighlight'
    | 'removeHighlight' | 'setSelectionAction' | 'viewPdfPage' | 'trim' | 'destroy',
    payloadJson: string): void;
}
export interface WebToNativeBridge { emit<T extends string>(type: T, payload: unknown): void; }
declare global { interface Window { __reader: NativeToWebApi; ShufangNative: { postMessage(s: string): void }; } }
```

#### 6.8.4 Kotlin 桥接骨架

```kotlin
class ReaderJsBridge(
    private val scope: CoroutineScope,
    private val onEvent: (ReaderEvent) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
    private var lastRelocate = 0L

    @JavascriptInterface
    fun postMessage(raw: String) {
        if (raw.length > MAX_MESSAGE_CHARS) return                    // 例如 1MB
        val env = runCatching { json.decodeFromString<Envelope>(raw) }.getOrNull() ?: return
        if (env.v != 1) return
        scope.launch(Dispatchers.Main.immediate) {
            runCatching { dispatch(env) }.onFailure { logLocal("bridge", it) }
        }
    }
    private fun dispatch(env: Envelope) {
        when (env.type) {
            "reader:relocate" -> {
                val now = SystemClock.uptimeMillis()
                if (now - lastRelocate < 250) return
                lastRelocate = now
                onEvent(ReaderEvent.Relocate(json.decodeFromJsonElement(env.payload)))
            }
            "media:openLightbox" -> { /* 校验 svg 长度/src 前缀 → Lightbox */ }
            // …其余按 §6.8.1 白名单
            else -> Unit                                           // 未知类型丢弃
        }
    }
    companion object { const val MAX_MESSAGE_CHARS = 1_000_000 }
}
```

- **防注入**：Native → Web 一律 `JSONObject.quote` / `json.encodeToString` 后拼成 JS 字面量；绝不把用户字符串裸拼进 JS 代码。
- **ProGuard**：`-keepclassmembers class app.shufang.reader.web.bridge.** { @android.webkit.JavascriptInterface <methods>; }` + `-keep class app.shufang.reader.web.bridge.** { *; }`（附录 A）。
- **完整 JSON Schema 与示例**见附录 B。

### 6.9 手势、选区、脚注、灯箱与剪贴板协作

1. **单击**：JS 统一委托 → 命中 `a` / `noteref` / `.sf-fnref` / `[data-pele-svg]` / `img[data-sf-media]` 时不发 `onTap`；否则发 `reader:tap {zone:'left'|'center'|'right', x, y}`（节流 50ms）。Compose 侧：`center` → 切换 chrome（`TextHandleMove`）；`left/right` → 分页模式/开启两侧边距时 `nextPage/prevPage`（带当前翻页方式动画，含卷曲）。
2. **长按选词**：`selectionchange`（debounce 50ms）→ 取 `Selection.getRangeAt(0)` → 文本（≤ 8KB）+ `getBoundingClientRect()`（CSS px，按 `devicePixelRatio` 换算到 WebView 视图坐标）+ 序列化 Range（EPUB：foliate CFI Range；DOM：块 id + 偏移）→ `reader:selection`。原生用 `MochiContextMenu` 同源白色胶囊（40dp 高，圆角全圆，轻阴影，锚定在选区上方 8dp，超出屏幕则放下方）：第一行 5 个 20dp 色点，第二行图标+文字：高亮 / 笔记 / 复制 / 搜索（🔶 翻译）。点击 → `setSelectionAction` + `highlights` 入库 + `Confirm` 触感 + 引擎立即渲染 `.sf-hl`。点击空白 → `clearSelection`。
3. **脚注**：原生 `FootnoteCard`（`MochiSheet` 或底部浮动卡：顶圆 20dp 底方、最大高 55% 屏、可滚动、左 32dp 圆 `×`、标题「脚注 1」17sp Semibold、正文 15sp/1.6 可选中复制、底部 tonal 小按钮「在原书查看」）。卡片打开时淡出阅读 chrome，关闭恢复；返回键先关卡片（§3.11 优先级 2）。
4. **图片/SVG 灯箱**：`media:openLightbox` → Compose `LightboxOverlay`（§3.12）：原生矢量渲染 SVG（AndroidSVG → `Picture`/`Canvas` 绘制；若 SVG 含滤镜/foreignObject 等不支持特性或解析失败 → 降级为引擎已渲染的 SVG 位图快照：WebView 内用 `XMLSerializer`+`Image` 转 PNG data URL 仅在失败时请求一次）；缩放/拖拽用 `detectTransformGestures` + 惯性衰减 `Animatable` + 边界钳制；双击 `animateTo`；`HorizontalPager` 在多图间切换；关闭传回 `anchor` 不滚动；保存 PNG 用 `Picture` 按 3× 离屏 Bitmap → `MediaStore`；分享 SVG 用 `FileProvider` 临时文件 `image/svg+xml`。
5. **剪贴板**：`reader:copyText` → `ClipboardManager.setPrimaryClip`（Android 13+ 敏感内容不用；普通文本即可）+ `MochiToast`「已复制」；避免 WebView `navigator.clipboard` 权限弹窗。
6. **读屏与无障碍**：阅读 WebView 的 `contentDescription` 由原生 chrome 提供；`MochiSheet`/菜单/灯箱按钮全部中文 `contentDescription`；高亮色点附「黄色高亮」等文字。

### 6.10 预测性返回 × WebView × 官方 MochiBrowserSheet

| 场景 | 返回处理 | 预测性预览 |
|---|---|---|
| 阅读器（无浮层） | Mochi 页面跟手缩退（来源封面/侧推）；`PredictiveBackHandler`/手势开始时 `vm.flushProgressNow()`（NonCancellable + 50ms 快速路径写 Room，再异步补 stats）；取消不丢不重复写；提交后更新 `lastOpenedAt/updatedAt` | 缩回书封/来源卡片，取消弹簧回弹 |
| 阅读器内有灯箱 / 脚注卡 / 选区胶囊 / Aa / 目录 / 搜索 / 菜单 / 对话框 | 只关最上层浮层（灯箱跟手收起；Sheet 跟手下滑）；不动阅读器 | 灯箱缩小淡出 / Sheet 缩退 |
| 外链 `MochiBrowserSheet`（官方） | 官方三层返回：全屏视频 → 网页历史 `goBack()` → Sheet 预测性缩退关闭；关闭后阅读器原位不变 | Sheet 缩退，背后阅读页放大 |
| 迷你应用容器（派生壳，§7.5） | 同官方三层：全屏视频 → `WebView.canGoBack()`（含 SPA `pushState`/`replaceState`）→ `MochiSheet` 预测性缩退关闭（90% 缩放/下滑，取消回弹）；沉浸模式下同样生效 | 网页后退跟手右滑 / Sheet 缩退 |
| 阅读器 WebView 自身 | **不**注册 `BackHandler`；不拦系统返回；返回由 Mochi 路由/覆盖层统一处理 | — |

**提交前落库代码位置（必须）**：`ReaderViewModel` 暴露 `suspend fun flushProgressNow()`：取 `uiState.locator`，`withContext(NonCancellable + Dispatchers.IO)` 写 `reading_progress` 与 `books.lastOpenedAt`；`ReaderScreen` 在 `PredictiveBackHandler(onBackStarted = { vm.flushProgressNowLaunch() })` 与 `DisposableEffect` 的 `onDispose` 双保险调用。取消缩退时已写入的进度=当前位置（无副作用）。

### 6.11 `MochiSheet` 键盘高度配合

- Manifest `android:windowSoftInputMode="adjustResize"`；根 `mochiEnableEdgeToEdge()` + `decorFitsSystemWindows=false`，Compose 用 `imePadding()`（仅给输入区/列表底，不给 Sheet 表面本身）。
- **mochi 0.5.10+ 已修**：系统报告键盘收起后，`MochiSheet` 不再计入残留键盘高度（以前会在面板/浏览器内容下方留一条空白）。0.6.6 包含该修复，直接受益于 Aa/目录/书内搜索/迷你应用表单输入。
- 书内搜索：`MochiSearchBar` 放在 Sheet header 之下并与 `imePadding()` 同步；键盘弹出时隐藏底栏（`MochiTabBar`/迷你应用底胶囊 `mochiHideWhenCovered` 语义）；键盘收起后恢复。
- 迷你应用（WebView 内 `<input>`）：WebView 随 `imePadding` 区域缩高且保持当前焦点元素可见（`scrollIntoView` 由 Chromium 自动处理）；沉浸模式下同样缩高不遮输入框；顶部/底部 chrome 在键盘可见时淡出。
- 禁用「全屏 extract 模式」：`android:imeOptions` 不设 `flagNoExtractUi` 全局，仅 WebView 输入法自然弹出；不申请 `adjustPan`。

### 6.12 预加载、缓存、字体注入、大文件分片与性能预算

| 机制 | 做法 | 预算 |
|---|---|---|
| WebView 预热池 | §6.2：首帧后 1.5s 预热 1 个，60s 过期；省电/低内存不预热 | 打开阅读器省 150–400ms |
| 引擎资源预热 | 引擎页 HTML/JS/CSS 首装从 APK assets 读（< 3ms）；`index.html` 引 `vendor` 全部本地 `defer`；字体 `font-display: swap` + `document.fonts.ready` | 首章可读 ≤ 600ms（1MB EPUB） |
| 字体注入 | `@font-face` 本地 woff2 子集（§4.2）；**书版原排版不注入阅读字体**，只保留书内字体（缺失用系统 serif/sans 兜底）；阅读器重排才启用内置宋/黑体 | 字体总资源 ≤ 12MB；切换字体 ≤ 120ms |
| EPUB 缓存 | 首次打开 `JSZip` 解包到 `files/books/{id}/extracted/`（保留目录结构）；封面抽取 512×768 WebP；`extracted` 冷书 60 天清 | 单本 ≤ 300MB；总 ≤ 1GB |
| PDF 页缓存 | 原版/扫描页位图或 WebP 存 `cacheDir/pdf` LRU；可视页 ±1/±2 预取；缩放松手重栅格化按瓦片缓存 | ≤ 200MB LRU |
| PDF 书级重排缓存 | `files/books/{id}/reflow/`（ch_*.html + img/*.webp + manifest.json）；按 sha256+algoVersion 失效 | 单本 ≤ 400MB；二次打开 < 150ms 首屏 |
| 大文件分片 | EPUB：foliate 流式解压；TXT：64KB 块；MD：按标题分块 ≤ 64KB；PDF：按页/按章按需；DOCX：≤ 50MB 校验 | 单章 DOM ≤ 1.5MB；避免一次渲染 > 2MB HTML |
| 滚动节流 | `onRelocate` 250–500ms；`applyStyle` 16–32ms；`reflowProgress` 100ms；selection 16ms；滚动事件 passive | 长列表/长文 120Hz 掉帧 < 1% |
| 图片解码 | Coil 缓存 128MB；封面降采样 512×768；正文图 `loading=lazy` + `decoding=async` | 大图不 OOM |
| 内存回收 | 退出阅读 2s 内 `destroy()` 或回池；`onTrimMemory` 调 `trim` + 清池；灯箱关闭释放 Bitmap | 见 §9.4 |
| WebView 缓存 | 引擎与书资源走 AssetLoader（APK 内 0 拷贝）；迷你应用由 filesDir 直读；HTTP cache 仅官方外链 Sheet 使用 | 离线可用 |
| 引擎 JS 体积 | `reader-engine.js` 打包（esbuild，minify）目标 ≤ 350KB（不含 vendor） | 解码/执行 < 50ms |

### 6.13 异常处理、兼容与降级

| 故障 | 检测 | 处理 |
|---|---|---|
| System WebView 缺失/被禁用 | `WebView.getCurrentWebViewPackage() == null` 或 `WebViewCompat.getCurrentWebViewPackage` 异常 | 打开阅读/迷你应用时显示 `MochiEmptyState`「系统缺少 WebView，请到应用商店安装/启用 Android System WebView」+ 按钮跳商店/系统设置；书架/设置仍可用 |
| WebView 版本过低 | 主版本 < `MinWebViewMajor`（105，M0 实测定稿） | 设置页黄色提示 + 启动一次 `MochiDialog` 说明并给「去更新」；引擎加载 `polyfill.js`（`Array.prototype.at`、`structuredClone`、`Object.hasOwn` 等最小兜底）后继续尝试 |
| 渲染进程崩溃 | `onRenderProcessGone` | 丢弃实例→新建→恢复 locator；30s 内连续 2 次 → 错误卡 + 重试/回书架（§6.2.3） |
| 主文档加载失败/超时 | `onReceivedError`/`onReceivedHttpError`（主框架）/ 15s 定时 | Compose 错误卡（中文原因 + 重试）；不显示 WebView 默认错误页 |
| JS 未触发 `reader:ready`（引擎初始化卡死） | 8s 超时 | 自动重载引擎页一次；仍失败 → 错误卡「阅读引擎初始化失败」+ 详情（可复制本地日志） |
| 书文件损坏/不合法 EPUB | JS `open` 抛错 → `reader:error{fatal}` | 错误卡 + 「重新导入」；DB `books.status=ERROR` |
| PDF 重排失败 | JS 异常或 30s 无首批章节 | 自动回退「原版画布」+ toast「书级重排失败，已切回原版」 |
| OOM / 低内存 | `onTrimMemory`、`onLowMemory` | trim 引擎 + 清池；PDF 页缓存降为仅当前页；灯箱位图释放 |
| 旋转/分屏/尺寸变化 | `onConfigurationChanged` | WebView 按新宽重排，保持 locator（`onRelocate` 更新）；灯箱/Sheet 状态保持 |
| 进程被杀后恢复 | `SavedStateHandle` 保存 `bookId/locator/mode` | 重进阅读器恢复上次位置（以 Room 为准，SavedState 仅辅） |
| 剪贴板/分享不可用 | 捕获异常 | toast「操作失败」不崩溃 |
| 外部 Intent 异常（无浏览器/无邮件应用） | `ActivityNotFoundException` | toast「没有可处理的应用」 |

### 6.14 WebView 安全清单（验收对照）

- [ ] 所有本地内容只经 `WebViewAssetLoader`（`https://reader.local/`、`https://app-{appId}.local/`），**全局代码无 `file://` 加载**。
- [ ] `allowFileAccess=false`、`allowContentAccess=false`、`allowFileAccessFromFileURLs=false`、`allowUniversalAccessFromFileURLs=false`、`mixedContentMode=NEVER_ALLOW`、`setSupportMultipleWindows(false)`、`javaScriptCanOpenWindowsAutomatically=false`。
- [ ] 非本域请求在 `shouldInterceptRequest` 返回 403，不透传网络（reader 引擎）；迷你应用按权限 `blockNetworkLoads`。
- [ ] 引擎页 CSP 行内/响应头双保险；书内脚本不执行；EPUB 资源消毒；MD 经 DOMPurify；Pele SVG 再次 DOMPurify（SVG profile）。
- [ ] `@JavascriptInterface` 仅 `postMessage(String)` 一个方法；origin 校验；信封白名单；长度限额；节流；未知类型丢弃。
- [ ] `WebView.setWebContentsDebuggingEnabled(false)` release；`usesCleartextTraffic=false`。
- [ ] 外链 `http(s)` 统一官方 `MochiBrowserSheet`；`intent://` 不经手势一律拦截。
- [ ] 没有把任何 WebView 放进 `mochiBackdropSource`（`windowGlass=false` / `MochiMaterialsScope`）。

### 6.15 SAF 直读与 Web Markdown 编辑器宿主协作（实现规范）

#### 6.15.1 SAF 文件直读（免复制）

- **URI 与权限**：授权目录 `treeUri` 经 `ContentResolver.takePersistableUriPermission(treeUri, FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION)` 持久化；每本书/应用保存 `sourceUri`（`DocumentFile` 单个文档 URI）与 `sourceDocumentKey`（DocumentsContract `documentId`，跨重启稳定）。设置页可列已授权目录与「移除授权」。
- **文件读取（Kotlin 侧统一 `SourceReader`）**：`openInputStream(uri)` 流式读；需要给 WebView 引擎的资源（EPUB/PDF/MD/DOCX/TXT）由原生读为字节/临时缓存文件（仅**缓存/变换**，非用户可见副本）后经 `WebViewAssetLoader` 的 `https://reader.local/book/{id}/...` 提供（例如 `source.epub` 缓存到 `cacheDir/books/{id}/source.epub`，按 `sourceLastModified + size + sha` 失效）；Markdown/TXT ≤ 4MB 可直接字符串 `evaluate` 注入 `open` payload（大文件走 cache 文件）。
- **免复制判定**：书架不把授权目录文件拷入 `files/books/`；只存封面缩略与索引缓存（可清）。`BookEntity` 直接复用上游 `sourceUri/sourceParentUri/sourceDocumentKey/sourceLastModified/sourceDisplayName/sourceSha256/isMissing`。
- **变更观察**：
  ```kotlin
  val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean, uri: Uri?) { scheduler.requestScanDebounced(treeUri, 700.millis) }
  }
  resolver.registerContentObserver(treeUri, true, observer)     // 部分提供商只在子文档变更时回调，配合 resume + 每日 WorkManager 扫描
  ```
  扫描用 `DocumentsContract` 递归（深度上限 8、条目上限 20,000）→ 与 DB 比对三态（新增/缺失/变更）→ 事务更新；变更的 Markdown 若在编辑草稿中，保留草稿并标记冲突；变更的 `.zip/.html` 迷你应用标 `needsReimport`，下次打开时从原 URI 流式校验解压并保留同 `appId` 与 localStorage。
- **写入（仅授权 Markdown）**：`resolver.openOutputStream(uri, "wt")`（优先 `openFileDescriptor(uri, "rwt")`）；不支持写时（只读文档提供方）禁编辑并提示；写回前先落私有备份与草稿（§3.13.2）；写后重读校验哈希；异常自动用私有备份回写恢复。**其他格式永不在原位写入。**
- **安全**：所有 SAF 读入的 `.zip/.html` 走 §7.3 同一限额/路径校验流水线（不因「用户自己的文件夹」跳过安全校验）；SAF 文件名仅作为显示文本，不作路径拼接。

#### 6.15.2 Web 编辑器宿主（`https://reader.local/editor/index.html`）

- **宿主**：复用 Reader 的同一 WebView（预热池取出），从 `/engine/index.html` 导航到 `/editor/index.html`（同源 `reader.local`，同一 CSP 与安全配置；**不给**编辑器任何文件系统权限；`allowFileAccess=false` 不变）。退出编辑器时导航回 `/engine/index.html` 并重新 `open(bookCtx, locator)`，不新建 WebView。
- **资源**：`assets/editor/`（选定的编辑器库打包文件 + `editor.css`）+ 共享 `assets/reader/vendor/`（marked/KaTeX/Pele/highlight.js/DOMPurify）+ 共享 `css/md.css` / tokens。编辑器包离线、无 CDN、无字体外链。
- **加载流程**：
  1. 点「编辑」→ 原生（IO）读源文本（≤ 4MB；SAF URI → 字符串，保留 BOM 与换行风格检测结果 CRLF/LF）→ 计算 `baseSha256` → 若存在草稿 `files/md_drafts/{docKey}.draft`（`baseSha == 当前 sha`）→ `MochiDialog`「恢复上次未保存的草稿？」。
  2. 导航 `editor/index.html` → `editor:ready` → 原生调 `window.__editor.load({docKey, fileName, text, baseSha, theme, tokens, toolbar:"mobile"})`。
  3. 编辑器输入 → 内部渲染（chunked）→ 原生侧 `editor:dirty{chars, dirty}` 更新保存按钮；`editor:autosave{text, cursorBlock}` 每 5s/空闲 2s 发草稿（正文全文 ≤ 4MB，超限则仅保存差异提示）。
  4. 点「保存」→ 编辑器 `window.__editor.collect()` 返回全文（或编辑器直接发 `editor:save{text}`）→ 原生执行 §3.13.2 写回链（草稿→备份→冲突检测→写→校验→失败恢复）→ 回发 `editor:saved({ok, newSha, message})` 或 `editor:saveFailed({code})`；成功清草稿、更新 baseSha、按钮回「已保存」。
  5. 点 `×` 且有未保存变更 → 原生 `MochiDialog`：保存 / 不保存 / 取消；返回阅读器时若已保存 → 重载引擎到相同 `scrollRatio`（按 headingId/block 对齐）。

**编辑器 Bridge（复用同一 `postMessage` 通道，`domain = editor:*`）**

| 方向 | 消息 | payload | 说明 |
|---|---|---|---|
| Web→Native | `editor:ready` | `{editorVersion, vendorReady}` | 编辑器初始化完成 |
| Web→Native | `editor:dirty` | `{dirty:boolean, chars:number}` | 更新保存按钮/字数 |
| Web→Native | `editor:autosave` | `{text:string}`（≤ 4MB） | 草稿落盘（节流 5s/2s 空闲） |
| Web→Native | `editor:save` | `{text:string}` | 请求保存（走写回链） |
| Web→Native | `editor:cancelEdit` | `{}` | 用户取消返回，未保存 |
| Web→Native | `editor:linkExternal` | `{href}` | 预览内点外链 → 同 §6.7 官方 `MochiBrowserSheet` |
| Web→Native | `editor:copyText` | `{text}` | 代码块复制 |
| Native→Web | `editor.load` | `{docKey, fileName, text, baseSha, theme, tokens, mode:"split\|edit\|preview"}` | 首次载入 |
| Native→Web | `editor.saved` / `editor.saveFailed` | `{ok, newSha?, code?, message?}` | 保存结果 |
| Native→Web | `editor.applyTheme` | `{theme, tokens}` | 主题切换 |
| Native→Web | `editor.setMode` | `{mode}` | 预览切换按钮 |

- **安全**：编辑器预览每次 DOMPurify；不执行粘贴的 `<script>`；`editor:autosave/save` 的 text 只作为纯文本写入私有文件/SAF 授权原文件；不拼接路径（文件位置由原生 `docKey→uri` 映射）；不暴露 `javascript:`。
- **性能**：18 万字文档进入编辑 ≤ 400ms 可输入（只挂载首屏 + 虚拟滚动/分块）；预览 300ms debounce + 视口分块渲染；编辑期间禁止 `onTrimMemory` 释放编辑器 WebView（由路由保护）。
- **失败**：编辑器库加载失败 → 显示 `MochiEmptyState`「编辑器加载失败」+「重试 / 返回阅读」；正文保持只读不丢；草稿已在原生侧。

---

## 7. 特色专章：网页迷你应用（.zip / .html）运行与安全沙盒设计

> **定位**：把用户自己的 `.zip` 网页应用包、离线迷你 PWA、以及单个 `.html` 文件装进书架，像 App 一样离线安全运行。**它既是离线迷你 PWA 容器，也是优质的本地 HTML 阅读器**（长文 `.html` 在浏览器模式下可主题跟随、字号缩放、记进度、图片点开全屏灯箱）。
> **容器**：**直接复用 `mochi-compose:0.6.6` 官方内置浏览器 Sheet（`MochiBrowserSheet` / `MochiBrowserView`）的 Safari 级效果** 作为 `.zip` / `.html` 迷你应用与离线迷你 PWA 的宿主容器（顶圆底方 Sheet、母页缩退 0.93×、顶部正圆 `×` / 🔒 域名 / `↻`、底部双玻璃胶囊 `< >` 与 分享/信息/`…`、透明下拉菜单、预测性返回三层优先级、Vulkan 安全玻璃）；**仅做一个最小补丁**：给官方 `MochiBrowserSheet`/`MochiBrowserView` 增加两个可选参数（`webViewConfigurer` 与 `requestInterceptor`）以便挂载 `WebViewAssetLoader` 与安全设置（§7.5.2）。

### 7.1 概念模型与用户故事

| 概念 | 说明 |
|---|---|
| 网页迷你应用 | 用户导入的 `.zip` 网页应用包或单个 `.html/.htm` 文件；`type = ZIP \| HTML` |
| 离线迷你 PWA | 含 `manifest.json`（或 `<link rel="manifest">`）的 zip 应用：`isPwa = 1`，**默认全屏沉浸**打开，读 `name/short_name/icons/start_url/theme_color/display` |
| 本地 HTML 阅读器 | 单个 `.html` 长文/导出文章：**默认浏览器模式**（顶底栏）打开，可主题跟随 / 字号缩放 / 记忆滚动进度 / 点图灯箱 |
| 应用根 | `files/miniapps/{appId}/`（解压后的目录，虚拟源 `https://app-{appId}.local/` 的根） |
| 虚拟源 | `https://app-{appId}.local/`（`appId` 12 位小写 hex，`WebViewAssetLoader.Builder().setDomain("app-${id}.local")`）；**永不用 `file://`** |
| 应用数据 | `localStorage`/`IndexedDB`/Cache Storage 按源天然分区（每个 appId 不同 host）；Cookie 禁用 |

**用户故事**：① 把 Vite 打包的 `dist.zip` 拖进/选中导入 → 校验 → 解压 → 书架出现 1:1 G2 图标卡片 → 点开即全屏沉浸运行（无地址栏、无浏览器感）→ 预测性返回先网页后退、到底再缩退关闭。② 把 `魔方求解器.html` / `下潜.html` 导入 → 书架卡片 → 浏览器模式（可切沉浸）→ 离线运行，数据留在本机该应用源下。③ 把 Obsidian Vault 授权给书房 → 其中导出的 `.html` 文章出现在书架「本地 HTML」→ 点开即阅读视图（主题跟随、点图灯箱、记忆进度）。④ 在迷你应用里点链接到外部 `https://…`：按策略拦截并确认（默认离线不联网 → 阻断或仅在本应用 `…` 菜单手动放行）；不踢出书房的阅读上下文。

### 7.2 数据与文件

- DB：`MiniAppEntity`、`MiniAppJobEntity`（§5.5）。
- 文件：`files/miniapps/{appId}/` 为应用根；`files/miniapps/{appId}/.shufang/meta.json`（归一化清单、导入时间、源哈希、条目数、图标信息）与 `.shufang/icon.webp`（192×192）。`.shufang/` 目录在虚拟源中通过 PathHandler 隐藏（`handle(".shufang/...")` 返回 403/404），避免网页读到内部元数据。
- 导入暂存：`cacheDir/miniapp_staging/{jobId}/`（解压全部校验通过后才 `renameTo` 到 `files/miniapps/{appId}/`；失败/取消立即删 staging）。
- 同一应用再次导入（同 `sourceSha256`）→ `MochiDialog`「已存在同一应用」：`保留现有` / `替换（清空该应用数据）` / `取消`；不同 sha 同名 → `保留两份`（新 appId）/ `更新现有`（替换应用文件但**尝试保留 localStorage**，在 meta 记录新旧 appId 相同则保留）。

### 7.3 导入校验流水线（`.zip` 与 `.html`）

```text
[选文件 SAF / ACTION_VIEW / ACTION_SEND / 授权目录扫描]
        │ 第一步：类型嗅探（读前 4KB 魔数 + 扩展名）
        ├─ PK\x03\x04 / PK\x05\x06 → ZIP 路径（可能是 EPUB/CBZ/迷你应用，先化验）
        │     · 含 mimetype=application/epub+zip 或 META-INF/container.xml → 交给书籍导入（EPUB）
        │     · 仅图片且无 html/css/js → 交给 CBZ 书籍导入
        │     · 发现 .html/.htm（或 manifest.json） → 迷你应用（ZIP）
        ├─ 文本且含 <!doctype html>/<html /<svg>/<div …（UTF-8/UTF-16/GBK 解码探测）→ 迷你应用（HTML）
        └─ 其他 → 交给上游 BookImportPipeline（PDF/DOCX/TXT/MD）
        │
Step 1 预校验（不落盘，只读目录 — 防炸弹第一道）
        · 用 ZipFile/ZipInputStream 顺序读 Central Directory：总条目 ≤ 4,096；无加密条目（flag bit 0 = 0）；无 ZIP64 超大（除非单价 ≤ 上限）
        · 路径字符串：长度 ≤ 240；无 \0、无控制字符；反斜杠归一为 /；拒绝绝对路径（/ 开头、盘符 C:）；拒绝任何 ".." 段；目录深度 ≤ 24
        · 符号链接/硬链接：读 Unix external attributes，`(mode & 0170000) == 0120000` → 拒绝
        · 扩展名白名单（见下）；黑名单命中（exe/dll/so/dex/apk/jar/bat/sh/ps1/class/com/scr/msi/lnk/html? 保留 html）→ 拒绝并报 E_BAD_FILE
        · 宣告大小：单文件 ≤ 32MB；总解压 ≤ 256MB
        · manifest.json（可选）：优先取根或 <link rel="manifest"> 指向（必须在根内）；解析 JSON（≤ 64KB）：name/short_name（≤ 80 字符）、icons[]（src 必须在根内且为图片）、start_url（归一后必须落在根内，去掉 fragment）、display ⊆ {standalone,minimal-ui,fullscreen,browser}、theme_color/background_color 合法 #RGB/#RRGGBB
        · 入口判定：优先 manifest `start_url` → 根 `index.html` → 根以外唯一 `.html`（深度 ≤ 2）→ 否则 E_NO_ENTRY（提示「请确认 zip 根目录有 index.html」）
Step 2 流式解压到 staging（边写边复核，防炸弹第二道）
        · 逐条目：规范化相对路径（NFKC 不做，保持原字节；用 Path.resolve().normalize() 后确保 startsWith(stagingReal)）
        · 计数字节：实际写入字节 > 宣告 或 > 单文件上限 → 立即中止删 staging
        · 累计解压字节 > 256MB → 中止
        · 压缩比检查：单条目 (uncompressed/compressed) > 100:1 且 uncompressed > 1MB → 中止；总压缩比 > 50:1 且总量 > 20MB → 中止
        · 条目数 > 4,096 → 中止；出现重复路径 → 后者跳过并警告
        · 不执行任何内容；不保留可执行位（文件权限统一 0600/0700 目录）
Step 3 计算 sourceSha256（原始 zip/html 字节）· 大小/文件数统计
Step 4 PWA/标题/图标提取（见 §7.4）
Step 5 原子提交：staging → files/miniapps/{appId}/；写 .shufang/meta.json；DB 事务写 MiniAppEntity(status=READY)；删除 job
失败：删 staging，MiniAppJobEntity → FAILED + 明确错误码文案（见 §7.3.2）
```

**扩展名白名单**：`html, htm, xhtml, css, js, mjs, json, webmanifest, map, wasm, png, jpg, jpeg, webp, avif, gif, svg, ico, bmp, woff, woff2, ttf, otf, eot, mp3, mp4, webm, ogg, wav, m4a, opus, txt, md, xml, csv, tsv, pdf?（否，PDF 不算网页资源）, glb, gltf, obj, bin（仅当有 gltf）, lottie json`。**禁止**：可执行/库/脚本宿主/安装包/符号链接/嵌套 zip（不递归解压）。

**限额常量（可配置，写 `MiniAppLimits`）**

| 限额 | 值 | 理由 |
|---|---|---|
| `MAX_ENTRIES` | 4,096 | 防条目海量耗尽 inode/DB |
| `MAX_SINGLE_FILE` | 32 MB | 单个资源足够大 |
| `MAX_TOTAL_UNCOMPRESSED` | 256 MB | 磁盘与备份上限 |
| `MAX_COMPRESSION_RATIO` | 100:1（>1MB 条目）；总 50:1（>20MB） | 防解压炸弹 |
| `MAX_PATH_LEN` / `MAX_DEPTH` | 240 / 24 | 防深目录与路径溢出 |
| `MAX_HTML_FILE`（单文件） | 16 MB | 单 html 应用合理上限 |
| `MAX_MANIFEST` | 64 KB | 清单防滥用 |
| `MAX_NAME/URL` | 80 / 2048 字符 | 展示与校验 |

**错误码与文案（必须具体，不许只说「导入失败」）**

| 码 | 文案 |
|---|---|
| `E_FORMAT` | 不是网页应用包（需要 .zip 或 .html） |
| `E_ENCRYPTED` | 这个 zip 有密码保护，请导出无密码版本后再导入 |
| `E_TOO_MANY_FILES` | 文件数 {n} 超过上限 4,096 |
| `E_SINGLE_TOO_LARGE` | 单个文件 {name} 超过 32 MB |
| `E_TOTAL_TOO_LARGE` | 解压后总大小超过 256 MB |
| `E_RATIO` | 检测到异常压缩比（疑似压缩炸弹），已中止 |
| `E_BAD_PATH` | 包内路径不安全（{path}），已拒绝 |
| `E_BAD_FILE` | 包含不支持的文件类型：{name} |
| `E_NO_ENTRY` | 没找到入口页面（请在 zip 根目录放 index.html） |
| `E_MANIFEST` | manifest.json 解析失败：{reason} |
| `E_OUT_OF_SPACE` | 手机存储空间不足（需要约 {size}） |
| `E_IO` | 读写错误，请重试 |

### 7.4 迷你 PWA 增强识别（manifest.json / `<title>` / 图标）

1. **清单发现顺序**：根 `manifest.json` → 根 `site.webmanifest` → 入口 HTML `<link rel="manifest" href="...">`（href 解析后必须在应用根内）→ 入口 HTML `<meta name="application-name">`/`apple-mobile-web-app-title`。
2. **字段提取**（归一化存 `manifestJson`）：
   - `name` / `short_name`（没有则用 `<title>`，再没有用 zip 文件名去扩展名/单文件文件名）。
   - `start_url`（相对 `manifest` 或 `index.html` 所在路径解析；拒绝 `..`、外链、`javascript:`、`data:`；去掉 `#fragment`；必须存在于解压目录；无效则回退 `index.html`）。
   - `display`：`standalone|minimal-ui|fullscreen|browser`（缺省 `browser`）；`isPwa` 判定：有有效 manifest 且（有 `name/short_name` 或 `icons` 或 `start_url`）→ 1；否则 0。
   - `theme_color` / `background_color`：`#RGB/#RRGGBB/#RRGGBBAA` → `themeColor` 仅用于顶栏进度线颜色、应用信息小色点与默认图标底色。
   - `icons[]`：按 `sizes` 解析（`192x192`、`512x512` 优先；`purpose` 含 `maskable` 可作备选），`src` 必须在根内且为图片字节。
3. **图标归一化**：manifest icon → HTML `<link rel="apple-touch-icon">` → `<link rel="icon">` → 根 `favicon.ico` / `icon.png` → 默认 G2 图标（冷灰底 + Lucide 风格文件/终端线框，按 `themeColor` 极淡点缀）。用 Coil 解码 → 居中裁切/补边 → 192×192 WebP（q88）存 `.shufang/icon.webp`；读取所花费时间计入导入进度。
4. **HTML 元数据**：`<title>`（≤ 200 字符）、`<meta name="theme-color">`、`<meta name="description">`（≤ 300 字符，应用信息页显示）；`<link rel="icon">` 同上。
5. **不依赖 Service Worker / 外网安装**：应用包本身离线；`WebViewAssetLoader` 提供安全虚拟 HTTPS 源（`app-{id}.local` 是 secure context），离线资源**直接由本地解包目录秒读**，无需注册任何 Service Worker、不走浏览器安装流程、不访问外网。应用代码里若有 `navigator.serviceWorker.register(...)`，在 `blockNetworkLoads`/本地资源下无实际作用，不阻止也不依赖。

### 7.5 运行容器：官方 `MochiBrowserSheet`（最小补丁）+ 两种模式

#### 7.5.1 为什么必须补两个参数

官方 0.6.6 `MochiBrowserSheet` / `MochiBrowserView` 已自带：顶圆底方 Sheet、母页 0.93× 缩退（`Modifier.mochiSheetBackdrop(browser.sheetState)`）、顶栏 `×` / 🔒 `displayHost` / `↻`、底部双玻璃胶囊（`< >`、分享、在浏览器打开、`…` 菜单：刷新/复制链接/请求桌面网站/在默认浏览器打开）、三层预测性返回优先级（全屏视频 → `goBack()` → Sheet 缩退关闭）、SPA `pushState` 历史跟踪、`_blank`/`window.open` 同 Sheet 内路由、外链深链防劫持、Vulkan 安全玻璃（软件快照双缓冲，不把 WebView 放进硬件捕获树）。**但它的 `WebView` 内核写死为普通网络加载，没有暴露 `shouldInterceptRequest` / `WebViewAssetLoader` 注入点**——本地虚拟源 `https://app-{id}.local/` 无法解析。官方 `openHtml(html, baseUrl)` 只适合内联单页，不能安全承载 zip 应用与沙盒限制。

**处置（ADR-005）**：把官方 `MochiBrowserSheet.kt` / `MochiBrowserView.kt`（及必需的同文件私有辅助，Apache-2.0）**原文件内联**到 `shufang/miniapp/container/`（保留文件头版权与 Apache-2.0 许可），仅做两处最小补丁：
1. `MochiBrowserBehavior` 增加两个可选字段（默认 `null`，不影响官方调用）：`webViewConfigurer: ((WebView) -> Unit)? = null`（设置 `allowFileAccess=false`、`blockNetworkLoads`、安全 WebViewClient/ChromeClient、`addJavascriptInterface` 等）与 `requestInterceptor: ((WebResourceRequest) -> WebResourceResponse?)? = null`（挂载 `WebViewAssetLoader` 并统一 403 非本域请求）。
2. 在创建 `WebView` 后、`loadUrl/loadHtml` 前调用 `webViewConfigurer?.invoke(webView)`，并在其内部 `WebViewClient.shouldInterceptRequest` 首选调用 `requestInterceptor?.invoke(request)`。
其余 100% 保持官方源码、官方玻璃/动效/返回三层优先级/Vulkan 安全实现；在 `SHUFANG_MODIFICATIONS.md` 与文件头注明修改，并向上游提 PR（上游合并后即删内联副本、回到官方依赖）。**普通外链（帮助/许可/文章外链）继续直接调用官方未改动的 `MochiBrowserSheet`。**

#### 7.5.2 容器规格（对齐用户 14:17 真机截图）

输入图：`attachments/2026-12-20/1000128991-6c560d21d14d4db79eead8a9241bcc7c.jpg`（底部双胶囊）、`attachments/2026-12-20/1000128992-d49e45fdd885417aba9d3b9880686581.jpg`（透明菜单）。

| 区块 | 浏览器模式（`BROWSER`：普通本地 HTML 默认 / PWA 手动切回） | 全屏沉浸模式（`IMMERSIVE`：**迷你 PWA 默认**） |
|---|---|---|
| Sheet 外形 | 官方 `MochiSheet` 全高 detent、顶圆底方、抓手；母页挂 `Modifier.mochiSheetBackdrop(state)`（缩退 0.93× + 连续圆角） | 同左（仍是 Sheet 覆盖，母页缩退） |
| 顶栏（56dp） | 左 44dp 正圆玻璃 `×`；中 🔒 + `app-{appId}.local`（或应用名 + 11sp「本地应用」）；右 44dp 正圆玻璃 `↻`；底部 2.5dp 加载进度线（`themeColor` 或 `accent`） | **隐藏**；页面内容延伸至状态栏下（`env(safe-area-inset-top)` 由页面/容器 padding 提供） |
| 底栏 | 左胶囊：`‹` `›`（历史可用性置灰）；右胶囊：`导出来源/分享`、`ⓘ 应用信息`、`…`；滚动下滑自动收起、上滑/到底展开 | **隐藏**；仅保留 32dp 半透明玻璃小圆点（右下 12dp，3s 无操作淡出；点按/边缘轻扫唤出迷你控制条：`×` 退出、`↻`、`ⓘ`、`…`，5s 无操作淡出）；页面滚动/手势完全不被打扰 |
| `…` 菜单（透明磨砂，20dp 圆角，从入口生长） | 刷新；复制应用标识（复制 `app-{id}.local` 非真实路径）；应用信息；**切到全屏沉浸** /（沉浸里反之「切到浏览器模式」）；清空应用数据；导出备份；卸载（红） | 同左 + 「切到浏览器模式」 |
| 不含 | 「请求桌面网站」（本地应用无意义）与「在默认浏览器中打开」（外部浏览器打不开虚拟源）——在本地容器的 `behavior`/菜单里移除或禁用 | 同左 |
| 外部链接 | 默认离线：点击 `http(s)` 链接 → 阻断 + `MochiToast`「此应用为离线模式」；若用户在应用信息开启「允许联网」后才放行，且仍限制在容器内（官方 Sheet 内打开，不踢系统浏览器）；`intent://`、自定义 scheme 一律 `Block` | 同左 |
| 返回（预测性） | 官方三层：全屏 HTML5 视频 → `canGoBack()`（含 SPA）→ Sheet 缩退关闭（90% / 下滑，取消回弹） | 同左（返回优先网页后退，到底缩退关闭） |
| 加载态 | `MochiSkeleton` 或中央花瓣转圈 + 11sp「正在启动应用」；`progress` 0→1 顶部细线 | 同左（无顶栏时用中央加载） |
| 错误态 | `MochiEmptyState`「无法打开这个应用」+ 错误码 + 重试 / 应用信息 | 同左 |
| 键盘 | `imePadding()` 缩高内容区，chrome 随键盘淡出；`MochiSheet` 0.5.10+ 已修残留键盘高度 | 同左 |

- **模式记忆**：`MiniAppEntity.openMode`；切换时写库，next open 生效。PWA 首次导入 `openMode=IMMERSIVE`；`HTML` 导入 `openMode=BROWSER`；用户可在 `…` 或应用信息页改。
- **沉浸模式手势边界**：网页自己的横向轮播/画布手势优先；只有从屏幕右缘 16dp 内起始的轻扫且网页未消费横向手势时才唤出控制条；不拦截页面滚动。
- **本地 HTML 阅读器增强（BROWSER 模式，仅 `HTML` 类型可选 `readingEnhance`）**：应用信息里一个开关（默认开，对交互型 HTML 可关）：「阅读增强」——主题跟随书房（注入最小 CSS：`html{color-scheme}`、页面背景/文字色按主题，仅当页面未声明深色时；不改布局）、字号缩放（`WebSettings.textZoom` 100–160%）、滚动进度记忆（`lastUrl + scrollRatio`，节流 500ms 存 DB，重开恢复）、点图灯箱（注入只读脚本监听 `img` 单击 → `MiniAppJsBridge` 发 `media:openLightbox` — 仅当 `bridgeEnabled` 或被允许的内建只读增强脚本时）。长文章 `.html` 因此获得与阅读器相近的体验。

#### 7.5.3 内容与资源加载

- 虚拟源：入口 URL `https://app-{appId}.local/{startUrl}`（默认 `/index.html`）。
- 资源：`ContainedFileHandler(files/miniapps/{appId})`；`shouldInterceptRequest`：① 非 `app-{id}.local` host → `403` 空响应（记录一次阻断日志，应用信息可看「被拦截的请求数」）；② `.shufang/` 路径 → 404；③ 其余 → 读文件（MIME 表、`X-Content-Type-Options: nosniff`、HTML 响应加 CSP 头）。
- **注入 CSP 头（HTML 响应）**：`default-src 'self' data: blob:; script-src 'self' 'unsafe-inline' 'wasm-unsafe-eval' blob:; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; media-src 'self' data: blob:; connect-src 'self'; frame-src 'self' data: blob:; object-src 'none'; base-uri 'self'; form-action 'none'`；若用户开启 `network` 权限：`connect-src 'self' https: http:` 且 `img-src` 加 `https: http:`，其余不变（外域脚本仍默认不允许，除非应用信息另开「允许外部脚本」——一期不提供，保持简单安全）。
- 大文件视频/音频 `media-src 'self' data: blob:`；WASM 本地可用；`eval` 不允许（`'unsafe-eval'` 不放进 script-src，避免注入；若个别库依赖 eval，导入时警告不支持）。
- **Service Worker**：不依赖；`blockNetworkLoads=true` 时任何外网 SW 脚本无法拉取；本地源下无安装流程。

### 7.6 安全沙盒：多源隔离、权限与可选 JSBridge

#### 7.6.1 隔离模型

| 维度 | 机制 |
|---|---|
| 源隔离 | 每应用独立 host `app-{appId}.local` → `localStorage`/`sessionStorage`/`IndexedDB`/Cache Storage 天然按 origin 分区，**A 应用读不到 B 应用的存储**（同源策略 + 虚拟 host 不同） |
| 与阅读器隔离 | 阅读引擎在 `reader.local`（不同 host、不同 WebView 实例、不同 Profile）；DOM 存储互不可见 |
| 文件隔离 | 每应用只被自己的 `ContainedFileHandler` 服务，根目录 canonical 校验；越界 404；`.shufang` 不可读 |
| 网络隔离 | 默认 `blockNetworkLoads=true` + `shouldInterceptRequest` 非本域 403（双保险）；`network` 权限需用户显式开启 |
| 进程隔离（可选增强） | 迷你应用 WebView 使用独立 `WebView` 实例；`onRenderProcessGone` 只重建容器，不影响阅读器；不共享 WebView 池 |
| 文件选择/下载 | `onShowFileChooser` 默认返回 false（拒绝）；`setDownloadListener` 默认阻断（提示「此应用试图下载文件，已阻止」）；授权后可导出到应用专属 `export` 目录（🔶 二期） |
| 权限请求 | `onPermissionRequest`（摄像头/麦克风/地理位置/通知）默认 `deny`；`onGeolocationPermissionsShowPrompt` 默认 deny；一期不提供授权 UI（保持简单安全），应用信息页列出「该应用未使用任何系统权限」 |
| 弹窗 | `onJsAlert/Confirm/Prompt` 用 `MochiDialog` 原生样式（最多一行标题 + 正文 200 字截断），禁止无限弹窗（单页 > 5 次直接阻止并提示） |
| 剪切板 | 页面读剪贴板需 `navigator.clipboard.readText` → 默认拒绝；写（复制）允许或经 `onCopyText` 提示；`onJsBeforeUnload` 用原生确认框 |
| 多窗口 | `setSupportMultipleWindows(false)`，`target=_blank` 同 Sheet 内打开并进同一历史栈（官方行为）；`window.open` 同理 |
| Cookie | `CookieManager.setAcceptCookie(false)` + `setAcceptThirdPartyCookies(webView,false)`（localStorage 仍可用） |
| 深链 | `MochiBrowserExternalPolicy.Block`（本地容器）：`intent://`、自定义 scheme 一律拦截，不弹外部应用 |

#### 7.6.2 可选最小 JSBridge（默认关闭）

- 默认 `bridgeEnabled = 0`，**不调用 `addJavascriptInterface`**。
- 应用信息页可手动开启「允许与书房通信（实验）」；开启后仅注入 `window.ShufangApp.postMessage(json)`（单一方法），允许事件（全部只读或需确认）：
  - `app:ready`（引擎版本/视口）
  - `app:getTheme` → 原生回 `theme:changed {name, canvas, ink, accent, isDark}`（应用可据此适配深色）
  - `app:setTitle {title≤80}`（仅改变容器顶栏显示，不写文件名）
  - `app:close {}`（等同点 `×`，走正常关闭动画）
  - `app:shareText {text≤8KB}`（原生 `MochiShareSheet` 或系统分享，用户确认）
  - `app:saveFile {name, mime, base64≤4MB}` 🔶 二期（经用户确认写入应用专属导出目录）
- **不提供**（永久黑名单）：任意文件读写、任意 URL 打开（外链仍走白名单策略）、剪贴板读取、联系人/通话/短信、执行 shell、访问其他应用存储、跨应用广播。
- 同样做信封校验、长度上限、origin 校验（`webView.url` 必须 `https://app-{id}.local/`）与主线程派发；ProGuard keep 规则同 §6.8。

### 7.7 生命周期、管理与存储展示

- **统一书架**：迷你应用与书籍同架（分段「全部 / 书籍 / 应用」）；1:1 G2 22% 图标、下方名称 15sp（2 行截断）+ 13sp「本地应用 · 12 MB」；长按 `MochiContextMenu` 预览（图标、名称、版本、大小、离线/联网状态）。
- **打开**：点按 → `MochiSheet` 从图标 G2 形变展开 → 按 `openMode` 进入沉浸或浏览器模式；`lastUrl/lastOpenedAt` 写入。
- **应用信息页（`MochiSheet`）**：图标 + 名称 + 版本 + 大小 + 文件数 + 来源（导入文件名 / 授权目录）+ `isPwa` 标记 + `manifest` 链接（本地只读展示） + 权限开关「允许联网（默认关）」与「允许与书房通信（实验，默认关）」+ 「打开方式：全屏沉浸 / 浏览器」+ 「清空应用数据」（`WebStorage.deleteOrigin(origin)` + 清 `cacheDir/pdf`? 不，清 `WebStorage` 与 `CookieManager`（已禁）→ 保留应用文件，仅清 localStorage/IndexedDB；说明「不会删除应用本身」）+ 「导出备份（zip）」+ 「卸载」+ 「被拦截的请求数」小数。
- **清空 / 导出 / 卸载**：
  - 清空数据：`WebStorage.getInstance().deleteOrigin("https://app-{id}.local")`（若 WebView 正在运行先关闭容器）；`MiniAppDao.updateSize` 刷新；Toast「已清空应用数据」。
  - 导出备份：zip = `manifest.json`（或 `shufang-mini-app.json`）+ 应用根目录（排除 `.shufang/`）+ `meta.json`（含 `name/version/themeColor/isPwa/origin/exportedAt`）→ 写 `files/exports/miniapp-{name}-{date}.zip` 或经 SAF 保存；对本地 HTML 阅读器也适用。
  - 卸载：`MochiConfirmationDialog`「卸载「X」？将删除应用文件与它的全部本地数据（进度/存档），不可恢复」→ 删 DB 行 + `deleteRecursively()` 目录 + `WebStorage.deleteOrigin` + 清 `reader.local` 无关。
- **存储展示**：统计页存储圆环分类「网页迷你应用」= Σ `sizeBytes` + `.shufang` 元数据；分段条与圆环点击可下钻到应用存储明细列表（图标 + 名称 + 大小 + 左滑「清数据」/「卸载」）。
- **导入进度**：校验阶段 `MochiWavyProgressRing`（不确定波）；解压阶段确定 `MochiWavyProgressBar`（或 `MochiWavyProgressRing` 中心百分比）；单文件/总大小、当前条目名 13sp 灰。
- **授权目录中的迷你应用**：书架项标「本地授权目录」；`.zip/.html` 不预解压，首次打开时从 SAF 流式读取并走完整 §7.3 校验解压到沙盒（仍然免手工复制）；源文件 hash/修改时间变化 → 标记 `needsReimport`，下次打开自动重新校验解压（保留 `appId` 与 `localStorage`，失败则保留旧版本并提示）。

### 7.8 威胁模型与测试用例（安全验收硬清单）

| # | 攻击 / 场景 | 期望结果 |
|---|---|---|
| 1 | zip 条目 `../../etc/passwd`、`/abs/path`、`C:\x`、`a/../../b` | 拒绝 `E_BAD_PATH`，staging 删除，无文件写到根外 |
| 2 | zip 含符号链接条目指向 `/data/data/...` | 拒绝 `E_BAD_FILE`/`E_BAD_PATH` |
| 3 | 10GB 零填充高压缩比 zip（炸弹） | 在写入 > 单文件/总量上限或比例阈值时立即中止，磁盘增量 ≤ 256MB，通知明确 |
| 4 | 50,000 个空文件 zip | `E_TOO_MANY_FILES`（不进入解压） |
| 5 | 加密 zip | `E_ENCRYPTED` 不尝试解密 |
| 6 | 嵌套 zip 内再套 zip | 内层 zip 作为普通文件白名单外 → 拒绝或忽略（不解压） |
| 7 | 应用 HTML 中包含 `fetch('https://example.com')`，默认离线 | `shouldInterceptRequest` 返回 403 / `blockNetworkLoads` 生效；应用信息拦截计数 +1；无网络请求出设备（抓包验证） |
| 8 | 应用尝试 `window.location='https://evil.example'` 或 `location.href='intent://...'` | non-local host → 403 空响应/阻断；intent → Block；不离开容器、不启动外部 App |
| 9 | 应用尝试 `window.open('https://…')` / `<a target=_blank>` | 同 Sheet 内路由后仍被源守卫拦截，不打开系统浏览器 |
| 10 | 应用 A 读应用 B 的 localStorage/IndexedDB（用 B 的 host 请求） | 无 CORS/源隔离不可访问；直接导航到 B 的 host 被 403（非本 appId 域） |
| 11 | 应用尝试通过 `file:///data/...` 读私有文件 | 被阻断（allowFileAccess=false + 403） |
| 12 | 应用含 `<script>alert(1)</script>` / 无限弹窗 | 原生 `MochiDialog` 最多 5 次后阻止 |
| 13 | 应用请求摄像头/定位/文件选择/下载 | 全部 deny/阻断并记录，不弹系统权限框 |
| 14 | 应用触及 `.shufang/meta.json` | 404 |
| 15 | 应用请求 `javascript:`/`data:text/html` 导航 | 引擎与策略拦截 |
| 16 | 应用开启 `network` 后访问外域 | 允许 `connect-src http(s)`；外域脚本仍被 CSP 阻止；不自动跳系统浏览器 |
| 17 | 卸载/清空数据后 | origin 存储被清、文件被删；其他应用与书籍不受影响 |
| 18 | 授权目录里的 zip 被外部替换成恶意包 | 下次打开重新走完整校验；不通过则保留旧版本并提示，不执行新内容 |

---

## 8. 统计图表与加载反馈规范

> 用户 14:20、14:21 发来两张 `mochi-compose` 真机示例截图，明确要求「把 iOS 精髓都拿来了」「组件无敌手」。本章把两张图的像素规律落到书房的统计页与全局加载反馈。**所有图表与加载一律用 `mochi-compose:0.6.6` 原生组件，绝不在 WebView 里塞图表库。**

参考输入：
- 图表：`attachments/2026-12-20/Screenshot_2026-12-20-14-20-50-213_ui.feice.mochi.demo-90ac4408f7a74d7794dc6f872ff3a1ba.jpg`
- 加载：`attachments/2026-12-20/Screenshot_2026-12-20-14-21-53-107_ui.feice.mochi.demo-6742e777956840d988709a5180bd9819.jpg`

### 8.1 从截图读出的 9 条图表设计规律

| # | 截图里看到的 | 规范化为书房要求 |
|---|---|---|
| 1 | 页面底 `#F2F2F7`（冷灰分组底），所有图表卡是纯白大圆角卡（G2 26dp），无阴影 | `MochiDefaults.groupedBackground()` + `MochiListCard`；OLED 下卡 `#1C1C1E` |
| 2 | 大标题「图表」+ 每个区块有 13sp `onSurfaceVariant` 小标题（步数 / 气温 / 屏幕使用时间 / 存储空间），直接印在冷灰底上，不在卡里 | `MochiLargeTitleScaffold`；分组小标题用 `MochiDefaults.SectionSpacing`（28dp）留白，**不外包卡片** |
| 3 | 每张卡结构固定：**顶部一行 `MochiSegmentedControl`（本周｜本月 / 堆叠｜并排）→ 主读数（日均 9,411 步）→ 副标题（周一至周日 / 最高 26°, 最低 12°）→ 图表 → 底部 13sp 灰说明小字** | 书房所有图表卡按此骨架（§8.3） |
| 4 | 柱状图：蓝柱 `#007AFF`、柱宽适中、柱顶微圆（≤4dp 不是胶囊）、浅灰虚线横格、**Y 轴刻度在右侧**（11sp 浅灰）、X 轴周一…周日 11sp、无彩色标签 | `MochiBarChart` 配置：单色 `chart1`，右轴，虚线网格，柱子圆角 ≤ 4dp |
| 5 | 折线图：**平滑曲线 + 线下淡蓝渐变阴影**，y 轴右侧（18°–26°），下方 chip 开关（`平滑✓` `阴影✓` `最低温` `圆点`） | `MochiLineChart` + `MochiChip`（选中蓝底白勾，未选灰底） |
| 6 | 堆叠柱：图例在卡左上「● 效率 ● 社交 ● 媒体」小圆点 + 13sp；分段切换「堆叠 / 并排」；柱段间细白缝 | `MochiBarChart` 堆叠/并排两态；`MochiSegmentedControl`；图例圆点 8dp |
| 7 | 圆环：4 段彩色弧，段间留白缝隙，中心两行（「已用空间」13sp 灰 + **162 GB** 22sp Semibold + 「共 256 GB」11sp 灰）；下方两列图例「● 应用 68 GB / ● 照片 46 GB …」 | `MochiSectorChart`；中心三行读数；两列图例；**点扇区高亮该项占比、再点恢复总览** |
| 8 | 每张卡底部都有一句操作提示（「按住柱子左右滑动查看单日步数」「点扇区查看占比，再点一次恢复总览」）13sp 灰 | 书房每张图表卡也要有 1 句 13sp 灰操作提示，不写营销文案 |
| 9 | 全页零阴影、零渐变背景、零营销插画、零彩色角标；主色仅蓝/靛紫/灰/浅蓝 | 书房图表色板只用 `chart1..5`（#007AFF / #5856D6 / #8E8E93 / #64D2FF / #FF9F0A），不引入其他色 |

### 8.2 书房「统计与存储」页面规格（对应 §3.6）

| 区块 | 顶部控件 | 主读数 | 图表组件 | 数据源 |
|---|---|---|---|---|
| ① 阅读时长 | `本周｜本月` `MochiSegmentedControl` | 「日均 42 分钟」`MochiCounterText` + 「周一至周日」 | `MochiBarChart`（7 柱 / 月视图按周或按日自适应 4–6 柱），蓝 `chart1`，右轴 0 / 30 / 60 / 90 分，虚线格 | `reading_records` 按日聚合（上游 `ReadingRecordEntity`）|
| ② 连续与趋势 | 可选 chip `平滑✓` `阴影✓` `最短/最长` | 「连续 12 天 · 最长 21 天」 | `MochiLineChart`（周/月每日分钟，平滑 + 渐变面积 + 圆点可选） | 同上 + 连续天数计算（上游 `ReadStreakCalculator` 可复用） |
| ③ 每日分类 | `堆叠｜并排` | 图例：小说 / 非虚构 / 文档 / 迷你应用（按 `BookEntity.format`/`MiniAppEntity` 归类） | `MochiBarChart` 堆叠/并排两态 | `reading_records` + 格式 join；迷你应用打开计入 `kind` 或单列 |
| ④ 存储空间 | 无 | 中心「已用空间 / 1.24 GB / 共 64 GB」 | `MochiSectorChart` 圆环（书籍 / 网页迷你应用 / 缓存 / 其他）+ 两列图例 + 下方 4 段 `MochiWavyProgressBar` 静态分段条 | 文件系统扫描：`files/books`、`files/miniapps`、`cacheDir`、其它；设备总量 `StatFs` |
| ⑤ 存储明细 | 分段 `书籍｜应用｜缓存` | — | 列表（`MochiListSection`）Top 项 + 每项大小；应用行支持左滑「清数据 / 卸载」 | Room + 文件系统 |
| ⑥ 空状态 | — | — | `MochiEmptyState`「还没有阅读记录」+「打开一本书，开始记录」按钮 | — |

- 图表交互：柱/点按住左右滑动显示该日气泡（「周六 · 95 分钟」）；圆环点扇区高亮并在中心换成该项读数（再点恢复）；整卡 `contentDescription` 提供文字摘要（无障碍）。
- 数据刷新：进入统计页 `Flow` 响应式；跨日 0 点自动重算 `本周` 起点（周一）。
- 性能：聚合查询走 Room SQL（上游 `ReadingRecordDao` 若已有月度汇总则直接用）；绘图帧 ≤ 16ms；`MochiCounterText` 滚数 300ms。

### 8.3 截图中加载组件的逐项落地

| 截图区块 | 观察到的画面 | `mochi-compose` 组件 | 书房使用场景 | 禁止/注意 |
|---|---|---|---|---|
| **转圈** | 一排 4 种尺寸/着色：小灰、中灰、**大号白运转在黑色圆角方选中态**、大号蓝；下方灰色圆角舞台里一个白色圆角方块，内嵌菊花 + 「正在同步」 | 花瓣菊花加载（mochi 的 `MochiRefresh`/Loading 指示系列，M3E 风格 12 瓣；以 0.6.6 实际组件名为准） | ① 字体加载/分页计算时正文中央小号灰菊花（≤ 400ms 不显示，> 400ms 才出现，防闪烁）；② 短操作内联（「正在同步」卡片：`MochiListCard` / 舞台灰底 + 白圆角方块 + 菊花 + 13sp 文案）；③ 表单/搜索正在查询 | 不把整屏盖黑再放菊花；连续加载 > 10s 给文字说明和「取消」；`LocalMochiReduceMotion` 下用静态占位（不转） |
| **按钮里的加载** | App Store 风格行：64dp 圆角方形占位图标 + 标题「Mochi 相册」+ 副标题「照片与视频」+ 右侧胶囊按钮「获取」（蓝字灰底）；下方主按钮「提交」（蓝底白字胶囊）；说明「点「获取」；下载中点中间的方块停止」 | `MochiDownloadButton`（或 `MochiButton` + 内嵌进度环，中间显示停止方块） | ① 迷你应用「导出备份」/ 导入器的「开始导入」？——用 `MochiDownloadButton` 用于**可取消的进度型动作**：导出备份（生成 zip 百分比）、大文件导入/解压、PDF 预解析、WebDAV 手动同步；② 一般提交用 `MochiButton`（`Filled` 蓝底白字，小胶囊不拉满宽）；③ 应用信息里「更新/重新解压」也用下载按钮态 | 下载/解压中点击即**取消**（中间方块），取消后清理 staging 并恢复「重试」；不在按钮里放不确定态菊花 |
| **进度** | 4 个圆环：蓝小环、蓝浅小环、**67%** 蓝弧大环、紫色环；下面三条线：蓝色细进度、紫色粗进度、**分段条**（蓝/靛紫/灰/浅灰）带图例「● 照片 ● 应用 ● 系统 ● 其他」 | 审计环/进度环（`MochiWavyProgressRing` 或 Mochi 线性/环形进度组件，以 0.6.6 实际名为准）+ `MochiWavyProgressBar`（确定态） | ① 迷你应用解压（`MochiWavyProgressRing` 中心 67%）；② 存储分段条（书籍/应用/缓存/其他四色图例）复用截图样式；③ PDF 书级重排进度（细线 2dp 顶部或卡内）；④ 书内搜索索引进度（🔶） | 确定进度必须有真实百分比；不确定态才用波浪/菊花；颜色只用 `chart1..5` |
| **波浪进度** | 两个波浪圆环（蓝 60% 带中心数字；紫无数字）+ 两条波浪线（蓝/紫）+ 分段 `25% / 60% / 100%` 胶囊 + `运行`（蓝）/`暂停`（灰）按钮；说明「暂停或到 100% 时，波浪收平为直线与正圆」 | `MochiWavyProgressRing`、`MochiWavyProgressBar`（M3E 波浪进度） | ① **不确定/长时间后台任务**：导入解压（校验阶段不确定波 → 解压阶段确定波）、WebDAV 同步、大文件哈希计算；② 阅读器打开首章（若 > 400ms 显示波浪环在封面位置）；③ 导出/备份；④ `暂停/继续`：同步/导入可暂停（暂停时波浪收平为直线/正圆，视觉即状态） | 首次进入的普通加载不用波浪（用骨架）；波浪只给**耗时且有进度**的任务；`LocalMochiReduceMotion` 下直接显示静态进度 |
| **骨架占位** | 3 行列表：灰色圆形头像占位 + 标题灰条 + 副标题灰条；底部「重新加载」灰胶囊 | `MochiSkeleton` + `rememberMochiNavSettled()` | ① 在读主屏首帧（封面 + 文字条 + 两卡）；② 书架封面墙首帧（6 个 2:3 封面块 + 文字条）；③ 目录/高亮列表;④ 应用信息/统计卡片加载 | 骨架必须与真实布局同尺寸（不跳版）；最短显示 200ms 防闪；绝不用「转圈 + 空白”；进入动画等 `rememberMochiNavSettled()` 后再开始 |

### 8.4 全局加载反馈使用矩阵（何时用哪种）

| 场景 | 延迟显示 | 组件 | 说明 |
|---|---|---|---|
| 进 App 首帧在读/书架 | 立即（< 200ms 完成则直接真内容） | `MochiSkeleton` | 与真实布局同尺寸；`rememberMochiNavSettled()` |
| 打开的书籍首章加载（EPUB/MD/DOCX/TXT） | > 250ms 才出现 | `MochiSkeleton` 文字条，或中央小灰菊花 | 首章 ≤ 600ms 目标，尽量看不到加载 |
| PDF 首次书级重排 | 立即显示进度（边解析边读） | `MochiWavyProgressRing`（章/页进度）+ 正文已解析部分立即可读 | 先出前 2–3 章；不阻塞阅读 |
| 书籍导入（解析/封面） | 队列行内 | 不确定波浪细条 → 确定百分比 | 导入中心 Sheet |
| 迷你应用导入 | 队列行内 | 校验：不确定波浪环；解压：确定波浪环 + 百分比 + 当前文件名 | §7.7 |
| 同步（WebDAV） | 用户触发后立即 | 「正在同步」灰舞台卡（白圆角方块 + 菊花）或波浪进度 | 参考截图「正在同步」 |
| 导出备份/大文件写出 | 立即 | `MochiDownloadButton`（获取→进度→方块停止） | 可取消 |
| 搜索/筛选 | 不显示（≤ 200ms 出结果） | — | 不闪菊花 |
| 字体加载/重排计算 | > 400ms | 正文中央小号灰菊花 | 文字先以系统字体显示（`font-display: swap`） |
| 外链网页加载 | 立即 | 顶栏 2.5dp 进度线（官方 `MochiBrowserSheet` 内置）+ 内容区 `MochiSkeleton` | — |
| 刷新（下拉） | 手势 | 菊花 / 系统刷新（若采用） | 书房不主推下拉刷新 |

**通用纪律**：① 任何加载指示都必须能被取消或有时限文案（> 10s 给出「正在处理大文件…」说明）；② 禁止同一屏同时出现菊花 + 波浪 + 骨架三种；③ 加载结束用 `MochiBlurVisibility` 淡出，不硬切；④ 省电/低端/减弱动态下动画降级但文字状态保留；⑤ 所有 loading 文案用中文动宾（「正在解压」「正在同步」「正在解析 PDF」），后面不加三个点装饰或最多一个省略号。

### 8.5 验收要点

- [ ] 统计页在晨白 / 冷灰 / 石墨 / OLED 四主题下与截图气质一致：冷灰底 + 白卡（OLED 黑底 + `#1C1C1E` 卡）、无阴影、无多余颜色。
- [ ] 柱状、平滑面积折线、堆叠/并排柱、圆环全部由 `mochi-compose` 组件绘制（代码里无自绘 Canvas 图表、无 WebView 图表）。
- [ ] 圆环点扇区高亮、再点恢复；柱状按住滑动出单日气泡；每张卡底部有 13sp 操作说明。
- [ ] 骨架/波浪/花瓣/下载按钮/分段进度五种加载全部在对应场景真实出现且可取消/可降级；无闪烁、无「菊花盖全屏」。
- [ ] 18 万字 Markdown、迷你应用解压（30MB）、WebDAV 同步三个耗时场景的加载反馈符合 §8.4 矩阵。

---

## 9. 性能、功耗与稳定性指标

> 工程原则：「最主要的是做性能优化以及渲染引擎的优化。」上游 Lumi_Books 已有 `benchmark/`、`util/performance/**`、`devdocs/STARTUP-DIAGNOSTIC.md`、`devdocs/reader-fluidity-validation.md` 等基线，本项目在沿用其指标口径的基础上加入 Mochi UI、Markdown 流式渲染、迷你应用、PDF 书级重排的预算。

### 9.1 目标设备分档与基线机

| 档位 | 代表 | 用途 |
|---|---|---|
| 主力 / 高刷 OLED | Redmi Turbo 4 Pro 级（骁龙 8s Gen4、1.5K 120Hz OLED、12GB RAM） | 所有 120Hz 指标与发布验收基线 |
| 中端 | 3 年前中端（骁龙 7 系、90/120Hz、8GB） | 主力指标允许 +20% 时间；玻璃自动降级测试 |
| 低端 / 老机 | 4GB RAM、Android 10–11（API 29–30） | 功能完整、GLSL/实色降级、无预热池；不闪退不 OOM |
| 模拟器 | API 34 / 36 AOSP + 最新 System WebView | 兼容与预测性返回自动化 |

### 9.2 启动与页面就绪指标（中端机，P50 / P90）

| 指标 | 目标 | 测量 |
|---|---|---|
| 冷启动到首帧（在读主屏） | ≤ 900ms / ≤ 1.5s | `StartupTimingMetric`（`benchmark/`）+ `adb shell am start -W` |
| 热启动到首帧 | ≤ 350ms / ≤ 600ms | 同上 |
| 首个可交互帧（Tab 可点） | ≤ 1.2s / ≤ 1.8s | Macrobenchmark `FrameTimingMetric` |
| 书架（1,000 本）首屏 | ≤ 400ms / ≤ 700ms | 帧与时间线 |
| 打开 1MB EPUB 首章可读 | ≤ 600ms / ≤ 1.0s | 埋点：点击 → 首个 `reader:relocate`（仅本地日志） |
| 打开 20MB EPUB 首章可读 | ≤ 1.5s / ≤ 2.5s | 同上 |
| 打开 Markdown 长文（见 9.4） | 见 §9.4 | 同上 |
| 打开 PDF 文字型（书级重排首屏） | ≤ 1.2s 首批 2–3 章（已缓存 ≤ 350ms） | `reader:reflowProgress` + first relocate |
| 打开扫描 PDF 首屏页 | ≤ 800ms / ≤ 1.5s | — |
| 冷启动打开迷你应用（已解压 5MB） | ≤ 900ms / ≤ 1.6s | 点击 → 首帧 `onPageFinished` 80% |
| 预测性返回手势首帧响应 | ≤ 1 帧（16.6ms @60Hz / 8.3ms @120Hz） | Macrobenchmark + 人工 |

### 9.3 帧率、滑动与交互

| 场景 | 指标 |
|---|---|
| 封面墙 / 列表滚动（120Hz） | 掉帧率（jank）< 1%；P95 帧时间 < 8.5ms；P99 < 16ms |
| 目录/高亮 1,000 行 `MochiLazy*` 滚动 | 同上 |
| 阅读器滚动（EPUB 滚动模式 / Markdown / PDF 长文） | 掉帧率 < 1.5%；无 > 2 帧连续掉帧；滚动中不触发重排/不重绘模糊 |
| 翻页（平移/覆盖/渐变） | 点击到下一帧视觉变化 ≤ 100ms；动画全程 ≥ 60fps（120Hz 机 ≥ 90fps 平均） |
| 仿真卷曲（上游 paper-curl） | 跟手延迟 ≤ 2 帧；120Hz 机平均 ≥ 60fps；不达标自动降级渐变 |
| 灯箱 1×–8× 缩放拖拽 | 跟手无跳变；缩放/拖拽期间 ≥ 60fps；松手惯性衰减 400ms 内停 |
| Sheet / 菜单 / Tab 切换 | 无掉帧，弹簧可中断无跳变 |
| 统计页 4 张图表 | 首帧绘制 ≤ 250ms；滑动卡片 120Hz 稳定 |
| 迷你应用 WebView 滚动 | 掉帧率 < 2%；不阻塞主线程 > 16ms |

### 9.4 Markdown 长文流式渲染硬指标（用户点名）

测试样本：**18 万字 / 约 600KB `.md`**（含 ≥ 30 个标题、≥ 80 个公式（含块级长公式）、≥ 10 张 Mermaid 流程图、≥ 15 个代码块（含 600 行大块）、表格、脚注、Callout），以及 20 万字长篇小说 `.md`；真机冷开（杀进程后首次）。

| 指标 | 硬指标 | 说明 |
|---|---|---|
| **TTFP（首屏可读）** | **< 300ms（目标）/ 不超 500ms（验收硬指标）** | 从点击书籍到首屏 1–2 屏正文可读（首个 `reader:relocate`） |
| 冷开不卡死 | 全流程 UI 无 ANR、无 > 100ms 主线程阻塞 | Worker 分块 + 首屏 12–24 块 + 占位 |
| 首屏主线程 JS 任务 | 单次 ≤ 50ms；首屏总 ≤ 120ms | 性能 trace 验证 |
| 按需懒水合 | 视口前 1.5 屏才渲染 KaTeX/Pele/hljs；预渲染触发到水合完成 ≤ 100ms | `IntersectionObserver` + `requestIdleCallback` |
| 全渲染完成（后台空闲） | ≤ 6s（不阻塞交互）；内存增量 ≤ 80MB（相对空白引擎） | 分片 8ms/片 |
| 滚动 | 掉帧率 < 1.5%；无空白长条（占位撑高准确率 ≥ 90%） | `content-visibility` + 估算高度 |
| 恢复位置 | 按 block id 恢复误差 ≤ 1 段；`scrollRatio` 误差 ≤ 0.5% | 字体 ready 后再校正 |
| 编辑器打开同文档可输入 | ≤ 400ms | 仅挂载视口 + 分块预览 |
| 预览刷新 | 输入停止 300ms 内更新视口附近块 | debounce + renderChunk |
| 降级 | Worker 不可用时分片主线程仍不卡死 | 每片 ≤ 8ms |

### 9.5 内存与存储预算

| 项 | 指标（PSS / 占用） |
|---|---|
| 空闲（在读主屏，预热池已过期） | ≤ 180MB |
| 空闲（预热池存在 1 个 WebView） | ≤ 260MB |
| 阅读 EPUB（1MB） | ≤ 320MB；退出后 2s 释放回池或销毁，回落到 ≤ 260MB |
| 阅读 18 万字 Markdown | ≤ 360MB（含分块 DOM + Worker） |
| 阅读 PDF（50MB 文字型，书级重排中） | ≤ 420MB；完成缓存后 ≤ 360MB |
| 扫描 PDF 浏览 | ≤ 420MB；页缓存 ≤ 200MB |
| 迷你应用（普通 10MB 应用） | ≤ 280MB；关闭 2s 内 `destroy()` |
| 灯箱（8MB SVG→位图） | 峰值增 ≤ 120MB；关闭立即回收 |
| 统计页 | ≤ 220MB |
| APK 体积 | 目标 ≤ 38MB（arm64 分包 ≤ 28MB）：字体 ≤ 12MB、vendor JS ≤ 3.5MB、上游原包 + mochi 增量；R8 后核对 |
| 磁盘配额 | `cacheDir/pdf` 200MB LRU；`cacheDir/images` 128MB；`miniapps` 单应用 ≤ 256MB；总缓存 > 2GB 提醒；低存储（< 500MB）禁用缓存并提示 |

### 9.6 功耗、发热与玻璃降级

- **玻璃只存在于悬浮控件层**，滚动/沉浸阅读时全部收起（模糊 surface = 0）；同时活跃模糊 surface ≤ 2；不把 WebView 放进 `mochiBackdropSource`（既防 Vulkan 崩溃，也省 GPU 读回）。
- **60 分钟连续阅读（50% 亮度、120Hz 高刷机、EPUB 滚动）**：综合掉电 ≤ 6–8% / 小时（晨白）与 ≤ 5–7% / 小时（OLED 纯黑）；30 分钟温升 ≤ 3°C。Markdown 滚动与 EPUB 接近；PDF 原版 canvas 翻页场景 ≤ 9%/h。
- **省电模式 / 电量 < 20%**：不预热 WebView；`glass_mode=FALLBACK`（`MochiGraphics.glslEnabled=false` + 实色胶囊）；关闭滚动边缘模糊；卷曲自动降级渐变；PDF 预取 ±1 降为仅当前页。
- **后台**：离开阅读器/迷你应用 2s 内停表并释放 WebView；无前台服务常驻（TTS 播放除外，沿用上游 `TtsForegroundService`）；WorkManager 任务仅在充电/空闲执行重扫描与备份。
- **120Hz**：高刷屏不锁 60；通过 `Modifier.mochiVelocityBlur` 仅用于快速 fling（可选），静态不动画时零重绘。

### 9.7 Baseline Profile 与 Macrobenchmark（复用并扩展上游 `:benchmark`）

- 沿用上游 `benchmark/` 模块与 `profileinstaller`；Baseline Profile 覆盖：
  1. App 启动 → 在读主屏（`StartupProfile`）；
  2. 底部 Tab 切换 → 书架网格滚动 →
  3. 打开 EPUB（cover→reader ferry）→ 翻页/滚动 →
  4. 打开 18 万字 Markdown（首屏 + 懒水合）→
  5. 打开迷你应用容器（沉浸）→ 滚动/返回 →
  6. 统计页图表组合。
- Macrobenchmark 用例（`CompilationMode.Partial` + `StartupTimingMetric` / `FrameTimingMetric` / `TraceSectionMetric`）：
  `StartupBenchmark`、`ShelfScrollBenchmark`、`ReaderOpenBenchmark`、`MarkdownLongDocBenchmark`、`MiniAppOpenBenchmark`、`PredictiveBackBenchmark`（返回手势期间帧）；CI 每晚或发版前跑一次并保存 JSON 对比。
- 新增代码不得在 composition/measure 中做 IO、Bitmap 解码或 JSON 解析（上游 `util/performance` 已有 lint/规则可沿用）。

### 9.8 R8 / ProGuard 注意事项

```proguard
# 新增：JS 桥接（名字不能被混淆）
-keepattributes *Annotation*, JavascriptInterface
-keepclassmembers class com.huangder.lumibooks.shufang.web.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.huangder.lumibooks.shufang.web.bridge.** { *; }   # JSON DTO（kotlinx.serialization 已自带规则，显式保留）
# 内联的官方 MochiBrowserSheet（与上游 mochi 的 consumer rules 一致，若缺则）
-keep class ui.feice.mochi.basic.** { *; }
# kotlinx.serialization / Room / Hilt 用官方 consumer rules（上游已有）
# 微信/反射：本项目的 @Serializable DTO 使用 @SerialName 显式命名，防 R8 改字段
```
- release 开启 `isMinifyEnabled = true`、`isShrinkResources = true`；保留上游 consumer rules；`webView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)`。
- 不混淆资源路径（`assets/reader/**` 用 `aaptOptions.noCompress` 对 woff2/pdf worker 可加速）；`vendor` JS 不参与 minify。
- 上游删除依赖后清理残留 keep 规则，避免无效膨胀。

### 9.9 稳定性与可观测（本地优先）

- **无任何第三方上报 SDK**；本地环形日志（最近 500 条/崩溃 50 条，脱敏不含书名/笔记正文），设置→关于可「导出诊断日志」（用户主动分享）。
- 必测异常：`onRenderProcessGone` 恢复、加载超时、损坏 EPUB/PDF/ZIP、OOM/`onTrimMemory`、授权被撤回、磁盘满、旋转、切后台被杀恢复、预测性返回取消、灯箱巨大 SVG、编辑器写回失败恢复。
- 稳定性目标：核心流程（启动→书架→打开书→翻 20 页→返回→打开迷你应用→返回→编辑保存）100 次压测零崩溃、零 ANR；`StrictMode`（debug）无磁盘/网络主线程违规。
- 上游已有测试（数据库迁移、Reader 引擎 bug 回归等）必须持续全绿；新增测试见 §10.5。

### 9.10 性能验收要点

- [ ] `:benchmark` 在基线机跑通 StartUp/滚动/阅读打开/Markdown/迷你应用/预测性返回 6 组并生成 Baseline Profile 随 release 生效。
- [ ] 18 万字 `.md` 真机冷开：TTFP < 300–500ms、无卡死、滚动掉帧 < 1.5%、内存 ≤ 360MB。
- [ ] 1MB EPUB 首章 ≤ 600ms；20MB ≤ 1.5s；PDF 文字型首批 ≤ 1.2s；扫描 PDF 首屏 ≤ 800ms。
- [ ] 120Hz 封面墙与阅读滚动 jank < 1%–1.5%；卷曲不达标自动降级渐变。
- [ ] 60 分钟阅读掉电与温升在 §9.6 范围；阅读/迷你应用退出后 PSS 回落 ≤ 260MB。
- [ ] APK 体积、缓存配额、`onTrimMemory` 回收验证通过。
- [ ] R8 release 包 JS 桥、Room、Hilt、Mochi 内联类正常工作（桥接消息收发、打开书、迷你应用、编辑器保存）。

---

## 10. 开发里程碑、验收清单与风险对策

> 总路线：**基于 `huangder/Lumi_Books`（Apache-2.0）公开仓合规二改** → 先"瘦身 + 换装 + 合规"稳住基座，再用三大独家（网页迷你应用 / Markdown 引擎 / 灯箱 + PDF 书级重排）拉开差距，最后把 SAF 直读与 Markdown 编辑闭环、统计与性能打磨收口。

### 10.1 里程碑总表（13 周，1–2 人节奏；可压缩但退出标准不可跳）

| 里程碑 | 周期 | 目标 | 主要交付 | 退出标准（Exit Criteria） |
|---|---|---|---|---|
| **M0 基线与合规骨架** | W1–W2 | Fork 上游、完成合规与减负、Mochi 骨架跑通 | ① Fork 并记录 `UPSTREAM.md`（仓库 URL + commit SHA + 日期）、保留 `LICENSE`/`NOTICE`/`NOTICE.txt`、新建 `SHUFANG_MODIFICATIONS.md`/`NOTICE-SHUFANG.md`；② `applicationId` 改 `app.shufang.reader`、App 名「随身书房」、去 Lumi 品牌图；③ 删除 `mineru/**`、MinerU Worker/Token、`:third_party:backdrop`、Haze、miuix blur、`LiquidGlass*`、`util/markdown/native/**` + Markwon/JLatexMath/CommonMark、CBR/DOC/RTF/MHTML 路径、`premiumEdition` 门控；④ 加 `mochi-compose/icons/ios:0.6.6`，搭 `shufang/design`（`MochiTheme` + `MochiIosTheme(pureBlackDark=true)`）与 `shufang/navigation`（`MochiNavHost windowGlass=false`、4 Tab 占位页）；⑤ 上游测试 + `:benchmark` 基线跑通并记录；⑥ `MiniAppEntity/MiniAppJobEntity` + Migration N→N+1 + 迁移测试 | 合规文件齐全；`mineru`/backdrop/haze 零引用（grep 为 0）；`./gradlew lint test` 绿；release 包可装；4 个 Tab 空壳在晨白/OLED 可切换；上游 `DatabaseMigrationsTest` + 新迁移测试通过；删除明细写入 `SHUFANG_MODIFICATIONS.md` |
| **M1 阅读核心 + Mochi 换装** | W3–W6 | 把「读」做到 Apple Books 级：UI、EPUB、Markdown、PDF、灯箱、返回 | ① Mochi 重写在读 Home / 书架（**默认 2 列大书封 + 虚拟书脊微物理层** + 全部·书籍·应用 + 3 列/列表备选）/ 搜索 / 设置首屏 / 导入中心（复用上游导入管线）；② 阅读器 Mochi 外壳：沉浸态 + 呼出态四角分工（× / 书签 / 返回上一位置 / `…`）+ 底部细进度条 + `…` 菜单 + Aa Sheet（4 主题卡、字号、字体、翻页 5 模式、书版原排版控件禁用规则）+ 目录/书签/高亮 Sheet + 书内搜索 + 选区白色胶囊 + 脚注卡；③ **预测性返回全量接入**（Manifest、MochiNavHost、优先级 1–11、进度 flush）；④ EPUB：复用上游引擎，**默认书版原排版**（主题审计/缩放/暗色降图），一键阅读器重排；翻页：滚动/平移/覆盖/渐变/**上游 paper-curl 仿真卷曲**；⑤ **Markdown WebView 引擎**：`marked` + 脚注扩展 + 独立 LaTeX 预处理 + **KaTeX** + **Pele** + **highlight.js** + **DOMPurify** + Callout + 外链 `MochiBrowserSheet` + 图片/SVG 灯箱 + **分块流式渲染（Worker + IntersectionObserver + requestIdleCallback）**；⑥ **全屏灯箱**（SVG/图片 1–8×、惯性、双击、切换、保存 PNG/分享 SVG、预测性返回收起）；⑦ PDF：文字型**书级重排**（标题/列表/去页眉脚/跨页合行/插图矢量图高清插入/章节缓存/低置信块原版查看）+ 原版画布；扫描型原版高清移动适配（自适应宽、切白边、无损缩放、翻页、点击灯箱）；⑧ EPUB/MD 的 `MochiBrowserSheet` 外链验证 | 6 格式样本（EPUB3 含脚注/精排、PDF 文字型、PDF 扫描型、18 万字 MD、DOCX、TXT）全部可读；EPUB 默认呈现出版方排版且 OLED 下可读；MD 18 万字冷开 TTFP < 300–500ms 无卡死；灯箱 6 项验收过；预测性返回 6 项验收过；外链全走官方浏览器 Sheet；`./gradlew lint` 通过 `Mochi*` 检查；无 `file://` 加载 |
| **M2 网页迷你应用 + SAF 直读 + Markdown 编辑闭环** | W7–W10 | 三大独家之二与 SAF/编辑闭环落地 | ① 导入校验流水线（ZIP/HTML 嗅探、限额、Zip Slip/炸弹、白名单、错误码文案）；② PWA 识别（`manifest.json` → `<title>` → 图标归一化、`start_url`、`theme_color`、`isPwa`/`openMode`）；③ 容器：内联官方 `MochiBrowserSheet` + `webViewConfigurer/requestInterceptor` 两参数挂 `WebViewAssetLoader`（`https://app-{id}.local/`），沉浸模式（PWA 默认：无栏 + 32dp 悬浮控制条 + 预测性返回三层）与浏览器模式（顶底栏双胶囊 + `…` 菜单）；④ 应用信息页（权限开关、清空数据、导出备份、卸载）、书架「应用」分段、存储占用入 `MiniAppEntity`；⑤ SAF 授权目录：`ACTION_OPEN_DOCUMENT_TREE` 持久化授权、免复制直读 7 种格式、ContentObserver + resume + 每日扫描、`isMissing`/变更失效、授权目录中迷你应用按需解压；⑥ **已授权 Markdown 原位回写安全链**（草稿/备份/冲突三选一/写入校验/失败恢复）；⑦ **Web 编辑器**（cherry-markdown 或 CodeMirror 6 Spike 选型；`editor.html` + bridge；移动工具栏；共享预览渲染器分块；实时预览 300ms；保存闭环）；⑧ 备份扩展 `miniapps/` 与恢复走安全解压 | 迷你应用 18 条威胁测试全过（§7.8）；截图版视觉一致（测试记录或录屏）；三个示例（含 `manifest.json` 的 PWA zip、纯单文件 `.html`、来自授权目录的 `.md`）全流程可演示；SAF 授权目录无副本可读、外部改动自动刷新；Markdown 编辑保存后外部工具看到一致内容，杀进程可恢复草稿，外部冲突三选一正确；写回失败自动恢复原文件 |
| **M3 统计/存储 + 打磨 + 性能与全面验收** | W11–W13 | 收口成熟度：图表、备份、性能、兼容、文档 | ① 统计页（Mochi 柱状/平滑面积/堆叠-并排/存储圆环/分段条/明细/空状态）接入上游 `ReadingRecord` 数据；② 存储管理：清缓存、单应用数据/卸载、备份导出/恢复（含迷你应用）→ 验证；③ 加载反馈全矩阵落地（骨架/波浪/花瓣/下载按钮）；④ 性能：`:benchmark` 扩展 6 场景 + Baseline Profile；跑 §9 全部指标并归档；⑤ 兼容降级：WebView 版本门槛/缺失提示、低端实色、低电量降级、Android 13–16 预测性返回、三键导航；⑥ 编辑器选型定稿与许可证清单；⑦ `SHUFANG_MODIFICATIONS.md`、`NOTICE-SHUFANG.md`、关于页开源许可、README/使用说明更新；⑧ 全量回归 & 发版候选 | §10.3 全部勾选通过；§9.10 性能验收通过；release 包 R8 正常、APK 体积达标；冷启动到 18 万字 MD 全程录屏无卡顿；合规检查 0 违规（无 rikkahub 代码、无闭源模块、无 MinerU、LICENSE/NOTICE 完整）；上游测试 + 新增测试全绿 |

### 10.2 场景级验收清单（逐项打勾）

#### A. 合规与工程

- [ ] `UPSTREAM.md` 记录上游 URL + fork commit SHA + 日期；`LICENSE` / `NOTICE` / `NOTICE.txt` 与上游一致且未被删改；`NOTICE-SHUFANG.md` 与 `SHUFANG_MODIFICATIONS.md` 存在并随发布可查。
- [ ] 修改过的上游文件均带 `Modified by 随身书房` 头注释；`assets/licenses/` 含全部第三方许可；关于页可打开。
- [ ] 无 `mineru`、`premiumEdition`、Lumi 官方版闭源引用；无 `rikkahub` 源码/样式（grep 检查通过，仅文档可提及）。
- [ ] `applicationId = app.shufang.reader`、App 名「随身书房」、图标/启动页无 Lumi 品牌；关于页署名「基于 Lumi_Books（Copyright 2026 Huangder，Apache-2.0）的二改」。
- [ ] 无任何广告/分析/崩溃上报 SDK；`INTERNET` 仅官方外链 Sheet/可选联网/WebDAV 使用。
- [ ] 单模块 `:app`（+ 上游 `:benchmark`、两个 `third_party` 保留模块）；没有新建多余 Gradle 模块；`./gradlew lint` 通过 `Mochi*` 规则；上游与新增测试全绿。
- [ ] 自研/改造代码量落在 20k–40k 量级（超出需复盘是否造轮子；过少需复盘是否缺安全/测试/优化）。

#### B. 功能（按格式与模块）

- [ ] **EPUB 3**：默认**书版原排版**（出版方 CSS/字体/SVG/首字下沉/`noteref` 弹出脚注保留）；Aa 切「阅读器重排」后字体/字号/行高/边距生效；CFI 进度两模式共享；目录/搜索/书签/高亮五色/笔记可用；OLED 下白底图不刺眼（审计反色 + 降亮度）；MOBI/AZW3/FB2/CBZ 走同一引擎可开（🔶 M1 末）。
- [ ] **EPUB 翻页**：上下滚动 / 左右平移 / 覆盖 / 渐变 / 仿真卷曲（上游 paper-curl，保留 NOTICE）五模式可切且保持位置；低端/减弱动态自动降级渐变；卷曲跟手不卡。
- [ ] **Markdown**：强制纯上下连续滚动（无分页选项）；GFM 全套（标题/列表/任务列表/横向滚动表格/删除线/引用/分割线/脚注 `[^1]` 弹原生预览卡不丢位）；KaTeX 行内/块级（长公式横向滚动）；Pele Mermaid 渲染且单击 → 原生 Compose 全屏灯箱；highlight.js 双主题代码高亮（语言标签 + 一键复制 + 横向滚动）；Obsidian Callout（note/tip/warning/info）；DOMPurify 清洗；相对路径图片懒加载 + 点击灯箱；标题大纲抽屉；精确滚动进度持久化与恢复；**18 万字冷开流式分块 TTFP < 300–500ms、无卡死、滚动无明显掉帧**。
- [ ] **PDF 文字型**：默认书级重排（标题/正文/列表/去页眉脚/跨页合行/插图与矢量图高清穿插/章节/目录/搜索/高亮/书签/进度与 EPUB 同层同体验）；低置信块「原版查看」；顶部 `原版｜书级重排` 一键切换且按页百分比映射。
- [ ] **PDF 扫描型**：自动识别 → 原版高清分页（自适应宽、切白边开关、双指无损缩放/双击缩放、顺滑翻页、点击全屏灯箱）；无 OCR / 无 MinerU / 无任何云端解析；显示「扫描件 · 原版高清」。
- [ ] **DOCX / TXT**：DOCX 转语义 HTML 白名单净化；TXT 编码探测（UTF-8/UTF-16/GB18030）+ 章节规则 + 64KB 分块；均可高亮/书签/进度。
- [ ] **超链接**：`<a>` 清晰强调色 + 下划线 + 热区；书内锚点平滑跳转；noteref / `[^1]` 原地脚注卡；外部 `http(s)` 统一弹 `mochi-compose` 官方 Safari 级 `MochiBrowserSheet`（含刷新/复制链接/请求桌面网站/在默认浏览器打开），关闭后回原句，不丢进度；`javascript:` 永不执行。
- [ ] **全屏灯箱**：Markdown Pele SVG / 图片 / EPUB 插图 / 扫描 PDF 页单击 → 原生 Compose 全屏；SVG 矢量无损 1×–8× 捏合 + 惯性拖拽 + 双击切换；多图横向切换；保存高清 PNG（Android 10+ 免存储权限）、分享原 SVG/原图、适应屏幕；预测性返回收起；详情无 `+`/`−` 小按钮替代。
- [ ] **预测性返回**：Manifest `enableOnBackInvokedCallback="true"`；优先级 1–11 全实现；阅读器跟手退回并同步持久化进度（取消回弹不丢）；迷你应用三层（视频 → 网页后退 → Sheet 缩退关闭）；Aa/菜单/对话框/灯箱/脚注卡先关浮层；三键导航回退转场正常。
- [ ] **在读 / 书架 / 搜索 / 统计 / 设置**：按 §3.3–§3.6、§3.10 全部区块与空状态；书架全部·书籍·应用分段；删除确认；导入中心错误码具体。
- [ ] **统计与存储**：周/月阅读时长柱状、日均读数、连续/趋势平滑面积折线、分类堆叠/并排、存储圆环（点扇区高亮再点恢复）、分段条、明细与单应用清数据/卸载；全由 mochi 组件绘制；四主题正常。
- [ ] **加载反馈**：骨架/花瓣/波浪环/波浪线/下载按钮/分段进度按 §8.4 矩阵出现，可取消、可降级、不闪。

#### C. 网页迷你应用与 SAF / 编辑闭环

- [ ] 导入 `.zip`（含 manifest 的迷你 PWA、Vite dist、纯静态多页）与单个 `.html`：全部走 §7.3 校验；超限/恶意包得到具体错误码文案；不产生根外写入。
- [ ] PWA：读 `manifest.json` 得 name/short_name/icons/start_url/theme_color/display；`<title>`/icon 兜底；图标 192×192 G2；**默认全屏沉浸**（无顶底栏，32dp 悬浮控制条 + 预测性返回）；普通单文件 `.html` 默认浏览器模式（顶底栏双胶囊 + `…` 菜单），可手动切换并持久化。
- [ ] 容器直接复用官方 `MochiBrowserSheet` 效果（顶圆底方、母页 0.93× 缩退、锁标 `app-{appId}.local`、`×`/`↻`、`< >`/分享/信息/`…`、透明菜单、Vulkan 安全玻璃）；最小补丁文件带许可与改动注释。
- [ ] 沙盒：`https://app-{id}.local/` 独立源；`allowFileAccess=false` 等全部关闭；默认离线 `blockNetworkLoads=true` + 非本域 403；`localStorage`/IndexedDB 按应用隔源；`.shufang` 404；无 `file://`；离线运行不依赖 Service Worker。
- [ ] §7.8 的 18 条威胁测试全部按期望通过（有测试或手工记录）。
- [ ] 应用信息页：联网/通信开关（默认关）、清空数据（保留应用）、导出备份 zip、卸载（删文件+数据）、被拦截请求数；存储占用计入统计圆环与分段条。
- [ ] 授权目录中的 `.zip`/`.html` 首次打开流式校验解压；源变化自动重导入且保留同 appId 与本地数据；失败保留旧版并提示。
- [ ] **SAF 授权目录直读**：授权目录（含 Obsidian Vault 样本）中 EPUB/PDF/MD/DOCX/TXT/HTML/.zip 全部可读且不在私有目录产生副本；新增/删除/修改 2s 内自动刷新索引；`isMissing` 灰显；撤回授权不崩溃；设置里可移除授权目录且不动原文件。
- [ ] **Markdown 编辑闭环**：阅读器「编辑」入口仅对 Markdown 显示；编辑器 18 万字打开 ≤ 400ms 可输入；工具栏精简可用；实时预览 300ms（KaTeX/Pele/highlight 与阅读一致）；保存 → 私有备份 + 冲突检测 + 覆盖原 SAF 文档（URI 不变）+ 写后校验；外部工具看到一致内容；写回失败自动恢复；草稿恢复；外部冲突三选一；私有副本可另存/导出。

#### D. UI 像素与无障碍

- [ ] 三套主题（晨白/冷灰/OLED，深石墨 🔶）与 §4.1 Token 一致；**零米黄/暖黄/陶土红/灰闷纸壳色块/脏阴影**；无 `#F4ECDC`、`#9A3B2E` 等。
- [ ] 圆角纪律：封面 4dp、卡片 26dp、Sheet 顶圆底方、菜单 20dp、无嵌套圆角/表格圆角/正文圆角；Mochi Lint 通过。
- [ ] 阴影只在悬浮白名单；分割线 0.5dp 内缩；图标全 Lucide（`mochi-icons`），线宽统一，命中区 ≥ 44dp。
- [ ] 阅读器四角分工与 §3.7.3 一致；Aa 面板 4 主题卡真实 `Aa` 预览 + 2.5dp 黑白描边；书版原排版下不可用控件明确置灰。
- [ ] 玻璃仅悬浮控件层；滚动/沉浸自动收起；低端/省电自动降级实色+发丝线；WebView 不在 `mochiBackdropSource`。
- [ ] 无障碍：中文 `contentDescription`、字号放大不破版、图表有文字摘要、减弱动态被尊重、键盘/Esc 可用。

#### E. 测试与质量门禁

- [ ] 单测：`ZipSafety`（路径/炸弹/限额/白名单）、`PwaManifestParser`（start_url/icons/theme/异常）、LaTeX 分隔符预处理（货币误判/转义/code 保护）、`ReflowGrouping`（标题/列表/去页眉脚/跨页合行/图形簇排序）、`LocatorCodec`、`ChapterRegex`、`MarkdownBlockSplitter`（围栏/公式不切碎）。
- [ ] 仪器测试：Room 迁移 N→N+1、迷你应用导入/沙盒（AssetLoader 403/源隔离）、SAF 直读与写回/冲突/失败恢复、编辑器 bridge、预测性返回优先级、灯箱。
- [ ] `:benchmark`：6 场景 + Baseline Profile；指标写入 `docs/性能基线-v1.0.md`。
- [ ] 压测：核心流程 100 次无崩溃/ANR；`StrictMode` 无线程违规。
- [ ] release R8 包全功能回归通过。

### 10.3 风险与对策

| 风险 | 可能性 / 影响 | 对策 |
|---|---|---|
| 上游 Lumi 持续演进导致 fork 合并冲突 | 高 / 中 | 本文档的四象限清单限定改动面（UI 多在新包，旧文件以删为主）；`UPSTREAM.md` 记录基线 SHA；每季度评估一次上游更新（重点看 reader 引擎修复与 `DatabaseMigrationsTest`），不合则不合、安全补丁 cherry-pick 到对应文件 |
| 内联的官方 `MochiBrowserSheet` 补丁随 mochi 升级漂移 | 中 / 中 | 只加 2 个可选参数；文件头标明版本；升级 mochi 时 diff 三处；向上游提 PR（合并后删内联） |
| `mochi-compose` 单人维护/破坏性变更 | 中 / 中 | 锁 0.6.6；0.6.6 起 CI 有公开 API 稳定性检查；升级前看 CHANGELOG + 跑 lint/Baseline；必要时只升版本不改调用面 |
| `rikkahub` AGPL 污染 | 低 / 高 | 硬规矩：不复制源码/样式；CI grep 禁止 `rikkahub` 代码特征；依赖只用 MIT/BSD/Apache 的 KaTeX/highlight.js/Pele；LaTeX 预处理自写并单测 |
| Markdown 长文卡死/OOM（18 万字） | 中 / 高 | §6.5.2 分块流式（Worker + 占位 + 1.5 屏懒水合 + idle 分片 + 首屏库延迟）；`:benchmark` 守门；超 4MB 只读分块 |
| SAF 提供商差异（ContentObserver 不回调、只读、查询慢） | 高 / 中 | 回调 + resume + 每日扫描三保险；700ms debounce；`isMissing` 处理；只读提供方禁编辑；扫描限额（深度 8/条目 20,000）；超时提示 |
| 写回损坏原文件 | 低 / 高 | 四道锁（草稿→私有备份→冲突检测→写入后重读哈希→失败自动回写恢复）；`wt`/`rwt` 模式；测试覆盖失败注入 |
| PDF 书级重排质量不及预期（多栏/表格/公式） | 高 / 中 | 低置信块图片保真 + 「原版查看」+ 一键回原版画布；按页映射；先做头/尾/列表/插图基础；用真实样本（中文论文、带图报告）迭代；不做表格/公式强还原 |
| 扫描 PDF 大文件内存/渲染慢 | 中 / 中 | 每页离屏重栅格化瓦片裁剪、LRU 200MB、预取 ±1、`onTrimMemory` 释放；可选 `subsampling-scale-image-view` 兜底；大文件分块提示 |
| WebView 版本分裂/缺失 | 中 / 中 | 最低版本门槛 105 + 设置页更新引导 + polyfill；缺失时友好空状态；`onRenderProcessGone` 重建 |
| 迷你应用解压炸弹/路径穿越/XSS | 低 / 高 | 双道限额（目录预校验 + 流式复核）、canonical 校验、白名单、DOMPurify、虚拟源隔离、CSP、18 条威胁测试 |
| 编辑器库体积大/移动端体验一般 | 中 / 中 | M0/M2 Spike cherry-markdown vs CodeMirror 6，按包体/打开速度/内存三指标选；关闭其内置外部资源；预览统一走自有管线保证了所见即所得 |
| 全屏液态玻璃耗电/发热 | 中 / 中 | 只允许悬浮控件层；默认 Mochi 自动分档；低电量/省电降级；`windowGlass=false`；Benchmark 监控掉帧与电量 |
| 范围膨胀（TTS、词典、WebDAV、标签、空间等上游功能 Mochi 化） | 高 / 中 | 严格按 §1.4 一期/二期边界；上游功能先「保留能用」，不阻塞主线；Mochi 换装只覆盖核心 6 页 + 阅读器（TTS/词典/空间入口二期再美化） |
| 字体/许可体积与合规 | 低 / 中 | 字体子集 ≤ 12MB、OFL 原文随包；新增依赖逐个登记许可；CI 许可证检查 |

### 10.4 决策记录（ADR）

| ID | 决策 | 理由 |
|---|---|---|
| ADR-001 | **基于 `huangder/Lumi_Books`（Apache-2.0）公开仓合规二改**，不重写底座 | 用户最终拍板；复用其成熟 Room/Hilt/导入/EPUB/标注/卷曲/TTS/WebDAV/备份/benchmark；合规边界清晰（不碰闭源官方模块） |
| ADR-002 | UI 主力锁 `mochi-compose:0.6.6`（`mochi-icons`/`mochi-ios` 同版）+ Compose/M3E 底座 + `miuix` 仅后备 | 0.6.6 CI 公开 API 稳定性；自带 Safari 浏览器 Sheet、图表、加载、骨架、预测性返回；用户实测效果震撼 |
| ADR-003 | 拆掉上游 `backdrop`/Haze/重度全屏玻璃，玻璃只留悬浮控件层并自动分档降级 | 省 GPU/电；用户明确反对重度实时液态玻璃 |
| ADR-004 | 阅读与迷你应用内容核 = Android System WebView + `WebViewAssetLoader`；禁 `file://` | 零 C/C++；源隔离与沙盒；APK 轻 |
| ADR-005 | 迷你应用容器**内联官方 `MochiBrowserSheet` 0.6.6 源码 + 仅加 `webViewConfigurer`/`requestInterceptor` 两参数**；向上游提 PR | 直接复用官方 Safari 级效果；0.6.6 未暴露 AssetLoader 钩子；最小补丁+可回收 |
| ADR-006 | 迷你应用虚拟源 `https://app-{appId}.local/`；默认离线；PWA 默认全屏沉浸，普通 HTML 默认浏览器模式 | 每应用天然隔源；`manifest.json` 识别；沉浸像独立 App，HTML 文章可读 |
| ADR-007 | EPUB 默认「书版原排版」+ 一键「阅读器重排」；翻页 5 模式（含上游独立解析 paper-curl 直接复用） | 不洗掉精排；用户要求含仿真卷曲且不自研曲面 |
| ADR-008 | PDF：文字型书级重排（复用上游 PDFBox 提取 + 增强插图/结构化 + 与 EPUB 同层排版）+ 原版画布；扫描型原版高清移动适配；**不接 MinerU/云端/OCR** | 用户硬需求 + 减负 + 隐私 |
| ADR-009 | Markdown 纯上下连续滚动（禁分页）+ `marked`+脚注+自写 LaTeX 预处理+KaTeX+Pele+highlight.js+DOMPurify+Callout + 分块流式渲染 | 用户最重视；Pele 实测满意；18 万字不卡死；AGPL 隔离（不抄 rikkahub） |
| ADR-010 | 超链接统一分流：内部锚点/脚注原地；外链一律官方 `MochiBrowserSheet` | 用户硬规范；不打断阅读进度 |
| ADR-011 | 全屏原生 Compose 灯箱（SVG/图片/扫描页）替代正文内嵌 `+`/`−` | 用户点名缺陷；矢量无损 1–8×、保存/分享、预测性返回 |
| ADR-012 | SAF 授权目录直读（继承扩展）+ Markdown 原位回写四道锁 + Web 编辑器（cherry-markdown 或 CodeMirror 6） | 免复制、自动刷新索引、安全写回；阅读-编辑-预览-保存闭环 |
| ADR-013 | 代码预算 20k–40k 行（自研/改造，不含上游与第三方）；单 `:app` + 上游 `:benchmark` | 用户校准：UI 极简、工程稳健、不压行数牺牲成熟度 |
| ADR-014 | 预测性返回全量接入（Manifest + MochiNavHost + 11 级优先级 + 进度 flush） | 用户实测极佳；手感是产品高级感核心 |
| ADR-015 | 许可与 AGPL 隔离：保留上游 LICENSE/NOTICE；新增宽松许可；`rikkahub` 只借鉴思路不复制代码 | 合规不可谈判 |
| ADR-016 | 不做 OCR / 不接 AI 翻译 / 不做付费墙；TTS/WebDAV/词典等上游功能保留可用、后续再美化 | 控制范围与一期交付 |

### 10.5 开工第一步（M0 Check-list，照做即可）

1. `git clone https://github.com/huangder/Lumi_Books.git shufang && cd shufang`，`git checkout <commit>` 作为上游基线；`git remote add upstream …`；写 `UPSTREAM.md`。
2. 通读上游 `NOTICE`/`NOTICE.txt`/`devdocs/atomic-onboarding.md`/`devdocs/design-spec.md`/`devdocs/reader-fluidity-validation.md`/`devdocs/STARTUP-DIAGNOSTIC.md`（尤其阅读引擎与流畅度验证方法）；跑 `./gradlew testDebugUnitTest` 与 `:benchmark` 基线，记录数值。
3. 建分支 `shufang/main`；按 §5.3.1 ③ 先删除（MinerU、backdrop/haze/LiquidGlass、native markdown、老格式、edition/premium），修到编译通过并 grep 零残留；写 `SHUFANG_MODIFICATIONS.md`。
4. 改 `applicationId = "app.shufang.reader"`、App 名「随身书房」、换图标/启动页；内部包路径原子切换为 `app.shufang.reader`（M0-2 已完成）；关于页与合规文件保留 Apache-2.0 合法署名。
5. 加 `mochi-compose/icons/ios:0.6.6`（+ `mochi-material3` 可选、`kotlinx-collections-immutable`），把 Kotlin/Compose 版本对齐 mochi 要求；建 `shufang/design` + `shufang/navigation` 空壳 4 Tab，`mochiEnableEdgeToEdge()` + `MochiNavHost(windowGlass=false)` + `enableOnBackInvokedCallback=true`；跑 `./gradlew lint` 通过 `Mochi*`。
6. 加 `MiniAppEntity`/`MiniAppJobEntity` + `MIGRATION_N_N1` + `MiniAppDao` + 迁移测试；建 `files/miniapps/` 存储辅助与 `WebViewWarmPool` 接口占位。
7. 建 M0 验收记录 `docs/M0-验收.md`（性能基线、删除清单、合规文件、测试输出）；进入 M1。

---

## 附录 A：依赖版本与 `libs.versions.toml` 模板

> 版本以 M0 当日能解析到的稳定版为准；标 `[上游]` 的取自上流 `huangder/Lumi_Books@main`（2026-12-20）；标 `[锁]` 的必须锁死。Kotlin/Compose 版本须同时满足上游与 `mochi-compose:0.6.6`（要求 Kotlin 2.3.x、compileSdk 36）。

```toml
[versions]
agp = "<M0 上游稳定版，满足 compileSdk 37>"
kotlin = "2.3.x"                         # [锁] 满足 mochi-compose 0.6.6
ksp = "<与 kotlin 匹配>"
composeBom = "2026.06.01"                # [上游]
mochi = "0.6.6"                          # [锁]
coreKtx = "1.15.0"                       # [上游]
lifecycle = "2.8.7"                      # [上游]
activityCompose = "1.10.1"               # [上游]
navigationCompose = "2.8.9"              # [上游，若保留上游导航代码]
room = "2.8.4"                           # [上游]
hilt = "2.58"                            # [上游]
hiltNavigationCompose = "1.2.0"          # [上游]
datastore = "1.1.1"                      # [上游]
webkit = "1.16.0"                        # [上游]
work = "2.10.0"                          # [上游]
hiltWork = "1.2.0"                       # [上游]
pdfbox = "2.0.27.0"                      # [上游]
coil = "2.7.0"                           # [上游]
androidsvg = "1.4"                       # [上游]
palette = "1.0.0"                        # [上游]
okhttp = "4.12.0"                        # [上游]
jsoup = "1.22.2"                         # [上游]
re2j = "1.8"                             # [上游]
profileinstaller = "1.4.0"               # [上游]
coroutines = "1.9.0"                     # [上游]
serializationJson = "<最新稳定>"
immutableCollections = "<最新稳定>"        # mochi 参数需要 persistentListOf
# 上游保留但仅走 DOCX：third_party:word-converters (shadow)、third_party:subsampling-scale-image-view
# 新增 WebView 引擎资源（放 assets/reader/vendor，不走 Maven）:
#   foliate-js(lock commit), pdfjs-dist 3.11.174, marked 12.0.2, katex 0.16.x,
#   pele 1.13.0, highlight.js 11.x, dompurify 3.x, mammoth 1.8.0, jszip 3.10.1
# 新增编辑器资源（assets/editor）: cherry-markdown (Apache-2.0) 或 @codemirror/* 6.x (MIT)
# 删除：haze 1.1.1、:third_party:backdrop、miuix blur、markwon 4.6.2、prism4j 2.0.0、
#       jlatexmath-android 0.2.0、commonmark* 0.24.0、litert

[libraries]
mochi = { module = "io.github.feice11:mochi-compose", version.ref = "mochi" }
mochiIcons = { module = "io.github.feice11:mochi-icons", version.ref = "mochi" }
mochiIos = { module = "io.github.feice11:mochi-ios", version.ref = "mochi" }
mochiMaterial3 = { module = "io.github.feice11:mochi-material3", version.ref = "mochi" }   # 可选
immutable = { module = "org.jetbrains.kotlinx:kotlinx-collections-immutable", version.ref = "immutableCollections" }
serializationJson = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "serializationJson" }
# …上游其余依赖原样保留（room/hilt/datastore/webkit/work/pdfbox/coil/androidsvg/okhttp/jsoup/re2j/profileinstaller）
```

**app/proguard-rules.pro 增量（追加在上游规则之后）**

```proguard
# ---- 随身书房新增 ----
-keepattributes *Annotation*, JavascriptInterface
-keepclassmembers class com.huangder.lumibooks.shufang.web.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.huangder.lumibooks.shufang.web.bridge.** { *; }
-keep class ui.feice.mochi.basic.** { *; }     # 内联的官方 MochiBrowserSheet
# kotlinx.serialization / Room / Hilt 使用官方 consumer rules（上游已带）
```

**可选 `:benchmark` 新增用例命名**：`StartupBenchmark`、`ShelfScrollBenchmark`、`ReaderOpenBenchmark`、`MarkdownLongDocBenchmark`、`MiniAppOpenBenchmark`、`PredictiveBackBenchmark`。

---

## 附录 B：JSBridge 消息契约完整 Schema

### B.1 信封与通道

```json
{ "v": 1, "type": "reader:relocate", "payload": { }, "ts": 1766200000000 }
```

- Web → Native：`window.ShufangNative.postMessage(JSON.stringify(envelope))`（`@JavascriptInterface fun postMessage(raw: String)`）。
- Native → Web：`window.__reader.invoke(method, payloadJson)`（阅读引擎）或 `window.__editor.invoke(method, payloadJson)`（编辑器）；结果回调 `window.__onInvokeResult(callId, ok, errCode)`。
- 通道域名：`reader:*`、`media:*`、`editor:*`（编辑器）；`app:*`（迷你应用可选 bridge，另见 §7.6.2）。
- 校验：`v == 1`；`type` 白名单；`raw.length ≤ 1,000,000`；origin 必须为目标虚拟源；每 type 限频见 §6.8.1；未知 type 丢弃并计数。

### B.2 核心 DTO

```json
// Locator
{
  "type": "EPUB_CFI",            // EPUB_CFI | PDF_RF | PDF_PAGE | DOM_RANGE | TXT_POS
  "value": "epubcfi(/6/14[chap03]!/4/2/10,/1:0,/1:28)",
  "percent": 0.327,
  "chapterIndex": 3,
  "chapterTitle": "第三章 灯下",
  "page": 12,
  "totalPages": 340,
  "pdfPage": null
}
```

```json
// StylePayload（applyStyle）
{
  "theme": "daylight",           // daylight | coolGray | graphite | oled
  "canvas": "#FFFFFF", "ink": "#000000", "accent": "#007AFF",
  "fontSize": 19, "lineHeight": 1.7, "paragraphSpacing": 0.75, "marginX": 24,
  "fontFamily": "serif",         // serif | sans
  "justify": true, "indent": true, "bold": false,
  "pageTurnMode": "scroll",      // scroll | slide | cover | fade | curl
  "focusMode": false, "textZoom": 100
}
```

```json
// open（Native→Web）
{
  "bookId": "9f2c7a1b4e6d4c0e8a5b3f1d2c4e6a8b",
  "kind": "md",                  // epub|mobi|azw3|fb2|cbz|pdf|md|docx|txt
  "url": "https://reader.local/book/9f2c…/source.md",
  "locator": null,
  "style": { },
  "layoutMode": "original",      // epub: original(默认 书版原排版) | reflow
  "pdf": { "kind": "TEXT", "mode": "reflow", "reflowBase": "https://reader.local/book/…/reflow/" },
  "txt": { "encoding": "GB18030", "chunkBytes": 65536 },
  "highlights": [ { "id": "h1", "locator": "…", "color": "yellow" } ]
}
```

### B.3 事件示例

```json
{ "v":1, "type":"reader:ready", "payload":{"engineVersion":"1.0.0","webviewMajor":120,"capabilities":["epub","pdf","md","docx","txt","katex","pele","lightbox","chunkedMd"] } }
```

```json
{ "v":1, "type":"reader:selection", "payload":{
  "text":"夜色像一块浸了水的墨",
  "rect":{"x":42,"y":512,"w":304,"h":26},
  "cfiRange":"epubcfi(/6/14!/4/2/10,/1:12,/1:24)",
  "startId":"b_17_3","startOffset":120,"endId":"b_17_3","endOffset":131 } }
```

```json
{ "v":1, "type":"reader:footnoteTap", "payload":{"href":"#fn-1","title":"脚注 1","source":"md","html":"① 见《灯下三笺》校注。"} }
```

```json
{ "v":1, "type":"reader:linkExternal", "payload":{"href":"https://example.org/article","text":"参考资料"} }
```

```json
{ "v":1, "type":"media:openLightbox", "payload":{
  "kind":"svg","svg":"<svg xmlns=\"http://www.w3.org/2000/svg\" …>…</svg>",
  "title":"架构流程图 · 2/3","index":1,"total":3,
  "anchor":{"scrollRatio":0.412,"blockId":"b_88_2"} } }
```

```json
{ "v":1, "type":"media:openLightbox", "payload":{
  "kind":"image","src":"https://reader.local/book/9f2c…/reflow/img/17_1.webp",
  "title":"第 17 页插图","index":0,"total":1,"page":17,
  "anchor":{"scrollRatio":0.51,"blockId":"b_17_1"} } }
```

```json
{ "v":1, "type":"editor:save", "payload":{"text":"# 标题\n\n正文 $E=mc^2$ …"} }
```

```json
{ "v":1, "type":"editor:autosave", "payload":{"text":"…","cursorBlock":"b_12"} }
```

### B.4 错误码（`reader:error` / `editor:saveFailed`）

| code | 含义 | 处理 |
|---|---|---|
| `E_OPEN_FORMAT` | 文件格式不支持/损坏 | 错误卡 + 重新导入 |
| `E_DRM` | 受 DRM 保护 | 提示不支持 DRM |
| `E_PDF_REFLOW` | PDF 书级重排失败 | 自动回退原版 + toast |
| `E_LEGIBOX_TOO_BIG` | SVG/图片超过灯箱上限（SVG > 512KB / 图 > 8MB） | toast「图过大，无法预览」 |
| `E_EDITOR_LOAD` | 编辑器库加载失败 | 空状态 + 重试/返回阅读 |
| `E_SAVE_CONFLICT` | 外部已修改（编辑器运行时） | 冲突对话框 |
| `E_SAVE_IO` | 写入失败（已尝试恢复） | 保留草稿 + 提示已恢复原文件 |
| `E_SAVE_VERIFY` | 写入后校验失败（已恢复） | 同上 |
| `E_NO_PERMISSION` | SAF 授权失效/只读 | `isMissing` / 禁编辑提示 |
| `E_WEBVIEW_OLD` | WebView 版本低于门槛 | 设置页引导更新 + polyfill 尝试 |

---

## 附录 C：工程目录与文件命名规范

| 类别 | 规范 |
|---|---|
| 新增 Kotlin 包 | `app.shufang.reader.shufang.<area>`（`design`/`navigation`/`feature/*`/`reader`/`lightbox`/`markdown`/`miniapp`/`web`）；全仓已统一为 `app.shufang.reader` |
| 上游改动注释 | 文件头首行：`// Modified by 随身书房 (2026-12-20): <reason>`（TS/CSS 用对应注释） |
| 新增文件许可头（可选但推荐） | `// Part of 随身书房, based on Lumi_Books (Apache-2.0, Copyright 2026 Huangder).` |
| 虚拟源 | `https://reader.local/`（引擎/资产/书籍/编辑器）、`https://app-{12位hex}.local/`（迷你应用，每个不同） |
| 应用 ID | `appId = 12 位小写 hex`（如 `a3f9c2e1b7d4`） |
| 存储目录 | `files/miniapps/{appId}/`、`.shufang/{meta.json,icon.webp}`；`files/md_drafts/{docKey}.draft`；`files/md_backups/{docKey}/yyyyMMdd-HHmmss.md`；`cacheDir/miniapp_staging/{jobId}/`；`cacheDir/pdf/`；`files/exports/` |
| 导入导出命名 | `shufang-backup-YYYYMMDD-HHmm.zip`；`miniapp-{name}-YYYYMMDD.zip`；`miniapp-src-{name}-{date}.zip` |
| JS vendor | `assets/reader/vendor/<name>-<version>[.min].js\|css`（版本写进 `assets/licenses/` 与 `SHUFANG_MODIFICATIONS.md`） |
| 字体 | `assets/reader/fonts/NotoSerifSC-400/700.woff2`、`NotoSansSC-400/700.woff2`、`Literata-400/400i/700.woff2` |
| 分支/提交 | `shufang/main` 为主；提交前缀 `feat(shufang):` / `fix(reader):` / `chore(compliance):` / `upstream-sync:`；每个里程碑打 tag `v1.0-m0`…`v1.0-m3` |
| 截图/验收 | `docs/qa/m1/…png`、`docs/M0-验收.md`、`docs/性能基线-v1.0.md` |

---

## 附录 D：前期资料索引（相对工作区路径）

| 资料 | 路径 / 链接 | 用途 |
|---|---|---|
| iOS 顶级阅读器调研档案（145 张、45 App） | `research/ios_readers_ui/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md` | 第 2、3、4 章依据 |
| 145 张原始截图 | `research/ios_readers_ui/screenshots/` | 像素对照验收 |
| mochi 内嵌浏览器菜单截图 | `attachments/2026-12-20/1000128992-d49e45fdd885417aba9d3b9880686581.jpg` | §3.8、§7.5 |
| mochi 内嵌浏览器底部双胶囊截图 | `attachments/2026-12-20/1000128991-6c560d21d14d4db79eead8a9241bcc7c.jpg` | §3.8、§7.5 |
| mochi 原生图表截图 | `attachments/2026-12-20/Screenshot_2026-12-20-14-20-50-213_ui.feice.mochi.demo-90ac4408f7a74d7794dc6f872ff3a1ba.jpg` | 第 8 章 |
| mochi 原生加载截图 | `attachments/2026-12-20/Screenshot_2026-12-20-14-21-53-107_ui.feice.mochi.demo-6742e777956840d988709a5180bd9819.jpg` | 第 8 章 |
| 纯 Web 版 v0.3（现行产物） | `随身书房_Web版/`、`随身书房_Web版.zip`、`随身书房_Web版/使用说明.md` | 功能基线、Pele 样张、内置样书 |
| v0.3 视觉验收截图 | `attachments/2026-12-20/01_在读主屏_纯冷白_手机.png`、`02_书架封面墙_手机.png`、`04_阅读呼出控件_手机.png`、`05_阅读三点菜单_手机.png`、`06_Aa排版面板_手机-2.png`、`07_OLED纯黑夜间_手机.png`、`05_Pele流程图_手机.png` | 冷白定本基线 |
| Electron/Android 保底选型报告 | `Android_EPUB_阅读器保底选型报告_2026.md` | 外部保底 App（Anx Reader 等）参考，不入技术栈 |
| 上游 Lumi_Books | https://github.com/huangder/Lumi_Books （Apache-2.0，记录 fork commit 到 `UPSTREAM.md`） | 业务底座、四象限改造 |
| Lumi 上游关键参考文档 | `devdocs/design-spec.md`、`devdocs/reader-fluidity-validation.md`、`devdocs/original-layout-spreads.md`、`devdocs/STARTUP-DIAGNOSTIC.md`、`devdocs/technical-spec.md`、`NOTICE` | M0 必读 |
| mochi-compose 0.6.6 | https://github.com/feice11/mochi-compose （docs: `guide/navigation.md` 预测性返回、`components/browser-sheet.md`、`llms.txt`、`docs/guide/compatibility.md`） | UI 主力 API |
| Haze / miuix / Kyant0 backdrop | 上游曾用，本项目**移除**（参考各自 README 了解被删内容） | 规避项 |
| `rikkahub/rikkahub` | https://github.com/rikkahub/rikkahub （**AGPL-3.0**） | **仅借鉴公开思路（离线 HTML 脚手架 + KaTeX/highlight.js/Pele + LaTeX 分隔符预处理）；禁止复制任何源码** |
| KaTeX / highlight.js / DOMPurify / Pele / marked / mammoth / PDF.js / foliate-js | 各自 GitHub（MIT / BSD-3 / Apache-2.0-MPL-2.0 / MIT / MIT / BSD-2 / Apache-2.0 / MIT） | Markdown / PDF / EPUB 引擎（本地离线） |
| cherry-markdown / CodeMirror 6 | https://github.com/Tencent/cherry-markdown （Apache-2.0）/ https://codemirror.net （MIT） | Web 编辑器候选（M2 Spike） |

---

## 附录 E：待定事项（Open Questions，M0/M2 前拍板即可）

| # | 事项 | 可选方案 | 建议 / 决策时点 |
|---|---|---|---|
| 1 | Web 编辑器最终选型 | cherry-markdown（功能全、包略大）vs CodeMirror 6（极轻、自建工具栏） | M2 第一周 Spike：18 万字打开/内存/包体三指标，选 CodeMirror 6 若 cherry 裁剪后仍 > 1MB 或移动输入卡顿；结果记 ADR |
| 2 | PDF 书级重排的生产端 | ① 前端 PDF.js Worker 产出 `reflow/`（与阅读器同进程，首批快）；② 原生 PDFBox（复用上游 `PdfTextExtractor`）后台产出（大文件稳） | 建议：文字提取与分组复用上游 PDFBox 纯函数做单测，前端 PDF.js 做原版/扫描页渲染；重排 HTML/图片生成两端口径一致，M1 以基准定默认，另一保留 |
| 3 | 深石墨（Graphite）主题是否随一期上线 | 一期只做晨白/冷灰/OLED；石墨作为同代码路径主题卡加一张 | 默认随一期（几乎零成本），若排期紧则隐藏色卡，不删 Token |
| 4 | WebDAV 同步是否纳入 MVP 演示 | 上游已可用；迷你应用是否纳入 WebDAV 同步可后置 | WebDAV 保留上游可用；迷你应用先本地 + 本地备份；WebDAV 包含迷你应用列 🔶 二期 |
| 5 | `/…/mini_apps` 位置 | 直接新建表（推荐）vs 塞进 `BookEntity` | 已定：新建两张表（§5.5） |
| 6 | 沉浸模式下唤出控制条的手势 | 32dp 悬浮圆点（3s 淡出）+ 右缘 16dp 内滑 | 默认两者都实现，M2 实测误触再调阈值 |
| 7 | 本地 HTML「阅读增强」注入的默认值 | 默认开（简单判断无脚本/无 manifest 时）vs 默认关 | 建议：HTML 类型默认开，应用信息可关；若注入导致页面异常自动停用并记一条状态 |
| 8 | 卷曲翻页在低端机的降级阈值 | RAM ≤ 4GB / 实测 FPS < 45 连续 3 秒 | M3 压测定阈值，写入 `ReaderPerformancePolicy` |
| 9 | 是否保留上游 `ui/space`、`data/github` 等附加模块 | 删除（减负）vs 保留隐藏入口 | 按 §5.3.1 评估：若无编译依赖直接删；有依赖则保留数据层、隐藏入口，M3 再清 |
| 10 | 应用图标/品牌视觉 | 冷灰底 + 衬线「书」字 / 开卷线描 | M0 由设计出 2 稿选一；不得沿用 Lumi 图标 |

---

> **文档完** · 《随身书房 Android 完整开发文档 v1.0》 · 2026-12-20 · 基于 `huangder/Lumi_Books`（Apache-2.0）合规二改 · UI 主力 `mochi-compose:0.6.6` · 内容核 Android System WebView
