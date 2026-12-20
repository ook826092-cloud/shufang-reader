# 随身书房 Android · 开发文档配套资料索引（v1.0）

> 配套主文档：`/workspace/随身书房_Android_完整开发文档_v1.0.md`（2026-12-20）
> 本索引只列「开工时去哪里找原始依据」，方便主程/验收人逐项对照。

## 1. 上游底座（合规二改）

| 资料 | 位置 / 链接 | 说明 |
|---|---|---|
| `huangder/Lumi_Books` 公开仓 | https://github.com/huangder/Lumi_Books | **Apache-2.0**；Fork 后在 `UPSTREAM.md` 记录 commit SHA |
| 上游许可证 / 通知 | 仓库根 `LICENSE`、`NOTICE`、`NOTICE.txt` | 必须原样保留；新增声明写 `NOTICE-SHUFANG.md` 与 `SHUFANG_MODIFICATIONS.md` |
| 上游关键文档 | `devdocs/design-spec.md`、`devdocs/reader-fluidity-validation.md`、`devdocs/original-layout-spreads.md`、`devdocs/STARTUP-DIAGNOSTIC.md`、`devdocs/technical-spec.md` | M0 必读；性能与阅读引擎基线 |
| 上游实测快照（2026-12-20；随身书房当前基线 `minSdk 34` / Android 14+） | `compileSdk/targetSdk 37`、`minSdk 34`（随身书房，上游为 26）、Compose BOM `2026.06.01`、Room `2.8.4`、Hilt `2.58`、DataStore `1.1.1`、webkit `1.16.0`、Work `2.10.0`、PDFBox-Android `2.0.27.0`、Coil `2.7.0`、AndroidSVG `1.4`、profileinstaller `1.4.0` | 见主文档 §5.2 |
| 上游包结构 | `com.huangder.lumibooks`（`data/`、`ui/`、`util/epub`、`ui/reader`、`data/sync`、`data/backup`、`tts/`、`reading/`、`benchmark/` 等） | 四象限改造矩阵见主文档 §5.3.1 |

## 2. UI 主力与设计依据

| 资料 | 位置 | 说明 |
|---|---|---|
| `feice11/mochi-compose` 0.6.6 | https://github.com/feice11/mochi-compose | Apache-2.0，**锁版 0.6.6**；`mochi-icons`、`mochi-ios` 同版 |
| mochi 关键文档 | `docs/guide/navigation.md`（预测性返回）、`docs/components/browser-sheet.md`（`MochiBrowserSheet`）、`docs/guide/compatibility.md`、`llms.txt`、`CHANGELOG.md` | 容器最小补丁与预测性返回依据 |
| iOS 顶级阅读器调研档案 | `research/ios_readers_ui/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md` | 145 张截图、45 App、7 纪律、三套 Token、CSS、bridge |
| 145 张原始截图 | `research/ios_readers_ui/screenshots/` | 像素验收对照 |
| mochi 内嵌浏览器两张真机图 | `attachments/2026-12-20/1000128992-d49e45fdd885417aba9d3b9880686581.jpg`（透明菜单）、`attachments/2026-12-20/1000128991-6c560d21d14d4db79eead8a9241bcc7c.jpg`（底部双胶囊） | 迷你应用容器规范 §7.5 |
| mochi 图表真机图 | `attachments/2026-12-20/Screenshot_2026-12-20-14-20-50-213_ui.feice.mochi.demo-90ac4408f7a74d7794dc6f872ff3a1ba.jpg` | 第 8 章 |
| mochi 加载真机图 | `attachments/2026-12-20/Screenshot_2026-12-20-14-21-53-107_ui.feice.mochi.demo-6742e777956840d988709a5180bd9819.jpg` | 第 8 章 |
| 纯 Web 版 v0.3 | `随身书房_Web版/`、`随身书房_Web版.zip`、`随身书房_Web版/使用说明.md` | 功能基线、Pele 样张、内置样书 |
| v0.3 视觉验收截图 | `attachments/2026-12-20/01_在读主屏_纯冷白_手机.png`、`02_书架封面墙_手机.png`、`04_阅读呼出控件_手机.png`、`05_阅读三点菜单_手机.png`、`06_Aa排版面板_手机-2.png`、`07_OLED纯黑夜间_手机.png`、`05_Pele流程图_手机.png` | 冷白定本基线 |

## 3. 引擎、库与许可证

| 组件 | 版本锚点 | 许可 | 用途 |
|---|---|---|---|
| `foliate-js` | 锁 commit（M0 记录到 `NOTICE`） | MIT | EPUB/MOBI/AZW3/FB2/CBZ（复用上游引擎路由） |
| `PDF.js` | 3.11.174 | Apache-2.0 | PDF 原版画布 / 扫描页高清 / 书级重排（与上游 PDFBox 二选一为默认，M1 基准定） |
| `marked` | 12.0.2 | MIT | GFM Markdown（含脚注扩展） |
| `KaTeX` | 0.16.x（含本地 woff2） | MIT | LaTeX 公式（行内 `$…$`/`\(…\)`、块级 `$$…$$`/`\[…\]`） |
| `obsidianmd/pele` | 1.13.0 | MIT | Mermaid → 内联 SVG（用户实测非常满意，原样保留） |
| `highlight.js` | 11.x（core+common 子集） | BSD-3-Clause | 代码高亮（纯白/OLED 黑双主题） |
| `DOMPurify` | 3.x | Apache-2.0 / MPL-2.0 | HTML/SVG 清洗 |
| `mammoth.js` | 1.8.0 | BSD-2-Clause | DOCX → 语义 HTML |
| `JSZip` | 3.10.1 | MIT | EPUB 内存解包 |
| `cherry-markdown`（首选） / `CodeMirror 6`（备选） | M2 Spike 定 | Apache-2.0 / MIT | 内置 Web Markdown 编辑器 |
| `AndroidSVG` | 1.4 | Apache-2.0 | 全屏灯箱 SVG 矢量渲染 |
| 字体 | Noto Serif SC / Noto Sans SC / Literata / 上游霞鹜文楷 | OFL | 阅读双轨字体 |
| `rikkahub/rikkahub` | 仅参考文章/思路 | **AGPL-3.0** | **禁止复制任何源码**；只借鉴「离线 HTML 脚手架 + KaTeX/highlight.js/Pele + 分隔符预处理」思路 |

## 4. 已移除（不要引入）

- `MinerU` 及任何云端扫描 PDF 解析（`mineru/**`、`MineruPdfConversionWorker.kt`、`MineruTokenStore`）
- 旧格式：`CBR`、`DOC`、`RTF`、`MHTML`
- 重型实时液态玻璃：`:third_party:backdrop`（Kyant0 AndroidLiquidGlass 派生）、`dev.chrisbanes.haze:haze:1.1.1`、miuix blur 子集、`ui/theme/LiquidGlass*`
- 原生 Markdown 管线：`util/markdown/native/**`、`Markwon 4.6.2`、`Prism4j`、`JLatexMath`、`commonmark*`
- 闭源/付费门控：`edition/**`、`premiumEdition`、`LiteRT`（公开仓不含官方版私有模块）

## 5. 其它参考

- Android 保底选型报告：`Android_EPUB_阅读器保底选型报告_2026.md`（仅作自研延期时外部保底 App 参考，不入技术栈）
- 交付文件：`/workspace/随身书房_Android_完整开发文档_v1.0.md`、`/workspace/随身书房_Android_开发文档_资料索引.md`
