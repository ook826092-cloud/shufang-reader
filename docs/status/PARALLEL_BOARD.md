# 随身书房 · 多线并行开发总看板

> 更新时间：2026-12-20 晚间 (Asia/Shanghai) · 已用 GitHub API 核验 PR / Release / 分支
> 原则：**要最优，不要最薄** · 零文件冲突并行 · 自审 → 严格静态检查门禁 → 仅编 `release` APK · **任何开发者打开本看板 + `HANDOFF.md` 3 分钟即可无缝接手**

---

## 一、轨道状态总表（哪些已合入、哪些已通电）

| 轨道 | 原负责模块 | 落地 PR | 合入状态 | 接线状态（坦诚口径） |
|---|---|---|---|---|
| **轨道 A** | M0 基线收尾：清理 MinerU、接入 `mochi-compose`、`ShufangTheme`、签名与 CI/CD | PR #6（顶配静态检查）、PR #8（深度清理）、PR #9（包名原子切换）、PR #10（图标/启动页） | ✅ 已合入 `main`；已发 Release `v0.1.0-m0`、`v0.2.0-m1` | ✅ 已生效（`main`） |
| **轨道 B** | OG 网页收藏卡片 + 必应轻搜（`shufang/feature/webbookmark/`） | PR #3 | ✅ 已合入 `main` | 🟨 **已入库，尚未通电**（未接入口） |
| **轨道 C** | 双日志诊断中心 + 三格式脱敏导出（`shufang/feature/diagnostics/`） | PR #2 | ✅ 已合入 `main` | ✅ 启动已挂载，反馈页 / 设置搜索可直达；**设置主列表直达行待 PR #11** |
| **轨道 D** | 离线 Markdown 渲染核 + 防深渊空间锚点（`app/src/main/assets/md_engine/`） | PR #1 | ✅ 已合入 `main` | 🟨 **已入库，尚未通电**（主仓 Kotlin 未引用；当前 Markdown 阅读仍走上游 Markwon） |
| **轨道 E** | 全 App 7 屏高保真 UI 定稿 + 标注（`docs/ui/UI_DESIGN_SPEC.md` + `docs/ui/shots/01..07.png`） | 文档入库 | ✅ 已入库 | 作为 UI 唯一视觉基准 |
| **轨道 F** | 网页剪藏（`shufang/feature/webclipper/`） | PR #4 | ✅ 已合入 `main` | 🟨 **已入库，尚未通电**（未接入口） |
| **轨道 G** | M1 核心原生 UI 组件（`ShufangTheme`、底栏、无字精装书架、主页卡片、阅读器浮层） | PR #5（组件）+ PR #7（接线） | ✅ 已合入 `main` | ✅ 已通电（`ShufangTheme` / `MochiTabBar` 搜索布局 / 2 列无字书架 / 主页卡片 / 防透字浮层） |
| **轨道 H** | 上游源码真实地基普查（`docs/UPSTREAM_INVENTORY.md`）+ `docs/MIGRATION_BLUEPRINT.md` | 文档入库 | ✅ 已入库 | 指导后续全部合入 |

### 上游原本已有（非本项目新增，接手时勿误记功）

`ScheduledBackupWorker.kt`（定时自动备份）、`PdfTextExtractor.kt`（本地 PDF 提字重排底座）、原生 `Markwon` Markdown 阅读器、`EpubDocumentTransformer.kt`（EPUB 双轨引擎；PR #8 仅 +9 行安全加固）。

---

## 二、正在进行（尚未合入 `main`）

| 工作 | 分支 / PR | 状态 | 内容 |
|---|---|---|---|
| **视觉急救** | `fix/m1-visual-rescue` · **PR #11（OPEN）** | 🟧 CI 运行中 / 待审合入 | 真玻璃 `MochiTabBar` + 冷灰白换血（默认强调 Apple 蓝 `#007AFF`、窗口底色 `#F2F2F7`）+ 删空 `lumi` 文件夹 + 升级不再弹欢迎页 + Apple 风「关于应用」页 + 设置主列表直达双日志 |
| **大瘦身** | `chore/m2-deep-slim-and-minsdk33` · **PR #12（OPEN）** | 🟧 已推送开 PR，等待 CI 双绿 | 砍 `Lumi Space` + 删旧吉祥物与贴纸 + 删除远程公告 / 公告历史 / 运营弹窗 + `minSdk = 34`（Android 14+）清理 134 处旧 SDK 判断 + 仅编译 `arm64-v8a` 单包（`release.yml` 同步收口） |
| **全仓 UI 逐屏审计与重构蓝图** | 只读调研 | 🟧 进行中 | 先定死全 App 导航与每一屏设计，再统一接功能 |

