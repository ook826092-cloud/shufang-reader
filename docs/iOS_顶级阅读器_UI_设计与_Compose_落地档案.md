# iOS 顶级阅读器 UI 设计与 Compose 落地档案

> **调研日期**：2026-12-20（Asia/Shanghai）
> **目标**：为「随身书房」下一代 **Android 原生（Kotlin + Jetpack Compose）外壳 + WebView 正文渲染核** 提供可直接落地的视觉与交互规范。
> **样本**：**145 张**真实截图，覆盖 **45 个 App / 6 大品类 + Apple Books 专题**，全部保存在 `research/ios_readers_ui/screenshots/`，逐张校验过格式与分辨率，其中 **30+ 张**已用 `read_file` 亲眼核验。
> **原则**：只收真实截图（官方 App Store 高清预览图 / Apple 支持文档原图 / 9to5Mac、BetaProfiles 等媒体真机图 / 官网与 GitHub README 原图），不凑数、不脑补；拿不到或存疑的都在第 3.5 节和第 8 节如实标注。

---

## 0. 一页速览

1. **「高级感」不是某个特效，而是 7 条克制纪律**：纯白/纯黑底、颜色只属于内容；内容层与悬浮控件层分离；衬线正文 + 无衬线 UI 的字体双轨；24–28dp 页边距与 1.65–1.75 行高；1.5–1.75dp 线宽的统一图标与 44dp 热区；弹簧式微交互；**绝不装饰**——不加装饰线、不堆彩色角标、不给每张卡都加阴影。
2. **我们 v0.3 的「简陋」实测原因**：整屏米黄纸底 `#F4ECDC`（占 60% 面积）+ 陶土红 `#9A3B2E` 贯穿选中态与装饰线 + CSS 自绘纹理「假封面」+ 每张封面压 3 个彩色角标 + 卡片阴影叠层 + 阅读页首屏 1/3 被标题/引用框占掉。这些恰好全部踩在用户明确厌恶的审美红线上，也和 Apple Books / Readwise / Yomu / Matter 的纯白或纯黑阅读页正面相反。
3. **Apple Books 三个时代的关键差异**：
   - **iOS 18**：纯白 `#FFFFFF` + 实色底栏（5 个 Tab 图标 + 文字），阅读页呼出控件是右上 `X`、右下菜单，Themes & Settings 是底部圆角面板。
   - **iOS 26（Liquid Glass，2025-09-15 正式版）**：底栏变为**悬浮胶囊玻璃条**（滚动时收缩、内容从玻璃下穿过），Library 顶部按钮变圆形玻璃，阅读页 `X` 进入玻璃圆，面板与菜单带半透明层次。
   - **iOS 27.2（2026-10-26 正式版，build 24B119）**：阅读页**四角重新分工**——`X` 左上、书签右上（独立按钮，不再藏在菜单里）、返回左下（更大）、`…` 三点菜单右下（改成标准 Liquid Glass 菜单），底部新增阅读进度条（都是为 iPhone Duo 折叠屏铺路）。
4. **最值得像素级抄的 10 家**：Apple Books、Readest、Anx Reader、Yomu、Readwise Reader、Matter、Reeder（新版）、GoodLinks、Libby（阅读页）、Bear / Obsidian（纯白留白）。
5. **冷门绝技**：起点读书「本章说」段末评论气泡、Readwise 高亮上悬浮白胶囊、Anx 长按取词「浮动条 + 色点」、iA Writer 焦点模式、GoodLinks/iOS 原生长按毛玻璃菜单、Kobo 亮度+Tone 一屏设置、Readest 色点嵌在选区下方、Matter 纯黑 Queue「一屏一条」。
6. **避坑**：多看阅读（橙渐变 + 暖米黄纸页）、番茄小说（粉紫营销 + 拥挤档案卡）、掌阅/豆瓣阅读（模板化海报详情）、Craft（奶油暖黄底，结构可抄色不可抄）、MapleRead CX / KyBook 3 / FBReader（iOS 6 拟物皮革/亚麻/木纹）。
7. **Android 落地一句话**：**凡是「看起来像 App」的层（底栏、悬浮工具栏、设置 Sheet、目录抽屉、转场、触感、图标）全部 Compose 原生画；只有正文排版（EPUB/PDF/MD 的文字流、分页、高亮渲染）交给 WebView。** 玻璃模糊用 Haze 2（`haze-blur` / `haze-glass`）+ API 31+ `RenderEffect`，低版本降级为高不透明度实色胶囊；对覆盖在 WebView 之上的悬浮条，优先用 WebView 内 CSS `backdrop-filter` 或原生半透明白 `rgba(255,255,255,.86)` + 发丝线（第 4.2 节详述原因）。

---

## 1. 核心洞察：为什么它们一眼高级，而我们纯 Web 版显得「简陋」

### 1.1 先把差距量化：v0.3 vs Apple Books（同一部手机、同一类屏）

下表的「v0.3 实测」来自 `/workspace/随身书房_shots/` 的截图取色；「Apple Books 实测」来自本档案下载原图取色（都是 PNG 无损像素采样，非目测）。

| 维度 | 随身书房 v0.3（纯 Web） | Apple Books / 顶级 iOS 阅读器 | 差距定性 |
|---|---|---|---|
| 阅读页底色 | **`#F4ECDC` 暖米黄**（占屏 60%） | **`#FFFFFF` 纯白**（iOS 18 / 26 / 27 阅读页实测均为 `#FFFFFF`） | 我们给整屏加了一层「手账滤镜」 |
| 强调色 | **`#9A3B2E` 陶土红**（选中环、滑杆、装饰短线、引用条全用它） | 阅读界面**几乎无强调色**；颜色只出现在高亮（黄 `#F8E8A0`）与红色 `SAMPLE` 小签（约 `#E83838`） | 我们把装饰色当主角 |
| 面板/卡片底 | `#FCF7EA` 奶油纸 + 羊皮纸分段按钮 | `#F2F2F7` 冷灰分组底或半透明玻璃上滑面板（见 `applebooks_support_themes_01.png`） | 面板也在「发黄」 |
| 书架背景 | `#F4ECDC` + 纸纹 + 灰褐进度线 | `#FFFFFF` 纯白；iOS 26 起底栏是悬浮玻璃胶囊 | 背景在抢内容 |
| 封面 | CSS 自绘纹理（横线/圆/点阵）+ 角标 `MD` `试读` `样张` 3 枚 + 封面内作者名 | 真实书封 2:3，圆角 2–4dp，无阴影或极浅阴影；封面下**仅一行 13pt 灰字**（`3%` / `SAMPLE` / `8 books`） | 假封面 + 角标堆叠=网页味 |
| 大标题 | 衬线 700 + 红色短横线装饰 | 系统衬线（New York）34pt Bold，**无任何装饰线** | 装饰线是噪音 |
| 阅读首屏 | 章节眉 + 大标题 + 红色短线 + 引用块 → 正文从约 1/3 屏才开始 | 11pt 灰色页眉（书名）+ 正文从约 1/10 屏开始；页码 11pt 灰居底 | 首屏被 UI 吃掉 |
| 行高 / 页边距 | 行高 1.85、左右 32px、段首缩进 2 字 | 单栏、正文占屏宽约 86%（左右各 ~24–28dp） | 行高略散、边距略挤（HTML px 与 dp 换算后需重标定） |
| 呼出控件 | 顶栏一条圆角白条 + 底部 Sheet；无模糊、无分层 | iOS 27.2：**四角分工**（X 左上 / 书签右上 / 返回左下 / … 右下）+ 底部进度条，全部落在拇指热区 | 控件位置没按手指排 |
| 图标 | CSS/字符图标，粗细不一 | SF Symbols 统一 1.5–1.8pt 线宽、24–28pt，44pt 热区 | 执行精度差距 |
| 空状态 | 书架底部一行提示文字 | 空列表用大标题 + 分组说明或直接给「Want to Read」卡片 | 信息架构差距 |

> **一句话**：v0.3 不是「做得少」，而是**做得多且都偏暖**——底色、强调色、封面、角标、阴影全在说话，于是阅读这个本该最安静的场景变成了一张手账海报。顶级 iOS 阅读器的共同动作是**把 UI 退到 0**，只让文字和书封留下。

### 1.2 「高级 iOS 味」的七个真正来源（带像素证据）

#### ① 底色纪律：纯白 / 纯黑，颜色只属于内容
- **证据**：Apple Books 阅读页三版均为 `#FFFFFF`；iOS 26/27 Home 浅色底 `#FEFEFE`；深色 Home `#050405`，阅读页深色与 Obsidian、Matter、ReadKit「Black」都是 `#000000`（真 OLED 黑）。Apple Books 的 Calm（米黄）/ Paper 只在 **Themes & Settings 的六主题色板**里作为**可选项**出现（见 `applebooks_support_themes_01.png` 六格色板），默认 Original 是纯白。
- **落地**：v0.3 的 `#F4ECDC` 应从「默认底色」降级为「可选主题之一（且默认不选）」；默认三套主题按用户定的来：**纯白 `#FFFFFF` / 极浅冷灰 `#F2F2F7` / OLED 黑 `#000000`**。任何暖色（纸暖、豆绿）只允许出现在「主题选择器」的 6 个预览格子里。

#### ② 两层结构：内容层 + 悬浮控件层（玻璃只给控件）
- **证据**：iOS 26 Library（`applebooks_ios26_guide_library_01.png`）里，书封区是纯白平面，底栏是一条**浮在内容之上的半透明胶囊**，内容可滚动到胶囊下面并透出模糊色；顶部「列表/更多」按钮是独立圆形玻璃。阅读页呼出后只有极小的玻璃圆（`X`）和玻璃菜单，**页面本身没有任何边框、阴影或卡片**。
- **反例**：v0.3 顶栏是一条实心白胶囊 + 底部 Sheet 也是实心奶油色，所有块都在同一平面「贴」上去；少了 iOS 那种「控件是浮在内容上的一层玻璃」的物理关系。
- **落地**：Compose 里用「内容层（LazyColumn / WebView）+ 控件层（Box overlay）」两层；控件层才允许模糊/玻璃/阴影，且每屏**最多一个悬浮控件组**。

#### ③ 字体双轨：正文衬线，UI 无衬线；字重与字号阶梯固定
- **证据**：Apple Books 正文用衬线（New York / Original），章节标题衬线 Bold，但所有 UI 文案（Home、Library、Continue、3%、SAMPLE、Audiobook · 1%）都是系统无衬线（SF），只靠 34 / 22 / 17 / 15 / 13 / 11 的字号与 Bold/Semibold/Regular 三档字重拉开层次；**没有一个导航文字是衬线**。
- **反观 v0.3**：阅读页正文与「章节标题 / 引用框 / Aa 面板标题」全是衬线，连 UI 标签「字体 / 行距 / 页宽与边距 / 翻页」也走衬线气质，且标题加 700 字重 + 红色短线，气质像纸书仿品而非 iOS。
- **落地**：Compose UI 层统一 `FontFamily.Default`（或思源黑体/HarmonyOS Sans），只给大标题可选 serif；WebView 正文才用衬线（宋体/Noto Serif SC）或黑体（用户可切）。

#### ④ 留白与光学比例：正文是主角，页边距按「手掌遮挡区」算
- **证据**：Apple Books 阅读页（`applebooks_support_reader_01.png`、`applebooks_ios18_guide_reader_01.png`）：左右边距约屏宽 7%（≈26–28pt），顶部书名页眉只占约 14pt，正文从 ~9% 高度处开始；正文行高约 1.45–1.55（西文），单栏不缩进，段间距约 0.7 行。中文章节（`duokan_store_04.png` 仅作排版参考）也把标题缩到小号。
- **反观 v0.3**：大标题占掉首屏 ~18%，引用块再占 ~12%，真正正文从 30% 以下才开始；行高 1.85 在 19px 字号下显得松散（中文推荐 1.65–1.75）。
- **落地**：正文起始线 ≤ 屏高 10%；页边距 24–28dp；章节标题字号 = 正文 1.5 倍以内且不加装饰线；引用块默认折叠成 `>` 行内样式或干脆去掉底色。

#### ⑤ 图标与热区：一套线宽、一个尺寸体系、四角分工
- **证据**：Apple Books iOS 27.2 把阅读页 4 个角落各司其职：`X`（左上）/ 书签（右上）/ 返回上一页（左下，明显加大）/ `…` 菜单（右下），底部再贴合一条极细进度条。按钮都是 44pt 圆或胶囊；图标线宽目测 1.6–1.8pt，与 SF Symbols 一致。GoodLinks 的长按菜单（`goodlinks_site_05.png`）也是标准 iOS 毛玻璃 + 4pt 圆角 + 9pt 内边距。
- **反观 v0.3**：Aa 面板顶部有 `X`，阅读页顶部又有返回 `<`，同一动作两个关闭口；右下角没有呼出菜单锚点，控件都堆在顶/底正中，拇指够不到。
- **落地**：统一 Lucide / Material Symbols Rounded，线宽 1.5–1.75dp，24dp 图标配 44dp 命中区；阅读页控制改成「四角分工」，单手拇指 70% 操作区（左下/右下）放最高频动作（返回/菜单）。

#### ⑥ 微交互与动效：弹簧、可中断、有触感
- **证据（画面可见）**：iOS 26 TabBar 滚动时收缩成小胶囊、回滚展开（Apple 官方描述：tab bars shrink when scrolling）；Apple Books 书封点开是**原位放大到阅读页**的 zoom 转场（ScreensDesign 记录其 transition 为「smooth zoom animation that maintains context」）；iOS 27.2 菜单从触发按钮处展开。系统级交互都带轻触感（Haptic）。
- **落地**：Compose 用 `spring(dampingRatio = 0.82f, stiffness = 380f)` 驱动 Sheet/TabBar；封面点击用 `SharedTransitionLayout`（Compose 1.7+）做 300ms zoom；高亮、翻页、呼出各给一次 `HapticFeedbackType.TextHandleMove / Confirm`；一切手势可中断（follow-the-finger）。

#### ⑦ 信息密度与「不装饰」：一屏只留一个重点
- **证据**：Apple Books Library 每本书下方最多一行 13pt 灰字（进度 / SAMPLE / 本数），绝不叠 badge；Matter Queue（`matter_queue_01.webp`）每条只给 来源 · 标题 · 摘要 · 作者，连缩略图都没有；Yomu Preferences（`yomu_store_05.png`）单页纯白分组表单，没有图标装饰；Readwise 高亮后只有一条白色胶囊菜单（`readwise_store_02.png`）。
- **反观 v0.3**：每张封面顶上有 `MD` 与 `试读/样张` 两个角标，封面内有纹理与作者名，封面下有书名 + 作者 + 进度条，共 7 层信息。
- **落地**：书封只允许 0–1 个角标（且用单色小字，不用彩色胶囊）；封面下最多两行（书名、作者或进度二选一）；取消装饰性横线/点阵/图形。

---

## 2. Apple Books 专章：iOS 18 → iOS 26 → iOS 27.2

> 说明：iOS 18 / iOS 26 的「Apple 支持文档图」来自 Wayback Machine 对 `support.apple.com/guide/iphone/read-books-iphc1af7c57/ios` 的 2024-11-14 / 2025-10-13 快照（页面自带版本标注），Current 组为 2026-12-20 抓取。iOS 27.2 行为由 9to5Mac、BetaProfiles、Apfelpatient 三源交叉确认，正式版 2026-10-26（build 24B119）。

### 2.1 版本演进总表

