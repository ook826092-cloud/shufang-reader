@file:Suppress("MagicNumber", "FunctionNaming", "MaxLineLength", "NestedBlockDepth")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— 网页迷你应用 / 图文包共用克制组件。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.R
import app.shufang.reader.shufang.design.ShufangTheme
import app.shufang.reader.ui.bookshelf.shelfPress
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import ui.feice.mochi.shape.MochiRoundedRectangle

internal val PwaPageMargin: Dp = 16.dp
internal val PwaCardShape = MochiRoundedRectangle(14.dp)
internal val PwaTileShape = MochiRoundedRectangle(11.dp)

@Composable
internal fun PwaTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    action: @Composable RowScope.() -> Unit = {}
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val backDescription = stringResource(R.string.back)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .shelfPress(interactionSource = interactionSource, pressedScale = 0.97f, label = "pwaBack")
                .clip(CircleShape)
                .background(colors.card)
                .border(0.5.dp, colors.separator, CircleShape)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onBack)
                .semantics { this.contentDescription = backDescription },
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(
                imageVector = AppIcons.CaretLeft,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = colors.textPrimary
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        action()
    }
}

@Composable
internal fun PwaRoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
    pressLabel: String = "pwaRound"
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(44.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.94f, label = pressLabel)
            .clip(CircleShape)
            .background(if (glass) colors.glassSurface else colors.card)
            .border(0.5.dp, if (glass) colors.glassBorder else colors.separator, CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.textPrimary
        )
    }
}

@Composable
internal fun PwaGhostIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pressLabel: String = "pwaGhost"
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(44.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.94f, label = pressLabel)
            .clip(CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.textSecondary
        )
    }
}

@Composable
internal fun PwaPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    pressLabel: String = "pwaPill"
) {
    val colors = ShufangTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val background = if (enabled) colors.pillButton else colors.separator
    val contentColor = if (enabled) colors.onPillButton else colors.textSecondary
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .shelfPress(interactionSource = interactionSource, pressedScale = 0.96f, label = pressLabel)
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                ControlIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = contentColor
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                color = contentColor,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun PwaSectionTitle(text: String, modifier: Modifier = Modifier) {
    val colors = ShufangTheme.colors
    Text(
        text = text,
        color = colors.textSecondary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
internal fun PwaHairline(modifier: Modifier = Modifier, startIndent: Dp = 68.dp) {
    val colors = ShufangTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(colors.separator)
    )
}
