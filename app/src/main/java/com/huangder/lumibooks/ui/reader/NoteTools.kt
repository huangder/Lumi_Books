package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.*
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.*
import com.huangder.lumibooks.highlight.RuleStyleJson
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.*
import kotlinx.coroutines.*
import java.io.File
import java.security.DigestOutputStream
import java.security.MessageDigest

internal class NoteDraft(private val context: Context, private val original: Note?) {
    private val prefs = context.getSharedPreferences("note_style", Context.MODE_PRIVATE)
    private val temp = File(context.cacheDir, "note-" + java.util.UUID.randomUUID())
    private val folder = File(context.filesDir, NotePhotos.DIR)
    var type by mutableStateOf(original?.type ?: prefs.getString("style", null) ?: "frame")
    var color by mutableStateOf(original?.color ?: prefs.getString("color", null) ?: readerHighlightColorReference(0, type))
    var line by mutableIntStateOf(original?.let(::noteUnderlineMode) ?: prefs.getInt("line", HighlightRule.UNDERLINE_WAVE))
    var photos by mutableStateOf(original?.photos.orEmpty())
    var expanded by mutableStateOf(false)
    var busy by mutableStateOf(false)
    val style: String? get() = when {
        original != null && type == original.type && line == noteUnderlineMode(original) && color == original.color -> original.styleSnapshotJson
        type == "underline" -> RuleStyleJson.encode(RuleStyle(null, line, 2f, 1f, 400, false,
            highlightMode = HighlightRule.HIGHLIGHT_NONE))
        else -> null
    }

    fun update(note: Note, text: String, tags: List<String>) = note.copy(
        note = text, tags = tags, isNote = true, type = type, color = color,
        styleSnapshotJson = style, photos = photos, updatedAt = System.currentTimeMillis()
    )

    fun file(id: String) = File(temp, "$id.jpg").takeIf { it.exists() } ?: File(folder, "$id.jpg")

    private suspend fun importPhoto(uri: Uri): String {
        // Coil applies EXIF orientation. Encoding a fresh JPEG also strips location metadata.
        val result = context.imageLoader.execute(ImageRequest.Builder(context).data(uri)
            .size(2560, 2560).scale(Scale.FIT).precision(Precision.INEXACT)
            .allowHardware(false).memoryCachePolicy(coil.request.CachePolicy.DISABLED).build())
        val bitmap = (result.drawable as BitmapDrawable).bitmap
        temp.mkdirs()
        val staged = File.createTempFile("image", ".tmp", temp)
        val digest = MessageDigest.getInstance("SHA-256")
        DigestOutputStream(staged.outputStream().buffered(), digest).use {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
        }
        val id = digest.digest().joinToString("") { "%02x".format(it) }
        val target = File(temp, "$id.jpg")
        if (target.exists()) staged.delete() else check(staged.renameTo(target))
        return id
    }

    suspend fun add(uris: List<Uri>) {
        if (uris.size + photos.size > NotePhotos.LIMIT) {
            Toast.makeText(context, R.string.note_tool_limit, Toast.LENGTH_SHORT).show()
            return
        }
        for (uri in uris) {
            val id = withContext(Dispatchers.IO) { importPhoto(uri) }
            if (id !in photos) photos = photos + id
        }
    }

    suspend fun commit(save: suspend (NoteDraft) -> Unit) {
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            photos.forEach { id ->
                val staged = File(temp, "$id.jpg")
                val target = File(folder, "$id.jpg")
                if (staged.isFile && !target.exists()) check(staged.renameTo(target))
            }
        }
        save(this)
        prefs.edit().putString("style", type).putString("color", color).putInt("line", line).apply()
    }

    fun run(scope: CoroutineScope, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { Toast.makeText(context, R.string.note_tool_error, Toast.LENGTH_SHORT).show() }
            finally { busy = false }
        }
    }

    fun discard() {
        temp.listFiles()?.forEach { it.delete() }
        temp.delete()
    }
}

