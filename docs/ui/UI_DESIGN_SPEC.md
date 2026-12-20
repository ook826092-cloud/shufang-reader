# 随身书房 · 全 App 7 屏 UI 定稿设计规范（Compose 落地版）

> 版本：v1.0 · 2026-12-20
> 唯一视觉依据：`/workspace/shufang-modules/UI_GUIDELINES.md`
> 原型目录：`/workspace/shufang-modules/ui-prototype/`
> 画布：**390 × 844 dp**，`device_scale_factor = 2` → 每张截图 **780 × 1688 px**
> 技术栈建议：`mochi-compose:0.6.6` 优先 → Compose Material 3 Expressive → `miuix` 辅助（禁用实时折射玻璃 `third_party:backdrop`）
> 本文件与 7 张定稿截图一一对应，是 M1 阶段 Compose 编码与视觉验收的唯一基准。

---

## 0. 截图索引（7 张定稿 PNG）

| # | 屏幕 | 截图路径（相对 `ui-prototype/`） | 底色态 | 核心验收点 |
|---|---|---|---|---|
| 01 | 主页 | `shots/01_主页_晨白.png` | 晨白 `#FFFFFF` | 吸书封主色横卡 · 之前读过白卡 · 半圆仪表 + 全宽黑胶囊 · 窄居中胶囊 TabBar |
| 02 | 书架（2 列无字大书封） | `shots/02_书架_2列无字大书封.png` | 晨白 `#FFFFFF` | 2 列大书封 · 真实封面不挂书名 · 4px 精装皮层 · 顶右双圆玻璃钮 |
| 03 | 阅读器（防透字呼出态） | `shots/03_阅读器_防透字呼出态.png` | 晨白 `#FFFFFF` | iOS 27.2 四角分工 · `white 92%` 浮层零透字 · 极细进度条 · 霞鹜文楷 |
| 04 | 阅读器（OLED 纯黑） | `shots/04_阅读器_OLED纯黑.png` | OLED `#000000` | 纯黑底 `#E5E5EA` 字 · 极淡章节提示 · 右下克制 `…` · 缺口章节进度线 |
| 05 | 网页收藏（OG 卡片） | `shots/05_OG网页收藏卡片.png` | 冷灰白 `#F2F2F7` | 必应轻搜框 · 3 张图文 OG 卡 + 1 张无图纯文字兜底 · G2 20dp 圆角 |
| 06 | 日志中心 + 日志设置 Sheet | `shots/06_日志中心与设置Sheet.png` | 冷灰白 + 白 Sheet | 状态码彩点 + GET/POST 标签 + ms · 28dp 顶圆底方 Sheet · 开关 / 选择 / 导出胶囊 |
| 07 | 书架列表视图 + `…` 菜单 | `shots/07_列表视图与弹出菜单.png` | 晨白 `#FFFFFF` | 左大缩略书封 + 右书名/作者 + 右下 `…` · 毛玻璃 G2 24dp 菜单 · 分组 + 内缩分割线 + 纯黑对勾 |

所有 PNG 均为完全离线渲染（`file://`，零外部请求），由 `render.py` 一键复现。

---

## 1. 设计 Token（唯一取值表）

### 1.1 颜色

| Token | 值 | 用途 | Compose 建议命名 |
|---|---|---|---|
| `canvasMorning` | `#FFFFFF` | 晨白主画布 | `ShufangColors.canvasMorning` |
| `canvasCool` | `#F2F2F7` | 冷灰白画布（列表分组 / 收藏 / 日志） | `canvasCool` |
| `canvasOled` | `#000000` | OLED 纯黑画布 | `canvasOled` |
| `surfaceOled` | `#1C1C1E` | OLED 浮层 / 卡片 | `surfaceOled` |
| `surfaceMorning` | `#FFFFFF` | 卡片 / Sheet 表面 | `surfaceMorning` |
| `textPrimary` | `#000000`（OLED `#FFFFFF`） | 主文字 | `textPrimary` |
| `textOledBody` | `#E5E5EA` | OLED 阅读正文（非纯白，降眩光） | `textOledBody` |
| `textSecondary` | `#8E8E93` | 辅助微字 / 进度 / 域名 / 作者 | `textSecondary` |
| `textTertiary` | `#C7C7CC` | 极淡 `…`、chevron | `textTertiary` |
| `hairline` | `rgba(0,0,0,.10)` → `#000 @ 10%`（0.5dp） | 内缩细分割线 | `hairline` |
| `hairlineSoft` | `rgba(0,0,0,.08)` | 卡片描边 / 玻璃浮层描边 | `hairlineSoft` |
| `hairlineOled` | `rgba(255,255,255,.14)` | OLED 浮层描边 | `hairlineOled` |
| `accentBlue` | `#007AFF`（OLED `#0A84FF`） | 克制强调：章节小标题、进度起点、链接语义 | `accentBlue` |
| `semanticGreen` | `#34C759` | 2xx 状态点、开关 ON | `status2xx` |
| `semanticOrange` | `#FF9500` | 4xx 状态点 | `status4xx` |
| `semanticRed` | `#FF3B30` | 5xx / 删除 | `status5xx` |
| `heroIndigo` | `#1B2638` | 主页「继续阅读」主卡（取自《朝闻道》书封主色深靛） | `heroPalette`（运行时从书封 Palette 取色并夹到冷色范围） |
| `goalCard` | `#FAFAFC` | 主页阅读目标卡片底 | `goalCard` |
| `chipFill` | `#F2F2F7` | 浅灰胶囊 / 方法标签 / 密码按钮底 | `chipFill` |
| `segTray` | `#E7E7ED` | iOS 分段控件底槽 | `segTray` |
| `menuGlass` | `rgba(250,250,252,.92)` + `#FFFFFF` 兜底 | 弹出菜单高可读毛玻璃 | `menuGlass` |

**🚫 禁止出现**：米黄 / 暖黄 / 陶土红 / 豆绿背景块、大面积渐变横幅、多余角标徽章、黑重脏阴影。
注：真实书封图（`机器会思考吗` 原始封面为暖纸色）属于**原始封面资产**，不视为 UI 底色；UI 表面与卡片本身零米黄。

### 1.2 字体与字阶

| 角色 | 字号 / 行高 | 字重 | 字距 | 字体 |
|---|---|---|---|---|
| 大标题（主页 / 书架 / 收藏 / 日志） | 32 / 38 dp | Bold 700 | −0.4 dp | 系统无衬线（原型用 Noto Sans SC 本地包） |
| 主页英雄卡书名 | 23 / 27.6 dp | Bold 700 | +0.2 dp | 无衬线 |
| 阅读器章标题 | 25 / 32.5 dp | Regular 400 | +1.0 dp | 霞鹜文楷 |
| 阅读器正文 | 17 / 32.64 dp（行高 1.92） | Regular 400 | +0.15 dp | 霞鹜文楷；首行缩进 2em，两端对齐 |
| 页面 / Sheet 标题 | 17 / 24 dp | SemiBold 600¹ | −0.2 dp | 无衬线 |
| 分区标题 | 16 / 22 dp | SemiBold 600¹ | −0.1 dp | 无衬线 |
| 卡片主标题（OG / 列表） | 15.5–17 dp | SemiBold 600¹ | −0.15 dp | 无衬线 |
| 列表项 / 设置行 / 菜单项 | 15 dp | Medium 500 | 0 ~ −0.05 dp | 无衬线 |
| 按钮 | 17 dp（小胶囊 13.5–14 dp） | SemiBold 600¹ | +0.2–0.3 dp | 无衬线 |
| 辅助微字 / 进度 / 域名 / 时间 | 10.5–13 dp | Regular 400 | 0 ~ +0.2 dp | 无衬线，`#8E8E93`，数字 `tabular-nums` |
| 统计大数字 `0:00` | 44 / 44 dp | Bold 700 | −1.6 dp | 无衬线，`tabular-nums` |

