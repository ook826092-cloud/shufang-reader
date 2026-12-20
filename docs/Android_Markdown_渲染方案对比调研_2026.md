# Android Markdown 渲染方案对比调研（2026-12）

> 调研日期：2026-12-20（Asia/Shanghai）
> 对象：刘念安的 Android「随身书房」二改项目——基于 `huangder/Lumi_Books`（Apache-2.0）做合规二改，UI 主力 `io.github.feice11:mochi-compose:0.6.6` + Jetpack Compose M3E，内容容器使用 Android System WebView。
> 数据口径：仓库 Stars／许可证／最近提交与 Release 均为 **2026-12-20 当日**通过 GitHub API、Release Atom、npm registry、Maven Central、jsDelivr 与仓库源码实测；库体积为本机解包/`gzip -9` 实测（标注「实测」）。性能数字若无特别说明，均引自项目文档或第三方公开测试，**不是本报告真机跑分**（见文末「未核实与边界」）。

---

## 0. 一句话结论（执行摘要）

**没有“一招通吃”的 Markdown 渲染方案。对“随身书房”这种既要颜值和原生手感、又要吃下 18 万字长文 + 公式 + Mermaid + 复杂表格的 Android 阅读器，最稳的是「混合双轨」：短文本走纯原生 Compose，长篇 `.md` 文档走 System WebView 分块渐进渲染。**

1. **短文本 / 评论 / 书摘 / 帮助说明 / 流式预览** → 纯原生 Compose。没有 WebView 冷启动，零 Chromium 内存底噪，选词、点击、动效和 `mochi-compose` 融为一层。当前原生库里：
   - 求稳、求 Apache-2.0 合规、要流式和懒加载：**`multiplatform-markdown-renderer` 0.46.0**（Apache-2.0，1,166★，2026-10-13 稳定版，12 月仍在提交；表格／任务列表／GitHub Alerts／流式都有，但**不排版 LaTeX、不支持 Mermaid**）。
   - 短文本里也要有 KaTeX 级数学公式：**`re-ovo/bettertext` 0.1.7**（MIT，Kotlin 移植 KaTeX 0.19.1，`rikkahub` 生产在用）——但它 2026-10-27 才建仓、只有 5★、单人维护，必须锁版本并留退路。
   - 已停更的 **`Markwon` 4.6.2**（Apache-2.0，最后 Release 2021-02-08）不建议作为新主力，但 `Lumi_Books` 已经把它调教出一套能跑 5.49 MB 文档的原生阅读管线，可以继续当“纯文本极速档”复用，而不是推倒重来。
2. **长篇 `.md` 文档 / 含 LaTeX / Mermaid / 复杂表格** → System WebView + **`markdown-it` 15.1.1 + `KaTeX` 0.19.1 + `Pele` 1.13.0 + `highlight.js` 11.13.0 + `DOMPurify` 3.5.1**（全 MIT/BSD/Apache，全部本地打包、零外网 CDN）。其中：
   - 解析用 `markdown-it`（比 `marked` 多约 22 KB gzip，但脚注／任务列表／自定义容器插件成熟，Callout 和弹出脚注更好落地）；
   - 公式用 **KaTeX 而不是 MathJax**：KaTeX 同步排版、不触发整页回流，JS 74.2 KB gzip + CSS 3.4 KB gzip + 字体 253.7 KB（按需加载），而 MathJax 4 `tex-svg` 约 600.5 KB gzip、`tex-chtml` 约 274.6 KB gzip；
   - Mermaid 用 **`Pele` 而不是 Mermaid.js**：Pele 包体 267.8 KB gzip（官方口径 230 KB），Mermaid 12.1.0 约 1.53 MB gzip；Pele 同步出 SVG 字符串，全量支持 Mermaid 12.1.0 内置图型，点图可把 SVG 经 JS Bridge 交给原生 Compose 做全屏无损缩放灯箱。
3. **许可证红线**：`rikkahub` 本体是 **AGPL-3.0**，**不能复制它的源码**；但它用的 `bettertext`（MIT）、KaTeX（MIT）、highlight.js（BSD-3）本身都是宽松协议，可以直接用依赖、独立实现。`Lumi_Books` 保持 Apache-2.0 时，整套推荐栈（MIT/BSD/Apache/MPL 双许可）都不传染；唯一要留心的是 `Markwon` 的 LaTeX 扩展依赖的 `ru.noties:jlatexmath-android:0.2.0` 是 **GPL-2.0-or-later + 独立模块链接例外**（不是纯 Apache/MIT），可选则换 MIT 的 `bettertext` 或 `RaTeX`。

---

## 1. 背景与评测口径

### 1.1 为什么这件事值得单独调研

Markdown 在手机上的难点从来不是“把 `**粗体**` 变粗”，而是下面四件事同时出现：

- **语义范围膨胀**：GFM 表格、任务列表、脚注、Callout、行内 HTML 只是基础；个人笔记与 AI 产出里越来越多 **LaTeX 行内/块级公式**、**Mermaid 流程图／时序图**、长代码块、双层嵌套列表。
- **单文档体量变大**：一部 18 万字中文长篇，UTF-8 约 540 KB；而 `Lumi_Books` 的真实测试文档已经到 **5.49 MB / 17,045 个块**（约 180 万汉字级）。把整篇文档一次性塞进一个 `TextView` 或一次性 `innerHTML`，首帧必卡。
- **交互要求接近阅读器**：精确滚动进度、目录定位、搜索、划词高亮/批注、深色/OLED 纯黑、字号行距即时重排。
- **项目约束**：二改自 Apache-2.0 的 `Lumi_Books`；UI 是 Compose + `mochi-compose`；已经引入 `androidx.webkit:webkit:1.16.0` 和 `WebViewAssetLoader` 沙盒能力，所以“要不要用 WebView”不是能力问题，而是**体验、性能、维护成本**的取舍。

### 1.2 三条路线

| 路线 | 代表 | 核心特征 |
|---|---|---|
| **A. 纯原生 / Compose 派** | `multiplatform-markdown-renderer`、`Markwon`、`compose-markdown`、`bettertext`、`enriched-markdown`、`huarangmeng/Markdown` | 解析后直接映射为 Compose `Text`/`Spannable`/`TextView`；零 WebView 冷启动；选词、手势、主题一体；公式/Mermaid/超复杂表格要靠外挂或自研 |
| **B. System WebView 派** | `markdown-it`/`marked` + `KaTeX` + `Pele` + `highlight.js` + `DOMPurify` | 与桌面 Obsidian/Typora 同源的 Web 排版；公式、SVG 图表、表格、HTML 还原上限最高；代价是 Chromium 启动、内存、手势/选词/返回键的原生胶水 |
| **C. 混合双轨派（本报告推荐）** | 短文本 Compose + 长文档 WebView | 按内容体量与复杂度路由；各取所长 |

### 1.3 评测维度

- 开源协议（Apache-2.0 / MIT / BSD / GPL / AGPL / MPL 双许可）
- 2026-12 维护活跃度（Stars、最新发版、最近提交、未关 Issue）
- GFM 表格 / 任务列表 / 脚注 / Callout（GitHub Alerts、admonition）
- LaTeX 数学公式（行内 `$...$`、块级 `$$...$$`、长公式换行或横滑）
- Mermaid 图表（支持度、能否点击放大）
- 超长文档（10–20 万字 / 600 KB–5 MB）首开与滚动性能
- 流式增量渲染支持
- 选词高亮、批注与搜索能力
- 工程复杂度与维护成本

---

## 2. 纯原生 / Jetpack Compose 派

### 2.1 原生方案总表（2026-12-20 快照）

| 方案 | 协议 | Stars | 最新发布 / 版本 | 最近提交 | 开源情况一句话 |
|---|---|---:|---|---|---|
| **mikepenz/multiplatform-markdown-renderer** | Apache-2.0 | 1,166 | v0.46.0（2026-10-13）；v0.47.0-rc01（2026-12-05） | 2026-12-12 | Compose Multiplatform 主力，GDK 级维护频率；无 LaTeX 排版、无 Mermaid |
| **noties/Markwon** | Apache-2.0 | 3,423 | v4.6.2（2021-02-08） | master 最后提交 2021-03-15；仓库 push 2024-04-17 | 经典 Android View 库，事实停更 5 年；仍被大量项目（含 Lumi_Books）使用 |
| **jeziellago/compose-markdown** | MIT | 880 | 0.7.3（2026-10-08） | 2026-10-08 | Compose 外壳套 `TextView + Markwon 4.6.2`，单组件全量渲染 |
| **rikkahub/rikkahub**（应用） | **AGPL-3.0** | 9,661 | 3.4.0（2026-12-12） | 2026-12-19 | 聊天 App；主聊天用 `bettertext`，WebView `mark.html` 作预览；**只可参考思路，不可抄源码** |
| **re-ovo/bettertext** | MIT | 5 | v0.1.7（2026-11-23；rikkahub 锁 0.1.6） | 2026-11-23 | 2026-10-27 建仓；Kotlin 移植 KaTeX 0.19.1 + highlight.js 11.11.1；流式与自带选词 |
| **software-mansion/enriched-markdown** | MIT | 1,404 | Android `compose` 0.3.0（Maven 2026-10-15）；仓库 release v1.2.0（2026-11-12） | 2026-12-19 | Compose 原生；`selectable` 默认开；`:math` / `:code-highlight` 可选插件；无 Mermaid |
| **huarangmeng/Markdown** | MIT | 55 | release 1.8.1（Maven 2026-12-01） | 2026-12-15 | 跨平台 Compose；CommonMark 652/652 通过；自带 LaTeX、Mermaid/PlantUML/DOT 原生图、搜索、跨块选词 |
| **halilozercan/compose-richtext** | Apache-2.0 | 990 | 1.0.0-alpha05（2026-06-08） | 2026-06-08 | 作者自己在 README 写“very experimental，路线图不明确” |
| **commonmark/commonmark-java** | BSD-2-Clause | 2,710 | 0.33.0（2026-11-21） | 2026-12-15 | 纯解析器；渲染/选区/搜索全部自研（Lumi_Books 用它做索引） |
| **erweixin/RaTeX** | MIT（LICENSE 文件；API 返回 NOASSERTION） | 1,629 | v0.1.16（2026-11-16） | 2026-11-26 | Rust 核心 + JNI + Kotlin Canvas，只做数学公式；AAR 内嵌 KaTeX 字体 |
| **darriousliu/RaTeX-CMP** | MIT | 34 | v0.1.16.1（2026-12-11） | 2026-12-11 | RaTeX 的 Compose Multiplatform 封装 |
| **rock3r/maradona** | Apache-2.0 | 42 | 0.1.0（2026-11-04） | 2026-12-01 | 23 种 Mermaid 图型的纯 Kotlin/Compose 原生渲染，灵感来自 Pele |
| **huangder/Lumi_Books**（本项目底座） | Apache-2.0 | 406 | Solstice Beta（2026-12-10） | 2026-12-20 | 已内置 Markwon 4.6.2 + CommonMark 0.24 + JLatexMath 的原生 Markdown 阅读器 |

