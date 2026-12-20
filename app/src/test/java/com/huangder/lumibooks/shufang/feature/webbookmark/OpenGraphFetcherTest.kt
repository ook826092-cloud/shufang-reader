package com.huangder.lumibooks.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-20): 轨道 B —— OG 抓取器 / SSRF 防护 / 必应轻搜 / 分享文本提取 单元测试。
//
// 全部为纯 JVM 单测（不依赖 Robolectric / 真机 / 外网 DNS）：
// - SSRF 用例用可注入 HostAddressResolver 给出确定性地址，或直接测 IP 字面量；
// - 网络管线用 MockWebServer（localhost），测试专用 SsrfGuard.forLocalTest 仅放行本机回环；
// - 内网 / 链路本地 / 畸形 scheme 仍然全部拦截。

import com.huangder.lumibooks.shufang.net.HostAddressResolver
import com.huangder.lumibooks.shufang.net.SsrfBlockReason
import com.huangder.lumibooks.shufang.net.SsrfGuard
import com.huangder.lumibooks.shufang.net.SsrfUrlSafetyResult
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.nio.charset.Charset
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenGraphFetcherTest {

    private val parser = OpenGraphParser()
    private var server: MockWebServer? = null

    @After
    fun tearDown() {
        server?.let { runCatching { it.shutdown() } }
        server = null
    }

    // ---------------------------------------------------------------------
    // 工具
    // ---------------------------------------------------------------------

    private fun startServer(): MockWebServer {
        val started = MockWebServer()
        started.start()
        server = started
        return started
    }

    private fun ip(vararg octets: Int): InetAddress =
        InetAddress.getByAddress(octets.map { it.toByte() }.toByteArray())

    private fun publicIp(): InetAddress = ip(93, 184, 216, 34)

    private fun guardWith(handler: (String) -> List<InetAddress>): SsrfGuard =
        SsrfGuard(HostAddressResolver { host -> handler(host) }, false)

    private fun localGuard(): SsrfGuard = SsrfGuard.forLocalTest { host ->
        if (host == "localhost" || host == "127.0.0.1") {
            InetAddress.getAllByName(host).toList()
        } else {
            // 页面里的示例图片 CDN 域名：给一个公网地址让媒体 URL 校验通过。
            listOf(publicIp())
        }
    }

    private fun localFetcher(maxBytes: Int = WebBookmarkLimits.MAX_RESPONSE_BYTES): OpenGraphFetcher =
        OpenGraphFetcher(guard = localGuard(), maxResponseBytes = maxBytes)

    private fun blockedReason(result: SsrfUrlSafetyResult): SsrfBlockReason {
        assertTrue("预期被拦截，实际：$result", result is SsrfUrlSafetyResult.Blocked)
        return (result as SsrfUrlSafetyResult.Blocked).reason
    }

    private fun failureOf(result: OpenGraphFetchResult): OpenGraphFetchResult.Failure {
        assertTrue("预期失败，实际：$result", result is OpenGraphFetchResult.Failure)
        return result as OpenGraphFetchResult.Failure
    }

    private fun successOf(result: OpenGraphFetchResult): OpenGraphPreview {
        assertTrue("预期成功，实际：$result", result is OpenGraphFetchResult.Success)
        return (result as OpenGraphFetchResult.Success).preview
    }

    // ---------------------------------------------------------------------
    // 1. OG 解析
    // ---------------------------------------------------------------------

    @Test
    fun parsesFullOpenGraphTagsAndResolvesRelativePaths() {
        val html = """
            <!doctype html>
            <html><head>
              <meta charset="utf-8">
              <title>HTML 标题兜底</title>
              <meta property="og:title" content="真正的 OG 标题">
              <meta property="og:description" content="一段   OG   描述，含&amp;实体。">
              <meta property="og:image" content="/images/cover.png">
              <meta property="og:site_name" content="示例站点">
              <link rel="icon" href="/static/favicon.png">
            </head><body><p>正文</p></body></html>
        """.trimIndent()

        val preview = parser.parse(html, "https://www.example.com/posts/1")

        assertEquals("真正的 OG 标题", preview.title)
        assertEquals("一段 OG 描述，含&实体。", preview.description)
        assertEquals("https://www.example.com/images/cover.png", preview.imageUrl)
        assertEquals("示例站点", preview.siteName)
        assertEquals("https://www.example.com/static/favicon.png", preview.faviconUrl)
        assertEquals("example.com", preview.domain)
        assertEquals("https://www.example.com/posts/1", preview.url)
        assertFalse(preview.truncated)
    }

    @Test
    fun fallsBackToTwitterCardsThenHtmlTitle() {
        val twitterHtml = """
            <html><head>
              <title>页面标题（HTML）</title>
              <meta name="twitter:title" content="Twitter 标题">
              <meta name="twitter:description" content="Twitter 描述">
              <meta name="twitter:image" content="https://cdn.example.com/tw.jpg">
            </head></html>
        """.trimIndent()

        val twitterPreview = parser.parse(twitterHtml, "https://news.example.org/a")
        assertEquals("Twitter 标题", twitterPreview.title)
        assertEquals("Twitter 描述", twitterPreview.description)
        assertEquals("https://cdn.example.com/tw.jpg", twitterPreview.imageUrl)
        assertEquals("https://news.example.org/favicon.ico", twitterPreview.faviconUrl)
        assertEquals("news.example.org", twitterPreview.siteName)
        assertEquals("news.example.org", twitterPreview.domain)

        val titleOnlyHtml = """
            <html><head>
              <title>只有 HTML &amp; 标题</title>
              <meta name="description" content="普通 description 描述">
            </head><body>
              <p>这是一段足够长的正文段落，用来作为没有元数据时的摘要兜底内容。</p>
            </body></html>
        """.trimIndent()

        val titlePreview = parser.parse(titleOnlyHtml, "https://example.com/")
        assertEquals("只有 HTML & 标题", titlePreview.title)
        assertEquals("普通 description 描述", titlePreview.description)
    }

    @Test
    fun fallsBackToFirstMeaningfulParagraphAndSkipsNav() {
        val html = """
            <html><head><title>无摘要页面</title></head><body>
              <nav><p>导航里很长很长的一段文字不应该被当作摘要内容来展示</p></nav>
              <p>正文第一段：这里记录了足够长的内容，用于没有 meta 描述时的摘要兜底。</p>
            </body></html>
        """.trimIndent()

        val preview = parser.parse(html, "https://example.com/essay")
        assertEquals("正文第一段：这里记录了足够长的内容，用于没有 meta 描述时的摘要兜底。", preview.description)
    }

    @Test
    fun resolvesBaseHrefProtocolRelativeAndRejectsDataIcon() {
        val baseHtml = """
            <html><head>
              <base href="https://cdn.example.com/assets/">
              <meta property="og:title" content="Base 测试">
              <meta property="og:image" content="../img/cover.jpg">
              <link rel="apple-touch-icon" sizes="180x180" href="icons/touch.png">
              <link rel="icon" href="/fav.ico">
            </head></html>
        """.trimIndent()

        val basePreview = parser.parse(baseHtml, "https://example.com/posts/1")
        assertEquals("https://cdn.example.com/img/cover.jpg", basePreview.imageUrl)
        assertEquals("https://cdn.example.com/assets/icons/touch.png", basePreview.faviconUrl)

        val relativeBaseHtml = """
            <html><head>
              <base href="/assets/">
              <meta property="og:image" content="cover.png">
            </head></html>
        """.trimIndent()

        val relativeBasePreview = parser.parse(relativeBaseHtml, "https://example.com/posts/1")
        assertEquals("https://example.com/assets/cover.png", relativeBasePreview.imageUrl)
        assertEquals("https://example.com/favicon.ico", relativeBasePreview.faviconUrl)

        val protocolRelativeHtml = """
            <html><head>
              <meta property="og:image" content="//img.example.net/a.png">
              <link rel="icon" href="data:image/png;base64,AAAA">
            </head></html>
        """.trimIndent()

        val protocolRelativePreview = parser.parse(protocolRelativeHtml, "https://example.com/")
        assertEquals("https://img.example.net/a.png", protocolRelativePreview.imageUrl)
        assertEquals("https://example.com/favicon.ico", protocolRelativePreview.faviconUrl)
    }

    // ---------------------------------------------------------------------
    // 2. 超长文本截断 & 规范化
    // ---------------------------------------------------------------------

    @Test
    fun truncationRespectsCodePointLimitAndCollapsesWhitespace() {
        val longTitle = "长".repeat(300)
        val longDescription = "描述".repeat(300)
        val html = """
            <html><head>
              <meta property="og:title" content="$longTitle">
              <meta property="og:description" content="$longDescription">
            </head></html>
        """.trimIndent()

        val preview = parser.parse(html, "https://example.com/")
        assertEquals(WebBookmarkLimits.MAX_TITLE_CODE_POINTS, preview.title.codePointCount(0, preview.title.length))
        assertTrue(preview.title.endsWith("…"))
        val description = requireNotNull(preview.description)
        assertEquals(WebBookmarkLimits.MAX_DESCRIPTION_CODE_POINTS, description.codePointCount(0, description.length))
        assertTrue(description.endsWith("…"))

        val emoji = "😀".repeat(200)
        val truncatedEmoji = WebBookmarkText.truncate(emoji, 10)
        assertEquals(10, truncatedEmoji.codePointCount(0, truncatedEmoji.length))
        assertTrue(truncatedEmoji.endsWith("…"))
        for (index in truncatedEmoji.indices) {
            if (truncatedEmoji[index].isHighSurrogate()) {
                assertTrue(index + 1 < truncatedEmoji.length && truncatedEmoji[index + 1].isLowSurrogate())
            }
            if (truncatedEmoji[index].isLowSurrogate()) {
                assertTrue(index > 0 && truncatedEmoji[index - 1].isHighSurrogate())
            }
        }

        assertEquals("标题 内容", WebBookmarkText.normalize("  标题\t\n　内容\u200B  "))
        assertNull(WebBookmarkText.normalizeAndTruncate("   \t\n ", 10))
        assertEquals("短文本", WebBookmarkText.truncate("短文本", 10))
        assertEquals("", WebBookmarkText.truncate("短文本", 0))
    }

    // ---------------------------------------------------------------------
    // 3. SSRF 内网拦截
    // ---------------------------------------------------------------------

    @Test
    fun ssrfGuardBlocksPrivateLoopbackLinkLocalAndReservedAddresses() {
        val guard = SsrfGuard()
        val blockedUrls = listOf(
            "http://127.0.0.1/",
            "http://127.1.2.3:8080/admin",
            "http://10.0.0.1/",
            "http://172.16.0.1/",
            "http://172.31.255.254/",
            "http://192.168.1.1/",
            "http://169.254.169.254/latest/meta-data/",
            "http://0.0.0.0/",
            "http://100.64.0.1/",
            "http://198.18.0.1/",
            "http://[::1]/",
            "http://[fe80::1]/",
            "http://[fc00::1]/",
            "http://[::ffff:127.0.0.1]/",
            "http://[::ffff:192.168.1.1]/",
            "http://localhost/",
            "http://foo.localhost/",
            "http://printer.local/",
            "http://metadata.google.internal/"
        )
        for (url in blockedUrls) {
            val result = guard.validate(url)
            assertEquals("应该拦截 $url", SsrfBlockReason.BLOCKED_HOST, blockedReason(result))
        }
    }

    @Test
    fun ssrfGuardRejectsUnsupportedSchemesCredentialsAndMalformedInput() {
        val guard = SsrfGuard()
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("file:///etc/passwd")))
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("ftp://example.com/a")))
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("javascript:alert(1)")))
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("intent://scan/#Intent;end")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("not a url")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("http://")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("https://user:pass@example.com/")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("   ")))
    }

    @Test
    fun ssrfGuardChecksEveryResolvedAddressAndReportsDnsFailure() {
        val guard = guardWith { host ->
            when (host) {
                "public.example" -> listOf(publicIp())
                "mixed.example" -> listOf(publicIp(), ip(127, 0, 0, 1))
                "ten.example" -> listOf(ip(10, 0, 0, 5))
                else -> throw UnknownHostException("nxdomain: $host")
            }
        }

        val allowed = guard.validate("https://public.example/path")
        assertTrue(allowed is SsrfUrlSafetyResult.Allowed)

        assertEquals(SsrfBlockReason.BLOCKED_HOST, blockedReason(guard.validate("https://mixed.example/")))
        assertEquals(SsrfBlockReason.BLOCKED_HOST, blockedReason(guard.validate("https://ten.example/")))
        assertEquals(SsrfBlockReason.DNS_FAILURE, blockedReason(guard.validate("https://missing.example/")))
    }

    @Test
    fun fetchRejectsBlockedOrMalformedUrlWithoutAnyNetworkRequest() {
        val fetcher = OpenGraphFetcher() // 默认生产 guard
        assertEquals(OpenGraphFailureReason.BLOCKED_HOST, failureOf(fetcher.fetch("http://127.0.0.1:8080/secret")).reason)
        assertEquals(OpenGraphFailureReason.BLOCKED_HOST, failureOf(fetcher.fetch("http://169.254.169.254/")).reason)
        assertEquals(OpenGraphFailureReason.INVALID_URL, failureOf(fetcher.fetch("not a url")).reason)
        assertEquals(OpenGraphFailureReason.UNSUPPORTED_SCHEME, failureOf(fetcher.fetch("file:///etc/passwd")).reason)
    }

    // ---------------------------------------------------------------------
    // 4. 网络管线：重定向逐跳校验 / 状态码 / 内容类型 / 128 KB 上限
    // ---------------------------------------------------------------------

    @Test
    fun fetchParsesHtmlOverHttpAndFollowsValidatedRedirect() {
        val mockServer = startServer()
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(301)
                .setHeader("Location", "/final")
        )
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(
                    """
                    <html><head>
                      <meta property="og:title" content="重定向后的页面">
                      <meta property="og:description" content="经过一跳校验后的描述">
                      <meta property="og:image" content="https://cdn.example.com/cover.jpg">
                      <link rel="icon" href="/favicon.png">
                    </head></html>
                    """.trimIndent()
                )
        )

        val result = localFetcher().fetch(mockServer.url("/old").toString())
        val preview = successOf(result)
        assertEquals("重定向后的页面", preview.title)
        assertEquals("经过一跳校验后的描述", preview.description)
        assertEquals("https://cdn.example.com/cover.jpg", preview.imageUrl)
        assertTrue(preview.faviconUrl!!.endsWith("/favicon.png"))
        assertTrue(preview.url.endsWith("/final"))
        assertFalse(preview.truncated)

        assertEquals(2, mockServer.requestCount)
    }

    @Test
    fun fetchBlocksRedirectHopToLinkLocalAddress() {
        val mockServer = startServer()
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "http://169.254.169.254/latest/meta-data/")
        )

        val failure = failureOf(localFetcher().fetch(mockServer.url("/jump").toString()))
        assertEquals(OpenGraphFailureReason.BLOCKED_HOST, failure.reason)
        assertTrue(failure.message.contains("重定向"))
        assertEquals(302, failure.httpStatus)
        // 第二跳被拦截，绝不允许发出请求。
        assertEquals(1, mockServer.requestCount)
    }

    @Test
    fun fetchStopsAtTooManyRedirectsAndDetectsLoops() {
        val chainServer = startServer()
        chainServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val index = request.path.orEmpty().removePrefix("/r").toIntOrNull() ?: -1
                return MockResponse().setResponseCode(302).setHeader("Location", "/r${index + 1}")
            }
        }
        val tooMany = failureOf(localFetcher().fetch(chainServer.url("/r0").toString()))
        assertEquals(OpenGraphFailureReason.TOO_MANY_REDIRECTS, tooMany.reason)
        chainServer.shutdown()

        val loopServer = MockWebServer()
        loopServer.start()
        server = loopServer
        loopServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return if (request.path == "/a") {
                    MockResponse().setResponseCode(302).setHeader("Location", "/b")
                } else {
                    MockResponse().setResponseCode(302).setHeader("Location", "/a")
                }
            }
        }
        val loop = failureOf(localFetcher().fetch(loopServer.url("/a").toString()))
        assertEquals(OpenGraphFailureReason.INVALID_REDIRECT, loop.reason)
        assertTrue(loop.message.contains("循环"))
    }

    @Test
    fun fetchReturnsStructuredFailuresForHttpErrorsContentTypeAndEmptyBody() {
        val mockServer = startServer()
        mockServer.enqueue(MockResponse().setResponseCode(404).setHeader("Content-Type", "text/html").setBody("<html></html>"))
        mockServer.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "image/png").setBody("PNGDATA"))
        mockServer.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody(""))
        mockServer.enqueue(MockResponse().setResponseCode(302))

        val notFound = failureOf(localFetcher().fetch(mockServer.url("/404").toString()))
        assertEquals(OpenGraphFailureReason.HTTP_ERROR, notFound.reason)
        assertEquals(404, notFound.httpStatus)
        assertTrue(notFound.message.contains("404"))

        val png = failureOf(localFetcher().fetch(mockServer.url("/image.png").toString()))
        assertEquals(OpenGraphFailureReason.UNSUPPORTED_CONTENT_TYPE, png.reason)
        assertTrue(png.message.contains("image/png"))

        val empty = failureOf(localFetcher().fetch(mockServer.url("/empty").toString()))
        assertEquals(OpenGraphFailureReason.EMPTY_BODY, empty.reason)

        val missingLocation = failureOf(localFetcher().fetch(mockServer.url("/redirectless").toString()))
        assertEquals(OpenGraphFailureReason.INVALID_REDIRECT, missingLocation.reason)
        assertEquals(302, missingLocation.httpStatus)
    }

    @Test
    fun readBodyLimitedStopsAt128KbAndFetchOnlySeesPrefix() {
        val payload = ByteArray(300 * 1024) { index -> (index % 251).toByte() }
        val limited = readBodyLimited(ByteArrayInputStream(payload), WebBookmarkLimits.MAX_RESPONSE_BYTES)
        assertEquals(128 * 1024, limited.bytes.size)
        assertTrue(limited.truncated)
        assertTrue(payload.copyOf(limited.bytes.size).contentEquals(limited.bytes))

        val small = readBodyLimited(ByteArrayInputStream("abc".toByteArray()), WebBookmarkLimits.MAX_RESPONSE_BYTES)
        assertEquals("abc", String(small.bytes))
        assertFalse(small.truncated)

        val mockServer = startServer()
        val padding = "<!--" + "x".repeat(4096) + "-->"
        val html = "<html><head><meta property=\"og:title\" content=\"头部标题\">$padding" +
            "<meta property=\"og:description\" content=\"越过上限的描述\"></head></html>"
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(html)
        )

        val preview = successOf(localFetcher(maxBytes = 1024).fetch(mockServer.url("/big").toString()))
        assertEquals("头部标题", preview.title)
        assertNull(preview.description) // 1024 字节之后的内容没有被读取 / 解析
        assertTrue(preview.truncated)
    }

    @Test
    fun fetchDropsBlockedImageAndFaviconUrlsBeforeCoilSeesThem() {
        val mockServer = startServer()
        val html = """
            <html><head>
              <meta property="og:title" content="恶意媒体地址">
              <meta property="og:image" content="http://192.168.1.10/secret.png">
              <link rel="icon" href="http://169.254.169.254/favicon.ico">
            </head></html>
        """.trimIndent()
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(html)
        )

        val preview = successOf(localFetcher().fetch(mockServer.url("/evil").toString()))
        assertEquals("恶意媒体地址", preview.title)
        assertNull(preview.imageUrl)
        assertNull(preview.faviconUrl)
    }

    // ---------------------------------------------------------------------
    // 5. 字符集（meta 嗅探 / HTTP 头 / GBK 全链路）
    // ---------------------------------------------------------------------

    @Test
    fun decodesGbkFromMetaCharsetSniffingAndHeader() {
        val gbk = Charset.forName("GBK")
        val metaHtml = "<html><head><meta http-equiv=\"Content-Type\" content=\"text/html; charset=gbk\">" +
            "<meta property=\"og:title\" content=\"中文标题测试\">" +
            "<meta property=\"og:description\" content=\"这是 GBK 编码的摘要\"></head></html>"
        val decodedByMeta = parser.decodeHtml(metaHtml.toByteArray(gbk), headerCharset = null)
        val metaPreview = parser.parse(decodedByMeta, "https://example.com/gbk")
        assertEquals("中文标题测试", metaPreview.title)
        assertEquals("这是 GBK 编码的摘要", metaPreview.description)

        assertEquals("GBK", parseCharsetFromContentType("text/html; charset=GBK"))
        assertEquals("utf-8", parseCharsetFromContentType("text/html; charset=\"utf-8\""))
        assertNull(parseCharsetFromContentType("text/html"))

        val headerHtml = "<html><head><meta charset=\"utf-8\"><meta property=\"og:title\" content=\"头部声明优先\"></head></html>"
        val decodedByHeader = parser.decodeHtml(headerHtml.toByteArray(gbk), headerCharset = "GBK")
        assertEquals("头部声明优先", parser.parse(decodedByHeader, "https://example.com/").title)
    }

    @Test
    fun fetchesGbkEncodedPageEndToEnd() {
        val mockServer = startServer()
        val html = "<html><head><meta charset=\"gbk\"><meta property=\"og:title\" content=\"网易新闻\">" +
            "<title>兜底</title></head></html>"
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=GBK")
                .setBody(Buffer().write(html.toByteArray(Charset.forName("GBK"))))
        )

        val preview = successOf(localFetcher().fetch(mockServer.url("/news").toString()))
        assertEquals("网易新闻", preview.title)
    }

    // ---------------------------------------------------------------------
    // 6. 必应轻搜 URL
    // ---------------------------------------------------------------------

    @Test
    fun bingSearchUrlEncodesChineseSpacesAndReservedCharacters() {
        assertEquals(
            "https://cn.bing.com/search?q=kotlin%20%E5%8D%8F%E7%A8%8B%20%26%20Compose",
            BingSearchHelper.buildSearchUrl("kotlin 协程 & Compose")
        )
        assertEquals(
            "https://cn.bing.com/search?q=a%2Bb%3Dc",
            BingSearchHelper.buildSearchUrl("  a+b=c  ")
        )
        assertEquals(
            "https://cn.bing.com/search?q=%E4%B8%AD%E6%96%87",
            BingSearchHelper.buildSearchUrl("中文")
        )
        assertNull(BingSearchHelper.buildSearchUrl("   \n\t "))
        assertNull(BingSearchHelper.buildSearchUrl(""))

        val request = BingSearchHelper.buildRequest("  Apple   Books ")!!
        assertEquals("Apple Books", request.query)
        assertEquals("https://cn.bing.com/search?q=Apple%20Books", request.url)
        assertTrue(BingSearchHelper.isBingSearchUrl(request.url))
        assertFalse(BingSearchHelper.isBingSearchUrl("https://cn.bing.com/"))
        assertFalse(BingSearchHelper.isBingSearchUrl("https://www.bing.com/search?q=x"))
        assertFalse(BingSearchHelper.isBingSearchUrl("not a url"))

        val longQuery = BingSearchHelper.buildRequest("词".repeat(1000))!!
        assertEquals(WebBookmarkLimits.MAX_QUERY_LENGTH, longQuery.query.length)
        assertNotNull(BingSearchHelper.buildSearchUrl("单个词"))
    }

    // ---------------------------------------------------------------------
    // 7. 分享文本提取 URL
    // ---------------------------------------------------------------------

    @Test
    fun sharedTextExtractsFirstHttpUrlAndTrimsNoise() {
        assertEquals(
            "https://example.com/post?id=1&lang=zh",
            SharedTextUrlExtractor.extractFirst("快看这个 https://example.com/post?id=1&lang=zh 很不错！")
        )
        assertEquals("https://example.com/a", SharedTextUrlExtractor.extractFirst("(见 https://example.com/a)。"))
        assertEquals("https://example.com/a", SharedTextUrlExtractor.extractFirst("https://example.com/a)."))
        assertEquals(
            "https://en.wikipedia.org/wiki/Foo_(bar)",
            SharedTextUrlExtractor.extractFirst("https://en.wikipedia.org/wiki/Foo_(bar)")
        )
        assertEquals("https://example.com/", SharedTextUrlExtractor.extractFirst("<https://EXAMPLE.com>"))
        assertEquals("https://example.com/x", SharedTextUrlExtractor.extractFirst("https://example.com/x。"))
        assertNull(SharedTextUrlExtractor.extractFirst("没有链接，只有文字。"))
        assertNull(SharedTextUrlExtractor.extractFirst("javascript:alert(1) 和 file:///etc/passwd"))
        assertNull(SharedTextUrlExtractor.extractFirst("https://user:pass@example.com/secret"))
        assertNull(SharedTextUrlExtractor.extractFirst(null))
        assertNull(SharedTextUrlExtractor.extractFirst(""))
        assertNull(
            SharedTextUrlExtractor.extractFirst(
                "https://example.com/" + "a".repeat(WebBookmarkLimits.MAX_URL_LENGTH)
            )
        )

        val all = SharedTextUrlExtractor.extractAll(
            "A https://a.example/x B http://b.example/y A2 https://a.example/x"
        )
        assertEquals(listOf("https://a.example/x", "http://b.example/y"), all)
    }

    // ---------------------------------------------------------------------
    // 8. 实体 / UI 状态映射
    // ---------------------------------------------------------------------

    @Test
    fun previewMapsToEntityPreservingExistingIdentity() {
        val preview = OpenGraphPreview(
            url = "https://example.com/a",
            title = "标题",
            description = "摘要",
            imageUrl = "https://cdn.example.com/a.jpg",
            siteName = "示例",
            faviconUrl = "https://example.com/favicon.ico",
            domain = "example.com"
        )
        val created = preview.toEntity(now = 1000L)
        assertEquals(0L, created.id)
        assertEquals(1000L, created.createdAt)
        assertEquals(1000L, created.updatedAt)
        assertEquals(WebBookmarkReadingState.UNREAD, created.readingState)

        val existing = created.copy(id = 7L, readState = WebBookmarkReadingState.READ.stored, lastOpenedAt = 900L, fetchError = "旧错误")
        val updated = preview.copy(title = "新标题").toEntity(existing = existing, now = 2000L)
        assertEquals(7L, updated.id)
        assertEquals(1000L, updated.createdAt)
        assertEquals(2000L, updated.updatedAt)
        assertEquals(900L, updated.lastOpenedAt)
        assertEquals(WebBookmarkReadingState.READ, updated.readingState)
        assertEquals("新标题", updated.title)
        assertNull(updated.fetchError)
    }

    @Test
    fun entityRoundTripsToUiModel() {
        val entity = WebBookmarkEntity(
            id = 3L,
            url = "https://example.com/x",
            title = "标题",
            description = "描述",
            imageUrl = "https://cdn.example.com/x.png",
            siteName = "示例站点",
            faviconUrl = "https://example.com/favicon.ico",
            domain = "example.com",
            readState = WebBookmarkReadingState.READING.stored,
            createdAt = 42L,
            updatedAt = 43L,
            lastOpenedAt = 44L
        )
        val ui = entity.toUiModel()
        assertEquals(3L, ui.id)
        assertEquals(WebBookmarkReadingState.READING, ui.readingState)
        assertEquals("example.com", ui.domain)
        assertEquals("https://example.com/x", ui.url)
        assertEquals(42L, ui.createdAt)
        assertEquals(44L, ui.lastOpenedAt)
        assertEquals(entity.url, ui.toEntity(now = 50L).url)
    }
}
