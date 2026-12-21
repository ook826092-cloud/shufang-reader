# 随身书房 · UI 双引擎政策（UI_ENGINE_POLICY）

> 2026-12-22 用户刘念安拍板：**「不要谷歌的 Material Design 3E 了。其他的能做成 MIUI X 的，全都要用 MIUI X 来兜底，这个组件库下限保得真的非常不错。」**
> 本文是随身书房 UI 组件选型的唯一权威口径，与 `docs/process/COMMON_PITFALLS.md`、`docs/process/PRE_MERGE_CHECKLIST.md` 同级执行。

---

## 1. 双引擎分工（黄金组合）

| 引擎 | 坐标 | 管什么 | 不管什么 |
| --- | --- | --- | --- |
| **MIUI X（日常兜底引擎）** | `top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`<br>`miuix-preference-android:0.9.4`<br>`miuix-squircle-android:0.9.4` | 全 App **日常基础件统一下限兜底**：白卡 / 设置行 / 开关 / 复选 / 对话框 / 按钮 / 输入框 / 下拉选择 / 分隔线 / 小标题。新页面和改造页面优先走它。 | 招牌液态玻璃浮岛与胶囊滑块。 |
| **mochi-compose（Liquid Glass 招牌引擎）** | `io.github.feice11:mochi-compose:0.6.6`（含 `mochi-icons` / `mochi-ios`） | `iOS 26+ / 27.2` Liquid Glass **招牌悬浮底栏 / 胶囊滑块 / 玻璃圆钮 / 顶圆底方 `MochiSheet`** 等一眼「苹果味」的门面件。 | 不再用来铺满设置项、终端开关这类基础控件。 |
| **Material 3E（退场）** | `androidx.compose.material3` | 仅保留宿主 `EBookReaderTheme` 兼容与存量页面过渡期依赖。 | **禁止任何新增裸 Material 3E UI**（`Switch` / `AlertDialog` / `ModalBottomSheet` / `TextButton` / `IconButton` 等），存量页面随迁移逐步清零。 |

### 为什么是这套组合

- **miuix 下限高**：MIUI X 的设计系统自带连续圆角（squircle）、完整按压态、弹簧切换、无障碍语义与 iOS 风格设置行，按它的组件搭出来天然工整，不依赖逐页手搓像素。
- **Apache-2.0，零传染**：`compose-miuix-ui/miuix` 为 Apache-2.0，可商用、可闭源二改，不影响随身已定的 Apache-2.0 合规基线。
- **版本精确对齐**：锁定 **`0.9.4` 正式版**（Kotlin `2.4.20` 发布，兼容项目 Kotlin `2.4.21` 与 Compose BOM `2026.12.00`）。实测 `0.9.5-beta03` 的 AAR metadata 要求 `compileSdk 37.2`，与项目/AGP 9.5.3 基线 `android-37.1` 冲突（`checkDebugAarMetadata` 判红），按预案回退 `0.9.4` 正式版；两者 API 完全兼容，离线编译零改动通过。
- **两条硬约束**：
  1. **绝不升级 Kotlin 到 `2.5.0`**（`0.9.5-rc*` 需要 Kotlin 2.5.0，已排除；若未来要升级 miuix 必须先整体升级工具链并单独立项）。升级 `miuix` 需同时满足 `compileSdk ≥ 37.2`（升级 AGP/compileSdk 后重新实测）。
  2. **绝不引入 `miuix-blur`**（要求 `minSdk 33`，且与 `mochi-ios` 玻璃管线重叠；本项目 `minSdk = 34` 但玻璃只走 mochi 招牌管线）。
- 仓库没有 `gradle/libs.versions.toml`（依赖全部内联在 `app/build.gradle.kts`），miuix 坐标按现有惯例直接写在 `app/build.gradle.kts` 的 `dependencies {}` 中。

---

## 2. 主题桥接层：`ShufangMiuixTheme`

位置：`app/src/main/java/app/shufang/reader/shufang/ui/miuix/ShufangMiuixTheme.kt`

- `ShufangMiuixTheme { ... }` 必须挂在 `ShufangTheme` 之内，读取当前三态 Token 并桥接为 miuix `Colors` / `TextStyles`。
- **子树边界**：`MiuixTheme` 会覆盖 `LocalIndication`（注入 MIUI 按压水波），因此**只在需要 miuix 组件的页面/子树包一层**，不要塞进根 `ShufangTheme`，避免旧页面既有的无涟漪按压反馈被全局改掉。
- 三态 Token 映射（与 `ShufangPalette` 同源）：

| 语义 | 浅色 | 深色 / OLED |
| --- | --- | --- |
| 页面 / 分组背景 `background` / `surface` | 冷灰 `#F2F2F7`（`groupedBackground`） | 纯黑 `#000000`（`canvas`） |
| 卡片 / 容器 `surfaceContainer` | 纯白 `#FFFFFF`（`card`） | `#1C1C1E`（`DarkContainer`） |
| 高层容器 `surfaceContainerHigh` / `Highest` | 纯白 `#FFFFFF` | `#2C2C2E` / `#3A3A3C` |
| 主强调 / 开关轨道 `primary` | Apple 蓝 `#007AFF` | `#0A84FF` |
| 警示 `error` | `#FF3B30` | `#FF453A` |
| 错误浅底 `errorContainer` / 前景 | `#FFE9E7` / `#D70015` | `#3A1512` / `#FFB4AB` |
| 主文字 / 次文字 | `#111113` / `#6B6B70` | `#F5F5F7` / `#98989F` |
| 细线 `dividerLine` / `outline` | `#E5E5EA` / `#C6C6C8` | `#2C2C2E` / `#48484A` |
| 未选中开关轨道 `secondary` | `#E5E5EA` | `#3A3A3C` |

