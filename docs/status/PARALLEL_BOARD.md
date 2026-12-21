# 随身书房 · 多线并行开发总看板

> 更新时间：2026-12-21 下午 (Asia/Shanghai) · 已用 GitHub API、源码与 CI 结果核验（`main` @ `4826a9d`）
> 原则：**要最优，不要最薄** · 零文件冲突并行 · 自审 → 严格静态检查门禁 → **合入前四项硬查** → 仅编 `release` APK · **任何开发者打开本看板 + `HANDOFF.md` 3 分钟即可无缝接手**

---

## 一、轨道状态总表（哪些已合入、哪些已通电）

| 轨道 | 原负责模块 | 落地 PR | 合入状态 | 接线状态（坦诚口径） |
|---|---|---|---|---|
| **轨道 A** | M0 基线收尾：清理 MinerU、接入 `mochi-compose`、`ShufangTheme`、签名与 CI/CD；包名切换、图标、瘦身、依赖升级、CI 门禁 | PR #6 / #8 / #9 / #10 / #12 / #20 / #21 | ✅ 全部已合入 `main`（`4826a9d`）；已发 Release `v0.1.0-m0`、`v0.2.0-m1`；M2 正式 Release 未发 | ✅ 已生效：`minSdk 34`、`arm64-v8a` 单包、`16 KB` 4/4 `.so`、Kotlin 2.4.21 / AGP 9.5.3 / Gradle 9.7.0、Detekt + compose-lints + CodeQL 门禁 |
| **轨道 B** | OG 网页收藏卡片 + 必应轻搜（`shufang/feature/webbookmark/`） | PR #3 → **PR #14 接线** | ✅ 已合入 `main` | ✅ **已通电**（收藏 Tab + 分享入站）；⚠️ 备份漏表 C-03、重复剪藏 C-05、Coil 绕过 `SsrfGuard` C-06、OG 编码 C-15、链接提取 C-16、分享落点 C-17 在返工清单 |
| **轨道 C** | 双日志诊断中心 + 三格式脱敏导出（`shufang/feature/diagnostics/`） | PR #2 → PR #7 → PR #16 | ✅ 已合入 `main` | ⚠️ **半通电**：启动挂载、设置直达、脱敏双开关、拆瘦 `LogCenterScreen` 已落地；**B-02：`NetworkLogInterceptor` 未挂到任何生产 `OkHttpClient`，「请求日志」通道空壳，返工中** |
| **轨道 D** | 离线 Markdown 渲染核 + FB2（`app/src/main/assets/md_engine/`、`MarkdownEngineReader.kt`） | PR #1 → **PR #15 全量接线** | ✅ 已合入 `main` | ✅ **已通电**（Markdown 主路径，24 分区 + SVG 三级放行；FB2 本地解析）；⚠️ 阻断 B-01（快照图片被 `/assets/` 截胡）、C-01（目录 slug 不一致）、C-02（更新源不刷新）返工中；S-01 远端书库 FB2 未登记 |
| **轨道 E** | 全 App 7 屏高保真 UI 定稿 + 标注（`docs/ui/UI_DESIGN_SPEC.md` + `docs/ui/shots/01..07.png`） | 文档入库 | ✅ 已入库 | 作为 UI 视觉基准（A 审另对照 3 张 iOS 参考图补充要求） |
| **轨道 F** | 网页剪藏（`shufang/feature/webclipper/`） | PR #4 → **PR #14 接线** | ✅ 已合入 `main` | ✅ **已通电**（入口 + 内置浏览器「存为离线文章」）；⚠️ 离线图片 404 随 B-01 返工，C-12 `#` 文件名等见 C 审 |
| **轨道 G** | M1/M2 核心原生 UI（`ShufangTheme`、底栏、无字书架、主页卡片、4 Tab、新手引导、Mochi 控件、AboutLibraries 许可页） | PR #5 / #7 / #11 / #14 / #18 / #19 | ✅ 已合入 `main` | ✅ 基础已通电；⚠️ **A 审 BLOCK（4.0/10）**：B1–B13 深度换血由二线 PR #22 返工中 |
| **轨道 H** | 上游源码真实地基普查（`docs/UPSTREAM_INVENTORY.md`）+ `docs/MIGRATION_BLUEPRINT.md` | 文档入库 | ✅ 已入库 | 指导后续全部合入 |
| **轨道 I** | **M2 发版前独立三审 A / B / C** | 审计报告归档 [`docs/audit/`](../audit/README.md) | ✅ 已归档（审计基线 `ef5a2de`） | **三审结论均为 BLOCK**（A 4.0/10；B 阻断 6 项 + 建议 9 项；C 阻断 3 项 + 高风险 7 项 + 建议 8 项）→ 触发返工一线 / 二线 |
| **轨道 J** | `foliate-js` 第三引擎备用接入包 | **PR #13（Draft OPEN）**，`feat/foliate-js-fallback` | 🟨 Draft，暂不合并 | 仅作 EPUB/MOBI/FB2 备选渲染核预案，不进入本轮 M2 发版 |

