# 随身书房 · 离线 Markdown 渲染核（md-engine）集成说明

> 目录：`/workspace/shufang-modules/md-engine/`
> 版本：`1.0.0`（100% 离线，零外网依赖）
> 本次未改动 `/workspace/shufang-reader/`（避免与正在进行的 M0 冲突）。以下合入步骤供 M0 完成后由主 Agent / M1 执行。

---

## 1. 交付内容

| 文件 / 目录 | 说明 |
| --- | --- |
| `index.html` | 独立预览页（含演示用主题切换按钮；生产宿主可只保留 `#sf-flow` 与脚本引用） |
| `md-boot.js` | 演示启动脚本：HTTP(S) 下 `fetch('test_doc.md')`，`file://` 下回退 `test_doc.js`；支持 `?theme=oled`、`?restore=<headingId\|0.42>`。**生产宿主可不用它**，改为调用 `ShufangMd.open(markdown, opts)` |
| `md-engine.js` | 渲染核：预处理（公式 / Callout / 脚注 / 围栏保护）→ marked → DOMPurify → 分块懒水合 → 四枚空间锚点 → JSBridge 适配 |
| `md-engine.css` | 全部样式与主题令牌（晨白 `#FFFFFF` + 冷灰白 `#F2F2F7`；OLED `#000000`；零米黄） |
| `vendor/` | 本地离线库：`marked.min.js`（12.0.2）、`purify.min.js`（DOMPurify 3.5.1）、`highlight.common.min.js`（11.13.0）、`pele.global.js`（1.13.0）、`katex/`（0.19.1，含 20 个 woff2 字体）、`LICENSES.txt` |
| `test_doc.md` | 离线样张：5 章长文、3 处行内 + 2 处块级公式、2 张 Pele 流程图、Kotlin / JavaScript 代码块、表格、5 种 Obsidian Callout、3 条脚注、外链与文内锚点、任务清单 |
| `test_doc.js` | 由 `test_doc.md` 自动生成，仅供 `file://` 双击预览回退（不随 APK 发布） |
| `shots/` | Playwright 断网实测截图（必选 4 张 + 附加 4 张）与 `验收实测日志.txt` |
| `tests/test_offline.py` | 可复现的离线端到端实测脚本（51 项断言）与 `tests/report.json` |

### 快速预览

```bash
# 方式 A：本地 HTTP（任意静态服务器）
cd /workspace/shufang-modules/md-engine && python3 -m http.server 8765
# 浏览器打开 http://127.0.0.1:8765/index.html
#   ?theme=oled 切 OLED；?restore=0.31 恢复进度并触发 1.2s 淡蓝闪显

# 方式 B：直接双击 index.html（file://，会自动加载 test_doc.js）

# 离线实测（Playwright + Chromium headless，约 20s）
cd /workspace/shufang-modules/md-engine && python3 tests/test_offline.py
```

---

## 2. 强制规范与实现落点

- **纯上下连续滚动，禁分页**：无任何横向分页 / 翻页状态；`setLayoutMode`、`nextPage`、`prevPage` 均为空操作。文档高度由块级内容自然撑开，滚动容器为页面窗口。
- **四枚极克制的空间锚点**：
  1. **右侧 2px 章节刻度轨**：`2px` 轨道（`--sf-rail-track: rgba(60,60,67,.09)` / OLED `rgba(235,235,245,.10)`），H1 长刻度、H2 短刻度；可**点按 / 按住拖动**，拖动时显示章节气泡（`§n 节名`），松手平滑跳转并闪显；焦点在轨道上时支持 `↑ / ↓ / Home / End` 键盘跳转。当前位置由轨道上 2px 淡蓝短线指示。
  2. **顶部极淡微字**：滑出开头（`scrollY > 96`）后以 `opacity 0→1`、`translateY(-6px→0)` 淡现，格式 `§3 一条思想的走向 · 约剩 N 分钟`（阅读速度按 480 字/分钟粗估；接近末尾显示「即将读完」）。字体为系统无衬线 10.5px。
  3. **章节之间充足呼吸留白 + 极细收束线**：每个 H1 章首块 `.sf-chunk.sf-chapter-start::before` 生成 `26px × 1px` 发丝线，上留白 76px、下留白 44px（`.is-first` 第一章不显示）。
  4. **跳回 / 恢复进度淡蓝闪显**：`goTo*` / `restore` / 内部锚点命中后，目标块添加 `.sf-anchor-flash`：`sf-anchor-flash` 关键帧 1.2s，`rgba(0,122,255,.20→.10→0)` 背景 + `inset 2px 0 0 var(--sf-accent)` 左侧淡蓝锚线；1.4s 后自动移除类名。平滑跳转时在滚动停稳后再闪，确保用户看见目标。
