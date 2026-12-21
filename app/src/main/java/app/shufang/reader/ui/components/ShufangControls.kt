package app.shufang.reader.ui.components

// Modified by 随身书房 (2026-12-21): M2-A —— 苹果风圆形顶栏返回钮（冷白卡片底 + 0.5dp 细线，无玻璃折射）。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.AppColors

@Composable
internal fun ShufangCircleBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ShufangCircleIconButton(
        imageVector = directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight),
        contentDescription = stringResource(R.string.back),
        onClick = onClick,
        modifier = modifier,
        size = 48.dp
    )
}

/** 冷灰白页面上统一的圆形顶栏图标按钮（白底 + 0.5dp 细线 + 纯黑图标，无玻璃）。 */
@Composable
internal fun ShufangCircleIconButton(
    imageVector: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    background: Color = AppColors.CardBg,
    tint: Color = AppColors.TextPrimary
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .border(0.5.dp, AppColors.Divider, CircleShape)
            .lumiRowClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = Modifier.size(size * 0.5f),
            tint = tint
        )
    }
}
