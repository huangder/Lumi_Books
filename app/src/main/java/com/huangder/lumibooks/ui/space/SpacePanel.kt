package com.huangder.lumibooks.ui.space

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.animation.BookCoverTitleColor
import com.huangder.lumibooks.ui.animation.BookCoverTitleStyle
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.animation.bookCoverTransitionAnchor
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(24.dp)

/** Greeting, today's line and the reader's avatar. */
@Composable
internal fun SpacePanelHeader(
    colors: SpaceColors,
    nickname: String,
    slogan: String,
    avatarUri: String?,
    onAvatarClick: () -> Unit
) {
    val hour = remember { java.time.LocalTime.now().hour }
    val greeting = stringResource(
        when (hour) {
            in 5..11 -> R.string.space_greeting_morning
            in 12..17 -> R.string.space_greeting_afternoon
            else -> R.string.space_greeting_evening
        },
        nickname
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).spaceWaveItem(weight = .88f)) {
            Text(greeting, color = colors.cardInkSoft, fontSize = AppType.Footnote, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(AppSpace.xs))
            Text(
                slogan, color = colors.cardInk, fontSize = 25.sp, lineHeight = 34.sp,
                fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(AppSpace.md))
        Box(Modifier.size(44.dp).spaceWaveItem(weight = 1.1f)) {
            Box(
                Modifier.fillMaxSize().clip(CircleShape).background(colors.card).clickable(onClick = onAvatarClick),
                contentAlignment = Alignment.Center
            ) {
                if (avatarUri != null) {
                    AsyncImage(
                        model = java.io.File(avatarUri), contentDescription = stringResource(R.string.avatar),
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(AppIcons.UserCircle, contentDescription = stringResource(R.string.settings), tint = colors.cardInkSoft, modifier = Modifier.size(30.dp))
                }
            }
            FeatureMark(NewFeature.SETTINGS, Modifier.align(Alignment.TopEnd), dot = true)
        }
    }
}

@Composable
internal fun SpacePanelPair(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spacing = Arrangement.spacedBy(AppSpace.md)
        if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.25f) {
            Column(verticalArrangement = spacing) {
                first(Modifier.fillMaxWidth().spaceWaveItem())
                second(Modifier.fillMaxWidth().spaceWaveItem())
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
                first(Modifier.weight(1f).spaceWaveItem())
                second(Modifier.weight(1f).spaceWaveItem(weight = .92f))
            }
        }
    }
}

@Composable
internal fun SpaceTodayRow(
    colors: SpaceColors,
    /** Recently read books, newest first; the first is the one to continue. */
    books: List<Book>,
    todayMs: Long,
    goalMinutes: Int,
    streakDays: Int,
    onOpenBook: (Book, Rect?) -> Unit,
    onImportClick: () -> Unit,
    onGoalClick: () -> Unit
) {
    SpacePanelPair(first = { slot ->
        if (books.isEmpty()) {
            ContinueCard(colors, null, onOpenBook, onImportClick, slot)
        } else {
            // Reset the pile and its dots together when a different book becomes most recent.
            // Progress updates for the same book should leave a manual swipe intact.
            key(books.first().id) {
                SpaceCardStack(
                    count = books.size,
                    colors = colors,
                    corner = 24.dp,
                    modifier = slot.aspectRatio(1f)
                ) { index, isFront ->
                    ContinueCard(colors, books[index], onOpenBook, onImportClick, Modifier.fillMaxSize(), interactive = isFront)
                }
            }
        }
    }) { slot ->
        TodayCard(colors, todayMs, goalMinutes, streakDays, onGoalClick, slot)
    }
}

