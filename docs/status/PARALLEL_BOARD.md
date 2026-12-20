# 随身书房 · 多线并行开发总看板

> 更新时间：2026-12-20 18:06 (Asia/Shanghai)
> 原则：**要最优，不要最薄** · 零文件冲突并行 · 自审 → 严格静态检查门禁 → 仅编 `release` APK · **任何开发者打开本看板 + `HANDOFF.md` 3 分钟即可无缝接手**

---

## 四线分工与文件边界

| 轨道 | 负责模块 | 独立工作目录（零冲突） | 当前状态 | 合入主仓目标 |
|---|---|---|---|---|
| **轨道 A** | **M0 基线收尾**：清理 MinerU、接入 `mochi-compose`（当前基线 `0.6.6`，随稳定版升级）、`ShufangTheme`、环境变量 release 签名、**并行拆分 CI 门禁 + 提高 JVM 内存** + 首版签名 `release` APK | `/workspace/shufang-reader/`（主仓，唯一写者） | 🟡 运行中（已拆并行 multi-job CI + 升内存正在云端跑） | 已在主仓 `main` |
| **轨道 B** | **OG 网页收藏卡片 + 必应轻搜**：`OkHttp + Jsoup`（防 SSRF、128 KB 上限、重定向校验）+ Compose 极简卡片 + URL 提取 / 必应轻搜工具 + 单测 | `/workspace/shufang-modules/og-cards/` | ✅ **已完工实测**（Kotlin 编译 0 error，**21/21 单测全绿**，待合入） | M0 绿灯后并入 `shufang/feature/webbookmark/` |
| **轨道 C** | **双日志诊断中心 + 三格式导出**：网络请求日志拦截器（脱敏 + 省略大载荷）+ 业务层堆栈崩溃日志 + 总开关（默认关）/默认永久/按时间或大小**先到先删** + `JSON / TXT / Markdown` 导出 + 极简 UI + 单测 | `/workspace/shufang-modules/diagnostics/` | ✅ **已完工自审**（10 文件 / 21 单测，待 M0 绿灯合入） | M0 绿灯后并入并扩建上游 `util/diagnostics/` 与 `shufang/feature/diagnostics/` |
| **轨道 D** | **离线 Markdown 渲染核 + 防深渊空间锚点**：强制纯上下连续滚动 + 4 个克制锚点（右侧 2px 刻度轨 / 顶部微字提示 / 章节留白收束线 / 跳回淡闪）+ `KaTeX` 0.19.1 + `Pele` 1.13.0 Mermaid（点击灯箱钩子）+ `highlight.js` + `DOMPurify` + 分块流式渲染（18.4 万字首屏 352 ms）+ **51/51 断网实测断言全绿** | `/workspace/shufang-modules/md-engine/` | ✅ **已完工审图**（51/51 断言全通过，待合入 `assets/md_engine/`） | M0 绿灯后并入 `app/src/main/assets/md_engine/` |
| **轨道 E** | **全 App 7 屏高保真 UI 定稿原型**：严格按 `UI_GUIDELINES.md` 用离线 HTML/CSS + 真实封面图拍 7 张 390×844 @2x 定稿图（主页/2列无字书架/防透字阅读器/OLED/OG 卡片/日志中心+设置 Sheet/列表+弹出菜单）+ 665 行 `UI_DESIGN_SPEC.md` | `/workspace/shufang-modules/ui-prototype/` | ✅ **已完工审图**（7/7 高清图 + 665 行规范文档全通过） | 定稿后推入公开仓 `docs/ui/` 作 M1 唯一视觉基准 |
| **轨道 F** | **网页剪藏（存为纯净离线文章）**：`Jsoup` + `Mozilla Readability` 注入桥接，剥离广告/导航/script，输出带 YAML frontmatter 的离线 `.md` 直喂轨道 D `md-engine`（霞鹜文楷读）+ 离线图片魔数校验 + **20/20 单测 + 19/19 JS 断言全绿** | `/workspace/shufang-modules/web-clipper/` | ✅ **已完工实测**（20/20 Kotlin 单测 + 19/19 离线桥接断言全绿，合入时统一共享唯一 `SsrfGuard`） | M0 绿灯后接进 `WebBookmarkCard` 与 `MochiBrowserSheet` |