| 版本 | 时间 | 视觉系统 | 关键变化（有截图佐证） | 对应本地截图 |
|---|---|---|---|---|
| **iOS 18** | 2024-09 | 经典扁平 + 实色 TabBar | Books 相对 iOS 17 几乎不变，仅加「降价通知」（9to5Mac 2024-07-17）。Library：大衬线标题 + Collections 行 + 2 列网格 + **实色底栏**（Home / Library / Book Store / Audiobooks / Search）。阅读页呼出：**右上玻璃小圆 `X`**、右下菜单；Themes & Settings 底部面板。 | `applebooks_ios18_guide_library_01.png`、`_guide_reader_01.png`、`_guide_themes_01.png`、`ios18_home_01.png`、`ios18_home_dark_01.png`、`ios18_search_01.png`、`ios6_7_18_26_*_compare_*.png` |
| **iOS 26** | 2025-09-15 正式版 | **Liquid Glass** | 底栏变成**悬浮胶囊玻璃条**（5 Tab 收进一条胶囊，右侧另有独立圆形搜索钮），内容从玻璃下穿过；顶部按钮圆形玻璃化；阅读页 `X` 收进玻璃圆；Library 出现 `3%` 进度文字；Home 的 Continue 卡片带半透明材质。 | `applebooks_ios26_guide_library_01.png`、`_guide_reader_01.png`、`_guide_home_01.png`、`_guide_themes_01.png`、`ios26_home_01.png`、`ios26_home_dark_01.png`、`ios26_search_01.png`、`ios26_search_dark_01.png` |
| **iOS 27.2** | 2026-10-26 正式版（beta 3 2026-10-05） | Liquid Glass 收敛版 + iPhone Duo 适配 | 阅读页重排：**进度条**出现（右下/侧边细条 + 页脚）；右下菜单改标准 **Liquid Glass 三点菜单**（三行胶囊：Contents / Search / Themes & Settings 等）；**书签移出菜单 → 右上独立按钮**；`X` 移到**左上**；返回键移到**左下并加大**。Library 本身未改（APPDOOK）。 | `applebooks_support_reader_01.png`、`apple-books-ios-27-2-b3.jpg`、`apple-books-ios-27-2-betas.jpg`、`applebooks_ios27_2_betaprofiles_menu_01.jpg`、`applebooks_support_themes_01.png`、`applebooks_support_highlight_01.png` |

### 2.2 逐屏拆解

#### 2.2.1 Home（iOS 18 → 26 → 27.x）
- **构成**（`applebooks_support_home_01.png`、`applebooks_ios26_home_01.png`、`applebooks_ios18_home_01.png`）：
  - 左上大衬线标题 `Home`（约 34pt Bold），右上**阅读目标环**（圆环内 `3` / `15`，圆环为红色强调）与头像。
  - 第一段 `Continue`：横向滑动卡片，**整卡带 1px 细边界 + 约 12–14dp 圆角**，内容 = 小封面 + 标题（2 行截断）+ 作者 + `Audiobook · 1%` 灰字 + 右侧 `…`；iOS 26 起卡片底是半透明材质（棕灰/墨绿从封面色自动取的）。
  - 第二段 `Top Picks`：大编辑卡片（约 16dp 圆角，蓝/绿渐变底），白字标题 + 说明；右侧第二张卡露出半张（暗示横滑）。
  - 第三段 `Want to Read >`：小标题 + 一行灰说明。
  - 底栏 iOS 18 是**实色白条 + 顶部 1px 分割线**；iOS 26 是**悬浮玻璃胶囊 + 右侧独立搜索圆钮**。
- **可抄点**：① 大标题下直接是「继续阅读」而不是搜索框；② 每张 Continue 卡的进度是「格式 · 百分比」11–13pt 灰字；③ 横滑卡片在屏幕右缘一定露半张作为 swipe 提示；④ 阅读目标环只在右上角 28pt 大小，绝不做成大仪表盘。
- **别抄**：Top Picks 的运营大卡（我们没有书城内容，别造假活动图）。

#### 2.2.2 Library（书架）
- **构成**（`applebooks_ios18_guide_library_01.png`、`applebooks_ios26_guide_library_01.png`、`applebooks_guide_library_01.png`）：
  - 纯白底，左上大衬线 `Library`；右上 iOS 18 只有一个圆形 `…`，iOS 26 变为两个圆形玻璃按钮（列表/排序 + `…`）。
  - iOS 18 在标题下多一行 `Collections`（左侧三横线图标 + 右箭头）占一行高；iOS 26 把它收成顶部圆形按钮，网格得以上移。
  - 网格 **2 列**，左右页边距约 20pt，列间距约 16–20pt；封面 2:3，**圆角约 2–4dp**，几乎无阴影；封面下第一行是 13pt 灰色状态（`3%` / `SAMPLE` 红色小胶囊 / `8 books`），行尾 `…`。
  - SAMPLE 标签 = 红底白字小胶囊（约 11pt 高 18pt），是全屏唯一彩色标签。
  - iOS 26 `3%` 表示阅读进度，说明文字与 `…` 分列左右两端。
- **可抄点**：① 2 列大封面 + 极简底部信息；② 状态文案只用灰字，只有「试读」才用红色胶囊；③ 列表/网格/排序收进顶部圆形按钮，**不要常驻一行工具栏**；④ 封面圆角要小（2–4dp），大圆角会立刻显廉价。
- **落地到 Compose**：`LazyVerticalGrid(GridCells.Fixed(2))`，`contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)`，`horizontalArrangement = spacedBy(18.dp)`，封面 `aspectRatio(2f/3f)` + `RoundedCornerShape(3.dp)`，下方 Text 13sp `#8E8E93`。

#### 2.2.3 Reader——沉浸态与呼出态
- **沉浸态**（`applebooks_ios18_guide_reader_01.png`、`readwise` 对照）：只有正文 + 顶部 11pt 灰书名 / 章节 + 底部 11pt 页码（或 27.2 起进度条），左右 24–28dp 留白，**没有任何按钮常驻**。
- **呼出态（iOS 18/26）**：点屏幕中央 → 出现右上玻璃圆 `X`、右下菜单钮（两条横线 + 三点图标）；页面其余不变暗（或轻微变暗）。
- **呼出态（iOS 27.2）**：`applebooks_support_reader_01.png`、`apple-books-ios-27-2-b3.jpg`：
  - 左上 `X`（玻璃圆，44pt）
  - 右上**书签按钮**（独立，直接一键收藏）
  - 左下**返回上一位置**（圆角箭头，明显比旧版大，约 48pt）
  - 右下**三点 `…` 菜单**（标准 Liquid Glass 菜单：圆角 16–20dp、半透明材质 + 高斯模糊、每项一行胶囊）
  - **底部进度条**：细线 + 当前/剩余页数或百分比，紧贴安全区上方。
- **可抄点**：① 四角分工 + 底部进度条；② 菜单用「一行一项」的玻璃胶囊列表（见 `apple-books-ios-27-2-betas.jpg` 左右对比：旧气泡菜单有多列图标，新菜单是统一的三行胶囊）；③ 沉浸态永远不显示任何 chrome。
- **落地到 Compose**：`Box` 叠两层：底层 WebView 铺满；上层 `AnimatedVisibility` 四角 `IconButton`（44dp，背景 `Modifier.hazeBlur` 或半透明圆）+ 底部 `LinearProgressIndicator`（高 2dp，圆角 1dp，`#000` 20% 底 + `#000` 60% 进度）。点击 WebView 正文区域通过 JS bridge 通知 Compose 切换 chrome。

#### 2.2.4 菜单（右下 `…`）
- iOS 27.2 的标准 Liquid Glass 菜单（`apple-books-ios-27-2-betas.jpg` 右）是**一个沿触发按钮向上生长的圆角面板**，每项 44pt 高、左图标右文字、分组间 8pt 间距；旧版（左）是散落的多列气泡按钮，被取代。
- **可抄**：菜单项 = `Contents（章节名 + 百分比）` / `Search Book` / `Themes & Settings`；用 Compose `DropdownMenu` 自定义为玻璃材质（`hazeBlur` + 20dp 圆角），每项 `Row(Icon 22dp + Text 17sp + trailing 灰字)`。

#### 2.2.5 Themes & Settings（Aa 面板）
- **构成**（`applebooks_support_themes_01.png` 当前版；`applebooks_ios18_guide_themes_01.png` / `ios26_guide_themes_01.png` 旧版）：
  - **底部上滑面板**：顶部大圆角（约 24dp，连续曲率），顶部居中 36×5pt 抓手；背景为半透明浅色玻璃（页面在后面被压暗 40% 左右）。
  - 标题行：左侧 32pt 圆形玻璃 `X` + `Themes & Settings` 17sp Semibold。
  - **第一行分段控件**（胶囊分段，高约 36–40dp）：`A / A`（字号小/大）| 页面滚动/翻页切换图标 | 明暗对比图标（Light/Dark/Match）。
  - 亮度滑杆：两端太阳图标，轨道 4dp，拇指 28dp 白色圆片 + 浅阴影。
  - **六主题色板**（3×2）：`Original / Quiet / Paper / Bold / Calm / Focus`，每格约 70–76pt 方形圆角 14–16dp，内含大 `Aa` 预览 + 底部名称 13sp；选中态 = 2.5pt 黑色描边（不是红色！）。Quiet 深灰、Paper 米白、Calm 米黄、Focus 暖白——**暖色只在这里以选项出现**。
  - 底部通栏 `Customize` 胶囊（44pt 高，浅灰底 `#EFEFEF`，齿轮图标 + 文字居中）。
  - 点开 Customize 才是字体列表、粗体开关、行距/字间距/词间距/页边距四个滑杆、两端对齐、Reset Theme。
- **可抄点**：① 选中态用**黑色描边**而非彩色圈（v0.3 的红色选中环要改掉）；② 色板预览用真实 `Aa` 字形而非纯色圆点；③ 分段控件把三个不相关开关塞进一行胶囊，省高度；④ Customize 才展开高级滑杆，保持首屏 6 个主题一屏可见。
- **别抄**：六主题里的 Calm/Paper 默认色（用户不喜欢暖黄，只保留可选项且默认 Original 纯白）。

#### 2.2.6 目录 / 书签 / 高亮 / 笔记
- **高亮菜单**（`applebooks_support_highlight_01.png`）：长按选中文本 → 选区淡黄色，弹出的菜单包含高亮（5 色可选）、添加注记、复制、分享、搜索等；菜单是系统级浮层，与选区紧贴。
- **目录/书签/搜索**：在 iOS 27.2 里从右下 `…` 菜单进入 `Contents`（章节名 + 百分比）与 `Search Book`；书签按钮移到右上后直接生效；高亮/笔记在 Contents 弹层里有独立入口（Books 的 Contents 面板顶部有 目录 / 书签 / 高亮笔记 切换）。我们样本中未下载到 Contents 弹层的原图（诚实标注，第 8 节），但其结构是标准 iOS 半屏/全屏 `NavigationStack` 列表：分组 `Section`、行高 44pt、右侧页码灰字。

#### 2.2.7 搜索
- **证据**：`applebooks_ios18_search_01.png`、`applebooks_ios26_search_01.png` 及暗色版本：纯白/纯黑底，顶部大标题 `Search`，下方搜索框（灰底圆角 10dp）与分组建议列表；深色版为纯黑底 + 暗灰分组。
- **可抄**：搜索页不做「发现频道」；输入前只给最近搜索 + 热门建议，两段式列表。

#### 2.2.8 深色 / OLED 夜间
- **证据**：`applebooks_ios18_home_dark_01.png`、`ios26_home_dark_01.png`、`applebooks_ios6_7_18_26_home_compare_dark_01.png`；阅读深色最好看的是 `apple-books-ios-27-2-betas.jpg`（左侧）与 `applebooks_ios26_guide_reader_01.png`。
- **要点**：深色 Home 底接近 `#050405`（纯黑微暖），卡片是比底亮一档的 `#1B1518`–`#222428` 半透明材质；阅读深色底为纯黑，正文不是刺眼纯白而是约 `#FFFFFF` 90% 亮度；chrome 图标为灰白。对比 ReadKit 三模式（`readkit_store_03.png`）：Light `#FFFFFF` / Dark `#1E1E1E` / Black `#000000`——**阅读页用 Black，列表/设置用 Dark 的 `#1C1C1E`** 是最稳的 OLED 策略。

### 2.3 Apple Books 规则清单（可直接写进 UI Spec）
1. 默认阅读主题 = 纯白（Original）；暖色只作为可选主题，默认不选中。
2. 阅读页只有文字；无任何常驻按钮、无页边框、无卡片。
3. 呼出态四角分工：X 左上、书签右上、返回左下、`…` 右下；底部细进度条。
4. 面板顶部圆角 24dp；选中态黑色描边；按钮 44pt；分段控件一行胶囊。
5. Library 2 列大封，封面圆角 2–4dp，下方一行 13sp 灰字；唯一红色只给「试读」。
6. 底栏 iOS 26+ 风格：悬浮玻璃胶囊，滚动时收窄；不做通栏实色底 + 5 等分。

---

## 3. 全品类拆解：红榜 / 独门绝技榜 / 避坑榜

> 完整逐张清单见第 7 节（145 张，含尺寸与来源）。以下每家给出「定位 / 最强一招 / 最值得抄的 2–3 个细节 / 避坑点 / 本地截图」。

### 3.1 🏆 红榜（最值得像素级抄作业）

| 排名 | App | 定位 | 最强一招 | 最值得抄的细节 | 避坑点 | 截图 |
|---|---|---|---|---|---|---|
| 1 | **Apple Books** | 平台标杆 | 四角分工 + 纯白阅读页 + 玻璃控件层 | ① iOS 27.2 阅读页四角布局与进度条；② Themes & Settings 的六主题色板 + 黑色描边选中态；③ Library 每本书只留一行 13pt 灰字 | 暖色主题默认不启用；无需照搬书城运营卡 | `applebooks_support_reader_01.png`、`_support_themes_01.png`、`applebooks_ios26_guide_library_01.png` |
| 2 | **Readest** | 开源跨端（foliate-js 亲儿子） | 选中即出「色点 + 工具条」 | ① 高亮颜色圆点直接嵌在选区下方（`readest_store_04.png`）；② 翻译侧栏原文/译文分段对照（`readest_store_05.png`）；③ 脚注 popover 不离开当前页（`readest_footnote_popover_01.png`） | 营销底粉色/蓝渐变不要抄；桌面双栏仅平板 | 同左 |
| 3 | **Anx Reader** | 开源 Flutter 全能 | 长按取词浮条 + 双语对照 + 智能书架 | ① 取词条（翻译/复制/高亮/笔记/查询）带 5 个色点（`anxreader_store_04.png`）；② Reading Style 面板实时预览（`anxreader_store_05.png`，分组底 `#F2F1F6`）；③ 按进度/风格自动分组的书架构图（`store_01`） | 统计/热力图/AI 聊天别塞进阅读主流程 | `anxreader_store_01..06.png` |
| 4 | **Yomu** | 极简口碑神作 | 单页 Preferences + 纯白阅读 | ① Preferences 一页分组表单（`yomu_store_05.png`）；② 批注编辑页（日期/位置/摘录/Note/绿色 ✓，`yomu_store_04.png`）；③ 浅色阅读页纯白 `#FCFCFC` + 黄高亮（`store_01`） | 设置里绿色胶囊值控件略老派，建议改 SwiftUI 式灰底 pill | `yomu_store_01/02/04/05/06.png` |
| 5 | **Readwise Reader** | 稍后读天花板 | 高亮上的白色胶囊 + 极快手势 | ① 高亮后一条白胶囊（Highlight/Note/Copy/Translate/Look Up，`readwise_store_02.png`）；② 深色阅读页底部悬浮条（`readwise_anywhere_phone_01.webp`）；③ Inbox 卡片「来源 + 标题 + 摘要 + 时长」四行定式（`store_06`） | 功能极多，别学它把所有入口塞进 Home | 同左 |
| 6 | **Matter** | 长文审美标杆 | 纯黑 Queue「一屏一条」 | ① 每条 = 来源 · 标题 · 摘要 · 作者，无图（`matter_queue_01.webp`）；② 极黑底 `#000000` + 白字高对比；③ 朗读页与正文同一字号体系（`store_03`） | 深色为主，浅色同样简洁才不偏科 | `matter_queue_01.webp`、`matter_store_01/03.jpg` |
| 7 | **Reeder（新版）** | RSS / 稍后读 | 统一时间线卡片 | ① 单条卡片 = 来源图标 + 标题 + 摘要 + 缩略图 + 时间 + 讨论数（`reeder_store_02.png`）；② 阅读页暖纸 `#F4F1EC` + 衬线（`store_03`，注意我们改纯白）；③ 侧栏分组 Saved(Links/Later/Bookmarks/Favorites)（`store_01`） | 暖纸底色与用户审美冲突，抄排版不抄色 | `reeder_store_01/02/03.png` |
| 8 | **GoodLinks** | 极简稍后读 | iOS 原生长按菜单 | ① 长按网页出系统毛玻璃菜单（`goodlinks_site_05.png`）；② 阅读页纯白黑字 + 极少 top bar（`goodlinks_store_02.png`）；③ 列表行「来源 + 时长 + 高亮数黄色小签」（`store_01`） | 无 | 同左 |
| 9 | **Libby** | 图书馆借阅 | 阅读页纯白衬线排版 | ① 纯白 + 首字下沉 + 页眉书名/章节 + 底部 `2% · 时间`（`libby_store_04.png`）；② 列表筛选 chip（`store_02`）；③ 有声书全屏封面 + 章节刻度（`store_03`） | 借阅流程的红/金主色不属于读书界面 | `libby_store_02/03/04.png` |
| 10 | **Bear / Obsidian** | 写作笔记的留白 | 纯白/纯黑文档卡 | ① Bear 编辑器纯白 `#FFFFFF`、标题/标签/正文三级（`bear_store_02.png`）；② Obsidian 面包屑路径 + 紫色标签 pill（`obsidian_store_02.png`）；③ 暗色为真 `#000000`（`obsidian_store_01.png`） | 别学 Obsidian 底部紫图标常驻（我们用自己的四角） | 同左 |
| 11 | **iA Writer** | 写作 | 焦点模式 | ① 当前段落纯黑、其余淡灰；② 等宽字体 + 底部快捷键条（`iawriter_compare_editor_01.webp`） | 纯写作向，阅读器只偷「焦点」概念 | 同左 |
| 12 | **ReadKit / Instapaper / NetNewsWire** | 老牌稍后读/RSS | 模式切换与高密度列表 | ① ReadKit Light/Dark/Black 三模式（`readkit_store_03.png`）；② Instapaper 行内 `11 of 13 min left` 与黄色 `3 Notes`（`instapaper_store_01.png`）；③ NNW 深浅两套列表（`store_01/02`） | Instapaper 列表略挤，行高别低于 72dp | 同左 |