- **全家桶能力**：
  - `marked 12.0.2` GFM（表格 / 删除线 / 任务清单 / 引用）
  - **KaTeX 0.19.1**：行内 `$…$`、`\(…\)`；块级 `$$…$$`、`\[…\]`；代码区保护；货币 `$5` 误判规避（开 `$` 后不能空白、闭 `$` 前不能空白、遇到第一个未转义 `$` 即判定闭合或放弃）；块级公式横向可滑；`throwOnError:false` 不空白。
  - **Pele 1.13.0**：` ```mermaid ` 代码块 → 内联 SVG；主题走 `--pele-*` CSS 变量（随晨白 / OLED 自动切换）；点按 SVG 调 `window.ShufangBridge.onSvgTap(payload)`（payload 内已把 `var(--pele-*)` 解析为具体颜色值，可被 AndroidSVG 直接消费）；Pele 自带 `.pele-zoom` 按钮已隐藏。
  - **highlight.js 11.13.0**（common 构建）：语言标签 + 一键复制（`onCopyText`，无桥接时走 `navigator.clipboard` / `execCommand` 回退，按钮 1.4s 内显示「已复制」）；浅色 / OLED 双主题 token 色。
  - **DOMPurify 3.5.1**：严格净化；`FORBID_TAGS` 含 `script/style/iframe/object/embed/form/link/meta/base/template/svg/math/foreignObject/audio/video/canvas/dialog` 等，`FORBID_ATTR` 含 `style/srcset/formaction/xlink:href/...`，`ALLOW_DATA_ATTR:false`；净化后才编程式注入受信任的 KaTeX / Pele 产物。
  - **Obsidian Callout**：`> [!note|tip|warning|info|danger|success|question|example|quote] 标题`（含常见别名，未知降级 `note`）；无底色、2px 左色条 + 15px 线性图标 + 系统无衬线小标题。
  - **脚注 `[^1]`**：按首次引用顺序编号；点击 `.sf-fnref` → `onFootnoteTap({href,title,html,text,source:'md'})`；文末自动渲染 `.footnotes` 区块。
  - **外链 `<a>`**：http(s)/mailto/tel → `onExternalLink({href,text})`；`javascript:` / `data:` 永不保留 `href`；文内 `#anchor` 支持按标题 id / slug / 文本匹配并平滑跳转闪显。
  - **分块渐进渲染**：预处理后按 H1/H2 与顶层块（围栏 / 列表 / 表格 / Callout 不切碎）分块，块 > 4200 字符再按空行切分；首屏同步水合约 2.4 屏（≥1 块），其余以骨架占位（`min-height = estPx` 预估高度撑位，不依赖 `content-visibility` 忽略离屏高度，因此初始总高与刻度轨位置接近真实，水合后再校正）+ `IntersectionObserver(rootMargin:'140% 0px')` 懒水合，每帧最多 2 块。**恢复进度锚定**：`restore` 后短暂钉住目标块 1.8s（附近块懒水合导致高度变化时自动校正 `scrollY`，用户一触摸 / 滚轮 / 点击即解除），避免长文恢复后视线漂移。184,512 字符实测首屏 352ms，首屏只水合 `4/362` 块。
- **视觉铁律**：
  - 晨白：`--sf-canvas:#FFFFFF`，冷灰白 `--sf-surface:#F2F2F7`（代码 / 引用 / 图表卡片 / 行内代码底）。
  - OLED：`--sf-canvas:#000000`，表面 `#121214 / #1C1C1E`，正文 `#EDEDED`，强调 `#0A84FF`。
  - **零米黄**：全部背景令牌 `b ≥ r`（冷白 / 冷灰 / 纯黑）；测试对四张必选截图逐像素抽样，暖米黄背景像素占比 `0.0000%`。
  - 正文字体栈以 `LXGW WenKai` 优先（`@font-face` 使用 `local()`，缺失时回退 `Noto Serif CJK / Songti / serif`）；UI 微提示、代码标签、气泡、刻度均为系统无衬线。