### 2.2 `mikepenz/multiplatform-markdown-renderer`（Compose 原生首选）

**仓库事实（2026-12-20）**：Apache-2.0，1,166★，0.46.0 稳定版（2026-10-13）／0.47.0-rc01（2026-12-05），最近提交 2026-12-12，15 个未关 Issue，2021-10-02 建仓。模块划分：`core`、`-m2`、`-m3`、`-coil2`、`-coil3`、`-code`（语法高亮）。解析器用 **JetBrains Markdown**（`org.jetbrains:markdown`）。

**能力清单（源码／README 核实）**：

- **GFM**：表格、任务列表、删除线、自动链接、GitHub Alerts（NOTE/TIP/IMPORTANT/WARNING/CAUTION）开箱可用；脚注 README 未列出（未核实）。
- **流式**：`rememberStreamingMarkdownState()` 追加 chunk 时**只重解析不稳定的尾部**（`stableAst` + `unstableAstTail`），并提供 `collectAsStreamingMarkdownState()`；这是原生阵营里流式机制最完整的之一。
- **长文**：提供 `LazyMarkdownSuccess()`，在 `LazyColumn` 里按顶层 AST 节点做虚拟化（`key = startOffset`、`contentType = node.type`），只组合可见节点。`Lumi_Books` 的源码分析也指出：巨大单段／单表仍需另做有界排版。
- **图片**：`-coil2` / `-coil3` 转换器；异步解析（`rememberMarkdownState` 在组合外解析，`retainState` 重解析时保留旧内容）。
- **主题**：Material 2/3 默认排版，颜色/字形/组件可逐项覆盖（`MarkdownComponents`）。
- **LaTeX**：**不排版**。源码 `AnnotatedStringKtx.kt` 明确注释：GFM math（`$...$` / `$$...$$`）只以“原始源码文本”显示（“We don't typeset LaTeX, but the raw source…”）。想要公式要自己接管数学节点或叠别的库。
- **Mermaid**：无支持。
- **选词**：库核心没有 `SelectionContainer`；官方 sample 用 `SelectionContainer { Markdown(...) }` 包裹。跨块选区、自定义选词菜单、高亮批注都要宿主自己接。

**评价**：**Apache-2.0、维护活跃、流式与懒加载齐全，是“短文本原生”的稳妥默认项**；缺点是把 LaTeX、Mermaid、复杂长文留给宿主。如果短文本只是书摘、评论、更新日志、帮助说明，它已经够用。

### 2.3 `noties/Markwon`：Lumi_Books 现有管线的价值与“停更”风险

**仓库事实**：Apache-2.0，3,423★，最新 Release **v4.6.2（2021-02-08）**；默认分支 `master` 最后提交 **2021-03-15**（仓库 `pushed_at` 2024-04-17 来自其他分支）；101 个未关 Issue。依赖 `com.atlassian.commonmark:commonmark:0.13.0`。模块包括：`core`、`editor`、`ext-latex`、`ext-strikethrough`、`ext-tables`、`ext-tasklist`、`html`、`image`（Coil/Glide/Picasso）、`inline-parser`、`linkify`、`recycler`、`recycler-table`、`simple-ext`、`syntax-highlight`（Prism4j）。

**能力与边界**：

- **架构**：CommonMark → Android `Spannable`，不经过 HTML、不需要 WebView；可以塞进任何 `TextView`。`recycler` 模块提供每块一个 `RecyclerView` item 的适配器，是大文档的正确姿势。
- **GFM 表格**：`ext-tables` 支持，但官方 README 明写“Tables (*with limitations*)”；长表格需要宿主自己包横向滚动（Lumi_Books 是逐行布局 + 内部横滑 + 续排表头）。
- **任务列表**：`ext-tasklist`；删除线：`ext-strikethrough`；脚注：无官方扩展（未核实第三方）。
- **LaTeX**：`ext-latex` + `ru.noties:jlatexmath-android:0.2.0`（Maven 最后更新 2020-04-30）。语法不是标准 `$...$`：块级用单独一行的 `$$` 起止，行内用 `$$...$$` 且**默认关闭**，要同时装 `MarkwonInlineParserPlugin` 并显式 `inlinesEnabled(true)`。公式画成 `Drawable`；长行内公式不会像 KaTeX 那样在运算符处自动换行（`bettertext` README 也拿这一点作对比）。
- **许可证细节（重要）**：`Lumi_Books` 的 `assets/licenses/markdown-native/README.txt` 写明 `jlatexmath-android 0.2.0` 是 **GPL-2.0-or-later with the independent-module linking exception**，并把对应源码归档地址列了出来。它不等同于 Markwon 核心的 Apache-2.0，做发行合规时要保留声明。
- **Mermaid**：不支持。

**Lumi_Books 已经把它做到了什么程度（仓库文档自测，非本报告实测）**：

`Lumi_Books` 的原生 Markdown 阅读路径是 **CommonMark 0.24 → 紧凑文档索引 → Markwon 4.6.2 → 原生视图**，不生成阅读 HTML、不创建 WebView；`docs/markdown-reading.md`、`docs/markdown-scroll-performance.md` 给出了罕见的一手工程数据：

| 测试项（Lumi 文档口径） | 数据 |
|---|---|
| 桌面 JVM 索引测试：1 / 5 / 20 MiB 源文件（2,016 / 10,061 / 40,241 块） | 冷解析+写缓存 480 / 1,082 / 2,120 ms；重读缓存 76 / 119 / 367 ms（另一轮 329 / 509 / 1,667 ms；重开 52 / 112 / 369 ms） |
| 真机（24129PN74C，Android 17，debug 包）打开约 5.49 MB 文档 | 热缓存读取 222 ms，17,045 块；进程 PSS ≈ 377 MiB、RSS ≈ 547 MiB，**WebViews = 0** |
| 真机滚动诊断（debug，6 次滑动） | 修复前 142 帧：中位 57 ms、p90 300 ms、p99 350 ms；修复目录索引热点后 550 帧：中位 16 ms、p90 28 ms、p95 32 ms、p99 53 ms，Slow UI thread 0（legacy 统计仍有 20% 超时，作者明确说不能称稳定满帧） |
| 极端样本：约 2.49 MB 的“单段大量内联样式 + 巨型代码块” | 切成 418 个有界块，但**冷解析仍要 11.65 秒**，作者标注“任何大 Markdown 都能快速首屏的目标尚未达到” |

此外，`Lumi_Books` 的块上限是默认 4,096 字符（公式保持完整，最长 16,384 字符），渲染/布局缓存各 24 MiB，表格布局最多缓存 16 块；表格逐行布局、代码默认换行 + Prism4j 高亮、JLatexMath 串行后台任务生成公式；批注复用 EPUB 阅读器的圆角高亮/划线；还没真机验收的边界包括跨页选区手柄和脚注气泡（脚注目前是文内跳转）。

**评价**：Markwon **能用、且已经被 Lumi 调出了生产力**，但它上游停更 5 年、常见坑要自己填（大段落解析、表格、跨块选区），且公式扩展是 GPL 例外许可。适合**继续保留为“纯文本极速档 / 现有书库能力”**，不适合当新增 Markdown 能力的主力。

### 2.4 `jeziellago/compose-markdown`：Compose 外观，Markwon 内核

**仓库事实**：MIT，880★，0.7.3（2026-10-08），53 个未关 Issue。源码核实：`MarkdownText` 用 `AndroidView` 包 `CustomTextView`，内部 `Markwon 4.6.2` + `ext-tables` + `ext-strikethrough` + `html` + `linkify` + `ext-tasklist` + 自带 Prism4j 风格语法高亮插件（构建文件直接写死 `markwon_version = '4.6.2'`）。

- 支持：CommonMark 风格渲染、HTML、远程图片/GIF、表格、任务列表、Linkify、`==highlight==`、点击回调、`isTextSelectable`、字体资源、自适应字号、`maxLines`。
- 不支持：LaTeX、Mermaid、脚注扩展。
- 长文：整篇内容进**单个 TextView**；`update` 里每次 `resetTextState()` 再 `setMarkdown`。`Lumi_Books` 文档明确指出它“是 Compose 封装，单组件渲染整篇并无长文虚拟化保证”。
- **评价**：适合卡片、气泡、简短说明；**不适合长篇文档**，也不适合当主力升级路线。

### 2.5 `rikkahub` 的 `bettertext` 组合（原生公式与流式的最强样板）

**rikkahub 事实**：AGPL-3.0，9,661★，3.4.0（2026-12-12），最近提交 2026-12-19，331 个未关 Issue。源码 `gradle/libs.versions.toml` 显示 `bettertext = "v0.1.6"`，`app/build.gradle.kts` 里 `// JLatexMath` 注释下引用的是 `https://github.com/re-ovo/bettertext`，依赖 `bettertext-bom` 与 `text`、`markdown`、`latex`、`highlight` 四个模块（JitPack：`com.github.re-ovo.bettertext:*`）。另外它仍保留 `app/src/main/assets/html/mark.html` 作为 WebView 预览模板，通过 `esm.sh` 引入 `markdown-it@14.0.0`、`@vscode/markdown-it-katex`、`markdown-it-task-lists@2.1.1`、`katex@0.16.8`、`mermaid@10.6.1`，样式链 `highlight.js@11.9.0`。

**`bettertext` 事实（re-ovo/bettertext）**：MIT，5★，2026-10-27 建仓，v0.1.7（2026-11-23）。

- **数学**：Kotlin 移植 **KaTeX 0.19.1**，用 KaTeX 字体，支持函数、环境、宏、符号与 `mhchem`（`\ce`、`\pu`）；行内长公式会像浏览器 KaTeX 一样在关系符/二元运算符后换行。
- **流式**：只重解析变化的尾部；未闭合的粗体、公式会被临时闭合或隐藏，不闪源码。
- **高亮**：Kotlin 移植 highlight.js 11.11.1，30 种语言。
- **组件化**：代码块、公式、表格、图片、details 由 App 提供渲染器；不依赖 Material 3；不带 `latex` 模块就不打包 KaTeX。
- **选词**：自己实现文字布局与选区。README 明说原因：Compose 两个公开 Issue（`427657659` 设置了 `lineHeight` 时每行等高，高公式会压到邻行；`233102278` `SelectionRegistrar`/`SelectionManager` 是 internal，自定义布局无法加入 `SelectionContainer`）。等 Compose 修复后会切回内置 API。
- **短板**：体量极小、单人、建仓不到两个月、仅 JitPack 分发；版本 API 随时可能变。