¹ 原型环境仅打包 Noto Sans SC 400 / 500 / 700 三档字重，600 语义位置以 700 渲染；**Compose 落地统一用 `FontWeight.SemiBold`（600）**（大标题与数字保持 Bold 700）。

字体资产（`ui-prototype/assets/fonts/`）：
- 界面：`NotoSansSC-{Light,Regular,Medium,Bold,Black}.otf`（系统无衬线替身；Android 端直接用 `FontFamily.SansSerif` → 思源黑体 / 系统默认）
- 阅读正文：`lxgw_wenkai.ttf`（霞鹜文楷，SIL OFL 1.1，取自 `shufang-reader/app/src/main/res/font/lxgw_wenkai.ttf`）

### 1.3 圆角（严格遵守，不额外加圆角）

| 元素 | 圆角 | 备注 |
|---|---|---|
| 书封封面 | **4 dp** | 近直角精装书感；禁止 12–16dp 大圆角「卡片化」 |
| 内容卡片 / OG 卡片 / 纯白小卡 | **20 dp**（G2 连续圆角） | 可用 26 dp 用于主页主卡 / 目标卡 |
| 主页英雄卡 / 阅读目标卡 | **26 dp** | G2 连续圆角 |
| 底部 Sheet | **顶部 28 dp + 底部 0 dp** | 贴边直角；抓手 36×5 dp 全圆 |
| 悬浮 TabBar | **29 dp（全胶囊）** | 选中药丸 22 dp；圆形按钮 50% |
| 弹出菜单 | **24 dp** | G2 连续圆角 |
| 按钮 / 胶囊 | **高度 ÷ 2** | 全宽主按钮 52 dp → 26 dp |
| 分割线 / 表格 | **0 dp** | 0.5 dp 方直线，列表左内缩 14–16 dp |

### 1.4 间距与栅格

- 页面左右安全边距：**20 dp**（阅读器正文 26 dp；日志卡片 16 dp；Sheet 内容 20 dp）
- 栅格：2 列书封：`20 + 164 + 22 + 164 + 20 = 390 dp`
- 基础间距阶：4 / 6 / 8 / 10 / 12 / 14 / 16 / 18 / 20 / 24 dp
- 触控目标：最小 **44 × 44 dp**（圆形按钮 38 dp 视觉 + 8 dp 命中扩展；阅读器四角按钮 44 dp；TabBar 单项 78×44 dp）
- 顶部状态栏：47 dp；大标题顶栏：58 dp（标题基线居中对齐 38 dp 圆钮）
- 底部悬浮 TabBar：`244 × 58 dp`，水平居中，`bottom = 22 dp`（占宽 62.6%），左右各留 73 dp

### 1.5 阴影（零脏影原则）

| 场景 | 阴影配方（dp / 透明度） |
|---|---|
| 书封（双层贴地接触影） | `0 1 1.5 rgba(12,20,34,.24)` + `0 3 6 rgba(12,20,34,.10)` + `0 14 26 -8 rgba(12,20,34,.20)`；底部椭圆接触影 `height 10dp, blur 2dp, rgba(12,20,34,.20)` |
| 悬浮玻璃按钮 | `0 1 2 rgba(0,0,0,.04)` + `0 6 16 rgba(0,0,0,.06)` + `inset 0 1 0 rgba(255,255,255,.85)` |
| TabBar 胶囊 | `0 1 2 rgba(0,0,0,.04)` + `0 10 28 rgba(0,0,0,.09)` + `inset 0 .5 0 rgba(255,255,255,.9)` |
| 选中药丸 | `0 1 2 rgba(0,0,0,.06)` + `0 4 12 rgba(0,0,0,.09)` + `inset 0 .5 0 #FFF` |
| 阅读器浮层 | `0 1 2 rgba(0,0,0,.05)` + `0 6 18 rgba(0,0,0,.08)` |
| 弹出菜单 | `0 24 60 -12 rgba(0,0,0,.26)` + `0 4 14 rgba(0,0,0,.08)` + `inset 0 .5 0 rgba(255,255,255,.95)` |
| Sheet | `0 -10 40 rgba(0,0,0,.12)` |
| 卡片 | **无投影或仅 0 1 2 rgba(0,0,0,.03)**；靠 `#FFF` 与底色色差 + 0.5dp 线区分 |

### 1.6 图标

- 统一 **24×24 viewBox、1.5 dp 线宽、round cap / round join**，SF Symbols / Lucide 极细线风格；仅省略号用实心圆点（r=1.55）。
- 图标库（`index.html` 内 `<symbol>`）：`i-home / i-grid / i-search / i-plus / i-list / i-x / i-bookmark / i-chev-left / i-chev-right / i-ellipsis / i-check / i-export`。
- 状态栏信号 / Wi-Fi / 电池为自绘 SVG，1.1–1.55 dp 线宽，随文字色继承。
- Compose 落地：建议 `mochi-compose` 内置线性图标优先；缺项用 `ImageVector.Builder` 按 24dp 网格、1.5dp stroke 复刻，禁止混用 Material 实心粗图标。

---

## 2. 全局核心组件规范

### 2.1 虚拟精装书皮层（`BookCover`）

**唯一允许的书封渲染方式**，用于主页主卡、之前读过、书架 2 列、列表视图。

| 层 | 规格（以 164×236 dp 书封为基准，等比缩放） |
|---|---|
| 底层图 | `ContentScale.Crop`；裁切锚点按封面提供（`cover_zhaowendao` 顶部对齐；`cover_guide` 底部对齐） |
| 圆角 | `4 dp`（`RoundedCornerShape(4.dp)`） |
| 书脊折痕 | 左侧 `x=0..1dp` 淡暗 `#000 @ 22%` |
| 紧挨微高光 | `x=1..2dp` 白色 `@ 34%` |
| 书脊过渡 | `x=2..7dp` 淡暗渐变 `#000 @ 10% → 0` |
| 纸质感柔光 | 顶部 `white @ 6% → 0`（前 20% 高度）+ 底部 `black @ 5%`；叠加 1px 间隔 `white @ 2.2%` 细条纹 |
| 内描边 | `inset 0 0 0 0.5dp #000 @ 16%` + `inset 0 0 0 1dp #FFF @ 10%`（防白封融底） |
| 双层贴地影 | 见 1.5；底部椭圆接触影可用 `Modifier.shadow` + 渐变椭圆层实现 |

Compose 骨架：

```kotlin
@Composable
fun BookCover(model: BookCoverModel, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width, height)
            .shadow(4.dp, RoundedCornerShape(4.dp), clip = false) // + 业务层自定义双层 ambient/spot（见 1.5）
            .clip(RoundedCornerShape(4.dp))
    ) {
        AsyncImage(model = model.image, contentDescription = model.title,
            contentScale = ContentScale.Crop, alignment = model.cropAnchor, modifier = Modifier.fillMaxSize())
        // 书脊折痕 / 微高光 / 纸感柔光 / 0.5dp 内描边：Canvas 或 drawWithCache 一次绘制
        BookSpineOverlay(Modifier.matchParentSize())
    }
}
```

### 2.2 窄居中 Liquid Glass 悬浮 TabBar

- 尺寸：`244 × 58 dp`，圆角 29 dp，水平居中，`bottom = 22 dp`；`padding: 7dp 6dp`。
- 材质：`white 64%` + 背景模糊 `blur 26dp / saturate 180%` + `0.5dp rgba(0,0,0,.08)` 描边 + 顶部 0.5dp 内高光。
- 3 键等宽（各 77.3 × 44 dp）：**主页（house）/ 书架（grid）/ 搜索（magnifier）**；图标 20 dp + 文字 10.5 dp Medium；未选中 `#6E6E73`。
- 选中态：**凸起微透小药丸 78 × 44 dp，圆角 22 dp**，底色 `white 94%`，黑色图标与文字（Bold），内高光 + 轻投影；过渡 `spring(stiffness = Spring.StiffnessMediumLow)`，不缩放整体胶囊。
- 键盘弹出时隐藏；滚动时保持悬浮不贴底；横向不铺满，两侧必须留白。

