# 随身书房（Shufang Reader）· 3 分钟接手总手册（HANDOFF）

> 更新时间：2026-12-21 下午 (Asia/Shanghai) · 已用 GitHub API、`main` 源码与 CI 结果核验
> 仓库：`https://github.com/ook826092-cloud/shufang-reader`（公开 · Apache-2.0 · 合规二改自 `huangder/Lumi_Books` commit `b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`）
> 应用 ID：`app.shufang.reader` · 应用名：随身书房 / Shufang Reader
> 当前 `main` HEAD：**`4826a9d`**（PR #21 合入）；最新 Release：**`v0.2.0-m1`**（2026-12-20）
> **当前阶段：M2 发版前三审 BLOCK 返工中（双线进行，暂未发布 M2 正式 Release）**

---

## 1. 先读这几份核心文件

| 顺序 | 文件（仓库内路径） | 作用 |
|---|---|---|
| 1 | [`README.md`](../../README.md) | 首页：一分钟看懂的真实进度、**真实接线总账单**、正在进行的返工线、已拍板铁律 |
| 2 | [`docs/status/PARALLEL_BOARD.md`](PARALLEL_BOARD.md) | 多线并行总看板：各轨道合入 / 通电状态与进行中工作 |
| 3 | [`docs/audit/README.md`](../audit/README.md) | **M2 发版前三审归档索引**（A HIG 4.0/10 BLOCK、B 接线 BLOCK 6 项、C 业务逻辑 BLOCK 3 项 + 7 高风险）及原文 |
| 4 | [`docs/process/TEAM_PLAYBOOK.md`](../process/TEAM_PLAYBOOK.md) · [`docs/process/PRE_MERGE_CHECKLIST.md`](../process/PRE_MERGE_CHECKLIST.md) | 开发团队协作手册（五大角色 / 标准流转）与**合入前四项硬查**打勾执行版 |
| 5 | [`docs/UI_GUIDELINES.md`](../UI_GUIDELINES.md) · [`docs/ui/UI_DESIGN_SPEC.md`](../ui/UI_DESIGN_SPEC.md) | 唯一权威 UI 接入规范（三大铁律）；全 App 7 屏高保真视觉定稿与 Compose 落地标注 |
| 6 | [`docs/DEVELOPMENT_PLAN.md`](../DEVELOPMENT_PLAN.md) · [`docs/MIGRATION_BLUEPRINT.md`](../MIGRATION_BLUEPRINT.md) | M0–M3 里程碑；总装配与 UI 改造施工图（PR 1→7 实际落地对照） |

---

## 2. 当前真实进度（一句话看懂）

**已合入 `main`（PR #1–#21 已合并；Workstream 处于三审返工阶段）**：

- ✅ **PR #1–#10**：`md-engine` 渲染核、双日志诊断、OG 网页收藏、网页剪藏、M1 UI 组件与接线、深度清理、纯血包名 `app.shufang.reader`、深靛图标与启动页。
- ✅ **PR #11**：视觉急救——恢复 `MochiTabBar` 玻璃管线与冷灰白默认主题、清空 `lumi` 目录、重做极简「关于应用」页（A 审仍指出升级提示残留 B4、老 M3 控件 B2 等）。
- ✅ **PR #12**：大瘦身——移除 `Lumi Space` / 远程公告 / 运营弹窗 / 旧吉祥物；**`minSdk = 34`（Android 14+）**；**仅 `arm64-v8a` 单包**。
- 🟨 **PR #13（Draft · OPEN，暂不合并）**：`feat/foliate-js-fallback`，`foliate-js` 第三引擎备用接入包。
- ✅ **PR #14**：M2-A——**4 Tab 新 UI**（主页 / 书架 / 收藏 / 统计 + 搜索圆钮）+ **收藏（OG 卡片）/ 网页剪藏 / 内置浏览器 `MochiBrowserSheet` 全量接线** + 冷白换肤。
- ✅ **PR #15**：M2-B——离线 **md-engine 全量接线**（24 分区 + SVG 三级放行）+ **FB2 本地解析支持**。
- ✅ **PR #16**：日志脱敏补强（IPv6 / JWT / token）、本地原文与导出脱敏双开关、拆瘦 `LogCenterScreen`。
- ✅ **PR #17**：全仓清尾——拔除 `Lumi*` 残留、删除 64 个零引用文件（9,674 行）与 293 个死字符串 key、`md-engine` 排版抛光。
- ✅ **PR #18**：M2 UI 小尾巴精磨——搜索 / 列表 / 弹窗 / 4 屏 Compose 新手引导 + 显示页清理。
- ✅ **PR #19**：**AboutLibraries 15.3.0** 自动开源许可页（冷白 UI）。
- ✅ **PR #20**：升级 **Kotlin 2.4.21 / AGP 9.5.3 / Gradle 9.7.0**，全量对齐依赖（KSP 2.3.16 / Hilt 2.61 / Room 2.8.5 / Compose BOM 2026.12.00 / Coil 3.7.0 / Haze 2.3.0 / OkHttp 5.5.1 / AboutLibraries 15.3.0）。
- ✅ **PR #21**：CI 门禁——**Detekt 1.23.8**（baseline 8,906 条，新增 0 容忍）+ **Slack compose-lints 1.6.1**（`warningsAsErrors = true` + `app/lint-baseline.xml`）+ **Macrobenchmark** 手动模拟器工作流骨架。