**评价**：它是“短文本也要 KaTeX 级公式 + 流式”时最值得看的原生方案，**但只能以 MIT 依赖方式锁定版本使用（例如 0.1.6/0.1.7），绝不能照抄 rikkahub 的 AGPL 应用源码**。rikkahub 的 `mark.html` 也印证了一件事：哪怕原生做得再好，Mermaid 预览仍要靠 WebView/浏览器引擎兜底。

### 2.6 2025–2026 冒出来的其他原生库（是否值得看）

1. **`software-mansion/enriched-markdown`**（MIT，1,404★，Compose 原生的“功能党”）
   - Maven：`com.swmansion.enriched.markdown:compose:0.3.0`（2026-10-15），可选 `:math` 与 `:code-highlight`（同为 0.3.0，2026-10-15）；仓库 release 是另一条版本线（v1.2.0，2026-11-12）。
   - 功能：`EnrichedMarkdownText`，`selectable = true` 默认；GFM 表格、任务列表（可点击切换并回调）、块/行内图片、`||spoiler||` 遮罩、GitHub Alert（`admonitionTitles` 可本地化）；数学用可选 `:math` 原生 LaTeX 引擎（行内 `$...$`、块级 `$$...$$` 独立且可横向滚动，长按复制 LaTeX 源码；注意 `:math` 没有 32 位 x86 so，只有 `arm64-v8a`/`armeabi-v7a`/`x86_64`）；`:code-highlight` 只对围栏代码上色；minSdk 24。
   - 没看到：Mermaid、流式增量（README 未提，未核实）。
   - **评价**：Compose 原生里“选词默认开 + 表格/任务/Alert + 可选公式”最均衡的新库，MIT；适合作为短文本主力候选。版本号在仓库与 Maven 间不一致，接入前要看 changelog。

2. **`huarangmeng/Markdown`**（MIT，55★，2026-03-04 建仓，Maven `io.github.huarangmeng:markdown-renderer` 1.8.1，2026-12-01）
   - 跨平台 Compose（Android/iOS/JVM/Web/实验 macOS）；宣称 413 项语法、CommonMark 652/652 规范用例；GFM + 20+ 扩展（脚注、admonition、`==高亮==`、上下标、定义列表、Front Matter、`[TOC]`、自定义容器、多栏、Tab、Spoiler、WikiLink、Ruby 注音、引用、分页符等）。
   - 数学：`$...$`、`$$...$$`、`\tag{}`、`\ref{}`，自带 LaTeX 渲染子模块（KaTeX 字体）；图：Mermaid/PlantUML/Graphviz 通过 `huarangmeng/diagram` 四个原生模块渲染；支持跨块选词（带系统复制/翻译菜单）、内置正文搜索 API（高亮当前/全部匹配）、LLM 流式（16 字符阈值或遇换行提前刷新）。
   - 容器：1.7.0 起主线要求 **compileSdk 37**；还在 compileSdk 36 的工程要锁 1.6.3（最后一条兼容线）。
   - **评价**：功能表最像“原生版 Obsidian”，但 55★、单人、很新；图型渲染质量与长文内存未验证。作为**候选/观察名单**，不建议第一版就深度绑定。

3. **`re-ovo/bettertext`**：见 2.5。

4. **`halilozercan/compose-richtext`**（Apache-2.0，990★，1.0.0-alpha05，2026-06-08）：富文本 + Markdown 渲染，支持自定义区块组件、Lazy 顶层渲染；但作者置顶警告“very experimental, roadmap unclear”，无 LaTeX/Mermaid，44 个未关 Issue。可借鉴结构，不宜当主干。

5. **`commonmark-java`**（BSD-2-Clause，2,710★，0.33.0，2026-11-21，最近提交 2026-12-15）：解析器标杆，`Lumi_Books` 就用它做索引。选择 `commonmark-java + 自绘` 等于自研整个渲染/选区/搜索层，除非要做“完全自有排版核”，否则不值得。

6. **公式专用：`erweixin/RaTeX`**（MIT，1,629★，v0.1.16，2026-11-16）与 **`RaTeX-CMP`**（MIT，34★，v0.1.16.1，2026-12-11）：Rust 核心 + JNI + Kotlin Canvas，AAR 自带 KaTeX 字体，minSdk 21，提供 `RaTeXView`、`RaTeXSpan`（行内基线对齐、自动扩行高）和 Compose Canvas 低阶 API；文档提醒已发布的 0.1.14 AAR 的 LOAD 段未按 16 KB 对齐（源码构建已修，16 KB 页设备要实测）。它只解决公式，不负责 Markdown。

7. **Mermaid 专用：`rock3r/maradona`**（Apache-2.0，42★，0.1.0，2026-11-04）：23 种 Mermaid 图型的纯 Kotlin/Compose 原生渲染，支持平移/缩放/点按重置/节点点击/无障碍遍历、SVG 导出；灵感直接来自 Pele。很新，42★，适合当“以后去 WebView 化”的种子，不是现在的主力。

8. **更小的实验库**：`adamglin0/compose-markdown`（MIT，6★，v2.1.0，2026-10-22；CommonMark 0.31.2 + GFM，流式“隐形”增量解析，数学只给 `MathRenderer` 接口不内置引擎）、`jigar225/streammark`（Apache-2.0，3★）、`Foxnet-Lab/UniversalMarkdown`（0★，许可证未识别）——都只适合尝鲜，不进选型表。

### 2.7 原生派能力边界小结

- **性能/手感确实赢**：没有 Chromium 启动和渲染进程；滚动和主题切换是同一棵 Compose/View 树；Lumi 的 5.49 MB 文档在原生管线里做出了 WebViews = 0、热缓存 222 ms 的实测。
- **公式与图表是硬伤**：MPR 不排版 LaTeX；Markwon 的 JLatexMath 换行/版本/许可都有坑；能排版好 KaTeX 的 `bettertext` 很新；Mermaid 原生要么靠 `maradona`（42★）或 `huarangmeng/diagram`（55★）这种超新库，要么退回 WebView。
- **长文靠“分块 + 虚拟化 + 缓存”**：MPR 的 `LazyMarkdownSuccess`、Markwon 的 `recycler`、Lumi 的 4,096 字符块索引都是这个思路；**把整篇塞进单个 Text/TextView 一定会在 18 万字级文档上翻车**（Lumi 文档对 `compose-markdown` 的分析也是这个结论）。
- **选词/批注/搜索没有免费午餐**：Compose 原生选区跨块、跨 Lazy 项需要自研（`bettertext`、`huarangmeng` 都在自己造轮子）；Markwon 单 TextView 选词原生但跨块难；批注和搜索索引基本都要宿主自己存。

---

## 3. Android System WebView 派

### 3.1 推荐栈与体量（全部本地资产，零 CDN）

| 组件 | 版本（日期） | 协议 | Stars | 角色 | 本机实测体积（raw / gzip-9） |
|---|---|---|---|---:|---|
| **markdown-it** | 15.1.1（2026-12-19） | MIT | 22,087 | Markdown 解析（插件：脚注、任务列表、自定义容器 Callout、锚点、KaTeX 规则） | UMD min 100.7 KB / **40.3 KB** |
| **marked** | 18.4.2（2026-12-15） | MIT（npm `license`） | 37,374 | 更轻的替代解析器（GFM 内置；脚注需另配） | ESM 60.6 KB / **18.5 KB** |
| **KaTeX** | 0.19.1（2026-10-23） | MIT | 20,613 | 数学公式（同步排版，不等整页回流） | JS 266.7 KB / **74.2 KB**；CSS 24.2 KB / 3.4 KB；20 个 woff2 合计 253.7 KB；auto-render 3.4 KB；mhchem 32.9 KB |
| **MathJax**（备选） | 4.1.3（2026-07-03） | Apache-2.0 | 10,958 | 公式全功能替代（LaTeX 覆盖更全，慢／大） | tex-svg 1,806 KB / **600.5 KB**；tex-chtml 974 KB / **274.6 KB**（另加字体） |
| **Pele** | 1.13.0（2026-10-31） | MIT（LICENSE 文件；API 识别为 NOASSERTION） | 5,087 | Mermaid → SVG，零运行时依赖，CSS 变量换肤 | `pele.global.js` 716.5 KB / **267.8 KB**（官方口径 230 KB gzip；可按图型懒加载，分包每块约 20–44 KB）；第三方测 1.6.0 首图按需加载约 54 KB gzip |
| **Mermaid.js**（仅对照） | 12.1.0 | MIT | 91,597 | 官方全量 Mermaid | `mermaid.min.js` 5,364 KB / **1,528.8 KB** |
| **highlight.js** | 11.13.0（2026-12-15） | BSD-3-Clause | 25,034 | 代码高亮（`@highlightjs/cdn-assets` common 包） | 134.4 KB / **45.2 KB** |
| **DOMPurify** | 3.5.1（2026-12-02） | **(MPL-2.0 OR Apache-2.0)**（npm 字段；GitHub API 返回 Apache-2.0） | 17,597 | 消毒 Markdown 渲染出的 HTML（选 Apache-2.0 分支使用） | 30.6 KB / **12.1 KB** |

**核心包体估算**：`markdown-it + KaTeX(JS/CSS/auto-render) + highlight.js(common) + DOMPurify` ≈ 437 KB raw / **约 155 KB gzip**（不含字体；字体 254 KB 只在首次出现公式时按字形加载）；换 `marked` 可再省约 22 KB gzip。`Pele` 全量再 +268 KB gzip（换懒加载首屏约 50–60 KB gzip）。全部放 `app/src/main/assets`，离线、无外网请求、CSP 可控。

### 3.2 流式 / 分块渐进渲染：解决 18 万字级 `.md` 首开卡死

目标：18 万字中文 ≈ 540 KB UTF-8；更极端如 Lumi 的 5.49 MB / 17,045 块也要能开。关键不是“浏览器能不能排版”，而是**首屏只做最少的工作**。

**推荐管线（WebView 内自研 `renderer.html` + `renderer.js`）**：