### 2.3 圆形玻璃按钮（`GlassCircleButton`）

- 38 × 38 dp 正圆（触控 44 dp），`white 72%` + blur(20dp) + 0.5dp 黑 8% 描边 + 轻环境影；激活态 `white 94%`。
- 图标 20 dp、1.5dp 线条、纯黑。
- 使用场景：书架右上「列表切换 / ＋导入」、日志右上「…」、列表页「网格切换 / …」。

### 2.4 顶栏大标题（`LargeTitleTopBar`）

- 高度 58 dp（状态栏 47 dp 之下）；左 20 dp，`32sp / Bold / -0.4sp`；右侧 38 dp 圆钮，间距 8 dp，右 20 dp。
- 滚动时可折叠为 17sp 居中标题 + 毛玻璃底栏（本原型仅展示展开态）。

### 2.5 底部 Sheet（顶圆底方）

- `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp)`，贴底。
- 顶部居中抓手 `36 × 5 dp`，圆角 3 dp，`#000 @ 18%`；标题 17sp SemiBold 居中，距抓手 11 dp。
- 内容左右 20 dp；行高 ≥ 54 dp；行间 0.5 dp 内缩分割线 `#000 @ 9–10%`。
- 出现动画：`slideInVertically` + 背景 scrim `rgba(0,0,0,.22)` 淡入；支持下拉关闭与点击遮罩关闭。

### 2.6 弹出菜单（`MochiDropdown`）

- 宽 212 dp，G2 24 dp 圆角，`rgba(250,250,252,.92)` + 纯白兜底 + blur(32dp) saturate(190%) + 0.5dp 描边 + 菜单阴影；`padding-block: 7dp`。
- 分组标签：11sp Bold `#8E8E93`，字距 +0.7，内边距 `7/16/4 dp`。
- 菜单项：高 40 dp，15sp Medium，左右 16/13 dp；右侧 15 dp 纯黑对勾（stroke 2.4），仅选中项显示。
- 分组间分割线：0.5 dp `#000 @ 10%`，左右内缩 14 dp。
- 锚点：右上角 `…` 按钮正下方 9 dp，右边距 16 dp；避让屏幕边缘。

### 2.7 阅读器浮层（防透字死线）

- **所有盖在正文上的按钮 / 胶囊**：底色 `rgba(255,255,255,.92)` 并以纯白实底兜底（OLED 用 `#1C1C1E @ 94%` + 实底），`0.5dp rgba(0,0,0,.08)` 描边，轻环境影；Compose 可实现为 `Surface(color = Color.White.copy(alpha = .92f))`（或 `.92f` 白叠于白底），**不得只依赖实时模糊**。
- 四角分工（iOS 27.2）：左上 `×`、右上独立书签、左下胶囊「返回上一位置」、右下 `…`；底部中间仅一根 150×2 dp 细进度条。
- 触控区：左右上下四角按钮 44 dp；左下胶囊文案 14sp Medium + 18 dp chevron；不显示页码文字。

---

## 3. 逐屏落地规格

### 3.1 屏幕 01 · 主页（晨白）

**截图**：`shots/01_主页_晨白.png`

**结构坐标（dp，390×844 画布）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 状态栏 | 0 | 0 | 390 | 47 | 9:41 + 信号/Wi-Fi/电池 |
| 顶栏（大标题「主页」） | 0 | 47 | 390 | 58 | 标题 x=20, y=57, 32sp Bold |
| 进度圆环 `0/30` | 284 | 57 | 38 | 38 | 轨道 `#E5E5EA` 2.6dp，中心 8.5sp Bold `#8E8E93` |
| 圆形头像 | 332 | 57 | 38 | 38 | `#F2F2F7` 底 + 0.5dp 描边 + 中性人形剪影 |
| 「继续阅读」主卡 | 20 | 115 | 350 | 182 | 圆角 26 dp，底色 `#1B2638`（深靛） |
| · 书封缩略 | 40 | 150 | 78 | 112 | 4 dp 精装皮层 |
| · 文案列 | 134 | — | — | — | kicker 11sp 白 55% + 书名 23sp Bold + 章节 12.5sp 白 70% |
| · 进度条 | — | — | 占满文案列 | 2 | 轨道白 18%，填充白 23% |
| · 圆形箭头 | — | — | 34 | 34 | 右下 16 dp，白 14% 底 + 白 20% 边 |
| 分区「之前读过」 | 22 | 317 | 346 | 25 | 16sp SemiBold；右侧「2 本」11.5sp `#8E8E93` |
| 之前读过小卡 ×2 | 20 / 201 | 351 | 169 | 80 | 间距 12 dp；纯白 + 0.5dp 描边 + 20 dp 圆角 |
| · 书封缩略 | — | — | 40 | 56 | 4 dp 精装皮层 |
| 阅读目标卡 | 20 | 447 | 350 | 252 | 底 `#FAFAFC`，0.5dp 描边，26 dp 圆角 |
| · 半圆弧仪表 | 97 | 464 | 196 | 100 | 弧半径 82，轨道 6 dp `#E5E5EA`，刻度点 1.4 dp `#DEDEE3`，起点蓝点 r=3.4 |
| · `0:00` | 97 | 515 | 196 | 44 | 44sp Bold，−1.6sp，`tabular-nums` |
| · 说明 | — | 565 | — | 16 | 「今日已读 0 分钟 · 目标 30 分钟」11.5sp `#8E8E93` |
| · 主按钮 | 39 | 628 | 312 | 52 | 全宽纯黑胶囊，圆角 26 dp，17sp SemiBold 白，右侧 18 dp chevron 白 85% |
| 悬浮 TabBar | 73 | 764 | 244 | 58 | 选中「主页」药丸 78×44 |

**状态与交互**
- 进入：继续阅读卡按书封 Palette 吸色（限冷色域，默认 `#1B2638`），文字对比度 ≥ 4.5:1。
- 点击主卡 / 黑色按钮 / 「继续阅读」→ 进入阅读器（屏 03 态）；点击之前读过小卡 → 跳到该书上次位置。
- 点 `0/30` 圆环 → 展开阅读目标设置；点 `…`（此处为头像）→ 设置入口（未在定稿中展开）。
- 目标为 0 时：弧线不填充，仅保留起点蓝点；>0 时白色/蓝色弧沿逆时针填充，中心数字实时更新 `mm:ss`（页面展示分钟统计 `0:00`→`0h30m`）。
- 长按书封 → `MochiContextMenu`（详情 / 标记已读 / 移除）。
- 列表可纵向滚动；TabBar 保持悬浮。下拉刷新不做（本地离线优先）。

**mochi-compose:0.6.6 组件建议**
- 底部导航：`mochi` 悬浮胶囊 TabBar（自定义 3 项 + 选中药丸）；过渡 `animateDpAsState` / spring。
- 主页主卡 / 目标卡：`MochiRoundedRectangle(radius = 26.dp)` 或 `Surface(shape = RoundedCornerShape(26.dp))`。
- 半圆弧仪表：Compose `Canvas`（`drawArc(startAngle = 180f, sweepAngle = -sweep)`，`StrokeCap.Round`）+ `Mochi` 图表组件（若含环形进度可直接复用）。
- 进度圆环：`Canvas` 双弧；无动画时 `sweep = 0`。
- 按钮：`MochiButton` / 自绘 `Surface` 全宽胶囊；触觉反馈 `HapticFeedbackType.LongPress` 轻触。

