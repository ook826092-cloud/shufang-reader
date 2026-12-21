package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-20): 轨道 B —— OG 网页收藏极简卡片。
//
// 视觉规范（docs/DEVELOPMENT_PLAN.md §2.1 / §2.6）：
// - 纯白 / 冷灰白 / OLED 纯黑三态，取自 ShufangTheme.colors（Mochi 主题桥接），不写散落色值；
// - 卡片 G2 连续曲率 26dp（MochiRoundedRectangle），缩略图 12dp，favicon 4dp；无阴影、无徽章；
// - 左侧标题 + 摘要 + 底部小域名（带 favicon），右侧 84dp 缩略图；无图时文字占满整行（不占位空框）；
// - 图片加载失败时回落为冷灰圆角块 + 域名首字母，不出现裂图 / 转圈；
// - 圆角一律走 MochiRoundedRectangle，绝不使用 RoundedCornerShape。

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.shufang.reader.shufang.design.ShufangTheme
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

private object WebBookmarkCardTokens {
    val CornerRadius = 26.dp
    val ThumbCornerRadius = 12.dp
    val FaviconCornerRadius = 4.dp
    val ThumbnailSize = 84.dp
    val FaviconSize = 14.dp
    val FaviconDotSize = 5.dp
    val ContentPadding = 16.dp
    val ThumbnailGap = 14.dp
    val TitleDescriptionGap = 4.dp
    val FooterGap = 10.dp
    val FaviconTextGap = 6.dp
    val HairlineWidth = 0.5.dp
}

private val WebBookmarkCardShape: Shape = MochiRoundedRectangle(WebBookmarkCardTokens.CornerRadius)
private val WebBookmarkThumbnailShape: Shape = MochiRoundedRectangle(WebBookmarkCardTokens.ThumbCornerRadius)
private val WebBookmarkFaviconShape: Shape = MochiRoundedRectangle(WebBookmarkCardTokens.FaviconCornerRadius)

/**
 * 极简图文预览卡片（UI 模型版）。
 *
 * @param bookmark 已入库或刚抓取完成的网页元数据。
 * @param onClick 点按回调：主仓在此调用 `MochiBrowserState.open(bookmark.url)` 走内置 MochiBrowserSheet。
 * @param showDescription 是否展示摘要（紧凑列表可关掉）。
 */
@Composable
fun WebBookmarkCard(
    bookmark: WebBookmarkCardUiModel,
    onClick: (WebBookmarkCardUiModel) -> Unit,
    modifier: Modifier = Modifier,
    showDescription: Boolean = true
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val title = remember(bookmark.title, bookmark.domain) {
        bookmark.title.ifBlank { bookmark.domain }
    }
    val description = remember(bookmark.description) {
        WebBookmarkText.normalizeAndTruncate(bookmark.description, WebBookmarkLimits.MAX_DESCRIPTION_CODE_POINTS)
    }
    val hasImage = !bookmark.imageUrl.isNullOrBlank()
    val showDesc = showDescription && !description.isNullOrBlank()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(WebBookmarkCardShape)
            .background(colors.card, WebBookmarkCardShape)
            .border(WebBookmarkCardTokens.HairlineWidth, colors.separator, WebBookmarkCardShape)
            .clickable(
                role = Role.Button,
                onClickLabel = "在随身书房中打开网页"
            ) { onClick(bookmark) }
            .padding(WebBookmarkCardTokens.ContentPadding),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = textStyles.titleMedium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (showDesc) {
                Spacer(modifier = Modifier.height(WebBookmarkCardTokens.TitleDescriptionGap))
                Text(
                    text = description.orEmpty(),
                    style = textStyles.bodySmall,
                    color = colors.textSecondary,
                    maxLines = if (hasImage) 2 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            WebBookmarkFooter(
                domain = bookmark.domain,
                faviconUrl = bookmark.faviconUrl,
                modifier = Modifier.padding(top = WebBookmarkCardTokens.FooterGap)
            )
        }
        if (hasImage) {
            Spacer(modifier = Modifier.width(WebBookmarkCardTokens.ThumbnailGap))
            WebBookmarkThumbnail(
                imageUrl = bookmark.imageUrl.orEmpty(),
                domain = bookmark.domain
            )
        }
    }
}

/** 极简图文预览卡片（Room 实体版重载），直接消费卡片墙 Flow。 */
@Composable
fun WebBookmarkCard(
    bookmark: WebBookmarkEntity,
    onClick: (WebBookmarkEntity) -> Unit,
    modifier: Modifier = Modifier,
    showDescription: Boolean = true
) {
    val uiModel = remember(bookmark) { bookmark.toUiModel() }
    WebBookmarkCard(
        bookmark = uiModel,
        onClick = { onClick(bookmark) },
        modifier = modifier,
        showDescription = showDescription
    )
}

@Composable
private fun WebBookmarkThumbnail(
    imageUrl: String,
    domain: String
) {
    val context = LocalContext.current
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    val request = remember(imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(180)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = request)
    val painterState by painter.state.collectAsState()
    val failed = painterState is AsyncImagePainter.State.Error

    Box(
        modifier = Modifier
            .size(WebBookmarkCardTokens.ThumbnailSize)
            .clip(WebBookmarkThumbnailShape)
            .background(colors.groupedBackground, WebBookmarkThumbnailShape),
        contentAlignment = Alignment.Center
    ) {
        if (failed) {
            // 离线或图片 404：显示域名首字母的冷灰占位，不出现裂图。
            val initial = domain.trim().removePrefix("www.").firstOrNull()?.uppercaseChar()?.toString() ?: "·"
            Text(
                text = initial,
                style = textStyles.titleLarge,
                color = colors.textSecondary
            )
        } else {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun WebBookmarkFooter(
    domain: String,
    faviconUrl: String?,
    modifier: Modifier = Modifier
) {
    val colors = ShufangTheme.colors
    val textStyles = MochiTheme.textStyles
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WebBookmarkFavicon(
            faviconUrl = faviconUrl
        )
        Spacer(modifier = Modifier.width(WebBookmarkCardTokens.FaviconTextGap))
        Text(
            text = domain,
            style = textStyles.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WebBookmarkFavicon(faviconUrl: String?) {
    val context = LocalContext.current
    val colors = ShufangTheme.colors
    val url = faviconUrl?.trim().orEmpty()
    if (url.isEmpty()) {
        WebBookmarkFaviconFallback()
        return
    }
    val request = remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .crossfade(120)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = request)
    val painterState by painter.state.collectAsState()
    if (painterState is AsyncImagePainter.State.Error) {
        WebBookmarkFaviconFallback()
        return
    }
    Box(
        modifier = Modifier
            .size(WebBookmarkCardTokens.FaviconSize)
            .clip(WebBookmarkFaviconShape)
            .background(colors.groupedBackground, WebBookmarkFaviconShape)
    ) {
        Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun WebBookmarkFaviconFallback() {
    val colors = ShufangTheme.colors
    Box(
        modifier = Modifier
            .size(WebBookmarkCardTokens.FaviconSize)
            .clip(WebBookmarkFaviconShape)
            .background(colors.groupedBackground, WebBookmarkFaviconShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(WebBookmarkCardTokens.FaviconDotSize)
                .clip(CircleShape)
                .background(colors.textSecondary.copy(alpha = 0.45f), CircleShape)
        )
    }
}
