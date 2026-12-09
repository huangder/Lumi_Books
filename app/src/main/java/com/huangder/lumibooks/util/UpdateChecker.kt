package com.huangder.lumibooks.util

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Remote notice and update checker.
 *
 * The app reads docs/app-config.json from the GitHub repository Raw URL at startup
 * or when the user manually checks for updates. This static file drives notice,
 * normal update, and forced update dialogs without a separate server.
 *
 * Config URL:
 * https://raw.githubusercontent.com/huangder/Lumi_Books/main/docs/app-config.json
 */
object UpdateChecker {

    private const val TAG = "UpdateChecker"

    /** GitHub repository Raw config URL. Do not use a custom domain for mobile reliability. */
    private const val CONFIG_URL = "https://raw.githubusercontent.com/huangder/Lumi_Books/main/docs/app-config.json"

    /** Which release lines the user wants to be offered. */
    enum class Channel(val storageValue: String) {
        /** Only stable releases from the "update" block. */
        STABLE("stable"),
        /** Stable releases plus pre-releases from the optional "beta" block. */
        BETA("beta");

        companion object {
            fun fromStorage(value: String?): Channel =
                entries.firstOrNull { it.storageValue == value } ?: STABLE
        }
    }

    /** Network request timeout. */
    private const val TIMEOUT_MS = 10_000

    // Public models: keep fields compatible with the old update_config.json and the new app-config.json.

    /** Remote notice config. */
    data class NoticeConfig(
        val id: String,
        val enabled: Boolean,
        val minVersionCode: Long,
        val maxVersionCode: Long,
        val title: String,
        val message: String,
        val imageUrl: String? = null
    )

    /** Remote update config. */
    data class UpdateConfig(
        val latestVersion: String,
        val latestVersionCode: Long,
        val releaseUrl: String,
        val updateTitle: String,
        val updateMessage: String,
        val changelog: String,
        val forceUpdateBelowVersionCode: Long,
        val termsVersion: Int,
        val privacyVersion: Int,
        val notice: NoticeConfig?,
        val remoteFonts: List<RemoteFontConfig> = emptyList(),
        val blockedOpdsUrls: List<String> = emptyList(),
        /** Optional pre-release, offered only to [Channel.BETA] users. */
        val beta: BetaRelease? = null
    )

    /**
     * Pre-release advertised by the "beta" block of app-config.json. A versionCode is required:
     * beta names like "2.4.0-beta1" cannot be ordered reliably against stable names.
     */
    data class BetaRelease(
        val versionName: String,
        val versionCode: Long,
        val releaseUrl: String,
        val title: String,
        val message: String,
        val changelog: String
    )

    /** Remote downloadable font config (docs/app-config.json "fonts" section). */
    data class RemoteFontConfig(
        val key: String,
        val version: Int,
        val fileName: String,
        val sizeBytes: Long,
        val urls: List<String>
    )

    /** Evaluated remote check result. */
    data class CheckResult(
        val hasAppUpdate: Boolean = false,
        val isForceUpdate: Boolean = false,
        val appVersion: String = "",
        val latestVersionCode: Long = 0L,
        val releaseUrl: String = "",
        val updateTitle: String = "",
        val updateMessage: String = "",
        val changelog: String = "",
        val notice: NoticeConfig? = null,
        val hasTermsUpdate: Boolean = false,
        val termsVersion: Int = 0,
        val hasPrivacyUpdate: Boolean = false,
        val privacyVersion: Int = 0,
        val isNetworkError: Boolean = false,
        /** True when the offered update is the pre-release from the beta channel. */
        val isBeta: Boolean = false
    )

    // Public models: keep fields compatible with the old update_config.json and the new app-config.json.

    /**
     * Fetch static config from GitHub Raw.
     * @return UpdateConfig on success, or null for network/JSON failures.
     */
    suspend fun fetchUpdateConfig(): UpdateConfig? {
        return withContext(Dispatchers.IO) {
            fetchConfiguredUpdate()
        }
    }