**Compose 注意**
- 主卡不要用渐变；使用单色 Palette 提取结果，并对色相做冷色夹取，避免从书封提取出米黄。
- 目标卡内按钮宽度应为卡片内宽 `350 − 2×18 = 314 dp`（原型实测 312 dp 含 0.5dp 边框）；Compose 用 `fillMaxWidth()` + `padding(horizontal = 18.dp)`。
- 使用 `Scaffold` 时不要把 TabBar 交给默认 `NavigationBar`；用 `Box` 底部对齐自定义悬浮胶囊。

**验收要点**：主卡书封不糊边；`0:00` 与弧线不重叠；底部胶囊宽约 62% 且居中；零米黄；两枚白卡有 0.5dp 描边而非脏影。

---

### 3.2 屏幕 02 · 书架（2 列无字大书封）

**截图**：`shots/02_书架_2列无字大书封.png`

**结构坐标（dp）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 状态栏 + 顶栏 | 0 | 0→105 | 390 | 105 | 大标题「书架」32sp Bold |
| 圆钮「列表切换」 | 286 | 57 | 38 | 38 | `i-list`，玻璃圆钮 |
| 圆钮「＋ 导入」 | 332 | 57 | 38 | 38 | 间距 8 dp |
| 极简分段 | 20 | 109 | 350 | 26 | `全部｜书籍｜应用｜收藏`，14sp；选中 Bold `#000`，其余 Medium `#8E8E93`；竖分隔 1×11 dp `#000 @ 14%`，间距 14 dp |
| 书封网格 | 20 | 149 | 350 | 536 | 2 列 × 164 dp，列距 22 dp，行距 12 dp |
| 单本封面 | — | — | 164 | 236 | 4 dp 精装皮层 + 双层贴地影 |
| 封面下信息条 | — | 385 | 164 | 26 | 左极小进度 11sp SemiBold `#8E8E93`；右淡灰 `…` 17sp `#C7C7CC` |
| 第二行封面 | — | 407 | 164 | 236 | 行距 12 dp；信息条至 695 |
| 悬浮 TabBar | 73 | 764 | 244 | 58 | 选中「书架」 |

**无字模式规则（死线）**
- 有真实封面（内置封面 / EPUB 提取封面）的书：**绝不渲染书名 / 作者文字**，封面下仅保留进度微字（`3%`、`12%`、`未读`）与淡灰 `…`。
- 无封面 TXT / MD：使用素净默认封面，书名排在默认封面内部（不额外挂文字行）。
- 本屏示例 4 本均使用真实资产：`朝闻道`（3%）、`灯下三笺`（12%）、`书房指南`（未读）、`机器会思考吗`（未读）。

**状态与交互**
- 分段切换：`全部`（默认）/ `书籍`（仅电子书）/ `应用`（迷你应用 1:1 图标，G2 22% 圆角）/ `收藏`（OG 网页收藏入口或聚合）；切换以 3 dp 横向指示或重排动画，不引入多余徽章。
- 点击封面 → 阅读器；长按封面 → `MochiContextMenu`（详情 / 移出书架 / 标记已读）。
- 点击封面下 `…` → 该书操作菜单（移动分组 / 导出 / 删除）；`…` 触控区 44 dp。
- 右上「列表切换」→ 切到屏 07 列表视图（`Mochi` 动画位移/交叉淡入）；「＋ 导入」→ 文件选择器（EPUB / PDF / TXT / MD / DOCX）或 `MochiBrowserSheet` 导入入口。
- 2 列与列表、无字模式是「展示方式」的三种互斥状态，由屏 07 的 `…` 菜单统一控制并持久化。

**mochi-compose:0.6.6 组件建议**
- 网格：`Mochi` 网格 / `LazyVerticalGrid(GridCells.Fixed(2))` + `Arrangement.spacedBy(22.dp)` + 内容 `padding(horizontal = 20.dp)`。
- 视图切换：`MochiDropdown` 存状态；`AnimatedContent` 在网格与列表之间切换。
- 封面：统一 `BookCover()`（见 2.1）。
- 圆钮：`GlassCircleButton`（2.3）。

**验收要点**：封面下没有任何书名文字；4px 圆角 + 书脊折痕/微高光/内描边肉眼可见；无黑重阴影；分段与 TabBar 不拥挤。

---

### 3.3 屏幕 03 · 阅读器（晨白 · 防透字呼出态）

**截图**：`shots/03_阅读器_防透字呼出态.png`

**结构坐标（dp）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 左上 `×` | 18 | 54 | 44 | 44 | 正圆，`white 92%` + 实底 + 0.5dp 描边 |
| 顶部居中章节「第一章」 | 0 | 67 | 390 | 16 | 12sp Bold，字距 +1.8 dp，`#007AFF` |
| 右上书签 | 328 | 54 | 44 | 44 | 独立圆钮，线框书签 21 dp |
| 正文流 | 26 | 104 | 338 | 707 | 霞鹜文楷 17 / 32.64 dp，两端对齐，首行缩进 2em |
| · 章标题「一碗豆花面」 | 26 | 104 | 338 | 32.5 | 25sp WenKai，字距 +1 dp，左对齐，下距 16 dp |
| 左下「返回上一位置」胶囊 | 18 | 728 | 134.6 | 44 | 圆角 22 dp；padding 左 11 / 右 16；chevr-left 18 dp + 14sp Medium |
| 右下 `…` | 328 | 728 | 44 | 44 | 正圆 |
| 底部进度条 | 120 | 820 | 150 | 2 | 轨道 `#000 @ 10%`，填充纯黑 23%，圆角 1 dp |

**正文排印**
- 字体：霞鹜文楷 Regular 17sp，行高 32.64sp（1.92），字距 +0.15sp，颜色 `#141416`（视觉纯黑但比 `#000` 柔和），`textAlign = Justify`，段落间距 13 dp，首行缩进 2em。
- 底色 `#FFFFFF`；章节小标题蓝色 `#007AFF` 仅此一处强调，不加背景块。
- 正文可向下继续滚动；截图为章首位置。

**状态与交互（iOS 27.2 四角分工）**
- 正文中央单击 → 呼出 / 隐藏四角浮层；屏幕左右边缘 25% 区域点击 → 上一页 / 下一页（翻页模式）或上滚 / 下滚（连续滚动模式）；长按文字 → 选择 / 高亮；双指点击不处理。
- 左上 `×` → 返回书架并回写阅读进度；右上书签 → 切换书签态（加入后图标实心 `#007AFF`，轻触觉反馈）；左下「返回上一位置」→ 回到上一次跳转前的位置，若无可回位置则置灰；右下 `…` → 展开 `MochiDropdown`（目录 / 书内搜索 / `Aa` 排版设置）。
- 底部进度条展示全书 / 当前章进度；本屏显示 23%。
- 浮层显示时隐藏系统状态栏（本屏无状态栏，保持沉浸）；隐藏浮层后正文重新铺满。

**防透字死线（必须）**
- 浮层底色：`white 92%` + **纯白兜底实底**（原型实现：`background: linear-gradient(rgba(255,255,255,.92),rgba(255,255,255,.92)), #FFFFFF`；Compose：`Surface(color = Color.White.copy(alpha = 0.92f))` 且父级无透明透底），`backdrop-filter: blur(22px) saturate(160%)`，`0.5dp rgba(0,0,0,.08)` 描边，轻环境影。
- 禁止仅用低透明度玻璃 / 实时折射直接盖在 WebView 或正文上；任何文字都不得从浮层内透出、糊成外星文。
- 已验证：本屏浮层下方正文被完全遮住，四角按钮与底部进度条均清晰可读。