**当前技术底座**：`compileSdk / targetSdk 37`、**`minSdk 34`**、仅 **`arm64-v8a`** 单包、NDK `28.0.13004108` / CMake `3.22.1`、`16 KB` 页对齐 **4/4 `.so`**（`libmobi.so`、`libshufang_kindle.so` 由 CMake `-Wl,-z,max-page-size=16384` 强制；`libandroidx.graphics.path.so`、`libdatastore_shared_counter.so` 经 2026-12-21 真机 LibChecker 核验全亮 `16 KB`）。

**当前 CI 实测**：`main` @ `4826a9d` 的 `CI · 静态检查门禁`（run `50752827057`，含静态检查 / Detekt / JVM 单测）与 `CodeQL`（`50752827075`）双绿。

**正式 Release**：`v0.1.0-m0`、`v0.2.0-m1`（Latest，2026-12-20）。`v0.2.0-m1` 构建提交 `2b2bcc3` 早于 PR #9 起的合入，**尚未包含纯血包名、深靛新图标与 M2 能力**；`main` 上 `versionCode = 2` / `versionName = 0.2.0-m1` 与 `CHANGELOG.md` 仍停留在 M1（B 审 B-04），**M2 正式 Release 尚未发布**。

### 2.1 真实接线总账单（绝不虚标）

| 类别 | 项目 | 真实状态 |
|---|---|---|
| ✅ **已通电** | 纯血包名 `app.shufang.reader` | PR #9 已合入，旧源码包零残留 |
| ✅ **已通电** | 深靛图标 / 启动页 | PR #10 / #17 已合入并清扫旧资源命名 |
| ✅ **已通电** | 4 Tab 导航 + 搜索圆钮 | PR #14 竖屏 `MochiTabBar`（主页 / 书架 / 收藏 / 统计 + 搜索）；横屏/平板旧 `FloatingTabBar` 待 A 审 B10 返工 |
| ✅ **已通电** | `md-engine` 离线 Markdown 渲染核 | PR #15 已接 Markdown 主路径；⚠️ B-01（快照图片被 `/assets/` 截胡）、C-01（目录 slug 不一致）、C-02（更新源不刷新）返工中 |
| ✅ **已通电** | FB2 本地解析 | PR #15 本地链路可用；⚠️ 远端书库未登记 `fb2`（S-01 返工中） |
| ✅ **已通电** | 收藏 Tab（OG 网页收藏 + 必应轻搜） | PR #3 → #14 已接路由 / 分享入站；⚠️ 备份漏表 C-03、重复剪藏 C-05、Coil 绕过 `SsrfGuard` C-06 等返工中 |
| ✅ **已通电** | 网页剪藏 | PR #4 → #14 已接入口与内置浏览器「存为离线文章」 |
| ✅ **已通电** | 内置浏览器 `MochiBrowserSheet` 外链内开 | PR #14 全 App 外链统一内开（S-04 多一次 Activity 往返的小绕路） |
| ✅ **已通电** | 双日志诊断中心 | 启动挂载 `ShufangLogCenter`、设置直达、脱敏双开关、拆瘦完成；⚠️ **B-02：`NetworkLogInterceptor` 未挂到任何生产 `OkHttpClient`，「请求日志」空壳（返工中）** |
| ✅ **已通电** | AboutLibraries 开源许可页 | PR #19 已接通 |
| ✅ **已通电** | 4 屏 Compose 新手引导 | PR #18 已接通；⚠️ 上游致谢 / 赞助尾页残留待 A 审 B7 返工 |
| ✅ **已通电** | `ACTION_GET_CONTENT` 系统安全访问 | 日常导书优先唤起系统文件选择器，`ACTION_OPEN_DOCUMENT` 兜底，目录授权仍 `OpenDocumentTree` |
| 🟦 **上游原本已有** | `ScheduledBackupWorker.kt`、`PdfTextExtractor.kt`、原生 `Markwon`（现为 Markdown 旧链路兜底）、`EpubDocumentTransformer.kt` | 上游既有，原样保留（不接云端解析） |
| 🟨 **Draft · OPEN（暂不合并）** | `foliate-js` 第三引擎备用包（PR #13，`feat/foliate-js-fallback`） | 仅作预案，不进入本轮 M2 发版 |

