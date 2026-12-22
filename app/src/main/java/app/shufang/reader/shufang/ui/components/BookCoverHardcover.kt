@file:Suppress("FunctionNaming", "MagicNumber", "TooManyFunctions", "LongMethod")
package app.shufang.reader.shufang.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.components.shufangPress
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import app.shufang.reader.shufang.design.ShufangTheme
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.icons.MochiLucideIcon
import androidx.compose.ui.graphics.drawscope.scale as drawScale

// Modified by 随身书房 (2026-12-20): M1 核心原生 UI 组件 —— 虚拟精装书皮层 + 2 列无字书架网格。
// 视觉唯一依据：shufang-modules/UI_GUIDELINES.md §4、shufang-modules/ui-prototype/UI_DESIGN_SPEC.md §1.1/§2.1/§3.2。
// 颜色主源：既有 app.shufang.reader.shufang.design.ShufangTheme（不另造 Theme）；
// 仅补齐 UI_DESIGN_SPEC §1.1 中 M0 桥接尚未携带的规格 Token（统一收口在 ShufangUiTokens）。

/**
 * UI_DESIGN_SPEC §1.1 中 M0 [ShufangTheme] 尚未携带的精确规格 Token。
 * 组件内**不再散落任何 `Color(0x…)`**：后续把本对象整体迁入 `ShufangTheme.kt` 即可，无需改调用点。
 */
internal object ShufangUiTokens {
    // 强调色（克制）
    val AccentBlue: Color = Color(0xFF007AFF)
    val AccentBlueDark: Color = Color(0xFF0A84FF)

    // 文字层级
    val TextPrimaryInk: Color = Color(0xFF111113)
    val TextSecondary: Color = Color(0xFF636366)
    val TextTertiary: Color = Color(0xFF76767C)
    val TextOledBody: Color = Color(0xFFE5E5EA)

    // 语义状态色（仅小点 / 角标，UI_GUIDELINES §2）
    val Status5xxRed: Color = Color(0xFFFF3B30)

    // 细线
    val HairlineLight: Color = Color(0x1A000000) // #000 @ 10%
    val HairlineDark: Color = Color(0x24FFFFFF) // #FFF @ 14%
    val HairlineSoftLight: Color = Color(0x14000000) // #000 @ 8%
    val HairlineSoftDark: Color = Color(0x24FFFFFF) // #FFF @ 14%

    // 主页主卡默认深靛（取自《朝闻道》书封主色）与目标卡 / 分段底槽
    val HeroIndigo: Color = Color(0xFF1B2638)
    val GoalCardLight: Color = Color(0xFFFFFFFF)
    val SegTrayLight: Color = Color(0xFFE7E7ED)

    // 书封虚拟精装皮层
    val CoverShadow: Color = Color(0xFF0C1422)
    val CoverFallbackCoolWhite: Color = Color(0xFFF5F5F7)
    val CoverFallbackCoolWhiteBorder: Color = Color(0x1F000000)

    // 阅读器 / 迷你浏览器防透字磨砂浮层（浅色 white 92% + 纯白实底；OLED #1C1C1E 94% + 实底）
    val OverlayLightBase: Color = Color(0xFFFFFFFF)
    val OverlayLightTint: Color = Color(0xEBFFFFFF) // 92%
    val OverlayDarkBase: Color = Color(0xFF1C1C1E)
    val OverlayDarkTint: Color = Color(0xF01C1C1E) // 94%

    // 阅读目标半圆仪表
    val GaugeTrackLight: Color = Color(0xFFE5E5EA)
    val GaugeTrackDark: Color = Color(0xFF2C2C2E)
    val GaugeTickLight: Color = Color(0xFFDEDEE3)
    val GaugeTickDark: Color = Color(0xFF3A3A3C)

    fun accentBlue(dark: Boolean): Color = if (dark) AccentBlueDark else AccentBlue
}

/** 精装书封的统一基准尺寸（164 × 236 dp，2 列网格列宽）。 */
internal val ShufangCoverAspectRatio: Float = 164f / 236f

/** 无封面时的极简兜底色调：冷白（默认）/ 深靛。 */
enum class CoverFallbackTone { CoolWhite, DeepIndigo }