### 3.2 💎 独门绝技榜（冷门/小众但一招惊艳）

| 绝技 | 出自 | 画面 | 怎么偷 |
|---|---|---|---|
| **本章说**（段落末尾内联评论气泡） | 起点读书 | `qidian_store_05.jpg` | 段落后放 16pt 小气泡 + 数字，点开半屏评论；只给网文/社区内容开，读书模式不留 |
| **高亮上悬浮白胶囊** | Readwise Reader | `readwise_store_02.png` | Compose 原生画选区菜单：半透明白 + 8dp 圆角 + 细阴影，一行 5 个 24dp 图标，高 40dp |
| **选区下方色点排** | Readest / Anx | `readest_store_04.png`、`anxreader_store_04.png` | 色点 20dp、8dp 间距，选中时外圈 2dp 描边，置于菜单第一行 |
| **长按系统毛玻璃菜单** | GoodLinks | `goodlinks_site_05.png` | 直接用 iOS 式长按（Android：`combinedClickable(onLongClick)` + 自定义玻璃 `DropdownMenu`） |
| **焦点模式** | iA Writer | `iawriter_compare_editor_01.webp` | WebView 里按段落加 `.focus`：当前段 `opacity:1`，其余 `opacity:.25`，通过 `selectionchange` 切换 |
| **亮度 + Tone 同屏** | Kobo | `kobo_store_04.jpg` | 设置面板第一行放亮度滑杆，第二行色温（Light→Dark）五档；省掉「深色模式」二级菜单 |
| **六主题色板 + 黑色描边** | Apple Books | `applebooks_support_themes_01.png` | 每个 swatch 内放真实 `Aa`；选中态 2.5pt 黑边，不用彩色圈 |
| **摘录即卡片 / 拖拽连线** | MarginNote / LiquidText | `marginnote_store_01.png`、`liquidtext_store_01.jpg` | 先不做连线，只把「高亮 → 笔记卡」的 300ms 飞入动画做出来就有 80% 高级感 |
| **一屏单文档批注浮条** | Flexcil | `flexcil_store_02.png` | PDF 顶部居中悬浮 5 工具胶囊（笔/文字/图/套索/粘贴），44pt 命中区 |
| **纯黑 Queue 一条一屏** | Matter | `matter_queue_01.webp` | 稍后读列表行高 ≥ 104dp，四行定式，不要缩略图 |
| **统一时间线卡片** | Reeder | `reeder_store_02.png` | 来源图标 36dp + 标题 17sp + 摘要 15sp 两行 + 右下时间；圆角 12dp |
| **阅读目标环** | Apple Books | `applebooks_support_home_01.png` | 右上 28dp 环，`3/15` 两行小字；点开才是完整目标页 |
| **朗读与正文并置** | Kindle / Matter | `kindle_store_06.jpg`、`matter_store_03.jpg` | 底部 56dp 播放条 + 当前句高亮，淡入淡出不遮挡正文 |
| **双语逐段对照** | Anx Reader | `anxreader_store_06.png` | 原段落后紧跟译文小一号灰字，段落间加 8dp |
| **脚注 popover** | Readest | `readest_footnote_popover_01.png` | WebView 内点击脚注链接 → 通过 bridge 在原生弹 320dp 宽卡片，不跳页 |
| **书页首字下沉** | Libby | `libby_store_04.png` | CSS `p:first-of-type::first-letter { float:left; font-size:3.2em; line-height:.9; padding-right:6px }`，只给英文书 |
| **Pain point：行内阅读时长** | Instapaper | `instapaper_store_01.png` | 列表第二行 `来源 · 剩余分钟`，第三行摘要 2 行 |

### 3.3 ⛔ 避坑榜 / 反面教材（哪些设计千万别抄）

| App / 样本 | 问题（像素证据） | 结论 | 截图 |
|---|---|---|---|
| **随身书房 v0.3（内部基准）** | 全屏 `#F4ECDC` 暖米黄 + `#9A3B2E` 陶土红；CSS 假封面 + 3 枚角标；卡片阴影；首屏 1/3 被标题/引用框占掉 | 全部改掉：白/黑底 + 真封面 + 无角标 + 四角控件 | `/workspace/随身书房_shots/01_书架_手机.png`、`02_阅读_纸暖_手机.png`、`06_Aa排版面板_手机.png` |
| **多看阅读** | 橙色渐变顶栏 + 暖米黄书页（`#FEF8F1` / `#EAC9A6`）+ 深褐正文；首页是「全网爆文」橙底列表 | 用户最反感的纸壳暖色教科书；只参考其「多格式导入」能力 | `duokan_store_02.png`、`duokan_store_04.png` |
| **番茄小说** | 粉紫/橙渐变营销海报、3 列漫剧封、个人档案红橙卡片堆叠 | 营销感重、与本地阅读无关 | `qieman_store_02.jpg`、`qieman_store_04.jpg` |
| **掌阅 iReader** | 蓝渐变 + 半透明导入卡叠书架，模板感强 | 功能可留、视觉全换 | `zhangyue_store_03.jpg` |
| **起点读书** | 橙金海报 + 密集角标；但「本章说」值得偷 | 抄交互不抄视觉 | `qidian_store_03.jpg`、`qidian_store_05.jpg` |
| **豆瓣阅读** | 深紫蓝影视海报式详情页，信息挤在缩略图里 | 详情页信息层级参考即可 | `doubanread_store_01.png` |
| **Craft** | 暖黄/奶油渐变底 + 奶油文档卡（用户明确厌恶的暖黄） | 抄「白卡 + 圆形玻璃钮」结构，绝不抄底色 | `craft_store_01.jpg` |
| **MapleRead CX / KyBook 3 / FBReader** | iOS 6 式亚麻/皮革纹理、木纹、拟物按钮、混色图标 | 历史教材；反面示范「乱材质」 | `maplereadcx_store_01.png`、`kybook3_store_02.png`、`fbreader_store_02.png` |
| **Everand / Hoopla / NOOK / Play Books** | 封面花哨营销拼贴、渐变 banner、信息浓度高 | 平台大厂的「卖书」界面，不适合本地书库 | `everand_store_02.png`、`hoopla_store_02.jpg`、`nook_store_02.jpg`、`playbooks_store_01/02.png` |
| **Kindle（部分）** | 列表里 `SAMPLE` 红签 + 封面进度环，尚可；但 store 二级入口多 | 只抄 Aa 面板与 Notebook 高亮页 | `kindle_store_01/03/04.jpg` |

### 3.4 按品类逐家速评

#### A. 第一方 / 平台大厂电子书
| App | 定位 | 最强一招 | 可抄细节 | 避坑 | 截图 |
|---|---|---|---|---|---|
| Apple Books | 标杆（见第 2 章） | — | — | — | 35 张 Apple Books |
| Kindle for iOS | 亚马逊生态 | 阅读中 `Aa` 的「页色三格 + 字体页」与 Notebook | ① Notebook 页：高亮文字（黄）+ 黑底工具栏 5 钮 + 下方词典卡（`kindle_store_04.jpg`）；② 朗读条与正文并置（`store_06`）；③ 书库 2 列 + 红色 SAMPLE 小签（`store_01`） | 不要照抄 Kindle 商城入口 | 同左 |
| Kobo | 乐天生态 | 阅读设置一屏 Tone 五档 | ① 亮度滑杆 + Tone 五档胶囊（`kobo_store_04.jpg`）；② 选中 Annotate 条 + 5 色圆点（`store_05`）；③ 查词统一底栏（`store_06`） | 设置面板灰色底略重，可改纯白 | 同左 |
| Libby | 图书馆 | 纯白阅读页 | 见红榜第 9 | — | 同左 |
| Google Play Books | 谷歌 | 多端书架同步展示 | ① Shelves 分组行（`playbooks_store_02.png`） | 营销图多、真正阅读界面样本少 | 同左 |
| Everand (Scribd) | 订阅制 | 听读一体详情页 | 详情页封面 + 简介 + 按钮层级 | 营销拼贴感重 | `everand_store_02.png` |
| Hoopla | 图书馆 | 听书播放器 | 深色封面 + 进度 | 色彩饱和度高 | `hoopla_store_02.jpg` |
| NOOK | 巴诺 | Recent/All Titles 分段 | 分段标题 + 网格 | 无 | `nook_store_02.jpg` |

#### B. 第三方独立精品电子书
| App | 定位 | 最强一招 | 可抄细节 | 避坑 | 截图 |
|---|---|---|---|---|---|
| Readest | 开源跨端 | 色点选区 + 脚注 popover | 见红榜第 2 | — | `readest_store_01/03/04/05.png`、`readest_footnote_popover_01.png`、`readest_reading_annotations_01.png` |
| Anx Reader | 开源 Flutter | 取词浮条 + 双语 | 见红榜第 3 | — | `anxreader_store_01..06.png` |
| Yomu | 极简 | Preferences 单页 | 见红榜第 4 | — | `yomu_store_01/02/04/05/06.png` |
| MapleRead CX | 老牌 | 书封/书签/生词本面板 | 功能清单可参考 | 拟物材质必须去掉 | `maplereadcx_store_01/02.png` |
| KyBook 3 | 老牌 | 4 列小封面 + 选中黑胶囊 | 选中条结构参考 | 皮革背景 | `kybook3_store_01/02.png` |
| PocketBook Reader | 多格式 | 彩色圆形分类行 | 分类 icon 行（但改单色） | 渐变底 | `pocketbook_store_01/02.png` |
| FBReader | 老牌 | 多色高亮 | 仅反面参考 | 老式工具栏 | `fbreader_store_01/02.png` |
| BookFusion | 跨端 | 书架 / 高亮同步 | 书架 tabs（Books/Series/Highlights） | 蓝顶栏 + 黄纸底 | `bookfusion_store_01/02.png` |
| Chunky | 漫画 | 系列折叠网格 + 页数进度 | ① 底部擦除式进度条 1/4（`chunky_store_02.png`） | — | 同左 |
| Panels | 漫画 | 阅读模式预设面板 | ① 预设列表（Presets / Configure Reader / Image Filters / Infinite Scrolling / Page Transition / Reader Settings，`panels_store_05.jpg`） | 3 列封面略密 | `panels_store_01/03/04/05.jpg` |

#### C. 中文生态
| App | 定位 | 最强一招 | 可抄细节 | 避坑 | 截图 |
|---|---|---|---|---|---|
| 微信读书 | 中文阅读第一 | 推荐值徽章 + 书友头像行 | ① 详情页「推荐值 89.7%」环形徽章 + 好友在读头像行（`weread_store_01.jpg`）；② 搜索框 + 本周阅读时长头部（`store_03`） | 需要登录/商店感重；阅读正文页未在 App Store 预览中出现（诚实标注） | `weread_store_01/03/05.jpg` |
| 得到电子书 | 知识付费 | 榜单标签 + 封面网格 | 顶部 4 个榜单 pill（`dedao_store_02.jpg`） | 课程/听书混杂 | 同左 |
| 多看阅读 | 小米 | 多格式 | 反面：暖米黄书页 | `duokan_store_02/04.png` | 同左 |
| 豆瓣阅读 | 豆瓣 | 影视化详情页 | 条目信息行（字数/评价） | 深紫蓝海报感 | `doubanread_store_01.png` |
| Neat Reader | 跨端 | 书架搜索/排序 | 简洁封面网格 | 会员墙 | `neatreader_store_02.png` |
| 掌阅 iReader | 大厂 | 多格式导入 | 导入面板结构（蓝底改白） | 模板感 | `zhangyue_store_03.jpg` |
| 起点读书 | 网文 | 本章说 | 段末评论气泡（`qidian_store_05.jpg`） | 橙金营销 | `qidian_store_03/05.jpg` |
| 番茄小说 | 免费网文 | 漫剧封面流 | 无（反面） | 粉紫营销 | `qieman_store_02/04.jpg` |

#### D. 稍后读 / RSS / 长文
| App | 定位 | 最强一招 | 可抄细节 | 避坑 | 截图 |
|---|---|---|---|---|---|
| Readwise Reader | 稍后读天花板 | 白色胶囊 + 五色高亮 | 见红榜第 5 | — | `readwise_anywhere_phone_01.webp`、`readwise_store_01/02/03/06/07.png` |
| Matter | 长文审美 | 纯黑 Queue | 见红榜第 6 | — | `matter_queue_01.webp`、`matter_store_01/03.jpg` |
| Reeder（新版） | RSS 重生 | 统一时间线 | 见红榜第 7 | 暖纸色 | `reeder_store_01/02/03.png` |
| Reeder Classic | 经典 RSS | 高密度列表 | 文件夹计数 + 未读数（`reederclassic_store_01.png`） | 信息较密 | `reederclassic_store_01/02.png` |
| GoodLinks | 极简稍后读 | 系统长按菜单 | 见红榜第 8 | — | `goodlinks_store_01/02.png`、`goodlinks_site_05.png` |
| Instapaper | 老牌稍后读 | 行内剩余分钟 | `11 of 13 min left`（`instapaper_store_01.png`） | 行距偏紧 | `instapaper_store_01/02.png` |
| NetNewsWire | 开源 RSS | 纯列表 | 深浅两套（`store_01/02`） | 老派 | 同左 |
| ReadKit | 聚合阅读 | 三模式同屏 | Light/Dark/Black 三色（`readkit_store_03.png`） | — | `readkit_store_01/03.png` |

