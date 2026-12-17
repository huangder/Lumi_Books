package com.huangder.lumibooks.replacement

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * File format for sharing purification rules. Lumi files wrap the rules with a type tag; plain
 * arrays are also read, including common third-party keys (`pattern`, `isRegex`).
 */
internal object ReplacementRuleTransfer {
    const val TYPE = "lumi-replacement-rules"
    const val VERSION = 1
    const val MAX_RULES = 2_000

    fun encode(rules: List<ReplacementRule>): String = JSONObject()
        .put("type", TYPE)
        .put("version", VERSION)
        .put("rules", JSONArray().apply {
            rules.forEach { rule ->
                put(JSONObject().put("id", rule.id).put("name", rule.name).put("find", rule.find)
                    .put("replacement", rule.replacement).put("regex", rule.regex)
                    .put("group", rule.group).put("nestedQuotes", rule.nestedQuotes))
            }
        })
        .toString(2)

    /** Throws [IllegalArgumentException] when the payload holds no readable rule list. */
    fun decode(payload: String): List<ReplacementRule> {
        val root = runCatching { JSONTokener(payload.trim().removePrefix("\uFEFF")).nextValue() }
            .getOrElse { throw IllegalArgumentException("not json") }
        val array = when (root) {
            is JSONArray -> root
            is JSONObject -> root.optJSONArray("rules") ?: throw IllegalArgumentException("no rules")
            else -> throw IllegalArgumentException("no rules")
        }
        require(array.length() <= MAX_RULES) { "too many rules" }
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val find = item.optString("find").ifEmpty { item.optString("pattern") }
            if (find.isEmpty() && !item.optBoolean("nestedQuotes")) return@mapNotNull null
            val regex = if (item.has("regex")) item.optBoolean("regex") else item.optBoolean("isRegex")
            ReplacementRule(
                id = item.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: "",
                name = item.optString("name"),
                find = find,
                replacement = item.optString("replacement"),
                regex = regex,
                group = item.optString("group").trim(), nestedQuotes = item.optBoolean("nestedQuotes"), enabled = false
            )
        }.filter { ReplacementProgram.validate(it) == null }
    }
}
