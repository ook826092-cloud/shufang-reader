# 随身书房 · foliate-js 第三引擎备用接入包（foliate-fallback）集成说明

> 本地目录：`/workspace/shufang-modules/foliate-fallback/`
> 版本：`1.0.0`（2026-12-20）· 状态：**备选渲染核，暂不合并进 `main`，不接线 `ReaderScreen.kt`**
> 上游：`johnfactotum/foliate-js` @ `78914aef4466eb960965702401634c2cb348e9b1`（MIT）
> 隔离纪律：独立目录开发；主仓只以独立分支 `feat/foliate-js-fallback` + Draft PR 形式**仅新增**资源目录、契约文件与 `INTEGRATION.md`，不改 `main` 与任何现有阅读器文件。

---

## 1. 交付内容与体积

### 1.1 本地模块目录

| 路径 | 说明 | 字节数 |
| --- | --- | ---: |
| `index.html` | 独立 WebView 页面（CSP 严格离线；无内联脚本） | 1,829 |
| `foliate-fallback.css` | 外层壳样式 + 无桥接兜底脚注卡 / Toast；冷白 / OLED 令牌 | 3,863 |
| `foliate-boot.js` | 预启动队列桩：解决宿主 `onPageFinished` 早于 ES Module 的调用竞态 | 1,800 |
| `foliate-bridge.js` | 薄桥接（ES Module）：`openBook / goTo / prev / next / setTheme / 事件 / 预处理钩子` | 51,803 |
| `FoliateReaderContract.kt` | Kotlin 接口契约草案（纯 Kotlin，零上游依赖，不接线） | 12,815 |
| `INTEGRATION.md` | 本文件 | — |
| `vendor/foliate-js/` | 11 个核心 JS + `vendor/zip.js` + `vendor/fflate.js` + `LICENSE` + `UPSTREAM.md` | 256,244 |
| `vendor/LICENSES.txt` | MIT / BSD-3-Clause / MIT 全文许可汇总 | 5,074 |
| `tests/` | 离线实测脚本、合成样张生成器、4 个合成样张、`report.json`（**不随 APK 发布**） | 81,618 |
| `shots/` | 7 张 390×844@2x 实测截图 + `验收实测日志.txt`（**不随 APK 发布**） | 1,019,771 |

### 1.2 未来合入 APK 的实际运行体积

`app/src/main/assets/foliate_fallback/` 只需带：`index.html` + `foliate-fallback.css` + `foliate-boot.js` + `foliate-bridge.js` + `vendor/foliate-js/**` + `vendor/LICENSES.txt`

- **合计 320,613 字节 ≈ 313.1 KiB**（其中 foliate-js 核心 JS 211,830 B + zip.js/fflate 40,369 B，其余为薄桥接与许可；远小于 KaTeX+多引擎的全量方案）。
- 上游未摘取 `pdf.js / vendor/pdfjs`（约 8 MB 含 cmaps、standard_fonts、source map）、`reader.html / reader.js / ui/`、`tests/`、`search.js / tts.js / dict.js / opds.js / quote-image.js / footnotes.js`。

### 1.3 关键校验值（sha256）

```text
563464ad87142036ae0c57335b890cae56cbddd0de108e827c9c1d3a6b316637  index.html
9254dc395c00d6d4a2cec45bbf550e0688fcd364c34a8180aa1716be8cd632cf  foliate-fallback.css
216baa5781b2f1f3c48abc837e88d2928d283b897badda36b1ba20af74fa8d64  foliate-boot.js
616dbb00c6f0ed2ea7bea85063bcea65277965ad5bfe410220aa4c98ef08f8f8  foliate-bridge.js
628c912761478644b518ccd46bf52a87198b3d56dd4b96fbc07931b31cd98ab5  FoliateReaderContract.kt
18972f98bcee9ed80df0a5bdaaf3fdb1d4d256d91ab58374f4efca7dac4583f1  vendor/foliate-js/paginator.js（含 1 处本地空 body 保护补丁，见 §2.3）
```

---

## 2. 协议合规与上游基线

### 2.1 许可（全部为宽松许可，随资源原样保留）

| 组件 | 版本 / commit | 许可 | 保留文件 |
| --- | --- | --- | --- |
| foliate-js | `78914ae`（2026-05-01） | MIT | `vendor/foliate-js/LICENSE` |
| @zip.js/zip.js | 2.8.22 | BSD-3-Clause | `vendor/LICENSES.txt` |
| fflate | 0.8.2 | MIT | `vendor/LICENSES.txt` |

- 样张（`tests/fixtures/sample.*`）全部由 `tests/make_fixtures.py` 现场合成，无任何第三方版权内容；**不随 APK 发布**。
- 合入主仓时：`app/src/main/assets/foliate_fallback/vendor/` 保留 `LICENSES.txt` 与 `foliate-js/LICENSE`，并在根 `NOTICE` / `SHUFANG_MODIFICATIONS.md` 追加一条「foliate-js（MIT）、zip.js（BSD-3-Clause）、fflate（MIT）」。

