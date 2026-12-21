package app.shufang.reader.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.components.LiquidGlassButton
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType

/** The selected count belongs to the primary action; select-all sits beside it. */
@Composable
internal fun BookPickerSelectionBar(
    confirmText: String,
    confirmEnabled: Boolean,
    selectAllEnabled: Boolean,
    onConfirm: () -> Unit,
    onSelectAll: () -> Unit
) {
    val shape = AppRoundedCornerShape(AppRadius.lg)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassButton(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f).heightIn(min = 58.dp),
            shape = shape,
            tintedColor = if (confirmEnabled) AppColors.Accent else AppColors.BgGray,
            contentColor = if (confirmEnabled) AppColors.OnAccent else AppColors.TextSecondary
        ) {
            Text(confirmText, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LiquidGlassButton(
            onClick = onSelectAll,
            enabled = selectAllEnabled,
            modifier = Modifier.heightIn(min = 58.dp).widthIn(min = 80.dp),
            shape = AppRoundedCornerShape(AppRadius.full),
            tintedColor = AppColors.BgGray,
            contentColor = AppColors.TextPrimary
        ) {
            Text(stringResource(R.string.import_select_all), fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}