### 2.2 M2 发版前三审结论（全文见 `docs/audit/`）

| 审稿官 | 审计基线 | 结论 | 关键问题 |
|---|---|---|---|
| **A · Apple HIG** | `ef5a2de` | **BLOCK**（自评 4.0 / 10） | B1–B13（13 项必改）：书架无字大书封被 `folders.isEmpty()` 限制、设置/弹窗/Sheet 仍退回老 M3 控件、阅读器 97–99% 上游代码、升级提示残留、100+ 处硬编码简体中文、UI 自研占比约 11.2%、引导尾页仍是上游致谢页、对比度不足、Dock 无内容可折射、横屏旧 `FloatingTabBar`、过度卡片化、对照 3 张 iOS 参考图差距、热区 <44dp 等 |
| **B · 接线与残留** | `ef5a2de` | **BLOCK**（阻断 6 项 + 建议 9 项） | **B-01** md-engine 快照图片被 `/assets/` 截胡（ZIP / SAF 图片与剪藏离线图 404）；**B-02** `NetworkLogInterceptor` 未挂载；**B-03** `ef5a2de` 单测 2 条失败（`ContinuousScrollReaderTest`）；**B-04** 发版元数据未准备（`versionCode=2` / `0.2.0-m1`、`CHANGELOG` 无 M2 章节）；**B-05** R8 `mapping.txt` 未归档且 `SourceFile,LineNumberTable` 被注释；**B-06** `docs/app-config.json` 404。建议项见 S-01–S-09（含 S-03 账单失实已在本轮修正） |
| **C · 业务逻辑深审** | `ef5a2de` | **BLOCK**（阻断 3 项 + 高风险 7 项 + 建议 8 项） | **C-01** md-engine 目录点击大面积无反应（slug 口径不一致）；**C-02**「更新源内容」后仍显示旧快照；**C-03** 备份/恢复与 WebDAV 漏 `web_bookmarks` 与 Markdown 复选框状态；高风险 C-04–C-10（复选框串位、重复剪藏、Coil 绕过 `SsrfGuard`、跨跳总超时未累计、多选 ZIP 吞文件、单文件 Markdown 授权过期、ZIP 入口误判） |

> 三审针对的是 `ef5a2de`；之后合入的 PR #21（`4826a9d`）只叠加 CI / Detekt 配置 / Macrobenchmark 工作流与 `docs/ci/**`，**不修复任何 A/B/C 问题**。

### 2.3 正在进行（尚未合入 `main`，别写成已完成）

- 🟧 **返工一线 · B+C 暗病清零**（分支 `fix/m2-logic-and-wiring-rescue`，尚未推送 / 开 PR）：B-01–B-06（除 B-04 版本号 / CHANGELOG 留发版收口）、C-01–C-10、S-01 / S-02 / S-07，并补真装配集成测试。
- 🟧 **返工二线 · Apple HIG 深度换血**（分支 `feat/m2-apple-hig-deep-rewrite` · **PR #22 OPEN**，head `a60cdfb`，CI 运行中）：A 审 B1–B13、阅读器外层 Chrome / 面板换血、收藏 Tab 2 列封面卡片、Mochi 控件换掉老 M3、0.5dp 缩进细线、多语言资源化、对比度与热区。
- 🟨 **Draft · PR #13**（`feat/foliate-js-fallback`）：`foliate-js` 第三引擎备用包，暂不合并。

---

## 3. 接手后的精确下一步顺序

