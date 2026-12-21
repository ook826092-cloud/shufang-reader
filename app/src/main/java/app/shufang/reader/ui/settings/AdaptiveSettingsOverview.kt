@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.shufang.reader.R

/** Use the available window, so split-screen windows return to the compact layout. */
@Composable
internal fun AdaptiveSettingsOverview(
    onBack: () -> Unit,
    overview: @Composable () -> Unit,
    preferences: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    searchEntries: List<SettingsSearchEntry>? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    if (searchEntries == null) {
        SettingsOverviewContent(onBack, overview, preferences, actions, modifier)
    } else {
        SettingsSearchLayout(searchEntries, modifier = modifier) { searchBar ->
            SettingsOverviewContent(onBack, overview, preferences, actions, searchBar = searchBar)
        }
    }
}

@Composable
private fun SettingsOverviewContent(
    onBack: () -> Unit,
    overview: @Composable () -> Unit,
    preferences: @Composable () -> Unit,
    actions: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier = Modifier,
    searchBar: (@Composable () -> Unit)? = null
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= 960.dp && maxHeight >= 480.dp && maxWidth > maxHeight
        CollapsingSettingsScaffold(
            title = stringResource(R.string.settings_title),
            onBack = onBack,
            actions = actions,
            alignToolbarToContent = twoColumns,
            contentMaxWidth = if (twoColumns) 1200.dp else 840.dp,
            searchBar = searchBar
        ) {
            if (twoColumns) {
                Row(Modifier.fillMaxWidth().testTag("settings-two-columns")) {
                    Column(Modifier.weight(0.9f).testTag("settings-overview")) { overview() }
                    Column(Modifier.weight(1.1f).testTag("settings-preferences")) { preferences() }
                }
            } else {
                Column(Modifier.fillMaxWidth().testTag("settings-single-column")) {
                    Column(Modifier.fillMaxWidth().testTag("settings-overview")) { overview() }
                    Column(Modifier.fillMaxWidth().testTag("settings-preferences")) { preferences() }
                }
            }
        }
    }
}