#### E. PDF / 学术 / 批注
| App | 定位 | 最强一招 | 可抄细节 | 避坑 | 截图 |
|---|---|---|---|---|---|
| PDF Expert | 商业 PDF | Annotate 顶栏 | 顶部 5 工具 + 页内批注（`pdfexpert_store_02.jpg`） | 营销图多 | 同左 |
| LiquidText | 批注工作区 | 拖拽摘录 + 连线 | 摘录卡从正文拉出（`liquidtext_store_01.jpg`）、Focus View（`store_04`） | 交互复杂，先不做 | `liquidtext_store_01/03/04.jpg` |
| MarginNote 5 | 摘录即卡片 | 脑图/记忆卡 | 摘录卡挂在正文下方（`marginnote_store_01.png`）、Active Recall（`store_03`） | 信息过载 | `marginnote_store_01/02/03.png` |
| Flexcil | 笔记 PDF | 单屏浮条 + Popup viewer | 顶部浮条（`flexcil_store_02.png`）、弹窗叠加（`store_04`） | — | `flexcil_store_02/03/04.png` |
| Highlights | PDF 批注 | 阅读页 + 摘录表 | 摘录表卡（`highlights_store_03.png`） | — | `highlights_store_01/03.png` |
| Papers | 文献管理 | 深色列表 + 详情分段 | Overview/Metrics/Notes/Annotations 分段（`papers_store_02.png`） | — | `papers_store_01/02.png` |

#### F. 写作 / 笔记
| App | 定位 | 最强一招 | 可抄细节 | 避坑 | 截图 |
|---|---|---|---|---|---|
| Craft | 文档 | 白卡 + 圆形玻璃钮 | 文档卡结构（`craft_store_01.jpg`） | 暖黄底 | `craft_store_01/03.jpg` |
| Bear | Markdown 笔记 | 纯白编辑器 | 标题/标签/正文字重（`bear_store_02.png`）、键盘工具栏（`store_03`） | — | `bear_hero_iphone_01.jpg`、`bear_store_02/03/04.png` |
| Ulysses | 写作 | 预览渲染 | HTML 预览报刊排版（`ulysses_store_03.png`）、选中菜单（`store_02`） | — | `ulysses_store_02/03.png` |
| iA Writer | 专注写作 | 焦点模式 | 见独门绝技 | — | `iawriter_compare_editor_01.webp` |
| Obsidian | 双向链接 | 纯白/纯黑文档 | 面包屑 + 标签 pill（`obsidian_store_02.png`） | — | `obsidian_store_01/02.png` |

### 3.5 没拿到 / 不存在的（诚实清单）
- **Marvin 3**：US App Store 搜索无结果（已下架/年代久远），未找到官方截图源，未收录。
- **Hyphen**：US App Store 搜索无结果，未收录。
- **Omnivore**：已停服，App Store 无在架条目，未收录。
- **微信读书 / 豆瓣阅读 / 掌阅的「阅读正文页」**：三者 App Store 预览图只展示详情页/首页/书城，未包含正文阅读页；没有去第三方爬非授权图，故本档案不含这三家的阅读页截图。
- **Apple Books 的「目录 / 书签 / 高亮列表」弹层**：Apple 支持文档与媒体图中未找到独立的 Contents/Bookmarks 面板原图（只拿到高亮菜单 `applebooks_support_highlight_01.png`）；本档案第 2.2.6 节文字描述为结构推断并已注明。
- **Apple Books iOS 27.2 的「沉浸态（无控件）」真机图**：媒体只给出带控件的版本（`apple-books-ios-27-2-b3.jpg`），沉浸态可参考 `applebooks_ios26_guide_reader_01.png` 去掉控件理解。

---

## 4. 七大可复用界面原语（Compose + WebView 落地蓝图）

### 原语 1：书架网格与封面阴影
- **规格**（综合 Apple Books iOS 26 Library、Yomu、Libby）：
  - 2 列网格；屏左右 20dp，列间距 16–20dp，行间距 28dp；封面比例 2:3；封面圆角 **3dp**。
  - 封面阴影：**默认无**（Apple Books 实测几乎无阴影）；需要层次时用 `0.dp 1.dp 2.dp rgba(0,0,0,0.08)`，绝不叠两层。
  - 封面下：书名 15sp Medium `#000`（最多 2 行，`maxLines=2`，`TextOverflow.Ellipsis`）；副信息 13sp Regular `#8E8E93`（进度 `3%` / 作者 / `8 books` 三选一）；**最多 1 个角标**：只有「试读/样张」用红底白字小胶囊（高 18dp，文字 11sp，圆角 9dp），其余状态一律灰字。
  - 顶部：大标题 `Library` 34sp Serif Bold（或自选显示字体），右侧 1–2 个 36dp 圆形按钮（排序/视图切换、更多），按钮底色 `#F2F2F7` 或玻璃。
  - 点封面 → 原位 zoom 到阅读页（SharedTransition `sharedElement` + `sharedBounds`，300ms spring）。
- **可复制的 Compose 代码骨架**：

```kotlin
LazyVerticalGrid(
    columns = GridCells.Fixed(2),
    contentPadding = PaddingValues(horizontal = 20.dp, top = 8.dp, bottom = 96.dp),
    horizontalArrangement = Arrangement.spacedBy(18.dp),
    verticalArrangement = Arrangement.spacedBy(28.dp),
) {
    items(books, key = { it.id }) { book ->
        Column(Modifier.sharedElement(rememberSharedContentState("cover-${book.id}"), animatedVisibilityScope)) {
            AsyncImage(
                model = book.cover,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(3.dp))
                    .shadow(0.dp) // 默认无阴影
            )
            Spacer(Modifier.height(8.dp))
            Text(book.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(book.progressLabel, fontSize = 13.sp, color = Color(0xFF8E8E93))
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.MoreHoriz, null, Modifier.size(18.dp), tint = Color(0xFF8E8E93))
            }
        }
    }
}
```

### 原语 2：阅读器悬浮工具栏 / 玻璃材质（Android 怎么像 Liquid Glass）
**原则**：玻璃只用于**悬浮控件层**（底栏、四角按钮、菜单、Sheet、悬浮播放条）；**绝不**给列表行、封面、正文加玻璃。iOS 26 的读法：控件是一层「折射周围内容的薄玻璃」+ 极细高光边，而不是一张半透明白 PNG。

**三条 Android 技术路线（2026-12 现状对比）**

| 方案 | 能力 | 系统门槛 | 优点 | 风险/限制 | 适用 |
|---|---|---|---|---|---|
| **AOSP `Modifier.blur` / `graphicsLayer { renderEffect }`** | 只能模糊**自己的内容**；API 31+ `RenderEffect.createBlurEffect` | API 31+（Android 12） | 零依赖、最轻 | 不能模糊背后内容（除非自己捕获）；API 33+ 才有渐进模糊 `BlurRadiusSpec`（Compose 1.13）；API 30 以下无效 | 简单圆按钮、菜单自身模糊 |
| **Haze 2（chrisbanes/haze）** | `hazeSource` 捕获内容 + `hazeBlur`（`HazeInput.Backdrop/Sources/Content`）+ `haze-glass`（折射/玻璃，`GlassStyle.regular/clear`）+ `HazeMaterials.thin()` 等 | Android **API 24+**；API 33+ 全功能；API 31–32 默认开模糊（有额外重绘开销/渐进模糊用渐变遮罩）；API 30 以下默认**关闭模糊**改半透明遮罩（RenderScript 实验可选） | 社区最成熟、Compose Multiplatform 全平台、Blur 与 Glass 分离、文档完整 | API 31 上 Source 捕获重绘成本高，需实测；玻璃折射为实验性 | **首选**：底栏、四角按钮、菜单、Sheet 背景 |
| **miuix（compose-miuix-ui/miuix）** | `miuix-blur`（`layerBackdrop` + `textureBlur`）、`miuix-glass`（`glassPanel`/`glassSurface` 带折射、边缘光、阴影）、`miuix-squircle` | `miuix-blur` 硬性 **minSdk 33**（RuntimeShader）；`miuix-glass` 声明 minSdk 24 但 API 33 以下降级为不透明容器（需 `tools:overrideLibrary`） | 组件体系最全（preference、icons-symbol、nav）、MIUI/HyperOS 风格、玻璃质感最接近 iOS 26 | 实验期 API 会变；minSdk 33 对老机不友好；文档偏 MIUI 风 | 如果要做一整套「iOS 26 风」且愿升 minSdk 33 时的备选 |
| **mochi-compose（feice11/mochi-compose）** | iOS 风格动效、G2 连续曲率圆角、**AGSL liquid glass（Beta）**、分组列表、菜单从触发点展开 | minSdk 23；compileSdk 36、Kotlin 2.3；Android 13+ 折射融合；12–12L 系统模糊霜面；10–11 GLSL 模糊；6–9 纯色降级 | 自动降级、动效与连续圆角开箱即用 | Beta；偏组件全家桶，需评估包体与维护度 | 想要「iOS 味」组件库直接用的快车道 |
| **kyant0/backdrop（2.x）** | `lens(refractionHeight, refractionAmount, depthEffect)` 真折射 | API 33+（RuntimeShader） | `liquid-miuix` 配方证明其折射效果最真（位移需 ≥ 2.5× 模糊半径） | 需自己组装与调参 | 追求「液态」而非「磨砂」 |

> 参考：Haze 文档「Compared with Compose's Modifier.blur」；miuix `docs/guide/blur.md`；mochi-compose README（0.6.6）；chengxixian/liquid-miuix README。

**落地建议（阅读器）**
1. **原生层（Compose 画的界面）**：Library 顶部圆形钮、底栏胶囊、Aa Sheet 头部、菜单 → 用 **Haze 2**：根容器 `Modifier.hazeSource(state)`，控件层 `Modifier.hazeBlur(HazeInput.Sources(state), HazeMaterials.thin())`（浅色 `rgba(255,255,255,.72)`、深色 `rgba(28,28,30,.66)`），再套 `clip(RoundedCornerShape(50))` / `(20.dp)` + 0.5dp 高光描边。
2. **WebView 上方的四角按钮**：注意 **Haze/RenderEffect 抓不到 WebView 的 Surface 内容**的风险（WebView 若独立图层/硬件表面，捕获为空或黑）。稳妥做法二选一：
   - 推荐：**四角与底部进度条放进 WebView 内**（HTML/CSS 覆盖层），用 `backdrop-filter: blur(20px) saturate(1.4); background: rgba(255,255,255,.72); border: .5px solid rgba(0,0,0,.06)`（Android System WebView 现代版本支持），这样模糊的是真实正文，且滚动零重绘成本；
   - 或原生层用**半透明实色胶囊** `rgba(255,255,255,.88)` + 0.5dp 发丝线 + 极轻阴影（iOS 27.2 的 9to5Mac 真机图里菜单与按钮也相当接近这种「高不透明度磨砂」），先保证 60fps。
3. **降级策略**：`Build.VERSION.SDK_INT < 31` → 实色/高不透明胶囊，不要用低端 RenderScript；API 31–32 → 只对固定小面积（按钮/底栏）开模糊，滚动列表不做实时模糊。
4. **性能红线**：同时开 ≤ 2 个模糊 surface；滚动时暂停模糊更新；低电/省电模式自动降级为实色。

### 原语 3：Aa 主题与排版 Sheet（对应 Apple Books Themes & Settings / Kobo / Anx / Yomu）
- **布局顺序（从上到下，一屏完成）**：
  1. 抓手（36×5dp，圆角，`#C7C7CC`）+ 标题行（左圆 `X` 32dp，标题 17sp Semibold）。
  2. **字号/模式分段**：一行胶囊分段（高 40dp，内部分三段：`A  A` 字号 | 滚动/翻页 | 外观（跟随系统/浅/深））；选中段为白胶囊 + 轻阴影（底 `#EFEFEF`）。
  3. **亮度滑杆**：轨道 4dp，两侧太阳图标 16dp，拇指 28dp 白圆。
  4. **主题色板 3×2**（仅 6 个）：Original（白 `#FFFFFF`）/ Quiet（黑 `#000000`）/ Paper（冷灰 `#F2F2F7`）/ Bold（白 + 加粗）/ 自定义暖色 2 个（保留但默认不选）；每格 `Aa` 大预览 + 13sp 名称；**选中 = 2.5dp 黑描边**（暗色下 2.5dp 白描边）。
  5. `Customize` 通栏胶囊（44dp，`#EFEFEF` 底）：点开二级页 → 字体（宋体/黑体 + 字体名）、粗体开关、行距/字距/词距/页边距 4 滑杆、两端对齐、重置主题。
- **落点**：Compose `ModalBottomSheet(shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), containerColor = Color(0xFFF7F7FA), dragHandle = ...)`，或自绘 `AnimatedVisibility` + `sheetPeekHeight`；数据用 `ReaderStyle` data class，写入 DataStore，同时通过 bridge 实时推给 WebView（`applyStyle(style)`），保证拖动滑杆时正文实时重排（节流 16ms）。
- **反 v0.3 修正**：去掉红色选中环与红色滑杆；滑杆 thumb 白/黑；分段控件底色灰而非羊皮纸；面板底 `#F2F2F7` 而非 `#FCF7EA`。

### 原语 4：目录 / 书签 / 高亮 / 笔记抽屉
- **结构**：半屏/全屏 Sheet（圆角 24dp 顶），顶部分段 `Contents | Bookmarks | Highlights`（胶囊分段，17sp），搜索图标右侧。
- **行样式**：章节行 44dp，左侧标题 15sp、右侧页码 13sp `#8E8E93`；当前章节左侧 2dp 竖条（黑/蓝色）或加粗；子章节缩进 16dp；分组灰标题 13sp。
- **高亮/笔记行**：顶部 3dp 彩色竖条（对应高亮色）+ 引用文字 15sp 2 行 + 备注 13sp 灰 + 章节/时间 11sp 灰；左滑删除，右滑编辑。空状态：小插画/灰字 + 「长按正文即可高亮」一行说明。
- **交互**：抽屉从上/下滑入 320ms spring；点条目 → bridge `goTo(cfi)`，关闭抽屉并高亮闪一下（1s 淡出）；高亮创建后 300ms 飞入列表（可选）。

### 原语 5：底栏 TabBar（原生 Compose vs Web）
- **结论：必须原生 Compose 画**（Web 画不出 iOS 26 的滚动收缩、spring 与触感）。
- **规格**（Apple Books iOS 26 参照）：
  - **悬浮胶囊**：高 56dp，横向 padding 8dp，圆角全圆；距底部安全区 8–10dp，左右各留 16dp 或居中；背景玻璃（见原语 2）；5 个 tab 等分，每个 = 22–24dp 图标 + 10sp 标签（选中深色/未选中 `#8E8E93`）；**当前 tab 后面有一个更亮的椭圆/圆角胶囊底**（iOS 26 特征：选中项在高亮药丸里）。
  - 搜索如果独立：右侧独立 56dp 圆钮（同材质）。
  - **滚动收缩**：列表向下滚 → 高度 56→44dp、标签淡出（200ms）；向上滚回顶 → 展开。
  - 点击：`HapticFeedbackType.Confirm` + `AnimatedContent` 切换内容；不重载 WebView 实例（保持滚动位置）。
- **实现**：`Box` 根布局 + `LazyColumn`/WebView 内容 `contentPadding.bottom = 96.dp`；`Modifier.hazeBlur` 挂底栏；`animateDpAsState` 驱动高度；`NavigationBar` 不建议用 Material3 默认（有 Material 高度阴影与指示器），自绘 Row + `AnimatedVisibility`。
- **WebView 页面不要自己做 tab 栏**：避免双底栏、避免返回键冲突；WebView 只留 `padding-bottom: env(safe-area-inset-bottom)` 与 JS 通知滚动方向。