---

## 3. JSBridge 协议

渲染核同时兼容两种桥接方式，**优先 `window.ShufangBridge`**；若其未提供对应方法，则自动回退 `window.ShufangNative.postMessage(json)`（随身书房主文档 §6.8 / 附录 B 的信封格式）。

### 3.1 Web → Native：`window.ShufangBridge`（推荐，直接方法）

宿主在页面加载前后注入 `window.ShufangBridge = { ... }`（提供需要的方法即可）。引擎全部使用可选调用，未实现的方法不会报错，而是落到内置的网页兜底 UI。

| 方法 | 触发时机 | payload（JSON） | 主文档信封等价 type |
| --- | --- | --- | --- |
| `onReady(payload)` | `open()` 首屏水合完成 | `{engineVersion:"1.0.0", capabilities:["md","katex","pele","hljs","dompurify","chunkedMd","spatialAnchors","footnote","callout"], tocCount, chunkCount}` | `reader:ready` |
| `onToc(payload)` | `open()` 完成 / 目录生成 | `{items:[{id:"h-3-公式与秩序", label:"公式与秩序", level:1, href:"#h-3-公式与秩序", chapterNumber:2}]}` | `reader:toc` |
| `onSvgTap(payload)` | 点按 Pele 流程图 SVG（**核心钩子**） | `{kind:"svg", svg:"<svg xmlns=…>…</svg>", title:"流程图 1/2", index:0, total:2, anchor:{scrollRatio:0.48, blockId:"chunk-6"}}` | `media:openLightbox` |
| `onImageTap(payload)` | 点按正文图片（可选） | `{kind:"image", src:"…", title:"…", index:0, total:1, anchor:{scrollRatio, blockId}}` | `media:openLightbox` |
| `onFootnoteTap(payload)` | 点按脚注角标 `[^1]` | `{href:"#fn-1", title:"脚注 1", html:"<p>…净化后的 HTML…</p>", text:"纯文本", source:"md"}` | `reader:footnoteTap` |
| `onExternalLink(payload)` | 点按 http(s) / mailto / tel 外链 | `{href:"https://developer.mozilla.org/zh-CN/", text:"MDN Web Docs"}` | `reader:linkExternal` |
| `onLinkInternal(payload)` | 跳转 / 恢复 / 内部锚点命中 | `{href:"#h-0-夜航船", locator:{headingId:"h-0-夜航船", scrollRatio:0.0}}` | `reader:linkInternal` |
| `onCopyText(payload)` | 点按代码块「复制」 | `{text:"…代码原文（≤ 全文，建议原生侧按 64KB 截断）…"}` | `reader:copyText` |
| `onRelocate(payload)` | 滚动节流（≥300ms）/ 跳转 / 水合后 | `{type:"DOM_RANGE", value:"{\"scrollRatio\":0.31,\"headingId\":\"h-3-公式与秩序\",\"block\":4}", percent:0.31, chapterIndex:1, chapterTitle:"公式与秩序", page:0, totalPages:0, remainingMinutes:3}` | `reader:relocate` |

> 同时每次调用都会在 `window` 派发 `CustomEvent('shufangmd:<method>', {detail: payload})`，便于自动化测试或网页宿主监听。

**兜底行为（未注入桥接时）**：
- `onSvgTap` → 内置页内全屏灯箱（`.sf-lightbox.is-open`，`Esc` / 点空白 / `×` 关闭）。
- `onFootnoteTap` → 内置底部脚注预览卡（`.sf-fn-sheet.is-open` + 遮罩）。
- `onExternalLink` → 不跳转，底部 `Toast` 提示「外链交由宿主打开：…」。
- `onCopyText` → 浏览器剪贴板回退，并 Toast 提示。

**`onSvgTap` payload 说明**：
- `svg` 为 Pele 渲染后的**自包含 SVG 字符串**：原来引用 `var(--pele-*)` / `var(--_*)` 的位置已替换为当前主题的具体颜色值（无任何 `var(` 残留），带 `xmlns`，可直接交给 AndroidSVG / Compose 灯箱；仍建议原生侧做 `≤ 512KB` 限额（超限提示「图过大，无法预览」，与主文档 §6.8 一致）。
- `index` 为 0 基、`total` 为文档内流程图总数（用 `.sf-diagram .sf-diagram-canvas > svg` 计数，已排除 Pele 内嵌 svg）；`anchor.scrollRatio` 为点击时阅读进度、`blockId` 为所在块 `chunk-<n>`。

