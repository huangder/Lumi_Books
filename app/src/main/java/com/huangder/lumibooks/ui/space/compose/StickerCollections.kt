package com.huangder.lumibooks.ui.space.compose

import android.content.SharedPreferences
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.*
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import org.json.JSONArray
import org.json.JSONObject

// The empty name is reserved for Favorites. Only references are stored, never artwork.
internal const val FAVORITES = ""
internal class StickerCollections(private val prefs: SharedPreferences) {
    private val storage = "sticker_collections_v1"
    var packs by mutableStateOf(read())
        private set
    private fun read(): Map<String, Set<String>> = runCatching {
        val list = JSONArray(prefs.getString(storage, "[]") ?: "[]")
        buildMap<String, Set<String>> {
            put(FAVORITES, emptySet())
            for (i in 0 until list.length()) {
                val group = list.getJSONObject(i)
                val ids = group.getJSONArray("ids")
                put(group.getString("name"), (0 until ids.length()).map { ids.getString(it) }.toSet())
            }
        }
    }.getOrElse { mapOf(FAVORITES to emptySet()) }

    private fun save(next: Map<String, Set<String>>) {
        val list = JSONArray()
        next.forEach { (name, ids) ->
            list.put(JSONObject().put("name", name).put("ids", JSONArray(ids)))
        }
        prefs.edit().putString(storage, list.toString()).apply()
        packs = next
    }

    fun toggle(name: String, id: String) {
        val ids = packs[name] ?: return
        save(packs + (name to if (id in ids) ids - id else ids + id))
    }

    fun valid(name: String, old: String?) = name.isNotBlank() && name.codePointCount(0, name.length) <= 20 &&
        packs.keys.none { it != old && it.equals(name, ignoreCase = true) }

    fun namePack(name: String, old: String? = null) {
        if (!valid(name, old) || old == FAVORITES) return
        if (old == null) save(packs + (name to emptySet()))
        else save(packs.mapKeys { if (it.key == old) name else it.key })
    }

    fun remove(name: String) {
        if (name != FAVORITES) save(packs - name)
    }
}

@Composable
internal fun rememberStickerCollections(): StickerCollections {
    val context = LocalContext.current.applicationContext
    return remember(context) { StickerCollections(context.getSharedPreferences("lumi_space", 0)) }
}

@Composable
internal fun PackBar(store: StickerCollections, target: String, select: (String) -> Unit) {
    var edit by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val favorite = stringResource(R.string.filter_favorites)
    Row(Modifier.fillMaxWidth().padding(horizontal = AppSpace.md, vertical = AppSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
            store.packs.keys.forEach { name ->
                LiquidGlassTextButton(name.ifEmpty { favorite }, { select(name) },
                    tintedColor = if (name == target) AppColors.Accent else null)
            }
        }
        if (target != FAVORITES) {
            LiquidGlassIconButton(AppIcons.PencilSimple, stringResource(R.string.rename),
                { rename = true; edit = true }, size = 44.dp)
            LiquidGlassIconButton(AppIcons.Trash, stringResource(R.string.delete),
                { deleting = true }, size = 44.dp)
        }
        LiquidGlassIconButton(AppIcons.FolderPlus, stringResource(R.string.space_new_pack),
            { rename = false; edit = true }, size = 44.dp)
    }
    if (edit) {
        val old = target.takeIf { rename }
        var input by remember { mutableStateOf(old.orEmpty()) }
        val name = input.trim()
        val valid = store.valid(name, old) && !name.equals(favorite, true)
        LiquidGlassAlertDialog(
            onDismissRequest = { edit = false },
            titleText = stringResource(if (rename) R.string.rename else R.string.space_new_pack),
            text = {
                LumiTextField(input, { input = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.space_pack_name)) },
                    isError = !valid && input.isNotEmpty(),
                    supportingText = if (!valid && input.isNotEmpty()) {
                        { Text(stringResource(R.string.space_pack_invalid)) }
                    } else null)
            },
            actions = listOf(
                AppDialogAction(stringResource(R.string.cancel), { edit = false }, AppDialogActionRole.Cancel),
                AppDialogAction(stringResource(R.string.confirm), {
                    store.namePack(name, old)
                    select(name)
                    edit = false
                }, enabled = valid)
            )
        )
    }
    if (deleting) LiquidGlassAlertDialog(
        onDismissRequest = { deleting = false },
        titleText = stringResource(R.string.space_pack_remove, target),
        actions = listOf(
            AppDialogAction(stringResource(R.string.cancel), { deleting = false }, AppDialogActionRole.Cancel),
            AppDialogAction(stringResource(R.string.delete), {
                store.remove(target)
                select(FAVORITES)
                deleting = false
            }, AppDialogActionRole.Destructive)
        )
    )
}