### 2.2 与主仓 Apache-2.0 代码的关系

- 随身书房主仓为 Apache-2.0；`foliate-js` 为 MIT，两者同为宽松许可、可共存分发；本备用包作为第三引擎独立目录放入 `assets/foliate_fallback/`，不改动上游许可声明。
- 若以后把主仓 `EpubDocumentTransformer.kt`（Apache-2.0）里的容错规则抽出来移植进本包的 JS 钩子：**按 Apache-2.0 兼容方式复用**——在新增文件头部注明「规则改编自随身书房 `EpubDocumentTransformer.kt`（Apache-2.0）」并保留仓库 `NOTICE`/署名；不要把 6,482 行整文件复制进 MIT 的 `vendor/`（`vendor/` 保持上游原样 + 最小本地补丁说明）。详见 §5.1。

### 2.3 上游快照与唯一本地补丁

- 摘取文件清单、排除清单、版本说明：`vendor/foliate-js/UPSTREAM.md`。
- **`paginator.js` 唯一补丁**（标记 `// [shufang patch]`）：新增 `getBody(doc)`（`doc.body ?? doc.getElementsByTagName('body')[0] ?? null`），并在 `Paginator.render / View.scrolled / View.columnize / View.setImageSize / View.expand / View.load / View.destroy / getDirection / getBackground / getVisibleRange / setStylesImportant` 对空 `doc` / 空 `body` 提前安全返回。原因：上游在 XHTML/FB2 的 iframe 尚未解析完时 `ResizeObserver → render` 会对 `null` 的 `doc.body` 解构 `.style` 抛 `TypeError`（Chromium 实测必现）。不改变正常渲染路径。

### 2.4 页面 CSP 与离线约束

`index.html` 内置：

```text
default-src 'self';
script-src 'self';
style-src 'self' 'unsafe-inline' blob:;
img-src 'self' blob: data:;
font-src 'self' blob: data:;
media-src 'self' blob: data:;
connect-src 'self' blob: data:;
frame-src 'self' blob: data:;
worker-src 'self' blob:;
object-src 'none'; base-uri 'none'; form-action 'none'
```

- 书本内容在 `blob:` iframe 中渲染，会继承创建页 CSP：`script-src 'self'` 阻止书内 `<script>` 执行；`style-src blob:` 是为 foliate 把出版方 CSS 替换成 `blob:` URL 后仍能加载（实测若不放 `blob:` 会被 CSP 拦截并报错）。
- 桥接不请求任何外网；外链只回传事件，不调用 `window.open`。文件读取依赖同源虚拟源 `https://reader.local/foliate_fallback/`（或任意 HTTPS 虚拟源；`WebViewAssetLoader` 标准用法）。
- Kotlin `FoliateReaderContract.kt` 不绑定任何上游类、不依赖 Compose / WebView / org.json。

---

## 3. 能力边界

### 3.1 支持（已用本地合成样张实测，见 §6）

| 能力 | 说明 |
| --- | --- |
| EPUB | 可回流 + `pre-paginated` 固定版式；EPUB2/3、NCX/Nav 目录；CFI 往返 |
| MOBI | `BOOKMOBI` 魔数识别；MOBI6 未压缩 / PalmDOC 压缩；多节拆分为 `<mbp:pagebreak>` |
| AZW3 / KF8 | 交由上游 `mobi.js`（`version >= 8` 走 KF8 分支；`.azw3/.kf8` 后缀识别）；**无本地 KF8 样张，未实测** |
| CBZ | 图片漫画归档，按文件名自然排序，固定版式渲染器；2 页样张已实测 |
| FB2 | FictionBook 2（含 `fb2.zip` / `.fbz`）；`type="note"` 转 noteref；4 节样张已实测（含 notes body 脚注） |
| 导航 | `goTo(cfi | fraction | href | section index)`、`prev()`、`next()`；分页 / 连续滚动（`flow`） |
| 事件 | `ready`（书名/作者/语言/TOC）、`relocate`（CFI/进度/章节/页码）、`footnote`、`externalLink`、`error` |
| 主题 | 默认冷白 `#FFFFFF`、OLED `#000000`；自定义冷色；**米黄/暖色背景一律拒绝并回退受控主题**；字号 12–30、行高 1.2–2.6、`serif/sans/kai` 或受控字体栈；`paginated/scrolled` |
| 脚注 | 语义化 `epub:type=noteref/doc-noteref`、标记样式 `[1] / （1） / ① / *`、class/id/href/title 提示、`wz_ ↔ wzyy_` 配对、backlink 排除；Duokan `img.duokan-footnote[alt]`、WeRead `span.reader_footer_note[data-wr-footernote]`；段首行内锚点取所在段落；html/text 双轨并清洗 `javascript:`/`on*` 等 |
| 预处理钩子 | `registerTransformHook(name, fn, {kinds, reflowOnly})`；默认内置 `reflow-hygiene`（回流章节清 `position: fixed`、≥480px 内联宽压成 `min(100%, Npx)`），`hygiene:false` 可关 |
| 兜底 UI | 无宿主桥接时：脚注底部预览卡、外链 Toast；有桥接时完全静默交给原生 |

