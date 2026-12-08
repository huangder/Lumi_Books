package com.huangder.lumibooks.data.sync

import com.huangder.lumibooks.data.backup.personalDictionaryFromJson
import com.huangder.lumibooks.data.backup.personalDictionaryToJson
import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.data.local.entity.mergePersonalDictionaryEntries
import com.huangder.lumibooks.domain.model.WebdavConfig
import org.json.JSONObject

internal const val PERSONAL_DICTIONARY_WEBDAV_PATH = "state-v1/personal-dictionary.json"
private const val PERSONAL_DICTIONARY_VERSION = 1
private const val MAX_CONFLICT_RETRIES = 3

internal fun personalDictionaryPayload(entries: List<PersonalDictionaryEntryEntity>): String =
    JSONObject()
        .put("version", PERSONAL_DICTIONARY_VERSION)
        .put("entries", personalDictionaryToJson(entries))
        .toString()

internal data class WebdavPersonalDictionaryResult(
    val entries: List<PersonalDictionaryEntryEntity>,
    val fingerprint: String?
)

internal suspend fun WebdavClient.syncPersonalDictionary(
    config: WebdavConfig,
    password: String,
    local: List<PersonalDictionaryEntryEntity>
): WebdavPersonalDictionaryResult {
    val url = WebdavUrl.append(config.serverUrl, config.syncPath, PERSONAL_DICTIONARY_WEBDAV_PATH)
    val username = config.username
    repeat(MAX_CONFLICT_RETRIES) { attempt ->
        val remote = downloadVersionedOrNull(url, username, password)
        val raw = remote?.data?.toString(Charsets.UTF_8)
        val entries = raw?.let {
            val json = JSONObject(it)
            require(json.getInt("version") == PERSONAL_DICTIONARY_VERSION) { "Unsupported personal dictionary version" }
            personalDictionaryFromJson(json.getJSONArray("entries"))
        }.orEmpty()
        val merged = mergePersonalDictionaryEntries(local, entries)
        if (raw == null && merged.isEmpty()) return WebdavPersonalDictionaryResult(merged, null)
        val oldFingerprint = raw?.let(::syncJsonFingerprint)
        val payload = personalDictionaryPayload(merged)
        val fingerprint = syncJsonFingerprint(payload)
        if (oldFingerprint != fingerprint) {
            try {
                commitVersionedJson(url, payload.toByteArray(Charsets.UTF_8), username, password, remote?.etag, oldFingerprint)
            } catch (_: ManifestConflict) {
                check(attempt + 1 < MAX_CONFLICT_RETRIES) { "Personal dictionary changed repeatedly during synchronization" }
                return@repeat
            }
        }
        return WebdavPersonalDictionaryResult(merged, fingerprint)
    }
    error("Unreachable")
}
