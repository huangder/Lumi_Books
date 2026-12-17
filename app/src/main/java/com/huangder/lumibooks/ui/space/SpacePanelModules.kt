package com.huangder.lumibooks.ui.space

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.animation.BookCoverTitleColor
import com.huangder.lumibooks.ui.animation.BookCoverTitleStyle
import com.huangder.lumibooks.ui.animation.LumiMotion
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.animation.bookCoverTransitionAnchor
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.components.AppBottomSheet
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.components.LumiTextField
import com.huangder.lumibooks.ui.components.appSheetMaxHeight
import com.huangder.lumibooks.ui.components.appSheetPadding
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Same shape as the continue-reading and today cards above. */
private val ModuleShape = RoundedCornerShape(24.dp)
private val ModulePadding = 18.dp
private val CoverShape = RoundedCornerShape(6.dp)

/** What the drawer card summarises: counts of everything kept, and the newest of it. */
data class SpaceDrawerSummary(
    val highlights: Int = 0,
    val notes: Int = 0,
    val words: Int = 0,
    val latestText: String? = null,
    val latestBookTitle: String? = null
) {
    val isEmpty: Boolean get() = highlights + notes + words == 0
}

// ── 今日重逢 ──

/**
 * The reunion pile: one poster per day, today on top. Swipe sideways to turn to earlier days (the
 * pile loops). Each poster leads with one sentence in large type under a big quote mark coloured
 * by why it came back; the day's other sentences sit folded underneath and swap in when tapped.
 */
@Composable
internal fun SpaceReunionCard(
    colors: SpaceColors,
    days: List<SpaceReunionDay>,
    motion: Boolean,
    onOpenBook: (String) -> Unit,
    onSaveReply: (ReunionItem, String) -> Unit,
    onDeleteReply: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var replying by remember { mutableStateOf<Pair<ReunionItem, SpaceReflectionEntity?>?>(null) }
    if (days.isEmpty()) {
        Spacer(modifier.fillMaxWidth().height(160.dp).clip(ModuleShape).background(colors.card))
    } else {
        SpaceCardStack(
            count = days.size,
            colors = colors,
            corner = 24.dp,
            modifier = modifier.padding(top = StackPeekStep * 2),
            equalHeights = true
        ) { index, isFront ->
            ReunionPoster(
                colors = colors,
                day = days[index],
                motion = motion,
                interactive = isFront,
                onOpenBook = onOpenBook,
                onReply = { item, existing -> replying = item to existing }
            )
        }
    }

    replying?.let { (item, existing) ->
        ReunionReplySheet(
            item = item,
            existing = existing,
            onDismiss = { replying = null },
            onSave = { text ->
                replying = null
                val trimmed = text.trim()
                when {
                    trimmed.isEmpty() -> existing?.let { onDeleteReply(it.id) }
                    trimmed != existing?.text -> {
                        onSaveReply(item, trimmed)
                        existing?.let { onDeleteReply(it.id) }
                    }
                }
            }
        )
    }
}

/** Each reason has its own colour: the quote mark, the label and a faint wash over the card. */
internal fun reunionReasonColor(reason: ReunionReason, colors: SpaceColors): Color {
    if (colors.eInk) return Color.Black
    val light = when (reason) {
        ReunionReason.YearAgo -> Color(0xFFFF7A3D)
        ReunionReason.WeekAgo, ReunionReason.MonthAgo -> Color(0xFFE0A800)
        ReunionReason.JustFinished -> Color(0xFF2BB673)
        ReunionReason.LongAgo -> Color(0xFF4F8EF7)
        ReunionReason.YourWords -> Color(0xFFF06292)
        ReunionReason.Revisit -> Color(0xFF8E6CEF)
    }
    // A touch brighter at night so it still reads on a dark card.
    return if (colors.dark) androidx.compose.ui.graphics.lerp(light, Color.White, 0.12f) else light
}