1. **读盘不预渲染**：主线程只从 SAF 快照/资产虚拟域名把原文交给页面（`WebViewAssetLoader` 流式读取，不在 JS 里先拼整篇 HTML）。解析前先做 O(n) 的轻量分块扫描（识别围栏代码、`$$` 块、表格、标题），把文档切成**数百个顶层块**（参考 Lumi：单块上限 4,096 字符，公式块最长 16,384 字符，不切断代理对）。
2. **首屏同步只解析第一块**：`markdown-it`（或 `marked`）解析首块 → 消毒 → 插 DOM → KaTeX 渲染首屏可见公式 → 绘制。首屏工作量与文档总长解耦；其余块进入调度队列。
3. **分帧水合**：剩余块用 `requestIdleCallback` / `setTimeout(0)` 分帧解析和插入（每帧预算 4–8 ms）；解析可以放 **Web Worker**（`markdown-it` 纯文本解析可进 Worker；`katex.renderToString()` 也能在 Worker 产出 HTML 字符串，字体加载与 DOM 插入留主线程），主线程只做 DOM 与排版。
4. **`IntersectionObserver` 懒水合**：未到视口的块只放**带 `content-visibility:auto` + `contain-intrinsic-size` 的占位容器**；当块接近视口（rootMargin 约 600–1000 px）才真正渲染内部 HTML/代码高亮/Pele 图。Pele 只在块进入视口时 `render()` 或 `mount()`，图表多也不会卡首屏。
5. **远距离回收（可选）**：滚动到远处后，把远离视口的已渲染块折叠回占位并记录高度，控制 DOM 节点数和内存；上滑回来按块 ID 重新渲染。保持滚动锚点，避免跳动。
6. **流式增量（编辑器预览 / AI 输出）**：维护一个“尾部缓冲”，只重解析末尾未稳定段落，用 `requestAnimationFrame` 合并更新；未闭合的代码围栏、公式、强调临时补齐显示。与 MPR／`bettertext` 的原生流式是同一思路，只是搬到 JS。
7. **字体与高度稳定**：KaTeX 字体本地预加载（`document.fonts.ready` 后再做首次滚动定位）；图片写死 `width/height` 或 `aspect-ratio`，避免懒加载后高度变化导致进度偏移；表格外层 `overflow-x:auto` 横滑。

**首屏预算（建议写入验收）**：冷启动进页面 ≤ 200 ms 先出原生 Compose 骨架/标题栏；WebView 首帧可见（首块）≤ 500 ms（中端机）；全量后台水合 540 KB 文档 ≤ 2 s；滚动保持 60 fps（`content-visibility` 生效时）；退出销毁 WebView 后内存回到基线。

### 3.3 MathJax vs KaTeX（2026-12 实测与官方口径）

| 维度 | KaTeX 0.19.1 | MathJax 4.1.3 |
|---|---|---|
| 协议 | MIT | Apache-2.0 |
| 版本 / 最近提交 | 0.19.1（2026-10-23），2026-12-18 仍提交 | 4.1.3（2026-07-03），2026-07-03 后无新提交记录 |
| 包体（实测） | JS 266.7 KB / 74.2 KB gzip；CSS 24.2 KB / 3.4 KB；20 个 woff2 合计 253.7 KB | tex-svg 1,806 KB / 600.5 KB gzip；tex-chtml 974 KB / 274.6 KB gzip（另加字体） |
| 首帧机制 | **同步渲染，不触发整页回流**；官方称“fastest math typesetting for the web” | 模块化按需加载（v3 起单文件包也可）；官方称 v3 相对 v2 渲染时间降 60–80%，作者估计与 KaTeX 已在同一量级但 KaTeX 仍略快（2020 年讨论） |
| LaTeX 覆盖 | 常用子集 + `mhchem` 化学式；不含全部宏包/编号引用类功能 | 更完整（含更多宏包、MathML/AsciiMath 输入、SVG/CHTML 输出、可访问性） |
| 移动端长公式 | 输出为 HTML+CSS；外层包 `overflow-x:auto` 可横滑；**行内公式本身不会自动断行** | SVG/CHTML 同样需要外层横滑；包体大，首帧更重 |
| 适配场景 | **阅读器默认**：公式多、体量大、要快 | 文档里有 KaTeX 不支持的 LaTeX 命令时才懒加载它作为降级 |

结论：**KaTeX 作为默认，MathJax 只做按需降级**。如果某篇文档里出现 KaTeX 解析失败（`katex.render` 抛错），保留源码并用 MathJax 的局部渲染兜底，不要整站换成 MathJax。

### 3.4 Pele vs Mermaid.js

- **Pele 是什么**：`obsidianmd/pele`（2026-10-05 建仓，MIT，kepano/Obsidian 团队），把 Mermaid 12.1.0 语法渲染成 **SVG 字符串**，不碰 DOM、不依赖 `getBBox()`，零运行时依赖，颜色和字体走 CSS 变量（换主题不用重渲染）；支持 Mermaid 12.1.0 内置的**全部图型**；对文本做转义、限制源/输出大小，安全性有单独文档。
- **实测/公开数据**：
  - 本机实测 Pele 1.13.0 `pele.global.js`：716.5 KB raw / **267.8 KB gzip**；Mermaid 12.1.0 `mermaid.min.js`：5,364 KB raw / **1,528.8 KB gzip**（约 5.7 倍差距）。
  - Pele 官网口径：230 KB gzip vs Mermaid 1.6 MB gzip；渲染 0.05–0.3 ms vs 6–82 ms；直接依赖 0 vs 23。
  - 第三方独立基准（2026-10，headless Chromium 141，8 类图）：Pele medians 比 Mermaid 快约 100–250×；首次渲染 flowchart 36.4 ms vs 485 ms（class 17.4 vs 648 ms，ER 11.5 vs 552 ms）；Mermaid 12.1.0 默认 `layout: elk` 是首开慢的大头；SVG 输出 3.6 KB vs 75.7 KB。
- **在随身书房里怎么用**：Pele 输出 SVG 字符串 → 插入 WebView 显示 → 点击图表时 JS `postMessage({type:'diagram', svg, title})` 给 Kotlin → 原生 Compose 全屏弹层里用 AndroidSVG/Coil-SVG 画出来做双指缩放、深浅色反相切换、保存 PNG。**点开是原生灯箱，不是 WebView 里的新页面**，无缝又省心。
- **边界**：Pele 是 2026-10 新项目，64 个未关 Issue；语法目标是 Mermaid 12.1.0（不是 13.x），冷门图型的视觉细节与 Mermaid 官方有差异；但“快、小、主题化、SVG 可交互”这四点对阅读器价值极高。

### 3.5 WebView 派的真实短板（带证据）

1. **冷启动与主线程阻塞**：`WebView` 第一次创建要在主线程同步加载 Android System WebView 的 native 库（`libwebviewchromium.so`）并启动 Chromium 浏览器进程。第三方实测（Pixel 9a）：首次创建 **164 ms**，后续 11 ms / 3 ms；低端 Galaxy A13：首次 **1,038 ms**（磁盘 I/O 占 20.2%），后续 46–48 ms。**所以不要一进 App 就懒懒地建 WebView；要预建或接受骨架过渡**，也不要在 `LazyColumn` 里为每条内容建 WebView。
2. **内存**：Android Developers 官方文档（2026-12-10 更新）说明：WebView 是多进程模型，浏览器部分在 App 进程，**解析 DOM/执行 JS 的 Renderer 进程单独计账**；现代 WebView 所有 WebView 只共用一个 Renderer 进程（极少数例外）；官方 Pixel 10 Pro Fold 样例里，Renderer 进程分配后 PSS 跳到约 **55 MB**。第三方实测 Pixel 9a 首次建 WebView，App 进程 PSS 从 124,535 KB 到 160,187 KB（约 +35 MB）。要保持 1 个可复用 WebView 实例，不要多实例。
3. **与 Compose 手势/滚动冲突**：WebView 放在 `AndroidView` 里是独立 View，触摸事件归它；不要外面再套 Compose `verticalScroll`（嵌套滑动会打架），长文就让 WebView 自己吃滚动。边缘返回手势 vs 表格/代码块的横向滚动要在原生层判断；WebView 内的横向滚动区域不要贴到屏幕最左/右边缘。
4. **预测性返回**：Android 15+ 的系统返回动画要求 App 迁移到 `OnBackPressedCallback` / `OnBackInvokedCallback`（或 Compose `PredictiveBackHandler`）。WebView 页面内的历史栈**不会自动**产生系统预测性返回动画，需要自己注册回调（Android 官方 WebView codelab 的做法是 `OnBackPressedCallback` + `doUpdateVisitedHistory` 控制启用）；且官方提醒：在根 Activity 拦截返回会关掉 back-to-home 动画。阅读器里返回一般就是退出文档，影响可控，但“文档内跳转”要在设计上明确。
5. **选词与原生菜单**：WebView 自带 Chromium 选区手柄与 `ActionMode`，和 `mochi-compose`/M3E 视觉不统一；**一旦用 JS 改选区范围，Chromium 会隐藏原生手柄**——`Lumi_Books` 的 `WebViewSelectionHandles.kt` 就为此自绘了选区手柄 + 放大镜（注释原文：“Chromium hides its native handles when JavaScript changes the selection range.”）。也就是说，要做到 iOS 级选词高亮/批注，WebView 路线需要**原生叠加层**，不是白嫖。
6. **滚动同步与定位**：JS 滚动事件要节流上报（建议 rAF 合并 + 80 ms 间隔，Lumi 原生版就是这么修的）；恢复进度要等字体和图片高度稳定后再定位，否则公式/图片懒加载会把滚动位置顶偏。目录跳转按“块 ID + 块内偏移”，不要只存像素。
7. **系统 WebView 版本碎片**：CSS `content-visibility`、CSS Custom Highlight API 等需要较新的 Chromium；Android 8+ 设备大多能通过 Play 更新 System WebView，但要写特性检测与降级（例如没有 Custom Highlight API 就用 `<mark>` 包裹）。

### 3.6 WebView 派适合 / 不适合

- **适合**：长篇 `.md`、含公式/图表/复杂表格/内联 HTML 的“文档型”内容、需要与桌面 Obsidian/Typora 一致观感、需要快速上线而不想维护多套原生渲染组件。
- **不适合**：列表里成百上千条短文本（书评、摘录、章节摘要）、流式聊天气泡、需要在 Compose 中做复杂联动动效的卡片、极低端机/极追求冷启动速度的场景。

---

## 4. 混合双轨派（重点推荐）