- 字阶：`shufangMiuixTextStyles()` 用系统无衬线、CJK 字距归零、`TextMotion.Static`，与 `ShufangTypography` 同尺度（正文 16/22、脚注 13/18、标题 17/23 SemiBold 等）。
- 禁止米黄 / 暖黄 / 粉黄渐变 / 砖红 / 脏阴影（与 `COMMON_PITFALLS.md §8` 一致）。

---

## 3. 兜底组件包装层：`ShufangMiuix*`

位置：`app/src/main/java/app/shufang/reader/shufang/ui/miuix/ShufangMiuixComponents.kt`

所有页面**不再直接散写 miuix / Mochi / 裸 M3 基础件**，统一通过下列包装件组合（全部自带 `modifier`、主题取色与 44dp 以上热区）：

| 包装件 | 底座 | 用途 |
| --- | --- | --- |
| `ShufangMiuixTheme` | `MiuixTheme` | 子树主题入口 |
| `ShufangMiuixCard` | `Card` | 纯白 / `#1C1C1E` 分组白卡（16dp 连续圆角） |
| `ShufangMiuixArrow` | `ArrowPreference` / `BasicComponent` | 设置行（标题 + 说明 + 可选箭头 / 尾部内容） |
| `ShufangMiuixSwitch` | `Switch` | 裸开关 |
| `ShufangMiuixSwitchRow` | `SwitchPreference` | 标题 + 说明 + 尾部开关行 |
| `ShufangMiuixCheckRow` | `CheckboxPreference` | 尾部勾选行（自选笔记 / 多选列表） |
| `ShufangMiuixDialog` | `OverlayDialog` | 对话框（自带遮罩、进出场动画、返回键关闭、20dp 圆角） |
| `ShufangMiuixButton` | `Button` / `TextButton` | 主按钮（Apple 蓝）/ 次级冷灰 / 警示红浅底 / 纯文字，支持纯文案与自定义内容两态 |
| `ShufangMiuixTextField` | `TextField` | 输入框（统一收口 miuix `0.9.4` 的 String 重载） |
| `ShufangMiuixDropdown` | `OverlayDropdownPreference` | 下拉选择（弹出列表 + 当前值 + 选中打勾） |
| `ShufangMiuixDivider` | `HorizontalDivider` | 0.5dp 左缩进细线 |
| `ShufangMiuixSmallTitle` | `SmallTitle` | 分组小标题 |

---

## 4. 首批示范迁移（2026-12-22）

1. **工具箱页** `shufang/feature/toolbox/ToolboxScreen.kt`
   - 根 `ShufangMiuixTheme` 包裹；白卡 → `ShufangMiuixCard`，书籍 / 章节 / 作者行 → `ShufangMiuixArrow`，自选笔记行 → `ShufangMiuixCheckRow`，复制主按钮与全选 / 清空 → `ShufangMiuixButton`，分组标题 → `ShufangMiuixSmallTitle`，分隔线 → `ShufangMiuixDivider`。
   - 保留 `MochiSheet`（顶圆底方招牌 Sheet）与 `MochiSegmentedControl`（胶囊分段滑块，mochi 招牌件）。
2. **日志设置 Sheet 与清空确认框** `shufang/feature/diagnostics/LogSettingsSheet.kt`
   - 开关行 → `ShufangMiuixSwitchRow`，保留天数 / 大小上限 → `ShufangMiuixDropdown`，清空按钮 → `ShufangMiuixButton(Destructive)`，清空确认框 → `ShufangMiuixDialog` + 双 `ShufangMiuixButton`。
   - 顺带删除 `LogCenterPalette.kt` 中退役的 `SettingToggleCard` / `SettingChoiceCard` / `ClearAllButton` 死组件。
3. **设置主页** `ui/settings/SettingsScreen.kt` 与顶部搜索 `SettingsSearchLayout.kt`
   - 白卡 / 单行箭头行 / 分隔细线 / 分组小标题 → `ShufangMiuixCard` / `ShufangMiuixArrow`（带统一圆角小图标徽章）/ `ShufangMiuixDivider` / `ShufangMiuixSmallTitle`；主列表收敛为纯单行密度，删除已取消的「问题反馈」入口。
   - 顶部返回圆钮（`MochiBarIconButton`）、搜索栏（`MochiSearchBar`，回到大标题下方）与头像圆钮（`MochiAvatarButton`）保留 mochi-compose 招牌件。
   - 「自定义主题调色器」入口接在显示与外观分区并进入搜索；已应用色板由主题层（`EBookReaderTheme` / `ShufangTheme`）消费。

### 后续迁移顺序建议

- 其余仍在用裸 M3 控件或 `MochiSwitch` / `MochiButton` 铺设置行的页面（设置二级页、诊断日志列表等）按同一套包装件逐步换装；
- 只把 `Mochi*` 留给 Liquid Glass 悬浮底栏、胶囊滑块、玻璃圆钮与 `MochiSheet` 外壳。

---

## 5. 新页面 Checklist

- [ ] 根子树包 `ShufangMiuixTheme`（在 `ShufangTheme` 之内），基础件只用 `ShufangMiuix*` 包装件。
- [ ] 不新增裸 Material 3E 组件、不新增 `MochiSwitch` / `MochiButton` / `MochiCheckbox` 铺日常列表。
- [ ] 不引入 `miuix-blur`，不升级 Kotlin 到 `2.5.0`，不改 `miuix-*:0.9.4` 版本基线。
- [ ] 文案只进 `app/src/main/res/values/strings.xml`（纯简体中文，零外语目录）。
- [ ] 圆角 / 阴影 / 配色不越红线；可点热区 ≥ 44dp，按压反馈由 miuix 提供，不覆盖成脏水波（阅读器浮层除外）。
