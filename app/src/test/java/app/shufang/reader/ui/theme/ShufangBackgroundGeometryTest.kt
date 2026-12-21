package app.shufang.reader.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ShufangBackgroundGeometryTest {
    @Test fun unsupportedGlassFallsBackWithoutChangingStoredTheme() {
        assertEquals("liquid_glass", effectiveAppTheme("lumi_chan", LiquidGlassCapability(true, false)))
        assertEquals("lumi", effectiveAppTheme("lumi_chan", LiquidGlassCapability(false, false)))
        assertEquals("material3", effectiveAppTheme("material3", LiquidGlassCapability(false, false)))
    }
}
