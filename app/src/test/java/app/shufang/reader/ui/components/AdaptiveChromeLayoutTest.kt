package app.shufang.reader.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.shufang.reader.ui.theme.EBookReaderTheme
import app.shufang.reader.ui.theme.LiquidGlassCapability
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.LocalLiquidGlassCapability
import app.shufang.reader.ui.theme.LocalShufangBackgroundBackdrop
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tablet presentation of sheets and the vertical tab rail; mdpi keeps 1dp == 1px. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class AdaptiveChromeLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun Themed(appTheme: String, content: @Composable () -> Unit) {
        EBookReaderTheme(appTheme = appTheme, darkTheme = false) {
            CompositionLocalProvider(
                LocalAppTheme provides appTheme,
                LocalLiquidGlassCapability provides LiquidGlassCapability(true, false),
                LocalShufangBackgroundBackdrop provides null,
                content = content
            )
        }
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun tabletBottomDialogIsPresentedAsACenteredCard() {
        compose.setContent {
            Themed("liquid_glass") {
                LiquidGlassDialogHost(Modifier.fillMaxSize().testTag("root")) {
                    LiquidGlassDialog(onDismissRequest = {}, alignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height(300.dp).testTag("sheet"))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = bounds("root")
        val sheet = bounds("sheet")
        assertEquals(480f, sheet.width, 1f)
        assertEquals(root.center.x, sheet.center.x, 1f)
        // 纵向居中由平台 Dialog 窗口负责；这里只校验卡片宽度与水平居中。
    }
}
