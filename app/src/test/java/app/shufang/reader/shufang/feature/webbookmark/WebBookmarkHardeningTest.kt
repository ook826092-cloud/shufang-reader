package app.shufang.reader.shufang.feature.webbookmark

import app.shufang.reader.shufang.feature.webclipper.WebClipFailureReason
import app.shufang.reader.shufang.feature.webclipper.WebClipResult
import app.shufang.reader.shufang.feature.webclipper.WebClipperService
import app.shufang.reader.shufang.net.HostAddressResolver
import app.shufang.reader.shufang.net.SsrfGuard
import app.shufang.reader.shufang.net.SsrfRedirectInterceptor
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebBookmarkHardeningTest {
    @Rule @JvmField val tempFolder = TemporaryFolder()
    private var server: MockWebServer? = null

    @After
    fun tearDown() {
        server?.let { runCatching { it.close() } }
        server = null
    }

    private fun startServer(dispatcher: Dispatcher? = null): MockWebServer {
        val started = MockWebServer()
        if (dispatcher != null) started.dispatcher = dispatcher
        started.start()
        server = started
        return started
    }

    private fun localGuard(): SsrfGuard = SsrfGuard.forLocalTest { host ->
        if (host == "localhost" || host == "127.0.0.1") {
            InetAddress.getAllByName("127.0.0.1").toList()
        } else {
            listOf(InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34)))
        }
    }

    private fun mediaDnsFailureGuard(): SsrfGuard = SsrfGuard(
        HostAddressResolver { host ->
            if (host == "localhost" || host == "127.0.0.1") {
                InetAddress.getAllByName("127.0.0.1").toList()
            } else {
                throw UnknownHostException(host)
            }
        },
        true
    )

    @Test
    fun redirectInterceptorBlocksPrivateHopAndAllowsValidHop() {
        val guard = localGuard()
        val server = startServer()
        server.enqueue(
            MockResponse.Builder().code(302)
                .setHeader("Location", "http://169.254.169.254/latest/meta-data/").build()
        )
        val client = OkHttpClient.Builder()
            .dns(Dns { guard.resolveForConnection(it) })
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(SsrfRedirectInterceptor(guard))
            .build()
        try {
            client.newCall(Request.Builder().url(server.url("/evil")).build()).execute().close()
            fail("redirect to link-local must be blocked")
        } catch (_: IOException) {
            // expected
        }
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse.Builder().code(302).setHeader("Location", "/next").build())
        server.enqueue(MockResponse.Builder().code(200).body("ok").build())
        val response = client.newCall(Request.Builder().url(server.url("/start")).build()).execute()
        response.use {
            assertEquals(200, it.code)
            assertEquals("ok", it.body?.string())
        }
        assertEquals(3, server.requestCount)
    }

    @Test
    fun mediaDnsFailureIsDroppedBeforeCoilCanSeeIt() {
        val server = startServer()
        val html = """
            <html><head>
              <meta property="og:title" content="DNS 失败">
              <meta property="og:image" content="https://cdn.invalid/img.png">
              <link rel="icon" href="https://cdn.invalid/favicon.ico">
            </head><body>正文</body></html>
        """.trimIndent()
        server.enqueue(
            MockResponse.Builder().code(200).setHeader("Content-Type", "text/html; charset=utf-8").body(html).build()
        )
        val fetcher = OpenGraphFetcher(guard = mediaDnsFailureGuard())
        val result = fetcher.fetch(server.url("/page").toString())
        assertTrue(result is OpenGraphFetchResult.Success)
        val preview = (result as OpenGraphFetchResult.Success).preview
        assertNull(preview.imageUrl)
        assertNull(preview.faviconUrl)
    }

    @Test
    fun redirectTimeoutIsCumulativeAcrossHops() {
        val server = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                Thread.sleep(HOP_DELAY_MS)
                val index = request.target.orEmpty().removePrefix("/r").toIntOrNull() ?: 0
                return MockResponse.Builder().code(302).setHeader("Location", "/r${index + 1}").build()
            }
        })
        val started = System.nanoTime()
        val result = OpenGraphFetcher(guard = localGuard(), callTimeoutSeconds = 1L)
            .fetch(server.url("/r0").toString())
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        assertTrue("expected timeout failure, got $result", result is OpenGraphFetchResult.Failure)
        assertEquals(OpenGraphFailureReason.TIMEOUT, (result as OpenGraphFetchResult.Failure).reason)
        assertTrue("total timeout must stay near 1s, was ${elapsedMs}ms", elapsedMs < 2500L)
    }

    @Test
    fun webClipRedirectTimeoutIsCumulativeAcrossHops() {
        val server = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                Thread.sleep(HOP_DELAY_MS)
                return MockResponse.Builder().code(302).setHeader("Location", "/again").build()
            }
        })
        val started = System.nanoTime()
        val result = WebClipperService(guard = localGuard(), callTimeoutSeconds = 1L)
            .fetchAndClip(server.url("/start").toString(), outputDirectory = tempFolder.newFolder("clip"))
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        assertTrue("expected timeout failure, got $result", result is WebClipResult.Failure)
        assertEquals(WebClipFailureReason.TIMEOUT, (result as WebClipResult.Failure).reason)
        assertTrue("total timeout must stay near 1s, was ${elapsedMs}ms", elapsedMs < 2500L)
    }

    @Test
    fun cancellingFetchAsyncCancelsTheBlockingOkHttpCall() = runBlocking {
        val release = CountDownLatch(1)
        val server = startServer(object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                release.await(10, TimeUnit.SECONDS)
                return MockResponse.Builder().code(200).body("late").build()
            }
        })
        val fetcher = OpenGraphFetcher(guard = localGuard(), callTimeoutSeconds = 30L)
        val started = System.nanoTime()
        try {
            val job = launch(Dispatchers.Default) { fetcher.fetchAsync(server.url("/slow").toString()) }
            delay(200)
            job.cancelAndJoin()
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            assertTrue("cancel must interrupt the blocking call quickly, took ${elapsedMs}ms", elapsedMs < 2000L)
        } finally {
            release.countDown()
        }
    }

    @Test
    fun clipInFlightGuardRejectsDuplicateRequestsUntilReleased() {
        val guard = ClipInFlightGuard()
        assertTrue(guard.tryAcquire("id:1"))
        assertTrue(!guard.tryAcquire("id:1"))
        assertTrue(guard.tryAcquire("id:2"))
        guard.release("id:1")
        assertTrue(guard.tryAcquire("id:1"))
    }

    private companion object {
        const val HOP_DELAY_MS = 700L
    }
}
