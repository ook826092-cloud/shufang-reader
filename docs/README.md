# 随身书房 · 开发文档索引（docs/）

> 本目录是「随身书房」Android 原生版的定稿开发文档入口。上游基线 `huangder/Lumi_Books@b9f734a9fd0b0497320144f2b961c2a0efa3fe5d` 自带的上游官网静态站点资源（`index.html`、`fonts/`、`media/`、截图与旧多语言 README 等）已于 2026-12-20 清理移除；本目录仅保留本项目文档。

## 本项目文档（5 份定稿文档 + 本索引）

> **先看真实进度**：仓库目前合并到哪里、哪些模块已通电 / 尚未通电、正在进行哪些 PR，以根目录 [`README.md`](../README.md) §0「真实接线总账单」、[`status/HANDOFF.md`](status/HANDOFF.md) 与 [`status/PARALLEL_BOARD.md`](status/PARALLEL_BOARD.md) 为准（2026-12-20 晚间 GitHub API 核验：PR #1–#10 已合并，PR #11 开放中，最新 Release `v0.2.0-m1`）。

| # | 文档 | 版本 / 日期 | 用途 | 建议阅读顺序 |
|---|---|---|---|---|
| 1 | [`随身书房_Android_完整开发文档_v1.0.md`](随身书房_Android_完整开发文档_v1.0.md) | v1.0 定稿·开工版（2026-12-20） | **主文档**：一页速览、产品定位、调研精华与视觉红线、核心页面规格、Design System 与精确 Token、技术栈与模块架构（基于 Lumi_Books Apache-2.0 合规二改）、Compose × WebView 深度协作、网页迷你应用与安全沙盒专章、图表与加载规范、性能功耗指标、M0–M3 里程碑与验收清单、附录 A–E | 全员必读；先看 §0、§5、§10 |
| 2 | [`随身书房_Android_开发文档_资料索引.md`](随身书房_Android_开发文档_资料索引.md) | v1.0（2026-12-20） | 开工资料索引：上游底座与 `devdocs/` 必读清单、mochi-compose 0.6.6 资料、引擎与库的版本锚点及许可证、已移除（不要引入）清单 | 开工前逐项对照 |
| 3 | [`iOS_顶级阅读器_UI_设计与_Compose_落地档案.md`](iOS_顶级阅读器_UI_设计与_Compose_落地档案.md) | 调研档案（2026-12-20） | 145 张真实截图、45 个 App / 6 大品类 + Apple Books 三代专题；7 条高级感纪律、三套 Design Token、正文 CSS、Compose + WebView 落地蓝图、全部来源与局限说明 | UI / 动效工程师必读 |
| 4 | [`Android_Markdown_渲染方案对比调研_2026.md`](Android_Markdown_渲染方案对比调研_2026.md) | 调研报告（2026-12-20） | 纯原生 / System WebView / 混合双轨三条路线对比；最终推荐栈、性能与包体实测、Apache-2.0 与 AGPL-3.0 许可合规边界、未核实项说明 | Markdown 引擎与前端工程师必读 |
| 5 | [`DEVELOPMENT_PLAN.md`](DEVELOPMENT_PLAN.md) | v1.0 开工版（2026-12-20） | **可执行开发计划**：产品北极星、已锁死 UI/体验铁律（含阅读器浮层防透字死线）、霞鹜文楷字体方案、M0–M3 里程碑与 PR 拆解、CI/CD 死线与待办风险清单 | 全员必读；按周/按 PR 推进 |

### 文档使用约定

- 文档中 `✅` = 一期 MVP 必须交付；`🔶` = 可选 / 二期；`⛔` = 明确不做或禁止。
- 主文档内引用的 `/workspace/...` 路径属于立项时工作区原始资料位置（截图、Web 版样张等），未随仓库分发；对应结论与规格已写入文档正文。
- 上游开发文档（`devdocs/design-spec.md`、`devdocs/reader-fluidity-validation.md`、`devdocs/original-layout-spreads.md`、`devdocs/STARTUP-DIAGNOSTIC.md`、`devdocs/technical-spec.md`、`devdocs/atomic-onboarding.md`）保留在仓库根目录 `devdocs/`，M0 必读。
- 上游多语言说明（`README.dev.*.md`、`README.*.md`）与上游官网静态资源已清理移除；上游 `devdocs/` 技术文档仍保留作 M0 重构参考。本项目当前状态与口径以根目录 [`README.md`](../README.md)、[`UPSTREAM.md`](../UPSTREAM.md) 与 [`SHUFANG_MODIFICATIONS.md`](../SHUFANG_MODIFICATIONS.md) 为准。

## CI/CD 门禁说明（摘要）

- **静态检查门禁**：`.github/workflows/ci.yml` 的 `static-checks` job 负责仓库基线合规校验与 `./gradlew :app:compileReleaseKotlin :app:lintRelease :app:testDebugUnitTest`（release 编译 + Lint 静态检查；JVM 单元测试按上游配置运行 debug 单元测试变体，不产出 APK）；任何 APK 编译 job 必须以 `needs:` 强依赖该门禁。
- **只编译 release APK**：`.github/workflows/release.yml` 仅在手动 `workflow_dispatch` 或推送 `v*` tag 时触发，必须先通过 `ci.yml` 静态检查门禁，且只执行 `./gradlew assembleRelease`，严禁在 GitHub Actions 中构建 debug APK；产物为单一 `arm64-v8a` release APK。
- **签名 Secrets**：`SIGNING_KEYSTORE_BASE64`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`（2026-12-20 已 4/4 配齐）；详见根目录 `README.md` §6。

## 维护规则

- 四份定稿调研/规格文档原样入库，不在仓库里静默改写；如需修订，更新文件名版本号或在 `SHUFANG_MODIFICATIONS.md` 记录变更。`DEVELOPMENT_PLAN.md` 随每个里程碑 PR 更新进度勾选。
- 新增文档请在本索引登记（文档名、日期、用途、读者）。
- 文档、截图与资料不得包含任何密钥、token、口令或签名文件内容。

## UI 定稿与并行协作状态

- [HANDOFF.md](status/HANDOFF.md) — **3 分钟接手总手册**（新开发者/新会话入口，含真实接线总账单）
- [PARALLEL_BOARD.md](status/PARALLEL_BOARD.md) — 多线并行开发总看板（各轨道合入状态 + 进行中工作）
- [UPSTREAM_INVENTORY.md](UPSTREAM_INVENTORY.md) — 上游源码真实地基普查（26 功能域 / 71 个 backdrop 清单 / 防重造轮子查重）
- [MIGRATION_BLUEPRINT.md](MIGRATION_BLUEPRINT.md) — **总装配与 UI 彻底改造施工图（PR 1→7）及实际落地对照**
- [UI_GUIDELINES.md](UI_GUIDELINES.md) — **唯一权威 UI 接入规范**（一页纸版，含 UI 框架优先级 / 架构 / 目标系统三大拍板铁律）
- [ui/UI_DESIGN_SPEC.md](ui/UI_DESIGN_SPEC.md) — 全 App 7 屏高保真视觉定稿与 Compose 标注（含 [shots/](ui/shots/) 7 张高清截图）

## 文档同步纪律

- `README.md` §0、`status/HANDOFF.md`、`status/PARALLEL_BOARD.md` 与 `UI_GUIDELINES.md` 的「进行中 / 已通电」标注随 PR 合入同步更新；**未合入 `main` 的工作绝不写作已完成**。
- 纯文档提交命中 `ci.yml` 的 `paths-ignore`（`docs/**`、`README.md`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`、`CHANGELOG.md`），不会触发代码 CI。
