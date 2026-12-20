package com.huangder.lumibooks.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-20): 轨道 F —— 网页剪藏模块单元测试。
//
// 全部为纯 JVM 单测（不依赖 Robolectric / 真机 / 外网 DNS）：
// - 正文提取 / Markdown 转换 / YAML frontmatter / 文件名清洗等纯内存用例；
// - 网络管线用 MockWebServer（localhost），测试专用 SsrfGuard.forLocalTest 仅放行本机回环；
// - 内网 / 链路本地 / IPv6 / 重定向跳 / 图片 SSRF 仍然全部拦截。

import com.huangder.lumibooks.shufang.net.HostAddressResolver
import com.huangder.lumibooks.shufang.net.SsrfBlockReason
import com.huangder.lumibooks.shufang.net.SsrfGuard
import com.huangder.lumibooks.shufang.net.SsrfUrlSafetyResult
import java.io.File
import java.net.InetAddress
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.time.OffsetDateTime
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
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebClipperTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private var server: MockWebServer? = null

    @After
    fun tearDown() {
        server?.let { started ->
            try {
                started.shutdown()
            } catch (e: java.io.IOException) {
                // 测试清理阶段关闭 MockWebServer 失败（极少见）：记录到 stderr，不影响已完成的断言。
                System.err.println("MockWebServer shutdown failed: ${e.message}")
            }
        }
        server = null
    }

    // ------------------------------------------------------------------
    // 测试工具
    // ------------------------------------------------------------------

    private val fixedEpochMillis: Long =
        OffsetDateTime.parse("2026-12-20T18:30:05+08:00").toInstant().toEpochMilli()

    private fun startServer(dispatcher: Dispatcher? = null): MockWebServer {
        val started = MockWebServer()
        if (dispatcher != null) started.dispatcher = dispatcher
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
        when (host) {
            // 测试用公网形态主机名 → 本机回环，便于在 MockWebServer 上验证离线图片下载，
            // 同时让提取器的静态媒体 URL 校验（拒绝 localhost）保持生产语义。
            "localhost", "127.0.0.1", "site.example.com", "images.example.com" ->
                InetAddress.getAllByName("127.0.0.1").toList()
            else -> listOf(publicIp())
        }
    }

    private fun extractOk(
        html: String,
        url: String = "https://news.example.com/2026/12/20/story",
        zoneId: String = "Asia/Shanghai"
    ): ClippedArticle {
        val result = ArticleExtractor().extract(html, url, fixedEpochMillis, zoneId)
        if (result is ArticleExtractionResult.Failure) {
            fail("预期提取成功，实际失败：${result.reason} / ${result.message}")
        }
        return (result as ArticleExtractionResult.Success).article
    }

    private fun successOf(result: WebClipResult): WebClipResult.Success {
        if (result is WebClipResult.Failure) {
            fail("预期剪藏成功，实际失败：${result.reason} / ${result.message}")
        }
        return result as WebClipResult.Success
    }

    private fun failureOf(result: WebClipResult): WebClipResult.Failure {
        if (result is WebClipResult.Success) {
            fail("预期失败，实际成功：${result.article.title}")
        }
        return result as WebClipResult.Failure
    }

    private fun blockedReason(result: SsrfUrlSafetyResult): SsrfBlockReason {
        assertTrue("预期被拦截，实际：$result", result is SsrfUrlSafetyResult.Blocked)
        return (result as SsrfUrlSafetyResult.Blocked).reason
    }

    private fun pngBytes(): ByteArray {
        val header = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        )
        return header + ByteArray(64) { index -> (index % 251).toByte() }
    }

    // ------------------------------------------------------------------
    // 1. 新闻正文提取 + 噪声剥离 + 元数据
    // ------------------------------------------------------------------

    @Test
    fun extractsChineseNewsArticleAndStripsNoise() {
        val longParagraphA = "凌晨一点的城东物流园仍然亮着灯，分拣线上的工人把一个个包裹送上传送带，动作熟练得像在弹一首重复了十年的曲子。"
        val longParagraphB = "他们中的大多数人在天亮前下班，坐上第一班回郊区的公交车，车窗外的城市还没有醒来，只有早餐铺的蒸汽慢慢升起来。"
        val longParagraphC = "记者连续一周跟访了三个夜班班组，记录下他们的作息、收入、家庭，以及那些很少被白天的城市看见的时刻。"
        val html = """
            <!doctype html>
            <html lang="zh-CN">
            <head>
              <meta charset="utf-8">
              <title>深度报道：城市里的夜班人 - 晨报网</title>
              <meta property="og:title" content="深度报道：城市里的夜班人">
              <meta property="og:site_name" content="晨报网">
              <meta name="author" content="作者：林舟">
              <meta property="article:published_time" content="2026-12-19T08:30:00+08:00">
              <meta property="og:image" content="/images/hero.jpg">
              <meta name="description" content="记者跟访三个夜班班组，记录城市夜里不熄灯的人。">
            </head>
            <body>
              <header><nav>首页 新闻 体育 登录</nav></header>
              <div class="ad-banner">广告：买就送大礼包</div>
              <div class="article-wrapper with-sidebar">
                <article class="article-body">
                  <h1>深度报道：城市里的夜班人</h1>
                  <div class="byline">文/林舟</div>
                  <p>$longParagraphA</p>
                  <p>$longParagraphB</p>
                  <h2>午夜十二点</h2>
                  <p>$longParagraphC</p>
                  <blockquote>他们把这个城市搬来搬去，却很少被这个城市记住。</blockquote>
                  <p><img src="data:image/gif;base64,R0lGODlhAQABAAAAACw=" data-src="/images/fig1.jpg" alt="夜班工人"></p>
                  <p><img src="https://track.example.com/pixel.gif" width="1" height="1" alt=""></p>
                  <div class="share-bar"><a href="/share/weibo">分享到微博</a></div>
                  <div class="related-posts"><a href="/news/2">相关推荐：另一篇报道</a></div>
                  <div class="comments"><p>网友评论内容不该出现在离线文章里。</p></div>
                  <script>alert('xss')</script>
                  <style>.noise { color: red; }</style>
                  <iframe src="https://ads.example.com/frame"></iframe>
                </article>
                <aside class="sidebar">侧栏推荐：热门榜单</aside>
              </div>
              <footer>版权所有 © 晨报网</footer>
            </body>
            </html>
        """.trimIndent()

        val article = extractOk(html, "https://news.example.com/2026/12/20/night-shift")

        assertEquals("深度报道：城市里的夜班人", article.title)
        assertEquals("林舟", article.author)
        assertEquals("晨报网", article.site)
        assertTrue(article.publishedAt.orEmpty().startsWith("2026-12-19T08:30"))
        assertTrue(article.publishedAt.orEmpty().endsWith("+08:00"))
        assertEquals("https://news.example.com/images/hero.jpg", article.heroImageUrl)
        assertEquals("https://news.example.com/images/hero.jpg", article.images.first { it.isHero }.url)
        assertTrue(article.images.any { it.url == "https://news.example.com/images/fig1.jpg" && it.alt == "夜班工人" })
        assertEquals("2026-12-20T18:30:05+08:00", article.savedAt)
        assertEquals(WebClipSource.NETWORK_FETCH, article.source)
        assertTrue(article.characterCount > 100)
        assertTrue(article.readingMinutes >= 1)
        assertNotNull(article.excerpt)
        assertTrue(article.excerpt.orEmpty().contains("夜班班组"))

        val body = article.markdownBody
        assertTrue("正文应以唯一 H1 开头：$body", body.startsWith("# 深度报道：城市里的夜班人"))
        assertEquals("文章标题 H1 不该在正文中重复出现", 1, Regex("(?m)^# ").findAll(body).count())
        assertTrue(body.contains("## 午夜十二点"))
        assertTrue(body.contains(longParagraphA))
        assertTrue(body.contains("> 他们把这个城市搬来搬去，却很少被这个城市记住。"))
        assertTrue(body.contains("![夜班工人](https://news.example.com/images/fig1.jpg)"))
        assertTrue(body.contains("![头图](https://news.example.com/images/hero.jpg)"))

        for (noise in listOf(
            "首页 新闻", "买就送大礼包", "分享到微博", "相关推荐", "网友评论内容",
            "侧栏推荐", "alert('xss')", "版权所有", "pixel.gif", "ads.example.com/frame", "<script"
        )) {
            assertFalse("噪声不应出现在正文：$noise", body.contains(noise))
        }

        val markdown = article.toMarkdown()
        val frontMatter = YamlFrontMatter.parse(markdown)
        assertNotNull(frontMatter)
        assertEquals(
            listOf("title", "author", "source_url", "site", "saved_at", "reading_minutes"),
            frontMatter!!.keys.toList()
        )
        assertEquals("深度报道：城市里的夜班人", frontMatter["title"])
        assertEquals("林舟", frontMatter["author"])
        assertEquals("https://news.example.com/2026/12/20/night-shift", frontMatter["source_url"])
        assertEquals("晨报网", frontMatter["site"])
        assertEquals("2026-12-20T18:30:05+08:00", frontMatter["saved_at"])
        assertEquals(article.readingMinutes.toString(), frontMatter["reading_minutes"])
        assertEquals(body.trim(), article.markdownForReader())
    }

    // ------------------------------------------------------------------
    // 2. 技术博客：代码块 / 引用 / 列表 / 表格 / 图片 / 链接
    // ------------------------------------------------------------------

    @Test
    fun extractsTechBlogWithCodeQuotesListsTablesAndLinks() {
        val html = """
            <!doctype html>
            <html><head>
              <meta charset="utf-8">
              <title>Kotlin 协程完全指南 | DevBlog</title>
              <meta property="og:site_name" content="DevBlog">
              <meta property="og:image" content="https://cdn.example.com/cover.png">
            </head><body>
              <nav class="top-nav">首页 文档 博客</nav>
              <main>
                <article class="post-content">
                  <h1>Kotlin 协程完全指南</h1>
                  <p>协程让异步代码读起来像同步代码，本文从挂起函数讲到结构化并发。请先安装依赖，再阅读 <a href="/docs/coroutines?utm_source=feed&amp;utm_medium=rss#install">相对链接文档</a>。</p>
                  <h2>挂起函数</h2>
                  <p>使用 <code>delay()</code> 可以非阻塞地等待，下面是一段最小示例：</p>
                  <pre><code class="language-kotlin">suspend fun main() {
    delay(1000)
    println("hello")
}</code></pre>
                  <p>如果代码里本身带有三个反引号，例如 <code>```</code>，围栏会自动加长。</p>
                  <pre><code class="lang-markdown">```
inner fence
```</code></pre>
                  <blockquote><p>第一段引用：协程不是线程。</p><p>第二段引用：结构化并发让取消可以传播。</p></blockquote>
                  <h2>列表与任务</h2>
                  <ul>
                    <li>第一项<ul><li>嵌套项</li></ul></li>
                    <li>第二项</li>
                  </ul>
                  <ol start="3"><li>第三</li><li>第四</li></ol>
                  <ul class="task-list">
                    <li><input type="checkbox" checked>完成任务</li>
                    <li><input type="checkbox">未完成</li>
                  </ul>
                  <h2>参数表</h2>
                  <table>
                    <thead><tr><th align="left">参数</th><th style="text-align:right">默认值</th></tr></thead>
                    <tbody>
                      <tr><td>timeout</td><td><code>60</code></td></tr>
                      <tr><td>a|b</td><td>管道|转义</td></tr>
                    </tbody>
                  </table>
                  <h2>图片与外链</h2>
                  <p><img src="data:image/gif;base64,R0lGODlhAQABAAAAACw=" srcset="https://cdn.example.com/small.jpg 400w, https://cdn.example.com/large.jpg 1600w" alt="大图"></p>
                  <figure>
                    <img src="/img/diagram.png" alt="流程图">
                    <figcaption>图 1：调度流程</figcaption>
                  </figure>
                  <p>
                    <a href="javascript:alert(1)">恶意链接</a>、
                    <a href="mailto:dev@example.com">邮件</a>、
                    <a href="#top">回到顶部</a>、
                    <a href="https://external.example.org/page#section">外部链接</a>
                  </p>
                </article>
              </main>
              <footer>页脚版权</footer>
            </body></html>
        """.trimIndent()

        val article = extractOk(html, "https://blog.example.com/posts/coroutines")
        assertEquals("Kotlin 协程完全指南", article.title)
        assertEquals("DevBlog", article.site)
        assertEquals("https://cdn.example.com/cover.png", article.heroImageUrl)

        val body = article.markdownBody
        assertTrue(body.contains("```kotlin\nsuspend fun main() {\n    delay(1000)\n    println(\"hello\")\n}\n```"))
        assertTrue("代码内自带 ``` 时围栏应加长为 4 个反引号", body.contains("````markdown\n```\ninner fence\n```\n````"))
        assertTrue(body.contains("`delay()`"))
        assertTrue(body.contains("> 第一段引用：协程不是线程。"))
        assertTrue(body.contains("> 第二段引用：结构化并发让取消可以传播。"))
        assertTrue(body.contains("- 第一项\n  - 嵌套项"))
        assertTrue(body.contains("- 第二项"))
        assertTrue(body.contains("3. 第三"))
        assertTrue(body.contains("4. 第四"))
        assertTrue(body.contains("- [x] 完成任务"))
        assertTrue(body.contains("- [ ] 未完成"))
        assertTrue(
            "GFM 表格应包含对齐与转义：\n$body",
            body.contains("| 参数 | 默认值 |\n| :--- | ---: |\n| timeout | `60` |\n| a\\|b | 管道\\|转义 |")
        )
        assertTrue(body.contains("[相对链接文档](https://blog.example.com/docs/coroutines)"))
        assertFalse("跟踪参数应被清除", body.contains("utm_source"))
        assertTrue(body.contains("[邮件](mailto:dev@example.com)"))
        assertTrue(body.contains("[外部链接](https://external.example.org/page)"))
        assertFalse(body.contains("javascript:alert"))
        assertTrue("恶意链接只保留文字", body.contains("恶意链接"))
        assertTrue("锚点链接应退化为纯文本", body.contains("回到顶部") && !body.contains("](#top)"))
        assertTrue(body.contains("![大图](https://cdn.example.com/large.jpg)"))
        assertTrue(body.contains("![流程图](https://blog.example.com/img/diagram.png)"))
        assertTrue(body.contains("*图 1：调度流程*"))
        assertFalse(body.contains("首页 文档 博客"))
        assertFalse(body.contains("页脚版权"))
    }

    // ------------------------------------------------------------------
    // 3. JSON-LD / 文档标题 / DOM 署名 / time 兜底
    // ------------------------------------------------------------------

    @Test
    fun stripsReadabilityLeadingH2TitleAndKeepsSingleTitleHeading() {
        val html = """
            <!doctype html><html><head><title>夜班公交司机的一天</title><meta name="author" content="李师傅"></head>
            <body><article class="readability-content"><div id="readability-page-1" class="page"><div id="app"><article>
            <h2>夜班公交司机的一天</h2><p>作者：李师傅</p>
            <p>晚上十点，城市最后一班夜班公交从火车站出发，车厢里坐着代驾司机、清洁工和刚下夜班的护士。</p>
            <p>李师傅开这条线已经七年了，他知道每个站台在什么时间会有人等车，也知道哪个路口会突然涌出人群。</p>
            <h2>凌晨三点</h2><p>车窗外的高架桥空得像一条晾衣绳，路灯把树影投进车厢。</p>
            </article></div></div></article></body></html>
        """.trimIndent()
        val article = extractOk(html, "https://site.example.com/news/night-bus")
        assertEquals("夜班公交司机的一天", article.title)
        assertEquals("李师傅", article.author)
        val body = article.markdownBody
        assertEquals("文章标题只保留唯一 H1", 1, Regex("(?m)^# ").findAll(body).count())
        assertFalse("与标题重复的开头 h2 应被移除：$body", body.contains("## 夜班公交司机的一天"))
        assertTrue(body.contains("## 凌晨三点"))
    }

    @Test
    fun extractsJsonLdMetadataWhenMetaTagsMissing() {
        val jsonLd = """
            {
              "@context": "https://schema.org",
              "@type": "NewsArticle",
              "headline": "JSON-LD 标题",
              "author": [{"@type": "Person", "name": "张三"}, {"@type": "Person", "name": "李四"}],
              "datePublished": "2026-12-18T09:00:00Z",
              "publisher": {"@type": "Organization", "name": "示例日报"},
              "image": {"@type": "ImageObject", "url": "/img/json-hero.jpg"},
              "description": "来自 JSON-LD 的摘要描述。"
            }
        """.trimIndent()
        val html = """
            <!doctype html>
            <html><head>
              <title>无标题页面</title>
              <script type="application/ld+json">$jsonLd</script>
            </head><body>
              <article>
                <p>第一段正文内容足够长，用来触发正文打分器选择 article 容器并生成干净的 Markdown 正文。</p>
                <p>第二段正文内容同样足够长，包含逗号，逗号，以及更多用于阅读时长估算的中文文字内容。</p>
                <p>第三段正文内容补充一些细节，确保整篇文章的纯文本长度远超过有效文章的最低阈值。</p>
              </article>
            </body></html>
        """.trimIndent()

        val article = extractOk(html, "https://daily.example.org/news/123")
        assertEquals("JSON-LD 标题", article.title)
        assertEquals("张三, 李四", article.author)
        assertEquals("示例日报", article.site)
        assertEquals("2026-12-18T09:00:00Z", article.publishedAt)
        assertEquals("https://daily.example.org/img/json-hero.jpg", article.heroImageUrl)
        assertEquals("来自 JSON-LD 的摘要描述。", article.excerpt)
    }

    @Test
    fun fallsBackToJsonLdArticleBodyWhenDomHasNoArticle() {
        val jsonLd = """
            {
              "@type": "BlogPosting",
              "headline": "离线正文兜底",
              "author": "王五",
              "datePublished": "2026-12-01",
              "articleBody": "这是 JSON-LD 里的第一段正文，内容足够长，可以用作没有 DOM 正文时的兜底。\n\n这是第二段正文，同样来自 articleBody 字段，包含*星号*等需要转义的字符。"
            }
        """.trimIndent()
        val html = """
            <html><head><script type="application/ld+json">$jsonLd</script></head>
            <body><div id="app">正在加载...</div></body></html>
        """.trimIndent()

        val article = extractOk(html, "https://spa.example.org/post/9")
        assertEquals("离线正文兜底", article.title)
        assertEquals("王五", article.author)
        assertTrue(article.markdownBody.contains("这是 JSON-LD 里的第一段正文"))
        assertTrue(article.markdownBody.contains("包含\\*星号\\*等需要转义的字符"))
        assertTrue(article.markdownBody.contains("这是第二段正文"))
    }

    @Test
    fun extractsTitleFromDocumentTitleAndDomBylineAndTime() {
        val html = """
            <!doctype html>
            <html><head>
              <meta property="og:site_name" content="Daily Example">
              <title>How Oceans Breathe - Daily Example</title>
            </head><body>
              <div class="post-content">
                <div class="byline">By Jane Doe</div>
                <time datetime="2026-12-15T10:00:00Z">Dec 15</time>
                <p>Ocean circulation moves heat across the planet and shapes the climate that every coastline depends on.</p>
                <p>Scientists have measured these currents for decades, and the latest data reveals surprising shifts in the Atlantic.</p>
                <p>Understanding those shifts matters for weather forecasting, fisheries, and long-term planning worldwide.</p>
              </div>
            </body></html>
        """.trimIndent()

        val article = extractOk(html, "https://daily.example.com/science/oceans")
        assertEquals("How Oceans Breathe", article.title)
        assertEquals("Jane Doe", article.author)
        assertEquals("Daily Example", article.site)
        assertEquals("2026-12-15T10:00:00Z", article.publishedAt)
    }

    // ------------------------------------------------------------------
    // 4. 表格 colspan / rowspan、图片 URL 清洗、base href
    // ------------------------------------------------------------------

    @Test
    fun preservesBlankLinesInsideCodeFencesAndHandlesPreLineBreaks() {
        val html = """
            <html><head><title>代码块保真</title></head><body><article>
              <h1>代码块保真</h1>
              <p>第一段正文内容足够长，用来通过正文打分器的最低要求并确保 pre 元素被完整保留下来。</p>
              <p>第二段正文补充说明：下面的代码块中间包含两个空行，转换器不应把它们折叠掉。</p>
            <pre><code class="language-python">def a():
                return 1


            def b():
                return 2</code></pre>
              <pre>line1<br>line2</pre>
            </article></body></html>
        """.trimIndent()
        val article = extractOk(html, "https://example.com/code")
        val body = article.markdownBody
        assertTrue("代码围栏内的空行必须原样保留：\n$body", body.contains("def a():\n    return 1\n\n\ndef b():\n    return 2"))
        assertTrue(body.contains("```\nline1\nline2\n```"))
    }

    @Test
    fun convertsTableWithColspanAndRowspanIntoGfmGrid() {
        val html = """
            <html><body><article>
              <p>下面的表格包含合并单元格，转换时需要展开成规则的 GFM 网格并补全空位。</p>
              <p>这是第二段用来通过正文最低长度阈值的内容，确保表格所在容器被正确选中。</p>
              <table>
                <tr><th colspan="2">合并表头</th></tr>
                <tr><td rowspan="2">跨行</td><td>A</td></tr>
                <tr><td>B</td></tr>
              </table>
            </article></body></html>
        """.trimIndent()
        val article = extractOk(html, "https://example.com/table")
        val body = article.markdownBody
        assertTrue(
            "colspan/rowspan 应展开为规则网格：\n$body",
            body.contains("| 合并表头 |  |\n| --- | --- |\n| 跨行 | A |\n| 跨行 | B |")
        )
    }

    @Test
    fun resolvesBaseHrefLazyImagesAndRejectsUnsafeUrls() {
        val html = """
            <!doctype html>
            <html><head>
              <base href="https://cdn.example.org/assets/">
              <title>图片与链接清洗</title>
            </head><body>
              <article class="entry-content">
                <h1>图片与链接清洗</h1>
                <p class="download-note">这段 class 名为 download-note 的正文字不应被误删，它包含足够多的文字用于通过正文阈值。</p>
                <p>第二段正文继续补充内容，让正文打分器能够可靠地选中文章容器，而不是整页 body 元素。</p>
                <p>
                  <img src="../img/cover.jpg" alt="封面">
                  <img data-src="//img.example.net/a.png" src="data:image/gif;base64,R0lGODlhAQABAAAAACw=" alt="懒加载">
                  <img src="javascript:alert(1)" alt="坏图">
                  <img src="https://example.com/tracker.png" width="1" height="1" alt="像素">
                  <amp-img src="/img/amp.jpg" alt="AMP 图"></amp-img>
                </p>
                <p>这里有几个测试链接：<a href="vbscript:msgbox(1)">脚本链接</a>、<a href="https://example.com/page#frag">带锚点外链</a>、<a href="/relative/doc">相对链接</a>，它们都是正文的一部分。</p>
                <ins class="adsbygoogle">这是广告</ins>
                <div class="download-app">下载 App</div>
              </article>
            </body></html>
        """.trimIndent()

        val article = extractOk(html, "https://example.com/posts/1")
        val body = article.markdownBody
        assertTrue(body.contains("download-note 的正文字不应被误删"))
        assertTrue(body.contains("![封面](https://cdn.example.org/img/cover.jpg)"))
        assertTrue(body.contains("![懒加载](https://img.example.net/a.png)"))
        assertTrue(body.contains("![AMP 图](https://cdn.example.org/img/amp.jpg)"))
        assertFalse(body.contains("javascript:alert"))
        assertFalse(body.contains("tracker.png"))
        assertFalse("1x1 跟踪像素图不应保留", body.contains("![像素]"))
        assertFalse(body.contains("这是广告"))
        assertFalse(body.contains("下载 App"))
        assertFalse(body.contains("vbscript"))
        assertTrue(body.contains("脚本链接"))
        assertTrue(body.contains("[带锚点外链](https://example.com/page)"))
        assertTrue(body.contains("[相对链接](https://cdn.example.org/relative/doc)"))
    }

    // ------------------------------------------------------------------
    // 5. YAML frontmatter、文件名清洗、阅读时长、时间格式
    // ------------------------------------------------------------------

    @Test
    fun frontMatterEscapesQuotesBackslashesAndInjection() {
        val article = ClippedArticle(
            title = "He said \"hi\": a\\b\n---\nreading_minutes: 99 😀",
            author = "作者 \"X\"",
            sourceUrl = "https://example.com/a?b=1&c=2",
            site = "站 \"A\"",
            savedAt = "2026-12-20T18:30:05+08:00",
            readingMinutes = 7,
            markdownBody = "# 正文\n\n内容"
        )
        val markdown = article.toMarkdown()
        assertTrue(markdown.startsWith("---\ntitle: \"He said \\\"hi\\\": a\\\\b --- reading_minutes: 99 😀\"\n"))
        assertTrue(markdown.contains("author: \"作者 \\\"X\\\"\"\n"))
        assertTrue(markdown.contains("source_url: \"https://example.com/a?b=1&c=2\"\n"))
        assertTrue(markdown.contains("site: \"站 \\\"A\\\"\"\n"))
        assertTrue(markdown.contains("saved_at: \"2026-12-20T18:30:05+08:00\"\n"))
        assertTrue(markdown.contains("reading_minutes: 7\n---\n\n# 正文\n\n内容\n"))

        // frontmatter 区块必须恰好 6 行，换行注入不能制造额外键
        val end = markdown.indexOf("\n---", 4)
        val blockLines = markdown.substring(4, end).split('\n')
        assertEquals(6, blockLines.size)

        val parsed = YamlFrontMatter.parse(markdown)!!
        assertEquals("He said \"hi\": a\\b --- reading_minutes: 99 😀", parsed["title"])
        assertEquals("作者 \"X\"", parsed["author"])
        assertEquals("7", parsed["reading_minutes"])
        assertNull(YamlFrontMatter.parse("没有 frontmatter"))
        assertEquals("# 正文\n\n内容", YamlFrontMatter.strip(markdown))
    }

    @Test
    fun savedAtClockFormatsOffsetAndFallsBackOnInvalidZone() {
        val shanghai = SavedAtClock.format(fixedEpochMillis, "Asia/Shanghai")
        assertEquals("2026-12-20T18:30:05+08:00", shanghai.iso)
        assertFalse(shanghai.zoneFallbackUsed)

        val utc = SavedAtClock.format(fixedEpochMillis, "UTC")
        assertEquals("2026-12-20T10:30:05Z", utc.iso)

        val invalid = SavedAtClock.format(fixedEpochMillis, "Not/A_Zone")
        assertTrue(invalid.zoneFallbackUsed)
        assertTrue(invalid.iso.contains("2026-12-20T10:30:05") || invalid.iso.contains("T"))
        assertEquals("example.com", SavedAtClock.defaultHostName("https://www.example.com/path"))
    }

    @Test
    fun safeFileNameSanitizesTraversalIllegalCharsAndEmoji() {
        val sanitized = SafeFileName.sanitizeStem("../../etc/passwd: \"A/B\"|C*D?E<F>G")
        for (illegal in listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')) {
            assertFalse("不应包含非法字符 $illegal：$sanitized", sanitized.contains(illegal))
        }
        assertFalse(sanitized == "." || sanitized == ".." || sanitized.contains(".."))
        assertTrue(sanitized.isNotBlank())

        assertEquals("网页剪藏", SafeFileName.sanitizeStem("   "))
        assertEquals("网页剪藏", SafeFileName.sanitizeStem("..."))
        assertEquals("网页剪藏", SafeFileName.sanitizeStem("///"))
        assertEquals("_CON", SafeFileName.sanitizeStem("CON"))
        assertEquals("_lpt1.txt", SafeFileName.sanitizeStem("lpt1.txt"))
        assertEquals("我的标题.md", SafeFileName.fileName("我的标题", "md"))

        val emojiTitle = "😀".repeat(120)
        val truncated = SafeFileName.sanitizeStem(emojiTitle)
        assertEquals(WebClipLimits.MAX_FILENAME_CODE_POINTS, truncated.codePointCount(0, truncated.length))
        assertFalse("不能截断在代理对中间", Character.isHighSurrogate(truncated.last()))
        if (Character.isLowSurrogate(truncated.last())) {
            assertTrue(Character.isHighSurrogate(truncated[truncated.length - 2]))
        }
    }

    @Test
    fun readingTimeEstimatesChineseAndEnglish() {
        assertEquals(1, ReadingTime.estimateMinutes(""))
        assertEquals(1, ReadingTime.estimateMinutes("只是短短一句话。"))
        assertEquals(3, ReadingTime.estimateMinutes("字".repeat(1000)))
        val english = List(440) { "word" }.joinToString(" ")
        assertEquals(2, ReadingTime.estimateMinutes(english))
        assertEquals(1, ReadingTime.estimateMinutes("hello world"))
    }

    @Test
    fun webViewBridgeResultDecoderUnwrapsQuotedJsonStrings() {
        val raw = "\"{\\\"ok\\\":true,\\\"url\\\":\\\"https://example.com/a\\\",\\\"title\\\":\\\"\\u4e2d\\u6587\\\"}\""
        assertEquals(
            "{\"ok\":true,\"url\":\"https://example.com/a\",\"title\":\"中文\"}",
            WebViewBridgeResultDecoder.decodeEvaluatedString(raw)
        )
        assertNull(WebViewBridgeResultDecoder.decodeEvaluatedString(null))
        assertNull(WebViewBridgeResultDecoder.decodeEvaluatedString(""))
        assertNull(WebViewBridgeResultDecoder.decodeEvaluatedString("null"))
        assertNull(WebViewBridgeResultDecoder.decodeEvaluatedString("\"unterminated"))
        assertEquals("{\"ok\":true}", WebViewBridgeResultDecoder.decodeEvaluatedString("{\"ok\":true}"))
    }

    // ------------------------------------------------------------------
    // 6. SSRF 防护（纯规则，不联网）
    // ------------------------------------------------------------------

    @Test
    fun ssrfGuardBlocksPrivateLoopbackIpv6AndCredentials() {
        val guard = guardWith { listOf(publicIp()) }
        assertTrue(guard.validate("https://example.com/article") is SsrfUrlSafetyResult.Allowed)

        val blockedUrls = listOf(
            "http://127.0.0.1/admin",
            "http://10.0.0.1/secret",
            "http://172.16.5.4/",
            "http://192.168.1.1/",
            "http://169.254.169.254/latest/meta-data/",
            "http://100.64.0.1/",
            "http://0.0.0.0/",
            "http://224.0.0.1/",
            "http://[::1]/",
            "http://[fe80::1]/",
            "http://[fc00::1]/",
            "http://[::ffff:192.168.1.1]/",
            "http://localhost/",
            "http://foo.local/",
            "http://printer.internal/",
            "http://example.com:notaport/"
        )
        for (url in blockedUrls) {
            assertTrue("应拦截 $url", guard.validate(url) is SsrfUrlSafetyResult.Blocked)
        }
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("file:///etc/passwd")))
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("javascript:alert(1)")))
        assertEquals(SsrfBlockReason.UNSUPPORTED_SCHEME, blockedReason(guard.validate("ftp://example.com/a")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("https://user:pass@example.com/")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("   ")))
        assertEquals(SsrfBlockReason.INVALID_URL, blockedReason(guard.validate("example.com/no-scheme")))

        val mixed = guardWith { listOf(publicIp(), ip(10, 1, 2, 3)) }
        assertEquals(SsrfBlockReason.BLOCKED_HOST, blockedReason(mixed.validate("https://mixed.example.com/")))
        val failingDns = guardWith { throw UnknownHostException("no such host") }
        assertEquals(SsrfBlockReason.DNS_FAILURE, blockedReason(failingDns.validate("https://nx.example.com/")))
        val emptyDns = guardWith { emptyList() }
        assertEquals(SsrfBlockReason.DNS_FAILURE, blockedReason(emptyDns.validate("https://empty.example.com/")))

        var resolverCalls = 0
        val syntaxGuard = guardWith {
            resolverCalls += 1
            listOf(publicIp())
        }
        assertTrue(syntaxGuard.validateSyntax("https://example.com/ok") is SsrfUrlSafetyResult.Allowed)
        assertEquals("validateSyntax 不应发起 DNS 解析", 0, resolverCalls)
    }

    @Test
    fun articleUrlsCleanTrackingCredentialsAndRelativePaths() {
        assertEquals(
            "https://example.com/a/b.png?id=7",
            ArticleUrls.cleanHttpUrl("https://example.com/post", "/a/b.png?utm_source=x&id=7#frag")
        )
        assertEquals(
            "https://cdn.example.com/a/b.png?id=7",
            ArticleUrls.cleanHttpUrl("https://example.com/", "https://cdn.example.com/a/b.png?utm_source=x&id=7#frag")
        )
        assertEquals(
            "https://img.example.net/a.png",
            ArticleUrls.cleanHttpUrl("https://example.com/", "//img.example.net/a.png")
        )
        assertNull(ArticleUrls.cleanHttpUrl("https://example.com/", "javascript:alert(1)"))
        assertNull(ArticleUrls.cleanHttpUrl("https://example.com/", "data:image/png;base64,AAAA"))
        assertNull(ArticleUrls.cleanHttpUrl("https://example.com/", "http://127.0.0.1/x.png"))
        assertNull(ArticleUrls.cleanHttpUrl("https://example.com/", "http://[::1]/x.png"))
        assertNull(ArticleUrls.cleanHttpUrl("https://example.com/", "https://user:pass@example.com/x"))
        assertTrue(ArticleUrls.isTrackingPixelUrl("https://example.com/pixel.gif"))
        assertTrue(ArticleUrls.isTrackingPixelUrl("https://www.facebook.com/tr?id=1"))
        assertFalse(ArticleUrls.isTrackingPixelUrl("https://cdn.example.com/images/photo.jpg"))
    }

    // ------------------------------------------------------------------
    // 7. 服务层：重定向 / GBK 字符集 / 5 MB 上限 / 原子落盘
    // ------------------------------------------------------------------

    @Test
    fun serviceFetchesHtmlWithRedirectGbkCharsetAndSavesAtomically() {
        val gbkHtml = """
            <!doctype html>
            <html><head>
              <meta charset="gbk">
              <title>中文标题 - 测试站点</title>
              <meta property="og:site_name" content="测试站点">
            </head><body>
              <article>
                <h1>中文标题</h1>
                <p>${"这是一段使用 GBK 编码的中文正文，用于验证字符集解码。".repeat(4)}</p>
              </article>
            </body></html>
        """.trimIndent()
        val started = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path?.substringBefore('?')) {
                    "/start" -> MockResponse()
                        .setResponseCode(302)
                        .setHeader("Location", "/final")
                    "/final" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "text/html; charset=GBK")
                        .setBody(Buffer().write(gbkHtml.toByteArray(Charset.forName("GBK"))))
                    "/meta-gbk" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "text/html")
                        .setBody(Buffer().write(gbkHtml.toByteArray(Charset.forName("GBK"))))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        })
        val outputDir = tempFolder.newFolder("clip-redirect")
        val service = WebClipperService(guard = localGuard())

        val result = service.fetchAndClip(
            url = started.url("/start").toString(),
            outputDirectory = outputDir,
            downloadImagesOffline = false,
            savedAtEpochMillis = fixedEpochMillis,
            zoneId = "Asia/Shanghai"
        )
        val success = successOf(result)
        assertEquals("中文标题", success.article.title)
        assertEquals("测试站点", success.article.site)
        assertEquals(started.url("/final").toString(), success.article.sourceUrl)
        assertEquals(WebClipSource.NETWORK_FETCH, success.article.source)
        assertTrue(success.article.markdownBody.contains("这是一段使用 GBK 编码的中文正文"))
        val saved = success.savedFile
        assertNotNull(saved)
        assertTrue(saved!!.isFile)
        assertEquals(outputDir, saved.parentFile)
        assertEquals("中文标题.md", saved.name)
        assertEquals(success.article.toMarkdown(), saved.readText(Charsets.UTF_8))
        assertTrue(saved.readText(Charsets.UTF_8).contains("title: \"中文标题\""))
        assertTrue("落盘后不应残留临时文件", outputDir.listFiles()!!.none { it.name.endsWith(".tmp") })

        // 再次保存应原子覆盖原文件（REPLACE_EXISTING），不产生第二个文件。
        val second = successOf(
            service.fetchAndClip(
                url = started.url("/final").toString(),
                outputDirectory = outputDir,
                downloadImagesOffline = false,
                savedAtEpochMillis = fixedEpochMillis,
                zoneId = "Asia/Shanghai"
            )
        )
        assertEquals(1, outputDir.listFiles()!!.count { it.name.endsWith(".md") })
        assertEquals(second.article.toMarkdown(), saved.readText(Charsets.UTF_8))

        // 没有 HTTP charset 时，应能从 <meta charset="gbk"> 嗅探并正确解码。
        val metaSniff = successOf(
            service.fetchAndClip(
                url = started.url("/meta-gbk").toString(),
                downloadImagesOffline = false,
                savedAtEpochMillis = fixedEpochMillis,
                zoneId = "Asia/Shanghai"
            )
        )
        assertEquals("中文标题", metaSniff.article.title)
        assertTrue(metaSniff.article.markdownBody.contains("这是一段使用 GBK 编码的中文正文"))
    }

    @Test
    fun serviceReadsHtmlFromWebViewWithoutFetchingPageAndDownloadsImagesOffline() {
        val png = pngBytes()
        val requestPaths = java.util.Collections.synchronizedList(ArrayList<String>())
        val started = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path?.substringBefore('?').orEmpty()
                requestPaths.add(path)
                return when (path) {
                    "/img.png" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "image/png")
                        .setBody(Buffer().write(png))
                    "/missing.png" -> MockResponse().setResponseCode(404)
                    else -> MockResponse().setResponseCode(500)
                }
            }
        })
        val baseUrl = "http://site.example.com:${started.port}/spa/1"
        val html = """
            <!doctype html>
            <html><head>
              <title>WebView 文章</title>
              <meta property="og:site_name" content="单页站点">
            </head><body>
              <article>
                <h1>WebView 文章</h1>
                <p>${"这是由 MochiBrowserSheet 渲染后取回的 DOM 正文内容。".repeat(4)}</p>
                <p><img src="/img.png" alt="示意图"></p>
                <p><img src="/missing.png" alt="失效图"></p>
              </article>
            </body></html>
        """.trimIndent()
        val outputDir = tempFolder.newFolder("clip-webview")
        val service = WebClipperService(guard = localGuard())

        val result = service.clipHtml(
            html = html,
            url = baseUrl,
            outputDirectory = outputDir,
            downloadImagesOffline = true,
            savedAtEpochMillis = fixedEpochMillis,
            zoneId = "Asia/Shanghai"
        )
        val success = successOf(result)
        assertEquals("WebView 文章", success.article.title)
        assertEquals("单页站点", success.article.site)
        assertEquals(WebClipSource.WEBVIEW_HTML, success.article.source)
        assertEquals(baseUrl, success.article.sourceUrl)
        assertTrue("WebView HTML 模式不应再联网拉取 HTML 页面：$requestPaths", requestPaths.none { it == "/spa/1" })
        assertTrue(requestPaths.contains("/img.png"))
        assertTrue(requestPaths.contains("/missing.png"))

        assertEquals(1, success.savedAssets.size)
        val asset = success.savedAssets.first()
        assertEquals("assets/WebView 文章-01.png", asset.relativePath)
        assertEquals("image/png", asset.mediaType)
        assertTrue(asset.file.isFile)
        assertTrue(asset.file.readBytes().contentEquals(png))
        val imagePng = success.article.images.first { it.url.endsWith("/img.png") }
        assertEquals("assets/WebView 文章-01.png", imagePng.localAssetPath)
        assertEquals("assets/WebView 文章-01.png", success.article.heroLocalAssetPath())

        val savedText = success.savedFile!!.readText(Charsets.UTF_8)
        assertTrue("离线图片链接应改写为相对路径（含空格用尖括号包裹）：\n$savedText", savedText.contains("![示意图](<assets/WebView 文章-01.png>)"))
        assertTrue("下载失败的图片保留原绝对链接：\n$savedText", savedText.contains("![失效图](${baseUrl.substringBeforeLast("/spa/1")}/missing.png)"))
        assertTrue(success.warnings.any { it.contains("missing.png") && it.contains("未离线化") })
        assertTrue(outputDir.listFiles()!!.none { it.name.endsWith(".tmp") })
        assertTrue(File(outputDir, "assets").listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test
    fun serviceEnforcesResponseLimitContentTypeHttpErrorsAndSsrfRedirects() {
        assertEquals(5 * 1024 * 1024, WebClipLimits.MAX_RESPONSE_BYTES)
        val bigHtml = "<html><body><article><p>" + "字".repeat(4096) + "</p></article></body></html>"
        val started = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path?.substringBefore('?') ?: ""
                return when {
                    path == "/big" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "text/html; charset=utf-8")
                        .setBody(bigHtml)
                    path == "/pdf" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "application/pdf")
                        .setBody("%PDF-1.4")
                    path == "/not-found" -> MockResponse()
                        .setResponseCode(404)
                        .setBody("missing")
                    path == "/empty" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "text/html")
                        .setBody("")
                    path == "/jump-internal" -> MockResponse()
                        .setResponseCode(302)
                        .setHeader("Location", "http://169.254.169.254/latest/meta-data/")
                    path == "/loop-a" -> MockResponse()
                        .setResponseCode(302)
                        .setHeader("Location", "/loop-b")
                    path == "/loop-b" -> MockResponse()
                        .setResponseCode(302)
                        .setHeader("Location", "/loop-a")
                    path.startsWith("/hop/") -> {
                        val index = path.removePrefix("/hop/").toIntOrNull() ?: 0
                        MockResponse()
                            .setResponseCode(302)
                            .setHeader("Location", "/hop/${index + 1}")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        })
        val service = WebClipperService(guard = localGuard(), maxResponseBytes = 1024)

        val tooLarge = failureOf(service.fetchAndClip(started.url("/big").toString()))
        assertEquals(WebClipFailureReason.RESPONSE_TOO_LARGE, tooLarge.reason)

        val notHtml = failureOf(service.fetchAndClip(started.url("/pdf").toString()))
        assertEquals(WebClipFailureReason.UNSUPPORTED_CONTENT_TYPE, notHtml.reason)

        val notFound = failureOf(service.fetchAndClip(started.url("/not-found").toString()))
        assertEquals(WebClipFailureReason.HTTP_ERROR, notFound.reason)
        assertEquals(404, notFound.httpStatus)

        val empty = failureOf(service.fetchAndClip(started.url("/empty").toString()))
        assertEquals(WebClipFailureReason.EMPTY_BODY, empty.reason)

        val blockedRedirect = failureOf(service.fetchAndClip(started.url("/jump-internal").toString()))
        assertEquals(WebClipFailureReason.BLOCKED_HOST, blockedRedirect.reason)

        val loop = failureOf(service.fetchAndClip(started.url("/loop-a").toString()))
        assertEquals(WebClipFailureReason.INVALID_REDIRECT, loop.reason)

        val tooManyRedirects = failureOf(service.fetchAndClip(started.url("/hop/0").toString()))
        assertEquals(WebClipFailureReason.TOO_MANY_REDIRECTS, tooManyRedirects.reason)

        val directBlocked = failureOf(service.fetchAndClip("http://10.0.0.1/secret"))
        assertEquals(WebClipFailureReason.BLOCKED_HOST, directBlocked.reason)

        // WebView HTML 模式同样做静态内网拦截（不发起任何网络请求）
        val webViewBlocked = failureOf(service.clipHtml("<html><body>hi</body></html>", "http://10.0.0.1/admin"))
        assertEquals(WebClipFailureReason.BLOCKED_HOST, webViewBlocked.reason)
    }

    @Test
    fun serviceSkipsImageWhoseHostResolvesToPrivateAddressAndRecordsWarning() {
        val png = pngBytes()
        val started = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path?.substringBefore('?').orEmpty()
                return if (path == "/ok.png") {
                    MockResponse().setResponseCode(200).setHeader("Content-Type", "image/png").setBody(Buffer().write(png))
                } else {
                    MockResponse().setResponseCode(404)
                }
            }
        })
        // 把 internal.example.com 解析到内网地址：提取器语法层放行，服务层下载图片时必须被 SSRF 拦截。
        val guard = SsrfGuard.forLocalTest { host ->
            when (host) {
                "localhost", "127.0.0.1", "site.example.com", "images.example.com" ->
                    InetAddress.getAllByName("127.0.0.1").toList()
                "internal.example.com" -> listOf(ip(10, 1, 2, 3))
                else -> listOf(publicIp())
            }
        }
        val fakeSiteBase = "http://site.example.com:${started.port}"
        val html = """
            <html><head><title>图片 SSRF 测试</title></head>
            <body><article>
              <h1>图片 SSRF 测试</h1>
              <p>${"这一段正文足够长，用来确保文章提取成功并进入离线图片下载流程。".repeat(3)}</p>
              <p><img src="http://internal.example.com/secret.png" alt="内网图"></p>
              <p><img src="http://images.example.com:${started.port}/ok.png" alt="正常图"></p>
            </article></body></html>
        """.trimIndent()
        val outputDir = tempFolder.newFolder("clip-image-ssrf")
        val service = WebClipperService(guard = guard)
        val success = successOf(
            service.clipHtml(
                html = html,
                url = "$fakeSiteBase/article",
                outputDirectory = outputDir,
                downloadImagesOffline = true,
                savedAtEpochMillis = fixedEpochMillis,
                zoneId = "Asia/Shanghai"
            )
        )
        assertEquals(1, success.savedAssets.size)
        assertTrue(success.savedAssets.first().sourceUrl.endsWith("/ok.png"))
        assertTrue(success.warnings.any { it.contains("internal.example.com") && it.contains("未离线化") })
        val savedText = success.savedFile!!.readText(Charsets.UTF_8)
        assertTrue("被拦截的内网图片保留原链接但不下载：\n$savedText", savedText.contains("![内网图](http://internal.example.com/secret.png)"))
        assertTrue(savedText.contains("assets/图片 SSRF 测试-01.png"))
        assertEquals("内网图片不应产生任何本地资产文件", 1, File(outputDir, "assets").listFiles()!!.size)
    }
}