---

## 三、已锁死的拍板铁律

### 3.1 三条最高铁律（最新拍板）

1. **UI 框架优先级**：① 首选 **`mochi-compose`**（当前基线 `0.6.6`，不死锁版本、随稳定版跟进升级，每次升级须过 CI 静态检查门禁）→ ② 次选 **Google Material 3 Expressive（M3E）** → ③ 最后兜底 **`miuix`**（默认少用，禁用其全屏实时模糊）。
2. **架构铁律**：先逐屏定死全 App UI 骨架，再统一接功能；常用入口（双日志、网页收藏、导入、外观、关于应用）最多 **1–2 点直达**，绝不塞进三层菜单。
3. **目标系统与打包策略**：向 **Android 14+（`minSdk = 34`）** 与 **仅 `arm64-v8a` 单包** 收口——在 `chore/m2-deep-slim-and-minsdk33` 合入后正式生效于 `main`（当前 `main` 仍为 `minSdk = 26` + 通用包 + 4 ABI 拆分包）。

### 3.2 视觉与字体（已落地 / 生效中）

- App UI：**默认系统无衬线体** + 苹果味中文排版精调（标题 600 SemiBold / 按钮 500 Medium / 紧致字距 / 利落行高）。
- 阅读正文：**默认霞鹜文楷（LXGW WenKai，SIL OFL 1.1）**，支持切换系统宋/黑与本地导入 `.ttf/.otf`（按需下载，不随 APK 打包）。
- 书架：**默认一排 2 本大书封 + 无字模式**（真实封面不挂书名，只留极小进度微字 + `…`）+ **虚拟精装书皮层**。
- 导航：直接使用 **`mochi-compose` 官方 `MochiTabBar`「搜索布局」**——左胶囊 `主页 / 书架 / 统计` + 右独立放大镜正圆钮 + TTS「附件条」+ 下滑收起（已随 PR #7 合入；真玻璃材质修复在 PR #11）。
- **内置迷你浏览器范式（`MochiBrowserSheet`）**：Kelivo 风底部三件套；「表面样式」三选一（`液态玻璃` / **`磨砂`（默认，防透字）** / `纯色`）；默认搜索引擎 Bing；`…` 菜单内置「存为离线文章」。（组件已入库，**尚未通电**）
- **阅读器浮层防透字死线**：已拔掉阅读器浮层的 `backdrop` 实时折射，改用高可读磨砂底（浅色 `white 88%–92%` + `0.5dp` 描边 + 轻投影）与 iOS 27.2 四角极简分工。

### 3.3 日志中心死线

- **总开关**：默认关闭，开启后默认永久保留。
- **双视图**：请求日志 + 应用报错堆栈日志（附「省略大载荷」开关）。
- **自动清理（OR 先到先删）**：按时间 / 按大小上限 FIFO，哪个先达到先按哪个删。
- **导出**：双日志均支持脱敏后的 `JSON` / `TXT` / `Markdown`。

### 3.4 质量与合规

- **质量三道防线**：逐文件冷眼自审（零空 `catch`、零悬空引用、资源流必关、防 SSRF / Zip Slip）→ GitHub Actions 严格静态检查门禁全绿（`needs: static-checks`）→ **只编 `release` APK**，R8 留 `mapping.txt` 配合日志排错。
- **合规底线**：保留 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 与第三方许可；严禁打包闭源字体。

---

## 四、下一步顺序

1. 审阅并合入 **PR #11（视觉急救）**。
2. 审阅并合入 **PR #12（`chore/m2-deep-slim-and-minsdk33`，大瘦身）**，随后更新 README / UI_GUIDELINES 的状态标注。
3. 等 **全仓 UI 逐屏审计蓝图** 定稿 → 按蓝图统一接线 `md-engine` → `og-cards` → `web-clipper` → `MochiBrowserSheet`。
4. 每合一块：自审 → `ci.yml` 静态检查全绿；阶段收口触发 `release.yml` 出签名 APK 并更新 `CHANGELOG.md` 与 `docs/status/**`。