/** 书封 4dp 克制圆角（近直角精装书感；规范 §4 明确此物不走 G2 大圆角）。 */
private val CoverShape = RoundedCornerShape(4.dp)

private const val SPINE_CREASE_DP = 1f
private const val SPINE_HIGHLIGHT_DP = 1f
private const val SPINE_FADE_DP = 7f
private const val INNER_STROKE_DP = 0.5f
private const val COVER_CORNER_RADIUS_DP = 4f

/** 1×2 px 纸感细条纹瓦片（white @ 2.2% 1px 间隔），进程级复用，避免每次绘制重建 Bitmap。 */
private val PaperStripeTile by lazy {
    android.graphics.Bitmap.createBitmap(1, 2, android.graphics.Bitmap.Config.ARGB_8888).apply {
        setPixel(0, 0, android.graphics.Color.argb(6, 255, 255, 255)) // 2.2% ≈ 5.6/255 → 6
        setPixel(0, 1, android.graphics.Color.TRANSPARENT)
    }.asImageBitmap()
}

/**
 * 虚拟精装书皮层（UI_DESIGN_SPEC §2.1）：
 * - 4dp 克制圆角 + ContentScale.Crop（锚点可配）；
 * - 左侧 1dp 淡暗书脊折痕 + 紧挨 1dp 微高光 + 2–7dp 淡暗过渡；
 * - 2.2% 微纸感柔光叠加（顶部 6% 高光、底部 5% 压暗 + 1px 细条纹）；
 * - 0.5dp 黑 16% 内描边 + 1dp 白 10% 内高光（防白封面融底）；
 * - 双层贴地接触影（紧短投影 + 底部椭圆接触影）。
 *
 * 所有叠加层通过 [drawWithCache] 一次缓存 Brush / Shader，绘制阶段零对象分配；
 * 有封面时先铺兜底封面再叠 `AsyncImage`，加载中 / 失败时自然露出兜底，不闪空白框。
 *
 * @param modifier 必须携带尺寸（默认 `size(164.dp, 236.dp)`，也可传入 `fillMaxWidth().aspectRatio(...)`）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HardcoverBookCover(
    title: String,
    coverModel: Any?,
    modifier: Modifier = Modifier,
    cropAnchor: Alignment = Alignment.Center,
    fallbackTone: CoverFallbackTone = CoverFallbackTone.CoolWhite,
    author: String? = null,
    contentDescription: String? = null,
    compactFallback: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val resolvedContentDescription = contentDescription
        ?: stringResource(R.string.cover_content_description, title)
    // 横版网页剪藏图（如 GitHub OG 图）：改为完整 Fit 居中铺在干净白底上，绝不 Crop 截掉左右文字。
    var landscapeImage by remember(coverModel) { mutableStateOf(false) }
    val clickModifier = if (onClick == null && onLongClick == null) {
        Modifier
    } else {
        Modifier
            .shufangPress(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick?.let { longClick ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        longClick()
                    }
                }
            )
    }

    Box(
        modifier = modifier
            // 底部椭圆贴地接触影（与紧短投影构成双层贴地影）；Brush 在 drawWithCache 中一次缓存，绘制期零分配。
            .drawWithCache {
                val shadowH = 10.dp.toPx()
                val centerX = size.width / 2f
                val centerY = size.height - 1.dp.toPx()
                val radiusX = ((size.width - 14.dp.toPx()) / 2f).coerceAtLeast(1f)
                val brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to ShufangUiTokens.CoverShadow.copy(alpha = 0.22f),
                        0.55f to ShufangUiTokens.CoverShadow.copy(alpha = 0.12f),
                        1f to Color.Transparent
                    ),
                    center = Offset(centerX, centerY),
                    radius = radiusX
                )
                val scaleY = (shadowH / 2f) / radiusX
                val pivot = Offset(centerX, centerY)
                onDrawBehind {
                    drawScale(scaleX = 1f, scaleY = scaleY, pivot = pivot) {
                        drawCircle(brush = brush, radius = radiusX, center = pivot)
                    }
                }
            }
            .shadow(
                elevation = 2.dp,
                shape = CoverShape,
                clip = false,
                ambientColor = ShufangUiTokens.CoverShadow.copy(alpha = 0.10f),
                spotColor = ShufangUiTokens.CoverShadow.copy(alpha = 0.24f)
            )
            .clip(CoverShape)
            .semantics { this.contentDescription = resolvedContentDescription }
            .then(clickModifier)
    ) {
        // 无真实封面 → 精装排版兜底；有真实封面 → 只挂 Coil 图片（避免懒加载网格每项多搭一层文字布局）。
        if (coverModel == null) {
            FallbackCover(
                title = title,
                author = author,
                tone = fallbackTone,
                compact = compactFallback,
                modifier = Modifier.matchParentSize()
            )
        } else {
            AsyncImage(
                model = coverModel,
                contentDescription = null,
                contentScale = if (landscapeImage) ContentScale.Fit else ContentScale.Crop,
                alignment = if (landscapeImage) Alignment.Center else cropAnchor,
                onState = { state ->
                    if (state is AsyncImagePainter.State.Success) {
                        val intrinsic = state.painter.intrinsicSize
                        landscapeImage = intrinsic.width > 0f && intrinsic.height > 0f &&
                            intrinsic.width > intrinsic.height * 1.08f
                    }
                },
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        when {
                            landscapeImage -> Color.White
                            fallbackTone == CoverFallbackTone.DeepIndigo -> ShufangUiTokens.HeroIndigo
                            else -> ShufangUiTokens.CoverFallbackCoolWhite
                        }
                    )
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val px = 1.dp.toPx()
                    val hair = INNER_STROKE_DP.dp.toPx()
                    val corner = CornerRadius(COVER_CORNER_RADIUS_DP.dp.toPx(), COVER_CORNER_RADIUS_DP.dp.toPx())

                    val creaseWidth = SPINE_CREASE_DP * px
                    val highlightWidth = SPINE_HIGHLIGHT_DP * px
                    val fadeStart = (SPINE_CREASE_DP + SPINE_HIGHLIGHT_DP) * px
                    val fadeEnd = SPINE_FADE_DP * px
                    val spineFade = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.10f),
                            1f to Color.Transparent
                        ),
                        startX = fadeStart,
                        endX = fadeEnd.coerceAtMost(w)
                    )
                    val topSheen = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = 0.06f),
                            1f to Color.Transparent
                        ),
                        startY = 0f,
                        endY = h * 0.20f
                    )
                    val bottomShade = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.05f)
                        ),
                        startY = h * 0.82f,
                        endY = h
                    )
                    val stripeBrush = ShaderBrush(
                        ImageShader(PaperStripeTile, TileMode.Repeated, TileMode.Repeated)
                    )

                    onDrawBehind {
                        if (!landscapeImage) {
                            // 书脊过渡（2–7dp 淡暗）
                            drawRect(
                                brush = spineFade,
                                topLeft = Offset(fadeStart, 0f),
                                size = Size((fadeEnd - fadeStart).coerceAtLeast(0f), h)
                            )
                            // 书脊折痕（0–1dp 淡暗）与紧挨微高光（1–2dp）
                            drawRect(
                                color = Color.Black.copy(alpha = 0.22f),
                                topLeft = Offset.Zero,
                                size = Size(creaseWidth, h)
                            )
                            drawRect(
                                color = Color.White.copy(alpha = 0.34f),
                                topLeft = Offset(creaseWidth, 0f),
                                size = Size(highlightWidth, h)
                            )
                            // 纸感柔光：顶部 6% 高光 + 底部 5% 压暗 + 1px 细条纹
                            drawRect(brush = topSheen, size = Size(w, h * 0.20f))
                            drawRect(brush = bottomShade, topLeft = Offset(0f, h * 0.82f), size = Size(w, h * 0.18f))
                            drawRect(brush = stripeBrush, size = Size(w, h))
                        }
                        // 内描边：0.5dp 黑 16% 贴边 + 1dp 白 10% 内高光
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.10f),
                            topLeft = Offset(hair, hair),
                            size = Size((w - hair * 2f).coerceAtLeast(0f), (h - hair * 2f).coerceAtLeast(0f)),
                            cornerRadius = corner,
                            style = Stroke(width = px)
                        )
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.16f),
                            topLeft = Offset(hair / 2f, hair / 2f),
                            size = Size((w - hair).coerceAtLeast(0f), (h - hair).coerceAtLeast(0f)),
                            cornerRadius = corner,
                            style = Stroke(width = hair)
                        )
                    }
                }
        )
    }
}

/** 极简冷白 / 深靛排版兜底封面（无封面 TXT / MD 时将书名排在封面内部）。 */
@Composable
private fun FallbackCover(
    title: String,
    author: String?,
    tone: CoverFallbackTone,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val isIndigo = tone == CoverFallbackTone.DeepIndigo
    val background = if (isIndigo) ShufangUiTokens.HeroIndigo else ShufangUiTokens.CoverFallbackCoolWhite
    val content = if (isIndigo) Color.White else ShufangUiTokens.TextPrimaryInk
    val accent = ShufangUiTokens.AccentBlue
    val horizontal = if (compact) 5.dp else 12.dp
    val vertical = if (compact) 6.dp else 14.dp
    val titleStyle = remember(compact) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = if (compact) 8.sp else 15.sp,
            lineHeight = if (compact) 10.sp else 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (compact) 0.sp else (-0.15).sp,
            color = content
        )
    }
    Column(
        modifier = modifier
            .background(background)
            .then(
                if (isIndigo) Modifier else Modifier.border(0.5.dp, ShufangUiTokens.CoverFallbackCoolWhiteBorder)
            )
            .padding(horizontal = horizontal, vertical = vertical),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = title,
                style = titleStyle,
                maxLines = if (compact) 3 else 4,
                overflow = TextOverflow.Ellipsis
            )
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .width(22.dp)
                        .height(2.dp)
                        .background(accent, RoundedCornerShape(1.dp))
                )
            }
        }
        if (!compact) {
            Column {
                if (!author.isNullOrBlank()) {
                    Text(
                        text = author,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = content.copy(alpha = 0.62f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 9.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.1.sp,
                        color = content.copy(alpha = 0.46f)
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

/** 无字书架网格的一本书（只携带 UI 所需字段；页面直接由上游 `Book` 映射，不复制领域模型）。 */
@Immutable
data class BookshelfCoverItem(
    val id: String,
    val title: String,
    val author: String? = null,
    val coverModel: Any? = null,
    /** 0f..1f；未读为 0f。 */
    val progress: Float = 0f,
    val isFinished: Boolean = false,
)

/** 无字书架网格顶部文件夹行的只读模型（干净白底 + 尾部计数 + 细箭头）。 */
@Immutable
data class BookshelfFolderRowItem(
    val id: String,
    val name: String,
    val bookCount: Int,
    val finishedCount: Int = 0,
)

/**
 * 2 列大书封 + 无字模式（UI_GUIDELINES §5.1 / UI_DESIGN_SPEC §3.2）：
 * - 有真实封面时**绝不渲染书名 / 作者文字**，封面下只留一行极小进度微字（`3%` / `未读`）与淡灰 `…`；
 * - 无封面时书名排在 [HardcoverBookCover] 的素净兜底封面内部，不额外挂文字行；
 * - 列距 22dp、行距 12dp、页面水平内边距 20dp；`…` 保持 44dp 触控热区。
 */
@Composable
fun WordlessBookshelfGrid(
    items: List<BookshelfCoverItem>,
    onBookClick: (BookshelfCoverItem) -> Unit,
    onBookMoreClick: (BookshelfCoverItem) -> Unit,
    modifier: Modifier = Modifier,
    folders: List<BookshelfFolderRowItem> = emptyList(),
    onFolderClick: ((BookshelfFolderRowItem) -> Unit)? = null,
    onFolderLongClick: ((BookshelfFolderRowItem, Rect) -> Unit)? = null,
    onBookLongClick: ((BookshelfCoverItem) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    /** 每个书封在根布局中的实时边界，供上下文菜单 / 开书过渡动画作为锚点。 */
    onItemBounds: ((BookshelfCoverItem, Rect) -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (folders.isNotEmpty()) {
            // 文件夹与无字大书封共存：一组白色分组卡 + 左缩进 0.5dp 细线 + 尾部计数与细箭头。
            item(key = "shufang-folder-group", span = { GridItemSpan(maxLineSpan) }) {
                BookshelfFolderGroup(
                    folders = folders,
                    onFolderClick = onFolderClick,
                    onFolderLongClick = onFolderLongClick
                )
            }
        }
        items(
            items = items,
            key = { item -> item.id },
            contentType = { "shufang-wordless-cover" }
        ) { item ->
            WordlessCoverCell(
                item = item,
                onClick = { onBookClick(item) },
                onLongClick = onBookLongClick?.let { callback -> { callback(item) } },
                onMoreClick = { onBookMoreClick(item) },
                onBounds = onItemBounds?.let { callback -> { rect -> callback(item, rect) } }
            )
        }
    }
}

@Composable
private fun BookshelfFolderGroup(
    folders: List<BookshelfFolderRowItem>,
    onFolderClick: ((BookshelfFolderRowItem) -> Unit)?,
    onFolderLongClick: ((BookshelfFolderRowItem, Rect) -> Unit)?
) {
    val colors = ShufangTheme.colors
    val shape = MochiRoundedRectangle(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card, shape)
    ) {
        folders.forEachIndexed { index, folder ->
            if (index > 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp)
                        .height(0.5.dp)
                        .background(colors.separator)
                )
            }
            BookshelfFolderRow(item = folder, onClick = onFolderClick, onLongClick = onFolderLongClick)
        }
    }
}

@Composable
private fun BookshelfFolderRow(
    item: BookshelfFolderRowItem,
    onClick: ((BookshelfFolderRowItem) -> Unit)?,
    onLongClick: ((BookshelfFolderRowItem, Rect) -> Unit)?
) {
    val colors = ShufangTheme.colors
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val bounds = remember { arrayOfNulls<Rect>(1) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .shufangPress(interaction)
            .onGloballyPositioned { coordinates -> bounds[0] = coordinates.boundsInRoot() }
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = stringResource(R.string.bookshelf_open_folder, item.name),
                onClick = { onClick?.invoke(item) },
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback(item, bounds[0] ?: Rect.Zero)
                    }
                }
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MochiLucideIcon(name = "folder", size = 22.dp, tint = ShufangUiTokens.AccentBlue)
        Spacer(Modifier.width(14.dp))
        Text(
            text = item.name,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Normal,
                color = colors.textPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bookshelf_folder_count, item.bookCount),
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = colors.textSecondary
            ),
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        MochiLucideIcon(name = "chevron-right", size = 16.dp, tint = colors.textSecondary)
    }
}