1. **收口返工一线 `fix/m2-logic-and-wiring-rescue`**：推分支并开 PR → 盯 `CI`（静态检查 + Detekt + JVM 单测）与 `CodeQL` 双绿 → 按 [`PRE_MERGE_CHECKLIST.md`](../process/PRE_MERGE_CHECKLIST.md) 四项硬查逐项对账（尤其 B-01 注册顺序 / B-02 拦截器真挂载 / C-01 slug 回退 / C-03 备份表）→ Squash Merge。
2. **收口返工二线 PR #22（`feat/m2-apple-hig-deep-rewrite`）**：盯 CI + `MissingTranslation` 全绿 → 对照 A 审 B1–B13 与 3 张 iOS 参考图逐项核验 → Squash Merge。
3. **三审复审**：基于新的 `main` 做针对性复审（至少复核 A 的 B1–B13、B 的 B-01–B-06、C 的 C-01–C-10），全部 PASS 前不发版。
4. **发版收口（尚未完成）**：
   - **B-04**：升 `versionCode` / `versionName`，在 `CHANGELOG.md` 顶部补 M2 章节（与 tag 一致）。
   - **B-05**：确认 `proguard-rules.pro` 已恢复 `-keepattributes SourceFile,LineNumberTable`，`release.yml` 归档 `mapping.txt`。
   - **B-06**：确认 `docs/app-config.json` 已补齐或「检查更新」已优雅降级。
   - 真机（Android 14+ arm64）手测：Markdown ZIP / SAF 文件夹文章图片（B-01）、日志总开关开启后的请求日志（B-02）、设置 → 检查更新（B-06）。
   - 手动 `workflow_dispatch` / tag 触发 `release.yml`，核验签名 APK、`SHA256SUMS.txt`、Release 正文与 `mapping.txt` artifact。
5. **每合入一批 PR，立刻通知文档总管同步** `README.md` §0、`docs/status/**`、`docs/audit/**` 与 `docs/README.md`。

---

## 4. 已拍板铁律与红线（任何接手者必守）

- **UI 框架优先级铁律**：① 首选 **`mochi-compose`**（随稳定版跟进升级）→ ② 次选 **Google Material 3 Expressive（M3E）** → ③ 最后兜底 **`miuix`**。
- **架构铁律**：先逐屏定死全 App UI 骨架，再统一接功能；常用入口（双日志、网页收藏、导入、外观、关于应用）最多 **1–2 点直达**，绝不塞进三层菜单。
- **目标系统与打包策略**：**Android 14+（`minSdk = 34`）** 与 **仅 `arm64-v8a` 单包** 已在 `main` 正式生效（PR #12）；`16 KB` 页对齐 4/4 `.so`。
- **合入前即审核**：每个 PR 点 Merge 前必须逐项对账 **真接线 / 跨模块契约 / 配套（备份·删除·多语言·集成测试）/ Apple HIG 与 0.5dp 细线**——逐项打勾与证据要求见 [`docs/process/PRE_MERGE_CHECKLIST.md`](../process/PRE_MERGE_CHECKLIST.md)；五大角色分工与标准流转见 [`docs/process/TEAM_PLAYBOOK.md`](../process/TEAM_PLAYBOOK.md)。
- **CI/CD 死线**：静态检查全绿（`needs: static-checks`）才放行打包；**只编 `release` APK**，绝不编 debug APK；**绝不向仓库或日志提交任何明文 Secret / Keystore / PAT**。
- **质量三道防线**：写完冷眼逐文件自审（零空 `catch` 吞异常、资源流必关、防 SSRF / Zip Slip）→ GitHub Actions 严格静态检查（Detekt + compose-lints + Lint + 单测 + CodeQL）→ 留存 R8 `mapping.txt` 配合崩溃堆栈定位。
- **合规**：必须保留根目录 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 及第三方字体（霞鹜文楷 SIL OFL 1.1）与开源库声明。**严禁打包苹方（PingFang SC）等闭源字体。**
- **地理边界（写给 AI/协作者）**：**只改文档**时仅可动 `README.md`、`SHUFANG_MODIFICATIONS.md`、`docs/**`（含 `docs/status/**`、`docs/audit/**`、`docs/process/**` 等）；不得碰任何 Kotlin / XML / Gradle / 工作流 / `LICENSE` / `NOTICE*` / `UPSTREAM.md`。
