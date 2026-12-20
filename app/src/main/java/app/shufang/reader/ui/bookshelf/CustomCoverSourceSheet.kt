package app.shufang.reader.ui.bookshelf
import app.shufang.reader.ui.icons.AppIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.LocalAppTheme
import androidx.compose.ui.res.stringResource
import app.shufang.reader.ui.components.AppBottomSheet

/**
 * 「自定义封面」来源选择容器：选择图片 / 网络搜索
 * 液态玻璃主题下为悬浮玻璃面板，普通主题下为 ModalBottomSheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomCoverSourceSheet(
    book: Book,
    onDismiss: () -> Unit,
    onPickImage: () -> Unit,
    onWebSearch: () -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"

    val sheetContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(app.shufang.reader.ui.components.appSheetPadding())
        ) {
            app.shufang.reader.ui.components.AppSheetHeader(
                title = stringResource(R.string.cover_source_title), onClose = onDismiss)
            Text(
                text = book.title,
                fontSize = AppType.Caption,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = AppSpace.xs)
            )
            Spacer(Modifier.height(AppSpace.lg))
            CoverSourceOptionRow(
                icon = AppIcons.Image,
                title = stringResource(R.string.cover_source_pick_image),
                description = stringResource(R.string.cover_source_pick_image_desc),
                onClick = onPickImage
            )
            Spacer(Modifier.height(AppSpace.sm + AppSpace.xs))
            CoverSourceOptionRow(
                icon = AppIcons.Globe,
                title = stringResource(R.string.cover_source_web_search),
                description = stringResource(R.string.cover_source_web_search_desc),
                onClick = onWebSearch
            )
        }
    }

    AppBottomSheet(onDismissRequest = onDismiss) { sheetContent() }
}

@Composable
private fun CoverSourceOptionRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppRoundedCornerShape(AppRadius.md))
            .background(AppColors.BgGray.copy(alpha = 0.42f))
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpace.md, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(AppColors.Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = AppColors.Accent,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = AppSpace.md)
        ) {
            Text(
                text = title,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            Text(
                text = description,
                fontSize = AppType.Caption,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
