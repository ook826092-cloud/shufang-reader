# 上游基线与来源记录（UPSTREAM）

> 本文件是「随身书房」对本仓库来源的正式记录，供 Apache License 2.0 合规审计与后续上游同步使用。

| 项目 | 记录 |
|---|---|
| 上游项目 | Lumi Books（简称 Lumi） |
| 上游仓库 | <https://github.com/huangder/Lumi_Books> |
| 上游版权 | Copyright 2026 Huangder |
| 上游许可证 | Apache License 2.0（根目录 `LICENSE` 原文保留） |
| 基线 commit SHA | `b9f734a9fd0b0497320144f2b961c2a0efa3fe5d` |
| 基线 commit 日期 | `2026-12-17T09:33:46Z`（commit 提交时间；UTC） |
| 基线 commit 标题 | `Merge remote-tracking branch 'origin/main' into codex/integration-current` |
| 拉取日期 | `2026-12-20`（Asia/Shanghai） |
| 拉取方式 | 通过 `https://codeload.github.com/huangder/Lumi_Books/tar.gz/b9f734a9fd0b0497320144f2b961c2a0efa3fe5d` 下载该精确 SHA 的源码压缩包并展开（不包含上游 `.git` 历史），共 2,558 个文件、167,713,819 字节 |
| 本仓库 | <https://github.com/ook826092-cloud/shufang-reader> |

## 1. 许可文件与合规基线

上游根目录的以下许可/声明文件已在导入基线时**原样保留，未作任何修改**：

- `LICENSE`：Apache License 2.0 全文（11,358 字节）
- `NOTICE`：Lumi Books 版权与第三方组件归属声明（4,122 字节）
- `NOTICE.txt`：libmobi（LGPL-3.0-or-later）与 miuix-blur 等附加声明（1,441 字节）

上游 `NOTICE` 明确说明：**公开源码仓只包含 base edition**；可选的官方版功能由不公开的私有 checkout 提供，不在本仓库范围内。本项目**只基于该公开 Apache-2.0 仓库**做合规二改，不获取、不引用、不复原、不假设任何官方版闭源私有模块。

## 2. 与上游的关系（不冒充官方）

- 本仓库是第三方**合规二改**，与上游作者 Huangder 不存在隶属、赞助或官方背书关系。
- App 名称定为「随身书房」，`applicationId` 已落实为 `app.shufang.reader`（2026-12-20 品牌清理）；不将 Lumi 名称、图标或宣传素材作为本产品品牌使用。
- 内部 Kotlin 包路径与 `namespace = com.huangder.lumibooks` 暂保留（JNI 符号、Hilt/Room 生成代码与 baseline profile 依赖），计划在 M0-2 于可编译 CI 环境一次原子重构；关于页已注明「基于 Lumi_Books（Copyright 2026 Huangder，Apache License 2.0）的合规二改」。

## 3. 已在本仓库内对上游快照做的结构调整

> 完整清单与日期见 [`SHUFANG_MODIFICATIONS.md`](SHUFANG_MODIFICATIONS.md)。

- 根目录 `README.md` 替换为本项目中文首页；上游多语言说明（`README.dev.*.md` / `README.en.md` 等）已删除。
- 移除上游站点部署与上游品牌模板：`.github/workflows/static.yml`、`.github/FUNDING.yml`、`.github/ISSUE_TEMPLATE/*`、`docs/CNAME`（上游域名）。2026-12-20 进一步清理上游官网 `docs/` 静态资源（保留本项目文档）。
- 新增 `UPSTREAM.md`、`SHUFANG_MODIFICATIONS.md`、`docs/README.md`、本项目四份定稿开发文档，以及 `.github/workflows/` 门禁工作流。
- 2026-12-20 已完成应用 ID、用户可见品牌文案、资源与上游链接清理；源码级减负（MinerU、重玻璃、原生 Markdown 等）与内部包路径重构按 `docs/DEVELOPMENT_PLAN.md` 在 M0 完成，详见 `SHUFANG_MODIFICATIONS.md` §4。

## 4. 后续上游同步约定

1. 拉取上游新提交前，先在本文件追加记录（或更新「当前基线」表格），写明新旧 SHA、日期与取舍理由。
2. 每季度评估一次上游更新，重点检查阅读引擎修复、`DatabaseMigrationsTest` 与安全补丁；选择性 cherry-pick 到对应文件，并在 `SHUFANG_MODIFICATIONS.md` 记录。
3. 合并上游代码时，保持 `LICENSE`、`NOTICE`、`NOTICE.txt` 原文不被删改；新增第三方组件登记到 `NOTICE-SHUFANG.md`（M0 建立）并在 `app/src/main/assets/licenses/` 附完整许可证文本。
