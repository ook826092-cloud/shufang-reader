# 并行开发总看板

> 最后同步：2026-12-21 20:22 CST · 当前 `main`：`4472285`（**已暂停 M2 中间发版，专注狠删冗余 + UI 全量重写冲 ≥ 9.0 / 自研 ≥ 50%–60% → 80%+**）

## 已合入 `main`（关键里程碑）

| PR | 内容 | 结果 |
| --- | --- | --- |
| #10–#12 | 深靛图标 + 启动页、玻璃底栏急救、大瘦身（-17,733 行，`minSdk=34`，单 `arm64-v8a`） | ✅ 已合入 |
| #14–#16 | 4 Tab + 收藏/剪藏/统计、`md-engine` + `FB2`、日志脱敏双开关与拆瘦 | ✅ 已合入 |
| #17–#21 | 全仓清尾（-14,241 行）、UI 精磨与 4 屏引导、`AboutLibraries 15.3.0`、`Kotlin 2.4.21` 全量依赖硬升、`Detekt + compose-lints` | ✅ 已合入 |
| #22–#25 / #49 / #51 / #52 | Apple HIG 首轮换血、B+C 修复、4 分片并行单测、Build Cache 全仓打通（热跑 `2m24s`）、中文 Issue 模板 | ✅ 已合入 |
| #53 | UI 收尾（Toast `129 → 2`、`Toc/Notes/Search` 切 `MochiSheet`、`TtsPlayerPanel` 极简卡、34 硬编码×8 语） | ✅ 已合入（`f782653`） |
| #54 | 复审 C 清零（`N-01` 喜欢红心落库 `Migration 35→36`、`N-02` 墓碑防复活、`N-03` `taskStates` 重映射、R-02/R-03） | ✅ 已合入（`4472285`） |

## 当前 4 路并发进行中

| 轨道 | PR / 分支 | 范围 | 对应 Issue |
| --- | --- | --- | --- |
| 📚 书架层真重写 | PR #55（`feat/m2-rewrite-bookshelf-apple-hig`） | 唯一无字大书封 + 纯白 `0.5dp` 细线列表/搜索 + Apple HIG 顶栏 | #27 |
| 🩹 P0 基础硬伤 | PR #56（`feat/m2-p0-b4-b10-b9-b5-clean`） | 砍 B4 升级残留、修 B10 横屏、B9 Dock 下滚动、B5/B8、删 4 死导航文件 | #27 |
| 📖 阅读器核心大重写 | PR #57（`feat/m2-rewrite-reader-sheets-apple-hig`） | 狠删 `ThemeSettingsSheet`（5,219 行 `Aa`）冗余 + 5 辅助抽屉换装 + `已复制` Toast | #27 |
| 🧹 提前开 M2.5 清债 | `chore/m25-debt-cleanup-wave1` | 删废弃 `macrobenchmark.yml`、修抖动单测、狠砍 `lint/detekt-baseline` 存量条目 | #30 / #31 |

## 下一波排队（槽位空出即补）

1. `ui/reader/` 主屏 HUD + `RasterReaderScreen`（5.2k 行）大重写
2. `ui/settings/` 二级页大重写（`SettingsDetailScreens.kt` 3.1k 行拍平 `0.5dp` 细线）
3. 残余裸 M3 + `LiquidGlassButton/Surface` + 33 处 `shadow(` + 按压反馈清零
4. 笔记 / 批注 / Apple Books 精装书详情页重写
5. 复审 A 再次打分（硬门禁 **≥ 9.0 / 10** 且 **UI 自研占比冲 50%–60% → 80%+**）
