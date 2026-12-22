@file:Suppress("FunctionNaming", "MagicNumber")

package app.shufang.reader.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.theme.*
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonDefaults

/** Close ends a task; Back is reserved for a previous step within that task. */
@Composable
fun AppSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    backContentDescription: String = stringResource(R.string.back),
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        val leadingIcon = if (onBack != null) directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight) else AppIcons.X
        val leadingDescription = if (onBack != null) backContentDescription else stringResource(R.string.close)
        MochiBarIconButton(
            onClick = onBack ?: onClose,
            modifier = Modifier.size(44.dp).semantics(mergeDescendants = true) {}
        ) {
            ControlIcon(
                imageVector = leadingIcon,
                contentDescription = leadingDescription,
                modifier = Modifier.size(20.dp),
                tint = AppColors.TextPrimary
            )
        }
        Text(
            title,
            color = AppColors.TextPrimary,
            fontSize = AppType.Section,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = AppSpace.sm)
        )
        actions()
        if (onConfirm != null) {
            val barColors = MochiButtonDefaults.barColors()
            MochiBarIconButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.size(44.dp).semantics(mergeDescendants = true) {},
                colors = barColors.copy(
                    container = AppColors.Accent,
                    content = AppColors.OnAccent,
                    disabledContainer = AppColors.BgGray,
                    disabledContent = AppColors.TextSecondary
                )
            ) {
                ControlIcon(
                    imageVector = AppIcons.Check,
                    contentDescription = stringResource(R.string.confirm),
                    modifier = Modifier.size(20.dp),
                    tint = if (confirmEnabled) AppColors.OnAccent else AppColors.TextSecondary
                )
            }
        }
    }
}