### 3.2 回退：`window.ShufangNative.postMessage(json)`

若宿主只注入了主文档 §6.8 的 `ShufangNative`，引擎按上表右列 type 发送信封：

```json
{ "v": 1, "type": "media:openLightbox", "payload": { "kind": "svg", "svg": "<svg …>…</svg>", "title": "流程图 1/2", "index": 0, "total": 2, "anchor": { "scrollRatio": 0.48, "blockId": "chunk-6" } }, "ts": 1766233000000 }
```

Native 侧若想使用 `window.ShufangBridge?.onSvgTap(...)` 这个显式接口，可在 `onPageFinished` 注入一层很薄的转发脚本（或直接用 Kotlin 代理对象 `@JavascriptInterface` 暴露 `ShufangBridge` 各方法）：

```kotlin
val bridgeShim = """
window.ShufangBridge = {
  onSvgTap:       p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'media:openLightbox',payload:p,ts:Date.now()})),
  onImageTap:     p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'media:openLightbox',payload:p,ts:Date.now()})),
  onExternalLink: p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:linkExternal',payload:p,ts:Date.now()})),
  onFootnoteTap:  p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:footnoteTap',payload:p,ts:Date.now()})),
  onCopyText:     p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:copyText',payload:p,ts:Date.now()})),
  onRelocate:     p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:relocate',payload:p,ts:Date.now()})),
  onToc:          p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:toc',payload:p,ts:Date.now()})),
  onReady:        p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:ready',payload:p,ts:Date.now()})),
  onLinkInternal: p => window.ShufangNative && ShufangNative.postMessage(JSON.stringify({v:1,type:'reader:linkInternal',payload:p,ts:Date.now()}))
};
""".trimIndent()
webView.evaluateJavascript(bridgeShim, null)
```

> 只需二选一：引擎检测到 `ShufangBridge` 上存在对应函数即直接调用，否则回退 `ShufangNative`。不要同时让两边都重复处理同一事件。

### 3.3 Native → Web

#### 直接调用（推荐，语义清晰）

```js
await window.ShufangMd.open(markdownText, options)   // 或 openUrl(url, options)
ShufangMd.applyStyle({ theme: 'oled', fontSize: 19, lineHeight: 1.78, marginX: 24, fontFamily: 'serif', indent: 2 })
ShufangMd.setTheme('morning' | 'oled')
ShufangMd.restore({ headingId: 'h-3-公式与秩序' })    // 或 { scrollRatio: 0.31 }
ShufangMd.goTo({ headingId: 'h-3-公式与秩序' })       // 或 goToAnchor('#夜航船') / goToHeading(index)
ShufangMd.getToc()   // [{id,label,level,href,chapterNumber}]
ShufangMd.getState() // {ready,theme,scrollRatio,percent,headingId,chapterTitle,chapterIndex,remainingMinutes,chunks,hydratedChunks,tocCount,chapterCount}
ShufangMd.destroy()
```

`open(markdown, options)` 的 options：`theme`（`'morning'` / `'oled'`）、`style`（同 `applyStyle`）、`restore` / `locator`（打开后立即定位并闪显）、`onReady` / `onToc` / `onRelocate` 回调。返回 `Promise`。

#### 单一入口 `window.__shufangMd.invoke(method, payloadJsonString)`

便于 Kotlin 只用一个 `evaluateJavascript` 调用：

