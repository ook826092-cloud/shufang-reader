package app.shufang.reader.data.sync

import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression coverage for the WebDAV connection probe.
 *
 * The original implementation verified the server with `GET` on the collection and treated a 404
 * as "server not found". Real WebDAV servers answer GET on a collection with 404 (Nextcloud's
 * `/remote.php/dav/`) or 5xx even though PROPFIND works fine, which made valid configurations
 * report "connection failed".
 */
class WebdavClientProbeTest {

    @Test
    fun `collection that rejects GET is reachable through PROPFIND`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.method == "GET") {
                    MockResponse.Builder().code(404).body("File not found").build()
                } else {
                    MockResponse.Builder().code(207).body(MULTISTATUS).build()
                }
        }
        server.start()
        try {
            val result = WebdavClient().probeCollection(server.url("/dav/").toString(), "user", "secret")

            assertEquals(207, result.statusCode)
            // Exactly one request: the probe must never fall back to GET.
            assertEquals(1, server.requestCount)
            val request = server.takeRequest()
            assertEquals("PROPFIND", request.method)
            assertEquals("0", request.headers["Depth"])
            assertTrue(request.headers["Authorization"].orEmpty().startsWith("Basic "))
        } finally {
            server.close()
        }
    }

    @Test
    fun `plain 200 response is accepted`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(200).build())
        server.start()
        try {
            assertEquals(
                200,
                WebdavClient().probeCollection(server.url("/dav/").toString(), "user", "secret").statusCode
            )
        } finally {
            server.close()
        }
    }

    @Test
    fun `address without trailing slash is retried once with the slash`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.target == "/dav/") {
                    MockResponse.Builder().code(207).body(MULTISTATUS).build()
                } else {
                    MockResponse.Builder().code(404).build()
                }
        }
        server.start()
        try {
            val result = WebdavClient().probeCollection(server.url("/dav").toString(), "user", "secret")

            assertEquals(207, result.statusCode)
            assertEquals(2, server.requestCount)
            assertEquals("/dav", server.takeRequest().target)
            assertEquals("/dav/", server.takeRequest().target)
        } finally {
            server.close()
        }
    }

    @Test
    fun `status codes are reported to the caller`() = runTest {
        // Trailing slash keeps the probe from retrying, so every case is a single request.
        val expected = listOf(401, 403, 404, 405, 500, 501)
        for (code in expected) {
            val server = MockWebServer()
            server.enqueue(MockResponse.Builder().code(code).build())
            server.start()
            try {
                assertEquals(
                    code,
                    WebdavClient().probeCollection(server.url("/dav/").toString(), "user", "secret").statusCode
                )
            } finally {
                server.close()
            }
        }
    }

    @Test
    fun `same origin redirects preserve PROPFIND depth and authorization`() = runTest {
        for (code in listOf(301, 302, 303, 307, 308)) {
            val server = MockWebServer()
            server.enqueue(MockResponse.Builder().code(code).setHeader("Location", "/dav/final/").build())
            server.enqueue(MockResponse.Builder().code(207).body(MULTISTATUS).build())
            server.start()
            try {
                val result = WebdavClient().probeCollection(
                    server.url("/dav/start/").toString(),
                    "user",
                    "secret"
                )

                assertEquals(207, result.statusCode)
                assertTrue(result.redirected)
                assertEquals(1, result.redirectCount)
                val first = server.takeRequest()
                val redirected = server.takeRequest()
                assertEquals("PROPFIND", first.method)
                assertEquals("PROPFIND", redirected.method)
                assertEquals("0", redirected.headers["Depth"])
                assertEquals(first.headers["Authorization"], redirected.headers["Authorization"])
            } finally {
                server.close()
            }
        }
    }

    @Test
    fun `cross host redirect is rejected without forwarding credentials`() = runTest {
        val target = MockWebServer()
        val origin = MockWebServer()
        target.start()
        origin.enqueue(
            MockResponse.Builder().code(302).setHeader("Location", target.url("/login").toString()).build()
        )
        origin.start()
        try {
            val error = captureWebdavException {
                WebdavClient().probeCollection(origin.url("/dav/").toString(), "user", "secret")
            }

            assertNotNull(error)
            assertEquals(WebdavErrorKind.REDIRECT, error!!.kind)
            assertEquals(target.hostName, error.finalUrl?.let(WebdavUrl::host))
            assertEquals(0, target.requestCount)
        } finally {
            origin.close()
            target.close()
        }
    }

    @Test
    fun `redirect without location is reported clearly`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(302).build())
        server.start()
        try {
            val error = captureWebdavException {
                WebdavClient().probeCollection(server.url("/dav/").toString(), "user", "secret")
            }

            assertEquals(WebdavErrorKind.REDIRECT, error!!.kind)
            assertTrue(error.message.orEmpty().contains("Location"))
        } finally {
            server.close()
        }
    }

    @Test
    fun `redirect loop is reported clearly`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(302).setHeader("Location", "/dav/b/").build())
        server.enqueue(MockResponse.Builder().code(302).setHeader("Location", "/dav/a/").build())
        server.start()
        try {
            val error = captureWebdavException {
                WebdavClient().probeCollection(server.url("/dav/a/").toString(), "user", "secret")
            }

            assertEquals(WebdavErrorKind.REDIRECT, error!!.kind)
            assertTrue(error.message.orEmpty().contains("loop"))
        } finally {
            server.close()
        }
    }

    @Test
    fun `redirect chain stops after the configured limit`() = runTest {
        val server = MockWebServer()
        repeat(4) { index ->
            server.enqueue(
                MockResponse.Builder().code(307).setHeader("Location", "/dav/${index + 1}/").build()
            )
        }
        server.start()
        try {
            val error = captureWebdavException {
                WebdavClient().probeCollection(server.url("/dav/0/").toString(), "user", "secret")
            }

            assertEquals(WebdavErrorKind.REDIRECT, error!!.kind)
            assertEquals(3, error.redirectCount)
            assertTrue(error.message.orEmpty().contains("limit"))
            assertEquals(4, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test
    fun `probe retries without xml body when gateway rejects it`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(415).build())
        server.enqueue(MockResponse.Builder().code(207).body(MULTISTATUS).build())
        server.start()
        try {
            val result = WebdavClient().probeCollection(server.url("/dav/").toString(), "user", "secret")

            assertEquals(207, result.statusCode)
            val withBody = server.takeRequest()
            val withoutBody = server.takeRequest()
            assertTrue(withBody.bodySize > 0)
            assertEquals(0L, withoutBody.bodySize)
            assertEquals("PROPFIND", withoutBody.method)
            assertEquals("0", withoutBody.headers["Depth"])
        } finally {
            server.close()
        }
    }

    @Test
    fun `html login page is marked as a non DAV response`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse.Builder().code(200).setHeader("Content-Type", "text/html").body("<html><body><form>Sign in</form></body></html>").build()
        )
        server.start()
        try {
            val result = WebdavClient().probeCollection(server.url("/dav/").toString(), "user", "secret")

            assertEquals(200, result.statusCode)
            assertTrue(result.htmlResponse)
            assertFalse(result.responseSummary.isNullOrBlank())
        } finally {
            server.close()
        }
    }

    @Test
    fun `transport failure becomes a classified WebdavException`() = runTest {
        val server = MockWebServer()
        server.start()
        val url = server.url("/dav/").toString()
        server.close()

        val error = captureWebdavException { WebdavClient().probeCollection(url, "user", "secret") }

        assertNotNull(error)
        assertEquals(WebdavErrorKind.NETWORK, error!!.kind)
        assertEquals(null, error.statusCode)
    }

    @Test
    fun `malformed address is reported as an invalid url`() = runTest {
        val error = captureWebdavException {
            WebdavClient().probeCollection("dav.example.com/dav", "user", "secret")
        }

        assertNotNull(error)
        assertEquals(WebdavErrorKind.INVALID_URL, error!!.kind)
    }

    @Test
    fun `createDirectory keeps the status code when the server rejects it`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(403).body("Forbidden").build())
        server.start()
        try {
            val error = captureWebdavException {
                WebdavClient().createDirectory(server.url("/dav/Books").toString(), "user", "secret")
            }

            assertNotNull(error)
            assertEquals(403, error!!.statusCode)
            assertEquals(WebdavErrorKind.FORBIDDEN, error.kind)
        } finally {
            server.close()
        }
    }

    @Test
    fun `createDirectory treats an existing collection as success`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(405).build())
        server.start()
        try {
            WebdavClient().createDirectory(server.url("/dav/Books").toString(), "user", "secret")
        } finally {
            server.close()
        }
    }

    @Test
    fun `createDirectory reports a missing parent collection as a conflict`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(409).build())
        server.start()
        try {
            val error = captureWebdavException {
                WebdavClient().createDirectory(server.url("/dav/Books").toString(), "user", "secret")
            }

            assertNotNull(error)
            assertEquals(409, error!!.statusCode)
            assertEquals(WebdavErrorKind.CONFLICT, error.kind)
        } finally {
            server.close()
        }
    }

    @Test
    fun `listDirectory keeps the status code when PROPFIND fails`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(409).build())
        server.start()
        try {
            val error = captureWebdavException {
                WebdavClient().listDirectory(server.url("/dav/Assets").toString(), "user", "secret")
            }

            assertNotNull(error)
            assertEquals(409, error!!.statusCode)
        } finally {
            server.close()
        }
    }

    private suspend fun captureWebdavException(
        block: suspend () -> Unit
    ): WebdavException? = try {
        block()
        null
    } catch (error: WebdavException) {
        error
    }

    private companion object {
        const val MULTISTATUS = """<?xml version="1.0" encoding="utf-8"?>
<D:multistatus xmlns:D="DAV:">
  <D:response>
    <D:href>/dav/</D:href>
    <D:propstat>
      <D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop>
      <D:status>HTTP/1.1 200 OK</D:status>
    </D:propstat>
  </D:response>
</D:multistatus>"""
    }
}
