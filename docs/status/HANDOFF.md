# 随身书房（Shufang Reader）· 3 分钟接手总手册（HANDOFF）

> 更新时间：2026-12-20 18:06 (Asia/Shanghai)
> 仓库：`https://github.com/ook826092-cloud/shufang-reader`（公开 · Apache-2.0 · 合规二改自 `huangder/Lumi_Books` commit `b9f734a9fd0b0497320144f2b961c2a0efa3fe5d`）
> 应用 ID：`app.shufang.reader` · 应用名：随身书房 / Shufang Reader

---

## 1. 先读这 4 份核心文件

| 顺序 | 文件 | 作用 |
|---|---|---|
| 1 | `/workspace/shufang-modules/PARALLEL_BOARD.md` | 六轨道（A–F）最新状态与文件边界 |
| 2 | `/workspace/shufang-modules/UI_GUIDELINES.md` | **唯一权威 UI 接入规范**（一页纸，色板/字体/圆角/禁区/组件优先级） |
| 3 | `/workspace/shufang-modules/ui-prototype/UI_DESIGN_SPEC.md` + `shots/01..07.png` | **全 App 7 屏高保真视觉定稿 + 665 行 Compose 落地标注** |
| 4 | `/workspace/shufang-reader/docs/DEVELOPMENT_PLAN.md` | M0–M3 里程碑、真实源码复用/改造/新增清单、上游冲突裁决准则 |

---

## 2. 当前真实进度（一句话看懂）

- **已完成并自审/实测（待 M0 绿灯后按序合入主仓）**：
  - ✅ **轨道 B · OG 网页收藏卡片 + 必应轻搜**（`/workspace/shufang-modules/og-cards/`）：真实 `mochi-compose:0.6.6` 编译 0 error，**21/21 单测全绿**。
  - ✅ **轨道 C · 双日志诊断中心 + 三格式导出**（`/workspace/shufang-modules/diagnostics/`）：10 文件 / 21 单测，总开关默认关、默认永久、时间/大小先到先删（OR）、省略大载荷、`JSON/TXT/Markdown` 脱敏导出。
  - ✅ **轨道 D · 离线 Markdown 渲染核 + 4 枚防深渊空间锚点**（`/workspace/shufang-modules/md-engine/`）：**51/51 断网断言全绿**，184,512 字首屏 352.2 ms，`KaTeX 0.19.1 + Pele 1.13.0 + highlight.js + DOMPurify`。
  - ✅ **轨道 E · 全 App 7 屏高清 UI 定稿 + 标注文档**（`/workspace/shufang-modules/ui-prototype/`）：7/7 高清图已审通过。
- **进行中**：
  - 🟡 **轨道 A · M0 主仓 CI 收尾**（`/workspace/shufang-reader/`）：已清理用户可见品牌、`docs/` 从 106 MB 瘦至 536 KB、已清 MinerU、已接 `mochi-compose:0.6.6` 与 `ShufangTheme`、4/4 签名 Secrets 已齐（`SIGNING_KEYSTORE_BASE64` / `SIGNING_STORE_PASSWORD` / `SIGNING_KEY_ALIAS` / `SIGNING_KEY_PASSWORD`）；当前正跑拆分为并行多 job + 提高 JVM 内存的 CI。
  - 🟡 **轨道 F · 网页剪藏（存为纯净离线文章）**（`/workspace/shufang-modules/web-clipper/`）：`Jsoup` + `Mozilla Readability` 注入桥接，输出带 YAML frontmatter 的离线 `.md` 直喂轨道 D `md-engine`。

---

## 3. 接手后的精确下一步顺序

1. **确认轨道 A（M0）`ci.yml` 全绿** → 触发 `release.yml`（`needs: static-checks`，仅编签名 `assembleRelease`）验证产出首版 APK。
2. **同步最新文档进主仓 `docs/` 并推送 GitHub**：
   - `shufang-modules/UI_GUIDELINES.md` → `docs/UI_GUIDELINES.md`
   - `shufang-modules/ui-prototype/UI_DESIGN_SPEC.md` + `shots/*.png` → `docs/ui/`
   - `shufang-modules/PARALLEL_BOARD.md` & `HANDOFF.md` → `docs/status/`
   - 将本轮新拍板（`mochi-compose` 随稳定版升级、官方标签栏「搜索布局+附件条」、Kelivo 风迷你浏览器三件套+表面样式三选一、日志中心细则、网页剪藏）补写进 `docs/DEVELOPMENT_PLAN.md`。
3. **逐轨道合入主仓（每合一块走一次自审 → `ci.yml` 全绿）**：
   1. 轨道 **D** → `app/src/main/assets/md_engine/`（顺手给顶部小胶囊补 `92%` 磨砂白底防透字）
   2. 轨道 **C** → 扩建 `util/diagnostics/` + `shufang/feature/diagnostics/`
   3. 轨道 **B** → `shufang/feature/webbookmark/`（AppDatabase 33→34 迁移）
   4. 轨道 **F** → 挂进 `WebBookmarkCard` 与 `MochiBrowserSheet`「存为离线文章」菜单
4. **M0-2 / M1 收尾**：原子重命名内部包路径 `com.huangder.lumibooks` → `app.shufang.reader`（含 JNI 与 Room）；换装专属「随身书房」新启动图标/启动页；按 7 屏定稿完成 UI 换装。

---

## 4. 铁律与红线（任何接手者必守）

- **CI/CD 死线**：静态检查全绿（`needs: static-checks`）才放行打包；**只编 `release` APK**，绝不编 debug APK；**绝不向仓库或日志提交任何明文 Secret / Keystore / PAT**。
- **质量三道防线**：写完冷眼逐文件自审（零空 `catch` 吞异常、资源流必关、防 SSRF/Zip Slip）→ GitHub Actions 严格静态检查 → 留存 R8 `mapping.txt` 配合崩溃堆栈定位。
- **合规**：必须保留根目录 `LICENSE`、`NOTICE`、`NOTICE.txt`、`UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md` 及第三方字体（霞鹜文楷 SIL OFL 1.1）与开源库声明。**严禁打包苹方（PingFang SC）等闭源字体。**
- **本地官方技能库**：`/workspace/design-skills/android-skills/`（Google 官方 `android/skills`，11,080 Stars，Apache-2.0），写 Compose/预测性返回/Edge-to-Edge/R8/Intent 安全时直接参照。