| method | payload（JSON 字符串） | 说明 |
| --- | --- | --- |
| `open` | `{markdown:"# 标题…", theme:"morning", style:{…}, locator:{headingId:"…"}}` 或 `{url:"https://reader.local/md_engine/test_doc.md"}` | 打开文档；`restore/locator` 同义 |
| `applyStyle` | `{theme:"morning"\|"oled", fontSize:19, lineHeight:1.78, paragraphSpacing:1.0, marginX:24, fontFamily:"serif"\|"sans", indent:2\|false}` | 主题与排版；`daylight/coolGray→morning`，`graphite/oled→oled`；不应用任意自定义底色（防米黄） |
| `setTheme` | `{theme:"oled"}` | 只切主题 |
| `goTo` | `{locator:{type:"DOM_RANGE", value:"{\"scrollRatio\":0.31,\"headingId\":\"h-3-公式与秩序\"}"}}` 或 `{headingId}` / `{scrollRatio}` | 跳转并闪显 |
| `restore` | `{headingId}` / `{scrollRatio:0.31}` / `{value:"{…}"}` | 恢复进度并闪显 |
| `setLayoutMode` / `nextPage` / `prevPage` | `{}` | 空操作（强制纯上下连续滚动） |
| `trim` | `{}` | 空操作（当前实现保留已渲染块） |
| `destroy` | `{}` | 释放 observer / 清空 DOM |

Kotlin 调用示例：

```kotlin
fun openMarkdown(markdown: String, locator: JSONObject? = null) {
    val payload = JSONObject().put("markdown", markdown).put("theme", "morning")
    if (locator != null) payload.put("locator", locator)
    val arg = JSONObject.quote(payload.toString())   // 参数是“字符串”，不是裸对象
    webView.evaluateJavascript(
        "window.__shufangMd && window.__shufangMd.invoke('open', $arg)", null
    )
}
```

> 注意：`invoke` 的第二个参数是 **JSON 字符串**（与主文档 §6.8.2 的 `payloadJson: String` 约定一致）。返回值为可选；如需结果回传可读取 `ShufangMd.getState()`。

#### `applyStyle` 支持字段

- `theme`：`morning`（默认纯白）、`oled`（纯黑）；`daylight` / `coolGray` / `light` 归入 `morning`，`graphite` / `dark` / `black` 归入 `oled`。
- `fontSize` 14–26（px，默认 18）、`lineHeight` 1.4–2.4（默认 1.88）、`paragraphSpacing` 0–2（em，默认 1.02）、`marginX` 12–64（px，默认 24）、`indent`（`false`/`0` 关闭首行缩进，数字为 em 值，默认 `2em`）、`fontFamily`（`'serif'` 默认 LXGW WenKai 栈 / `'sans'` 系统无衬线）。
- 主文档 `StylePayload` 中的 `canvas / ink / accent` 等具体色不直接套用：视觉铁律要求只用两套受控主题令牌（零米黄）。若后续需要「极浅冷灰 #F4F5F7」独立主题，可在 `md-engine.css` 中新增 `html[data-theme="coolGray"]` 令牌块并在 `normalizeTheme` 中映射。

---

## 4. 合入 `shufang-reader/app/src/main/assets/md_engine/` 的步骤

> `/workspace/shufang-reader/` 当前有 M0 任务在跑，本次**未写入**任何文件。以下在 M0 结束后执行。

### 步骤 1：拷贝资源（仅运行必需文件）

```bash
SRC=/workspace/shufang-modules/md-engine
DEST=/workspace/shufang-reader/app/src/main/assets/md_engine
mkdir -p "$DEST"
cp "$SRC/index.html" "$SRC/md-boot.js" "$SRC/md-engine.css" "$SRC/md-engine.js" "$DEST/"
cp -r "$SRC/vendor" "$DEST/vendor"
# 可选：样张（用于开发调试，不发布也可）
# cp "$SRC/test_doc.md" "$DEST/test_doc.md"
```

合入后目录：

```text
app/src/main/assets/md_engine/
├── index.html
├── md-boot.js
├── md-engine.css
├── md-engine.js
└── vendor/
    ├── marked.min.js
    ├── purify.min.js
    ├── highlight.common.min.js
    ├── pele.global.js
    ├── LICENSES.txt
    └── katex/
        ├── katex.min.js
        ├── katex.min.css
        └── fonts/  (20 × KaTeX_*.woff2)
```

体积：`vendor/` 约 1.5MB（其中 KaTeX 字体约 0.5MB）。

### 步骤 2：`WebViewAssetLoader` 路径注册

在现有阅读引擎的 `WebViewAssetLoader` 上追加路径（与主文档 §6.2 同一虚拟源 `https://reader.local/`）：

