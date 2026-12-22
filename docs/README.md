# 随身书房 · 开发文档索引（docs/）

> 本目录是「随身书房」Android 原生版的定稿开发文档入口。上游基线 `huangder/Lumi_Books@b9f734a9fd0b0497320144f2b961c2a0efa3fe5d` 自带的上游官网静态站点资源（`index.html`、`fonts/`、`media/`、截图与旧多语言 README 等）已于 2026-12-20 清理移除；本目录仅保留本项目文档。

## 本项目文档（定稿文档 + 索引 + 审计 / 流程）

> **先看真实进度**：仓库目前合并到哪里、哪些模块已通电、三审结论与正在进行的返工线，以根目录 [`README.md`](../README.md) §0「真实接线总账单」、[`status/HANDOFF.md`](status/HANDOFF.md) 与 [`status/PARALLEL_BOARD.md`](status/PARALLEL_BOARD.md) 为准（2026-12-21 下午核验：`main` @ **`4826a9d`**，PR #1–#21 已合并；**M2 发版前三审 BLOCK 返工中**，双线返工进行，最新 Release 仍为 `v0.2.0-m1`）。

| # | 文档 | 版本 / 日期 | 用途 | 建议阅读顺序 |
|---|---|---|---|---|
| 1 | [`随身书房_Android_完整开发文档_v1.0.md`](随身书房_Android_完整开发文档_v1.0.md) | v1.0 定稿·开工版（2026-12-20） | **主文档**：一页速览、产品定位、调研精华与视觉红线、核心页面规格、Design System 与精确 Token、技术栈与模块架构（基于 Lumi_Books Apache-2.0 合规二改）、Compose × WebView 深度协作、网页迷你应用与安全沙盒专章、图表与加载规范、性能功耗指标、M0–M3 里程碑与验收清单、附录 A–E | 全员必读；先看 §0、§5、§10 |
| 2 | [`随身书房_Android_开发文档_资料索引.md`](随身书房_Android_开发文档_资料索引.md) | v1.0（2026-12-20） | 开工资料索引：上游底座与 `devdocs/` 必读清单、mochi-compose 0.6.6 资料、引擎与库的版本锚点及许可证、已移除（不要引入）清单 | 开工前逐项对照 |
| 3 | [`iOS_顶级阅读器_UI_设计与_Compose_落地档案.md`](iOS_顶级阅读器_UI_设计与_Compose_落地档案.md) | 调研档案（2026-12-20） | 145 张真实截图、45 个 App / 6 大品类 + Apple Books 三代专题；7 条高级感纪律、三套 Design Token、正文 CSS、Compose + WebView 落地蓝图、全部来源与局限说明 | UI / 动效工程师必读 |
| 4 | [`Android_Markdown_渲染方案对比调研_2026.md`](Android_Markdown_渲染方案对比调研_2026.md) | 调研报告（2026-12-20） | 纯原生 / System WebView / 混合双轨三条路线对比；最终推荐栈、性能与包体实测、Apache-2.0 与 AGPL-3.0 许可合规边界、未核实项说明 | Markdown 引擎与前端工程师必读 |
| 5 | [`DEVELOPMENT_PLAN.md`](DEVELOPMENT_PLAN.md) | v1.0 开工版（2026-12-20） | **可执行开发计划**：产品北极星、已锁死 UI/体验铁律（含阅读器浮层防透字死线）、霞鹜文楷字体方案、M0–M3 里程碑与 PR 拆解、CI/CD 死线与待办风险清单 | 全员必读；按周/按 PR 推进 |
| 6 | [`audit/README.md`](audit/README.md) | 三审归档索引（2026-12-21） | **M2 发版前三审原文归档**：A（Apple HIG 4.0/10 **BLOCK**，B1–B13）、B（接线与残留 **BLOCK**，B-01–B-06 + S-01–S-09）、C（业务逻辑 **BLOCK**，C-01–C-03 + 7 高风险 + 8 建议） | 返工前逐份对照 |
| 7 | [`process/TEAM_PLAYBOOK.md`](process/TEAM_PLAYBOOK.md) | 协作手册（2026-12-21） | **开发团队协作手册**：五大角色与硬边界、标准开发流转闭环、各岗位「一次做对」硬底线 | 全员必读 |
| 8 | [`process/PRE_MERGE_CHECKLIST.md`](process/PRE_MERGE_CHECKLIST.md) | 合入前硬规范（2026-12-21） | **合入前四项硬查**打勾执行版（真接线 / 跨模块契约 / 配套齐全 / Apple HIG 与 0.5dp 细线）与打回处理 | 每次 PR 点 Merge 前必勾 |

### 文档使用约定

- 文档中 `✅` = 一期 MVP 必须交付；`🔶` = 可选 / 二期；`⛔` = 明确不做或禁止。
- 主文档内引用的 `/workspace/...` 路径属于立项时工作区原始资料位置（截图、Web 版样张等），未随仓库分发；对应结论与规格已写入文档正文。
- 上游开发文档（`devdocs/design-spec.md`、`devdocs/reader-fluidity-validation.md`、`devdocs/original-layout-spreads.md`、`devdocs/STARTUP-DIAGNOSTIC.md`、`devdocs/technical-spec.md`、`devdocs/atomic-onboarding.md`）保留在仓库根目录 `devdocs/`，M0 必读。
- 上游多语言说明（`README.dev.*.md`、`README.*.md`）与上游官网静态资源已清理移除；上游 `devdocs/` 技术文档仍保留作 M0 重构参考。
- **资源语言口径（2026-12-21 起）**：全仓为纯简体中文单语，唯一权威字符串文件是 `app/src/main/res/values/strings.xml`；全部外语 `values-*` 目录（en / ja / ko / zh-rCN / zh-rHK / zh-rMO / zh-rTW）、多语言 README 与设置页语言切换入口均已删除，不再新增任何多语言资源。本项目当前状态与口径以根目录 [`README.md`](../README.md)、[`UPSTREAM.md`](../UPSTREAM.md) 与 [`SHUFANG_MODIFICATIONS.md`](../SHUFANG_MODIFICATIONS.md) 为准。

