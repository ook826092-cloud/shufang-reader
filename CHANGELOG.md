# 更新日志（CHANGELOG）

本文件记录「随身书房（Shufang Reader）」每个正式版本的中文更新日志。

> **发版约定**：每次发版前先在顶部新增版本章节，标题格式统一为 `## [版本号] - YYYY-MM-DD`。
> `release.yml` 在签名 APK 验签并上传 artifact 后，会自动读取与发布 tag 对应的章节（未匹配到 tag 时取最新的第一个版本章节）作为 GitHub Release 正文，并把 `shufang-reader-release.apk` 等产物挂载到该 Release。

## [0.2.0-m1] - 2026-12-20

### 核心换装（M1 主干 UI 全面接通 `mochi-compose`）
- **ShufangTheme 主根接入**：晨白 `#FFFFFF` / 冷灰白 `#F2F2F7` / OLED 纯黑 `#000000` 三态联动，全 App 主流程统一采用苹果味中文排版。
- **官方 `MochiTabBar` 搜索布局底栏**：竖屏主底栏换装为左胶囊（主页 / 书架 / 统计）+ 右独立放大镜正圆钮 + TTS 伴读附件条槽位，支持底栏直搜书架。
- **书架默认 2 列无字精装大书封**：接入 `WordlessBookshelfGrid` + `HardcoverBookCover`（书脊折痕、克制圆角、贴地双影；真实封面下不挂书名，仅留极淡进度微字与 `…`），保留长按/`…` 菜单与视图切换。
- **主页核心卡片焕新**：接入吸色「继续阅读」Hero 卡、半圆阅读目标仪表卡（`tnum` 等宽计时 + 纯黑胶囊按钮）与紧凑最近阅读卡。
- **导入选择器升级**：日常导入电子书优先走 `ACTION_GET_CONTENT`，在小米 HyperOS 上自动唤起清爽的「安全访问」文件选择器（保留 `ACTION_OPEN_DOCUMENT` 兜底；目录授权仍为 `OpenDocumentTree`）。
- **双日志诊断中心接线**：应用启动链式挂载 `ShufangLogCenter`（总开关默认关、默认永久、时间/大小先到先删、支持 JSON/TXT/Markdown 导出），并在反馈页与设置搜索提供直达入口。
- **阅读器浮层防透字改造**：呼出态顶部/底部胶囊、目录预览、更多菜单与伴读控件启用高可读磨砂实底（浅色 white 92% / OLED `#1C1C1E` 94% + 0.5dp 描边），彻底告别实时折射透字糊字。

### 上游残留彻底清除与安全加固（PR #8）
- **彻底移除早期捐赠者弹窗与资源**：删除 `pendingEarlyDonorNotice`、`early_donor_claim_code` 二维码、`f.wps.cn` 表单链接与 Premium 领取文案。
- **彻底移除 7 本 `Lumi` 预置教程样书**：删除 `BuiltinGuideSeeder` 与 `assets/builtin/lumi/`，**升级安装后启动时自动清理旧版已入库样书**。
- **清理 8 语言区及隐私/条款/赞助页旧品牌**：爱发电、PayPal、微信收款、激活码、QQ 群、反馈表单、`Lumi Books` 全部清零（依法保留 Apache-2.0 合规归属声明）。
- **翻页模式显示名调整**：简体中文「仿真卷曲 / 卷曲」统一改为「仿真」（仅改显示文案，不改底层逻辑）。
- **合并唯一权威共享 `SsrfGuard`**：消除 `webbookmark`、`webclipper` 与 `ArticleExtractor` 三份重复规则表。
- **代码质量与安全加固**：清理 `shufang/` 全部 10 处 `println`/`printStackTrace`；上游 `EpubDocumentTransformer.kt` 极克制 +9 行安全加固（剥离 `javascript:`/`vbscript:` href 与脚注克隆 `on*` 属性）；修复 `CodeQL` 插件缓存瞬时失败（`java-kotlin` + `javascript-typescript` 双绿）。

### 已知待办（下一阶段）
- 内部源码包名原子切换（`com.huangder.lumibooks` → `app.shufang.reader`）与全套新桌面图标 / 启动页重绘。
- 彻底拆除 `third_party:backdrop`（71 文件）与 `ProgressiveTopBlur`，全面释放性能与续航。
- M2 两大核心：UI 深层打磨 + Markdown 全面增强（`==高亮==`/上下标/定义列表/可点击勾选/折叠 Callout/网络图片与 SVG 三级放行/Markdown ZIP 包/Obsidian 式 SAF 文件夹直读/Base64 图片放行）。

## [0.1.0-m0] - 2026-12-20

### 里程碑 M0：基线清理与工程骨架（首个可下载的已签名 release APK）

- **彻底移除 MinerU 云端 PDF 解析**：删除 `mineru/**`、MinerU Worker、MinerU 设置页与相关测试，清理 42 个文件、8 种语言共 608 条字符串以及隐私政策 / 条款 / 备份规则 / baseline profile 中的 MinerU 引用（全仓 0 残留）；PDF 仅保留本机解析，不上传任何文件。
- **接入 `mochi-compose:0.6.6` 设计地基**：新增 `io.github.feice11:mochi-compose`、`mochi-icons`、`mochi-ios` 依赖；新增 `shufang/design/ShufangTheme.kt`（晨白 `#FFFFFF` / 冷灰 `#F2F2F7` / OLED 纯黑 `#000000` 三态 Token、苹果味中文排版：标题 600 SemiBold、按钮 500 Medium、紧致字距与利落行高、防透字磨砂浮层 Token、书架 2 列无字大书封 Token）与 `ShufangFonts.kt`（阅读正文默认「霞鹜文楷 Regular」按需下载规格，SIL OFL 1.1，不随 APK 打包）。
- **release 签名接入**：`app/build.gradle.kts` 从 `SIGNING_*` 环境变量读取签名配置（本地缺省自动跳过签名）；CI 由 GitHub Encrypted Secrets（4/4 已配齐）把 keystore 临时还原到 `$RUNNER_TEMP`，步骤末尾 `if: always()` 清理，绝无口令或 keystore 入库。
- **CI/CD 静态检查门禁**：`ci.yml` 并行运行 release 静态检查（`:app:compileReleaseKotlin` + `:app:lintRelease`；冻结上游既有 567 条 Lint Error 基线，新增问题仍阻断）与 3,500+ JVM 单元测试（不产出任何 APK）；`release.yml` 经 `needs: static-checks` 强门禁后只执行 `:app:assembleRelease`，`apksigner verify` 验签并输出 `shufang-reader-release.apk`（通用包）+ ABI 拆分包 + `SHA256SUMS.txt`。
- **文档与基线**：同步更新 `docs/DEVELOPMENT_PLAN.md`、`SHUFANG_MODIFICATIONS.md`、`README.md` 与 `docs/README.md`。