**mochi-compose:0.6.6 组件建议**
- 阅读容器：`MochiBrowserSheet` 或自研 `AndroidView(WebView)` + 本地 `md_engine`；分页 / 连续滚动由 `md_engine` 负责，浮层为 Compose 覆盖层（不要塞进 WebView）。
- `…` 菜单：`MochiDropdown`（目录 / 书内搜索 / `Aa` 排版设置）。
- `Aa` 面板：`Mochi` 顶圆底方 Sheet（28 dp 顶圆），复用 2.5 规范。
- 书签按钮状态：`IconToggleButton` 自定义线性图标 + `animateColorAsState`；进度条 `Mochi` 进度/自绘 `Canvas`。

**验收要点**：浮层内零透字；四角分工与截图中位置一致；底部只一根 2 dp 细线；正文无溢出、无孤行标点压边；章节蓝仅 `#007AFF`。

---

### 3.4 屏幕 04 · 阅读器（OLED 纯黑）

**截图**：`shots/04_阅读器_OLED纯黑.png`

**结构坐标（dp）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 顶部极淡章节提示 | 0 | 58 | 390 | 16 | 12sp Medium，字距 +1.2，`#E5E5EA @ 46%`（≈ `#6E6E72`），居中「第一章 · 一碗豆花面」 |
| 正文流 | 26 | 96 | 338 | 708.5 | 霞鹜文楷 17 / 32.64，`#E5E5EA`，两端对齐，首行缩进 2em，段距 14 dp |
| 右下 `…` 圆钮 | 332 | 742 | 40 | 40 | `#1C1C1E @ 94%` + 实底，0.5dp `rgba(255,255,255,.14)` 描边，白 20 dp 省略号 |
| 底部缺口章节进度线 | 26 | 822 | 338 | 2 | 4 段等宽（段间距 4 dp），轨道 `#FFF @ 16%`，当前卷填充 `#E5E5EA @ 38%` |

**状态与交互**
- OLED 为三态主题之一（晨白 / 冷灰白 / OLED / 深石墨），由 `Aa` 面板或系统深色自动切换；**纯黑底 `#000000`**，正文 `#E5E5EA`（非纯白，降眩光）。
- 本屏为沉浸态：不显示四角完整浮层，仅保留右下极克制的 `…` 入口与顶部章节微字；单击正文中央呼出完整四角浮层（样式按 OLED 反色：浮层底 `#1C1C1E @ 94%–96%`，描边 `#FFF @ 14%`，图标 `#E5E5EA`，强调蓝 `#0A84FF`）。
- 缺口章节进度线：4 段代表四卷（或 4 个章节区间），当前段按页内进度填充；点击进度线可快跳。
- 阅读时屏幕常亮策略、护眼色仅作角落备选，不改变默认纯黑。

**mochi-compose:0.6.6 组件建议**
- 主题：`ShufangTheme` OLED 态 Token；阅读正文 `Text` 或 `WebView` 注色 `#E5E5EA`。
- 进度线：`Canvas` 分段绘制，段间隙 4 dp；`Mochi` 进度组件关闭波浪 / 骨架效果。
- `…` 按钮：同屏 03 的 44 dp 玻璃圆钮缩小版 40 dp；触控热区仍 44 dp。
- 章节提示：`Text` + `alpha = .46f`；滚动后随动更新章节名，不做背景条。

**验收要点**：底为真正 `#000000`（像素抽样 33,172/33,800 采样点）；无杂色灰块；正文对比度足够；顶部提示足够淡但可读；右下按钮不抢正文。

---

### 3.5 屏幕 05 · 网页收藏（OG 卡片 · 冷灰白）

**截图**：`shots/05_OG网页收藏卡片.png`

**结构坐标（dp）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 状态栏 + 大标题「收藏」 | 0 | 0→105 | 390 | 105 | 32sp Bold |
| 必应轻搜框 | 20 | 113 | 350 | 44 | 纯白，圆角 16 dp，0.5dp 描边，轻投影；左 18 dp 放大镜 + 14sp 占位「搜索网页或输入关键词（必应）」`#8E8E93` |
| 分组头 | 24 | 175 | 342 | 19 | 「最近收藏」13sp Bold `#6E6E73`；右「12 个网页」11.5sp `#8E8E93` |
| OG 卡片列表 | 20 | 202 | 350 | — | 纵向间距 11 dp |
| · 图文卡 | 20 | 202 | 350 | 133 | 纯白，G2 20 dp 圆角，内边距 14 dp，无脏影 |
| · 文本列 | 34 | — | 223 | — | 域名行（favicon 16 + 11.5sp `#8E8E93`）+ 标题 15.5sp SemiBold（2 行）+ 摘要 12.5sp `#6E6E73`（2 行） |
| · 缩略图 | 271 | 226.5 | 84 | 84 | 圆角 12 dp，`object-fit: cover`，内 0.5dp 描边 |
| · 无图兜底卡 | 20 | ~626 | 350 | 116 | 无缩略图，标题与摘要占满全宽，最小高 104 dp |
| 底部微说明 | 0 | 804 | 390 | 16 | 11sp `#A0A0A8` 居中「仅保存标题、摘要与缩略图 · 本地存储，离线可读」 |

**卡片内容（定稿示例）**
1. `github.com` — `shufang-reader · 随身书房 Android 客户端` — 摘要 2 行 — 右侧深炭代码缩略图。
2. `developer.android.com` — `应用架构指南 — Android Developers` — 冷蓝分层图缩略图。
3. `obsidian.md` — `Obsidian — A second brain, for you, forever` — 冷灰节点图缩略图。
4. `developer.apple.com` — `Human Interface Guidelines — Apple Developer` — **无图纯文字兜底**。

**状态与交互**
- 搜索框聚焦 → 键盘弹起，输入关键词 300 ms 防抖后触发**必应轻搜**（`OkHttp + Jsoup`，SSRF 防护、128 KB 上限、重定向校验，见 `og-cards/`）；回车直接搜索；清空显示最近收藏。
- 点击卡片 → 用 `MochiBrowserSheet` 内嵌浏览器打开原网页（离线时展示已保存标题 / 摘要 / 缩略图并提示离线）；长按卡片 → `MochiContextMenu`（复制链接 / 重新抓取 / 删除）。
- 无图兜底：抓取不到 `og:image` 或图片加载失败时，不保留空白方块，卡片自动切为全宽纯文字布局（本屏第 4 张）。
- 下拉刷新不做；列表底部可加入「加载更多」。

**mochi-compose:0.6.6 组件建议**
- 搜索框：`Mochi` 搜索组件或 `BasicTextField` + 自定义 16 dp 圆角 `Surface`；搜索建议列表用 `MochiDropdown`。
- 卡片：`MochiRoundedRectangle(radius = 20.dp)` 或 `Surface(shape = RoundedCornerShape(20.dp), color = White)`；缩略图 `AsyncImage` + `RoundedCornerShape(12.dp)`。
- 内嵌浏览：`MochiBrowserSheet`。
- 底部弹层：`Mochi` 顶圆底方 Sheet（用于收藏详情 / 标签编辑）。

**验收要点**：底色 `#F2F2F7`；白卡无脏影；标题 / 摘要不超 2 行不溢出；最后一张确为无图兜底；favicon 与域名齐全；搜索占位文案包含（必应）。

---

### 3.6 屏幕 06 · 日志中心 + 日志设置 Sheet

**截图**：`shots/06_日志中心与设置Sheet.png`

