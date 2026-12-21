@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod", "UnusedImports")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.domain.model.SelectionMenuSettings
import app.shufang.reader.ui.components.SelectionMenuSettingsEditor
import app.shufang.reader.ui.components.ShufangCircleBackButton
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppType
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle

/** Settings page for the text selection menu. Changes are saved as they happen. */
@Composable
fun SelectionMenuSettingsScreen(
    settings: SelectionMenuSettings,
    onChange: (SelectionMenuSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val toolbarHeight = 56.dp
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val title = stringResource(R.string.selection_menu_settings)
    val resetLabel = stringResource(R.string.highlight_reset_default)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.PageBg)
    ) {
        SelectionMenuSettingsEditor(
            settings = settings,
            onChange = onChange,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            listState = listState,
            contentPadding = PaddingValues(
                start = SettingsPageMargin,
                top = statusBarHeight + toolbarHeight + 8.dp,
                end = SettingsPageMargin,
                bottom = 112.dp
            )
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(AppColors.PageBg)
                .statusBarsPadding()
                .height(toolbarHeight)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShufangCircleBackButton(onClick = onBack)
            Text(
                text = title,
                fontSize = AppType.Section,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Spacer(Modifier.size(48.dp))
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = SettingsPageMargin, vertical = 10.dp)
        ) {
            MochiButton(
                onClick = { onChange(SelectionMenuSettings()) },
                style = MochiButtonStyle.Tonal,
                minHeight = 44.dp
            ) {
                ControlIcon(
                    AppIcons.ArrowCounterClockwise,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = AppColors.TextPrimary
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = resetLabel,
                    fontSize = AppType.Subhead,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary
                )
            }
        }
    }
}
