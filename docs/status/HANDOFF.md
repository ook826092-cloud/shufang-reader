# 随身书房（Shufang Reader）· 3 分钟接手总手册（HANDOFF）

> 更新时间：2026-12-20 晚间 (Asia/Shanghai) · 已用 GitHub API 核验 PR / Release / 分支
> 仓库：`https://github.com/ook826092-cloud/shufang-reader`（公开 · Apache-2.0 · 合规二改自 `huangder/Lumi_Books` commit `b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`）
> 应用 ID：`app.shufang.reader` · 应用名：随身书房 / Shufang Reader
> 当前 `main` HEAD：`6200f31`（PR #10 图标合入）；最新 Release：`v0.2.0-m1`

---

## 1. 先读这几份核心文件

| 顺序 | 文件（仓库内路径） | 作用 |
|---|---|---|
| 1 | [`README.md`](../../README.md) | 首页：一分钟看懂的真实进度、**真实接线总账单**、已拍板铁律 |
| 2 | [`docs/status/PARALLEL_BOARD.md`](PARALLEL_BOARD.md) | 多线并行总看板：各轨道合入状态与进行中工作 |
| 3 | [`docs/UI_GUIDELINES.md`](../UI_GUIDELINES.md) | **唯一权威 UI 接入规范**（UI 框架优先级 / 架构铁律 / 目标系统与打包策略） |
| 4 | [`docs/ui/UI_DESIGN_SPEC.md`](../ui/UI_DESIGN_SPEC.md)（+ `docs/ui/shots/01..07.png`） | 全 App 7 屏高保真视觉定稿与 Compose 落地标注 |
| 5 | [`docs/DEVELOPMENT_PLAN.md`](../DEVELOPMENT_PLAN.md) · [`docs/MIGRATION_BLUEPRINT.md`](../MIGRATION_BLUEPRINT.md) | M0–M3 里程碑；PR 1→7 施工图与实际落地对照 |

---

## 2. 当前真实进度（一句话看懂）

**已合入 `main`（PR #1–#10 全部 MERGED）**：

- ✅ **PR #1–#6**：`md-engine` 离线 Markdown 渲染核、双日志诊断中心、OG 网页收藏 + 必应轻搜、网页剪藏、M1 核心 UI 组件（`mochi-compose 0.6.6`）、顶配静态检查（CodeQL 等）入库。
- ✅ **PR #7**：M1 核心 UI 接线（`ShufangTheme`、`MochiTabBar` 搜索布局底栏、2 列无字精装书架、主页核心卡片、`ACTION_GET_CONTENT`、双日志挂载与入口、阅读器浮层防透字）。
- ✅ **PR #8**：地毯式清理上游残留 + 合并唯一 `SsrfGuard` + `println` 清理 + `EpubDocumentTransformer` 加固 + CodeQL 修复 + 卷曲显示名改「仿真」。
- ✅ **PR #9**：内部包名原子切换 `com.huangder.lumibooks` → **`app.shufang.reader`**（1,646 个 Kotlin 文件）。
- ✅ **PR #10**：深靛光学磨砂书全套桌面图标（自适应 + 单色）与浅/深启动页。

**正式 Release**：`v0.1.0-m0`、`v0.2.0-m1`（Latest）。`v0.2.0-m1` 构建提交 `2b2bcc3` 早于 PR #9/#10，**尚未包含纯血包名与新图标**。

### 2.1 真实接线总账单（绝不虚标）

| 类别 | 项目 | 真实状态 |
|---|---|---|
| ✅ **已通电** | 纯血包名 `app.shufang.reader` | PR #9 已合入，旧源码包零残留 |
| ✅ **已通电** | 深靛图标 / 启动页 | PR #10 已合入（个别资源文件名仍沿用 `ic_launcher_lumi2*`，仅内部文件名） |
| ✅ **已通电** | 双日志诊断中心 | 启动链已挂载 `ShufangLogCenter`；反馈页 + 设置搜索可直达；**设置主列表直达行待 PR #11 合入** |
| ✅ **已通电** | `ACTION_GET_CONTENT` 系统安全访问 | 日常导书优先唤起系统文件选择器，`ACTION_OPEN_DOCUMENT` 兜底，目录授权仍 `OpenDocumentTree` |
| 🟦 **上游原本已有** | 定时自动备份 `ScheduledBackupWorker.kt` | 上游既有，原样保留 |
| 🟦 **上游原本已有** | 本地 PDF 提字重排底座 `PdfTextExtractor.kt` | 上游既有，原样保留 |
| 🟦 **上游原本已有** | 原生 `Markwon` Markdown 阅读器 | 上游既有；当前 `main` 的 Markdown 阅读仍走它 |
| 🟦 **上游原本已有** | EPUB 双轨引擎 `EpubDocumentTransformer.kt` | 上游既有（PR #8 仅 +9 行安全加固） |
| 🟨 **已入库但尚未通电** | `md-engine`（`app/src/main/assets/md_engine/`） | 主仓 Kotlin 代码尚未引用 |
| 🟨 **已入库但尚未通电** | `og-cards`（`shufang/feature/webbookmark/`） | 未接路由 / 入口 |
| 🟨 **已入库但尚未通电** | `web-clipper`（`shufang/feature/webclipper/`） | 未接入口 |
| 🟨 **已入库但尚未通电** | `MochiBrowserSheet` 外链内开 | 依赖与组件可用，主仓尚未接入调用 |