### 上游原本已有（非本项目新增，接手时勿误记功）

`ScheduledBackupWorker.kt`（定时自动备份）、`PdfTextExtractor.kt`（本地 PDF 提字重排底座）、原生 `Markwon` Markdown 阅读器（现为 Markdown 旧链路兜底）、`EpubDocumentTransformer.kt`（EPUB 双轨引擎；PR #8 仅 +9 行安全加固）。

---

## 二、正在进行（尚未合入 `main`）

| 工作 | 分支 / PR | 状态 | 内容 |
|---|---|---|---|
| **M2 返工一线 · B+C 暗病清零** | `fix/m2-logic-and-wiring-rescue`（尚未推送 / 开 PR） | 🟧 本地返工中 | B-01 md-engine 快照图片注册顺序 + 集成测试；B-02 拦截器真挂载；B-03 修稳 `ContinuousScrollReaderTest`；B-05 `mapping.txt` 归档 + 属性恢复；B-06 `app-config.json` 补齐或优雅降级；C-01–C-10 全部阻断与高风险；S-01 / S-02 / S-07；补齐真装配集成测试 |
| **M2 返工二线 · Apple HIG 深度换血** | `feat/m2-apple-hig-deep-rewrite` · **PR #22 OPEN**（head `a60cdfb`） | 🟧 CI 运行中 / 待复审 | A 审 B1–B13：书架 2 列无字大书封常驻 + 文件夹白行；淘汰老 M3 控件换 `MochiSwitch/Dialog/Sheet`；阅读器外层 Chrome / 面板换血；收藏 Tab 胶囊分段 + 2 列封面卡片；0.5dp 左缩进细线拍平；引导尾页清理；对比度 / 热区 ≥44dp；多语言资源化；横屏 Dock 等 |
| **备用第三引擎** | `feat/foliate-js-fallback` · **PR #13（Draft OPEN）** | 🟨 Draft，暂不合并 | `foliate-js` 备用接入包（`app/src/main/assets/foliate_fallback/` + `FoliateReaderContract.kt`） |

---

## 三、已锁死的拍板铁律

### 3.1 最高铁律（最新拍板）

1. **UI 框架优先级**：① 首选 **`mochi-compose`**（当前基线 `0.6.6`，不死锁版本、随稳定版跟进升级，每次升级须过 CI 静态检查门禁）→ ② 次选 **Google Material 3 Expressive（M3E）** → ③ 最后兜底 **`miuix`**（默认少用，禁用其全屏实时模糊）。
2. **架构铁律**：先逐屏定死全 App UI 骨架，再统一接功能；常用入口（双日志、网页收藏、导入、外观、关于应用）最多 **1–2 点直达**，绝不塞进三层菜单。
3. **目标系统与打包策略**：**Android 14+（`minSdk = 34`）** 与 **仅 `arm64-v8a` 单包** 已在 `main` 正式生效（PR #12）；`16 KB` 页对齐 4/4 `.so`（2026-12-21 真机 LibChecker 核验）。
4. **合入前即审核**：每个 PR 点 Merge 前逐项对账 **真接线 / 跨模块契约 / 配套（备份·删除·多语言·集成测试）/ Apple HIG 与 0.5dp 细线** 四项硬查，不达标当场打回原 PR——见 [`docs/process/PRE_MERGE_CHECKLIST.md`](../process/PRE_MERGE_CHECKLIST.md)；五大角色分工与标准流转见 [`docs/process/TEAM_PLAYBOOK.md`](../process/TEAM_PLAYBOOK.md)。