```kotlin
WebViewAssetLoader.Builder()
    .setDomain("reader.local")
    // …既有 /engine/、/book/ 等路径…
    .addPath("/md_engine/", AssetsPathHandler(context))   // https://reader.local/md_engine/index.html → assets/md_engine/index.html
    .build()
```

- 保持全局安全设置：`allowFileAccess=false`、`allowContentAccess=false`、`mixedContentMode=NEVER_ALLOW`、`setSupportMultipleWindows(false)`、`javaScriptCanOpenWindowsAutomatically=false`；非 `reader.local` 请求在 `shouldInterceptRequest` 返回 403（页面本身不会发起任何外网请求）。
- 若想加 CSP：因 `md-boot.js` 已外置，可用严格策略
  `default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'`
  （`style-src 'unsafe-inline'` 是 KaTeX 与 Pele SVG 的行内样式所需；`connect-src 'self'` 仅在用 `play?url=` / `test_doc.md` 时需要，原生直接 `open(markdown)` 时可不给）。

### 步骤 3：注册 JSBridge

- 复用主文档 §6.8 的 `ReaderJsBridge`（只暴露 `@JavascriptInterface fun postMessage(raw: String)`，在 `reader.local` 引擎 WebView 上注册为 `ShufangNative`），或注入 §3.2 的 `ShufangBridge` 转发 shim。
- 新增事件分派（若复用 `ShufangNative`）：
  - `media:openLightbox`（`kind:'svg'`）→ 校验 `svg.length ≤ 512*1024` → 现有 `LightboxOverlay`（AndroidSVG 渲染；失败时用引擎侧快照兜底）；`anchor.scrollRatio` 用于关闭后不滚走。
  - `reader:footnoteTap` → 复用 `FootnoteCard`（与 EPUB noteref 同一张底部卡；`html` 可经 `Html.fromHtml` / 受控富文本渲染，`text` 字段为纯文本兜底）。
  - `reader:linkExternal` → 现有 `browser.open(href)`（官方 `MochiBrowserSheet`；不销毁阅读 WebView）。
  - `reader:copyText` → `ClipboardManager` + `MochiToast`「已复制」（引擎在无桥接时也会走 Web 剪贴板回退，原生侧仍建议由原生统一弹 toast 与写剪贴板）。
  - `reader:relocate` → 更新进度条 / 阅读计时；**返回手势开始前强制 flush**（沿用 §6.10）。
  - `reader:toc` → 目录 Sheet 数据源（`chapterNumber` 可显示为 `§n` 前缀）。
  - `reader:ready` → 置 ready，随后 Native 调 `open`（若尚未下发）。
- WebView 加载顺序：
  1. `webView.loadUrl("https://reader.local/md_engine/index.html")`（或预热的阅读引擎页直接导航到该地址）。
  2. `onPageFinished` 注入桥接 shim（若用）→ 调 `window.__shufangMd.invoke('open', jsonString)`，payload 带 `markdown`（≤ 4MB 可直接传；更大文件建议先写临时缓存再走 `url`）与 `theme`/`style`/`locator`。
  3. 后续主题 / 字号变化 → `invoke('applyStyle', jsonString)`（节流 16–32ms，同主文档）。
  4. 翻页 / 目录 / 书签跳转 → `invoke('goTo', jsonString)` 或 `invoke('restore', jsonString)`；目标块自动 1.2s 淡蓝闪显。
- 宿主页面可直接使用交付的 `index.html`（含演示按钮）或自行提供更薄的壳 HTML——只需保留 `#sf-flow`、`md-engine.css` 与 6 个 `defer` 脚本标签（`md-boot.js` 可省）。原生 chrome 只需覆盖 `#sf-flow` 之外的区域即可，顶部微字 / 右侧刻度轨由引擎自带，不需要宿主再画。

### 步骤 4：字体（可选）

- 本包**不附带** LXGW WenKai 字体文件（全量数 MB，不利于 APK 体积）；`md-engine.css` 的 `@font-face` 使用 `local("LXGW WenKai")`，缺失时回退到 `Noto Serif CJK / Songti / SimSun / serif`（测试环境即回退到 Noto Serif CJK，排版正常）。
- 若要落实「霞鹜文楷」：将子集 woff2 放至 `app/src/main/assets/md_engine/vendor/fonts/LXGWWenKai-Regular.woff2`，并在 `md-engine.css` 的 `@font-face src` 追加 `url("vendor/fonts/LXGWWenKai-Regular.woff2") format("woff2")`；OFL 许可已在 `assets/licenses/lxgw-wenkai-ofl-1.1.txt`。字体变化后引擎已在 `document.fonts.ready` 重新计算刻度轨与当前位置。