**背景层：日志页（冷灰白）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 状态栏 + 大标题「日志」 | 0 | 0→105 | 390 | 105 | 右上 38 dp 玻璃圆钮 `…`（日志设置入口） |
| iOS 分段控件 | 20 | 109 | 350 | 34 | 底槽 `#E7E7ED`，圆角 10 dp，内边距 2 dp；选中「请求日志」白底 8 dp 圆角 + 轻影；「应用报错」未选 |
| 日志摘要行 | 24 | 156 | 342 | 15 | 左「已记录 42 条 · 18.6 KB」；右「保留 14 天 · 上限 200 MB」；11.5sp `#8E8E93` |
| 日志卡片 | 16 | 179 | 358 | 350 | 白底，20 dp 圆角；行高 58 dp；行间 0.5 dp 分割线左内缩 14 dp |
| 日志行布局 | — | — | — | 58 | 状态点 8 dp → 方法标签 38×19 dp → 路径 13sp Medium / 时间 11sp → 右侧状态码 12sp Bold / 耗时 11sp |
| 状态点 | — | — | 8 | 8 | 2xx `#34C759` · 3xx `#007AFF` · 4xx `#FF9500` · 5xx `#FF3B30` |
| 方法标签 | — | — | 38 | 19 | 圆角 5 dp，底 `#F2F2F7`，9.5sp Bold `#48484A`，字距 +0.3，居中 `GET / POST` |
| 遮罩 scrim | 0 | 0 | 390 | 844 | `rgba(0,0,0,.22)`（点击关闭 Sheet） |

**前景层：日志设置 Sheet（顶圆 28 dp 底方 0 dp）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| Sheet 容器 | 0 | 446 | 390 | 398 | 白底；仅顶两角 28 dp；padding-top 8 dp，左右 20 dp |
| 抓手 | 177 | 454 | 36 | 5 | `#000 @ 18%`，圆角 3 dp |
| 标题「日志设置」 | 20 | 470 | 350 | 24 | 17sp SemiBold 居中 |
| 设置行组 | 20 | 500 | 350 | ~232 | 4 行，最小高 54 dp（实测首行 60 dp），行间 0.5 dp `#000 @ 9%` |
| · 记录日志 | — | — | — | — | 主标签 15sp Medium；副文案 11sp `#8E8E93`；右侧开关 51×31 dp，ON `#34C759` 旋钮 27 dp |
| · 省略大载荷 | — | — | — | — | 同上；副文案「超过 4 KB 的请求与响应体仅保留摘要」 |
| · 自动删除 | — | — | — | — | 右侧值「14 天」15sp `#8E8E93` + 17 dp chevron `#C7C7CC` |
| · 日志大小上限 | — | — | — | — | 右侧值「200 MB」+ chevron |
| 说明微字 | 20 | ~717 | 350 | 15 | 11sp `#8E8E93`「按时间与大小先到先删；两项同时设置时，哪个先达到就先按哪个删。」 |
| 导出分组标签 | 20 | 756 | 350 | 15 | 11.5sp SemiBold `#6E6E73`「导出日志 · 已脱敏」，字距 +0.5 |
| 导出胶囊 ×3 | 20 | 779 | 110.7 / 110.6 / 110.6 | 42 | 间距 9 dp；底 `#F2F2F7`；圆角 21 dp；13.5sp SemiBold；15 dp 导出图标 + `JSON / TXT / Markdown` |

**状态与交互**
- 点击日志页右上 `…` 或底部设置入口 → 弹出本 Sheet（`slideInVertically` + scrim 淡入）；下拉抓手、点 scrim、返回键关闭。
- 「记录日志」总开关默认关闭；开启后立即开始记录网络请求 + 崩溃堆栈，默认**永久保留**（上限 / 时间未设定时为 ∞）。
- 「省略大载荷」ON：请求 / 响应体超过 4 KB 时仅保留摘要、大小、路径；OFF：保留脱敏后完整载荷（仍受 128 KB 等上限约束）。
- 「自动删除」点击 → 展开选项（永久 / 1 天 / 7 天 / 14 天 / 30 天 / 自定义）；「日志大小上限」→（不限 / 50 MB / 100 MB / 200 MB / 500 MB / 自定义）。两项同时设置时 **OR 先到先删**（时间到期或体积超限，谁先达到按谁 FIFO 删除）。
- 导出 `JSON / TXT / Markdown` → 生成**脱敏后**的日志报告（`LogExporter`），调用系统分享 / 保存文档（`ACTION_CREATE_DOCUMENT`）；导出中按钮显示加载态并禁用重复点击。
- 分段「请求日志 / 应用报错」切换背景列表数据源；报错列表为堆栈条目（附 R8 `mapping.txt` 还原后的类名 / 行号）。
- 日志行点击 → 展开详情 Sheet（请求头 / 响应头 / 摘要，敏感字段打码）；长按 → 复制该条。

**mochi-compose:0.6.6 组件建议**
- 背景页面：`LazyColumn` 日志卡片 + `Mochi` 分段控件（或 `SingleChoiceSegmentedButtonRow` 定制）；状态点 `Box` 8 dp 圆形。
- 设置 Sheet：`Mochi` 顶圆底方 Sheet（`MochiBottomSheet`，radius top 28 dp）；行控件用 `Switch`（定制 `#34C759` 轨道 + 27 dp 白钮）与 `Row` + chevron。
- 导出按钮：`MochiButton` 胶囊 / `Surface(onClick)`；图标统一线性导出箭头。
- 状态管理：`LogCenterViewModel` 暴露 `LogCenterUiState(recording, redactLargePayload, retentionDays, sizeLimitMb, tab, entries, exporting)`；与 `diagnostics/` 模块的 `LogRetentionEngine` / `LogExporter` / `LogRedactor` 直接对接。

**验收要点**：Sheet 顶圆 28 dp、底严格直角贴边；抓手居中；开关、数值、导出胶囊完整不溢出；背景日志状态点颜色为语义四色；零多余徽章；截图内无重叠文字。

---

### 3.7 屏幕 07 · 书架列表视图 + `…` 弹出菜单

**截图**：`shots/07_列表视图与弹出菜单.png`

**列表本体（晨白）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 状态栏 + 大标题「书架」 | 0 | 0→105 | 390 | 105 | 右上双圆钮：`i-grid`（切回网格）+ `…`（激活态 `is-active`） |
| 列表容器 | 20 | 111 | 350 | 600 | 4 项，每项高 150 dp，无分割线（靠大留白呼吸） |
| 列表项 | 20 | 111 + n×150 | 350 | 150 | 左书封 74×106 dp（4 dp 圆角 + 精装皮层） |
| 书名 | 110 | 133 (+n×150) | 260 | 23 | 17sp SemiBold，−0.15 dp；超长单行省略 |
| 作者行 | 110 | +28 | 260 | 18 | 12.5sp `#8E8E93`「Muse · 科幻 · 21.4 万字」 |
| 底部行 | 110 | item 底部 | 260 | 20 | 左：进度 `已读 3%`（11.5sp `#8E8E93`）或 `✓ 已读完`（13 dp 纯黑对勾）；右：淡灰 `…` 18sp `#C7C7CC` |
| 悬浮 TabBar | 73 | 764 | 244 | 58 | 选中「书架」 |

**弹出菜单（`…`）**

| 元素 | x | y | 宽 | 高 | 说明 |
|---|---|---|---|---|---|
| 菜单容器 | 162 | 104 | 212 | 320.5 | G2 24 dp 圆角；`rgba(250,250,252,.92)` + 白实底兜底 + blur(32dp)；右侧距屏 16 dp |
| 分组标签「展示方式」 | — | — | — | 15 | 11sp Bold `#8E8E93`，字距 +0.7 |
| 选项 | — | — | 210 | 40 | 网格 / 列表（选中 ✓）/ 无字模式 |
| 分割线 | — | — | 184 | 0.5 | 左右内缩 14 dp，`#000 @ 10%` |
| 分组标签「排序方式」 | — | — | — | 15 | 11sp Bold `#8E8E93` |
| 选项 | — | — | 210 | 40 | 最近阅读（选中 ✓）/ 书名 / 作者 |

