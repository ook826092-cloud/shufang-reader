@file:Suppress("FunctionNaming", "MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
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
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle

/** The selected count belongs to the primary action; select-all sits beside it. */
@Composable
internal fun BookPickerSelectionBar(
    confirmText: String,
    confirmEnabled: Boolean,
    selectAllEnabled: Boolean,
    onConfirm: () -> Unit,
    onSelectAll: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val filled = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
        MochiButton(
            onClick = onConfirm,
            enabled = confirmEnabled,
            style = MochiButtonStyle.Filled,
            colors = filled.copy(
                container = AppColors.Accent,
                content = AppColors.OnAccent,
                disabledContainer = AppColors.CardBg,
                disabledContent = AppColors.TextSecondary
            ),
            cornerRadius = AppRadius.lg,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 58.dp)
                .semantics(mergeDescendants = true) {},
            minHeight = 58.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
        ) {
            Text(
                text = confirmText,
                color = if (confirmEnabled) AppColors.OnAccent else AppColors.TextSecondary,
                fontSize = AppType.Body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val tonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
        MochiButton(
            onClick = onSelectAll,
            enabled = selectAllEnabled,
            style = MochiButtonStyle.Tonal,
            colors = tonal.copy(
                container = AppColors.CardBg,
                content = AppColors.TextPrimary,
                disabledContainer = AppColors.CardBg,
                disabledContent = AppColors.TextSecondary
            ),
            cornerRadius = null,
            modifier = Modifier
                .heightIn(min = 58.dp)
                .widthIn(min = 80.dp)
                .semantics(mergeDescendants = true) {},
            minHeight = 58.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
        ) {
            Text(
                text = stringResource(R.string.import_select_all),
                color = if (selectAllEnabled) AppColors.TextPrimary else AppColors.TextSecondary,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