/** Blurred cover as the backdrop, a faint headline across it, and the cover itself. */
@Composable
private fun ContinueCard(
    colors: SpaceColors,
    book: Book?,
    onOpenBook: (Book, Rect?) -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier,
    /** Only the front card of the pile takes taps. */
    interactive: Boolean = true
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val context = LocalContext.current
    val canBlur = Build.VERSION.SDK_INT >= 31 && !LocalReduceTransparency.current && !colors.eInk
    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .cardPressEffect()
            .clip(CardShape)
            .background(colors.card)
            .clickable(enabled = interactive, indication = null, interactionSource = remember { MutableInteractionSource() }) {
                if (book != null) onOpenBook(book, bounds) else onImportClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (book?.coverPath != null && !colors.eInk) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(book.coverPath)
                    .memoryCacheKey(bookCoverMemoryCacheKey(book.id, book.coverPath)).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.4f; scaleY = 1.4f; alpha = if (canBlur) 1f else 0.45f }
                    .then(if (canBlur) Modifier.blur(28.dp) else Modifier)
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (colors.dark) 0.28f else 0.12f)))
        }
        if (book != null) {
            val ghost = if (book.coverPath != null && !colors.eInk) Color.White.copy(alpha = 0.32f) else colors.cardInkSoft.copy(alpha = 0.25f)
            val left = stringResource(R.string.space_continue_left)
            val right = stringResource(R.string.space_continue_right)
            val cardW = maxWidth
            val coverLeft = cardW * 0.22f
            val coverRight = cardW * 0.78f
            val multi = maxOf(left.lines().maxOf { it.length }, right.lines().maxOf { it.length }) > 1
            val em = cardW * if (multi) 0.2f else 0.34f
            val emSp = with(LocalDensity.current) { em.toSp() }
            val rowSp = with(LocalDensity.current) { (cardW * 0.4f).toSp() }
            val ghostStyle = TextStyle(
                color = ghost, fontSize = emSp, fontWeight = FontWeight.Light, lineHeight = rowSp,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
            )
            Text(
                left, style = ghostStyle, textAlign = TextAlign.End, softWrap = false,
                modifier = Modifier.align(Alignment.CenterStart).width(coverLeft + em * 0.5f).clearAndSetSemantics {}
            )
            Text(
                right, style = ghostStyle, textAlign = TextAlign.Start, softWrap = false,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = coverRight - em * 0.5f).fillMaxWidth().clearAndSetSemantics {}
            )
        }
        if (book != null) {
            Box(
                Modifier
                    .fillMaxWidth(0.56f)
                    .aspectRatio(0.70f)
                    .onGloballyPositioned { bounds = it.boundsInRoot() }
                    .bookCoverTransitionAnchor(
                        bookId = book.id,
                        anchorId = "space-continue-${book.id}",
                        cornerRadiusDp = 6f,
                        titleStyle = BookCoverTitleStyle(
                            fontSizeSp = AppType.Caption.value, maxLines = 3, paddingDp = AppSpace.xs.value,
                            color = BookCoverTitleColor.Primary, useKaiTi = true, textAlignCenter = true
                        )
                    )
                    .shadow(12.dp, RoundedCornerShape(6.dp), spotColor = Color.Black.copy(alpha = 0.4f))
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.track),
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
                        book.title, color = colors.cardInk, fontSize = AppType.Caption, fontFamily = resolveAppFontFamily(KaiTi),
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(AppSpace.xs)
                    )
                }
            }
        } else {
            Text(
                stringResource(R.string.space_import_first_book), color = colors.cardInk,
                modifier = Modifier.padding(AppSpace.md), textAlign = TextAlign.Center,
                fontSize = AppType.Subhead, fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Big orange minutes, the goal under them, a quarter arc filling the corner. */
@Composable
private fun TodayCard(
    colors: SpaceColors,
    todayMs: Long,
    goalMinutes: Int,
    streakDays: Int,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val minutes = (todayMs / 60_000L).toInt()
    val progress = if (goalMinutes > 0) (minutes.toFloat() / goalMinutes).coerceIn(0f, 1f) else if (minutes > 0) 1f else 0f
    Box(
        modifier
            .aspectRatio(1f)
            .cardPressEffect()
            .clip(CardShape)
            .background(colors.card)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.62f
            val stroke = size.minDimension * 0.17f
            val center = Offset(size.width + r * 0.18f, size.height + r * 0.18f)
            val topLeft = Offset(center.x - r, center.y - r)
            drawArc(colors.track, 180f, 90f, false, topLeft, Size(r * 2, r * 2), style = Stroke(stroke))
            if (progress > 0f) {
                drawArc(
                    Brush.sweepGradient(listOf(colors.accent.copy(alpha = 0.75f), colors.accent), center),
                    180f, 90f * progress, false, topLeft, Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Butt)
                )
            }
        }
        val summary = stringResource(R.string.goal_minutes, minutes) +
            if (goalMinutes > 0) ", " + stringResource(R.string.goal_minutes_label, goalMinutes) else ""
        Column(Modifier.padding(18.dp).clearAndSetSemantics { contentDescription = summary }) {
            Row(verticalAlignment = Alignment.Bottom) {
                val small = minutes >= 100 || LocalDensity.current.fontScale > 1.05f
                Text("$minutes", color = colors.accent, fontSize = if (small) 28.sp else 38.sp,
                    fontWeight = FontWeight.Black, lineHeight = 40.sp, maxLines = 1)
                Text("MIN", color = colors.cardInkSoft.copy(alpha = 0.6f), fontSize = if (small) 16.sp else 30.sp,
                    fontWeight = FontWeight.Black, lineHeight = 40.sp, maxLines = 1)
            }
            if (goalMinutes > 0) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("/$goalMinutes", color = colors.cardInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("MIN", color = colors.cardInkSoft.copy(alpha = 0.6f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            stringResource(R.string.space_streak, streakDays),
            color = colors.cardInk, fontSize = AppType.Subhead, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomStart).padding(18.dp)
        )
    }
}

/** Seven rings for this week; read days get the orange tick. */
@Composable
internal fun WeekRings(colors: SpaceColors, readDays: List<Boolean>, todayIndex: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val summary = stringResource(R.string.space_weekly_progress, readDays.count { it })
    Row(
        modifier
            .semantics { contentDescription = summary }
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        readDays.forEachIndexed { i, read ->
            Canvas(Modifier.weight(1f, fill = false).size(22.dp)) {
                val r = size.minDimension / 2f
                if (read) {
                    drawCircle(colors.accent, r)
                    val tick = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.28f, size.height * 0.52f)
                        lineTo(size.width * 0.44f, size.height * 0.67f)
                        lineTo(size.width * 0.73f, size.height * 0.36f)
                    }
                    drawPath(tick, Color.White, style = Stroke(size.width * 0.1f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                } else {
                    drawCircle(colors.wallInk.copy(alpha = if (i == todayIndex) 0.75f else 0.4f), r - 1.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                }
            }
        }
    }
}

internal fun percentLabel(scale: Float): String = "${(scale * 100).roundToInt()}%"