### 3.2 视觉与字体（已落地 / 返工中）

- App UI：**默认系统无衬线体** + 苹果味中文排版精调（标题 600 SemiBold / 按钮 500 Medium / 紧致字距 / 利落行高）。
- 阅读正文：**默认霞鹜文楷（LXGW WenKai，SIL OFL 1.1，`res/font/lxgw_wenkai.ttf` 已随包内置）**，支持切换系统宋/黑与本地导入 `.ttf/.otf`（B 审 S-07 指出旧注释「按需下载，不随 APK 打包」与现实不符，待一线返工修正注释 / 口径）。
- 书架：**默认一排 2 本大书封 + 无字模式**（真实封面不挂书名，只留极小进度微字 + `…`）+ **虚拟精装书皮层**（A 审 B1 指出有文件夹时曾回落到旧网格，二线 PR #22 返工中）。
- 导航：**`mochi-compose` 官方 `MochiTabBar`「搜索布局」**——竖屏左胶囊 `主页 / 书架 / 收藏 / 统计`（PR #14 起 4 Tab）+ 右独立放大镜正圆钮 + TTS「附件条」；PR #11 已恢复真玻璃。横屏/平板旧 `FloatingTabBar` 与底部留白问题见 A 审 B9/B10 返工。
- **内置迷你浏览器范式（`MochiBrowserSheet`）**：Kelivo 风底部三件套；「表面样式」三选一（`液态玻璃` / **`磨砂`（默认，防透字）** / `纯色`）；默认搜索引擎 Bing；`…` 菜单内置「存为离线文章」。（已随 PR #14 通电）
- **阅读器浮层防透字死线**：已拔掉阅读器浮层的 `backdrop` 实时折射，改用高可读磨砂底（浅色 `white 88%–92%` + `0.5dp` 描边 + 轻投影）与 iOS 27.2 四角极简分工。

### 3.3 日志中心死线

- **总开关**：默认关闭，开启后默认永久保留。
- **双视图**：请求日志 + 应用报错堆栈日志（附「省略大载荷」开关）；PR #16 起支持本地原文显示与导出默认脱敏双开关。
- **自动清理（OR 先到先删）**：按时间 / 按大小上限 FIFO，哪个先达到先按哪个删。
- **导出**：双日志均支持脱敏后的 `JSON` / `TXT` / `Markdown`。
- ⚠️ 当前阻断：B-02 `NetworkLogInterceptor` 未挂到生产客户端 →「请求日志」通道空壳（一线返工中）。

### 3.4 质量与合规

- **质量三道防线**：逐文件冷眼自审（零空 `catch`、零悬空引用、资源流必关、防 SSRF / Zip Slip）→ GitHub Actions 严格静态检查门禁全绿（`static-checks` Lint / compose-lints + `detekt` + `unit-tests` + CodeQL，`needs: static-checks`）→ **只编 `release` APK**，R8 留 `mapping.txt` 配合日志排错（B-05 归档返工中）。
- **合规底线**：保留 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 与第三方许可；严禁打包闭源字体。

---

## 四、下一步顺序

1. **收口返工一线** `fix/m2-logic-and-wiring-rescue` → 推分支 / 开 PR → CI + CodeQL 双绿 → 四项硬查对账 → Squash Merge。
2. **收口返工二线 PR #22**（`feat/m2-apple-hig-deep-rewrite`）→ CI + `MissingTranslation` 全绿 → 对照 A 审 B1–B13 与 3 张 iOS 参考图逐项核验 → Squash Merge。
3. **三审复审 A/B/C** 全部 PASS → 处理发版收口 **B-04**（`versionCode` / `versionName` + `CHANGELOG.md` M2 章节，主代理负责）→ 真机手测 B-01 / B-02 / B-06 → 触发 `release.yml` 出签名 APK 并归档 `mapping.txt`。
4. 每合一块：自审 → `ci.yml` 全绿 → 更新 `CHANGELOG.md` 与 `docs/status/**`，并**立刻通知文档总管同步**，不让过期 Markdown 漂移。
