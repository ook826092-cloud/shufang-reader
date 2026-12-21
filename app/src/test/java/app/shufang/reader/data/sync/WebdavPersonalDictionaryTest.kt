package app.shufang.reader.data.sync

import app.shufang.reader.data.local.entity.PersonalDictionaryEntryEntity
import app.shufang.reader.domain.model.WebdavConfig
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class WebdavPersonalDictionaryTest {
    private val definition = PersonalDictionaryEntryEntity("run", "Run", "move quickly", 20, false)
    private val deletion = definition.copy(definition = "", deleted = true)

    @Test
    fun independentFileRetainsDeletionAcrossConflictAndLegacyStateWrites() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val config = WebdavConfig(serverUrl = server.url("/").toString())
            server.enqueue(MockResponse.Builder().body(personalDictionaryPayload(listOf(definition))).setHeader("ETag", "\"v1\"").build())
            server.enqueue(MockResponse.Builder().code(412).build())
            server.enqueue(MockResponse.Builder().body(personalDictionaryPayload(listOf(deletion))).setHeader("ETag", "\"v2\"").build())
            val merged = WebdavClient().syncPersonalDictionary(config, "test", listOf(deletion))
            assertEquals(listOf(deletion), merged.entries)
            assertEquals(syncJsonFingerprint(personalDictionaryPayload(listOf(deletion))), merged.fingerprint)
            assertEquals(3, server.requestCount)
            assertEquals("GET", server.takeRequest().method)
            val upload = server.takeRequest()
            assertEquals("PUT", upload.method)
            assertEquals("\"v1\"", upload.headers["If-Match"])
            assertEquals("${config.syncPath}/$PERSONAL_DICTIONARY_WEBDAV_PATH", upload.target.trimStart('/'))
            assertEquals(personalDictionaryPayload(listOf(deletion)), upload.body!!.utf8())
            assertEquals("GET", server.takeRequest().method)
        }
    }
}
