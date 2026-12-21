# 随身书房 · 独立审计与复审索引

本目录归档所有只读独立审计与复审报告，方便随时追溯缺陷来源与清零状态。

## 第二轮：M2 发版前独立复审（2026-12-21 晚 · 基线 `7045455`）

| 报告 | 维度 | 结论 | 对应 Issue |
| --- | --- | --- | --- |
| [`M2_RE_AUDIT_A_HIG.md`](./M2_RE_AUDIT_A_HIG.md) | Apple HIG / SwiftUI / 自研占比 | **5.2 / 10**（计入 PR #53：`5.6 / 10`）· **BLOCK**（门禁 ≥ 9.0） | [#27](https://github.com/ook826092-cloud/shufang-reader/issues/27) |
| [`M2_RE_AUDIT_B_WIRING.md`](./M2_RE_AUDIT_B_WIRING.md) | 真接线 / 构建 / 发版配置 | **代码 PASS**（零未修代码阻断；`main` CI 429 重跑后全绿；B-04 待最终发版时升） | [#28](https://github.com/ook826092-cloud/shufang-reader/issues/28) |
| [`M2_RE_AUDIT_C_LOGIC.md`](./M2_RE_AUDIT_C_LOGIC.md) | 业务逻辑与运行时暗病 | C-01–C-10 全修 ✅；新发现 N-01/02/03 → **已由 PR #54 清零并合入 `main`（`4472285`）** | [#29](https://github.com/ook826092-cloud/shufang-reader/issues/29) |

## 第一轮：M2 发版前独立三审（2026-12-21 午 · 基线 `ef5a2de`）

| 报告 | 维度 | 结论 |
| --- | --- | --- |
| [`M2_PRE_RELEASE_AUDIT_A_HIG.md`](./M2_PRE_RELEASE_AUDIT_A_HIG.md) | Apple HIG / SwiftUI | 4.0 / 10 · BLOCK |
| [`M2_PRE_RELEASE_AUDIT_B_WIRING.md`](./M2_PRE_RELEASE_AUDIT_B_WIRING.md) | 真接线 / 构建 / 发版配置 | BLOCK（6 项阻断） |
| [`M2_PRE_RELEASE_AUDIT_C_LOGIC.md`](./M2_PRE_RELEASE_AUDIT_C_LOGIC.md) | 业务逻辑与运行时暗病 | BLOCK（3 阻断 + 7 高风险） |
