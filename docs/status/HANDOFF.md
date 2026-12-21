# 项目交接单（HANDOFF）

> 最后更新：2026-12-21 20:22 CST · `main` HEAD：`4472285c1df144a858c9b113004085e85c64995b`

## 当前状态一句话

- **功能与暗病层**：`M2` 全部核心功能与复审 **B / C** 代码阻断已清零合入 `main`（含 `PR #54` `Migration 35→36`）。
- **UI 与发版决策**：复审 A（`7045455`）实测 **5.2 / 10**（计入 PR #53 为 `5.6 / 10`）、`ui/` 诚实自研占比 **`11.1%`**。按用户拍板：**放弃本轮 M2 发版、不编 Release APK**；采用 **「先狠删废弃冗余，再真重写干净的 Apple HIG / `mochi-compose` 实现」** 策略，目标 **自研及格线 50%–60%、终极目标 80%+、复审 A ≥ 9.0 / 10** 后再一次性发包。

## 现行铁律

1. **三层复用、一层重写**：底层渲染核 / 数据解析 / `ViewModel` 状态逻辑继续复用上游；`ui/` 展示层大胆删除冗余并全面重写。
2. **UI 框架优先级**：`mochi-compose` → Google M3E → `miuix` 兜底；视觉严格对标 Apple HIG / SwiftUI（纯冷白 + `#F2F2F7` + 纯白通底左缩进 `0.5dp` 细线 `#E5E5EA` + 44dp 热区）。
3. **CI 提速纪律**：后台小内存容器不抢跑 Gradle 全量编译；轻量检查后直接 push 开 PR，交给 GitHub 免费 4 核 16 GB 虚拟机跑 **4 分片单测 + Build Cache**（热跑 `2m24s`）。
4. **文档同步**：每轮合并/审计后实时更新 `docs/status/` 与 `docs/audit/`（命中 `paths-ignore`，零打扰 CI）。
5. **版本顺排**：待 UI ≥ 9.0 发 `v0.3.0-m2`（`versionCode = 3`）→ `v0.3.5-m2.5` 清债 → 跳过 `0.4.0` → `v0.5.0-m3`（详情页 / `hyphen` 原生编辑器 / 章节缩略图网格 / 6 维性能面板）。

## 活跃分支与跟踪

- 看板总入口：[`docs/status/PARALLEL_BOARD.md`](./PARALLEL_BOARD.md)
- 审计索引：[`docs/audit/README.md`](../audit/README.md)
- GitHub Issues：`#27`（复审 A）、`#28`（复审 B）、`#29`（复审 C 已清零）、`#30/#31`（M2.5 清债）
- 备选核：Draft PR `#13`（`foliate-js` 313 KiB 备用核，静置待命，暂不合入）
