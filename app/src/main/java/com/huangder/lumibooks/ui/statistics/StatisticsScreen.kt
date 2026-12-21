package com.huangder.lumibooks.ui.statistics

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.huangder.lumibooks.R
import com.huangder.lumibooks.edition.EditionReadingJournalCard
import com.huangder.lumibooks.edition.EditionReadingReviewEntry
import com.huangder.lumibooks.edition.EditionVocabularyStatisticsCard
import com.huangder.lumibooks.edition.editionHasForeignLanguageMode
import com.huangder.lumibooks.edition.editionHasReadingJournal
import com.huangder.lumibooks.ui.animation.OverscrollBounce
import com.huangder.lumibooks.ui.animation.mainTabEntrance
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.bookshelf.AnnotationFeedActivity
import com.huangder.lumibooks.ui.components.*
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.navigation.LocalMainTabBackground
import com.huangder.lumibooks.ui.statistics.report.*
import com.huangder.lumibooks.ui.theme.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate

internal fun StatisticsSelection.reportPeriod(today: LocalDate): ReadingReportPeriod = when (scope) {
    StatisticsScope.ALL -> ReadingReportPeriod(ReadingReportKind.MONTH, today.year, today.monthValue - 1)
    StatisticsScope.WEEK -> range(today).start.let { ReadingReportPeriod(ReadingReportKind.WEEK, it.year, it.monthValue - 1, it.dayOfMonth) }
    StatisticsScope.MONTH -> ReadingReportPeriod(ReadingReportKind.MONTH, year, month0)
    StatisticsScope.YEAR -> ReadingReportPeriod(ReadingReportKind.YEAR, year)
}

