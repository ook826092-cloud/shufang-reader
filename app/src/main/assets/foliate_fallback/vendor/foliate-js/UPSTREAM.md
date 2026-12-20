# 上游快照 · foliate-js

- 仓库：<https://github.com/johnfactotum/foliate-js>
- 版本：commit `78914aef4466eb960965702401634c2cb348e9b1`（2026-05-01，`Use original hrefs for external links and add isExternal in fb2.js (#129)`）
- 许可：MIT（见同目录 `LICENSE`；zip.js / fflate 许可见 `../LICENSES.txt`）

## 本包摘取的文件（仅运行必需，251,004 字节 ≈ 245.1 KiB）

| 文件 | 作用 |
| --- | --- |
| `view.js` | 主入口 `<foliate-view>`：`open / init / goTo / prev / next / relocate / external-link / link` |
| `epub.js` | EPUB 解析、manifest / spine / TOC、资源替换（含畸形 XHTML 退回 HTML） |
| `epubcfi.js` | EPUB CFI 解析 / 生成（含 MOBI/FB2 的无 CFI 回退 `CFI.fake`） |
| `progress.js` | `SectionProgress` / `TOCProgress`（总进度、章节定位） |
| `overlayer.js` | 标注层基类（view 内部依赖） |
| `text-walker.js` | 文本遍历（view 内部依赖） |
| `paginator.js` | 可回流分页 / 连续滚动渲染器 `<foliate-paginator>` |
| `fixed-layout.js` | 固定版式渲染器 `<foliate-fxl>`（CBZ、pre-paginated EPUB） |
| `comic-book.js` | CBZ 漫画书适配器 |
| `fb2.js` | FictionBook 2 适配器 |
| `mobi.js` | MOBI / KF8（AZW3）适配器 |
| `vendor/zip.js` | `@zip.js/zip.js 2.8.22`（BSD-3-Clause） |
| `vendor/fflate.js` | `fflate 0.8.2`（MIT） |
| `LICENSE` | MIT 原文 |

## 未摘取的上游文件（保持精简，避免大样本 / 无关模块）

- `pdf.js`、`vendor/pdfjs/**`（约 8 MB 含 cmaps/standard_fonts/map；PDF 不在备用包支持范围）
- `reader.html`、`reader.js`、`ui/`（上游演示壳，不是库本体）
- `tests/`、`.github/`、`package-lock.json`、`rollup*`、`eslint*`
- `search.js`、`tts.js`、`dict.js`、`opds.js`、`quote-image.js`、`uri-template.js`、`footnotes.js`
  （当前薄桥接未暴露搜索 / TTS / 词典 / OPDS / 引文图片；`view.search()`、`view.initTTS()` 若被调用会尝试动态 import 缺失文件，因此**不要直接调用**，需要时再按需补入）

## 相对上游的唯一本地补丁

`paginator.js`（标记 `// [shufang patch]`）：

1. 新增 `getBody(doc)`：`doc.body ?? doc.getElementsByTagName('body')[0] ?? null`；
2. 在 `getVisibleRange / getDirection / getBackground / setStylesImportant / View.scrolled / View.columnize / View.setImageSize / View.expand / View.load / View.destroy / Paginator.render` 对 `doc` / `body` 为空的情况提前安全返回。

原因：上游在 iframe 尚未解析完或 XHTML/FB2 文档瞬态下，`ResizeObserver → render → scrolled/columnize` 会对 `null` 的 `doc.body` 解构 `.style` 抛 `TypeError`（Chromium headless 已复现，FB2 与跨格式切换时必现）。该补丁不改变任何正常渲染路径，仅把空 `body` 从崩溃改为安全跳过。

升级上游时：先重放该补丁，再跑 `python3 tests/test_offline.py`；若上游已修复，可整文件恢复并删除补丁说明。