### 3.2 未包含 / 未验证 / 已知限制

1. **无 DRM**：不支持 Adobe ADEPT、Kindle DRM（KFX 等）、Readium LCP；加密书会以结构化 `reader:error` 失败。
2. **PDF 不纳入**：上游 `pdf.js` 与 `vendor/pdfjs`（约 8 MB）未打包；`pdf.js` 也不在备用包能力范围。
3. **未暴露的高级功能**：搜索（`view.search` 依赖未打包的 `search.js`）、TTS（`tts.js`）、词典、OPDS、引文图片。**不要直接调用**这些 view 方法，需要时再按需补入对应文件。
4. **AZW3/KF8 未经本地实测**：仅用合成 MOBI6 样张验证了 `BOOKMOBI` 识别、元数据、两节分页与翻页；KF8 的 FDST/SKEL/FRAG 与 HUFF/CDIC 解压依赖上游实现，尚无小样本回归。
5. **精确高亮 / 批注 / 书签定位**：当前只回传 CFI 与总进度，不含选中文本范围、可序列化高亮层（`overlayer.js` 已随包，但桥接未暴露 `addAnnotation`）。以后接入高亮需要新增协议。
6. **字体内嵌混淆（IDPF）**：上游用 Web Crypto SHA-1，要求安全上下文；`https://reader.local`（`WebViewAssetLoader`）满足。纯 `file://` 双击不可用（ES Module + CORS），必须走虚拟 HTTPS 源或本地 HTTP。
7. **书内脚本**：按上游建议用 CSP 彻底禁止（见 §2.4），不支持脚本化 EPUB。上游 iframe 的 `sandbox="allow-same-origin allow-scripts"` 会打一条 Chromium 已知 warning（WebKit 事件所需），不是 error，也不代表放开了书内脚本（CSP 已拦住）。
8. **畸形书深度容错尚未移植**：如注释正文缺 id / 多引用共体的自动配对改写、资源路径大小写/编码兜底、标点全半角文本转换等，见 §5.1 的归属表与钩子落点。
9. **固定版式的 `flow`**：CBZ / pre-paginated EPUB 由 `foliate-fxl` 接管，`flow` 设置被忽略（仍回传主题底色；字号/行高不覆盖设计盒）。
10. **脚注自动配对与隐藏**：只对语义化 `aside[epub:type~=footnote/endnote/note/rearnote]` 在正文流里 `display:none`；出版方未写语义的尾注段落不会自动隐藏（避免误伤正文），点击时才按提示识别。

---

## 4. 宿主通信协议

薄桥接同时兼容两种注入，优先级：`window.ShufangBridge.<method>(payload)` → 若未提供则 `window.ShufangNative.postMessage(jsonEnvelope)`；另外派发 `window` 事件 `shufangfoliate:<ready|relocate|footnote|externalLink|error>` 与 `FoliateReader.on(event, fn)` 订阅。**不要两种注入同时处理同一事件**（桥接内部已保证只投递一路）。

### 4.1 Web → Native 事件

| ShufangBridge 方法 | 信封 `type` | 触发时机 | payload 字段 |
| --- | --- | --- | --- |
| `onReady(payload)` | `reader:ready` | `openBook` 完成且首屏定位发起后 | `event:"ready"`, `engine:"foliate-js"`, `engineVersion`, `foliateCommit`, `foliateVersion`, `format`, `title`, `author`, `language`, `fixedLayout`, `sectionCount`, `tocCount`, `toc[{id,label,href,level,children}]`, `source`, `capabilities[]` |
| `onRelocate(payload)` | `reader:relocate` | 首次布局、翻页、跳转、连续滚动防抖 | `event:"relocate"`, `cfi`, `fraction`(0..1), `percent`(0..1，同 md-engine), `percent100`(0..100), `sectionIndex`, `sectionTotal`, `chapterIndex`, `chapterId`, `chapterTitle`, `chapterHref`, `page`, `totalPages`, `remainingMinutes`, `atStart`, `atEnd` |
| `onFootnoteTap(payload)`（别名 `onFootnote`） | `reader:footnoteTap` | 点按脚注引用 / Duokan·WeRead 私有标记 | `event:"footnote"`, `href`, `label`, `title`, `html`(已清洗，≤32KB), `text`(≤8KB), `type`(`footnote/endnote/note/...`), `hidden`, `source`(`foliate/duokan-alt/weread-attr`), `sectionIndex`, `cfi` |
| `onExternalLink(payload)` | `reader:linkExternal` | 点按 `http(s)/mailto/tel` 外链（已 `preventDefault`，不调用 `window.open`） | `event:"externalLink"`, `href`, `text`, `title`, `source:"foliate"` |
| `onError(payload)` | `reader:error` | 打开 / 跳转 / 脚注提取的结构化失败 | `event:"error"`, `stage`, `code`（`HTTP_ERROR/UNSUPPORTED_FORMAT/READER_ERROR/INVALID_URL/NOT_OPEN/INVALID_TARGET/CANCELLED` 等）, `message`, `url` |