### 原语 6：PDF / EPUB / MD 正文排版 CSS 与字体策略
**引擎分工**
- **EPUB / MOBI / AZW3 / FB2 / CBZ**：**foliate-js**（纯 JS，模块化，`epub.js`、`paginator.js`、`overlayer.js`、`progress.js`、`search.js`、`view.js`；注意官方声明 API 不稳定，建议 git submodule 锁定版本；**必须配 CSP 禁止书内脚本**，因为它用 blob: iframe 且需要 `allow-scripts`）。
- **PDF**：**PDF.js**（`pdf.js` 的 `getDocument` + canvas 渲染；文本层用于选区高亮；`pdfjs-dist` 锁定版本）。大文件分页加载、缓存附近页。
- **Markdown**：**marked**（GFM 扩展）+ **Pele**（obsidianmd/pele，把 ```mermaid 渲染为内联 SVG，有纯 Kotlin 端口，也有 JS 版可直接在 WebView 用；⚠️ 它不是电子书引擎，只是 Mermaid 渲染器）。
- **TXT**：分章节正则（`第[一二三…0-9]+[章节回卷]`）预切分，按 64KB 分块注入，避免一次渲染整本。

**排版 CSS（注入到 foliate-js 的 iframe / Markdown 容器）**
```css
:root {
  --canvas: #FFFFFF; --ink: #000000; --muted: #8E8E93;
  --accent: #007AFF; --hl-yellow: #F8E8A0;
  --font-reading: "Noto Serif SC", "Source Han Serif SC", "Songti SC", serif;
  --font-sans: "Noto Sans SC", "HarmonyOS Sans SC", "MiSans", system-ui, sans-serif;
  --fs: 19px;          /* 由 Compose 设置注入：16–24px */
  --lh: 1.7;           /* 中文 1.65–1.75；英文 1.5–1.6 */
  --ps: 0.75em;        /* 段间距 */
  --margin-x: 24px;    /* 页边距 24–28dp */
  --indent: 2em;       /* 中文首行缩进；英文 0 */
}
html, body { margin: 0; background: var(--canvas); color: var(--ink); }
body {
  font-family: var(--font-reading);
  font-size: var(--fs); line-height: var(--lh);
  padding: 12px var(--margin-x) calc(24px + env(safe-area-inset-bottom));
  -webkit-text-size-adjust: 100%; text-size-adjust: 100%;
  font-kerning: normal; font-feature-settings: "palt" 1; /* 中文标点挤压，视字体而定 */
  line-break: strict; overflow-wrap: break-word; hyphens: auto;
  text-align: justify; /* 英文书可 left，中文 justify */
}
p { margin: 0 0 var(--ps); text-indent: var(--indent); orphans: 2; widows: 2; }
p:first-of-type, h1 + p, h2 + p { text-indent: 0; } /* 交给设置项控制 */
h1 { font-family: var(--font-reading); font-size: 1.5em; line-height: 1.35; font-weight: 700;
     text-align: center; margin: 1.2em 0 .8em; text-indent: 0; }
h2 { font-size: 1.22em; margin: 1.1em 0 .6em; text-indent: 0; }
blockquote { margin: 1em 0; padding: 0 0 0 14px; border-left: 2px solid var(--muted);
             color: var(--ink); opacity: .78; text-indent: 0; }
hr { border: 0; height: 1px; background: currentColor; opacity: .12; margin: 1.6em 0; }
img, svg { max-width: 100%; height: auto; }
a { color: var(--accent); text-decoration: none; }
::selection { background: rgba(0, 122, 255, .22); }
.hl { background: var(--hl-yellow); border-radius: 2px; }
/* 暗色：--canvas:#000; --ink:#EDEDED; --hl-yellow: rgba(248,232,160,.32) */
/* 焦点模式：.focus p { opacity: .25 } .focus p.current { opacity: 1 } */
/* 首字下沉（仅英文书）：p.dropcap::first-letter { float:left; font-size:3.2em; line-height:.9; padding-right:6px; font-weight:600 } */
```

**字体策略**
- 只内置 **2 套中文字体**（避免 APK 膨胀，用子集化）：宋体正文 `Noto Serif SC / Source Han Serif SC`（Regular 400 + Bold 700，子集 GB2312 + 常用标点，约 4–6MB woff2），黑体正文 `Noto Sans SC / MiSans`；字体文件放 `assets/fonts/`，用 `@font-face` + `font-display: swap`，先渲染系统 `serif`/`sans-serif` 再切换，避免白屏。
- 英文：`New York` 不可用 → 用 **Literata / Newsreader / Georgia**（Readlet 等阅读器用 Literata/Newsreader，SIL OFL），标题可用系统 serif。避免同时给用户 10 个字体选项（Apple Books 也只给约 12 个，其中 6 个是主题预设）。
- 字号：默认 19px（中文）/ 18px（英文），步进 1px，范围 14–28；行高 1.5–2.0；页边距 16–40px。
- 字重纪律：正文 Regular，强调只加粗不加色；标题最多 Bold；不要用 300 细体（安卓渲染发虚）。

**分页与手势**
- 翻页：优先 **垂直滚动**（默认），可选「仿真分页 / 左右滑」；分页由 `paginator.js` 或 CSS column 完成，不要在 WebView 做整屏截图翻页。
- 左右点击区：左 20% 上一页 / 右 20% 下一页 / 中间 60% 呼出/隐藏 chrome（这两个值可配置，参照 Apple Books「Both Margins Advance」设置）。
- 长按选词：`selectionchange` → bridge 发选区 rect + 文本给 Compose → Compose 原生画锚定菜单（比 Web 菜单更快更精致）。

### 原语 7：三套精确 Design Token（纯白 / 极浅冷灰 / OLED 黑）

> 定义在 Compose `ReaderColors` + 注入 WebView CSS 变量；**所有取值有来源**（见「依据」列）。

| Token | Pure White（默认） | Cool Gray | OLED Black | 依据 |
|---|---|---|---|---|
| `canvas`（阅读页/书架底） | `#FFFFFF` | `#F2F2F7` | `#000000` | Apple Books 阅读页实测 `#FFFFFF`；iOS 分组底 `#F2F2F7`；Matter/Obsidian/ReadKit Black 实测 `#000000` |
| `surface`（卡片/Sheet） | `#FFFFFF` | `#FFFFFF` | `#1C1C1E` | ReadKit Dark 实测 `#1E1E1E`；Panels 实测 `#1C1C1E` |
| `surface-2`（输入框/分组行底） | `#F2F2F7` | `#E5E5EA` | `#2C2C2E` | iOS systemGray6 / gray5 系列 |
| `text-primary` | `#000000` | `#000000` | `#FFFFFF`（正文 `#EDEDED`） | Apple Books 浅色正文黑；深色不刺眼 |
| `text-secondary` | `#6C6C70` | `#6C6C70` | `#98989D` | iOS secondaryLabel |
| `text-tertiary` | `#AEAEB2` | `#AEAEB2` | `#636366` | iOS tertiaryLabel；`3%`、页码 |
| `separator` | `#E5E5EA`（或 `rgba(60,60,67,.29)`） | `#D1D1D6` | `#38383A` | iOS separator |
| `accent` | `#007AFF` | `#007AFF` | `#0A84FF` | iOS systemBlue（链接/选区） |
| `danger` / `sample` | `#FF3B30`（Apple 小签实测约 `#E83838`） | 同左 | `#FF453A` | `applebooks_ios26_guide_library_01.png` 取色 |
| `highlight-yellow` | `#F8E8A0` | 同左 | `rgba(248,232,160,.32)` | Readest 实测 `#F8E8A0` |
| `highlight-other` | 绿 `#C9E9C0` / 蓝 `#BFD9FF` / 粉 `#F8C8DC` / 紫 `#DCC8FF` | 同左 | 同色 0.35 透明度 | 参照 Kobo/Anx/Readwise 五色 |
| `glass-bar`（仅悬浮控件） | `rgba(255,255,255,.72)` + blur 24dp + 0.5dp `rgba(255,255,255,.6)` 高光 + 阴影 `0 8dp 24dp rgba(0,0,0,.10)` | 同左 | `rgba(28,28,30,.66)` + blur 24dp + 0.5dp `rgba(255,255,255,.10)` | iOS 26 Liquid Glass 视觉参考 |
| `sheet-bg` | `#F7F7FA`（或 `#F2F2F7`） | `#F2F2F7` | `#1C1C1E` | `applebooks_support_themes_01.png` 面板 |
| `selected-stroke` | `#000000` 2.5dp | 同左 | `#FFFFFF` 2.5dp | Apple Books 主题选中黑描边 |

**字号 / 行高阶梯（Compose sp，WebView px≈sp 由 dpi 换算）**

| 样式 | 字号 | 行高 | 字重 | 字距 | 用途 |
|---|---|---|---|---|---|
| `displayLarge` | 34 | 41 | Bold (700) | -0.4 | `Library` / `Home` / `Search` 大标题（衬线可选） |
| `title1` | 28 | 34 | Bold | -0.3 | 书详情大标题 |
| `title2` | 22 | 28 | Bold | -0.2 | 分组标题 |
| `headline` | 17 | 22 | Semibold (600) | 0 | 列表主标题、Sheet 标题 |
| `body` | 17 | 24 | Regular | 0 | UI 正文 |
| `reading`（正文） | 19（16–24 可调） | 1.7×（32） | Regular | 0 | WebView 正文 |
| `subhead` | 15 | 20 | Regular | 0 | 卡片标题、次级正文 |
| `footnote` | 13 | 18 | Regular | 0 | 封面下 `3%`、设置副文案 |
| `caption` | 11 | 13 | Regular | 0.1 | 页码、页眉、SAMPLE |
| `tab` | 10 | 12 | Medium (500) | 0.1 | 底栏标签 |

**间距 / 圆角 / 阴影 / 动效 / 触感**

| 项目 | 规范 |
|---|---|
| 间距刻度 | 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 dp；屏幕左右 20–24；阅读页左右 24–28；分组间 28–32；列表行内 8–12 |
| 圆角 | 封面 3dp；卡片 10–12dp；Sheet 顶部 24dp；胶囊/按钮全圆；输入框 10dp；**禁止**封面 ≥12dp、卡片 ≥20dp、嵌套圆角 |
| 阴影 | 封面：无（或 `0 1 2 rgba(0,0,0,.08)`）；悬浮控件：`0 8 24 rgba(0,0,0,.10)`；Sheet：无投影，仅 0.5dp 顶部分割线；列表/卡片一律无阴影 |
| 动效 | Sheet/Tab：spring(damping 0.82, stiffness 380)；Tab 收缩 200ms；封面→阅读 zoom 300ms；菜单展开 220ms（从触发点）；高亮飞入 300ms；一律可中断 |
| 触感 | 呼出 chrome：轻震（`TextHandleMove`）；高亮创建/书签：`Confirm`；翻页/到达书末：`LongPress` 或 `GestureEnd`；连续滑动不震 |
| 图标 | 24dp 画布，线宽 1.5–1.75dp，圆头圆角；按钮命中区 ≥44dp（推荐 48dp）；选中态用填充或加粗，不仅靠颜色 |

---

## 5. 原生 Compose 外壳 + WebView 正文核：架构分工建议

### 5.1 判断标准（一句话）
> **凡是「看起来像 App」的层，必须 Compose 原生画；凡是「排版内容」的层，交给 WebView。** 这是 Matter / Readwise / Anki 类混合架构能做出 iOS 味的唯一路径，也是彻底根除「简陋网页感」的关键。

### 5.2 分工表

| 模块 | 归属 | 技术 | 理由 |
|---|---|---|---|
| 底部 TabBar（Home/Library/Stats/Settings） | **原生 Compose** | 自绘悬浮胶囊 + Haze 玻璃 | 滚动收缩、spring、触感、与手势返回联动，Web 做不出 |
| 书架 Library（网格/列表/排序/筛选/导入菜单） | **原生 Compose** | LazyVerticalGrid + Coil + SharedTransition | 大列表性能、封面内存、原生长按菜单、文件选择器 |
| 书籍详情 / 阅读进度 / 统计 | **原生 Compose** | Material3 自定义组件 | 数据可视化、按钮热区 |
| 阅读器悬浮控件（四角按钮、进度条、顶部页眉/页码） | **原生 Compose**（或 WebView 内 CSS 层，见下） | Haze / 半透明胶囊 | 与系统栏、手势、WindowsInsets 对齐 |
| Aa 主题与排版 Sheet | **原生 Compose** | ModalBottomSheet 自绘 + DataStore + bridge | 滑杆实时值、字体预览 `Aa`、系统字体选择、触感 |
| 目录 / 书签 / 高亮 / 笔记抽屉 | **原生 Compose** | LazyColumn + AnimatedVisibility | 列表交互、左滑操作、与阅读位置联动 |
| 长按选词菜单（高亮五色/复制/翻译/笔记） | **原生 Compose** | Popup + 选区 rect（bridge 传入） | 触感与视觉最精致（Readwise/Readest 同款） |
| 书内搜索 UI（输入框、结果列表） | **原生 Compose** + JS 检索引擎 | bridge `search(query)` → 结果项带 CFI | 输入法、键盘、滚动性能 |
| 转场（封面→阅读） | **原生 Compose** | SharedTransitionLayout | 300ms zoom 是「App 感」核心 |
| **正文渲染（EPUB/MOBI/AZW3/FB2/CBZ）** | **WebView（Web 核）** | foliate-js + 自有 CSS | 分页/重排/脚注/书内 CSS 还原，原生重写成本极高 |
| **PDF 渲染** | **WebView** | PDF.js（canvas + text layer） | 成熟；原生 PdfRenderer 不支持文字层/批注方便性 |
| **Markdown / TXT** | **WebView** | marked + Pele（Mermaid）+ 分章 | 代码块、图表、表格一次搞定 |
| **高亮/下划线的显示层** | **WebView** | `overlayer.js` + Range/CFI | 与文字重排绑定，必须留在 Web |
| **数据层**（书库、进度、高亮、笔记、主题） | **原生 Kotlin** | Room / SQLite + DataStore + 文件 SAF | 单一数据源，WebView 只是投影 |
| **同步 / 导入 / 格式转换** | **原生 Kotlin** | WorkManager、SAF、解压 zip | 后台、权限、通知 |

### 5.3 通信协议（Kotlin ⇄ JS bridge，建议直接定义 JS API 对象）

```kotlin
// Android 侧注入：class ReaderBridge(private val vm: ReaderViewModel)
@JavascriptInterface fun onReady(capabilities: String)       // Web → Native：引擎就绪
@JavascriptInterface fun onRelocate(cfi: String, percent: Float, chapter: String, page: Int, totalPages: Int)
@JavascriptInterface fun onSelection(text: String, rectJson: String, cfiRange: String, colors: String)
@JavascriptInterface fun onToc(json: String)                  // 目录
@JavascriptInterface fun onSearchResults(json: String)
@JavascriptInterface fun onAnnotationTap(id: String)
@JavascriptInterface fun onFootnoteTap(href: String, snippet: String) // 原生弹 popover
@JavascriptInterface fun onTap(zone: String)                  // left/center/right
```

```js
// Web 侧暴露给 Native：window.__reader = { ... }
applyStyle({ theme, fontSize, lineHeight, paragraphSpacing, marginX, fontFamily, justify, bold, indent, focusMode })
goTo(cfiOrHref) ; prevPage() ; nextPage() ; search(query) ; setSelectionMenu(action, color) ; setHighlight(id, color)
getSelectionRects() ; clearSelection() ; setDark(isDark)
```

**性能/安全规矩**：`WebView` 开 `settings.javaScriptEnabled = true`、`domStorageEnabled`，但 **`allowFileAccess=false`**、`mixedContentMode=NEVER`；本地资源走 `WebViewAssetLoader`（https://appassets.androidplatform.net/）而不是 `file://`；注入 CSP `script-src 'self'`（foliate-js 官方安全要求）；bridge 只暴露上述方法，`@JavascriptInterface` 不做反射/文件路径参数；大书用 `addJavascriptInterface` 一次性注入；每次 `onRelocate` 节流 100ms 回写 Room。

