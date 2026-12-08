package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.data.local.entity.requireValid
import org.json.JSONArray
import org.json.JSONObject

internal fun personalDictionaryToJson(entries: List<PersonalDictionaryEntryEntity>): JSONArray =
    JSONArray(entries.sortedBy { it.normalized }.map { entry ->
        JSONObject()
            .put("normalized", entry.normalized)
            .put("headword", entry.headword)
            .put("definition", entry.definition)
            .put("updatedAt", entry.updatedAt)
            .put("deleted", entry.deleted)
    })

internal fun personalDictionaryFromJson(entries: JSONArray): List<PersonalDictionaryEntryEntity> =
    List(entries.length()) { index ->
        val entry = entries.getJSONObject(index)
        PersonalDictionaryEntryEntity(
            normalized = entry.getString("normalized"),
            headword = entry.getString("headword"),
            definition = entry.getString("definition"),
            updatedAt = entry.getLong("updatedAt"),
            deleted = entry.getBoolean("deleted")
        ).requireValid()
    }