ShufangNative 信封格式（与 md-engine 一致）：

```json
{ "v": 1, "type": "reader:relocate", "payload": { "event": "relocate", "cfi": "epubcfi(/6/2!/4,/2[c1],/24[fn1]/2/5:1)", "fraction": 0.349829, "percent100": 35.0, "chapterTitle": "第一章 夜航" }, "ts": 1766233000000 }
```

### 4.2 Native → Web

```js
await FoliateReader.openBook(url, options)     // 返回 {ok:true, ...readyPayload} 或 {ok:false, error}
await FoliateReader.goTo(cfiOrFraction)        // "epubcfi(…)" | 0..1 数字 | "0.35" | href | {cfi|fraction|href|index}
await FoliateReader.prev() / next()            // {ok:true} 或 {ok:false, error}
FoliateReader.setTheme('light' | 'oled' | { bg, fg, link, fontSize, lineHeight, fontFamily, flow })
FoliateReader.getState() / getToc() / closeBook()
FoliateReader.registerTransformHook(name, fn, { kinds, reflowOnly })   // 返回注销函数
FoliateReader.on('ready'|'relocate'|'footnote'|'externalLink'|'error', fn)   // 返回注销函数
window.__shufangFoliate.invoke(method, payloadJsonString)   // 单一入口，payload 为 JSON 字符串
```

`openBook(url, options)` 的 options：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `theme` | `'light'\|'oled'\|对象` | 对象同 `setTheme` 字段；默认 `light`（`#FFFFFF`） |
| `flow` / `fontSize` / `lineHeight` / `fontFamily` | 同 `setTheme` | 可平铺在 options 顶层 |
| `format` | `'epub'\|'mobi'\|'azw3'\|'cbz'\|'fb2'` | 格式提示（无扩展名 URL 时帮助识别） |
| `name` | `string` | 覆盖用于格式识别的文件名 |
| `initialLocation` / `restore` / `locator` | `cfi` 字符串 / `0..1` 数字 / `{cfi\|fraction\|href}` | 打开后立即定位（书签/恢复进度）；`init` 期间先缓存的 relocate 会在 `ready` 之后补发 |
| `detectFootnotes` | `boolean`，默认 `true` | 关闭后内部链接全部按普通跳转 |
| `hygiene` | `boolean`，默认 `true` | 关闭后不跑内置 `reflow-hygiene` 预处理 |
| `mimeType` | `string` | 可选 Blob 类型提示 |

`invoke(method, payload)` 等价方法：`openBook`（payload `{url, ...options}`）、`goTo`（`{cfi|fraction|href|index|value}`）、`prev`、`next`、`setTheme`、`getState`、`getToc`、`closeBook`/`destroy`、`whenReady`。永远 resolve 为 JSON 友好对象，不向页面抛未捕获异常；非法 JSON 返回 `{ok:false,error:{code:"INVALID_JSON"}}`，未知方法返回 `UNKNOWN_METHOD`。

预启动队列：`index.html` 先加载经典脚本 `foliate-boot.js` 建立 `window.__shufangFoliate.invoke/on/whenReady` 队列桩；`foliate-bridge.js`（ES Module）加载完后替换为真 API 并回放队列。因此宿主在 `onPageFinished` 里立即调用 `invoke` 也不会丢。

自动预览（网页人工验收用）：`index.html?book=<url>&theme=oled&flow=scrolled&restore=0.3`（无桥接时脚注走页内底部卡、外链弹 Toast）。

### 4.3 主题与排版规范

| 令牌 | 冷白（默认） | OLED | 规则 |
| --- | --- | --- | --- |
| `bg` | `#FFFFFF` | `#000000` | 米黄 / 羊皮纸 / 暖棕背景（`r-b>6 && r>=g-2 && g>=b`）一律拒绝：保留当前受控主题并置 `warmColorRejected:true` |
| `fg` | `#0B0B0D` | `#EDEDED` | 暖色前景同样拒绝；未提供时随 `bg` 亮度（`luminance<0.22` 视为暗底）自动配 OLED / 冷白 |
| `link` | `#0066CC` | `#409CFF` | 任意合法 `#rgb/#rrggbb/#rrggbbaa/rgb()` 冷色可用 |
| `fontSize` | 18px（12–30） | 同左 | 注入 `html{font-size:Xpx!important}` + `body{font-size:1rem!important}` |
| `lineHeight` | 1.75（1.2–2.6） | 同左 | 注入 `body,p,li,dd,dt,blockquote,td,th` |
| `fontFamily` | `serif` | 同左 | `serif`→思源宋体/宋体栈；`sans`→系统无衬线+思源黑体；`kai`→霞鹜文楷/楷体栈；其他按受控字体栈清洗（拒绝 `;{}<>\\`、`url(`、`@import`） |
| `flow` | `paginated` | 同左 | `scrolled`/`scroll`/`continuous` → 连续滚动；`paginated/page/paged` → 分页；切换时重设 `renderer[flow]` 触发重排 |

