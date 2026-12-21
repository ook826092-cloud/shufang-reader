@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.components.lumiRowClickable
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import kotlin.math.roundToInt

internal val LocalSettingsTargetSection = compositionLocalOf<String?> { null }
internal val LocalSettingsSectionNavigator = compositionLocalOf<SettingsSectionNavigator?> { null }

/** Section positions are measured inside the scrolling content, independently of its offset. */
internal class SettingsSectionNavigator {
    private var contentCoordinates: LayoutCoordinates? = null
    private val sections = mutableMapOf<String, LayoutCoordinates>()
    val offsets = mutableStateMapOf<String, Int>()

    fun updateContent(coordinates: LayoutCoordinates) {
        contentCoordinates = coordinates
        sections.forEach { (key, section) -> updateSection(key, section) }
    }

    fun updateSection(key: String, coordinates: LayoutCoordinates) {
        sections[key] = coordinates
        val content = contentCoordinates ?: return
        if (content.isAttached && coordinates.isAttached) {
            offsets[key] = content.localPositionOf(coordinates, Offset.Zero).y.roundToInt()
        }
    }

    fun removeSection(key: String) {
        sections.remove(key)
        offsets.remove(key)
    }
}

@Composable
internal fun SettingsSectionTitle(text: String, sectionKey: String) {
    Text(
        text = text,
        modifier = Modifier
            .settingsTargetAnchor(sectionKey)
            .testTag("settings-section-$sectionKey")
            .fillMaxWidth()
            .padding(
                start = SettingsPageMargin + SettingsRowHorizontalPadding,
                end = SettingsPageMargin + SettingsRowHorizontalPadding,
                top = AppSpace.lg,
                bottom = AppSpace.sm
            ),
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        color = AppColors.TextSecondary
    )
}

@Composable
internal fun Modifier.settingsSearchAnchor(@StringRes title: Int?): Modifier {
    if (title == null || LocalSettingsTargetSection.current == null) return this
    val key = settingsSearchRowKey(LocalContext.current, title)
    return if (LocalSettingsTargetSection.current == key) settingsTargetAnchor(key).testTag("settings-$key") else this
}

@Composable
private fun Modifier.settingsTargetAnchor(key: String): Modifier {
    if (LocalSettingsTargetSection.current != key) return this
    val navigator = LocalSettingsSectionNavigator.current
    DisposableEffect(navigator, key) {
        onDispose { navigator?.removeSection(key) }
    }
    return onGloballyPositioned { navigator?.updateSection(key, it) }
}

@Composable
internal fun MovedSettingsLink(
    text: String,
    category: String,
    modifier: Modifier = Modifier,
    targetSection: String? = null
) {
    val context = LocalContext.current
    SettingsSearchHint(text, modifier) {
        context.startActivity(DetailActivity.createIntent(context, category, targetSection))
    }
}

/** Shared with Backup & Restore so relocated settings use the same quiet footer link. */
@Composable
internal fun SettingsSearchHint(
    linkText: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsPageMargin),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.backup_webdav_prompt),
            color = AppColors.TextSecondary,
            fontSize = AppType.Footnote,
            maxLines = 1
        )
        Spacer(Modifier.width(AppSpace.xs))
        val shape = AppRoundedCornerShape(6.dp)
        Text(
            text = linkText,
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.Accent,
            maxLines = 1,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(shape)
                .lumiRowClickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        )
    }
}
