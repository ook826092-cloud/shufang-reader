@file:Suppress("FunctionNaming")

package app.shufang.reader.shufang.feature.foliate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.shufang.reader.R
import app.shufang.reader.ui.components.AppToastBus
import app.shufang.reader.ui.settings.SettingsSwitchRow

/**
 * 设置 → 阅读内核实验室里的真实开关（替换原先禁用的占位行）。
 *
 * - 资源包未内置时禁用并如实说明；
 * - 内置后可直接开启 / 关闭，立即写入 [FoliateReaderLabPrefs]，
 *   下次打开支持的书籍即切换内核，关闭即刻回退。
 */
@Composable
fun ReaderLabFoliateSwitch(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bundled = remember(context) { FoliateReaderLabPrefs.isBundled(context) }
    var enabled by remember(context) {
        mutableStateOf(bundled && FoliateReaderLabPrefs.isEnabled(context))
    }
    val onSummary = stringResource(R.string.reader_engine_foliate_on_summary)
    val offSummary = stringResource(R.string.reader_engine_foliate_not_wired)
    val unavailableSummary = stringResource(R.string.reader_engine_foliate_unavailable)
    val enabledToast = stringResource(R.string.reader_engine_foliate_enabled_toast)
    val disabledToast = stringResource(R.string.reader_engine_foliate_disabled_toast)
    SettingsSwitchRow(
        label = stringResource(R.string.reader_engine_foliate_title),
        checked = enabled,
        onCheckedChange = if (bundled) {
            { value: Boolean ->
                enabled = value
                FoliateReaderLabPrefs.setEnabled(context, value)
                AppToastBus.show(if (value) enabledToast else disabledToast)
            }
        } else null,
        modifier = modifier,
        supportingText = when {
            !bundled -> unavailableSummary
            enabled -> onSummary
            else -> offSummary
        },
        searchLabel = R.string.reader_engine_foliate_title,
        enabled = bundled
    )
}