注入正文 iframe 的 CSS（非固定版式）：背景/前景/链接、字号、行高、字体、`img,svg,video{max-width:100%!important}`、语义化 `aside[epub|type~=footnote/endnote/rearnote/note]{display:none!important}`、中文标点挤压 `font-feature-settings:"halt" 1!important`、`::selection`。固定版式只注入 `html,body{background-color:…!important}`，不覆盖设计盒排版。外层壳同步 `html[data-theme=light|oled]`、`meta[theme-color]` 与 `color-scheme`。

### 4.4 预处理钩子（奇葩书扩展点）

```js
const off = FoliateReader.registerTransformHook('my-hook', (input, ctx) => {
  // ctx = { kind:'html'|'css', name, type, fixedLayout, format }
  if (ctx.kind === 'html') { /* input 是 DOMParser 出来的 Document，可就地修改 DOM */ }
  else { return transformedCssString; /* CSS 钩子返回新字符串 */ }
}, { kinds: ['html'], reflowOnly: false })
```

- 通过 foliate-js `book.transformTarget.addEventListener('data', …)` 接入：每个 XHTML/CSS 资源首次加载时触发；仅当存在生效钩子时才 `DOMParser → 钩子 → XMLSerializer`（无钩子则零开销走原路径）。
- 解析失败（XHTML `parsererror`）或任一钩子抛异常：`console.warn` 并回退原始资源，绝不阻断整书打开。
- 内置钩子：`reflow-hygiene`（`kinds:['html']`, `reflowOnly:true`，`hygiene:false` 可关）；自定义钩子可用同名覆盖或 `off()` 注销。
- `getState().hooks` 列出当前注册的钩子名。

---

## 5. 后续启用建议

### 5.1 如何吸收现有 `EpubDocumentTransformer.kt`（Apache-2.0，与 MIT 兼容）的奇葩书容错经验

> 参考文件：`shufang-reader/app/src/main/java/app/shufang/reader/util/epub/EpubDocumentTransformer.kt`（约 6,482 行，Apache-2.0，只读对照，**未修改**；本地旧分支里同文件曾位于 `com/huangder/lumibooks/util/epub/`，以最新 `main` 的 `app.shufang.reader` 包路径为准）。
> 总原则：**薄桥接不复制这 6,482 行**。只把「可独立成规则」的部分抽成 `registerTransformHook` 钩子或少数原生 CSS/补丁；`foliate-js` 已经处理好的（畸形 XHTML 退 HTML、图片等比缩放、固定版式独立渲染器、CFI/进度）不要重复造轮子。若移植 JS 规则，新增文件头注明「规则改编自随身书房 `EpubDocumentTransformer.kt`（Apache-2.0）」，并保留仓库 `NOTICE`（Apache-2.0 与 MIT 兼容，但归属要留痕）。

先看归属总表（现有 Lumi 逻辑 → foliate 原生 / 本包薄实现 / 未来钩子）：

