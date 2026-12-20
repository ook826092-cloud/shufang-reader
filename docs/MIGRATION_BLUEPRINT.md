# 随身书房（Shufang Reader）· 总装配与 UI 彻底改造施工图（MIGRATION_BLUEPRINT）

> 更新时间：2026-12-20 晚间 (Asia/Shanghai) · 已用 GitHub API 核验 PR / Release
> 依据：[`UPSTREAM_INVENTORY.md`](UPSTREAM_INVENTORY.md)（真实源码普查，419 行）+ [`UI_GUIDELINES.md`](UI_GUIDELINES.md) + [`ui/UI_DESIGN_SPEC.md`](ui/UI_DESIGN_SPEC.md)
> 铁律：**绝不多造轮子 · 小步 PR 合入 · 每步必过 GitHub Actions 严格静态检查 · 仅编签名 `release` APK。**

---

## 落地对照总表（2026-12-20 晚间）

| 施工图阶段 | 实际 PR | 状态 | 备注 |
|---|---|---|---|
| PR 1 · 轨道 D `md-engine` 合入 | #1 | ✅ 已合并 | 已入库 `app/src/main/assets/md_engine/`；**尚未通电**（主仓 Kotlin 未引用） |
| PR 2 · 轨道 C 诊断中心合入 | #2 | ✅ 已合并 | 已挂载启动链；反馈页 + 设置搜索直达；设置主列表直达待 PR #11 |
| PR 3 · 轨道 B + F（OG 收藏 / 网页剪藏）合入 | #3、#4 | ✅ 已合并 | `shufang/feature/webbookmark/`、`shufang/feature/webclipper/` 已入库；**尚未通电** |
| （组件）M1 核心原生 UI 组件 | #5 | ✅ 已合并 | `ShufangTheme`、底栏、无字精装书架、主页卡片、阅读器浮层 |
| （工程）顶配静态检查 | #6 | ✅ 已合并 | CodeQL + Detekt + Slack compose-lints |
| PR 5 · 核心 UI 换装（接线） | #7 | ✅ 已合并 | `ShufangTheme` / `MochiTabBar` 搜索布局 / 2 列无字书架 / 主页卡片 / `ACTION_GET_CONTENT` / 日志挂载 / 防透字浮层 |
| （工程）地毯式清理与安全加固 | #8 | ✅ 已合并 | 上游残留、`SsrfGuard` 合并、`println` 清理、`EpubDocumentTransformer` +9 行、CodeQL 修复、卷曲显示名改「仿真」 |
| PR 7 · 包名迁移 | #9 | ✅ 已合并 | `com.huangder.lumibooks` → `app.shufang.reader`（1,646 个 Kotlin 文件） |
| PR 7 · 专属图标与启动页 | #10 | ✅ 已合并 | 深靛光学磨砂书图标（自适应 + 单色）与浅/深启动页 |
| PR 4 · 字体与阅读器正文定案 | 待进行 | ⬜ 未开 PR | 已定案：正文默认霞鹜文楷按需下载（SIL OFL 1.1） |
| （新）视觉急救 | **#11（OPEN）** | 🟧 进行中（`fix/m1-visual-rescue`） | 真玻璃 `MochiTabBar` + 冷灰白换血 + 删空 `lumi` + 删升级弹窗 + Apple 风「关于应用」+ 设置直达双日志 |
| （新）大瘦身 | 本地分支 | 🟧 进行中（`chore/m2-deep-slim-and-minsdk33`，尚未开 PR） | 砍 `Lumi Space` + 删旧吉祥物 + `minSdk = 34` + 仅 `arm64-v8a` 单包 |
| （新）全仓 UI 逐屏审计与重构蓝图 | 只读调研 | 🟧 进行中 | 先定死全 App 导航与每一屏设计，再统一接功能 |
| PR 6 · 增强项（PDF 书级重排 / `.zip`/`.html` 迷你应用 / Markdown 桥接） | 待进行 | ⬜ 未开始 | 蓝图见下方 §2 |

> 正式 Release：`v0.1.0-m0`、`v0.2.0-m1`（Latest）。`v0.2.0-m1` 构建提交早于 PR #9/#10，**不含纯血包名与新图标**。

---