### 4.1 分工

| 内容类型 | 判定信号（示例） | 渲染路径 | 理由 |
|---|---|---|---|
| 书摘、评论、一句话笔记、更新日志、帮助说明、卡片预览 | 长度 ≤ 约 2,000–5,000 字符，且无块级公式/无 Mermaid | **纯原生 Compose** | 零 WebView 开销、秒开，和 `mochi-compose` 同层 |
| 书摘里带行内公式 | 含 `$...$` 或 `\(...\)` | 原生 `bettertext`（KaTeX 移植）或 `enriched-markdown :math` | 不为一两个公式付 WebView 启动成本 |
| 流式 AI 回复 / 编辑实时预览 | 文本持续追加 | 原生 `bettertext` / `multiplatform-markdown-renderer` 流式态；重型内容切 WebView | 增量解析只重算尾部 |
| 打开的 `.md` / `.markdown` 文档 | 任意长度；默认进 WebView | **System WebView 分块渐进** | 公式、Mermaid、表格、脚注、Callout 上限最高 |
| 长篇 `.md` 但纯文字（无公式/图/宽表） | 可选“极速纯文本模式” | 复用 `Lumi_Books` 原生 Markdown 管线（Markwon + CommonMark 索引） | 享受 Lumi 已验证的 5.49 MB 原生性能，WebViews = 0 |
| 含 Mermaid | ```` ```mermaid ```` | WebView + Pele；点击 SVG → **原生全屏灯箱** | Pele 小、快、SVG 可交原生 |
| 含 LaTeX / 复杂表格 | `$$`、`$...$`、`|` 对齐表格 | WebView + KaTeX + 表格横滑 | 原生库要么不排版要么换行/宽度受限 |

### 4.2 路由决策（建议写成 `MarkdownRouteResolver`）

```
if (isDocumentFile) {                      // 用户从书架/SAF 打开 .md
    if (hasMath || hasMermaid || hasWideTable || length > 20_000) → WebViewChunkedRenderer
    else if (userSetting.fastPlainMode) → LumiNativeMarkdownReader
    else → WebViewChunkedRenderer
} else {                                   // 内嵌文本/卡片/流式
    if (hasInlineMath && inlineMathSupported) → NativeMathRenderer (bettertext / enriched-markdown)
    else if (isStreaming) → NativeStreamingRenderer (MPR / bettertext)
    else → NativeComposeRenderer (MPR 0.46 / 已有 Markwon)
}
```

阈值可配置；先按 2 万字符（约 60 KB）作为“短文本”上限，再按实际首屏耗时回调调参。

### 4.3 与 `Lumi_Books` 二改的接法

`Lumi_Books` 目前已经是“混合架构”：TXT/Markdown 走原生排版（Markwon + Canvas/TextView），EPUB 原书排版走 WebView（`EpubWebViewReader.kt` 259 KB、`androidx.webkit:webkit:1.16.0`），PDF 走 PDFBox/自绘。因此加一条 **WebView 长文 Markdown 通道**是顺着它的骨架长出来的，而不是另起炉灶：

- **保留**：`Lumi_Books` 的 `MarkdownNativeReader`、`MarkdownDocument`（CommonMark 索引、UTF-16 坐标、缓存）、批注/书签/进度数据模型、`MarkdownSnapshotStore`、WebDAV `.mdpack`；纯文字/极速模式继续用。
- **新增**：`WebViewMarkdownReader`（新文件，独立虚拟域名，如 `https://md-{docId}.local/`，经 `WebViewAssetLoader` 提供 `renderer.html/js/css/fonts` 与当前快照）；JS Bridge 用 `WebViewCompat.addWebMessageListener` 限定来源；事件协议：`ready`、`firstChunkRendered`、`scrollProgress(blockId, offset, ratio)`、`selection(startBlock,startOff,tuple...)`、`openDiagram(svg,title)`、`openLink(url)`、`search(query)`、`annotationTap(id)`。
- **切换**：`MarkdownRouteResolver` 在打开时决定走原生还是 WebView；用户可在菜单里强制“原排版/极速纯文本”。进度与批注统一用 **块 ID + UTF-16 偏移**（JS 字符串与 Kotlin `String` 都是 UTF-16 码元，坐标天然对齐，这是 WebView 方案的一大便利）。
- **不要做**：不要把 `/workspace/随身书房_Web版` 的 `marked 12.0.2` 直接搬进 Android；版本太旧，缺脚注/任务列表/DOMPurify，更新到上面锁定版本并补全许可清单。

### 4.4 Pele SVG → 原生 Compose 全屏灯箱

1. WebView 里遇到 `mermaid` 代码块：只渲染成 `<div class="pele-diagram" data-src="...">`，进入视口时才 `pele.mount()`；
2. 点击图：`postMessage({type:'openDiagram', svg: element.innerHTML, title})`；
3. Kotlin 侧 `WebViewCompat` 回调收 SVG 字符串（一般几 KB，Pele 常见流程图约 3–8 KB，远小于 Mermaid 的 70 KB 级）；
4. Compose `Dialog` 全屏：`AndroidSVG`/`Coil-SVG` 渲染到 `ImageBitmap`，`Modifier.pointerInput` 做双指缩放/双击复位/拖动，主题反色由 SVG 的 CSS 变量（`--pele-fg` 等）在原生侧替换或渲染时注入。
5. 好处：放大是矢量无损、不经过 WebView 二次排版、返回键是原生 `PredictiveBackHandler`。

### 4.5 双轨的批注、搜索、进度统一

- **数据模型**：一条批注 = `{docId, blockId, startOffset, endOffset, quote, color, note, createdAt}`；原生和 WebView 都按 UTF-16 偏移上报，落 Room 同一张表；`quote` 用于原文变更后的模糊重定位（Lumi 已有 `isStale` 迁移思路可沿用）。
- **高亮绘制**：原生侧复用 Lumi 的圆角高亮/划线/波浪线画笔；WebView 侧用 `<mark>`/CSS 背景或 CSS Custom Highlight API（需检测），点击高亮 `postMessage` 回原生弹批注卡片。
- **搜索**：WebView 内按块建纯文本索引（或直接使用 `markdown-it` 渲染前的文本），高亮全部匹配并逐条 `scrollIntoView({block:'center'})` 上报匹配序号；原生侧继续用 Lumi 的 UTF-16 索引。两条路都返回同一套 `{blockId, start, end}`。
- **进度**：统一“块 ID + 块内比例 + 全局比例”三元组；WebView 侧在字体/图片稳定后才校准一次，防漂移。

### 4.6 双轨的成本与风险（要认账）

- 两套渲染器 = 两套样式变量（原生 `mochi` 颜色/字号/行距，WebView CSS 变量须同步同一份 token）；
- 两套测试：原生单测 + WebView 内的 JS 测试（Playwright 可在桌面/Android WebView 跑同一份 renderer.html，参考现有 Web 版验证方法）；
- 两套依赖版本：JS 库（npm 锁版本 + 把 LICENSE 打进 assets）与原生库（Gradle 锁版本 + Maven/JitPack）；
- 选词菜单与批注卡片要共用一套原生 UI；WebView 选区手柄如需自定义还要叠加层（Lumi 已有 `WebViewSelectionHandles` 可借鉴）；
- **但换来的是**：短文本 0 启动延迟 + 长文 100% 公式/图表还原 + 原生库（Markwon/MPR/bettertext）停更或年轻化的风险被隔离在“短文本”范围内，不会拖垮整本书的阅读体验。

### 4.7 什么时候用原生、什么时候用 WebView（给团队的硬规则）

- **用原生 Compose**：≤ 2 万字符的界面内文本；无块级公式/无 Mermaid；要求即时出现、和 Compose 手势/动效强联动；流式回复。
- **用 WebView**：用户明确“打开一篇 `.md` 文档”；内容含 `$$` 块、`$...$` 行内公式（多于 2 个）、`mermaid` 围栏、宽表格（≥ 5 列或长单元格）、脚注/HTML；文档 > 60 KB；或者用户手动切到“完整排版”。
- **例外**：纯文字长篇且用户开启“极速纯文本” → 走 Lumi 原生管线；KaTeX 解析失败 → 局部降级 MathJax。

---

## 5. 专项能力对比（选词/批注/搜索、公式、Mermaid、流式）

### 5.1 选词高亮、批注与搜索

| 方案 | 选词 | 高亮/批注 | 搜索 | 关键限制 / 证据 |
|---|---|---|---|---|
| **MPR 0.46.0** | 依赖外包 `SelectionContainer`（官方 sample 写法） | 无内建；需宿主以 `AnnotatedString`/自绘叠层实现 | 无内建 | 库内无 `SelectionContainer`；Lazy 模式下跨项选区还要处理 Compose 自身限制（未真机验证） |
| **Markwon（Lumi 管线）** | 单 `TextView` 原生选区 | Lumi 已实现圆角高亮/直线/双线/波浪线/虚线批注，改色不重新分页 | Lumi 已有 UTF-16 索引搜索与定位 | Lumi 文档承认“跨页选区手柄和卷页尚无真机手势验证”；RecyclerView 多块之间做连续选区要自研 |
| **bettertext 0.1.7** | 自带布局与选区（跨多段文本与懒列表，README 口径） | 提供选区 API，批注/高亮需宿主包一层 | 无内建 | 因 Compose Issue `233102278` 无法用 `SelectionContainer`，作者自造选区；API 仍年轻 |
| **enriched-markdown 0.3.0** | `selectable = true` 默认开 | 无内建批注；`spoiler` 遮罩属于展示效果 | 无内建 | 以单个 Compose 文本层为主，跨块/惰性列表选区未见说明 |
| **huarangmeng 1.8.1** | ✅ 跨块选词 + 系统复制/翻译菜单，可自定义 `selectionToolbar` | 可用 `inlineDecoration` 等扩展；批注需宿主做 | ✅ 内置 `rememberMarkdownTextSearchState()`：当前项/全部匹配独立高亮、`reveal()` 定位 | 搜索覆盖段落/标题/表格单元格文本，但不跨块/单元格/组件，且不含代码块、图片 alt、公式/图源码 |
| **System WebView 栈** | 浏览器原生 DOM Selection | JS 侧以 `<mark>`/CSS Custom Highlight API 上色，点击高亮块 `postMessage` 回原生弹批注卡 | JS 侧对块文本建索引，`scrollIntoView({block:'center'})` 定位 | **用 JS 改选区后 Chromium 会隐藏原生手柄**（Lumi `WebViewSelectionHandles.kt` 亲证），要做 iOS 级手柄需原生叠加层；JS 与 Kotlin 字符串同为 UTF-16 码元，偏移可直接对齐 |