| 规则类别 | 现有 `EpubDocumentTransformer.kt` 实战病历 | `foliate-js` 原生已处理 | 本包当前薄实现 | 将来抽成钩子 / 补丁的落点 |
| --- | --- | --- | --- | --- |
| ① 固定定位 / 写死像素宽清洗 | `fitReflowableHorizontalOverflow()` + `overflowFitProperties`（width/max-width/margin/white-space 逐元素溢出测量）；`markMediaOnlyPage` / `markInlineMedia` / `markReflowableMediaWrappers` / `markFullBleedMedia`；固定版式 body `position:fixed` 设计盒缩放（约 2808–2824 行）；`READER_CSS` 的图片块级化、`p+p{text-indent}` 推开图片修正、脚注标记小图还原 | `paginator.setImageSize()` 已把 `img/svg/video` 的 `max-height/max-width` 限进栏盒并 `object-fit:contain`；`fixed-layout.js` 已按出版方 viewport 缩放设计盒；`epub.js loadReplaced` 对非法 XHTML 自动退回 `text/html` 解析 | 内置 `reflow-hygiene`：回流章节剥离内联 `position:fixed`，把内联 `width/min-width ≥480px` 压成 `min(100%, Npx)`（实测 880px/900px 怪盒已修正） | 若真机遇到复杂怪书，再按需新增 `reflow-overflow-fit`（在 `load` 后跑 Lumi 的 `fitReflowableHorizontalOverflow` 同款测量）、`media-only-page`（整页图满屏）、`footnote-marker`（Duokan 48×48 小图还原行内 20px）三个独立钩子；不要默认全开 |
| ② 私有脚注识别 | `isFootnoteReference`（约 5375 行）：noteref 语义、标记标签、`footnotes?/endnotes?/.../fn/en` 提示、`wz_ ↔ wzyy_` 编号对、`jz_/jzyy_` 排除、`footnotebookmark_start/back` 回链排除；`duokanImageNote`（`img.duokan-footnote[alt]`）、`weReadFootnote`（`span.reader_footer_note[data-wr-footernote]`）；`footnoteContentElement` + `footnoteLeadingText`（段首行内锚点 `<p class="zs"><a id="id1a">〔1〕</a>注释正文…</p>`）；`pairSameDocumentFootnoteBodies`（缺 id / 多引用共体按文档顺序补配并改写 href，正文 ≤16000 字）；注释正文隐藏与纯注释包裹层收起 | view 的 `link` / `external-link` 事件与 `book.resolveHref/createDocument` 跨文档取文；FB2 `type="note"` 自动转 `noteref` | 点击时启发式（语义 + 标记 + 提示 + `wz_/wzyy_` + 回链排除 + 目标语义 + `sup` 数字）→ `footnoteContentElement/LeadingText` → 替换同文档/跨文档目标 → 清洗 `html`/`text` 双轨回传；Duokan/WeRead 非 `<a>` 标记走捕获点击；语义化 `aside` 正文流隐藏 | 若遇到「引用指错 / 正文缺 id / 多引用指向同段」的坏书：新增 `footnote-pairing` HTML 钩子，仅移植 `pairSameDocumentFootnoteBodies`（约 80 行 JS）在渲染前补配并改写 `href`；`EpubFootnoteImagePolicy` 的插图脚注判断可作为独立钩子 |
| ③ 资源路径大小写 / 编码兜底 | `EpubPathResolver.normalize/resolve`：百分号 UTF-8 解码、`\`→`/`、拒绝绝对路径/协议/NUL、安全折叠 `.`/`..`、`fragment` 解码；`EpubPackageReader`/`EpubRenderSession`/`EpubComicArchive` 的 `entriesByLowercase` 表：`zip.getEntry(path) ?: entriesByLowercase[path.lowercase()]`；导航 href 依次试解析路径 / 根路径 / manifest 大小写不敏感匹配 | `epub.js` 仅对 manifest/OPF 内 href 做 `decodeURI + resolveURL`；`Loader.loadHref` 用 `manifest.find(item => item.href === path)` **精确大小写**；`view.js makeZipLoader` 的 `map = new Map(filename)` 也是精确匹配 | **未移植**（仅脚注 fragment 做了 `decodeURIComponent`） | 这是唯一必须改上游内部加载器的缺口：启用前在 `vendor/foliate-js/view.js` 的 `makeZipLoader` 加 `lowerMap` + 百分号解码回退（约 15 行），并在 `epub.js Loader.loadHref` 用同款大小写不敏感 manifest 查找（约 8 行）；或给 `EPUB` 传自定义 loader。补丁完成后在 `UPSTREAM.md` 登记并补一份大小写/`%20` 样张回归 |
| ④ 中文排版 / 标点补丁 | `READER_CSS`：`body, body * { font-feature-settings: "halt" 1 !important; }`（全角标点用字体半角字形，缺特性时自动退回）；`applyReaderTextConversion` / `convertChineseText`：可选全角↔半角标点、简↔繁转换，跳过 `script/style/pre/code/svg/math`，保存 `__lumiOriginalText`；段间距 `--lumi-paragraph-gap`、字距、首行缩进 `each-line` 判定等排版参数 | `paginator` 的原生分栏/翻页、行高继承；`reader.js` 演示的 `@namespace epub` 脚注隐藏约定 | 注入 `halt` 标点挤压、`serif/sans/kai` 中文字体栈、字号/行高覆盖；固定版式只改底色 | 纯 CSS 项（段间距、首行缩进、标点挤压开关）直接扩 `buildContentCss`/`setTheme` 字段即可；全半角/简繁的**文本节点转换**放进可选的 `punctuation-convert` HTML 钩子（需沿用 Lumi 的跳过标签与原始文本备份），默认关闭，避免改坏外文书 |

补充三条「注入约定」对照，方便以后迁移：

1. **样式注入**：Lumi 在 `transform()` 里往 `head` 追加 `<style id="lumi-reader-style">`（`DataNode` 包 CDATA）并写 `body[data-lumi-layout]` 等标记；foliate-js 走 `renderer.setStyles(css)`（在 iframe `head` 预置两个 `<style>`，切换章节自动带过去）。本包两者都用：`setStyles` 管分页器，`load` 事件里再按 `<style data-sf-foliate-theme="1">` 兜底固定版式 `foliate-fxl`。
2. **DOM 预处理**：Lumi 在 Kotlin 侧用 Jsoup 解析 + 注入海量 `data-lumi-*` 属性与整段 `READER_SCRIPT`；foliate-js 对应点是 `book.transformTarget.addEventListener('data', …)` 的异步资源钩子。本包已经把它封装成 `registerTransformHook`，以后迁移任何 Lumi 规则都走这一个入口，不要再往 `foliate-bridge.js` 里堆 6 千行。
3. **不在本包重复的 Lumi 能力**：分页器本身（列分栏、触摸翻页、进度 CSS）、脚注气泡定位/手势、书内搜索高亮、字体/主题完整设置页、封面候选算法——这些属于原生壳/现有引擎已有资产，启用第三引擎时按「事件回传 → 原生 chrome」复用，不要在 WebView 里重造第二套 UI。

### 5.2 作为「第三引擎备胎」接入 `ReaderScreen.kt` 的步骤（未来执行，不在本 PR）

当前分支只新增资源、契约与本文档，**任何现有阅读器文件都未改**。

1. **资源**：分支已含 `app/src/main/assets/foliate_fallback/{index.html, foliate-fallback.css, foliate-boot.js, foliate-bridge.js, vendor/LICENSES.txt, vendor/foliate-js/**}`（去掉 `tests/`、`shots/`、`UPSTREAM.md` 可选保留）。若启用前按 §5.1 加了钩子/补丁，同步更新。
2. **虚拟源注册**：在阅读 WebView 的 `WebViewAssetLoader` 上追加：
   ```kotlin
   .addPath("/foliate_fallback/", AssetsPathHandler(context))
   ```
   打开 `https://reader.local/foliate_fallback/index.html`。保持既有安全设置：`allowFileAccess=false`、`allowContentAccess=false`、`mixedContentMode=NEVER_ALLOW`、`setSupportMultipleWindows(false)`、`javaScriptCanOpenWindowsAutomatically=false`；仅允许 `reader.local`（书本资源在 `blob:` iframe，由页面 CSP 管住）。
3. **书源 URL**：把书籍文件放到虚拟源下只读路径（如现有 EPUB/缓存目录挂到 `reader.local` 的 `/book/…` 或 `/foliate_fallback/books/…`），确保文件名带扩展名（或通过 `options.format` 提示）；`openBook(url, options)` 一次只 `fetch` 这本书。
4. **桥接**：在 `foliate_fallback` WebView 上注册既有 `ShufangNative`（`@JavascriptInterface postMessage(raw)`）或 `ShufangBridge` 转发 shim；在 `onPageFinished` 里注入一次（若只在加载后注入）后调用 `FoliateBridgeProtocol.invokeScript("openBook", json)`。页面自带队列桩，早调用不会丢。
5. **适配器**：新增 `FoliateReaderAdapter` 实现 `FoliateReaderContract.kt` 的 `FoliateReaderEngine`（解析 `reader:*` 信封为 `FoliateReaderEvent`；JSON 解析放在适配器，契约保持纯 Kotlin）。最新 `main` 的源码包名已统一为 `app.shufang.reader`（`app/src/main/java/app/shufang/reader/…`），所以契约文件放在 `app/src/main/java/app/shufang/reader/shufang/feature/foliate/FoliateReaderContract.kt` 可直接与本 PR 的 `app/src/main/assets/foliate_fallback/` 对齐；适配器建议放在同目录 `FoliateReaderAdapter.kt`，现有 `ReaderScreen.kt` 位于 `app/src/main/java/app/shufang/reader/ui/reader/ReaderScreen.kt`。
6. **事件路由（复用现有原生组件）**：
   - `reader:ready` → 标题/目录 Sheet 数据源；
   - `reader:relocate` → 进度条、章节高亮、阅读计时（返回手势前强制 flush，沿用主文档 §6.10）；
   - `reader:footnoteTap` → 现有 `FootnoteCard`（`html` 可走受控富文本，`text` 兜底）；
   - `reader:linkExternal` → `MochiBrowserState.open(href)` / `MochiBrowserSheet`（不销毁阅读 WebView）；
   - `reader:error` → `MochiToast` + 诊断日志，并回落到前两个引擎。
7. **引擎选择与回滚**：在现有引擎路由处加第三个枚举/开关（默认关闭），仅当主引擎与第二引擎都失败或用户显式指定「备用渲染核」时启用；单独 `foliate_fallback` WebView 实例，不干扰现有 Reader WebView；关闭开关即回滚，零迁移成本。
8. **启用前验收**：`python3 tests/test_offline.py`（本目录）应 104/104 以上全绿；再补真机 Android WebView（≥105）联调：冷白/OLED 首屏、翻页/滚动、外链 → `MochiBrowserSheet`、脚注 → `FootnoteCard`、返回后进度不漂移。

### 5.3 何时不要启用

- 用户只要 EPUB/常规书：现有主引擎 + md-engine 已够，第三引擎只会增加包体与测试面；
- 需要 PDF、加密书、复杂搜索/TTS：本包未覆盖；
- 需要高亮/批注持久化：当前协议未包含，需先扩展 CFI 范围回传与 overlayer 协议。

---

## 6. 本地实测结果（Playwright 断网，390×844 @2x）

环境：Chromium headless（Playwright，`/workspace/.cache/ms-playwright/chromium-1140`），`context offline=True`，`route.fulfill` 以 `https://reader.local/foliate_fallback/` 虚拟源从本地磁盘供给全部资源（模拟 `WebViewAssetLoader`）。

- **104 / 104 项断言通过**，耗时约 **22.8 s**（`python3 tests/test_offline.py`）。
- **网络**：主上下文 23 个请求全部在 `reader.local` 虚拟源下；外网请求 0；失败请求 0；`console error` 0；`pageerror` 0；`console.warn` 仅 foliate 上游已知 sandbox 提示（无阻断）。
- **EPUB**：书名/作者/语言/TOC（2 章）正确；`ready` 先于 `relocate`；CFI 合法；正文 18px、冷白 `rgb(255,255,255)`、正文 `rgb(11,11,13)`、行高 31.5px；`reflow-hygiene` 清掉 `position:fixed` 并把 880px/900px 写死宽压成 `min(100%, Npx)`；语义化 `aside` 脚注在正文流隐藏。
- **事件**：点击 `epub:type=noteref` 与 `class=footnote` 提示的私有脚注均触发 `onFootnoteTap`，`html` 已清洗 `javascript:`；点击外链触发 `onExternalLink` 且 `window.open` 调用 0 次；`onError` 对缺书（HTTP_ERROR）与 HTML 冒充 EPUB（READER_ERROR）结构化返回。
- **导航**：`next/prev` 进度往返；`goTo(0.7)` 进第二章；CFI 往返回到第二章；`goTo('0.35')` 可用；`scrolled` 模式 `next()` 可滚。
- **主题**：`setTheme('oled')` 内外均 `rgb(0,0,0)`、正文 `rgb(237,237,237)`；米黄 `#F5E6D3` / `#FFF8EE` 被拒绝并保持当前受控主题；自定义冷灰白 `#F4F6FA` + 20px + 1.8 行高 + sans + scrolled 全部生效；三张截图逐像素抽样米黄占比 **0.0000%**（OLED 实拍 `(0,0,0)`）。
- **钩子**：`registerTransformHook` 每章执行、注销生效；`hygiene:false` 保留原始 `position:fixed`；`detectFootnotes:false` 生效。
- **全格式**：CBZ（固定版式 `foliate-fxl`，2 页翻页）、FB2（4 节 TOC、`type=note` 触发脚注）、MOBI（`BOOKMOBI`、标题/语言 `zh`/2 节、`next()` 进第 2 节）全部成功；跨格式切换零 `pageerror`（空 `body` 补丁生效）。
- **ShufangNative 信封 / invoke**：`reader:ready`、`reader:relocate`、`reader:footnoteTap` 均带 `{v:1,type,payload,ts}`；`invoke` 非法 JSON / 未知方法返回结构化错误。
- **无桥接兜底**：`?book=` 自动打开；脚注页内底部卡可关；外链只弹 Toast 不跳转。

### 截图清单（`shots/`）

| 文件 | 内容 |
| --- | --- |
| `01_EPUB冷白首屏_390x844.png` | 390×844 冷白 EPUB 首屏（标题、正文、外链、清洗后的怪盒） |
| `02_EPUB_OLED纯黑_390x844.png` | 390×844 OLED 纯黑夜间 |
| `03_EPUB连续滚动冷灰白_390x844.png` | 自定义冷灰白 `#F4F6FA` + 连续滚动 + 20px + sans |
| `04_CBZ固定版式_390x844.png` | CBZ 固定版式渲染 |
| `05_FB2_390x844.png` | FB2 正文 |
| `06_MOBI_390x844.png` | MOBI 正文 |
| `07_无桥接脚注兜底_390x844.png` | 无宿主桥接时页内底部脚注预览卡 |
| `验收实测日志.txt` | 104 项断言全量文本记录 |
| `../tests/report.json` | 机器可读结果（断言、耗时、字节数、请求数） |

### 复现命令

```bash
cd /workspace/shufang-modules/foliate-fallback
python3 tests/make_fixtures.py      # 可选：重建 4 个合成样张
python3 tests/test_offline.py       # 约 23s；需本机 Playwright + Chromium
# 人工预览（本地 HTTP 即可，file:// 不可用）：
python3 -m http.server 8765
# 浏览器打开 http://127.0.0.1:8765/index.html?book=tests/fixtures/sample.epub&theme=light
```

---

## 7. 尚待真机验证的事项

1. 真机 Android WebView（≥105）上经 `WebViewAssetLoader` 打开 `https://reader.local/foliate_fallback/index.html` 的完整联调（当前仅 Chromium headless 虚拟源验证）。
2. AZW3/KF8 的真实小样本回归（当前只有合成 MOBI6 样张）。
3. 若启用前移植 §5.1 的资源路径兜底与脚注配对钩子，需补对应畸形样张（大小写错配路径、`%20` 路径、缺 id 脚注）回归。
4. `FoliateReaderContract.kt` 尚未在 Gradle 工程内编译（本包隔离于主仓，不触发构建）；启用时随适配器一起过 `ci.yml` 静态检查。
