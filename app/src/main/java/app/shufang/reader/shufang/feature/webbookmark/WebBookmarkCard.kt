@file:Suppress("FunctionNaming", "MagicNumber")
package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 收藏 Tab 对齐参考图 3：
// 2 列大封面卡片（16:10 顶图 + 白底文字区）、无边框无阴影、14dp 连续圆角、左下来源 favicon + 域名、右下心形喜欢。

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.components.shufangPress
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

private val GridCardCorner = 16.dp
private val GridCardShape: Shape = MochiRoundedRectangle(GridCardCorner)

/** 网页 OG 分享图的通用宽高比（1200×630 ≈ 1.91:1），避免横图被竖向裁切。 */
private const val WEB_BOOKMARK_COVER_ASPECT = 1.91f
private val FaviconShape: Shape = MochiRoundedRectangle(4.dp)
private val FavoriteRed = Color(0xFFFF3B30)

/**
 * 2 列卡片墙里的单张网页收藏卡：顶图 16:10、标题两行、左下 favicon + 域名、右下心形。
 */
@Composable
fun WebBookmarkCard(
    bookmark: WebBookmarkEntity,
    favorite: Boolean,
    onFavoriteToggle: () -> Unit,
    onClick: (WebBookmarkEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val openLabel = stringResource(R.string.wb_open_webpage_action)
    val title = remember(bookmark.title, bookmark.domain) { bookmark.title.ifBlank { bookmark.domain } }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shufangPress(interaction)
            .clip(GridCardShape)
            .background(colors.card, GridCardShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = openLabel
            ) { onClick(bookmark) }
    ) {
        WebBookmarkCover(imageUrl = bookmark.imageUrl.orEmpty(), domain = bookmark.domain)
        Column(Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)) {
            Text(
                text = title,
                style = textStyles.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WebBookmarkFavicon(faviconUrl = bookmark.faviconUrl)
                Spacer(Modifier.width(5.dp))
                Text(
                    text = bookmark.domain,
                    style = textStyles.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                FavoriteHeart(favorite = favorite, onToggle = onFavoriteToggle)
            }
        }
    }
}

@Composable
private fun WebBookmarkCover(imageUrl: String, domain: String) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val context = LocalContext.current
    val loader = remember(context) { WebBookmarkImageLoader.get(context) }
    val initial = remember(domain) {
        domain.trim().removePrefix("www.").firstOrNull()?.uppercaseChar()?.toString() ?: "·"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(WEB_BOOKMARK_COVER_ASPECT)
            .background(colors.groupedBackground),
        contentAlignment = Alignment.Center
    ) {
        if (imageUrl.isBlank()) {
            Text(text = initial, style = textStyles.titleLarge, color = colors.textSecondary)
            return@Box
        }
        val request = remember(imageUrl) {
            ImageRequest.Builder(context).data(imageUrl).crossfade(180).build()
        }
        val painter = rememberAsyncImagePainter(model = request, imageLoader = loader)
        val state by painter.state.collectAsState()
        if (state is AsyncImagePainter.State.Error) {
            Text(text = initial, style = textStyles.titleLarge, color = colors.textSecondary)
        } else {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun FavoriteHeart(favorite: Boolean, onToggle: () -> Unit) {
    val colors = ShufangTheme.colors
    val haptics = LocalHapticFeedback.current
    val desc = stringResource(if (favorite) R.string.wb_unfavorite_desc else R.string.wb_favorite_desc)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = ui.feice.mochi.effect.glow.mochiPressIndication(),
                role = Role.Button
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.Heart.resolve(favorite),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (favorite) FavoriteRed else colors.textSecondary
        )
    }
}

@Composable
private fun WebBookmarkFavicon(faviconUrl: String?) {
    val context = LocalContext.current
    val colors = ShufangTheme.colors
    val url = faviconUrl?.trim().orEmpty()
    val loader = remember(context) { WebBookmarkImageLoader.get(context) }
    val request = remember(url) {
        if (url.isEmpty()) null else ImageRequest.Builder(context).data(url).crossfade(120).build()
    }
    val painter = if (request != null) rememberAsyncImagePainter(model = request, imageLoader = loader) else null
    val state = painter?.state?.collectAsState()?.value
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(FaviconShape)
            .background(colors.groupedBackground, FaviconShape),
        contentAlignment = Alignment.Center
    ) {
        if (painter != null && state !is AsyncImagePainter.State.Error) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(colors.textSecondary.copy(alpha = 0.45f), CircleShape)
            )
        }
    }
}