@Composable
private fun ReunionPoster(
    colors: SpaceColors,
    day: SpaceReunionDay,
    motion: Boolean,
    interactive: Boolean,
    onOpenBook: (String) -> Unit,
    onReply: (ReunionItem, SpaceReflectionEntity?) -> Unit
) {
    var mainIndex by remember(day.date) { mutableIntStateOf(0) }
    val main = day.items.getOrNull(mainIndex) ?: day.items.firstOrNull()
    val tint = main?.let { reunionReasonColor(it.reason, colors) } ?: colors.accent
    val wash by androidx.compose.animation.animateColorAsState(
        tint.copy(alpha = if (colors.eInk) 0f else if (colors.dark) 0.10f else 0.07f),
        animationSpec = tween(if (motion) 260 else 0), label = "reunionWash"
    )
    // The lead sentence settles in when another one is swapped up.
    val swap = remember { Animatable(1f) }
    LaunchedEffect(mainIndex) {
        if (motion) {
            swap.snapTo(0f)
            swap.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 420f))
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .clip(ModuleShape)
            .background(colors.card)
            .drawBehind { drawRect(wash) }
            .then(if (colors.eInk) Modifier.border(1.dp, Color.Black, ModuleShape) else Modifier)
            .padding(ModulePadding)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            // A big open-quote, trimmed so it hangs into the corner instead of pushing text down.
            Box(Modifier.height(40.dp)) {
                Text(
                    "\u201C", color = tint, fontSize = 72.sp, lineHeight = 72.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .wrapContentHeight(align = Alignment.Top, unbounded = true)
                        .offset(x = (-4).dp, y = (-10).dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(if (day.isToday) R.string.space_reunion_title else R.string.space_reunion_past_title),
                    color = colors.cardInk, fontSize = AppType.Subhead, fontWeight = FontWeight.Bold, maxLines = 1
                )
                Text(
                    remember(day.date) { reunionDateLabel(day.date) },
                    color = colors.cardInkSoft, fontSize = AppType.Caption, maxLines = 1
                )
            }
        }
        if (main == null) {
            Spacer(Modifier.height(AppSpace.sm))
            Text(
                stringResource(R.string.space_reunion_empty),
                color = colors.cardInkSoft, fontSize = AppType.Footnote, lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth()
            )
            return@Column
        }
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = 0.3f + 0.7f * swap.value
                    translationY = (1f - swap.value) * 10.dp.toPx()
                }
        ) {
            Text(
                main.text,
                color = colors.cardInk, fontSize = 22.sp, lineHeight = 34.sp,
                fontFamily = resolveAppFontFamily(KaiTi), fontWeight = FontWeight.Medium,
                maxLines = 6, overflow = TextOverflow.Ellipsis
            )
            if (main.note.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.space_reunion_your_note, main.note),
                    color = colors.cardInkSoft, fontSize = AppType.Footnote, lineHeight = 19.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(AppSpace.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReasonPill(reunionReasonLabel(main, day.date), tint, colors)
                val title = main.bookTitle
                val bookId = main.bookId
                if (title != null) {
                    Spacer(Modifier.width(AppSpace.sm))
                    Text(
                        stringResource(R.string.space_reunion_from, title),
                        color = colors.cardInkSoft, fontSize = AppType.Footnote, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = interactive && bookId != null) { bookId?.let(onOpenBook) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
            if (main.isHighlight) {
                val reply = day.replies[main.key]
                Spacer(Modifier.height(AppSpace.sm))
                if (reply != null) {
                    Text(
                        stringResource(R.string.space_reunion_reply_mine, reply.text),
                        color = colors.cardInk, fontSize = AppType.Footnote, lineHeight = 19.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tint.copy(alpha = if (colors.eInk) 0f else 0.10f))
                            .clickable(enabled = interactive) { onReply(main, reply) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                } else {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = interactive) { onReply(main, null) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.PencilSimple, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.space_reunion_reply_prompt),
                            color = tint, fontSize = AppType.Footnote, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        // The day's other sentences, folded: tap one to bring it up.
        val others = day.items.indices.filter { it != mainIndex && day.items[it] !== main }
        if (others.isNotEmpty()) {
            Spacer(Modifier.height(AppSpace.md))
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.track))
            Spacer(Modifier.height(AppSpace.xs))
            others.forEach { i ->
                val item = day.items[i]
                val color = reunionReasonColor(item.reason, colors)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = interactive) { mainIndex = i }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(AppSpace.sm))
                    Text(
                        item.text,
                        color = colors.cardInk, fontSize = AppType.Footnote, fontFamily = resolveAppFontFamily(KaiTi),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(AppSpace.sm))
                    Text(
                        reunionReasonLabel(item, day.date),
                        color = color, fontSize = AppType.Caption2, fontWeight = FontWeight.SemiBold, maxLines = 1
                    )
                }
            }
        }
    }
}

