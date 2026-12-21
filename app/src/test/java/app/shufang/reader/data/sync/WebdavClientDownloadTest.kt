package app.shufang.reader.data.sync

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.security.MessageDigest

class WebdavClientDownloadTest {
    @Test
    fun downloadToFileStreamsProgressAndComputesChecksum() = runTest {
        val content = ByteArray(96 * 1024) { index -> (index % 251).toByte() }
        val server = MockWebServer()
        server.enqueue(
            MockResponse.Builder().code(200).body(Buffer().write(content)).throttleBody(8 * 1024, 1, java.util.concurrent.TimeUnit.MILLISECONDS).build()
        )
        server.start()
        val directory = Files.createTempDirectory("webdav-download-test").toFile()
        val destination = directory.resolve("book.part")
        val progress = mutableListOf<Pair<Long, Long>>()

        try {
            val result = WebdavClient().downloadToFile(
                url = server.url("/books/book.epub").toString(),
                destination = destination,
                username = "user",
                password = "password",
                expectedSize = content.size.toLong()
            ) { bytesRead, totalBytes ->
                progress += bytesRead to totalBytes
            }

            assertArrayEquals(content, destination.readBytes())
            assertEquals(content.size.toLong(), result.bytesWritten)
            assertEquals(content.size.toLong(), result.totalBytes)
            assertEquals(sha256(content), result.sha256)
            assertTrue(progress.size > 1)
            assertTrue(progress.isSortedBy { it.first })
            assertEquals(content.size.toLong() to content.size.toLong(), progress.last())
        } finally {
            server.close()
            destination.delete()
            directory.delete()
        }
    }

    @Test
    fun downloadStateClampsPercentageToValidRange() {
        assertEquals(0f, BookDownloadState.Downloading(10, 0).progress)
        assertEquals(0.5f, BookDownloadState.Downloading(50, 100).progress)
        assertEquals(1f, BookDownloadState.Downloading(150, 100).progress)
    }

    @Test
    fun moveUsesWebdavDestinationAndOverwriteHeaders() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(201).build())
        server.start()
        try {
            val source = server.url("/library/manifest.json.next").toString()
            val destination = server.url("/library/manifest.json").toString()

            WebdavClient().move(source, destination, "user", "password")

            val request = server.takeRequest()
            assertEquals("MOVE", request.method)
            assertEquals(destination, request.headers["Destination"])
            assertEquals("T", request.headers["Overwrite"])
        } finally {
            server.close()
        }
    }

    @Test
    fun conditionalUploadUsesEtagAndReturnsUpdatedEtag() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(204).setHeader("ETag", "\"v2\"").build())
        server.start()
        try {
            val result = WebdavClient().uploadConditional(
                server.url("/state-v1/state.json").toString(),
                "state".toByteArray(),
                "user",
                "password",
                "\"v1\"",
                "application/json"
            )

            val request = server.takeRequest()
            assertEquals("PUT", request.method)
            assertEquals("\"v1\"", request.headers["If-Match"])
            assertEquals(null, request.headers["If-None-Match"])
            assertEquals("\"v2\"", result)
        } finally {
            server.close()
        }
    }

    @Test
    fun firstConditionalUploadRequiresMissingRemoteResource() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(201).build())
        server.start()
        try {
            WebdavClient().uploadConditional(
                server.url("/state-v1/state.json").toString(),
                ByteArray(0),
                "user",
                "password",
                etag = null
            )

            assertEquals("*", server.takeRequest().headers["If-None-Match"])
        } finally {
            server.close()
        }
    }

    @Test
    fun serviceUnavailableWithImmediateRetryHeaderIsNotReplayed() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse.Builder().code(503).setHeader("Retry-After", "0").build())
        server.enqueue(MockResponse.Builder().code(200).body("must not be requested").build())
        server.start()
        try {
            val error = runCatching {
                WebdavClient().download(
                    server.url("/books/book.epub").toString(),
                    "user",
                    "password"
                )
            }.exceptionOrNull() as WebdavException

            assertEquals(503, error.statusCode)
            assertEquals(WebdavErrorKind.SERVICE_UNAVAILABLE, error.kind)
            assertEquals(1, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test
    fun responseBodyDisconnectRemainsAClassifiedNetworkFailure() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse.Builder().code(200).body("incomplete response body").onResponseBody(SocketEffect.CloseSocket()).build()
        )
        server.start()
        try {
            val error = runCatching {
                WebdavClient().download(
                    server.url("/books/book.epub").toString(),
                    "user",
                    "password"
                )
            }.exceptionOrNull() as WebdavException

            assertEquals(WebdavErrorKind.NETWORK, error.kind)
            assertEquals(null, error.statusCode)
        } finally {
            server.close()
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