## 0. 一句话架构结论

**底座 100% 保留上游 `Lumi_Books` 经验证的业务逻辑层**（导入/去重/SAF 直读/EPUB 双轨引擎/仿真纸张卷曲/TTS/WebDAV 同步/ZIP 备份/PDF 瓦片与文字层/字体魔数识别），**只做两件事**：
1. **换装 UI 壳**：逐步拔除 71 个文件中的 `third_party:backdrop` 实时折射玻璃，统一换上 **`ShufangTheme` + `mochi-compose`（首选框架，基线 `0.6.6`，随稳定版升级）→ M3E → `miuix` 兜底**，像素级对齐 `docs/ui/shots/01..07.png`。
2. **零重复接入四大新增能力**：**轨道 D（离线 MD 渲染核 + 防深渊锚点）**、**轨道 C（双日志诊断中心 + 三格式导出）**、**轨道 B（OG 网页收藏 + 必应轻搜）**、**轨道 F（网页剪藏存离线 `.md`）**，**全部共用唯一基础设施**。

---

## 1. 唯一共享基础设施收敛表（严禁双套实现）

| 共享能力 | 唯一权威实现 | 废止/合并掉的重复片段 |
|---|---|---|
| **SSRF 防护** | 抽取 **`shufang/net/SsrfGuard.kt`**（来自轨道 B，含 DNS 二次校验/逐跳重定向/IPv4-mapped/IPv6） | 删除轨道 F 的独立 `WebClipSsrfGuard` 副本，改调 `SsrfGuard` |
| **网络请求客户端** | 复用上游 `RemoteHttp.baseClient`（仅在 8 处 OkHttp 创建点统一挂载 C 的 `NetworkLogInterceptor`） | 不新建独立全局 OkHttp 实例 |
| **日志脱敏与盐值** | 复用上游 `filesDir/diagnostics/redaction.salt` + `DiagnosticRedactor` 同算法 | C 的 `LogRedactor` 读同一盐值 |
| **崩溃处理器** | 链式安装：C 的 `CrashAndErrorLogger` 挂在上游 `EBookReaderApp.installDiagnosticExceptionHandler()` **外层**（先落盘再无条件转发上游） | 严禁覆盖吞掉上游 handler |
| **入库与快照** | 复用上游 **`BookImportPipeline`** + **`MarkdownSnapshotStore`** | F 剪藏出的 `.md` 直接送入 `BookImportPipeline`，不另写导入管线 |
| **搜索引擎 URL** | 收敛为一处（复用并扩展上游 `CoverSearchEngine.buildWebSearchUrl`，默认 **Bing**） | 合并 B 的 `BingSearchHelper` |
| **主题与设计 Token** | 唯一 **`ShufangTheme`**（晨白 `#FFFFFF` / 冷灰白 `#F2F2F7` / OLED `#000000` / 苹果味中文排版） | 禁止新页面硬编码色值或再建第二套 Theme |
| **脚注弹出卡** | 复用上游 `ReaderFootnoteBubble` | 轨道 D 的 `onFootnoteTap` 回调直连它 |

---

## 2. 分批施工蓝图（PR 1 → PR 7，每步可独立编译过 CI、可回滚）

### PR 1 · 轨道 D 合入（纯静态零编译风险）
- **改动**：拷贝 `shufang-modules/md-engine/{index.html,md-boot.js,md-engine.css,md-engine.js,vendor/}` → `app/src/main/assets/md_engine/`；顺手补齐审图发现的小优化（顶部微字胶囊 `§3` 加 `92%` 浅磨砂白底防透字）。
- **合规**：在 `NOTICE-SHUFANG.md` 登记 `marked 12.0.2`、`KaTeX 0.19.1`、`Pele 1.13.0`、`highlight.js 11.13.0`、`DOMPurify 3.5.1`。
- **防坑**：`MarkdownSnapshotStore.createWithMetadata()` 暂时仍调 `MarkdownNativeParser.inspect()`，本 PR **不删** CommonMark/Markwon 依赖。
- **验收**：`ci.yml` 全绿。