## CI/CD 门禁说明（摘要，2026-12-21 起）

- **静态检查与质量三道门禁**（`.github/workflows/ci.yml`）：
  - `static-checks`（静态检查与合规基线）：`check-baseline.sh` + `./gradlew :app:compileReleaseKotlin :app:lintRelease --build-cache`（release 编译 + Lint；**Slack compose-lints 1.6.1** 随 `lintRelease` 生效，`warningsAsErrors = true` + `app/lint-baseline.xml` 冻结存量，新增即阻断）。
  - `detekt`（Detekt 静态质量门禁）：`./gradlew :app:detekt --build-cache`（**Detekt 1.23.8**，`config/detekt/detekt-baseline.xml` 冻结存量 8,597 条，新增即阻断）。
  - `unit-tests`（JVM 单元测试，4 分片并行）：matrix 4 台 runner 分片运行 `./gradlew :app:testDebugUnitTest --tests <分片测试类> ... --build-cache`（3,400+ 用例，不产出 APK）；分片表由 `.github/scripts/shard-unit-tests.py` 确定性生成，全部分片通过才算通过。
  - 缓存策略：Gradle 依赖缓存全 job 共用 `gradle-deps-*` 只读 key（仅 `static-checks` 写入）；Gradle Build Cache（`--build-cache`）按构建输入内容哈希 + job 类别存取（`bcache-*`，每类单一写入者），输入变化即失效重算，失败任务不入缓存；所有检查项与门禁语义保持 100% 不变。
- **CodeQL**（`.github/workflows/codeql.yml`）：`java-kotlin` + `javascript-typescript`，`security-extended`，每周一定时全量扫。
- **Macrobenchmark**：云端模拟器工作流已取消并删除，仅保留真机基准流程，详见 [`ci/TOP_TIER_STATIC_CHECKS.md`](ci/TOP_TIER_STATIC_CHECKS.md)。
- **只编译 release APK**：`.github/workflows/release.yml` 仅在手动 `workflow_dispatch` 或推送 `v*` tag 时触发，必须先通过 `ci.yml` 全部门禁（`needs: static-checks`），且只执行 `./gradlew :app:assembleRelease`，严禁在 GitHub Actions 中构建 debug APK；产物为单一 `arm64-v8a` release APK。
- **签名 Secrets**：`SIGNING_KEYSTORE_BASE64`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`（2026-12-20 已 4/4 配齐）；详见根目录 `README.md` §6。

## 维护规则

- 四份定稿调研/规格文档原样入库，不在仓库里静默改写；如需修订，更新文件名版本号或在 `SHUFANG_MODIFICATIONS.md` 记录变更。`DEVELOPMENT_PLAN.md` 随每个里程碑 PR 更新进度勾选。
- 新增文档请在本索引登记（文档名、日期、用途、读者）。
- 文档、截图与资料不得包含任何密钥、token、口令或签名文件内容。
- `audit/**` 归档独立审计原始报告，不回改历史报告；修复进度写入 `status/**` 或新的复审报告。

## UI 定稿、状态与流程入口

- [HANDOFF.md](status/HANDOFF.md) — **3 分钟接手总手册**（新开发者 / 新会话入口，含真实接线总账单、三审结论、双线返工与下一步）
- [PARALLEL_BOARD.md](status/PARALLEL_BOARD.md) — 多线并行开发总看板（各轨道合入 / 通电状态 + 进行中工作）
- [audit/README.md](audit/README.md) — M2 发版前三审原文归档索引（A / B / C）
- [process/TEAM_PLAYBOOK.md](process/TEAM_PLAYBOOK.md) — 开发团队协作手册（五大角色 / 标准流转 / 硬底线）
- [process/PRE_MERGE_CHECKLIST.md](process/PRE_MERGE_CHECKLIST.md) — 合入前四项硬查（打勾执行版）
- [UPSTREAM_INVENTORY.md](UPSTREAM_INVENTORY.md) — 上游源码真实地基普查（26 功能域 / 71 个 backdrop 清单 / 防重造轮子查重）
- [MIGRATION_BLUEPRINT.md](MIGRATION_BLUEPRINT.md) — **总装配与 UI 彻底改造施工图（PR 1→7）及实际落地对照**
- [UI_GUIDELINES.md](UI_GUIDELINES.md) — **唯一权威 UI 接入规范**（一页纸版，含 UI 框架优先级 / 架构 / 目标系统三大拍板铁律）
- [ui/UI_DESIGN_SPEC.md](ui/UI_DESIGN_SPEC.md) — 全 App 7 屏高保真视觉定稿与 Compose 标注（含 [shots/](ui/shots/) 7 张高清截图）
- [全仓品牌与小尾巴清扫账单.md](全仓品牌与小尾巴清扫账单.md) — PR #17 全仓清尾账本（2026-12-21 已按 B 审 S-03 修正 3 个暂缓符号引用范围）

## 文档同步纪律

- `README.md` §0、`status/HANDOFF.md`、`status/PARALLEL_BOARD.md` 与 `UI_GUIDELINES.md` 的「进行中 / 已通电」标注随 PR 合入同步更新；**未合入 `main` 的工作绝不写作已完成**。
- 纯文档提交命中 `ci.yml` 的 `paths-ignore`（`docs/**`、`README.md`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`、`CHANGELOG.md`），不会触发代码 CI。
