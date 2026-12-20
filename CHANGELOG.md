# 更新日志（CHANGELOG）

本文件记录「随身书房（Shufang Reader）」每个正式版本的中文更新日志。

> **发版约定**：每次发版前先在顶部新增版本章节，标题格式统一为 `## [版本号] - YYYY-MM-DD`。
> `release.yml` 在签名 APK 验签并上传 artifact 后，会自动读取与发布 tag 对应的章节（未匹配到 tag 时取最新的第一个版本章节）作为 GitHub Release 正文，并把 `shufang-reader-release.apk` 等产物挂载到该 Release。

## [0.1.0-m0] - 2026-12-20

### 里程碑 M0：基线清理与工程骨架（首个可下载的已签名 release APK）

- **彻底移除 MinerU 云端 PDF 解析**：删除 `mineru/**`、MinerU Worker、MinerU 设置页与相关测试，清理 42 个文件、8 种语言共 608 条字符串以及隐私政策 / 条款 / 备份规则 / baseline profile 中的 MinerU 引用（全仓 0 残留）；PDF 仅保留本机解析，不上传任何文件。
- **接入 `mochi-compose:0.6.6` 设计地基**：新增 `io.github.feice11:mochi-compose`、`mochi-icons`、`mochi-ios` 依赖；新增 `shufang/design/ShufangTheme.kt`（晨白 `#FFFFFF` / 冷灰 `#F2F2F7` / OLED 纯黑 `#000000` 三态 Token、苹果味中文排版：标题 600 SemiBold、按钮 500 Medium、紧致字距与利落行高、防透字磨砂浮层 Token、书架 2 列无字大书封 Token）与 `ShufangFonts.kt`（阅读正文默认「霞鹜文楷 Regular」按需下载规格，SIL OFL 1.1，不随 APK 打包）。
- **release 签名接入**：`app/build.gradle.kts` 从 `SIGNING_*` 环境变量读取签名配置（本地缺省自动跳过签名）；CI 由 GitHub Encrypted Secrets（4/4 已配齐）把 keystore 临时还原到 `$RUNNER_TEMP`，步骤末尾 `if: always()` 清理，绝无口令或 keystore 入库。
- **CI/CD 静态检查门禁**：`ci.yml` 并行运行 release 静态检查（`:app:compileReleaseKotlin` + `:app:lintRelease`；冻结上游既有 567 条 Lint Error 基线，新增问题仍阻断）与 3,500+ JVM 单元测试（不产出任何 APK）；`release.yml` 经 `needs: static-checks` 强门禁后只执行 `:app:assembleRelease`，`apksigner verify` 验签并输出 `shufang-reader-release.apk`（通用包）+ ABI 拆分包 + `SHA256SUMS.txt`。
- **文档与基线**：同步更新 `docs/DEVELOPMENT_PLAN.md`、`SHUFANG_MODIFICATIONS.md`、`README.md` 与 `docs/README.md`。
