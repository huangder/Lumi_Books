package com.huangder.lumibooks.ui.space.compose

import android.net.Uri
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import coil.imageLoader
import com.huangder.lumibooks.ui.components.LumiSwitchRow
import com.huangder.lumibooks.ui.space.stickers.DieCutSticker
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionButton
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LumiSegmentedControl
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.wall.WALL_TEXT_MAX_EDGE
import com.huangder.lumibooks.ui.space.wall.wallEdgeColor
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import org.json.JSONObject
import kotlin.math.min

private val PhotoPreviewHeight = 236.dp
private val PhotoCorner = 6.dp
/** Default printed border of a photo sticker. */
private const val PHOTO_DEFAULT_EDGE = "#FFFFFF"
private const val PHOTO_DEFAULT_EDGE_W = 5f

/** Crop ratios offered for photos; keys are what [onAdd] receives. */
private val PhotoRatios = listOf("original", "1:1", "3:4", "4:3")

/**
 * The photo sheet: pick a picture from the gallery or the files, choose a crop ratio and a printed
 * border, and see it on a piece of the wall before sticking it up.
 */
@Composable
internal fun ComposerPhotoSheet(
    visible: Boolean,
    title: String,
    importsLeft: Int?,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onAdd: (photo: Bitmap, ratio: String, cutout: Boolean, styleJson: String) -> Unit,
    onImportBlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    var uri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var subject by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    val preview = if (cutout) subject else source
    var pickId by remember { mutableStateOf(0) }
    LaunchedEffect(pickId, visible, cutout) {
        val picked = uri ?: return@LaunchedEffect
        if (!visible) {
            source = null
            subject = null
            return@LaunchedEffect
        }
        processing = true
        try {
            if (source == null) {
                val request = ImageRequest.Builder(context).data(picked).size(1024)
                    .scale(coil.size.Scale.FIT).precision(coil.size.Precision.EXACT).allowHardware(false).build()
                source = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
            }
            val original = source ?: return@LaunchedEffect
            if (cutout && subject == null) {
                subject = com.huangder.lumibooks.edition.spacePhotoSubject(context, original)
                failed = subject == null
                if (failed) cutout = false
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
            cutout = false
        } catch (_: LinkageError) {
            failed = true
            cutout = false
        } finally {
            processing = false
        }
    }
    var ratio by remember { mutableStateOf(PhotoRatios.first()) }
    var edge by remember { mutableStateOf(PHOTO_DEFAULT_EDGE) }
    var edgeW by remember { mutableFloatStateOf(PHOTO_DEFAULT_EDGE_W) }

    val onPicked: (Uri?) -> Unit = { picked ->
        if (picked != null) {
            pickId++
            uri = picked
            source = null
            subject = null
            cutout = true
            failed = false
            processing = true
        }
    }
    val album = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), onPicked)
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), onPicked)
    val blocked = importsLeft != null && importsLeft <= 0
    val openAlbum = {
        if (blocked) onImportBlocked()
        else album.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val openFiles = {
        if (blocked) onImportBlocked() else files.launch(arrayOf("image/*"))
    }

    SpaceSheetScaffold(
        visible = visible,
        title = title,
        colors = colors,
        glass = glass,
        onDismiss = onDismiss,
        bottomBar = {
            AppDialogActionButton(
                AppDialogAction(
                    text = stringResource(R.string.space_composer_place),
                    onClick = {
                        if (blocked) onImportBlocked() else preview?.let { selected ->
                            val json = JSONObject().put("edge", edge).put("edgeW", edgeW.toDouble()).toString()
                            onAdd(selected, ratio, cutout, json)
                        }
                    },
                    role = AppDialogActionRole.Primary,
                    enabled = preview != null && !processing && visible
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(bottom = AppSpace.sm)
        ) {
            ComposerPreviewFrame(
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ComposerSidePad)
                    .height(PhotoPreviewHeight)
                    .then(
                        if (uri == null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() }, indication = null,
                                role = Role.Button, onClick = openAlbum
                            )
                        } else Modifier
                    )
            ) {
                val picked = uri
                if (picked == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(AppSpace.lg)) {
                        Icon(AppIcons.ImageSquare, contentDescription = null, tint = colors.inkSoft, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.height(AppSpace.sm))
                        Text(
                            stringResource(R.string.space_composer_photo_empty), color = colors.inkSoft,
                            fontSize = AppType.BodySmall, lineHeight = 20.sp, textAlign = TextAlign.Center
                        )
                    }
                } else {
                    if (preview == null) {
                        Text(stringResource(if (processing) R.string.loading else R.string.space_import_failed),
                            color = colors.ink, fontSize = AppType.BodySmall)
                    } else if (cutout) {
                        val aspect = preview.width.toFloat() / preview.height
                        BoxWithConstraints(Modifier.fillMaxSize().padding(AppSpace.lg), contentAlignment = Alignment.Center) {
                            val w = min(maxWidth.value, maxHeight.value * aspect)
                            val scale = maxOf(w, w / aspect) / 115f
                            DieCutSticker(preview, Modifier.size(w.dp, (w / aspect).dp),
                                edgeColor = wallEdgeColor(edge, colors) ?: colors.stickerEdge,
                                edgeWidth = (edgeW * scale).dp, dim = if (colors.wallDark) .08f else 0f,
                                shadowColor = if (colors.eInk) Color.Transparent else Color.Black.copy(alpha = .18f))
                        }
                    } else {
                        val aspect = when (ratio) {
                            "1:1" -> 1f
                            "3:4" -> 3f / 4f
                            "4:3" -> 4f / 3f
                            else -> preview.width.toFloat() / preview.height
                        }
                        PhotoCard(preview, aspect, edge, edgeW, colors)
                    }
                }
            }
            Spacer(Modifier.height(AppSpace.md - 4.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad),
                horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                SourceButton(AppIcons.Image, stringResource(R.string.space_composer_album), openAlbum, Modifier.weight(1f))
                SourceButton(AppIcons.Folder, stringResource(R.string.space_composer_file), openFiles, Modifier.weight(1f))
            }
            if (importsLeft != null) {
                Text(
                    stringResource(R.string.space_composer_imports_left, importsLeft.coerceAtLeast(0)),
                    color = AppColors.TextSecondary, fontSize = AppType.Caption, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad).padding(top = AppSpace.sm)
                )
            }

            if (uri != null) {
                LumiSwitchRow(
                    title = stringResource(R.string.space_auto_cutout),
                    checked = cutout,
                    subtitle = if (failed) stringResource(R.string.space_cutout_fallback) else null,
                    onCheckedChange = { cutout = it; failed = false },
                    modifier = Modifier.padding(horizontal = ComposerSidePad - AppSpace.md)
                )
            }
            if (!cutout) {
                val ratioLabels = PhotoRatios.map { if (it == "original") stringResource(R.string.space_composer_ratio_original) else it }
                ComposerSection(stringResource(R.string.space_composer_crop)) {
                    LumiSegmentedControl(
                        labels = ratioLabels,
                        selectedIndex = PhotoRatios.indexOf(ratio),
                        onSelect = { ratio = PhotoRatios[it] },
                        modifier = Modifier.padding(horizontal = ComposerSidePad)
                    )
                }
            }
            ComposerSection(stringResource(R.string.space_composer_edge_color)) {
                ComposerSwatchRow(composerEdgeSwatches(), edge, WHITE_EDGE) { edge = it }
            }
            ComposerSliderSection(
                label = stringResource(R.string.space_composer_edge_width),
                valueText = formatDp(edgeW),
                value = edgeW,
                range = 0f..WALL_TEXT_MAX_EDGE,
                step = 0.5f
            ) { edgeW = it.coerceIn(0f, WALL_TEXT_MAX_EDGE) }
        }
    }
}