### 5.4 反「网页感」验收清单（上线前逐条打勾）
- [ ] 默认阅读页：纯白 `#FFFFFF` 或纯黑 `#000000`，无米黄底、无纸纹、无陶土红。
- [ ] 无任何常驻工具栏；呼出态 = 四角分工 + 底部进度条。
- [ ] 底栏是原生 Compose 悬浮胶囊（或至少原生滚动行为），WebView 内无第二个底栏。
- [ ] 所有可点元素 ≥44dp；图标线宽一致；无 CSS 字符图标充当按钮。
- [ ] 书封真实 2:3、圆角 ≤4dp、无阴影或极浅；每本封面下 ≤2 行信息、≤1 个角标。
- [ ] Aa 面板：底色 `#F2F2F7`，选中黑色描边，滑杆拇指白/黑，无红色。
- [ ] 无卡片阴影堆叠（列表项/卡片/封面不许同时投影）。
- [ ] 动效：Sheet spring、封面 zoom、Tab 收缩、触感至少 3 处。
- [ ] 深色模式：阅读页真 `#000000`；列表 `#1C1C1E`；无「深灰发脏」。
- [ ] 滚动 60fps（GPU 呈现模式检查）；模糊 surface ≤2 个。
- [ ] 文字：正文衬线、UI 无衬线；中文行高 1.65–1.75、页边距 24–28dp、首行缩进 2em。
- [ ] 空状态：大标题 + 一句话说明 + 一个主按钮，无营销插画。

---

## 6. 完整来源链接列表

### 6.1 Apple Books 相关
- Apple 支持文档《Read books in the Books app on iPhone》: https://support.apple.com/guide/iphone/read-books-iphc1af7c57/ios
- Apple 支持文档《Organize books in the Books app on iPhone》: https://support.apple.com/guide/iphone/organize-books-iphab219b91/ios
- Wayback 快照（iOS 18 图像，2024-11-14）: http://web.archive.org/web/20241114161300/https://support.apple.com/guide/iphone/read-books-iphc1af7c57/ios
- Wayback 快照（iOS 18 图像，Organize，2024-11-15）: http://web.archive.org/web/20241115061753/https://support.apple.com/guide/iphone/organize-books-iphab219b91/ios
- Wayback 快照（iOS 26 图像，2025-10-13）: http://web.archive.org/web/20251013042034/https://support.apple.com/guide/iphone/read-books-iphc1af7c57/ios
- Wayback 快照（iOS 26 图像，Organize，2025-11-12）: http://web.archive.org/web/20251112012424/https://support.apple.com/guide/iphone/organize-books-iphab219b91/ios
- 9to5Mac（2026-10-06）《iOS 27.2 gives Apple Books new design updates as iPhone Duo nears》: https://9to5mac.com/2026/10/06/ios-27-2-gives-apple-books-new-design-updates-as-iphone-duo-nears/
- 9to5Mac（2026-10-22）《iOS 27.2 introduces design changes for these Apple apps》: https://9to5mac.com/2026/10/22/ios-27-2-introduces-design-changes-for-these-apple-apps/
- 9to5Mac（2025-06-09）《Apple unveils iOS 26 with Liquid Glass redesign…》: https://9to5mac.com/2025/06/09/ios-26/
- 9to5Mac（2025-09-15）《iOS 26 is now available, here's what's new for iPhone》: https://9to5mac.com/2025/09/15/ios-26-now-available/
- 9to5Mac（2024-07-17）《Apple Books in iOS 18 adds new feature designed to save you money》: https://9to5mac.com/2024/07/17/apple-books-in-ios-18-adds-new-feature-designed-to-save-you-money/
- BetaProfiles《iOS 27.2 Beta 3: Every Change in Screenshots》: https://betaprofiles.com/in-the-loop/ios-27-2-beta-3/ ；完整版 https://betaprofiles.com/in-the-loop/ios-27-2/
- Beta Profiles Forum《What's New in iOS 27.2 Beta 3》: https://forum.betaprofiles.com/t/whats-new-in-ios-27-2-beta-3/23320
- Apfelpatient（2026-10-06）《iOS 27.2: Apple Books gets a redesigned reading view》: https://www.apfelpatient.com/news/ios-27-2-apple-books-reading-view
- APPDOOK（2026-10-07）《Apple Books redesign in iOS 27.2 beta 3》: https://appdook.com/news/apple-books-ios-27-2-beta-3-progress-bar-bookmark-redesign
- Volatile Inputs《iOS Design Evolution: iOS 6 vs 7 vs 18 vs 26 Screenshots》: https://volatileinputs.com/projects/the-evolution-of-ios-design-screenshots/
- MacStories《iOS and iPadOS 18: The MacStories Review》（Page 5，Books 部分）: https://www.macstories.net/stories/ios-and-ipados-18-the-macstories-review/5/
- AppleInsider《Inside Apple Books -- the best app for book lovers》: https://appleinsider.com/inside/ios-18/tips/inside-apple-books----the-best-app-for-book-lovers
- TidBITS《How Apple's Books App Has Changed in iOS 16》: https://tidbits.com/2022/10/03/apples-books-ios-16/
- Apple 官方页: https://www.apple.com/apple-books/
- Apple Books App Store: https://apps.apple.com/us/app/apple-books/id364709193
- ScreensDesign《Apple Books UI Breakdown》: https://screensdesign.com/showcase/apple-books

### 6.2 App Store 条目（截图来自 `itunes.apple.com/search` API 返回的 `mzstatic.com` 原图，统一改为 `2000x4320bb` 取原分辨率）
- Kindle https://apps.apple.com/us/app/amazon-kindle-reading-app/id302584613 ・ Kobo https://apps.apple.com/us/app/kobo-books-audiobooks/id301259483 ・ Everand https://apps.apple.com/us/app/everand-audiobooks-ebooks/id542557212 ・ Google Play Books https://apps.apple.com/us/app/google-play-books-audiobooks/id400989007
- Libby https://apps.apple.com/us/app/libby-the-library-app/id1076402606 ・ Hoopla https://apps.apple.com/us/app/hoopla-your-library-anywhere/id580643740 ・ NOOK https://apps.apple.com/us/app/barnes-noble-nook/id373582546
- Readest https://apps.apple.com/us/app/readest-ebook-reader/id6738622779 ・ Anx Reader https://apps.apple.com/us/app/anx-reader/id6743196413 ・ Yomu https://apps.apple.com/us/app/yomu-ebook-reader/id562211012
- MapleRead CX https://apps.apple.com/us/app/mapleread-cx/id1128582526 ・ KyBook 3 https://apps.apple.com/us/app/kybook-3-ebook-reader/id1348198785 ・ PocketBook https://apps.apple.com/us/app/pocketbook-reader/id805488884 ・ FBReader https://apps.apple.com/us/app/fbreader-epub-and-fb2-reader/id1067172178
- BookFusion https://apps.apple.com/us/app/bookfusion/id1141834096 ・ Chunky https://apps.apple.com/us/app/chunky-comics-reader/id6800867682 ・ Panels https://apps.apple.com/us/app/panels-comic-reader/id1236567663
- 微信读书 https://apps.apple.com/cn/app/id952059546 ・ 得到 https://apps.apple.com/cn/app/id1016323413 ・ 多看 https://apps.apple.com/cn/app/id517850153 ・ 豆瓣阅读 https://apps.apple.com/cn/app/id560068813 ・ Neat Reader https://apps.apple.com/cn/app/epub-reader-neat/id1447589941 ・ 掌阅 https://apps.apple.com/cn/app/id463150061 ・ 起点读书 https://apps.apple.com/cn/app/id534174796 ・ 番茄小说 https://apps.apple.com/cn/app/id1468454200
- Readwise Reader https://apps.apple.com/us/app/readwise-reader/id1567599761 ・ Matter https://apps.apple.com/us/app/matter-reading-app/id1501592184 ・ Reeder https://apps.apple.com/us/app/reeder/id6475002485 ・ Reeder Classic https://apps.apple.com/us/app/reeder-classic/id1529445840 ・ GoodLinks https://apps.apple.com/us/app/goodlinks-read-later/id1474335294 ・ Instapaper https://apps.apple.com/us/app/instapaper/id288545208 ・ NetNewsWire https://apps.apple.com/us/app/netnewswire-rss-reader/id1480640210 ・ ReadKit https://apps.apple.com/us/app/readkit-reading-hub/id1615798039
- PDF Expert https://apps.apple.com/us/app/pdf-expert-editor-reader/id743974925 ・ LiquidText https://apps.apple.com/us/app/liquidtext/id922765270 ・ MarginNote 5 https://apps.apple.com/us/app/marginnote-5-pdf-ai-notes/id1531657269 ・ Flexcil https://apps.apple.com/us/app/flexcil-note-good-pdf-reader/id1531466462 ・ Highlights https://apps.apple.com/us/app/highlights-pdf-reader-notes/id1498912833 ・ Papers https://apps.apple.com/us/app/papers-by-readcube/id864042981
- Craft https://apps.apple.com/us/app/craft-notes-docs-tasks/id1487937127 ・ Bear https://apps.apple.com/us/app/bear-markdown-notes-journal/id1016366447 ・ Ulysses https://apps.apple.com/us/app/ulysses-writing-app/id1225570693 ・ iA Writer https://apps.apple.com/us/app/ia-writer-focused-writing/id775737172 ・ Obsidian https://apps.apple.com/us/app/obsidian-connected-notes/id1557175442
- Apple iTunes Search API 入口: https://itunes.apple.com/search?term=…&entity=software&country=us

### 6.3 官网 / GitHub 原图
- Readest 仓库截图目录: https://github.com/readest/readest/tree/main/data/screenshots （README 原图：`annotations.png`、`theming_dark_mode.png`、`footnote_popover.png` 等）
- Readest 官网: https://readest.com ・ foliate-js: https://github.com/johnfactotum/foliate-js ・ PDF.js: https://github.com/mozilla/pdf.js ・ marked: https://github.com/markedjs/marked ・ Pele（Mermaid→SVG）: https://github.com/obsidianmd/pele
- Anx Reader 仓库截图目录: https://github.com/Anxcye/anx-reader/tree/develop/docs/images （`mobile1..9.png`）
- Readwise Reader 官网: https://readwise.io/read （`cloudfront.net/static/images/reader/*.webp`）
- Matter 官网: https://www.getmatter.com （`/home/m/queue-fill-raw.webp`）
- GoodLinks 官网: https://goodlinks.app （`/assets/*.png` 中的长按菜单图）
- Reeder 官网: https://reeder.app ・ Bear: https://bear.app ・ Craft: https://craft.do ・ iA Writer: https://ia.net/writer ・ Obsidian: https://obsidian.md
- Yomu: https://www.yomuapp.com （注：`yomuapp.com` 是另一款艺术品扫描 App，与本书阅读器 Yomu 无关，已剔除）

### 6.4 Android 玻璃/模糊技术资料
- Haze（chrisbanes/haze）: https://github.com/chrisbanes/haze ・ 文档: https://chrisbanes.github.io/haze/latest/ ・ 平台差异: https://chrisbanes.github.io/haze/latest/blur/platforms/ ・ 与 Modifier.blur 对比: https://chrisbanes.github.io/haze/latest/blur/usage/
- Miuix（compose-miuix-ui/miuix）: https://github.com/compose-miuix-ui/miuix ・ Blur 文档: https://github.com/compose-miuix-ui/miuix/blob/main/docs/guide/blur.md ・ Glass 文档: https://compose-miuix-ui.github.io/miuix/guide/glass
- mochi-compose: https://github.com/feice11/mochi-compose
- Liquid Miuix（配方参考，kyant0/backdrop 折射）: https://github.com/chengxixian/liquid-miuix
- 用户现有 Web 版对照样本：`/workspace/随身书房_Web版/`、`/workspace/随身书房_shots/`

---

## 7. 全部已下载截图清单表（145 张）

> 目录：`research/ios_readers_ui/screenshots/`；命名规则 `<app>_<screen>_<n>.<ext>`（App Store 预览统一为 `*_store_NN`）。「尺寸」为实测像素（宽×高）。

