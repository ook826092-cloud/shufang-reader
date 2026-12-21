package app.shufang.reader.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.shufang.reader.R
import app.shufang.reader.domain.model.AppIconStyle
import app.shufang.reader.ui.theme.EBookReaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppIconStyleScreenInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun optionsExposeSelectionAndUpdateImmediately() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val shufang2Label = context.getString(R.string.icon_style_shufang2)
        val classicLabel = context.getString(R.string.icon_style_classic)
        var selectedStyle by mutableStateOf(AppIconStyle.SHUFANG_2.storedValue)

        composeRule.setContent {
            EBookReaderTheme(darkTheme = false) {
                AppIconStyleOptions(
                    selectedStyle = selectedStyle,
                    onSelect = { selectedStyle = it }
                )
            }
        }

        composeRule.onNodeWithText(shufang2Label).assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText(classicLabel).assertIsDisplayed().assertIsNotSelected()

        composeRule.onNodeWithText(classicLabel).performClick()

        composeRule.onNodeWithText(shufang2Label).assertIsNotSelected()
        composeRule.onNodeWithText(classicLabel).assertIsSelected()
    }

    @Test
    fun shufang2AppearanceSegmentsSwitchVariant() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val darkLabel = context.getString(R.string.dark_mode_dark)
        val autoLabel = context.getString(R.string.icon_style_appearance_auto)
        var selectedStyle by mutableStateOf(AppIconStyle.SHUFANG_2.storedValue)

        composeRule.setContent {
            EBookReaderTheme(darkTheme = false) {
                AppIconStyleOptions(
                    selectedStyle = selectedStyle,
                    onSelect = { selectedStyle = it }
                )
            }
        }

        composeRule.onNodeWithText(darkLabel).performClick()
        composeRule.runOnIdle { assert(selectedStyle == AppIconStyle.SHUFANG_2_DARK.storedValue) }
        composeRule.onNodeWithText(autoLabel).performClick()
        composeRule.runOnIdle { assert(selectedStyle == AppIconStyle.SHUFANG_2_AUTO.storedValue) }
    }
}