@Composable
internal fun NoteTools(draft: NoteDraft, forceSolid: Boolean = false, onTags: () -> Unit) {
    val discovery = discovery()
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val glass = LocalAppTheme.current == "liquid_glass" && !forceSolid && !LocalEInkMode.current
    val rotation = animateFloatAsState(
        if (draft.expanded) 180f else 0f,
        if (motion) spring(dampingRatio = .8f, stiffness = 220f) else snap(),
        label = "noteStyleChevron"
    )
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(NotePhotos.LIMIT)) { uris ->
        if (uris.isNotEmpty()) draft.run(scope) { draft.add(uris) }
    }
    val styles = listOf("frame" to R.string.note_tool_frame, "highlight" to R.string.menu_highlight,
        "underline" to R.string.menu_underline)
    val slot = readerHighlightSlotForColor(draft.color)
    val tint = Color(runCatching { android.graphics.Color.parseColor(resolveReaderHighlightColor(draft.color)) }
        .getOrDefault(0xffd6c58d.toInt())).copy(alpha = 1f)
    val ink = AppColors.TextPrimary
    val shape = AppRoundedCornerShape(12.dp)
    fun collapse() {
        keyboard?.hide()
        focus.clearFocus()
        draft.expanded = false
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun RowScope.action(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
            active: Boolean = false, newFeature: NewFeature? = null, click: () -> Unit) {
            val fill = if (active) AppColors.Accent.copy(alpha = .12f) else AppColors.BgGray
            LiquidGlassSurface(
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                shape = AppRoundedCornerShape(50),
                fallbackColor = fill,
                contentScrimColor = if (active) fill else AppColors.CardBg.copy(alpha = .24f),
                forceFallback = !glass,
                controlEdge = true,
                enabled = !draft.busy,
                onClick = click
            ) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (icon == AppIcons.CaretDown) Box(Modifier.size(10.dp).background(tint, CircleShape))
                    else Icon(icon, null, Modifier.size(17.dp), tint = ink)
                    Text(label, Modifier.weight(1f, fill = false).padding(horizontal = 4.dp),
                        color = ink, fontSize = AppType.BodySmall)
                    if (icon == AppIcons.CaretDown) Icon(icon, null, Modifier.size(13.dp)
                        .graphicsLayer { rotationZ = rotation.value }, tint = ink)
                    newFeature?.let { FeatureMark(it, dot = true) }
                }
            }
        }
        action(stringResource(styles.find { it.first == draft.type }?.second ?: R.string.menu_highlight),
            AppIcons.CaretDown, draft.expanded) {
            val open = !draft.expanded
            collapse()
            draft.expanded = open
        }
        action(stringResource(R.string.note_tool_photos), AppIcons.Image, newFeature = NewFeature.NOTE_PHOTOS) {
            discovery.read(NewFeature.NOTE_PHOTOS)
            collapse()
            if (draft.photos.size >= NotePhotos.LIMIT) Toast.makeText(context, R.string.note_tool_limit, Toast.LENGTH_SHORT).show()
            else picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
        action(stringResource(R.string.note_tool_tags), AppIcons.Tag) { collapse(); onTags() }
    }
    NoteExpansion(draft.expanded, motion) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = AppRoundedCornerShape(24.dp),
            fallbackColor = AppColors.BgGray,
            forceFallback = !glass,
            contentScrimColor = AppColors.CardBg.copy(alpha = .24f),
            interactive = false
        ) {
            Column(Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState()).padding(6.dp)) {
                Row {
                    styles.forEach { (key, label) ->
                        val active = draft.type == key || (draft.type == "note" && key == "highlight")
                        Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(shape)
                            .background(if (active) AppColors.Accent.copy(alpha = .12f) else Color.Transparent)
                            .semantics { selected = active }.clickable(enabled = !draft.busy) {
                                draft.type = key
                                draft.color = readerHighlightColorReference(slot ?: 0, key)
                            }, contentAlignment = Alignment.Center) {
                            val mark = AppRoundedCornerShape(5.dp)
                            Text(stringResource(label), when (key) {
                                "frame" -> Modifier.border(1.dp, tint, mark).background(tint.copy(alpha = .1f), mark)
                                "highlight" -> Modifier.background(tint.copy(alpha = .35f), mark)
                                else -> Modifier
                            }.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = AppType.BodySmall, color = ink,
                                textDecoration = if (key == "underline") TextDecoration.Underline else TextDecoration.None)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ReaderHighlightPalette.forEachIndexed { index, pair ->
                        val label = stringResource(R.string.note_tool_color, index + 1)
                        Box(Modifier.size(44.dp).clip(CircleShape).semantics {
                            contentDescription = label
                            selected = slot == index
                        }.clickable(enabled = !draft.busy) { draft.color = readerHighlightColorReference(index, draft.type) },
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.size(30.dp).then(if (slot == index) Modifier.border(1.5.dp, ink, CircleShape) else Modifier)
                                .padding(4.dp).background(pair.second.copy(alpha = 1f), CircleShape))
                        }
                    }
                }
                NoteExpansion(draft.type == "underline", motion) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (mode in 1..4) UnderlineStyleButton(mode, draft.line == mode, ink, 44.dp) { if (!draft.busy) draft.line = mode }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteExpansion(visible: Boolean, motion: Boolean, content: @Composable () -> Unit) {
    if (!motion) {
        if (visible) content()
        return
    }
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = .62f, stiffness = 150f), expandFrom = Alignment.Top) +
            fadeIn(tween(160)),
        exit = shrinkVertically(spring(dampingRatio = .8f, stiffness = 220f), shrinkTowards = Alignment.Top) +
            fadeOut(tween(120))
    ) { content() }
}