### PR 2 · 轨道 C 合入（双日志诊断中心 + 三格式导出）
- **改动**：
  - 将 `shufang-modules/diagnostics/*.kt` 合入 `shufang/feature/diagnostics/`（单测进 `app/src/test/`）。
  - 在 `EBookReaderApp.onCreate()` 调完 `installDiagnosticExceptionHandler()` 后初始化 `ShufangLogCenter.getOrInit(this, BuildConfig.VERSION_NAME)`。
  - 在上游 8 处 OkHttp 创建点（`RemoteHttp.baseClient`、`WebdavClient`、`TranslationHttpClient`、`ExternalTtsHttpClient`、`DictionaryRepository`、`GitHubContributorsClient`、`RemoteLibrarySupport`）挂 `NetworkLogInterceptor`。
  - 在设置页挂载「日志」入口打开 `LogCenterScreen`（总开关默认关 / 默认永久 / 按时间或大小 OR 先到先删 / `JSON·TXT·Markdown` 导出）。
- **防坑**：`FontDownloadManager` 走 `HttpURLConnection` 抓不到属于预期（已注明）；`MochiLogSettingsSheet` 可直接保留或平替 `MochiSheet`。
- **验收**：21 个单测 + `ci.yml` 全绿。

### PR 3 · 轨道 B + 轨道 F 合入（共享 `SsrfGuard` + OG 收藏 + 必应轻搜 + 网页剪藏）
- **改动**：
  - 抽取唯一 `shufang/net/SsrfGuard.kt`。
  - 拷贝轨道 B（`webbookmark/`）并接 `Room` 迁移 **`AppDatabase` 33 → 34**（`MIGRATION_33_34` 创建 `web_bookmarks` 表，补写迁移单测！）。
  - 在 `MainActivity.onCreate()` 与 `onNewIntent()` 的 `ACTION_SEND` 分支中：纯文本含 `http(s)://` URL → 走 OG 收藏；文件 URI → 维持原有 `BookImportPipeline`。
  - 拷贝轨道 F（`webclipper/`）并在 `WebBookmarkCard` 与 `MochiBrowserSheet` 右圆 `…` 菜单增加 **「存为离线文章」**（保存后 `article.markdownForReader()` 喂给 `md-engine`；`assets/` 图片映射 `ClipAssetsPathHandler`）。
  - 将 `BingSearchHelper` 与上游 `CoverSearchEngine.buildWebSearchUrl` 收敛为一处。
- **验收**：B(21) + F(20) 单测 + 迁移单测 + `ci.yml` 全绿。

### PR 4 · 字体与阅读器正文定案（霞鹜文楷开箱即用）
- **改动**：
  - 下载正版 **霞鹜文楷（LXGW WenKai）Regular** 放入 `app/src/main/assets/fonts/` 并附 SIL OFL 1.1 许可，设为阅读正文默认字体（App UI 保持系统无衬线 + 苹果味中文排版精调）。
  - 修复 `FontDownloadManager` 缺失的 `app-config.json` 问题与白名单，保留按需下载 Bold/Light 和本地 `.ttf/.otf` 导入能力。
- **验收**：`ci.yml` 全绿 + 确认 APK 体积增幅在预期 ~16–20 MB。

### PR 5 · 核心 UI 换装（逐屏对照 `docs/ui/shots/01..07.png`）—— 第一批已随 PR #5/#7 合入，真玻璃修复与视觉急救见 PR #11
- **顺序（每批替换对应页面，同步剥离 `third_party:backdrop` 依赖）**：
  1. **导航底栏**：`ui/navigation/`（`HomeBottomBar`、`FloatingTabBar`）换上 `mochi-compose` 官方原生标签栏（「搜索布局」左胶囊 `主页/书架/收藏` + 右独立放大镜正圆钮 + TTS「附件条」+ 下滑收起），顺手清掉 4 处 `haze` 依赖。
  2. **主页**：`ui/home/` 接轨道 G `ContinueReadingHeroCard` + `RecentlyReadCompactCard` + `ReadingGoalGaugeCard`（保留上游统计/目标/连胜数据流）。
  3. **书架**：`ui/bookshelf/` 接轨道 G `HardcoverBookCover` + `WordlessBookshelfGrid`（默认 **2 列无字大书封 + 书脊折痕 + 2.5% 微纸感 + 贴地双影**，列表视图配细分组 `…` 菜单）。
  4. **阅读器浮层防透字改造**：`ui/reader/`、`RasterReaderScreen` 替换掉 `backdrop` 实时折射，换上轨道 G `ReaderFourCornerOverlay`（`white 92%` / `#1C1C1E 94%` + iOS 27.2 四角极简分工 + OLED 缺口章节进度线）。
  5. **内置迷你浏览器**：`MochiBrowserSheet` 按 Kelivo 范式提供底部三件套（左圆 `‹` + 中胶囊地址/必应 + 右圆 `…` 含「存为离线文章」）+ **表面样式三选一**（`液态玻璃` / **`磨砂` 默认** / `纯色`）。
  6. **清零剩余 `backdrop` 文件**（参考 `UPSTREAM_INVENTORY.md` 附录 A 71 文件清单），彻底移除 `third_party:backdrop` 模块与 `ProgressiveTopBlur.kt` 旧效应。