/** Subtitle under the period title: "Through Nov 4" while the period is still running. */
@Composable internal fun periodSubtitle(period: StatisticsPeriod, today: LocalDate): String? =
    if (today in period.start..period.endInclusive)
        stringResource(R.string.insights_through, shortDate(today, today)) else null

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun StatisticsScreen(
    onMessage: (String) -> Unit = {},
    viewModel: StatisticsViewModel = hiltViewModel(),
    onStartupContentDrawn: (() -> Unit)? = null,
    readingReviewEntry: @Composable (ReadingReportPeriod, Boolean) -> Unit = { period, compact ->
        EditionReadingReviewEntry(period, compact)
    },
    readingJournalCard: (@Composable () -> Unit)? =
        if (editionHasReadingJournal) {{ EditionReadingJournalCard() }} else null,
    vocabularyCard: (@Composable () -> Unit)? =
        if (editionHasForeignLanguageMode) {{ EditionVocabularyStatisticsCard() }} else null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigation = LocalMainNavigationInsets.current
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(state.error) { state.error?.let(onMessage) }
    val today = LocalDate.now()
    // Keep the previous figures on screen while a new period loads instead of flashing a spinner.
    // Figures switch directly to the loaded values; bars retain their transition.
    val lastLoaded = remember { arrayOfNulls<StatisticsUiState>(1) }
    if (state.insights != null) lastLoaded[0] = state
    val shown = if (state.insights != null) state else lastLoaded[0].takeIf { state.error == null }
    val data = shown?.insights
    val charts = shown?.charts
    val stale by animateFloatAsState(if (shown != null && shown !== state) .55f else 1f,
        VisualMotion.tween(180), label = "statisticsStale")
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val tabBackdrop = LocalMainTabBackground.current?.backdrop
    val controlsBackdrop = tabBackdrop ?: rememberLayerBackdrop()
    val reportStartupDraw = if (onStartupContentDrawn != null &&
        ((data != null && charts != null) || state.error != null)
    ) {
        Modifier.drawWithContent {
            drawContent()
            onStartupContentDrawn()
        }
    } else Modifier
    Box(reportStartupDraw.fillMaxSize()) {
        if (tabBackdrop == null) {
            // Sample a sibling background to keep the glass controls out of their own capture.
            Box(Modifier.fillMaxSize()
                .then(if (isLiquidGlass) Modifier.layerBackdrop(controlsBackdrop) else Modifier)
                .background(AppColors.PageBg)) {
                val glow = listOf(insightsAccent(), hue(InsightsHue.Indigo), hue(InsightsHue.Teal))
                AmbientGlow(glow, intensity = .8f,
                    scrollOffset = { if (listState.firstVisibleItemIndex > 0) Float.MAX_VALUE else listState.firstVisibleItemScrollOffset.toFloat() })
            }
        }
        ProvideLiquidGlassBackdrop(controlsBackdrop.takeIf { isLiquidGlass }) {
            OverscrollBounce(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.padding(start = navigation.start).widthIn(max = 840.dp).fillMaxWidth().align(Alignment.TopCenter),
                    state = listState,
                    contentPadding = PaddingValues(start = AppSpace.lg, end = AppSpace.lg,
                        bottom = (if (navigation.bottomBar) 140.dp else 64.dp) + navigation.bottomAccessory),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item("header") {
                        Box(Modifier.mainTabEntrance()) {
                            // Shared main-tab header: titles on Home, Library and Statistics sit at one height.
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                // If title + labelled review button don't fit (large fonts), the button turns icon-only.
                                val title = stringResource(R.string.stats_title)
                                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                                val density = androidx.compose.ui.platform.LocalDensity.current
                                val titleFont = resolveAppFontFamily(KaiTi)
                                val titleWidth = with(density) { measurer.measure(title, androidx.compose.ui.text.TextStyle(
                                    fontSize = AppType.Display, fontWeight = FontWeight.Bold, fontFamily = titleFont)).size.width.toDp() }
                                val buttonWidth = with(density) { measurer.measure(stringResource(R.string.insights_review),
                                    androidx.compose.ui.text.TextStyle(fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold)).size.width.toDp() } + 64.dp
                                val compact = titleWidth + buttonWidth + 16.dp > maxWidth
                                MainTabHeader(eyebrow = insightsDate(today, "MMMMdEEEE"), horizontalPadding = 0.dp,
                                    modifier = Modifier.padding(bottom = AppSpace.sm),
                                    trailing = { readingReviewEntry(state.selection.reportPeriod(today), compact) }) {
                                    MainTabTitle(title)
                                }
                            }
                        }
                    }
                    item("tabs") {
                        Box(Modifier.mainTabEntrance()) {
                            ScopeSelector(state.selection.scope, viewModel::selectScope, edgeBleed = AppSpace.lg)
                        }
                    }
                    if (state.selection.scope != StatisticsScope.ALL) item("period") {
                        val range = state.selection.range(today)
                        PeriodNavigation(periodLabel(range), state.selection.shift(1, today) != state.selection,
                            { viewModel.shift(-1) }, { viewModel.shift(1) }, subtitle = periodSubtitle(range, today))
                    }
                    if (shown == null || data == null || charts == null) item("placeholder") {
                        if (state.error == null) {
                            DeferredLoadingIndicator(Modifier.fillMaxWidth().padding(vertical = 48.dp))
                        }
                        else EmptyState(stringResource(R.string.insights_load_failed), Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            icon = AppIcons.ChartBar)
                    } else {
                        val scope = shown.selection.scope
                        val dim = Modifier.graphicsLayer { alpha = stale }
                        item("summary") {
                            Box(dim) {
                                InsightsSummary(data, shown.comparison, allTime = scope == StatisticsScope.ALL) {
                                    when (scope) {
                                        StatisticsScope.ALL -> {
                                            InsightLabel(stringResource(R.string.insights_recent_thirty))
                                            ActivityBars(charts.bars) { selectedDay = it }
                                        }
                                        StatisticsScope.YEAR -> {
                                            InsightLabel(stringResource(R.string.insights_monthly_activity))
                                            ActivityBars(charts.bars, monthly = true)
                                        }
                                        else -> ActivityBars(charts.bars) { selectedDay = it }
                                    }
                                }
                            }
                        }
                        item("metrics") { Box(dim) { InsightsMetrics(data, scope == StatisticsScope.ALL) } }
                        if (readingJournalCard != null || vocabularyCard != null) item("statistics-shortcuts") {
                            StatisticsShortcutCards(readingJournalCard, vocabularyCard)
                        }
                        val calendar = charts.calendar
                        if (calendar != null) item("calendar") {
                            Box(dim) {
                                InsightsCard(stringResource(R.string.insights_distribution), icon = AppIcons.ChartBar, tint = InsightsHue.Green) {
                                    ActivityCalendar(calendar, data.daily) { selectedDay = it }
                                }
                            }
                        }
                        item("habits") { Box(dim) { ActivityBreakdown(data) } }
                        item("annotations") { Box(dim) { AnnotationInsights(data.annotations) { AnnotationFeedActivity.start(context) } } }
                        item("books") { Box(dim) { TopBooksCard(data, 5) } }
                        item("streak") { Box(dim) { ReadingHighlights(data, scope == StatisticsScope.ALL) } }
                    }
                }
            }
            selectedDay?.let { ReadingDaySheet(it, onDismiss = { selectedDay = null }) }
        }
    }
}

@Composable
internal fun StatisticsShortcutCards(
    journal: (@Composable () -> Unit)?,
    vocabulary: (@Composable () -> Unit)?
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 432.dp).fillMaxWidth()) {
            val gap = 12.dp
            val minimumHeight = (maxWidth - gap) / 2 * 0.94f
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                val cards = listOfNotNull(journal, vocabulary)
                cards.forEach { card ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = minimumHeight),
                        propagateMinConstraints = true
                    ) { card() }
                }
                // A lone card keeps its half-width square instead of stretching into a banner.
                if (cards.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun StatisticsShortcutCard(
    title: String,
    icon: ImageVector,
    tint: Color,
    detail: String? = null,
    newFeature: NewFeature? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val iconTint = hue(tint)
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && LocalMotionEnabled.current) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "shortcutCardPress"
    )
    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .insightsCardSurface()
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick
            )
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(icon, null, Modifier.size(22.dp), tint = iconTint)
            }
            Spacer(Modifier.weight(1f))
            newFeature?.let { FeatureMark(it, Modifier.padding(end = 6.dp)) }
            ControlIcon(AppIcons.CaretRight, null, Modifier.size(16.dp), tint = AppColors.TextSecondary.copy(alpha = 0.55f))
        }
        // Title and detail sit at the bottom of the square, whatever its height.
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        Text(
            title,
            color = AppColors.TextPrimary,
            fontSize = AppType.Body,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (detail != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                detail,
                color = AppColors.TextSecondary,
                fontSize = AppType.Footnote,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