### 2.2 正在进行（尚未合入 `main`，别写成已完成）

- 🟧 **视觉急救 · PR #11（OPEN，分支 `fix/m1-visual-rescue`）**：真玻璃 `MochiTabBar`（`mochiGlassMaterials` + `rememberMochiBackdrop`）+ 冷灰白默认主题换血（默认强调色改 Apple 蓝 `#007AFF`、窗口底色 `#F2F2F7`、清暖色光晕）+ 删空 `lumi` 文件夹 + 升级后不再自动弹「已更新」欢迎页 + Apple 风「关于应用」页 + 设置主列表直达双日志诊断中心。
- 🟧 **大瘦身 · PR #12（OPEN，分支 `chore/m2-deep-slim-and-minsdk33`）**：砍 `Lumi Space`、删旧吉祥物与贴纸资源、删除远程公告 / 公告历史 / 运营弹窗体系、`minSdk = 34`（Android 14+）并清理 134 处旧 SDK 兼容判断、仅编译 `arm64-v8a` 单包（`release.yml` 同步只认单个 arm64-v8a APK）；已推送并开非 Draft PR，CI 双绿后合入。
- 🟧 **全仓 UI 逐屏审计与重构蓝图**：只读调研，先定死全 App 导航与每一屏设计，再统一接功能。

---

## 3. 接手后的精确下一步顺序

1. **审阅并处理 PR #11（视觉急救）**：CI 通过后合入 `main`；核对「设置主列表直达双日志」「关于应用」页与真玻璃底栏。
2. **审阅并处理 PR #12（大瘦身，`chore/m2-deep-slim-and-minsdk33`）**：等待 CI `静态检查与合规基线` + `JVM 单元测试` 双绿 → 合入后 `minSdk = 34`、`arm64-v8a` 单包与移除 Lumi Space / 远程公告正式生效（同步更新 README / UI_GUIDELINES 的状态标注）。
3. **等待全仓 UI 逐屏审计蓝图定稿**：以它为唯一依据统一接线，按序接通已入库模块：
   1. `md-engine` 离线 Markdown 渲染核 → Markdown 阅读
   2. `og-cards` OG 网页收藏 + 必应轻搜
   3. `web-clipper` 网页剪藏
   4. `MochiBrowserSheet` 外链内开
4. **每合一块**：自审 → `ci.yml` 全绿 → 阶段收口时触发 `release.yml` 出签名 APK，并同步更新 `README.md` §0 与 `docs/status/**`。

---

## 4. 已拍板铁律与红线（任何接手者必守）

- **UI 框架优先级铁律**：① 首选 **`mochi-compose`**（随稳定版跟进升级）→ ② 次选 **Google Material 3 Expressive（M3E）** → ③ 最后兜底 **`miuix`**。
- **架构铁律**：先逐屏定死全 App UI 骨架，再统一接功能；常用入口（双日志、网页收藏、导入、外观、关于应用）最多 **1–2 点直达**，绝不塞进三层菜单。
- **目标系统与打包策略**：向 **Android 14+（`minSdk = 34`）** 与 **仅 `arm64-v8a` 单包** 收口（`chore/m2-deep-slim-and-minsdk33` 合入后正式生效）。
- **CI/CD 死线**：静态检查全绿（`needs: static-checks`）才放行打包；**只编 `release` APK**，绝不编 debug APK；**绝不向仓库或日志提交任何明文 Secret / Keystore / PAT**。
- **质量三道防线**：写完冷眼逐文件自审（零空 `catch` 吞异常、资源流必关、防 SSRF / Zip Slip）→ GitHub Actions 严格静态检查 → 留存 R8 `mapping.txt` 配合崩溃堆栈定位。
- **合规**：必须保留根目录 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 及第三方字体（霞鹜文楷 SIL OFL 1.1）与开源库声明。**严禁打包苹方（PingFang SC）等闭源字体。**
- **地理边界（写给 AI/协作者）**：**只改文档**时仅可动 `README.md`、`SHUFANG_MODIFICATIONS.md`、`docs/README.md`、`docs/status/**`、`docs/UI_GUIDELINES.md`、`docs/MIGRATION_BLUEPRINT.md`；不得碰任何 Kotlin / XML / Gradle / 工作流 / `LICENSE` / `NOTICE*` / `UPSTREAM.md`。