    private fun fetchConfiguredUpdate(): UpdateConfig? {
        return try {
            val cacheBustedUrl = "$CONFIG_URL?t=${System.currentTimeMillis() / (60 * 60 * 1000)}"
            val json = JSONObject(openJsonConnection(cacheBustedUrl))
            val updateJson = json.optJSONObject("update")
            val noticeJson = json.optJSONObject("notice")

            UpdateConfig(
                latestVersion = updateJson.optStringCompat(
                    keys = arrayOf("latest_version_name", "latest_version"),
                    fallback = json.optString("latest_version", "")
                ),
                latestVersionCode = updateJson.optLongCompat(
                    keys = arrayOf("latest_version_code"),
                    fallback = json.optLong("latest_version_code", 0L)
                ),
                releaseUrl = resolveUpdateDownloadUrl(
                    updateJson,
                    json.optString("release_url", "")
                ),
                updateTitle = updateJson.optStringCompat(
                    keys = arrayOf("title"),
                    fallback = json.optString("update_title", "")
                ),
                updateMessage = updateJson.optStringCompat(
                    keys = arrayOf("message"),
                    fallback = json.optString("update_message", "")
                ),
                changelog = updateJson.optChangelog(
                    fallback = json.optChangelog(fallback = "")
                ),
                forceUpdateBelowVersionCode = updateJson.optLongCompat(
                    keys = arrayOf("force_update_below_version_code", "min_supported_version_code"),
                    fallback = json.optLong("force_update_below_version_code", 0L)
                ),
                termsVersion = json.optInt("terms_version", 0),
                privacyVersion = json.optInt("privacy_version", 0),
                notice = parseNotice(noticeJson),
                remoteFonts = parseRemoteFonts(json.optJSONArray("fonts")),
                blockedOpdsUrls = json.optJSONArray("blocked_opds_urls")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        array.optString(index).trim().takeIf(String::isNotBlank)
                    }
                }.orEmpty(),
                beta = parseBeta(json.optJSONObject("beta"))
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch update config: ${e.message}")
            null
        }
    }

    /** URL block checks share the update config so admins can block reported OPDS catalogs. */
    fun isOpdsUrlBlocked(url: String, blockedUrls: List<String>): Boolean {
        val candidate = normalizeCatalogUrl(url) ?: return false
        return blockedUrls.any { normalizeCatalogUrl(it) == candidate }
    }

    private fun normalizeCatalogUrl(value: String): String? = runCatching {
        val uri = URI(value.trim()).normalize()
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val port = when {
            uri.port == 80 && scheme == "http" -> -1
            uri.port == 443 && scheme == "https" -> -1
            else -> uri.port
        }
        val path = uri.rawPath.orEmpty().trimEnd('/').ifEmpty { "/" }
        URI(scheme, null, host, port, path, uri.rawQuery, null).toASCIIString()
    }.getOrNull()

    internal fun resolveUpdateDownloadUrl(update: JSONObject?, legacyUrl: String): String {
        val fallback = update.optStringCompat(arrayOf("download_url", "release_url"), legacyUrl)
        val candidate = (update?.opt("github_apk_url") as? String)?.trim().orEmpty()
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return fallback
        val path = uri.path ?: return fallback
        val prefix = "/huangder/Lumi_Books/releases/download/"
        val asset = path.removePrefix(prefix).split('/')
        if (!"https".equals(uri.scheme, ignoreCase = true) ||
            !"github.com".equals(uri.rawAuthority, ignoreCase = true) ||
            !path.startsWith(prefix) ||
            asset.size != 2 || asset[0].isBlank() || asset[0] == "." || asset[0] == ".." ||
            asset[1] != "app-universal-release.apk" ||
            uri.rawQuery != null || uri.rawFragment != null
        ) return fallback

        val releasePrefix = "/huangder/Lumi_Books/releases/tag/"
        val release = runCatching { URI(fallback) }.getOrNull()
        val releasePath = release?.path
        if ("github.com".equals(release?.host, ignoreCase = true) &&
            releasePath?.startsWith(releasePrefix) == true &&
            releasePath.removePrefix(releasePrefix) != asset[0]
        ) return fallback
        return candidate
    }

    internal fun parseBeta(json: JSONObject?): BetaRelease? {
        if (json == null || !json.optBoolean("enabled", true)) return null
        val versionCode = json.optLong("latest_version_code", 0L)
        val versionName = json.optStringCompat(arrayOf("latest_version_name", "latest_version"), "")
        val releaseUrl = resolveUpdateDownloadUrl(json, "")
        if (versionCode <= 0L || versionName.isBlank() || releaseUrl.isBlank()) return null
        return BetaRelease(
            versionName = versionName,
            versionCode = versionCode,
            releaseUrl = releaseUrl,
            title = json.optStringCompat(arrayOf("title"), ""),
            message = json.optStringCompat(arrayOf("message"), ""),
            changelog = json.optChangelog(fallback = "")
        )
    }

    internal fun parseNotice(json: JSONObject?): NoticeConfig? {
        if (json == null) return null
        val id = json.optString("id", "").trim()
        val title = json.optString("title", "").trim()
        val message = json.optString("message", "").trim()
        if (id.isBlank() || title.isBlank() || message.isBlank()) return null
        return NoticeConfig(
            id = id,
            enabled = json.optBoolean("enabled", false),
            minVersionCode = json.optLong("min_version_code", 0L),
            maxVersionCode = json.optLong("max_version_code", Long.MAX_VALUE),
            title = title,
            message = message,
            imageUrl = (json.opt("image_url") as? String)?.trim()?.takeIf { value ->
                val uri = runCatching { URI(value) }.getOrNull()
                uri != null && uri.scheme.equals("https", ignoreCase = true) &&
                    uri.host != null && uri.userInfo == null
            }
        )
    }

    private fun parseRemoteFonts(array: JSONArray?): List<RemoteFontConfig> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val urls = item.optJSONArray("urls")?.let { urlArray ->
                (0 until urlArray.length()).mapNotNull { urlArray.optString(it).trim().takeIf(String::isNotBlank) }
            }.orEmpty()
            val key = item.optString("key", "").trim()
            if (key.isBlank() || urls.isEmpty()) return@mapNotNull null
            RemoteFontConfig(
                key = key,
                version = item.optInt("version", 0),
                fileName = item.optString("fileName", ""),
                sizeBytes = item.optLong("sizeBytes", 0L),
                urls = urls
            )
        }
    }

    private fun openJsonConnection(urlString: String): String {
        val conn = URL(urlString).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "LumiBooks-Android")
        conn.setRequestProperty("Cache-Control", "no-cache")

        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            conn.inputStream.bufferedReader().use { reader -> reader.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Evaluate whether current local state should show update, notice, or policy dialogs.
     *
     * @param currentVersion     Current app versionName; fallback only when versionCode is unavailable.
     * @param currentVersionCode Current app versionCode; preferred for update comparison.
     * @param acceptedTerms      Terms version accepted by the user.
     * @param acceptedPrivacy    Privacy policy version accepted by the user.
     * @param channel            Update channel chosen by the user. The beta release is offered only
     *                           on [Channel.BETA] and only when it is newer than the stable release;
     *                           otherwise beta users are moved back onto the next stable release.
     */
    fun evaluate(
        config: UpdateConfig,
        currentVersion: String,
        currentVersionCode: Long = 0L,
        acceptedTerms: Int,
        acceptedPrivacy: Int,
        channel: Channel = Channel.STABLE
    ): CheckResult {
        val beta = config.beta?.takeIf { release ->
            channel == Channel.BETA &&
                currentVersionCode > 0L &&
                release.versionCode > currentVersionCode &&
                release.versionCode > config.latestVersionCode
        }
        val hasStableUpdate = if (config.latestVersionCode > 0L && currentVersionCode > 0L) {
            config.latestVersionCode > currentVersionCode
        } else {
            config.latestVersion.isNotEmpty() && isRemoteVersionNewer(config.latestVersion, currentVersion)
        }

        val hasAppUpdate = hasStableUpdate || beta != null

        // Force updates are driven only by the stable line; a newer beta also satisfies them.
        val isForceUpdate = config.forceUpdateBelowVersionCode > 0L &&
                currentVersionCode > 0L &&
                currentVersionCode < config.forceUpdateBelowVersionCode

        val hasTermsUpdate = config.termsVersion > acceptedTerms
        val hasPrivacyUpdate = config.privacyVersion > acceptedPrivacy
        val eligibleNotice = config.notice?.takeIf { notice ->
            notice.enabled &&
                    currentVersionCode >= notice.minVersionCode &&
                    currentVersionCode <= notice.maxVersionCode
        }

        return CheckResult(
            hasAppUpdate = hasAppUpdate || isForceUpdate,
            isForceUpdate = isForceUpdate,
            appVersion = beta?.versionName ?: config.latestVersion,
            latestVersionCode = beta?.versionCode ?: config.latestVersionCode,
            releaseUrl = beta?.releaseUrl ?: config.releaseUrl,
            updateTitle = beta?.title ?: config.updateTitle,
            updateMessage = beta?.message ?: config.updateMessage,
            changelog = beta?.changelog ?: config.changelog,
            notice = eligibleNotice,
            hasTermsUpdate = hasTermsUpdate,
            termsVersion = config.termsVersion,
            hasPrivacyUpdate = hasPrivacyUpdate,
            privacyVersion = config.privacyVersion,
            isBeta = beta != null
        )
    }

    /**
     * Compare dotted numeric version names instead of checking whether their text differs.
     * A server configuration can temporarily lag behind a locally installed build, which
     * must never be reported as an available update.
     */
    private fun isRemoteVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val currentParts = parseVersionParts(currentVersion)
        val partCount = maxOf(remoteParts.size, currentParts.size)

        for (index in 0 until partCount) {
            val remotePart = remoteParts.getOrElse(index) { 0 }
            val currentPart = currentParts.getOrElse(index) { 0 }
            if (remotePart != currentPart) return remotePart > currentPart
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    private fun JSONObject?.optStringCompat(keys: Array<String>, fallback: String): String {
        if (this == null) return fallback
        for (key in keys) {
            val value = optString(key, "").trim()
            if (value.isNotBlank()) return value
        }
        return fallback
    }

    private fun JSONObject?.optLongCompat(keys: Array<String>, fallback: Long): Long {
        if (this == null) return fallback
        for (key in keys) {
            if (has(key)) return optLong(key, fallback)
        }
        return fallback
    }

    private fun JSONObject?.optChangelog(fallback: String): String {
        if (this == null) return fallback
        optString("changelog", "").trim().takeIf { it.isNotBlank() }?.let { return it }
        optString("release_notes", "").trim().takeIf { it.isNotBlank() }?.let { return it }
        val array = optJSONArray("changelog_items") ?: optJSONArray("release_note_items")
        return array?.joinLines().orEmpty().ifBlank { fallback }
    }

    private fun JSONArray.joinLines(): String {
        val lines = mutableListOf<String>()
        for (index in 0 until length()) {
            optString(index, "").trim().takeIf { it.isNotBlank() }?.let { lines += "- $it" }
        }
        return lines.joinToString("\n")
    }
}
