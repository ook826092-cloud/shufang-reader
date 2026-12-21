package app.shufang.reader.data.remote

import java.io.File
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteHttpTest {

    @Test
    fun `digest response matches the RFC 2617 example`() {
        val header = HttpDigest.authorization(
            username = "Mufasa",
            password = "Circle Of Life",
            realm = "testrealm@host.com",
            nonce = "dcd98b7102dd2f0e8b11d0f600bfb0c093",
            opaque = "5ccc069c403ebaf9f0171e9517f40e41",
            qopOptions = "auth,auth-int",
            algorithm = null,
            method = "GET",
            uri = "/dir/index.html",
            nonceCount = 1,
            cnonce = "0a4f113b"
        )
        assertTrue(header, header.contains("response=\"6629fae49393a05397450978507c4ef1\""))
        assertTrue(header.contains("qop=auth"))
        assertTrue(header.contains("nc=00000001"))
    }

    @Test
    fun `basic challenge is answered for the catalog origin`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.headers["Authorization"]== null) {
                    MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Basic realm=\"opds\"").build()
                } else {
                    MockResponse.Builder().code(200).body(FEED).build()
                }
        }
        server.start()
        try {
            val source = RemoteSource("id", RemoteSourceType.OPDS, "Lib", server.url("/opds").toString(), "user")
            val page = OpdsClient().loadPage(source, "secret")
            assertEquals("Lib Feed", page.title)
            server.takeRequest()
            assertTrue(server.takeRequest().headers["Authorization"]!!.startsWith("Basic "))
        } finally {
            server.close()
        }
    }

    @Test
    fun `digest challenge is answered`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val auth = request.headers["Authorization"]
                return if (auth?.startsWith("Digest ") == true && auth.contains("username=\"user\"")) {
                    MockResponse.Builder().code(200).body(FEED).build()
                } else {
                    MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Digest realm=\"calibre\", nonce=\"abc\", qop=\"auth\", algorithm=\"MD5\"").build()
                }
            }
        }
        server.start()
        try {
            val source = RemoteSource("id", RemoteSourceType.OPDS, "Lib", server.url("/opds").toString(), "user")
            assertEquals("Lib Feed", OpdsClient().loadPage(source, "secret").title)
        } finally {
            server.close()
        }
    }

    @Test
    fun `credentials never follow a redirect to another origin`() = runTest {
        // A CDN that challenges: if credentials leaked, the authenticator would answer it.
        val other = MockWebServer()
        other.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.headers["Authorization"]== null) {
                    MockResponse.Builder().code(200).body("PK\u0003\u0004data").build()
                } else {
                    MockResponse.Builder().code(500).build()
                }
        }
        other.start()
        val catalog = MockWebServer()
        catalog.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.headers["Authorization"]== null) {
                    MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Basic realm=\"opds\"").build()
                } else {
                    MockResponse.Builder().code(302).addHeader("Location", other.url("/cdn/book.epub").toString()).build()
                }
        }
        catalog.start()
        try {
            val source = RemoteSource("id", RemoteSourceType.OPDS, "Lib", catalog.url("/opds").toString(), "user")
            val target = File.createTempFile("download", ".part")
            try {
                val result = OpdsClient().download(source, "secret", catalog.url("/get/1").toString(), target, { false }) { _, _ -> }
                assertEquals(8L, result.bytesWritten)
                // Both servers listen on localhost but on different ports, i.e. different origins.
                assertEquals(1, other.requestCount)
                assertNull(other.takeRequest().headers["Authorization"])
            } finally {
                target.delete()
            }
        } finally {
            catalog.close()
            other.close()
        }
    }

    @Test
    fun `json catalogs report opds2 as unsupported`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Type", "application/opds+json").body("{\"metadata\":{}}").build())
        server.start()
        try {
            val source = RemoteSource("id", RemoteSourceType.OPDS, "Lib", server.url("/opds").toString())
            val kind = runCatching { OpdsClient().loadPage(source, null) }.exceptionOrNull() as RemoteException
            assertEquals(RemoteErrorKind.OPDS2_UNSUPPORTED, kind.kind)
        } finally {
            server.close()
        }
    }

    private companion object {
        const val FEED = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>Lib Feed</title></feed>"""
    }
}