**建议**：短文本用原生选词（MPR 外包 `SelectionContainer`，或 `bettertext`/`enriched-markdown` 自带）；长文用 WebView DOM 选区 + 原生叠加手柄/批注卡；批注数据统一为 `blockId + startOffset + endOffset + quote`，两种渲染器共用。

### 5.2 LaTeX 公式方案对比

| 方案 | 协议 | 行内 / 块级 | 长公式处理 | 性能与成熟度 |
|---|---|---|---|---|
| **KaTeX 0.19.1（WebView）** | MIT | `$...$` / `$$...$$`（配 auto-render 或 markdown-it 规则） | 块级外包 `overflow-x:auto` 横滑；行内公式本身不自动断行，可对超宽行内公式降级为块级横滑 | 同步渲染、不触发整页回流；20,613★，维护活跃；本报告默认 |
| **MathJax 4.1.3（WebView）** | Apache-2.0 | 支持更多 LaTeX 宏包/环境，另有 MathML/AsciiMath 输入 | 同样需要外层横滑 | 包体大、首帧重；只在 KaTeX 解析失败时局部降级 |
| **Markwon `ext-latex` + JLatexMath** | 扩展 GPL-2.0-or-later + 链接例外 | 语法特殊：块级单独成行 `$$`；行内 `$$...$$` 且默认关闭，要 `MarkwonInlineParserPlugin` | 画成 `Drawable`；长行内公式不自动换行，容易压行 | 2020 年的库，最后发布 2020-04；胜在离线、无 JS；Lumi 用串行后台任务生成、失败保留源码 |
| **bettertext `:latex`** | MIT | `$...$` / `$$...$$`，含 `mhchem` | 行内长公式像浏览器 KaTeX 一样在关系符/二元运算符后换行 | 移植 KaTeX 0.19.1；很新（v0.1.7，5★） |
| **RaTeX 0.1.16 / RaTeX-CMP** | MIT | `RaTeXView` 块级、`RaTeXSpan` 行内基线对齐、自动扩行高 | 未见自动换行说明（未核实） | Rust+JNI+Canvas；1,629★；16 KB 页对齐需实测；只负责公式 |
| **enriched-markdown `:math`** | MIT | `$...$` 行内、`$$...$$` 块级（需开插件） | 块级独立且可横向滚动；长按复制源码 | 0.3.0；无 32 位 x86 so；未核实行内自动换行 |
| **huarangmeng 自研 LaTeX** | MIT | `$...$` / `$$...$$`、`\tag{}`、`\ref{}` | 未见说明（未核实） | 1.8.1；KaTeX 字体；55★ |

**建议**：默认 KaTeX（WebView）；原生短文本若带公式，优先 MIT 的 `bettertext`（换行体验最接近浏览器），其次 `enriched-markdown :math` / `RaTeX`；继续保留 JLatexMath 时务必带上 GPL 例外声明。

### 5.3 Mermaid 图表方案对比

| 方案 | 形态 | 体量（实测/公开） | 图型与交互 | 适用结论 |
|---|---|---|---|---|
| **Pele 1.13.0（WebView）** | 纯 TS，输出 SVG 字符串，零 DOM 测量、零依赖 | 全量 716.5 KB raw / **267.8 KB gzip**；可按图型懒加载，分包约 20–44 KB | 全量 Mermaid 12.1.0 内置图型；CSS 变量换肤；文本转义与大小限制；点击可回传 SVG 给原生灯箱 | **推荐主力**；2026-10 新库，64 个未关 Issue |
| **Mermaid.js 12.1.0（WebView）** | 官方完整实现 | `mermaid.min.js` 5,364 KB / **1,528.8 KB gzip** | 生态最全；主题配置；首开默认 ELK 布局约 485 ms（第三方测） | 只在遇到 Pele 不支持的语法/图型时按需懒加载兜底 |
| **maradona 0.1.0** | 原生 Compose（KMP），纯 Kotlin 解析布局 | 42★，0.1.0（2026-11-04） | 23 种 Mermaid 图族；平移/双指缩放/双击复位/节点点击/无障碍遍历；SVG 导出 | 观察/研发方向；暂不足以替代 Pele |
| **huarangmeng/diagram（1.8.1）** | 原生 Compose 模块（Mermaid/PlantUML/DOT） | 55★ 项目的子模块 | 未核实渲染保真度与图型覆盖 | 观察 |
| **rikkahub `mark.html`** | WebView + esm.sh CDN 的 mermaid 10.6.1 | 需外网 CDN | 只作预览模板 | 不符合离线要求；仅作思路参考 |

**建议**：WebView 内用 Pele 渲染，图块进入视口才渲染；点击图表把 SVG 交给原生 Compose 全屏灯箱，避免在 WebView 内做缩放页面。

### 5.4 流式增量渲染机制对比

| 方案 | 机制 | 未完语法处理 | 备注 |
|---|---|---|---|
| **MPR 0.46.0** | `rememberStreamingMarkdownState()` 追加 chunk；`StreamingMarkdownState.snapshot` 暴露 `stableAst` 与 `unstableAstTail`，只重解析不稳定尾部 | 尾部按未完成节点渲染 | 原生流式最成熟之一；配合 `LazyMarkdownSuccess(streamingMarkdownState, snapshot, …)` 只组合可见节点 |
| **bettertext 0.1.7** | append 只重解析变化的尾部（解析器增量） | 未闭合粗体、公式临时闭合或隐藏，不闪源码 | 为 LLM 聊天回复设计；`rikkahub` 3.x 生产使用 |
| **huarangmeng 1.8.1** | 增量解析复用未变内容；`MarkdownParserConfig.LlmStreaming` 以 16 字符阈值或遇换行提前刷新，display-frame 合并 | 未闭合围栏/公式/强调临时补齐 | 文档说“输入变换器默认支持流式，重写时 RestartOnRewrite” |
| **System WebView（自研）** | 尾部缓冲只重解析末尾未稳定段落，`rAF` 合并 DOM 更新；首屏渲染另走分块 + `IntersectionObserver` 水合 | JS 侧补齐未闭合围栏/公式 | 与原生流式同思路；解析可进 Web Worker；需要防抖避免每个 token 都排版 |
| **Markwon 4.6.2** | 无内建流式；每次 `setMarkdown` 全量重排 | 无 | 可用节流 + 局部替换模拟，但不算流式方案 |
| **jeziellago compose-markdown** | 无流式；`AndroidView` 更新时 `resetTextState()` + `setMarkdown` 全量刷新 | 无 | 容易在流式场景闪烁 |

### 5.5 WebView 离线安全沙盒清单（落地时逐条勾）

1. **虚拟源**：每篇文档用 `WebViewAssetLoader` 挂 `https://md-{docId}.local/`（或按应用沙盒隔离），**禁用 `file://`**；`setAllowFileAccess(false)`、`setAllowContentAccess(false)`、`setAllowFileAccessFromFileURLs(false)`、`setAllowUniversalAccessFromFileURLs(false)`。
2. **JS Bridge**：只用 `WebViewCompat.addWebMessageListener`（`androidx.webkit:webkit:1.16.0`）并限定 `allowedOriginRules`；消息按 JSON schema 校验类型与长度上限（SVG 字符串、偏移、URL）。
3. **CSP**：`default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'none'`（KaTeX 会写内联样式，需 `'unsafe-inline'` 或 nonce；如必须显示网络图片，走原生代理下载再喂给虚拟源，不放开 `connect-src`）。
4. **消毒**：Markdown → HTML 后先过 DOMPurify（`FORBID_TAGS: ['style','iframe','form']` 等），KaTeX 设 `trust: false`；Pele 本身转义文本并限制输出大小，仍建议外层再限一次。
5. **外链**：`shouldOverrideUrlLoading` 拦截所有非本文档源的跳转，交给 `mochi-compose` 的 Safari 级内嵌浏览器 Sheet 打开。
6. **资源**：所有 JS/CSS/字体/图标从 APK assets 提供，构建期校验 SHA-256；禁止运行时从 CDN 拉（`rikkahub` 的 `esm.sh` 写法不可照搬，离线会白屏）。
7. **生命周期**：全屏阅读页只持有一个 WebView 实例；离开即 `destroy()` 并清缓存/回调，避免多个 Renderer 或 WebView 泄漏；旋转屏幕重建时用 `WebView.saveState`/快照恢复进度。

---

## 6. 横向总表（核心验收表）

> 图例：✅ 原生支持；◐ 部分/需插件或宿主补；❌ 不支持；“未核实”= 文档未提且本次未跑实测。

