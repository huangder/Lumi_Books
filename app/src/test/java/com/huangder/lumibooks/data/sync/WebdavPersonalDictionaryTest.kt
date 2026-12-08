package com.huangder.lumibooks.data.sync

import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.domain.model.WebdavConfig
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class WebdavPersonalDictionaryTest {
    private val definition = PersonalDictionaryEntryEntity("run", "Run", "move quickly", 20, false)
    private val deletion = definition.copy(definition = "", deleted = true)

    @Test
    fun independentFileRetainsDeletionAcrossConflictAndLegacyStateWrites() = runBlocking {
        MockWebServer().use { server ->
            val config = WebdavConfig(serverUrl = server.url("/").toString())
            server.enqueue(MockResponse().setBody(personalDictionaryPayload(listOf(definition))).setHeader("ETag", "\"v1\""))
            server.enqueue(MockResponse().setResponseCode(412))
            server.enqueue(MockResponse().setBody(personalDictionaryPayload(listOf(deletion))).setHeader("ETag", "\"v2\""))
            val merged = WebdavClient().syncPersonalDictionary(config, "test", listOf(deletion))
            assertEquals(listOf(deletion), merged.entries)
            assertEquals(syncJsonFingerprint(personalDictionaryPayload(listOf(deletion))), merged.fingerprint)
            assertEquals(3, server.requestCount)
            assertEquals("GET", server.takeRequest().method)
            val upload = server.takeRequest()
            assertEquals("PUT", upload.method)
            assertEquals("\"v1\"", upload.getHeader("If-Match"))
            assertEquals("${config.syncPath}/$PERSONAL_DICTIONARY_WEBDAV_PATH", upload.path?.trimStart('/'))
            assertEquals(personalDictionaryPayload(listOf(deletion)), upload.body.readUtf8())
            assertEquals("GET", server.takeRequest().method)
        }
    }
}