@Composable
private fun WordlessCoverCell(
    item: BookshelfCoverItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onMoreClick: () -> Unit,
    onBounds: ((Rect) -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HardcoverBookCover(
            title = item.title,
            coverModel = item.coverModel,
            author = item.author,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ShufangCoverAspectRatio)
                .then(
                    onBounds?.let { callback ->
                        Modifier.onGloballyPositioned { coordinates -> callback(coordinates.boundsInRoot()) }
                    } ?: Modifier
                ),
            onClick = onClick,
            onLongClick = onLongClick,
            onClickLabel = stringResource(R.string.cover_open_action, item.title),
            contentDescription = stringResource(R.string.cover_content_description, item.title)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(start = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = bookshelfProgressLabel(item.progress, item.isFinished),
                style = remember {
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.1.sp
                    )
                },
                color = ShufangUiTokens.TextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            val moreLabel = stringResource(R.string.cover_more_actions, item.title)
            Box(
                modifier = Modifier
                    .requiredSize(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .lumiRowClickable(role = Role.Button, onClick = onMoreClick)
                    .semantics { contentDescription = moreLabel },
                contentAlignment = Alignment.Center
            ) {
                MochiLucideIcon(
                    name = "ellipsis",
                    size = 18.dp,
                    tint = ShufangUiTokens.TextTertiary
                )
            }
        }
    }
}

/** 进度微字：`未读` / `3%` / `已读完`。 */
@Composable
private fun bookshelfProgressLabel(progress: Float, isFinished: Boolean): String = when {
    isFinished -> stringResource(R.string.shelf_progress_finished)
    progress <= 0f -> stringResource(R.string.shelf_progress_unread)
    else -> "${(progress.coerceIn(0f, 1f) * 100f + 0.5f).toInt()}%"
}