---

## 已锁死的全部最新拍板（待 M0 合入时一并同步进 `docs/DEVELOPMENT_PLAN.md`）

1. **视觉与字体**：
   - App UI：**默认系统无衬线体** + 苹果味中文排版精调（标题 `600 SemiBold` / 按钮 `500 Medium` / 紧致字距 / 利落行高），零版权风险、零多余体积。
   - 阅读正文：**默认霞鹜文楷（LXGW WenKai，SIL OFL 1.1）**，支持切换系统宋/黑与本地导入 `.ttf/.otf`。
   - 书架：**默认一排 2 本大书封 + 无字模式**（真实封面不挂书名，只留极小进度微字 + `…`）+ **虚拟精装书皮层**（左侧 1px 淡暗书脊折痕 + 1px 微高光 + 2%–3% 微纸质感柔光叠加 + 0.5dp 描边 + 双层贴地接触影）。
   - 导航：直接使用 **`mochi-compose` 官方原生标签栏**——默认 **「搜索布局」**（左胶囊 `主页 / 书架 / 收藏` + 右独立放大镜正圆钮）；开着 TTS 听书时浮出 **「附件条」**，下滑自动收起成左圆 + 右迷你胶囊。
   - **内置迷你浏览器范式（`MochiBrowserSheet`）**：参考 Kelivo——底部三件套（左圆 `‹` + 中间胶囊「搜索或输入网址 · ↻」+ 右圆 `…`）；**「表面样式」三选一**（`液态玻璃` / **`磨砂`（默认，防透字）** / `纯色`）；默认搜索引擎 **Bing**；`…` 菜单内置「存为离线文章」。
   - **阅读器浮层防透字死线**：彻底拔掉上游 `backdrop` 实时折射玻璃，改用高可读磨砂底（浅色 `white 88%–92%` + `0.5dp` 描边 + 轻投影）与 iOS 27.2 四角极简分工。
   - **`mochi-compose` 版本策略**：当前基线 `0.6.6`，**不死锁版本，随稳定版持续跟进升级**（每次升级须过 CI 静态检查门禁）。
2. **日志中心死线**：
   - **总开关**：默认关闭，打开后才开始记录；开启后**默认永久保留**。
   - **双视图**：请求日志 + 应用报错堆栈日志（附「省略大载荷」开关）。
   - **自动清理（OR 先到先删）**：按时间删除 / 按大小上限 FIFO 删除，两项同时设置时**哪个先达到就先按哪个删**。
   - **导出**：双日志均支持导出脱敏后的 **`JSON` / `TXT` / `Markdown`** 报告。
3. **质量三道防线**：
   - 写完冷眼逐文件自审（零空 `catch` 吞异常、零悬空引用、资源流必关、防 SSRF / Zip Slip）。
   - GitHub Actions 严格静态检查门禁全绿（`needs: static-checks`）。
   - **只编 `release` APK**（不编 debug）；R8 留 `mapping.txt` 配合堆栈报错日志排错。
4. **官方规范武器库**：
   - 已收录 Google 官方 **`android/skills`**（`/workspace/design-skills/android-skills/`，11,080 Stars，Apache-2.0），重点复用 `jetpack-compose-performance`、`edge-to-edge`、`navigation-event`、`anr-audit-and-fix`、`r8-analyzer`、`android-intent-security`、`android-permissions-security`、`testing-setup`。

---

## 合入顺序（M0 绿灯后执行）

1. 将本看板最新拍板（无字大书封、字体定案、日志中心、OG 卡片、必应轻搜、防深渊锚点、`android/skills`）同步写回 `shufang-reader/docs/DEVELOPMENT_PLAN.md`。
2. 逐轨道合入：先 **D（`assets/md_engine/`，纯静态零编译风险）** → 再 **C（诊断日志中心 + 单测）** → 再 **B（OG 卡片 + 必应轻搜 + 单测）**。
3. 每合入一轨，走一次 **自审 → `ci.yml` 静态检查全绿**，阶段收口再触发 `release.yml` 出新签名 APK。