| # | 品类 | App | 文件名 | 画面 / 看点 | 尺寸 | 来源 |
|---|---|---|---|---|---|---|
| | **Apple Books 专题** | | | | | |
| 1 | AB | Apple Books | `applebooks_ios6_7_18_26_home_compare_light_01.png` | Home 四代同屏对比（iOS 6 / 7 / 18 / 26，浅色）：看大标题、封面卡片与底栏从实色到悬浮玻璃的演变 | 2560×1505 | volatileinputs.com |
| 2 | AB | Apple Books | `applebooks_ios6_7_18_26_home_compare_dark_01.png` | Home 四代同屏对比（深色） | 2560×1505 | volatileinputs.com |
| 3 | AB | Apple Books | `applebooks_ios6_7_18_26_search_compare_light_01.png` | Search 四代同屏对比（浅色）：搜索页从空白到分组建议 | 2560×1505 | volatileinputs.com |
| 4 | AB | Apple Books | `applebooks_ios6_7_18_26_search_compare_dark_01.png` | Search 四代同屏对比（深色） | 2560×1505 | volatileinputs.com |
| 5 | AB | Apple Books | `applebooks_ios18_home_01.png` | iOS 18 Home（从对比图裁出）：大标题、Continue、Top Picks、Want to Read，底部实色 TabBar | 612×1329 | volatileinputs.com（对比图裁剪） |
| 6 | AB | Apple Books | `applebooks_ios18_home_dark_01.png` | iOS 18 Home 深色 | 612×1329 | volatileinputs.com（对比图裁剪） |
| 7 | AB | Apple Books | `applebooks_ios18_search_01.png` | iOS 18 Search 浅色 | 612×1329 | volatileinputs.com（对比图裁剪） |
| 8 | AB | Apple Books | `applebooks_ios18_search_dark_01.png` | iOS 18 Search 深色 | 612×1329 | volatileinputs.com（对比图裁剪） |
| 9 | AB | Apple Books | `applebooks_ios26_home_01.png` | iOS 26 Home：Liquid Glass 悬浮胶囊 TabBar，内容从玻璃下穿过 | 613×1329 | volatileinputs.com（对比图裁剪） |
| 10 | AB | Apple Books | `applebooks_ios26_home_dark_01.png` | iOS 26 Home 深色 | 613×1329 | volatileinputs.com（对比图裁剪） |
| 11 | AB | Apple Books | `applebooks_ios26_search_01.png` | iOS 26 Search | 613×1329 | volatileinputs.com（对比图裁剪） |
| 12 | AB | Apple Books | `applebooks_ios26_search_dark_01.png` | iOS 26 Search 深色 | 613×1329 | volatileinputs.com（对比图裁剪） |
| 13 | AB | Apple Books | `applebooks_ios18_guide_home_01.png` | Apple 支持文档图（iOS 18，2024-11 快照）：Home 原版 | 490×1008 | support.apple.com via web.archive.org (2024-11-14) |
| 14 | AB | Apple Books | `applebooks_ios18_guide_library_01.png` | Apple 支持文档图（iOS 18）：Library 2 列网格 + Collections 行 + 实色底栏 | 490×1008 | support.apple.com via web.archive.org (2024-11-15) |
| 15 | AB | Apple Books | `applebooks_ios18_guide_reader_01.png` | Apple 支持文档图（iOS 18）：阅读页呼出控件——X 在右上、菜单在右下 | 854×1134 | support.apple.com via web.archive.org (2024-11-14) |
| 16 | AB | Apple Books | `applebooks_ios18_guide_themes_01.png` | Apple 支持文档图（iOS 18）：Themes & Settings 面板 | 886×1016 | support.apple.com via web.archive.org (2024-11-14) |
| 17 | AB | Apple Books | `applebooks_ios18_guide_lineguide_01.png` | Apple 支持文档图（iOS 18）：Line Guide 单行聚焦 | 490×1146 | support.apple.com via web.archive.org (2024-11-14) |
| 18 | AB | Apple Books | `applebooks_ios26_guide_home_01.png` | Apple 支持文档图（iOS 26，2025-10 快照）：Home | 490×1008 | support.apple.com via web.archive.org (2025-10-13) |
| 19 | AB | Apple Books | `applebooks_ios26_guide_library_01.png` | Apple 支持文档图（iOS 26）：Library——圆玻璃按钮、悬浮玻璃 TabBar、3% 进度与 SAMPLE 红签 | 490×1008 | support.apple.com via web.archive.org (2025-11-12) |
| 20 | AB | Apple Books | `applebooks_ios26_guide_reader_01.png` | Apple 支持文档图（iOS 26）：阅读页呼出——X 进玻璃圆、底部仍为菜单 | 854×1096 | support.apple.com via web.archive.org (2025-10-13) |
| 21 | AB | Apple Books | `applebooks_ios26_guide_themes_01.png` | Apple 支持文档图（iOS 26）：Themes & Settings 面板 | 886×1008 | support.apple.com via web.archive.org (2025-10-13) |
| 22 | AB | Apple Books | `applebooks_ios26_guide_lineguide_01.png` | Apple 支持文档图（iOS 26）：Line Guide | 782×1008 | support.apple.com via web.archive.org (2025-10-13) |
| 23 | AB | Apple Books | `applebooks_guide_library_01.png` | Apple 支持文档图（当前 / iOS 27.x）：Library 网格 | 490×1008 | support.apple.com (2026-12) |
| 24 | AB | Apple Books | `applebooks_support_home_01.png` | Apple 支持文档图（当前 / iOS 27.x）：Home——阅读目标环 3/15、Continue 横滑卡、Top Picks 编辑卡、悬浮玻璃 TabBar | 490×1008 | support.apple.com |
| 25 | AB | Apple Books | `applebooks_support_reader_01.png` | Apple 支持文档图（当前 / iOS 27.2 版式）：阅读页——X 左上、书签右上、返回左下、… 菜单右下、底部进度条 | 854×1166 | support.apple.com |
| 26 | AB | Apple Books | `applebooks_support_themes_01.png` | Apple 支持文档图（iOS 27.x）：Themes & Settings——半透明上滑面板、字号/滚动/外观分段、亮度、六主题、Customize | 886×1008 | support.apple.com |
| 27 | AB | Apple Books | `applebooks_support_highlight_01.png` | Apple 支持文档图（iOS 27.x）：长按高亮后的上下文菜单（高亮黄、注记、复制等） | 490×1008 | support.apple.com |
| 28 | AB | Apple Books | `apple-books-ios-27-2-b3.jpg` | 9to5Mac：iOS 27.2 beta 3 阅读页——右侧进度条、左上 X、右上书签、左下返回、右下 Liquide Glass 三点菜单 | 2000×1000 | 见正文来源 |
| 29 | AB | Apple Books | `apple-books-ios-27-2-betas.jpg` | 9to5Mac：iOS 27.2 深色阅读页新菜单（左三行胶囊）与旧气泡菜单（右）对比 | 2000×1000 | 见正文来源 |
| 30 | AB | Apple Books | `applebooks_ios27_2_betaprofiles_menu_01.jpg` | BetaProfiles：iOS 27.2 beta 2（左，旧菜单）vs beta 3（右，标准 Liquid Glass 菜单） | 1500×2000 | betaprofiles.com |
| 31 | AB | Apple Books | `applebooks_store_01.png` | App Store 官方图：Home（Continue / Top Picks / Want to Read） | 1320×2868 | apps.apple.com |
| 32 | AB | Apple Books | `applebooks_store_02.png` | App Store 官方图：有声书播放器（Atomic Habits，Chapter 16，进度条与 1x 倍速、定时） | 1320×2868 | apps.apple.com |
| 33 | AB | Apple Books | `applebooks_store_03.png` | App Store 官方图：阅读页 + Themes & Settings 示例（Calm 主题选中，六主题格） | 1320×2868 | apps.apple.com |
| 34 | AB | Apple Books | `applebooks_store_04.png` | App Store 官方图：Book Store（More To Explore、栏目卡、TabBar） | 1320×2868 | apps.apple.com |
| 35 | AB | Apple Books | `applebooks_store_05.png` | App Store 官方图：Reading Goals（目标环、连续天数、年度已读书封） | 1320×2868 | apps.apple.com |
| | **第一方 / 平台大厂电子书** | | | | | |
| 36 | P | Kindle for iOS | `kindle_store_01.jpg` | Library：2 列封面墙 + Sample/SAMPLE 红签 + 底部 Reading/Shop/Library/More 标签 | 1260×2736 | apps.apple.com (mzstatic) |
| 37 | P | Kindle for iOS | `kindle_store_03.jpg` | 阅读中呼出 Aa/Customization：字体、字号、页色（白/米/黑）与深色模式 | 1260×2736 | apps.apple.com (mzstatic) |
| 38 | P | Kindle for iOS | `kindle_store_04.jpg` | 高亮后 Notebook：高亮文字上方的 yellow 选区 + 黑底工具栏（Highlight / Look up / Ask / Note / Copy），下方 Dictionary 释义卡 | 1260×2736 | apps.apple.com (mzstatic) |
| 39 | P | Kindle for iOS | `kindle_store_06.jpg` | Read and Listen：朗读播放条与正文并置（深色） | 1260×2736 | apps.apple.com (mzstatic) |
| 40 | P | Kobo Books | `kobo_store_03.jpg` | Home：Recent / Recommended eBooks，顶栏大标题 + 搜索，卡片式封面 | 1290×2796 | apps.apple.com (mzstatic) |
| 41 | P | Kobo Books | `kobo_store_04.jpg` | Reading settings 面板：亮度 + Tone（Light/Sepia/Charcoal/Dark）+ Font/Margins/Line spacing/Alignment 滑块 | 1290×2796 | apps.apple.com (mzstatic) |
| 42 | P | Kobo Books | `kobo_store_05.jpg` | 选中文字后的 Annotate 菜单：Highlight / Note / Dictionary / Copy + 高亮颜色圆点（粉/黄/绿/蓝/紫） | 1290×2796 | apps.apple.com (mzstatic) |
| 43 | P | Kobo Books | `kobo_store_06.jpg` | Look up：查词/翻译/搜索/Wikipedia 统一底部工具条 + 词典弹层 | 1290×2796 | apps.apple.com (mzstatic) |
| 44 | P | Everand (Scribd) | `everand_store_02.png` | 书目详情页（All in one subscription）：封面、简介、有声书/电子书切换 | 1242×2208 | apps.apple.com (mzstatic) |
| 45 | P | Google Play Books | `playbooks_store_01.png` | 多端阅读展示（手机/平板/笔记本） | 1290×2796 | apps.apple.com (mzstatic) |
| 46 | P | Google Play Books | `playbooks_store_02.png` | Shelves 列表：Books 下按主题分组的书架行（Comic books / Learning / Fantasy…） | 1290×2796 | apps.apple.com (mzstatic) |
| 47 | P | Libby | `libby_store_02.png` | 图书馆书架（Libby Academy Public Library）：筛选 chip（newest/popular/random/available now）+ 封面网格 | 1290×2796 | apps.apple.com (mzstatic) |
| 48 | P | Libby | `libby_store_03.png` | 有声书播放器：全屏封面 + 进度 + Chapter II + 章节刻度 | 1290×2796 | apps.apple.com (mzstatic) |
| 49 | P | Libby | `libby_store_04.png` | 电子书阅读页：纯白底、黑色衬线、首字下沉 Drop Cap、页眉书名（RANSOM）、章节进度 2% 与时间 | 1290×2796 | apps.apple.com (mzstatic) |
| 50 | P | Hoopla | `hoopla_store_02.jpg` | 听书/阅读播放器（深色，封面 + 章节 + 底部播放控制） | 1290×2796 | apps.apple.com (mzstatic) |
| 51 | P | Barnes & Noble NOOK | `nook_store_02.jpg` | Library：Recent / All Titles 分段 + 封面网格 + 底部导航 | 1242×2208 | apps.apple.com (mzstatic) |
| | **第三方独立精品电子书** | | | | | |
| 52 | I | Yomu | `yomu_store_01.png` | 阅读页（浅色）：白底衬线正文 + 黄色高亮 + 段落缩进；极简 | 1320×2868 | apps.apple.com (mzstatic) |
| 53 | I | Yomu | `yomu_store_02.png` | 书架（Libri 列表）：首封 + 进度环 + 作者书名，白底分组列表 | 1320×2868 | apps.apple.com (mzstatic) |
| 54 | I | Yomu | `yomu_store_04.png` | 批注编辑页 Annotation：日期/位置元信息 + 摘录 + Note 输入 + 顶部 X 与绿色 ✓ | 1320×2868 | apps.apple.com (mzstatic) |
| 55 | I | Yomu | `yomu_store_05.png` | Preferences 设置单页：Design / Reader style / Theme / Reader fonts / Mode / Reader appearance / Size / Line height / Alignment / Layout / Content / Margins / Direction 分组表单（纯白） | 1320×2868 | apps.apple.com (mzstatic) |
| 56 | I | Yomu | `yomu_store_06.png` | 书架网格/列表混排（Ollama 搜索条 + 封面 + 选择圆圈） | 1320×2868 | apps.apple.com (mzstatic) |
| 57 | I | MapleRead CX | `maplereadcx_store_01.png` | 阅读页 + 纸张材质呼出面板：亮度、Day/Night、Edit Theme、Switch Theme、书封/书签/生词本/高亮等 | 1242×2208 | apps.apple.com (mzstatic) |
| 58 | I | MapleRead CX | `maplereadcx_store_02.png` | Page Layout 面板：字体/页眉/页脚/版式/缩进/行距以及开关列表（旧式拟物边框） | 1242×2208 | apps.apple.com (mzstatic) |
| 59 | I | KyBook 3 | `kybook3_store_01.png` | 书库网格（4 列小封面 + 顶部筛选 chips），旧式 iOS 6 风 | 1242×2208 | apps.apple.com (mzstatic) |
| 60 | I | KyBook 3 | `kybook3_store_02.png` | 阅读页：皮革纹理背景 + 选中文字的黑胶囊工具条（Mark / Copy / More） | 1242×2208 | apps.apple.com (mzstatic) |
| 61 | I | PocketBook Reader | `pocketbook_store_01.png` | Books：彩色圆形分类图标行 + 封面网格（天蓝/薄荷绿渐变） | 1320×2868 | apps.apple.com (mzstatic) |
| 62 | I | PocketBook Reader | `pocketbook_store_02.png` | 书库列表 + 设备同步展示（青紫渐变背景） | 1320×2868 | apps.apple.com (mzstatic) |
| 63 | I | FBReader | `fbreader_store_01.png` | 书库封面网格（Recent 排序、底部 4 个 Tab）——信息密度高、样式老旧 | 1242×2208 | apps.apple.com (mzstatic) |
| 64 | I | FBReader | `fbreader_store_02.png` | 阅读页（米黄纸底）+ 多色高亮与选中文字菜单 | 1242×2208 | apps.apple.com (mzstatic) |
| 65 | I | Readest | `readest_store_01.png` | Library 封面网格（粉蓝渐变营销底），封面圆角与进度环 | 1284×2778 | apps.apple.com (mzstatic) |
| 66 | I | Readest | `readest_store_03.png` | 阅读页：纯白纸 + 黑色衬线 + 底部胶囊朗读/设置条（TTS 播放中） | 1284×2778 | apps.apple.com (mzstatic) |
| 67 | I | Readest | `readest_store_04.png` | 选中文字：黄色高亮 + 下方圆形色点（黄/绿/蓝等）+ 浮出工具条 View More / Copy / Highlight / Note | 1284×2778 | apps.apple.com (mzstatic) |
| 68 | I | Readest | `readest_store_05.png` | Translate 侧栏：原文/译文对照 + Auto Detect / Italian 语言选择 | 1284×2778 | apps.apple.com (mzstatic) |
| 69 | I | Readest | `readest_footnote_popover_01.png` | 桌面端：脚注弹出浮层（两栏排版 + 页内脚注 popover） | 2784×1774 | github.com/readest/readest |
| 70 | I | Readest | `readest_reading_annotations_01.png` | 桌面端：双栏批注工作区（左侧 Annotations 列表 + 右侧高亮正文） | 2784×1774 | github.com/readest/readest |
| 71 | I | Anx Reader | `anxreader_store_01.png` | 智能书架 Smart Shelves：按进度/年代/风格自动分组的横向书架 | 1320×2868 | apps.apple.com (mzstatic) |
| 72 | I | Anx Reader | `anxreader_store_02.png` | AI Partner：会话式思维导图（MindMap Draw）面板 | 1320×2868 | apps.apple.com (mzstatic) |
| 73 | I | Anx Reader | `anxreader_store_03.png` | 多端同步展示（iPhone / iPad / Mac） | 1320×2868 | apps.apple.com (mzstatic) |
| 74 | I | Anx Reader | `anxreader_store_04.png` | 长按取词：选区下方浮动工具条 + 色点 + 翻译/复制/高亮/笔记/查询等 | 1320×2868 | apps.apple.com (mzstatic) |
| 75 | I | Anx Reader | `anxreader_store_05.png` | Reading Style 面板：字号、字体、行距、段距、边距、对齐、主题预设与实时预览 | 1320×2868 | apps.apple.com (mzstatic) |
| 76 | I | Anx Reader | `anxreader_store_06.png` | Full Translation 双语对照：原段落与译文逐段交替 | 1320×2868 | apps.apple.com (mzstatic) |
| 77 | I | BookFusion | `bookfusion_store_01.png` | Bookshelf（蓝色顶栏）：Books/Series/Highlights/Reviews 标签 + 最近在读卡片 | 1242×2208 | apps.apple.com (mzstatic) |
| 78 | I | BookFusion | `bookfusion_store_02.png` | 阅读页：黄色纸底 + 顶部搜索/字体/目录按钮 + 插画正文 | 1242×2208 | apps.apple.com (mzstatic) |
| 79 | I | Chunky Comics Reader | `chunky_store_01.png` | 漫画书库：按系列折叠的网格（Little Nemo 1-14，14 funetti）+ 进度角标 | 1320×2868 | apps.apple.com (mzstatic) |
| 80 | I | Chunky Comics Reader | `chunky_store_02.png` | 漫画阅读器：双页并排 + 底部进度擦除条 1/4 | 1320×2868 | apps.apple.com (mzstatic) |
| 81 | I | Panels | `panels_store_01.jpg` | On My iPhone 书架：3 列封面 + 底部 TabBar | 1290×2796 | apps.apple.com (mzstatic) |
| 82 | I | Panels | `panels_store_03.jpg` | Reading Now：大卡片式继续阅读 | 1290×2796 | apps.apple.com (mzstatic) |
| 83 | I | Panels | `panels_store_04.jpg` | Library 列表视图：封面 + 标题 + 页数 + 进度行 | 1290×2796 | apps.apple.com (mzstatic) |
| 84 | I | Panels | `panels_store_05.jpg` | 阅读设置弹层：Multiple reading modes（Presets / Configure Reader / Image Filters / Infinite Scrolling / Page Transition / Reader Settings） | 1290×2796 | apps.apple.com (mzstatic) |
| | **中文生态阅读器** | | | | | |
| 85 | C | 微信读书 | `weread_store_01.jpg` | 书籍详情页：深色玻璃质感卡片 +「推荐值 89.7%」徽章 + 微信好友在读头像行 | 1242×2208 | apps.apple.com (mzstatic) |
| 86 | C | 微信读书 | `weread_store_03.jpg` | 首页：搜索框 + 本周阅读时长 + 分类 icon + 推荐书卡 | 1242×2208 | apps.apple.com (mzstatic) |
| 87 | C | 微信读书 | `weread_store_05.jpg` | 发现页：有声书/书友/推荐书封横滑 + 今日推荐 | 1242×2208 | apps.apple.com (mzstatic) |
| 88 | C | 得到电子书 | `dedao_store_02.jpg` | 电子书首页：排行榜标签（热门榜/新书榜/文学榜）+ 封面网格 | 1242×2208 | apps.apple.com (mzstatic) |
| 89 | C | 多看阅读 | `duokan_store_02.png` | 「全网爆文」列表：橙色渐变顶栏 + 分类 icon 行 + 带封面的文章流 | 1242×2208 | apps.apple.com (mzstatic) |
| 90 | C | 多看阅读 | `duokan_store_04.png` | 「精致排版」：暖米黄纸底 + 竖排中文标题 + 深褐正文（用户明确不喜欢的纸壳色） | 1242×2208 | apps.apple.com (mzstatic) |
| 91 | C | 掌阅 iReader | `zhangyue_store_03.jpg` | 多格式兼容：书架网格上叠蓝色导入面板（EPUB/PDF/TXT），渐变蓝背景 | 1242×2208 | apps.apple.com (mzstatic) |
| 92 | C | 起点读书 | `qidian_store_03.jpg` | 书籍详情：橙金渐变海报 + 榜单书封列表（热门神作） | 1179×2556 | apps.apple.com (mzstatic) |
| 93 | C | 起点读书 | `qidian_store_05.jpg` | 「本章说」：段落后内联评论气泡 + 书评条（网文独家微交互，值得偷） | 1179×2556 | apps.apple.com (mzstatic) |
| 94 | C | 番茄小说 | `qieman_store_02.jpg` | 「海量漫剧」：3 列女性向漫剧封面，粉紫渐变营销底 | 1284×2778 | apps.apple.com (mzstatic) |
| 95 | C | 番茄小说 | `qieman_store_04.jpg` | 「个人档案」：阅读档案统计卡 + 角色主页（红/橙渐变、卡片拥挤） | 1284×2778 | apps.apple.com (mzstatic) |
| 96 | C | 豆瓣阅读 | `doubanread_store_01.png` | 书籍详情（深紫蓝影视海报式）：字数/评价/推荐票数行 + 简介折叠 + 目录 | 1206×2622 | apps.apple.com (mzstatic) |
| 97 | C | Neat Reader | `neatreader_store_02.png` | 书架：顶部搜索/排序 + 封面网格（含已读进度） | 1242×2208 | apps.apple.com (mzstatic) |
| | **稍后读 / RSS / 长文** | | | | | |
| 98 | R | Readwise Reader | `readwise_anywhere_phone_01.webp` | 官网真机图：深色文章阅读页——黄色高亮 + 悬浮底部工具条（Text-to-Speech 等）+ 极简顶栏 | 516×1054 | readwise.io/read |
| 99 | R | Readwise Reader | `readwise_store_01.png` | Home：Continue reading + 主题书架（Artificial Intelligence / Growth / Shortlist），暗色底 + 白卡 | 1242×2208 | apps.apple.com (mzstatic) |
| 100 | R | Readwise Reader | `readwise_store_02.png` | 选中文字：黄色高亮 + 白色胶囊菜单（Highlight / Note / Copy / Translate / Look Up） | 1242×2208 | apps.apple.com (mzstatic) |
| 101 | R | Readwise Reader | `readwise_store_03.png` | Text-to-speech 播放器 + Ghostreader（Simplify/Summarize/TL;DR）面板 | 1242×2208 | apps.apple.com (mzstatic) |
| 102 | R | Readwise Reader | `readwise_store_06.png` | Inbox：文章卡片（来源 + 标题 + 摘要 + 时长）+ 右侧紫色 Later 快捷块 | 1242×2208 | apps.apple.com (mzstatic) |
| 103 | R | Readwise Reader | `readwise_store_07.png` | Views：Tags / Feeds / Articles / Books / Emails / PDFs / Tweets / Favorites 的行菜单 | 1242×2208 | apps.apple.com (mzstatic) |
| 104 | R | Matter | `matter_queue_01.webp` | 官网真机图：Queue 列表（纯黑底，每条 = 来源 · 标题 · 摘要 · 作者，无图片噪声） | 720×1566 | getmatter.com |
| 105 | R | Matter | `matter_store_01.jpg` | Top Picks 首页（黑底、大标题、精选卡片、Most Highlighted on Matter） | 1242×2208 | apps.apple.com (mzstatic) |
| 106 | R | Matter | `matter_store_03.jpg` | AI Narrator 朗读：文章正文 + 大标题 + 播放控制（深色 OLED） | 1242×2208 | apps.apple.com (mzstatic) |
| 107 | R | Reeder | `reeder_store_01.png` | Home 侧栏（红底营销图）：Home / Video / Audio / Saved（Links/Later/Bookmarks/Favorites）/ Shared | 1242×2208 | apps.apple.com (mzstatic) |
| 108 | R | Reeder | `reeder_store_02.png` | 统一时间线：单条卡片 = 来源图标 + 标题 + 摘要 + 缩略图 + 时间 + 讨论数，白卡红底 | 1242×2208 | apps.apple.com (mzstatic) |
| 109 | R | Reeder | `reeder_store_03.png` | 阅读页：暖纸 #F4F1EC 底 + 衬线正文 + 顶部圆形返回键 | 1242×2208 | apps.apple.com (mzstatic) |
| 110 | R | Reeder Classic | `reederclassic_store_01.png` | Feeds 列表：大标题 + 未读数 / 文件夹计数 | 1242×2208 | apps.apple.com (mzstatic) |
| 111 | R | Reeder Classic | `reederclassic_store_02.png` | Unread 列表：高密度三行文章行（标题/摘要/来源）+ 底部状态栏 | 1242×2208 | apps.apple.com (mzstatic) |
| 112 | R | GoodLinks | `goodlinks_store_01.png` | Unread 列表：白色列表 + 来源+时长+高亮条数（2 Highlights）+ 缩略图 | 1290×2796 | apps.apple.com (mzstatic) |
| 113 | R | GoodLinks | `goodlinks_store_02.png` | 阅读页：纯白底黑字 + 极简顶部（返回/搜索/更多） | 1290×2796 | apps.apple.com (mzstatic) |
| 114 | R | GoodLinks | `goodlinks_site_05.png` | 长按网页上下文菜单（毛玻璃）：Open in Browser / Delete / Export / Copy / Share / Remind Me / Edit / Find / Reader Settings | 720×1342 | goodlinks.app |
| 115 | R | Instapaper | `instapaper_store_01.png` | 阅读列表：标题 + 来源·剩余时间（newyorker.com · 11 of 13 min left）+ 摘要 + 缩略图 + 黄色 Notes 标签 | 1260×2736 | apps.apple.com (mzstatic) |
| 116 | R | Instapaper | `instapaper_store_02.png` | 第二张预览：保存/阅读列表界面（App Store 预览） | 1260×2736 | apps.apple.com (mzstatic) |
| 117 | R | NetNewsWire | `netnewswire_store_01.png` | Unread 深色列表 | 1320×2868 | apps.apple.com (mzstatic) |
| 118 | R | NetNewsWire | `netnewswire_store_02.png` | Unread 浅色列表 | 1320×2868 | apps.apple.com (mzstatic) |
| 119 | R | ReadKit | `readkit_store_01.png` | Unread 列表：大图卡片 + 来源/时间/标题/摘要（浅色卡） | 1320×2868 | apps.apple.com (mzstatic) |
| 120 | R | ReadKit | `readkit_store_03.png` | Light / Dark / Black 三模式同屏对比（#FFFFFF / #1E1E1E / #000000） | 1320×2868 | apps.apple.com (mzstatic) |
| | **PDF / 学术 / 批注** | | | | | |
| 121 | D | PDF Expert | `pdfexpert_store_02.jpg` | PDF 阅读批注：顶部 Annotate 工具条（高亮/笔/橡皮等）+ 页内手写批注 | 1260×2736 | apps.apple.com (mzstatic) |
| 122 | D | LiquidText | `liquidtext_store_01.jpg` | 主界面：PDF 正文 + 下方向右拖出的摘录工作区，粉色连线把批注与原文连起来 | 1242×2688 | apps.apple.com (mzstatic) |
| 123 | D | LiquidText | `liquidtext_store_03.jpg` | Compare & Connect：两篇文档并排 + 跨文档连线 | 1242×2688 | apps.apple.com (mzstatic) |
| 124 | D | LiquidText | `liquidtext_store_04.jpg` | Focus View：只留下高亮/摘录的压缩视图 | 1242×2688 | apps.apple.com (mzstatic) |
| 125 | D | MarginNote 5 | `marginnote_store_01.png` | PDF 阅读 + 摘录卡片悬浮脑图（黄色摘录卡挂在正文下方） | 1320×2868 | apps.apple.com (mzstatic) |
| 126 | D | MarginNote 5 | `marginnote_store_02.png` | 脑图工作区：节点卡片 + 连线 | 1320×2868 | apps.apple.com (mzstatic) |
| 127 | D | MarginNote 5 | `marginnote_store_03.png` | Active Recall：填空遮挡式记忆卡 | 1320×2868 | apps.apple.com (mzstatic) |
| 128 | D | Flexcil | `flexcil_store_02.png` | PDF 批注：顶部浮动画笔工具条（笔/文字/图片/套索/粘贴）+ 多文档标签页 | 1242×2208 | apps.apple.com (mzstatic) |
| 129 | D | Flexcil | `flexcil_store_03.png` | 单屏笔记 + PDF 分屏批注 | 1242×2208 | apps.apple.com (mzstatic) |
| 130 | D | Flexcil | `flexcil_store_04.png` | Popup viewer：浮动窗口叠在笔记上 | 1242×2208 | apps.apple.com (mzstatic) |
| 131 | D | Highlights | `highlights_store_01.png` | PDF 阅读页：顶部标题 + 手写高亮/笔记 | 1242×2208 | apps.apple.com (mzstatic) |
| 132 | D | Highlights | `highlights_store_03.png` | Powerful Notes：摘录卡片 + 表格（Survival Rate 示例） | 1242×2208 | apps.apple.com (mzstatic) |
| 133 | D | Papers by ReadCube | `papers_store_01.png` | My Papers（深色）：论文列表（标题 + 作者 + 年份） | 1320×2868 | apps.apple.com (mzstatic) |
| 134 | D | Papers by ReadCube | `papers_store_02.png` | 论文详情（浅色）：Overview / Metrics / Notes / Annotations 分段 + DOI/PMID | 1320×2868 | apps.apple.com (mzstatic) |
| | **写作 / 笔记** | | | | | |
| 135 | W | Craft | `craft_store_01.jpg` | 文档页：彩色渐变壁纸上的白色圆角文档卡（顶部圆形返回/分享/更多玻璃钮）——结构可抄、暖黄底色不抄 | 1290×2796 | apps.apple.com (mzstatic) |
| 136 | W | Craft | `craft_store_03.jpg` | Tasks + 长按上下文菜单（Schedule/Change Deadline/Remind/Mark Completed…） | 1290×2796 | apps.apple.com (mzstatic) |
| 137 | W | Bear | `bear_store_02.png` | 编辑器：纯白底 + 标题/标签/正文字重层级 + 顶部圆形返回与 info/… 胶囊 | 1242×2208 | apps.apple.com (mzstatic) |
| 138 | W | Bear | `bear_store_03.png` | 编辑键盘工具栏：格式/标题/清单等一排图标按钮 | 1242×2208 | apps.apple.com (mzstatic) |
| 139 | W | Bear | `bear_store_04.png` | 「The caffeine model」：白底文档内嵌 Mermaid 流程图 | 1242×2208 | apps.apple.com (mzstatic) |
| 140 | W | Bear | `bear_hero_iphone_01.jpg` | 官网：三台 iPhone 并排展示白色笔记界面（iPhone Air 风格） | 1258×919 | bear.app |
| 141 | W | Ulysses | `ulysses_store_02.png` | 编辑页：Markdown 高亮 + 选中文字弹出菜单（Highlight/Strikethrough/Redact/Annotation/Comment） | 1260×2736 | apps.apple.com (mzstatic) |
| 142 | W | Ulysses | `ulysses_store_03.png` | HTML 预览：黑白报刊式排版渲染（The City After Hours） | 1260×2736 | apps.apple.com (mzstatic) |
| 143 | W | iA Writer | `iawriter_compare_editor_01.webp` | 焦点模式：当前段落纯黑、其余淡灰 + 等宽字体 + 底部快捷键条 + 系统键盘 | 1412×2887 | ia.net |
| 144 | W | Obsidian | `obsidian_store_01.png` | 深色笔记页（#000000）：大标题 + 标签 pill + 正文层级 + 底部导航 | 1242×2208 | apps.apple.com (mzstatic) |
| 145 | W | Obsidian | `obsidian_store_02.png` | 浅色笔记页（#FFFFFF）：面包屑路径「Ideas / Writing is telepathy」+ 紫色标签 pill + 引用块 | 1242×2208 | apps.apple.com (mzstatic) |