| 方案 | 协议 | 维护（2026-12：Stars / 最新版 / 最近提交） | GFM 表格 / 任务 / 脚注 / Callout | LaTeX 行内 + 块级 | Mermaid | 长文（10–20 万字 / 600 KB+） | 流式 | 选词 / 批注 / 搜索 | 工程复杂度 |
|---|---|---|---|---|---|---|---|---|---|
| **MPR 0.46.0** | Apache-2.0 | 1,166★ / 0.46.0 (10-13) / 12-12 | ✅ 表 / ✅ 任务 / 未核实 / ✅ GitHub Alerts | ❌ 只显示源码 | ❌ | ◐ `LazyMarkdownSuccess` 虚拟化；巨型单段/单表仍需自管 | ✅ 尾部分块增量 | ◐ 需外包 `SelectionContainer`；批注/搜索自研 | 低–中 |
| **Markwon 4.6.2（+Lumi 管线）** | Apache-2.0（LaTeX 扩展依赖 GPL-例外） | 3,423★ / 4.6.2 (2021-02-08) / master 2021-03-15 | ✅ 表（有保留）/ ✅ 任务 / ❌ 官方无 / ◐ HTML 可做 | ◐ `$$` 语法 + JLatexMath，默认行内关闭、不自动换行 | ❌ | ✅ 有 Lumi 实测：5.49 MB 热开 222 ms / WebViews 0；极端单段 2.49 MB 冷解析 11.65 s | ❌ 无内建（可自研） | ◐ TextView 原生选词；跨块/跨页手柄未真机验收；批注/搜索 Lumi 已有 | 高（已投入） |
| **jeziellago compose-markdown 0.7.3** | MIT | 880★ / 0.7.3 (10-08) / 10-08 | ✅ / ✅ / ❌ / ❌ | ❌ | ❌ | ❌ 单 TextView 全量 | ❌ | ◐ `isTextSelectable` | 低 |
| **bettertext 0.1.7** | MIT | 5★ / 0.1.7 (11-23) / 11-23 | ✅ / 未核实 / ✅ details HTML / 未核实 | ✅ KaTeX 端口，行内自动换行 | ❌ | ◐ 自研布局 + 懒列表选词；长文未验证 | ✅ 只重解析尾 | ✅ 自带跨块选词；搜索/批注自研 | 中（新库） |
| **enriched-markdown 0.3.0** | MIT | 1,404★ / 0.3.0 (10-15) / 12-19 | ✅ / ✅ / 未核实 / ✅ Alert | ✅ 可选 `:math`（`$…$` + `$$…$$` 横滑） | ❌ | ◐ 未见长文虚拟化说明 | ❌ 未见（未核实） | ✅ `selectable=true` 默认；批注/搜索自研 | 低–中 |
| **huarangmeng Markdown 1.8.1** | MIT | 55★ / 1.8.1 (12-01) / 12-15 | ✅ / ✅ / ✅ / ✅ admonition | ✅ 自研引擎（KaTeX 字体，`\tag`/`\ref`） | ✅ 原生 diagram 模块（Mermaid/PlantUML/DOT） | ◐ 增量更新；超长文未验证 | ✅ 16 字符阈值/换行提前 | ✅ 跨块选词 + 内置搜索 | 中（新库、小社区） |
| **compose-richtext alpha05** | Apache-2.0 | 990★ / 1.0.0-alpha05 (06-08) / 06-08 | ◐ / 未核实 / ❌ / ❌ | ❌ | ❌ | ◐ 支持 Lazy 顶层渲染 | 未核实 | ◐ 富文本选区 | 中（实验性） |
| **commonmark-java 0.33.0 + 自绘** | BSD-2 | 2,710★ / 0.33.0 (11-21) / 12-15 | ✅ 扩展（表/任务/脚注/自动链接等） | ❌ 需自接 | ❌ | ✅ 解析线性；渲染全靠自己 | ❌ | 全靠自己 | 极高 |
| **System WebView：markdown-it + KaTeX + Pele + highlight.js + DOMPurify** | MIT / BSD-3 / MIT / MIT / MIT / MPL-2.0 OR Apache-2.0 | 全部 2026-12 活跃（见 3.1） | ✅ 表/任务/脚注/自定义容器 Callout | ✅ KaTeX（行内+块级，块级横滑） | ✅ Pele（Mermaid 12.1.0 图型；SVG 可交原生灯箱） | ✅ 分块 + Worker + IntersectionObserver + content-visibility；浏览器自身零上游长文优化，需自研管线 | ✅ 尾部增量（自研） | ◐ 浏览器选区强；自定义手柄/菜单需原生叠加层；搜索/批注 JS 可做 | 中–高（JS 管线 + 原生胶水） |
| **System WebView：marked + MathJax + Mermaid.js** | MIT / Apache-2.0 / MIT | 活跃 | ✅ | ✅ MathJax 更全但更重 | ✅ 官方 Mermaid 但 1.53 MB gzip | ◐ 同上，但首屏更重 | ◐ | ◐ | 中–高 |

**补充：原生数学/图表组件体量（供替换参考）**

| 组件 | 协议 / Stars / 版本 | 说明 |
|---|---|---|
| `ru.noties:jlatexmath-android` 0.2.0 | GPL-2.0-or-later + 独立模块链接例外 / 最后发布 2020-04-30 | Markwon `ext-latex` 的底层；Lumi 已打包其声明与源码归档指针 |
| `erweixin/RaTeX` 0.1.16 | MIT / 1,629★ / 2026-11-16 | Rust + JNI + Canvas；AAR 自带 KaTeX 字体；16 KB 页对齐注意事项 |
| `RaTeX-CMP` 0.1.16.1 | MIT / 34★ / 2026-12-11 | Compose Multiplatform 封装 `RaTeX` |
| `rock3r/maradona` 0.1.0 | Apache-2.0 / 42★ / 2026-11-04 | 23 种 Mermaid 图型原生 Compose；pan/zoom/click；SVG 导出 |

---

## 7. 许可证：Apache-2.0 vs AGPL-3.0 及组件合规

### 7.1 Apache-2.0 与 AGPL-3.0 的关键差异

| 维度 | Apache-2.0（Lumi_Books 现协议） | AGPL-3.0（rikkahub / Readest 等） |
|---|---|---|
| 传染性 | 无（宽松） | **强网络传染**：分发修改版，或让用户通过网络与修改版交互，须按 AGPL-3.0 提供完整对应源码 |
| 闭源/商业 | 可以闭源分发、可商用 | 不能把衍生作品闭源；商业闭源基本不可行（除非作者另授权） |
| 专利 | 明确授予专利许可，含专利 retaliation 条款 | GPLv3 体系也有专利条款，但整体义务重得多 |
| 与其它协议兼容 | Apache-2.0 可并入 GPLv3/AGPLv3（FSF 认可兼容）；若坚持 Apache-2.0，**不能把 AGPL 源码混进来** | 与 Apache-2.0 代码混合时，整体须按 AGPL-3.0 发布（Apache 部分可保留原声明） |
| 这次项目的实际影响 | 二改 `Lumi_Books` 后可以继续 Apache-2.0 开源，也能保留将来闭源/上架的灵活性；保留 `LICENSE` 与 `NOTICE` 即可 | 只要抄了 `rikkahub` 的源码进代码库，整个随身书房（含二改部分）就得 AGPL-3.0 开源；不想被传染就别抄源码 |

### 7.2 逐项组件合规备注（2026-12-20 核实）

- **`rikkahub/rikkahub` = AGPL-3.0**。它的 `Markdown.kt`、`mark.html`、`MarkdownParagraphs.kt` 等**不可复制**。但它的 Markdown 依赖：`bettertext` **MIT**、KaTeX**MIT**、highlight.js **BSD-3**、`markdown-it` **MIT**、`mermaid` **MIT**——都可以合规直接作为依赖或独立实现；插件/HTML 脚手架按公开思路自己写。
- **`Lumi_Books` = Apache-2.0**（406★，2026-12-20 仍提交）。保留 `LICENSE`、`NOTICE` 及其 `assets/licenses/markdown-native/` 下的第三方声明；二改后若继续开源，继续 Apache-2.0 最省事。
- **`Markwon` 核心 = Apache-2.0；`ext-latex` 的 `ru.noties:jlatexmath-android:0.2.0` = GPL-2.0-or-later + 独立模块链接例外**（依据 Lumi 仓库自带的 license README）。若发行包要极简合规，优先换 MIT 的 `bettertext`（KaTeX 移植）或 `RaTeX`，或把公式交给 WebView 的 KaTeX（MIT）。
- **`marked`**：npm registry `license: MIT`、Meta 包体 18.5 KB gzip；GitHub API 返回 `NOASSERTION`（许可证文件命名原因），按 MIT 使用并随包附 LICENSE。
- **`obsidianmd/pele`**：仓库 `LICENSE` 为 **MIT**（Copyright © 2026 kepano），其中附带一个 Lucide 图标 ISC 声明（只影响它自带的图标资源）；GitHub API 的 `NOASSERTION` 是识别问题。使用时保留 `LICENSE`（含 Lucide 注记）。
- **`erweixin/RaTeX`**：仓库 `LICENSE` 为 **MIT**（API 同样 `NOASSERTION`）。
- **`DOMPurify`**：**MPL-2.0 OR Apache-2.0** 双许可（npm `license` 字段），选 Apache-2.0 分支使用；GitHub API 显示 Apache-2.0。
- **`KaTeX` MIT、`MathJax` Apache-2.0、`highlight.js` BSD-3、`mermaid` MIT、`markdown-it` MIT**。
- **原生库**：MPR Apache-2.0；`bettertext` MIT（其 KaTeX 源码 MIT、mhchem 扩展 Apache-2.0、KaTeX 字体 OFL）；`enriched-markdown` MIT；`huarangmeng/Markdown` MIT；`compose-richtext` Apache-2.0；`maradona` Apache-2.0；`compose-markdown` MIT；`commonmark-java` BSD-2-Clause。

### 7.3 结论

**保持 Apache-2.0 完全可行**，推荐栈里所有组件都可以用 MIT/BSD/Apache/MPL 双许可合规拼起来；**不要为了“参考 rikkahub 的 Markdown 实现”去引入 AGPL 源码**。只有当团队决定“这个二改项目以后也 AGPL 全开源”时，才可以考虑 AGPL 生态的代码复用——但那样会失去闭源商业灵活度。

---

## 8. 最终选型建议：Android 随身书房

### 8.1 主方案（推荐）：混合双轨

**短文本 / 卡片 / 流式 → 原生 Compose；长篇 `.md` 文档 → System WebView 分块渐进。**

#### 8.1.1 原生侧（短文本）落地清单

| 优先级 | 选择 | 版本（锁定） | 说明 |
|---|---|---|---|
| 默认 | `com.mikepenz:multiplatform-markdown-renderer` + `-m3` + `-coil3` | **0.46.0**（Apache-2.0） | 表格/任务/Alert/流式/懒加载齐全；短文本不带公式时直接用；不追 0.47.0-rc |
| 公式增强 | `com.github.re-ovo.bettertext:*`（`text`/`markdown`/`latex`/`highlight`） | **0.1.7**（MIT，JitPack） | 短文本里出现 `$...$` 或流式 AI 回复时启用；锁版本 + 保留回退到“显示源码”的开关 |
| 已有底座 | `Lumi_Books` 原生 Markdown 管线（Markwon 4.6.2 + CommonMark 0.24 + JLatexMath） | 随 Lumi_Books | 作为“极速纯文本模式”复用，不做新功能扩张；`jlatexmath` 许可声明原样保留 |
| 可选观察 | `com.swmansion.enriched.markdown:compose` | 0.3.0（MIT） | 若要把选词默认开、spoiler、Alert 本地化做进短文本，可先做 PoC 对比 |

> 注：MPR 不做 LaTeX 排版；短文本里有公式就走 `bettertext`（或交给 WebView）。`bettertext` 只有 5★、单人维护，所以必须锁 0.1.7、写降级、并在 CI 里盯 Compose 升级回归。

#### 8.1.2 WebView 侧（长文档）落地清单

**依赖（全部本地打包，锁版本，附 LICENSE）**：