@Composable
internal fun NotePhotoStrip(photos: List<String>, draft: NoteDraft? = null) {
    if (photos.isEmpty()) return
    val context = LocalContext.current
    var preview by remember(photos) { mutableIntStateOf(-1) }
    fun file(id: String) = draft?.file(id) ?: File(context.filesDir, "${NotePhotos.DIR}/$id.jpg")
    val label = stringResource(R.string.note_tool_photos)
    Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEachIndexed { i, id ->
            key(id) {
                var missing by remember { mutableStateOf(false) }
                Box(Modifier.size(if (draft == null) 60.dp else 80.dp).clip(AppRoundedCornerShape(12.dp))
                    .background(AppColors.BgGray).clickable { preview = i }, contentAlignment = Alignment.Center) {
                    AsyncImage(file(id), "$label ${i+1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        onError = { missing = true }, onSuccess = { missing = false })
                    if (missing) Icon(AppIcons.ImageBroken, stringResource(R.string.note_tool_missing), tint = AppColors.TextSecondary)
                    if (draft != null) IconButton({ draft.photos = photos - id }, Modifier.align(Alignment.TopEnd).size(44.dp),
                        enabled = !draft.busy) {
                        Icon(AppIcons.X, stringResource(R.string.delete), Modifier.size(24.dp)
                            .background(Color.Black.copy(alpha = .58f), CircleShape).padding(4.dp), tint = Color.White)
                    }
                }
            }
        }
    }
    if (preview < 0) return
    Dialog({ preview = -1 }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = preview) { photos.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                var zoom by remember { mutableFloatStateOf(1f) }
                var pan by remember { mutableStateOf(Offset.Zero) }
                var missing by remember { mutableStateOf(false) }
                val state = rememberTransformableState { scale, delta, _ ->
                    zoom = (zoom * scale).coerceIn(1f, 5f)
                    pan = if (zoom == 1f) Offset.Zero else pan + delta
                }
                Box(Modifier.fillMaxSize().transformable(state, canPan = { zoom > 1f }),
                    contentAlignment = Alignment.Center) {
                    AsyncImage(file(photos[i]), label, Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x.coerceIn(-size.width * (zoom-1)/2, size.width * (zoom-1)/2)
                        translationY = pan.y.coerceIn(-size.height * (zoom-1)/2, size.height * (zoom-1)/2)
                    }, onError = { missing = true })
                    if (missing) Text(stringResource(R.string.note_tool_missing), color = Color.White)
                }
            }
            IconButton({ preview = -1 }, Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                Icon(AppIcons.X, stringResource(R.string.close), tint = Color.White)
            }
            Text("${pager.currentPage + 1} / ${photos.size}", Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding().padding(16.dp), color = Color.White, fontSize = AppType.Caption)
        }
    }
}

internal fun markerEntries(ids: String, notes: List<Note>): List<Note> {
    val keys = ids.lines().toSet()
    return notes.filter { it.syncId.ifBlank { it.id.toString() } in keys }
}