/** The reason as a small filled capsule in its colour. */
@Composable
private fun ReasonPill(label: String, tint: Color, colors: SpaceColors) {
    Text(
        label,
        color = if (colors.eInk) Color.Black else Color.White,
        fontSize = AppType.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(if (colors.eInk) Modifier.border(1.dp, Color.Black, RoundedCornerShape(50)) else Modifier.background(tint))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

private fun reunionDateLabel(date: LocalDate): String {
    val locale = java.util.Locale.getDefault()
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEEE")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

@Composable
private fun reunionReasonLabel(item: ReunionItem, date: LocalDate): String = when (item.reason) {
    ReunionReason.WeekAgo -> stringResource(R.string.space_reunion_week_ago)
    ReunionReason.MonthAgo -> stringResource(R.string.space_reunion_month_ago)
    ReunionReason.YearAgo -> {
        val created = java.time.Instant.ofEpochMilli(item.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
        stringResource(R.string.space_reunion_on_this_day_years, (date.year - created.year).coerceAtLeast(1))
    }
    ReunionReason.JustFinished -> stringResource(R.string.space_reunion_just_finished)
    ReunionReason.LongAgo -> stringResource(R.string.space_reunion_long_ago)
    ReunionReason.YourWords -> stringResource(R.string.space_reunion_your_words)
    ReunionReason.Revisit -> stringResource(R.string.space_reunion_revisit)
}

/** The app's standard sheet with a text field; clearing an earlier reply and saving removes it. */
@Composable
private fun ReunionReplySheet(
    item: ReunionItem,
    existing: SpaceReflectionEntity?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        var text by rememberSaveable(item.key) { mutableStateOf(existing?.text.orEmpty()) }
        val focus = remember { FocusRequester() }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = appSheetMaxHeight())
                .verticalScroll(rememberScrollState())
                .padding(appSheetPadding()),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            AppSheetHeader(
                title = stringResource(R.string.space_reunion_reply_action),
                onClose = onDismiss,
                onConfirm = { onSave(text) },
                confirmEnabled = text.isNotBlank() || existing != null
            )
            Text(
                item.text,
                color = AppColors.TextSecondary, fontSize = AppType.BodySmall, lineHeight = 22.sp,
                fontFamily = resolveAppFontFamily(KaiTi), maxLines = 4, overflow = TextOverflow.Ellipsis
            )
            LumiTextField(
                value = text,
                onValueChange = { text = it.take(LumiSpaceViewModel.MAX_REFLECTION_LENGTH) },
                placeholder = { Text(stringResource(R.string.space_reunion_reply_hint)) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.focusRequester(focus)
            )
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
}

// ── 最近在读 + 抽屉 ──

@Composable
internal fun SpaceShelfRow(
    colors: SpaceColors,
    recentBooks: List<Book>,
    drawer: SpaceDrawerSummary,
    onOpenBook: (Book, Rect?) -> Unit,
    onOpenDrawer: () -> Unit
) {
    var listOpen by remember { mutableStateOf(false) }
    SpacePanelPair(first = { slot ->
        RecentCard(colors, recentBooks, onOpenBook, { listOpen = true }, slot)
    }) { slot ->
        DrawerCard(colors, drawer, onOpenDrawer, slot)
    }
    if (listOpen) {
        SpaceRecentSheet(
            books = recentBooks,
            onDismiss = { listOpen = false },
            onOpenBook = { book ->
                listOpen = false
                onOpenBook(book, null)
            }
        )
    }
}

/** A small fan of the last few covers; the card opens the whole list. */
@Composable
private fun RecentCard(
    colors: SpaceColors,
    books: List<Book>,
    onOpenBook: (Book, Rect?) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier
) {
    Box(
        modifier
            .aspectRatio(1f)
            .cardPressEffect()
            .clip(ModuleShape)
            .background(colors.card)
            .clickable(
                enabled = books.isNotEmpty(),
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onShowAll
            )
            .padding(ModulePadding)
    ) {
        Text(
            stringResource(R.string.space_recent_title),
            color = colors.cardInk, fontSize = AppType.Subhead, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (books.isEmpty()) {
            Text(
                stringResource(R.string.space_recent_empty),
                color = colors.cardInkSoft, fontSize = AppType.Footnote, lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        } else {
            BoxWithConstraints(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.74f),
                contentAlignment = Alignment.BottomCenter
            ) {
                val coverWidth = minOf(maxWidth * 0.46f, maxHeight * 0.7f)
                val fan = books.take(3)
                // Back covers first so the most recent one sits in front.
                for (i in fan.indices.reversed()) {
                    val book = fan[i]
                    val (dx, angle) = when (i) {
                        0 -> 0f to 0f
                        1 -> -0.30f to -9f
                        else -> 0.30f to 9f
                    }
                    FanCover(
                        colors = colors,
                        book = book,
                        front = i == 0,
                        modifier = Modifier
                            .offset(x = maxWidth * dx)
                            .graphicsLayer {
                                rotationZ = angle
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            }
                            .width(coverWidth),
                        onOpen = onOpenBook
                    )
                }
            }
        }
    }
}

@Composable
private fun FanCover(
    colors: SpaceColors,
    book: Book,
    front: Boolean,
    modifier: Modifier,
    onOpen: (Book, Rect?) -> Unit
) {
    val context = LocalContext.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier
            .aspectRatio(0.70f)
            .cardPressEffect()
            .then(
                // Only the upright cover can hand its frame to the opening transition.
                if (front) {
                    Modifier
                        .onGloballyPositioned { bounds = it.boundsInRoot() }
                        .bookCoverTransitionAnchor(
                            bookId = book.id,
                            anchorId = "space-recent-${book.id}",
                            cornerRadiusDp = 6f,
                            titleStyle = BookCoverTitleStyle(
                                fontSizeSp = AppType.Caption2.value, maxLines = 3, paddingDp = AppSpace.xs.value,
                                color = BookCoverTitleColor.Primary, useKaiTi = true, textAlignCenter = true
                            )
                        )
                } else Modifier
            )
            .then(if (colors.eInk) Modifier.border(1.dp, colors.cardInkSoft, CoverShape) else Modifier.shadow(8.dp, CoverShape, spotColor = Color.Black.copy(alpha = 0.35f)))
            .clip(CoverShape)
            .background(colors.track)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                onOpen(book, if (front) bounds else null)
            },
        contentAlignment = Alignment.Center
    ) {
        if (book.coverPath != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(book.coverPath)
                    .memoryCacheKey(bookCoverMemoryCacheKey(book.id, book.coverPath)).build(),
                contentDescription = book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                book.title, color = colors.cardInk, fontSize = AppType.Caption2, fontFamily = resolveAppFontFamily(KaiTi),
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(AppSpace.xs)
            )
        }
    }
}

/** Entry to every highlight and note across books, with the newest slip peeking out. */
@Composable
private fun DrawerCard(
    colors: SpaceColors,
    summary: SpaceDrawerSummary,
    onClick: () -> Unit,
    modifier: Modifier
) {
    Box(
        modifier
            .aspectRatio(1f)
            .cardPressEffect()
            .clip(ModuleShape)
            .background(colors.card)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
            .padding(ModulePadding)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Archive, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.space_drawer_title),
                    color = colors.cardInk, fontSize = AppType.Subhead, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(AppSpace.xs))
            Text(
                if (summary.isEmpty) stringResource(R.string.space_drawer_desc)
                else stringResource(R.string.space_drawer_counts, summary.highlights, summary.notes, summary.words),
                color = colors.cardInkSoft, fontSize = AppType.Caption, lineHeight = 16.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        val latest = summary.latestText
        if (latest != null) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .graphicsLayer { if (!colors.eInk) rotationZ = -1.5f }
                    .then(if (colors.eInk) Modifier.border(1.dp, colors.cardInkSoft, RoundedCornerShape(12.dp)) else Modifier.shadow(4.dp, RoundedCornerShape(12.dp), spotColor = Color.Black.copy(alpha = 0.2f)))
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.panel)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    latest, color = colors.cardInk, fontSize = AppType.Footnote, lineHeight = 18.sp,
                    fontFamily = resolveAppFontFamily(KaiTi), maxLines = 3, overflow = TextOverflow.Ellipsis
                )
                summary.latestBookTitle?.let {
                    Text(
                        stringResource(R.string.space_reunion_from, it),
                        color = colors.cardInkSoft, fontSize = AppType.Caption2, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** The recently read books in the app's standard sheet. */
@Composable
private fun SpaceRecentSheet(
    books: List<Book>,
    onDismiss: () -> Unit,
    onOpenBook: (Book) -> Unit
) {
    val context = LocalContext.current
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = appSheetMaxHeight())
                .verticalScroll(rememberScrollState())
                .padding(appSheetPadding()),
            verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
        ) {
            AppSheetHeader(title = stringResource(R.string.section_recently_read), onClose = onDismiss)
            books.forEach { book ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(AppRoundedCornerShape(AppRadius.md))
                        .clickable { onOpenBook(book) }
                        .padding(horizontal = AppSpace.xs, vertical = AppSpace.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .width(42.dp)
                            .aspectRatio(0.70f)
                            .clip(CoverShape)
                            .background(AppColors.BgGray),
                        contentAlignment = Alignment.Center
                    ) {
                        if (book.coverPath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(book.coverPath)
                                    .memoryCacheKey(bookCoverMemoryCacheKey(book.id, book.coverPath)).build(),
                                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                book.title, color = AppColors.TextPrimary, fontSize = 8.sp, fontFamily = resolveAppFontFamily(KaiTi),
                                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(AppSpace.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            book.title, color = AppColors.TextPrimary, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                book.author, color = AppColors.TextSecondary, fontSize = AppType.Footnote,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    val progress = book.readingProgress
                    if (progress.isFinite() && progress > 0f) {
                        Spacer(Modifier.width(AppSpace.sm))
                        Text(
                            "${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%",
                            color = AppColors.TextSecondary, fontSize = AppType.Footnote
                        )
                    }
                }
            }
        }
    }
}

// ── 提示卡 ──

/** Shown while the wall is still bare: invites the reader down to the handbook page. */
@Composable
internal fun SpaceWallHintCard(colors: SpaceColors, onClick: () -> Unit, modifier: Modifier = Modifier, sidePanel: Boolean = false) {
    Row(
        modifier
            .fillMaxWidth()
            .cardPressEffect()
            .clip(ModuleShape)
            .background(colors.card)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
            .padding(ModulePadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (sidePanel) R.string.space_open_wall else R.string.space_hint_pull_title),
                color = colors.cardInk, fontSize = AppType.Subhead, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(AppSpace.xs))
            Text(
                stringResource(R.string.space_hint_pull_desc),
                color = colors.cardInkSoft, fontSize = AppType.Footnote, lineHeight = 18.sp
            )
        }
        Spacer(Modifier.width(AppSpace.md))
        // Two chevrons stacked like a pull gesture, the lower one fainter.
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (colors.eInk) Color.Transparent else colors.accent.copy(alpha = 0.12f))
                .then(if (colors.eInk) Modifier.border(1.dp, colors.cardInk, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(22.dp)) {
                val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                fun chevron(y: Float, alpha: Float) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.2f, y)
                        lineTo(size.width * 0.5f, y + size.height * 0.24f)
                        lineTo(size.width * 0.8f, y)
                    }
                    drawPath(path, colors.accent.copy(alpha = alpha), style = stroke)
                }
                chevron(size.height * 0.16f, 1f)
                chevron(size.height * 0.52f, if (colors.eInk) 1f else 0.45f)
            }
        }
    }
}