### 步骤 5：许可与版本登记

更新 `NOTICE-SHUFANG.md` 与 `assets/licenses/`（可在 M0 既有目录补条目或复制 `md-engine/vendor/LICENSES.txt`）：

| 库 | 本包版本 | 许可 |
| --- | --- | --- |
| marked | 12.0.2 | MIT |
| KaTeX | **0.19.1**（含 woff2 字体 20 个；主文档写 0.16.x，以实测可用的 0.19.1 为准） | MIT |
| Pele (obsidianmd/pele) | 1.13.0 | MIT |
| highlight.js (common build) | 11.13.0 | BSD-3-Clause |
| DOMPurify | 3.5.1 | Apache-2.0 OR MPL-2.0 |

### 步骤 6：回归验收

1. 运行本目录 `python3 tests/test_offline.py`，应 51/51 通过（约 20s），截图与日志更新在 `shots/`。
2. 真机 / 模拟器（Android System WebView ≥ 105，主文档 `MinWebViewMajor`）打开样张 `/md_engine/index.html`：
   - 首屏纯净白、无横向滚动条、底部无闪烁；
   - 右侧 2px 刻度轨可拖动，拖动有章节气泡，松手跳转并闪蓝线；
   - 滚动后顶部出现 `§n 节名 · 约剩 N 分钟`；
   - 点流程图 → 原生 Compose 全屏无损灯箱（无桥接时页内灯箱兜底）；
   - 点脚注 → 原生底部 `FootnoteCard`（无桥接时底部预览卡兜底）；
   - 点外链 → 官方 `MochiBrowserSheet`，关闭后回到原句；
   - 切 OLED → 页面 `#000000`，重新进入无暖色闪烁。

---

## 5. 本次实测结果（Playwright 断网，390×844 @2x）

环境：Chromium headless（Playwright，`/workspace/.cache/ms-playwright/chromium-1140`），`context offline=True`，`route.fulfill` 以 `https://reader.local/md-engine/` 虚拟源从本地磁盘供给全部资源（模拟 `WebViewAssetLoader`）。

- **51 / 51 项断言通过**，总耗时约 20.4s。
- **网络**：主页面 14 个请求全部在 `https://reader.local/md-engine/` 下；外网请求 0；失败请求 0；`console error` 0；`pageerror` 0；`console.warn` 0。
- **溢出**：首屏 / 全文滚到底 / 大文档均 `documentElement.scrollWidth = 390 = innerWidth`（零横向溢出）。
- **渲染**：5 个 H1 章节 + 12 个标题（大纲 12 条，刻度 12 枚）；KaTeX 5 处（3 行内 + 2 块级）零 `katex-error`；Pele 流程图 2 张渲染成功；代码块 2 个均高亮 + 标签 + 复制按钮；Obsidian Callout 5 种（note / tip / warning / danger / quote）；脚注 3 引用 / 3 条；表格 1；任务清单 4。
- **空间锚点**：顶部微字滚动后 `opacity:1` 且文本 `§3 一条思想的走向·约剩 2 分钟`（视觉渲染为 `§3 一条思想的走向 · 约剩 2 分钟`）；刻度轨轨道宽 2px、刻度 12 枚；章节首块 `::before` 1px × 26px；`restore` 后目标块 `animation-name: sf-anchor-flash; animation-duration: 1.2s` 且 1.4s 内自动移除。
- **桥接钩子**：`onSvgTap` payload `title:"流程图 1/2"`, `index:0`, `total:2`, `svgLen:5296`（无 `var(` 残留）；`onExternalLink`、`onFootnoteTap`、`onCopyText`、`onRelocate` 均被正确调用；无桥接时页内灯箱 / 脚注预览卡 / Toast 兜底工作。
- **主题**：晨白 `body` 背景 `rgb(255,255,255)`，令牌 `#FFFFFF / #F2F2F7`；OLED `rgb(0,0,0)`，令牌全为冷色 / 中性灰；四张必选截图像素抽样米黄背景占比 `0.0000%`，OLED 实拍像素 `(0,0,0)`。
- **18 万字大文档**：模拟生成 **184,512 字符**（91 章、362 块），首屏同步水合耗时 **352.2ms**，仅水合 `4/362` 块，初始总高 421,176px（预估高度撑位）；滚至 50% 时懒水合推进到 8 块；零溢出、零错误。`restore({scrollRatio:0.31})` 在懒水合下也能正确对齐到 `§2 公式与秩序` 并保持目标块不漂移。

