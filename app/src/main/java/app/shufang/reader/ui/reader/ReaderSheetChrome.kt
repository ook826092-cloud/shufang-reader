@file:Suppress(
    "FunctionNaming",
    "MagicNumber",
    "LongMethod",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "UnusedParameter",
    "LongParameterList"
)

package app.shufang.reader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import app.shufang.reader.R
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

/** iOS 26 grabber shared by every reader sheet: 36×5dp capsule, top-centred. */
@Composable
internal fun AppleSheetGrabber(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 8.dp, bottom = 6.dp)
            .size(width = 36.dp, height = 5.dp)
            .background(AppColors.TextSecondary.copy(alpha = 0.32f), AppRoundedCornerShape(2.5.dp))
    )
}

/** Pure-white grouped-list separator: 0.5dp hairline, left-indented under the text column. */
@Composable
internal fun InsetHairline(
    modifier: Modifier = Modifier,
    startIndent: Dp = 16.dp
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(AppColors.Divider)
    )
}

/**
 * Ripple-free press feedback: the control dips to 0.97 scale on a damped spring.
 * Keeps the click semantics of [clickable] while staying quiet like iOS.
 */
@Composable
internal fun Modifier.pressClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 720f),
        label = "pressScale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            onClick = onClick
        )
}

/** 44dp circular icon button used in every sheet header and row action. */
@Composable
internal fun SheetCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    containerColor: Color = AppColors.BgGray,
    contentColor: Color = AppColors.TextPrimary,
    iconSize: Dp = 19.dp
) {
    val tint = if (enabled) contentColor else contentColor.copy(alpha = 0.32f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .semantics { this.contentDescription = contentDescription }
            .pressClickable(enabled = enabled, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Centred-title sheet header: 44dp circular leading button, optional trailing actions. */
@Composable
internal fun ReaderSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String = stringResource(R.string.back),
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val leadingAction = onBack ?: onClose
        val leadingDescription = if (onBack != null) backContentDescription else stringResource(R.string.close)
        SheetCircleButton(
            icon = if (onBack != null) AppIcons.ArrowLeft else AppIcons.X,
            contentDescription = leadingDescription,
            onClick = leadingAction
        )
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
        )
        actions()
    }
}

/**
 * Flat pure-white dialog card drawn inside the current window (no platform Dialog window),
 * for hosts that run under a single Compose test/preview surface.
 */
@Composable
internal fun SheetOverlayCard(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler { onDismissRequest() }
    Box(Modifier.fillMaxSize().zIndex(30f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.20f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onDismissRequest() }
        )
        Column(
            modifier
                .padding(24.dp)
                .fillMaxWidth()
                .widthIn(max = 340.dp)
                .clip(AppRoundedCornerShape(26.dp))
                .background(AppColors.CardBg)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            content = content
        )
    }
}

/** Flat pure-white dialog card rendered through a platform Dialog window. */
@Composable
internal fun SheetDialogCard(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            modifier
                .fillMaxWidth()
                .widthIn(max = 340.dp)
                .clip(AppRoundedCornerShape(26.dp))
                .background(AppColors.CardBg)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            content = content
        )
    }
}

/** Minimal iOS-style confirmation dialog on pure white. */
@Composable
internal fun SheetAlertDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    message: String? = null,
    destructive: Boolean = false,
    dismissLabel: String = stringResource(R.string.cancel),
    content: @Composable ColumnScope.() -> Unit = {}
) {
    SheetDialogCard(onDismissRequest = onDismiss) {
        Text(
            title,
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
            modifier = Modifier.fillMaxWidth()
        )
        if (message != null) {
            Spacer(Modifier.height(8.dp))
            Text(message, fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.height(12.dp))
        content()
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MochiButton(
                onClick = onDismiss,
                style = MochiButtonStyle.Tonal,
                modifier = Modifier.weight(1f),
                minHeight = 46.dp,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text(
                    dismissLabel,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary,
                    maxLines = 1
                )
            }
            val filledColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).let { base ->
                if (destructive) base.copy(container = AppColors.Destructive, content = Color.White) else base
            }
            MochiButton(
                onClick = onConfirm,
                style = MochiButtonStyle.Filled,
                colors = filledColors,
                modifier = Modifier.weight(1f),
                minHeight = 46.dp,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text(
                    confirmLabel,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

/** Filled/tonal capsule text button whose semantics merge into one clickable node. */
@Composable
internal fun SheetPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true
) {
    val container = if (filled) AppColors.Accent else AppColors.BgGray
    val contentColor = if (filled) AppColors.OnAccent else AppColors.TextPrimary
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .pressClickable(enabled = enabled, onClickLabel = text, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            maxLines = 1
        )
    }
}

/** A 44dp+ grouped list row that presses with the shared 0.97 spring. */
@Composable
internal fun SheetActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    titleColor: Color = AppColors.TextPrimary,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressClickable(enabled = enabled, onClickLabel = title, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = AppType.Body,
                color = if (enabled) titleColor else titleColor.copy(alpha = 0.4f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontSize = AppType.Caption,
                    color = AppColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}
