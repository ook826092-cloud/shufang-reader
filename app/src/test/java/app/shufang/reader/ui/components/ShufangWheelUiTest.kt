@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.components

import android.app.Application
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.shufang.reader.R
import app.shufang.reader.ui.reader.HighlightSwatches
import app.shufang.reader.ui.theme.EBookReaderTheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShufangWheelUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun minuteWrapIsPreviewOnlyUntilConfirmation() {
        var saved = -1
        var confirm = ""
        compose.setContent {
            EBookReaderTheme {
                confirm = stringResource(R.string.confirm)
                ShufangTimePicker("Time", 3 * 60 + 59, {}, { saved = it })
            }
        }
        compose.onNodeWithText("00").performClick()
        compose.waitForIdle()
        assertEquals(-1, saved)
        compose.onNodeWithText(confirm).performClick()
        compose.runOnIdle { assertEquals(180, saved) }
    }

    @Test fun slideAcrossPaletteCommitsOnlyLastColor() {
        val picks = mutableListOf<Int>()
        compose.setContent { HighlightSwatches(null, Color.Black, { picks.add(it) }) }
        compose.onNodeWithTag("highlightSwatches").performTouchInput {
            swipe(centerLeft + androidx.compose.ui.geometry.Offset(3f, 0f),
                centerRight - androidx.compose.ui.geometry.Offset(3f, 0f), 300)
        }
        compose.runOnIdle { assertEquals(listOf(5), picks) }
    }
}
