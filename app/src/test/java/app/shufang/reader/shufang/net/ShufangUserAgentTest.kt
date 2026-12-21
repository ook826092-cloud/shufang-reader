package app.shufang.reader.shufang.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 纯 JVM 单测：网页抓取 User-Agent 按 Android / App 版本动态拼装，不再写死旧值。 */
class ShufangUserAgentTest {

    @Test
    fun build_usesDynamicAndroidAndAppVersion() {
        val ua = ShufangUserAgent.build(
            component = "WebClipper",
            androidVersion = "17",
            appVersion = "0.5.0-m3"
        )
        assertEquals(
            "Mozilla/5.0 (Linux; Android 17) ShufangReader/0.5.0-m3 WebClipper",
            ua
        )
        assertEquals(
            "Mozilla/5.0 (Linux; Android 17) ShufangReader/0.5.0-m3 WebBookmarkFetcher",
            ShufangUserAgent.build("WebBookmarkFetcher", "17", "0.5.0-m3")
        )
        assertFalse(ua.contains("Android 15"))
        assertFalse(ua.contains("ShufangReader/0.1"))
    }

    @Test
    fun build_trimsAndFallsBackForBlankValues() {
        assertEquals(
            "Mozilla/5.0 (Linux; Android unknown) ShufangReader/unknown",
            ShufangUserAgent.build(" ", " ", " ")
        )
        assertEquals(
            "Mozilla/5.0 (Linux; Android unknown) ShufangReader/unknown WebClipper",
            ShufangUserAgent.build("WebClipper", null, null)
        )
        assertEquals(
            "Mozilla/5.0 (Linux; Android 17) ShufangReader/0.5.0-m3",
            ShufangUserAgent.build("", " 17 ", " 0.5.0-m3 ")
        )
    }
}
