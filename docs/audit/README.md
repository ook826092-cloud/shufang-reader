# 随身书房 · 发版前独立审计归档（docs/audit/）

> 本目录归档独立审稿官在 **M2 发版前** 出具的只读审计报告（原文完整入库，未改一字）。
> 三份报告均由不参与编码的独立审稿角色完成，审计基线为 `origin/main` @ **`ef5a2de`**（PR #20 合入后、PR #21 之前的提交，2026-12-21）。
> 之后合入的 PR #21（`4826a9d`）只改了 CI / Detekt 配置 / Macrobenchmark 工作流与 `docs/ci/**`；**三审指出的代码与产品问题仍以原报告为准，统一进入双线返工清单**。
> 当前真实状态与返工进度见 [`README.md`](../../README.md) §0、[`docs/status/HANDOFF.md`](../status/HANDOFF.md) 与 [`docs/status/PARALLEL_BOARD.md`](../status/PARALLEL_BOARD.md)。

## 三审总览

| 审稿官 | 报告（原文归档） | 结论 | 阻断 / 高风险 / 建议 | 核心问题 |
|---|---|---|---|---|
| **A · Apple HIG 全屏挑刺** | [`M2_PRE_RELEASE_AUDIT_A_HIG.md`](M2_PRE_RELEASE_AUDIT_A_HIG.md) | **BLOCK（不可发 M2）**；自评「像不像原生 iPhone / Swift 应用」**4.0 / 10** | 必改 **B1–B13**（13 项） | 书架默认无字大书封被 `folders.isEmpty()` 限制；设置/弹窗/底部 Sheet 仍回退老 M3 控件；阅读器与阅读设置 97–99% 仍是上游代码；升级提示残留；M2 新页面 100+ 处硬编码简体中文；UI 层自研/重构占比实测约 11.2%（宽松 20.5%）；引导尾页仍是上游致谢/赞助页；关键小字对比度不达 WCAG AA；Dock 无内容可折射；横屏/平板仍是旧 `FloatingTabBar`；过度卡片化列表；对照 3 张 iOS 参考图尚有差距；热区 <44dp 等 1dp 级挑刺 |
| **B · 接线与残留核验** | [`M2_PRE_RELEASE_AUDIT_B_WIRING.md`](M2_PRE_RELEASE_AUDIT_B_WIRING.md) | **BLOCK（不可发 M2）** | 阻断 **6 项**（B-01–B-06）<br>顺手修建议 9 项（S-01–S-09） | **B-01** md-engine 快照图片被 `/assets/` 通用处理器截胡（真机图片四模式之 2/3 与剪藏离线图 404）；**B-02** `NetworkLogInterceptor` 未挂到任何 `OkHttpClient`，「请求日志」通道空壳；**B-03** `ef5a2de` 单元测试 2 条失败（`ContinuousScrollReaderTest`）；**B-04** 发版元数据未准备（`versionCode=2` / `versionName=0.2.0-m1`、`CHANGELOG.md` 无 M2 章节）；**B-05** R8 `mapping.txt` 未归档且 `SourceFile,LineNumberTable` 被注释；**B-06** `docs/app-config.json` 404（「检查更新」永远报网络错误、远程字体配置失效） |
| **C · 业务逻辑与运行时暗病深审** | [`M2_PRE_RELEASE_AUDIT_C_LOGIC.md`](M2_PRE_RELEASE_AUDIT_C_LOGIC.md) | **BLOCK（不可发 M2）** | 阻断 **3 项**（C-01–C-03）<br>高风险 **7 项**（C-04–C-10）<br>建议加固 8 项（C-11–C-18） | **C-01** md-engine 目录点击大面积无反应（parser slug ≠ engine slug，`headingIndex` 回退是死代码）；**C-02** Markdown「更新源内容」确认后仍显示旧快照；**C-03** 备份/恢复与 WebDAV 状态同步完全漏掉 `web_bookmarks`（收藏 Tab）与 Markdown 复选框状态；高风险涵盖复选框串位、重复剪藏、收藏卡片 Coil 绕过 `SsrfGuard`、跨跳总超时未累计、多选 ZIP 导入吞文件、单文件 Markdown 授权过期、ZIP 入口路径误判等 |

## 三审之后的状态（2026-12-21 下午）

- **当前 `main` HEAD**：`4826a9d`（PR #21 合入）。它只叠加 CI 门禁与文档，**不修复**上述 A/B/C 问题。
- **正在返工的两条线**（详见 [`docs/status/PARALLEL_BOARD.md`](../status/PARALLEL_BOARD.md)）：
  1. `fix/m2-logic-and-wiring-rescue` —— 一线：B-01–B-06（除 B-04 版本号/CHANGELOG 留给发版收口）、C-01–C-10、S-01 / S-02 / S-07 清零与真装配集成测试。
  2. `feat/m2-apple-hig-deep-rewrite`（**PR #22 OPEN**）—— 二线：A 审 B1–B13 深度换血（Apple HIG / Mochi 控件 / 2 列收藏卡片 / 0.5dp 细线 / 多语言资源化）。
- **发版收口仍未做**：B-04 版本号与 `CHANGELOG.md` M2 章节、B-05 `mapping.txt` 归档验证、三审复审 PASS、真机手测记录，全部完成前**不得触发 `release.yml`，不得称 M2 已发布**；最新 Release 仍为 `v0.2.0-m1`。

## 归档约定

- 本目录只收录**独立审计原始报告**；修复进展与新发现写在 `docs/status/**` 或新的审计报告里，**不回改历史报告**。
- 后续复审（A2 / B2 / C2）沿用 `M2_PRE_RELEASE_AUDIT_<审稿官>_<主题>.md` 命名并在本索引登记。
