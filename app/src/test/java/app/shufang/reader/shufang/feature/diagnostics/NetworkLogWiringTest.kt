package app.shufang.reader.shufang.feature.diagnostics

import android.app.Application
import android.content.Context
import androidx.room.Room
import app.shufang.reader.data.github.GitHubContributorsClient
import app.shufang.reader.data.local.database.AppDatabase
import app.shufang.reader.data.remote.RemoteHttp
import app.shufang.reader.data.sync.WebdavClient
import app.shufang.reader.dictionary.DictionaryRepository
import app.shufang.reader.shufang.feature.webbookmark.OpenGraphFetcher
import app.shufang.reader.shufang.feature.webbookmark.WebBookmarkImageLoader
import app.shufang.reader.shufang.feature.webclipper.WebClipperService
import app.shufang.reader.shufang.net.SsrfGuard
import app.shufang.reader.translation.TranslationHttpClient
import app.shufang.reader.tts.ExternalTtsHttpClient
import app.shufang.reader.tts.ExternalTtsTokenStore
import app.shufang.reader.ui.reader.MarkdownExternalImageFetcher
import app.shufang.reader.ui.reader.MarkdownExternalSvgFetcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Verifies the request-log interceptor is attached to every production OkHttp client and records traffic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NetworkLogWiringTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        ShufangLogCenter.resetForTests()
        ShufangLogCenter.getOrInit(context, "test")
    }

    @After
    fun tearDown() {
        ShufangLogCenter.peek()?.setEnabled(false)
        ShufangLogCenter.peek()?.clearAll()
        ShufangLogCenter.resetForTests()
    }

    @Test
    fun allProductionOkHttpClientsCarryTheNetworkLogInterceptor() {
        val expected = ShufangLogCenter.peek()!!.networkInterceptor
        val missing = mutableListOf<String>()
        fun assertAttached(name: String, client: OkHttpClient) {
            if (client.interceptors.none { it === expected }) missing += name
        }

        assertAttached("WebdavClient", privateClient(WebdavClient()))
        assertAttached("GitHubContributorsClient", privateClient(GitHubContributorsClient()))
        assertAttached("TranslationHttpClient", privateClient(TranslationHttpClient()))
        assertAttached("OpenGraphFetcher", privateClient(OpenGraphFetcher(SsrfGuard())))
        assertAttached("WebClipperService", privateClient(WebClipperService(SsrfGuard())))
        assertAttached("ExternalTtsHttpClient", privateClient(ExternalTtsHttpClient(ExternalTtsTokenStore(context))))
        assertAttached("RemoteHttp.baseClient", RemoteHttp.buildBaseClient())
        assertAttached("WebBookmarkImageLoader", WebBookmarkImageLoader.guardedClient(SsrfGuard()))
        assertAttached("MarkdownExternalSvgFetcher", MarkdownExternalSvgFetcher.buildClient())
        assertAttached("MarkdownExternalImageFetcher", MarkdownExternalImageFetcher.buildClient())

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = DictionaryRepository(context, db.personalDictionaryDao())
            assertAttached("DictionaryRepository", privateClient(repository))
        } finally {
            db.close()
        }
        assertTrue("missing NetworkLogInterceptor on: $missing", missing.isEmpty())
    }

    @Test
    fun enabledLogCenterRecordsRequestsFromAttachedClients() {
        val controller = ShufangLogCenter.peek()!!
        controller.setEnabled(true)
        controller.clearAll()
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body("ok").build())
            val client = OkHttpClient.Builder().build()
            assertTrue(ShufangLogCenter.attachNetworkInterceptor(client.newBuilder()).build().interceptors.isNotEmpty())
            val attached = ShufangLogCenter.attachNetworkInterceptor(OkHttpClient.Builder()).build()
            attached.newCall(Request.Builder().url(server.url("/wired-probe")).build()).execute().close()
            val entries = controller.engine.readAll(LogChannel.REQUEST, 20)
                .mapNotNull { RequestLogEntry.fromJsonLine(it) }
            assertTrue(
                "request log must contain the wired probe call: ${entries.map { it.path }}",
                entries.any { it.path == "/wired-probe" && it.statusCode == 200 }
            )
        } finally {
            controller.setEnabled(false)
            server.close()
        }
    }

    private fun privateClient(target: Any): OkHttpClient {
        val field = target.javaClass.getDeclaredField("client")
        field.isAccessible = true
        return field.get(target) as OkHttpClient
    }
}
