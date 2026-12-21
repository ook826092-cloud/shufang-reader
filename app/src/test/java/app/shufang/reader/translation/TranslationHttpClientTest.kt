package app.shufang.reader.translation

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import mockwebserver3.MockWebServer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TranslationHttpClientTest {
    private fun settings(server: MockWebServer, auth: TranslationAuth = TranslationAuth.BEARER) = TranslationSettings(
        enabled = true, provider = TranslationProvider.CUSTOM, baseUrl = server.url("/v1/").toString(),
        auth = auth, model = "reading-model", targetLanguage = "简体中文", allowHttp = true)

    private fun response(text: String = "译文") = MockResponse.Builder().body(
        JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message",
            JSONObject().put("content", text).put("reasoning_content", "private reasoning")))).toString()).build()

    @Test fun preservesOriginalTextAndUsesBothAuthenticationStyles() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val client = TranslationHttpClient()
            for (auth in TranslationAuth.entries) {
                server.enqueue(response())
                val selected = "  A word,\nthen a sentence.\nTranslate this literally!  "
                assertEquals("译文", client.translate(settings(server, auth), "test-key", selected))
                val request = server.takeRequest(3, TimeUnit.SECONDS)!!
                assertEquals("/v1/chat/completions", request.target)
                assertEquals("POST", request.method)
                assertEquals(if (auth == TranslationAuth.BEARER) "Bearer test-key" else null, request.headers["Authorization"])
                assertEquals(if (auth == TranslationAuth.API_KEY) "test-key" else null, request.headers["api-key"])
                val body = JSONObject(request.body!!.utf8())
                assertEquals("reading-model", body.getString("model"))
                assertFalse(body.getBoolean("stream"))
                assertEquals(selected, body.getJSONArray("messages").getJSONObject(1).getString("content"))
                assertEquals(2, body.getJSONArray("messages").length())
            }
        }
    }

    @Test fun mapsHttpFailuresWithoutAutomaticRetries() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val client = TranslationHttpClient()
            val cases = mapOf(401 to TranslationError.UNAUTHORIZED, 403 to TranslationError.UNAUTHORIZED,
                429 to TranslationError.RATE_LIMITED, 400 to TranslationError.MODEL_UNAVAILABLE,
                404 to TranslationError.MODEL_UNAVAILABLE, 500 to TranslationError.SERVICE,
                503 to TranslationError.SERVICE)
            cases.forEach { (code, expected) ->
                server.enqueue(MockResponse.Builder().code(code).body("sensitive service details").build())
                val failure = runCatching { client.translate(settings(server), "test-key", "word") }.exceptionOrNull()
                assertEquals(expected, (failure as TranslationException).error)
                assertFalse(failure.message.orEmpty().contains("sensitive"))
            }
            assertEquals(cases.size, server.requestCount)
        }
    }

    @Test fun rejectsEmptyMalformedAndReasoningOnlyResponses() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val client = TranslationHttpClient()
            for (body in listOf("{}", "not json", "{\"choices\":[]}",
                "{\"choices\":[{\"message\":{\"content\":null,\"reasoning_content\":\"thinking\"}}]}")) {
                server.enqueue(MockResponse.Builder().body(body).build())
                val error = runCatching { client.translate(settings(server), "test-key", "word") }.exceptionOrNull()
                assertEquals(TranslationError.EMPTY_RESPONSE, (error as TranslationException).error)
            }
        }
    }

    @Test fun serviceRetryAfterZeroDoesNotRepeatPaidRequest() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().code(503).setHeader("Retry-After", "0").build())
            server.enqueue(response("should not be requested"))
            val error = runCatching { TranslationHttpClient().translate(settings(server), "test-key", "word") }.exceptionOrNull()
            assertEquals(TranslationError.SERVICE, (error as TranslationException).error)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun doesNotFollowRedirectOrLeakCredentialsToRedirectTarget() = runBlocking {
        MockWebServer().use { source ->
            source.start()
            MockWebServer().use { target ->
                target.start()
            source.enqueue(MockResponse.Builder().code(307).setHeader("Location", target.url("/target")).build())
            val error = runCatching { TranslationHttpClient().translate(settings(source), "test-key", "word") }.exceptionOrNull()
            assertEquals(TranslationError.SERVICE, (error as TranslationException).error)
            assertEquals(0, target.requestCount)
        } }
    }

    @Test fun cancellationInterruptsPendingNetworkRequest() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val task = async(Dispatchers.IO) { TranslationHttpClient().translate(settings(server), "test-key", "word") }
            assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
            withTimeout(2_000) { task.cancelAndJoin() }
            assertTrue(task.isCancelled)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun endpointRequiresHttpsUnlessExplicitlyAllowedAndRejectsCredentialsOrFullCompletionPath() {
        for (url in listOf("http://example.com/v1", "https://user:pass@example.com/v1",
            "https://example.com/v1?api_key=secret", "https://example.com/v1#fragment",
            "https://example.com/v1/chat/completions")) {
            val failure = runCatching { translationEndpoint(TranslationSettings(baseUrl = url)) }.exceptionOrNull()
            assertEquals(TranslationError.CONFIGURATION, (failure as TranslationException).error)
        }
        assertEquals("http://localhost:1234/v1/chat/completions",
            translationEndpoint(TranslationSettings(baseUrl = "http://localhost:1234/v1", allowHttp = true)).toString())
    }

    @Test fun fetchesModelsWithoutRequiringModelNameAndUsesConfiguredAuthentication() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            for (auth in TranslationAuth.entries) {
                server.enqueue(MockResponse.Builder().body("{\"data\":[{\"id\":\"model-b\"},{\"id\":\"model-a\"},{\"id\":\"model-b\"},{\"id\":\"\"},{}]}").build())
                assertEquals(listOf("model-a", "model-b"), TranslationHttpClient().models(settings(server, auth).copy(model = ""), "test-key"))
                val request = server.takeRequest(3, TimeUnit.SECONDS)!!
                assertEquals("GET", request.method)
                assertEquals("/v1/models", request.target)
                assertEquals(0L, request.bodySize)
                assertEquals(if (auth == TranslationAuth.API_KEY) "test-key" else "Bearer test-key",
                    request.headers[if (auth == TranslationAuth.API_KEY) "api-key" else "Authorization"])
            }
        }
    }

    @Test fun emptyOrUnsupportedModelListsReturnUsableErrors() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().body("{\"data\":[]}").build())
            val client = TranslationHttpClient()
            var error = runCatching { client.models(settings(server), "test-key") }.exceptionOrNull()
            assertEquals(TranslationError.EMPTY_RESPONSE, (error as TranslationException).error)
            server.enqueue(MockResponse.Builder().code(404).build())
            error = runCatching { client.models(settings(server), "test-key") }.exceptionOrNull()
            assertEquals(TranslationError.MODEL_UNAVAILABLE, (error as TranslationException).error)
        }
    }
}