**状态与交互**
- 点击右上 `…` 打开 / 关闭菜单；点击菜单外任意处或按返回键关闭；菜单出现：`scaleIn(0.92→1) + fadeIn`，锚点右上。
- 选择「展示方式」：网格（屏 02）/ 列表（本屏）/ 无字模式（列表仍显示书名，网格态隐去书名——与列表区分：列表始终显示书名作者，无字模式仅影响网格封面挂字策略）。选择后立即生效并持久化，菜单关闭。
- 选择「排序方式」：最近阅读 / 书名 / 作者（中文按拼音排序）；当前选中项加对勾；切换带列表位移动画。
- 列表项点击 → 阅读器；点底部 `…` → 该书 `MochiContextMenu`（详情 / 移除 / 导出）；长按整项 → 多选模式。
- 右上 `i-grid` → 切回 2 列网格。

**mochi-compose:0.6.6 组件建议**
- 列表：`LazyColumn` + 每项 150 dp；封面 `BookCover(74×106)`。
- 弹出菜单：`MochiDropdown`（分组 + 单选 + 内缩分割线 + 对勾）；`MochiContextMenu` 用于列表项长按 / `…`。
- 菜单玻璃：`Modifier.graphicsLayer { renderEffect = ... }` 或 `mochi` 内置模糊容器；必须叠加 92% 冷白实底，禁止实时折射 `third_party:backdrop`。

**验收要点**：菜单完全不透字（92% + 纯白兜底）；分组标签 / 选项 / 分割线 / 对勾四级清晰；列表四项不溢出；`已读完` 对勾为纯黑细线 2.2 dp；选中 `列表` 与 `最近阅读` 各有一枚对勾。

---

## 4. 跨屏交互与动效总表

| 场景 | 手势 / 触发 | 反馈 / 动效 | 落地组件 |
|---|---|---|---|
| 主页 / 书架 / 搜索切换 | 点 TabBar | 选中药丸弹簧位移 250 ms（`Spring.StiffnessMediumLow`）+ 图标颜色过渡 + 轻触觉 | `Mochi` 悬浮 TabBar |
| 打开书籍 | 点书封 / 主卡 / 主按钮 | 共享元素书封放大（`SharedTransitionLayout`），260 ms `FastOutSlowIn` | Compose Shared Transition |
| 阅读器呼出浮层 | 正文中央单击 | 浮层 180 ms fade + 轻微 scale(0.96→1)；状态栏隐藏 / 显示 | Compose `AnimatedVisibility` |
| 翻页 / 滚动 | 左右边缘点按 / 垂直滑动 | 连续滚动无回弹深渊；右侧 2 px 刻度轨（md-engine） | `md_engine` + WebView |
| 呼出 `Aa` / 日志设置 | 点 `…` / 设置入口 | Sheet `slideInVertically` 320 ms + scrim fade；下拉关闭 | `Mochi` 顶圆底方 Sheet |
| 弹出菜单 | 点 `…` | 菜单 `scaleIn(0.92→1, transformOrigin = TopEnd)` + fade 160 ms；点外关闭 | `MochiDropdown` |
| 开关切换 | 点开关 / 整行 | 轨道颜色 200 ms，旋钮弹簧位移 + 轻触觉 | `Switch` 定制 |
| 长按书籍 | 长按 500 ms | `HapticFeedbackType.LongPress` + `MochiContextMenu` | `combinedClickable` |
| 导出日志 | 点胶囊 | 按钮进入 loading，完成后系统分享面板；失败 Snackbar | `LogExporter` + `SnackbarHost` |

**无障碍 / 触控**：所有可点元素语义标签齐全（`contentDescription`），最小触控 44 dp；对比度：正文 ≥ 7:1，次级文字 ≥ 4.5:1；支持系统字体缩放但大标题与网格固定尺寸需设上限（1.3×）防溢出。

---

## 5. 与 `mochi-compose:0.6.6` 的页面级映射

| 页面 / 组件 | 首选 mochi 组件 | 回退 / 自绘 | 备注 |
|---|---|---|---|
| 悬浮胶囊 TabBar | mochi 悬浮胶囊导航 | `Box + Row` 自绘 | 禁止 Material `NavigationBar` 铺满 |
| 顶圆底方 Sheet | mochi BottomSheet | `ModalBottomSheet` 定制 shape | 顶 28 dp / 底 0 |
| 弹出菜单 | `MochiDropdown` | `Popup` + 玻璃容器 | 禁用 `DropdownMenu` 默认白方块 |
| 长按菜单 | `MochiContextMenu` | `Popup` | 与 Dropdown 同视觉 |
| 内嵌浏览器 | `MochiBrowserSheet` | WebView 容器 | OG 卡片 / 导入网页 |
| 连续圆角矩形 | `MochiRoundedRectangle` | `RoundedCornerShape` | 书封 4 dp 例外（近直角） |
| 图表 / 仪表 | mochi 图表 / 环形进度 | `Canvas` | 主页半圆弧仪表 |
| 骨架 / 波浪 | mochi 波浪进度 / 骨架屏 | `Brush` 动画 | 加载态允许，静态稿不展示 |

> 任何 mochi 组件的具体参数名以 `mochi-compose:0.6.6` 实际 API 为准；若某组件缺失，以本文件数值自绘并保持同一 Token，不得引入第二种圆角或阴影风格。

---

## 6. 新增页面接入模板（保证不破坏一致性）

### 6.1 四步接入流程

1. **选态**：先确定页面属于哪一态（晨白 / 冷灰白 / OLED），只从 `ShufangTheme.colors` 取色，不新增色值；需要强调时只用 `#007AFF` 或纯黑。
2. **套骨架**：`Scaffold` 内容放进 `ShufangTheme`；顶部用 `LargeTitleTopBar`；底部若为一级页面，放 `ShufangTabBar`（窄居中 244×58、bottom 22）；二级页面用返回圆钮 / 关闭圆钮，不挂 TabBar。
3. **填组件**：列表 / 卡片 / 按钮 / Sheet / 菜单只能从第 2 节组件库选；先查是否已有 `mochi-compose` 对应组件。新组件先补进本文件第 2 节再写代码。
4. **验收**：跑离线截图脚本 + 逐张目检（见第 7 节），4 项 UI_GUIDELINES 自查全过才允许开 PR。

### 6.2 新页面 Composable 模板

```kotlin
@Composable
fun NewFeatureScreen(
    state: NewFeatureUiState,
    onEvent: (NewFeatureEvent) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    ShufangTheme {
        Box(Modifier.fillMaxSize().background(ShufangTheme.colors.canvasMorning)) {
            Column(Modifier.fillMaxSize()) {
                LargeTitleTopBar(
                    title = "新页面",
                    actions = { GlassCircleButton(icon = ShufangIcons.More, onClick = { onEvent(OpenMenu) }) },
                )
                // 20dp 页面边距；16dp 基础间距；卡片统一 20/26dp G2 圆角
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.items, key = { it.id }) { item ->
                        ContentCard(item) // 纯白 / 0.5dp 描边 / 无脏影
                    }
                }
            }
            if (onBack == null) {
                ShufangTabBar(selected = ShufangTab.Home, onSelect = { onEvent(SelectTab(it)) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp))
            }
            if (state.showSheet) {
                ShufangBottomSheet(onDismiss = { onEvent(CloseSheet) }) { /* 顶圆 28dp 底方 */ }
            }
        }
    }
}
```

### 6.3 新页面自检清单（缺一不可）

- [ ] 只使用第 1 节 Token；`grep` 无硬编码 `Color(0x…)` / 新圆角 / 新阴影。
- [ ] 三态（晨白 / 冷灰白 / OLED）全部可读，零米黄 / 暖黄 / 陶土红 / 豆绿底块。
- [ ] 圆角层级：书封 4 dp、卡片 20–26 dp、Sheet 顶 28 底 0、玻璃圆钮 50%、胶囊高度÷2。
- [ ] 覆盖在正文上的浮层满足 `white 92%` + 实底 + 0.5dp 描边，零透字糊字。
- [ ] 低频操作收进 `…` 菜单或 Sheet；主界面每屏只保留一个主行动（渐进式披露）。
- [ ] 所有可点元素 ≥ 44 dp 触控；中文排版字距 / 行高按 1.2 表。
- [ ] 图标全部 1.5 dp 线性 24 dp 网格，无实心混搭。
- [ ] `ci.yml` 严格静态检查通过；`release` APK 可编译；离线截图无外部请求、无 console error。