---

## 8. 核验与局限

- **格式校验**：145 张全部通过 Pillow `Image.open().load()` 完整性校验，无 0 字节、无 HTML 403 页、无缩略图（最小为 490×1008 的 Apple 支持文档原图；App Store 预览多为 1242×2208 / 1320×2868 / 1290×2796）。已删除：`yomu_phone_*`（同名艺术的无关 App）、`bookfusion_*` 120px 小方块、`goodlinks_site_01/02` 等 43×50 标记图、`panels_reader_settings_*` 下载失败文件、以及若干重复/低价值 App Store 预览。
- **亲眼核验（`read_file` 全图查看）**：`applebooks_support_home_01.png`、`applebooks_support_reader_01.png`、`applebooks_support_themes_01.png`、`applebooks_support_highlight_01.png`、`applebooks_ios18_guide_reader_01.png`、`applebooks_ios18_guide_library_01.png`、`applebooks_ios26_guide_reader_01.png`、`applebooks_ios26_guide_library_01.png`、`applebooks_guide_library_01.png`、`apple-books-ios-27-2-b3.jpg`、`apple-books-ios-27-2-betas.jpg`、`applebooks_ios27_2_betaprofiles_menu_01.jpg`、`applebooks_ios6_7_18_26_*_compare_*`（对比图）等 13 张 Apple Books；以及 `readwise_anywhere_phone_01.webp`、`readwise_store_02.png`、`matter_queue_01.webp`、`yomu_store_01.png`、`yomu_store_05.png`、`kindle_store_03.jpg`、`kobo_store_04.jpg`、`libby_store_04.png`、`reeder_store_03.png`、`goodlinks_store_02.png`、`readest_store_04.png`、`anxreader_store_05.png`、`weread_store_01.jpg`、`weread_store_03.jpg`、`bear_store_02.png`、`craft_store_01.jpg`、`iawriter_compare_editor_01.webp`、`obsidian_store_02.png`、`instapaper_store_01.png`、`readkit_store_03.png`、`goodlinks_site_05.png`、`marginnote_store_01.png`、`liquidtext_store_01.jpg`、`flexcil_store_02.png` 等；另用**放大接触表**（`_data/sheets/zoom*.jpg`）逐张复核了其余全部 145 张的界面内容与可读性。
- **版本不确定性**：
  - Apple 支持文档当前版（2026-12-20）的阅读页/主题图显示的是 **iOS 27.2 版式**（X 左上、书签右上、返回左下、进度条），但 Apple 未在图片上标注 iOS 版本号，此判断依据版式特征与 9to5Mac 报道一致。
  - iOS 18 / iOS 26 支持文档图通过 Wayback Machine 快照取得，快照日期分别为 2024-11-14/15 与 2025-10-13/11-12，不能排除 Apple 在页面内保留了旧图；但四张图组内部风格一致，且与 Volatile Inputs 的 iOS 18/26 真机对比图互证。
  - iOS 27.2 新菜单细节来自媒体（9to5Mac / BetaProfiles / Apfelpatient）截图与文字报道，非 Apple 官方 release note。
- **未完成项**：Marvin 3、Hyphen、Omnivore 无在架条目/截图源；微信读书、豆瓣阅读、掌阅的正文阅读页不在 App Store 预览中，未另找第三方抓图；Apple Books 的 Contents/书签列表弹层原图未获取。以上均未用任何替代图冒充。
- **可复现脚本**（均在工作区）：`research/ios_readers_ui/_data/dl.py`（串行下载+校验）、`_data/itunes_lookup.py`、`_data/build_catalog.py`（清单生成）、`_data/contact_zoom.py`（接触表）。
