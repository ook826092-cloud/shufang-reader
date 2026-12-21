package app.shufang.reader.shufang.feature.webbookmark

import app.shufang.reader.ui.bookshelf.CoverSearchEngine
import app.shufang.reader.util.AppBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M2-A 路由与搜索统一单测：分享文本提取 / 必应轻搜 / 外链 http(s) 判定。 */
class WebBookmarkRoutingTest {

    @Test
    fun extractsFirstHttpUrlFromSharedChineseText() {
        val text = "好文推荐：https://example.com/posts/1?ref=share。 快看"
        assertEquals("https://example.com/posts/1?ref=share", SharedTextUrlExtractor.extractFirst(text))
    }

    @Test
    fun ignoresNonWebSchemesInSharedText() {
        assertEquals(null, SharedTextUrlExtractor.extractFirst("javascript:alert(1)"))
        assertEquals(null, SharedTextUrlExtractor.extractFirst("file:///etc/hosts"))
    }

    @Test
    fun bingSearchUrlIsNormalizedForChineseAndSpaces() {
        assertEquals(
            "https://cn.bing.com/search?q=%E9%9A%8F%E8%BA%AB%E4%B9%A6%E6%88%BF%20%E9%98%85%E8%AF%BB",
            BingSearchHelper.buildSearchUrl("随身书房 阅读")
        )
        assertEquals(null, BingSearchHelper.buildSearchUrl("   "))
    }

    @Test
    fun coverSearchEngineBingDelegatesToUnifiedBingHelper() {
        val query = "活着 封面"
        assertEquals(
            BingSearchHelper.buildSearchUrl(query),
            CoverSearchEngine.BING.buildWebSearchUrl(query)
        )
        assertTrue(CoverSearchEngine.BING.buildWebSearchUrl(query)!!.startsWith("https://cn.bing.com/search?q="))
    }

    @Test
    fun appBrowserOnlyRoutesWebUrlsToInAppBrowser() {
        assertTrue(AppBrowser.isWebUrl("https://example.com/a"))
        assertTrue(AppBrowser.isWebUrl("  http://example.com "))
        assertFalse(AppBrowser.isWebUrl("mailto:a@example.com"))
        assertFalse(AppBrowser.isWebUrl("tel:10086"))
        assertFalse(AppBrowser.isWebUrl("javascript:alert(1)"))
        assertFalse(AppBrowser.isWebUrl(null))
    }
}