- **验收**：每批 `ci.yml` 全绿；全完后出 `release` APK 由用户真机截 7 张图与定稿并排对比精修！

### PR 6 · 增强项（PDF 书级重排 + `.zip/.html` 离线迷你应用容器 + Markdown 桥接补齐）
- **PDF 书级重排**：直接建立在上游 `PdfTextSession` / `PdfTextPage` / `PdfTextExtractor` 之上，补上 `PDImageXObject` 插图位置提取与标题层级识别，支持「原版 / 重排」一键切换。
- **Markdown 交互对等**：为轨道 D `md-engine` 补齐与上游 `MarkdownNativeReader` 对等的选区/笔记/搜索/书签/TTS 跟随桥接（在补齐前保留开关可切回原生阅读）。
- **离线网页迷你应用**：`.zip`（识别 `manifest.json` 全屏 PWA）/ `.html` 沙盒容器（防 Zip Slip 路径穿越，禁用非必要权限）。

### PR 7 · 工程收尾（包名迁移 + 专属图标 + 性能压测）—— 包名迁移与专属图标已分别随 PR #9/#10 合入；性能压测待大瘦身与接线后收口
- **内部包路径原子迁移**：`com.huangder.lumibooks` → `app.shufang.reader`（✅ 2026-12-20 已由 PR #9 完成并合入 `main`，含 JNI `Java_*` 符号、Room、Hilt、`baseline-prof.txt`；仅 `LICENSE` / `NOTICE` / `NOTICE.txt` / `UPSTREAM.md` 保留 Apache-2.0 合法归属声明）。
- **专属视觉门面**：制作「随身书房」专属新启动图标与启动页（清理旧 `ic_launcher_lumi*`）。
- **性能与体积**：对照 Google 官方 `android/skills` 的 `jetpack-compose-performance`、`anr-audit-and-fix`、`r8-analyzer` 收口，保留 R8 `mapping.txt` 配合堆栈报错日志定位线上问题。

---

## 3. 防改炸硬规则（每次 PR 必查）

1. **只改一个 PR 范围**，严禁把包名重命名和 UI 改造混在同一笔提交。
2. **禁止空 `catch` 吞异常**；所有 `InputStream` / `ResponseBody` / `Cursor` 必用 `use{}` 关闭。
3. **Database 迁移必须带 Migration 单测**（绝不开启 `fallbackToDestructiveMigration` 丢用户书架进度！）。
4. **必须保留** `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 及字体/第三方库许可。
5. **每次提交作者固定** `ook826092-cloud <241141687+ook826092-cloud@users.noreply.github.com>`。
6. **只改文档时**仅可动 `README.md`、`SHUFANG_MODIFICATIONS.md`、`docs/README.md`、`docs/status/**`、`docs/UI_GUIDELINES.md`、`docs/MIGRATION_BLUEPRINT.md`；不得碰任何 Kotlin / XML / Gradle / 工作流 / `LICENSE` / `NOTICE*` / `UPSTREAM.md`。
7. **三大拍板铁律**见 [`UI_GUIDELINES.md`](UI_GUIDELINES.md) 第〇章：UI 框架优先级（`mochi-compose` → M3E → `miuix`）、先骨架后功能与常用入口 1–2 点直达、向 Android 14+（`minSdk = 34`）与 `arm64-v8a` 单包收口。