### 截图清单（`shots/`）

| 文件 | 内容 |
| --- | --- |
| `01_晨白首屏_390x844.png` | 390×844 晨白首屏（§1 夜航船、正文、引用卡、右侧刻度轨） |
| `02_滚动中顶部微字与右侧刻度轨_390x844.png` | 390×844 滚动到 §3：顶部微字 `§3 一条思想的走向 · 约剩 2 分钟` + 右侧 2px 刻度轨 |
| `03_Pele流程图_390x844.png` | 390×844 Pele Mermaid 流程图（冷灰卡片、无缩放按钮、点按全屏） |
| `04_OLED纯黑夜间_390x844.png` | 390×844 OLED 纯黑夜间（代码块高亮 + 顶部微字 + 刻度轨） |
| `05_跳转恢复淡蓝闪显_390x844.png`（附加） | `restore({scrollRatio:0.31})` 命中段落的 1.2s 淡蓝锚线闪显 |
| `06_脚注预览卡兜底_390x844.png`（附加） | 无桥接时点击 `[^1]` 的底部脚注预览卡 |
| `07_OLED首屏_390x844.png`（附加） | OLED 纯黑首屏 |
| `08_页内灯箱兜底_390x844.png`（附加） | 无桥接时点按流程图的页内全屏灯箱兜底 |
| `验收实测日志.txt` | 全部 51 项断言的文本记录 |

---

## 6. 已知边界与备注

1. **行内公式须在同一行闭合**：`\(...\)` 与 `$...$` 按行处理（块级 `$$...$$` / `\[...\]` 可跨行）；货币写法 `$5` 已做防误判（开 `$` 后不能空白、闭 `$` 前不能空白）。
2. **Callout 不支持嵌套**：Callout 内的 `>` 引用按普通引用渲染；未知类型降级为 `note`。
3. **脚注编号按首次引用顺序**，不按定义出现顺序；定义必须位于文末或正文内独立的 `[^id]: …` 行（支持缩进续行）。
4. **文档内锚点**：支持 `#heading-id`、`#中文标题`（slug 化后的标题文本）与标题全文匹配；找不到时 Toast「本书没有这个跳转」。
5. **图片**：相对路径 / `data:` 图片懒加载；`http(s)` 外链图片一律替换为占位卡「外链图片已离线拦截」，绝不联网。
6. **代码块**：超长代码不自动折叠（样张为短块）；如 M1 需要可基于 `.sf-code` 加「展开全部」按钮。
7. **大文档输入**：`open(markdown)` 对超长字符串（> 4MB）未做专门限制；主文档约定 > 4MB 走只读/分块模式，建议原生侧按主文档 §6.5.2 的约定先校验。
8. **测试脚本依赖**：`tests/test_offline.py` 使用本机 Playwright + Chromium（`/workspace/.cache/ms-playwright/chromium-1140`）与 `/workspace/build/chrome/libs/...` 共享库；脚本已自动设置 `LD_LIBRARY_PATH` 与 `CHROME_PATH` 查找；换机器时设 `CHROME_PATH` 即可。
9. **`test_doc.js` 同步**：修改 `test_doc.md` 后需重新生成（否则 `file://` 双击仍显示旧版）：
   ```bash
   cd /workspace/shufang-modules/md-engine && python3 -c "
   import json, pathlib
   md = pathlib.Path('test_doc.md').read_text(encoding='utf-8')
   pathlib.Path('test_doc.js').write_text('window.__SF_TEST_DOC = ' + json.dumps(md, ensure_ascii=False) + ';', encoding='utf-8')
   "
   ```
10. **尚未完成 / 未验证**：本包尚未合入 `shufang-reader`、未在真机 Android WebView 上跑过（等待 M0 结束后由 M1 按 §4 接入并在 Compose 灯箱/脚注卡/`MochiBrowserSheet` 实际联调）。
