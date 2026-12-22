@file:Suppress("MagicNumber", "MaxLineLength", "FunctionNaming")

package app.shufang.reader.ui.components

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.shufang.reader.ui.theme.AppColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop

/**
 * 锁定 MochiMenuBackdrop 的「无 RenderNode 自引用环」不变量：
 * 1) 菜单浮层入口（MochiPopoverBox / MochiDropdown 调用点）能拿到页面背景源 → 浮层真折射；
 * 2) 页面录制层内的触发锚点（MochiMenuAnchorContent）恒为 null → 锚点玻璃控件不可能自采样录制层。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MochiMenuBackdropTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun popupEntryKeepsPageBackdropWhileAnchorIsForcedNull() {
        var pageBackdrop: MochiBackdrop? = null
        var popupEntrySource: MochiBackdrop? = null
        var anchorSource: MochiBackdrop? = null
        compose.setContent {
            val backdrop = rememberMochiBackdrop(background = AppColors.WindowBg)
            pageBackdrop = backdrop
            CompositionLocalProvider(LocalShufangMochiBackdrop provides backdrop) {
                ProvideMochiMenuBackdrop(expanded = true) {
                    popupEntrySource = LocalMochiBackdrop.current
                    MochiMenuAnchorContent {
                        anchorSource = LocalMochiBackdrop.current
                    }
                }
            }
        }
        compose.waitForIdle()
        assertNotNull(pageBackdrop)
        assertSame(pageBackdrop, popupEntrySource)
        assertNull(anchorSource)
    }

    @Test
    fun anchorStaysNullEvenWhenPageBackdropComesFromThemeHost() {
        var popupEntrySource: MochiBackdrop? = null
        var anchorSource: MochiBackdrop? = null
        compose.setContent {
            ShufangMochiBackdropHost {
                ProvideMochiMenuBackdrop(expanded = true) {
                    popupEntrySource = LocalMochiBackdrop.current
                    MochiMenuAnchorContent {
                        anchorSource = LocalMochiBackdrop.current
                    }
                }
            }
        }
        compose.waitForIdle()
        assertNotNull(popupEntrySource)
        assertNull(anchorSource)
    }

    @Test
    fun hostRecordingActivatesOnlyWhileAMenuIsExpanded() {
        var expanded by mutableStateOf(false)
        var hostState: MochiMenuBackdropState? = null
        var hostBackdrop: MochiBackdrop? = null
        compose.setContent {
            ShufangMochiBackdropHost {
                hostState = LocalShufangMenuBackdropState.current
                hostBackdrop = LocalShufangMochiBackdrop.current
                ProvideMochiMenuBackdrop(expanded = expanded) {
                    LocalMochiBackdrop.current
                }
            }
        }
        compose.waitForIdle()
        assertNotNull(hostBackdrop)
        assertFalse(hostState!!.active)
        assertEquals(0, hostState!!.activeCount)

        expanded = true
        compose.waitForIdle()
        assertTrue(hostState!!.active)
        assertEquals(1, hostState!!.activeCount)

        expanded = false
        compose.waitForIdle()
        assertFalse(hostState!!.active)
        assertEquals(0, hostState!!.activeCount)
    }

    @Test
    fun navHostOverrideDisablesThemeHostDemandCounting() {
        var hostState: MochiMenuBackdropState? = null
        var popupEntrySource: MochiBackdrop? = null
        compose.setContent {
            ShufangMochiBackdropHost {
                hostState = LocalShufangMenuBackdropState.current
                CompositionLocalProvider(LocalShufangMenuBackdropState provides null) {
                    ProvideMochiMenuBackdrop(expanded = true) {
                        popupEntrySource = LocalMochiBackdrop.current
                    }
                }
            }
        }
        compose.waitForIdle()
        assertNotNull(popupEntrySource)
        assertFalse(hostState!!.active)
        assertEquals(0, hostState!!.activeCount)
    }
}