/** 相册 / 文件: the app's [LiquidGlassButton] in its neutral (grey capsule) form. */
@Composable
private fun SourceButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit, modifier: Modifier) {
    val glassTheme = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    LiquidGlassButton(
        onClick = onClick,
        modifier = modifier,
        tintedColor = if (glassTheme) null else AppColors.BgGray,
        contentColor = AppColors.TextPrimary
    ) {
        Icon(icon, contentDescription = null, tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(AppSpace.sm))
        Text(text, color = AppColors.TextPrimary, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The picked picture cropped to [aspect], printed with its border, fitted into the preview. */
@Composable
private fun PhotoCard(
    photo: Bitmap,
    aspect: Float,
    edge: String,
    edgeW: Float,
    colors: SpaceColors
) {
    val border = wallEdgeColor(edge, colors) ?: Color.White
    BoxWithConstraints(Modifier.fillMaxSize().padding(AppSpace.lg), contentAlignment = Alignment.Center) {
        val w = min(maxWidth.value, maxHeight.value * aspect)
        val h = w / aspect
        val shape = RoundedCornerShape(PhotoCorner)
        Box(
            Modifier
                .size(w.dp, h.dp)
                .graphicsLayer { rotationZ = -1.2f }
                .then(if (colors.eInk) Modifier else Modifier.shadow(6.dp, shape, spotColor = Color.Black.copy(alpha = 0.28f)))
                .clip(shape)
                .background(border)
                .padding(edgeW.dp)
                .clip(RoundedCornerShape((PhotoCorner - edgeW.dp).coerceAtLeast(2.dp)))
        ) {
            Image(
                bitmap = photo.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
