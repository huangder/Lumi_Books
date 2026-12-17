package com.huangder.lumibooks.ui.space

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity as Item
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.components.*
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.wall.*
import com.huangder.lumibooks.ui.theme.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

internal fun reviewYears(items: List<Item>, bookIds: Set<String>, zone: ZoneId): Map<Int, List<Item>> =
    items.filter { !it.deleted && (it.type != Item.TYPE_BOOK || it.refId in bookIds) }
        .sortedWith(compareBy(Item::createdAt, Item::id))
        .groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).year }

@Composable
internal fun SpaceYearReview(items: List<Item>, books: Map<String, Book>, colors: SpaceColors) {
    if (items.none { !it.deleted && (it.type != Item.TYPE_BOOK || it.refId in books) }) return
    var open by remember { mutableStateOf(false) }
    val title = stringResource(R.string.space_year_review)
    Spacer(Modifier.height(AppSpace.md))
    Row(
        Modifier.fillMaxWidth().cardPressEffect().clip(AppRoundedCornerShape(24.dp))
            .background(colors.card).clickable { open = true }.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.md)
    ) {
        Icon(AppIcons.FilmStrip, null, tint = colors.accent)
        Text(title, Modifier.weight(1f), fontSize = AppType.Subhead, color = colors.cardInk, fontWeight = FontWeight.Bold)
        Icon(AppIcons.CaretRight, null, tint = colors.cardInkSoft, modifier = Modifier.size(18.dp))
    }
    if (!open) return
    val zone = remember { ZoneId.systemDefault() }
    val groups = remember(items, books, zone) { reviewYears(items, books.keys, zone) }
    val years = remember(groups) { groups.keys.toList() }
    var index by remember(years) { mutableIntStateOf(years.lastIndex) }
    AppBottomSheet(onDismissRequest = { open = false }) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = appSheetMaxHeight())
                .verticalScroll(rememberScrollState()).padding(appSheetPadding()),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            AppSheetHeader(title = title, onClose = { open = false })
            Text(stringResource(R.string.space_year_review_hint), color = AppColors.TextSecondary, fontSize = AppType.Caption)
            if (years.size > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(AppIcons.CaretLeft, stringResource(R.string.space_year_earlier),
                        { index-- }, enabled = index > 0)
                    Text(years[index].toString(), fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                    LiquidGlassIconButton(AppIcons.CaretRight, stringResource(R.string.space_year_later),
                        { index++ }, enabled = index < years.lastIndex)
                }
            }
            key(years[index]) { YearPlayback(groups.getValue(years[index]), books, colors, zone) }
        }
    }
}

@Composable
internal fun YearPlayback(rows: List<Item>, books: Map<String, Book>, colors: SpaceColors, zone: ZoneId) {
    val motion = LocalMotionEnabled.current && !colors.eInk
    var count by remember(rows, motion) { mutableIntStateOf(if (motion) 1 else rows.size) }
    var playing by remember(rows, motion) { mutableStateOf(motion && rows.size > 1) }
    LaunchedEffect(playing, rows) {
        if (!playing) return@LaunchedEffect
        val stepMs = (18_000L / rows.size).coerceIn(80L, 900L)
        while (playing && count < rows.size) {
            delay(stepMs)
            if (!playing) return@LaunchedEffect
            count = (count + 1).coerceAtMost(rows.size)
        }
        playing = false
    }
    ReviewWall(rows, count, books, colors)
    val date = Instant.ofEpochMilli(rows[(count - 1).coerceAtLeast(0)].createdAt).atZone(zone)
    val formatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (count == 0) date.year.toString() else formatter.format(date),
            Modifier.weight(1f), color = AppColors.TextPrimary, fontSize = AppType.Subhead)
        Text("$count / ${rows.size}", color = AppColors.TextSecondary, fontSize = AppType.Caption)
    }
    val ended = count == rows.size
    val seek = stringResource(R.string.space_year_seek)
    fun scrub(value: Float) {
        playing = false
        count = value.roundToInt().coerceIn(0, rows.size)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
        LiquidGlassIconButton(
            when { playing -> AppIcons.Pause; ended -> AppIcons.ArrowClockwise; else -> AppIcons.Play },
            stringResource(when { playing -> R.string.tts_pause; ended -> R.string.space_year_replay; else -> R.string.tts_play }),
            onClick = {
                if (ended) count = 0
                playing = !playing
            }
        )
        PillSlider(count.toFloat(), ::scrub, 0f..rows.size.toFloat(),
            modifier = Modifier.weight(1f).semantics { contentDescription = seek }, step = 1f,
            onDragValueChange = ::scrub, onInteractionChange = { if (it) playing = false })
    }
}

/** Fit once for the full year, preserving wall coordinates and overlap order while scrubbing. */
@Composable
private fun ReviewWall(rows: List<Item>, count: Int, books: Map<String, Book>, colors: SpaceColors) {
    val texture by rememberWallTexture(colors.surface)
    val sizes = remember(rows) { rows.map { WallPlacement.footprint(it.type, it.styleJson) } }
    val bounds = remember(rows) {
        WallPlacement.bounds(rows.mapIndexed { i, item ->
            val (w, h) = sizes[i]
            val a = Math.toRadians(item.rotation.toDouble())
            val c = abs(cos(a)).toFloat() * item.scale
            val s = abs(sin(a)).toFloat() * item.scale
            WallBox(item.x, item.y, w * c + h * s, h * c + w * s)
        })!!
    }
    Layout(
        modifier = Modifier.fillMaxWidth().height(260.dp).clip(AppRoundedCornerShape(AppRadius.md))
            .clearAndSetSemantics { }.drawBehind { drawWallSurface(colors.surface, texture, center, density) },
        content = {
            repeat(count) { i ->
                val row = rows[i]
                Box(Modifier.fillMaxSize()) { WallItemContent(row, row.refId?.let(books::get), colors) }
            }
        }
    ) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val fit = min(width / bounds.w, height / bounds.h) * .86f
        val measured = children.mapIndexed { i, child ->
            val (w, h) = sizes[i]
            child.measure(Constraints.fixed(w.dp.roundToPx().coerceAtLeast(1), h.dp.roundToPx().coerceAtLeast(1)))
        }
        layout(width, height) {
            measured.forEachIndexed { i, child ->
                val row = rows[i]
                child.placeWithLayer(
                    ((width - child.width) / 2f + (row.x - bounds.cx) * fit).roundToInt(),
                    ((height - child.height) / 2f + (row.y - bounds.cy) * fit).roundToInt(),
                    zIndex = row.z.toFloat()
                ) {
                    scaleX = fit * row.scale / density
                    scaleY = scaleX
                    rotationZ = row.rotation
                }
            }
        }
    }
}