---

## 7. 离线渲染与验收记录

**渲染命令**

```bash
cd /workspace/shufang-modules/ui-prototype
python3 render.py
```

- 环境：Playwright Python + 本地 Chromium（`/workspace/.cache/ms-playwright/chromium-1140/chrome-linux/chrome`，`LD_LIBRARY_PATH=/workspace/build/chrome/libs/usr/lib/x86_64-linux-gnu`）
- 参数：`viewport = 390×844`，`device_scale_factor = 2`，`offline = True`，`locale = zh-CN`，`file://` 加载 `index.html`
- 路由守卫：除 `file:` / `data:` / `blob:` 外全部 `abort`
- 实测输出：
  - 7 张 PNG 均为 **780 × 1688 px RGB**
  - 外部请求：`[]`（零外链）
  - Console / Page error：`[]`
  - 字体：`Noto Sans SC 400/500/700 loaded`、`WenKai 400 loaded`（300/900 未用，按需加载）
  - 溢出检测：7 屏 **0 处元素越界**；文本容器 `scrollWidth ≤ clientWidth` 全部通过
  - 像素抽样：屏 01/02/03/07 主色 `#FFFFFF`；屏 04 主色 `#000000` + `#E5E5EA` 正文；屏 05 主色 `#FFFFFF` + `#F2F2F7`；屏 06 主色 `#FFFFFF`（Sheet）+ `#C7C7C7/#BDBDC1`（scrim 下的冷灰底）；无米黄 / 暖黄底色

**逐张人工目检（已执行，全部 `read_file` 看过原图）**

| 截图 | 目检结论 | 修复记录 |
|---|---|---|
| 01_主页_晨白 | ✅ 通过：标题 / 圆环 / 头像对齐；深靛主卡层次清晰；两张纯白小卡；半圆弧仪表 + `0:00` 居中不压线；全宽黑胶囊；胶囊 TabBar 居中留白充足 | 修正仪表 SVG 纵横比（原先弧线压住说明文字）后重拍 |
| 02_书架_2列无字大书封 | ✅ 通过：纯白底；4 本真实封面 4px 圆角 + 书脊折痕 / 微高光；**无任何书名文字**；仅 3% / 12% / 未读 + 淡灰 `…`；无脏影 | 无 |
| 03_阅读器_防透字呼出态 | ✅ 通过：霞鹜文楷正文 + 蓝色「第一章」；四角分工位置准确；浮层 92% 白 + 实底，**零透字**；进度条细线不压字 | 浮层加纯白兜底消除 8% 透字；正文截到自然句号并调整按钮 / 进度条位置 |
| 04_阅读器_OLED纯黑 | ✅ 通过：纯黑 `#000000` + `#E5E5EA` 字；顶部章节提示极淡；右下 `…` 克制；4 段缺口章节进度线与末行留出间距 | 去掉末段避免进度线压字；进度线下移 |
| 05_OG网页收藏卡片 | ✅ 通过：冷灰白底 + 纯白圆角轻搜框；3 张图文卡 + 1 张无图纯文字兜底；标题 / 摘要 2 行内无省略号截断；G2 20dp 圆角无脏影 | 精简首卡标题与摘要，消除省略号截断 |
| 06_日志中心与设置Sheet | ✅ 通过：背景分段 / 彩点 / GET·POST 标签 / ms 清晰；Sheet 顶圆 28dp 底方贴边；抓手 / 标题 / 2 开关 / 2 选择行 / 说明 / 导出 3 胶囊完整无溢出 | 无 |
| 07_列表视图与弹出菜单 | ✅ 通过：左大书封 + 右上书名作者 + 左下进度 / 对勾 + 右下淡灰 `…`；菜单 24dp 圆角 92% 冷白零透字；分组 / 内缩分割线 / 纯黑对勾准确 | 菜单底色由 86% 提到 92% + 纯白兜底，彻底消除背后文字透出 |

---

## 8. 资产清单与来源

| 资产 | 路径 | 来源 |
|---|---|---|
| 《朝闻道》真实封面 | `assets/covers/cover_zhaowendao.jpg` | 从 `/workspace/朝闻道.epub` 的 `OEBPS/images/cover.jpg` 解包（1170×2532） |
| 《机器会思考吗》真实封面 | `assets/covers/cover_machinethink.jpg` | 从 `/workspace/机器会思考吗.epub` 的 `OEBPS/images/cover.jpg` 解包（1170×2532） |
| 《灯下三笺》封面 | `assets/covers/cover_notes.jpg` | 复用 `/workspace/随身书房_Web版/images/`（660×1200） |
| 《书房指南》封面 | `assets/covers/cover_guide.jpg` | 复用 `/workspace/随身书房_Web版/images/`（660×1200） |
| OG 缩略图 ×3 | `assets/og/{github,android,obsidian}.svg` | 手绘扁平几何插画（冷炭 / 冷蓝 / 冷灰），离线渲染 |
| 界面字体 | `assets/fonts/NotoSansSC-*.otf` | 本地字库（`/workspace/build/covers2/fonts/`） |
| 阅读字体 | `assets/fonts/lxgw_wenkai.ttf` | `shufang-reader/app/src/main/res/font/lxgw_wenkai.ttf`（SIL OFL 1.1） |
| 图标 | `index.html` 内 `<symbol>` | 原创 24 dp 1.5 dp 线框，统一 SF Symbols / Lucide 风格 |

未改动 `/workspace/shufang-reader/` 任何文件；未改动 `/workspace/shufang-modules/` 其他轨道目录。

---

## 9. 与 UI_GUIDELINES.md 的对应与说明

| UI_GUIDELINES 条款 | 本定稿落实 |
|---|---|
| 三态色板 | 晨白（01/02/03/07）、冷灰白（05/06）、OLED 纯黑（04） |
| 字体：界面无衬线 / 正文霞鹜文楷 | 界面 Noto Sans SC（Compose 用系统无衬线），阅读正文 LXGW WenKai |
| 书架无字模式 + 精装皮层 | 02 全部 4 本仅进度微字 + `…`；4 dp 圆角 + 1 px 折痕 + 1 px 高光 + 2–3% 纸感 + 0.5 dp 内描边 + 双层影 |
| 窄居中 Liquid Glass TabBar | 244×58 dp，3 键，选中药丸凸起，左右留白 73 dp |
| 阅读器防透字 + iOS 27.2 四角分工 | 03 四角 44 dp 按钮 + 左下胶囊；92% 白 + 实底零透字；底部单根 2 dp 进度条 |
| 渐进式披露 | 书架低频操作进 07 的 `…` 菜单；日志设置进 06 底部 Sheet；Aa / 目录 / 搜索收进阅读器右下 `…` |
| 圆角纪律 / 零脏影 | 见 1.3 / 1.5；卡片仅 0.5 dp 描边 + 白底色差 |
| `mochi-compose:0.6.6` 优先 | 见第 5 节逐组件映射 |

**说明（原型与 Compose 的两个细节差异）**
1. 原型为静态屏，额外绘制了 iOS 状态栏与 01 屏顶栏头像（brief 要求），Compose 落地时状态栏由系统 `WindowInsets` 处理，不自绘。
2. 原型中 92% 磨砂浮层额外垫了一层纯白实底以保证任何渲染管线下零透字；Compose 端直接用 `Color.White.copy(alpha = 0.92f)` 表面即可达到同等效果（Compose 无 WebView 混合透底问题），但仍禁止在其下再叠实时折射。