- `markdown-it@15.1.1`（MIT）+ `markdown-it-footnote`、`markdown-it-task-lists`、自定义 Callout 容器规则（`> [!NOTE]` 等）；锚点/目录用 `markdown-it-anchor` 或自己扫描标题；
- `katex@0.19.1`（MIT）+ `auto-render`（或自定义 markdown-it 规则）+ `mhchem`（可选）；字体放 `assets/md/fonts/katex/`；
- `pele@1.13.0`（MIT，按需懒加载 `pele/lazy` 或 `pele.global.js`）；自定义 CSS 变量适配纯白/OLED 纯黑/护眼；
- `highlight.js@11.13.0`（BSD-3，只打 common 语言包）；
- `dompurify@3.5.1`（Apache-2.0 OR MPL-2.0，按 Apache-2.0 使用）；
- 兜底：`mathjax@4.1.3`（Apache-2.0）只在 KaTeX 解析失败的片段按需局部加载（或直接保留源码 + 错误提示，第一版甚至可不打）。

**渲染管线**（按 3.2 节）：分块扫描 → 首块同步 → 分帧/Worker 水合 → `IntersectionObserver` 懒渲染 → `content-visibility` 控 DOM → 进度/选区/图灯箱走 JS Bridge（`WebViewCompat.addWebMessageListener`）→ `WebViewAssetLoader` 独立虚拟 HTTPS 源（`https://md-{docId}.local/`，禁用 `file://`）。

### 8.2 备选方案

- **B. 纯 WebView 统一栈**：所有 Markdown（含短文本）都进一个常驻 WebView。
  - 优点：只有一套渲染核心、一致性最好、公式/图/表一步到位。
  - 缺点：卡片/列表里放 WebView 内存和滚动会很痛；冷启动 164–1,038 ms；选词/菜单/手势都要叠原生层。**只有当短文本场景极少（例如只做文档阅读器）时才考虑。**
- **C. 纯原生**：MPR / `bettertext` / `huarangmeng` 全包。
  - 优点：无 WebView、最丝滑、最“原生”。
  - 缺点：Mermaid 只能靠 `maradona`（42★）或 `huarangmeng/diagram`（55★）这类很新的库，无法保证 Mermaid 12.x 全图型还原；KaTeX 级长公式和复杂表格仍要大量自研；和桌面 Obsidian 的还原度会差一截。**除非项目明确放弃 Mermaid、且接受公式子集，否则不建议。**

### 8.3 验收与性能门槛（建议写进任务清单）

1. **短文本**：1,000 字符卡片首帧 < 1 帧（Compose 预合成后 < 16 ms）；万条列表滚动无 WebView 实例。
2. **长文**：540 KB / 18 万字 `.md`：首块可见 ≤ 500 ms，全量水合 ≤ 2 s，滚动无 > 2 帧掉帧（中端机）；5.49 MB 文档不崩溃、可打开（首屏 ≤ 1 s，渐进水合）。
3. **公式**：`$E=mc^2$`、`$$\frac{-b\pm\sqrt{b^2-4ac}}{2a}$$`、超宽矩阵/长等式块可横滑不撑破页面；离线无外网请求。
4. **Mermaid**：flowchart/sequence/class/state/ER/pie 至少 6 类离线渲染成功；点击图表弹原生全屏灯箱，双指缩放顺滑，返回键走 `PredictiveBackHandler`。
5. **选词**：跨块选词、复制、批注写入 Room、重新打开后高亮位置不漂移（浅色/纯黑/字号 3 档各测一遍）。
6. **进度**：滚动 50% 退出重进恢复误差 ≤ 1 个块；目录跳转精确到标题。
7. **合规**：`assets/licenses/` 列出全部 JS 库（含 Pele 的 Lucide 注记、DOMPurify 双许可选择、KaTeX 字体 OFL）；保留 Lumi_Books 的 Apache-2.0 `LICENSE`/`NOTICE`；无任何 `rikkahub` 源文件。

### 8.4 建议落地顺序

1. **P0（1 周内可验证）**：把 `renderer.html/js` 在 `Lumi_Books` 的 `assets` 里搭起来（`markdown-it` + `KaTeX` + `Pele` + `highlight.js` + `DOMPurify`），用 18 万字与 5.49 MB 两个样本压首开；接 `WebViewAssetLoader` 虚拟源 + `addWebMessageListener`；实现首块同步 + `IntersectionObserver` 懒水合 + Pele 点击回传 SVG。
2. **P1**：接进度/目录/搜索/高亮批注（统一块 ID + UTF-16 偏移）；Pele 原生全屏灯箱；深浅色与字号 token 对齐 `mochi-compose`。
3. **P2**：短文本接入 MPR 0.46.0（+ 可选 `bettertext` 0.1.7 公式增强）；实现 `MarkdownRouteResolver`；把 Lumi 原生 Markdown 保留为“极速纯文本模式”。
4. **P3**：性能打磨（Worker 解析、`content-visibility`、图片占位、远距离回收、WebView 预热策略）、无障碍与 TalkBack、回归测试。

---

## 9. 未核实项与调研边界（如实标注）

1. **没有真机跑分**：本报告未在 Android 真机上跑过 MPR／bettertext／enriched-markdown／huarangmeng／WebView 栈的对比基准；文中性能数字来自各自 README、Lumi_Books 仓库文档、第三方博客或官方文档，已逐条注明来源。
2. **第三方 WebView 测量**：WebView 冷启动 164 ms / 1,038 ms、首次 PSS 增约 35 MB 来自第三方技术博客（Pixel 9a、Galaxy A13）；Android Developers 官方文档的 Renderer PSS ~55 MB 是 Pixel 10 Pro Fold 的样例，均不能当作所有机型的保证。
3. **功能“未核实”项**：
   - MPR 是否支持脚注（README 未列出，源码未见 Footnote 处理）；
   - `enriched-markdown` 是否有增量流式（Android README 未提）；
   - `bettertext` 的脚注/任务列表/复杂嵌套表格覆盖度（README 只列了 GFM、math、HTML、tables、details，本次未跑样例）；
   - `huarangmeng/Markdown` 的 Mermaid/PlantUML/DOT 原生渲染质量、超长文内存（仅 55★，缺第三方评测）；
   - `maradona` 对 23 种图型的实际渲染保真度（42★，0.1.0）；
   - `Markwon` 表格“with limitations”的具体边界（未见逐条列表）；
   - Pele 1.13.0 与 Mermaid 12.1.0 的逐图型差异（第三方基准只测 8 类）。
4. **版本快照**：Stars、Release、提交日期均为 2026-12-20 抓取；开源项目迭代快（尤其 `bettertext`、`huarangmeng`、`maradona`、`Pele` 都在 2026 年 Q4 密集发版），接入前请重新核对一次最新 Release 与 LICENSE。
5. **GitHub 许可证字段与仓库 LICENSE 文件不一致**：`marked`、`obsidianmd/pele`、`erweixin/RaTeX` 的 API `license` 显示 `NOASSERTION`，本报告以仓库 LICENSE 文件与 npm 字段为准（分别为 MIT、MIT、MIT），仍建议法务以文件原文为准。

---

## 附录 A：关键证据索引（2026-12-20 访问）

- **Lumi_Books**：<https://github.com/huangder/Lumi_Books>（Apache-2.0，406★）
  - `app/build.gradle.kts`（Markwon 4.6.2、`ru.noties:jlatexmath-android:0.2.0`、commonmark 0.24、`androidx.webkit:webkit:1.16.0`）
  - `docs/markdown-reading.md`、`docs/markdown-scroll-performance.md`、`docs/tech.html`
  - `app/src/main/java/com/huangder/lumibooks/ui/reader/MarkdownNativeReader.kt`、`WebViewSelectionHandles.kt`
  - `app/src/main/assets/licenses/markdown-native/README.txt`（JLatexMath GPL 例外声明）
- **原生库**：
  - <https://github.com/mikepenz/multiplatform-markdown-renderer>（Apache-2.0，v0.46.0 / v0.47.0-rc01）
  - <https://github.com/noties/Markwon>（Apache-2.0，v4.6.2）
  - <https://github.com/jeziellago/compose-markdown>（MIT，0.7.3）
  - <https://github.com/rikkahub/rikkahub>（AGPL-3.0，3.4.0）、<https://github.com/re-ovo/bettertext>（MIT，v0.1.7）
  - <https://github.com/software-mansion/enriched-markdown>（MIT，Android compose 0.3.0）
  - <https://github.com/huarangmeng/Markdown>（MIT，1.8.1）
  - <https://github.com/halilozercan/compose-richtext>（Apache-2.0，1.0.0-alpha05）
  - <https://github.com/commonmark/commonmark-java>（BSD-2-Clause，0.33.0）
  - <https://github.com/erweixin/RaTeX>（MIT，v0.1.16）、<https://github.com/darriousliu/RaTeX-CMP>（MIT，0.1.16.1）
  - <https://github.com/rock3r/maradona>（Apache-2.0，0.1.0）
  - <https://github.com/feice11/mochi-compose>（Apache-2.0，v0.6.6）
- **WebView 栈**：
  - <https://github.com/markedjs/marked>（v18.4.2）、<https://github.com/markdown-it/markdown-it>（15.1.1）
  - <https://github.com/KaTeX/KaTeX>（v0.19.1）、<https://github.com/mathjax/MathJax>（v4.1.3）
  - <https://github.com/obsidianmd/pele>（1.13.0，MIT）与 <https://pele.run/>（官方“230 kB gzip / 0.05–0.3 ms”口径）
  - <https://github.com/highlightjs/highlight.js>（v11.13.0）、<https://github.com/cure53/DOMPurify>（3.5.1）
  - <https://github.com/mermaid-js/mermaid>（12.1.0，对照）
- **系统行为/性能参考**：
  - Android Developers《WebView and memory》（2026-12-10 更新）：<https://developer.android.com/topic/performance/memory/guide/webview-memory>
  - Android Developers《Add support for the predictive back gesture》（2026-12-17 更新）与 WebView predictive back Codelab
  - 第三方 WebView 初始化实测（Pixel 9a 164 ms / Galaxy A13 1,038 ms）：<https://velog.io/@kmkim2689/android-webview-initialization-cost-analysis>
  - Pele 与 Mermaid 12.1.0 独立基准（8 类图、bundle 体积、首帧）：<https://ai.satyajit.si/articles/pele>
- **本报告实测文件**：`research/android_md/`（GitHub 元数据 JSON、Release Atom、`libs.versions.toml` 摘录、README/源码、`sizes/` 体积实测）。

---

*调研：2026-12-20 · 数据文件存于 `research/android_md/`（GitHub 元数据 JSON、Release Atom、npm/Maven 版本与体积实测、README 与源码摘录）。*
