package com.huangder.lumibooks.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery
import com.huangder.lumibooks.ui.animation.AppEasing
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.components.GroupedCard
import com.huangder.lumibooks.ui.components.GroupedRowDivider
import com.huangder.lumibooks.ui.components.GroupedSectionTitle
import com.huangder.lumibooks.ui.components.FloatingGlass
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.ProvideLiquidGlassBackdrop
import com.huangder.lumibooks.ui.components.SettingsIconTile
import com.huangder.lumibooks.ui.components.SettingsIconTileGap
import com.huangder.lumibooks.ui.components.SettingsIconTileSize
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionPreference
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SearchPillHeight = 52.dp
private val SearchPillMargin = AppSpace.sm
private val SearchWidth = 680.dp

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSearchLayout(
    entries: List<SettingsSearchEntry>,
    keyboardInsets: WindowInsets = WindowInsets.ime,
    overview: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val history = remember(context) { SettingsSearchHistory(context) }
    val index = remember(context, configuration, entries) { entries.map { IndexedSetting(context, it) } }
    var recents by remember(history) { mutableStateOf(history.load()) }
    var opened by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var requestKeyboard by remember { mutableStateOf(false) }
    val transition = remember { Animatable(if (opened) 1f else 0f) }
    val overviewState = rememberSaveableStateHolder()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val motion = LocalMotionPreference.current
    val animate = LocalMotionEnabled.current
    val backdrop = rememberLayerBackdrop().takeIf { LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current }
    val imeBottom = keyboardInsets.getBottom(LocalDensity.current)
    val bottomInsets = keyboardInsets.only(WindowInsetsSides.Bottom)

    fun hideKeyboard() {
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun closeSearch() {
        hideKeyboard()
        requestKeyboard = false
        opened = false
    }

    ConfigurableBackHandler(enabled = opened) {
        if (imeBottom > 0) hideKeyboard() else closeSearch()
    }
    LaunchedEffect(opened, animate) {
        val target = if (opened) 1f else 0f
        if (animate) {
            transition.animateTo(
                target,
                tween((300 * motion.visualDurationScale).roundToInt(), easing = AppEasing.Standard)
            )
        } else {
            transition.snapTo(target)
        }
        if (!opened) {
            query = ""
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(opened, requestKeyboard) {
        if (opened && requestKeyboard) {
            focusRequester.requestFocus()
            withFrameNanos { }
            keyboard?.show()
            requestKeyboard = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        val showSearch = opened || transition.isRunning || transition.value > 0f
        val insetDock = Modifier.navigationBarsPadding().windowInsetsPadding(bottomInsets)

        if (!opened || transition.value < 1f) {
            overviewState.SaveableStateProvider("settings-overview") {
                Box(
                    Modifier.fillMaxSize()
                        .then(if (opened) Modifier.semantics { hideFromAccessibility() } else Modifier)
                        .graphicsLayer { alpha = 1f - transition.value }
                        .then(backdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                ) {
                    overview()
                }
            }
        }

        if (showSearch) {
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = transition.value }
                    .background(AppColors.PageBg)
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .then(insetDock)
                    .padding(top = AppSpace.lg, bottom = SearchPillHeight + SearchPillMargin + AppSpace.sm)
            ) {
                SettingsSearchResults(
                    query = query,
                    index = index,
                    recentIds = recents,
                    listState = listState,
                    modifier = Modifier.align(Alignment.TopCenter).widthIn(max = SearchWidth).fillMaxWidth(),
                    onOpen = { item ->
                        hideKeyboard()
                        item.entry.open { recents = history.record(item.id) }
                    }
                )
            }
        }

        val launcherBackdrop = backdrop.takeIf { !opened || transition.value < 1f }
        ProvideLiquidGlassBackdrop(launcherBackdrop) {
            SettingsSearchPill(
                expanded = opened,
                query = query,
                focusRequester = focusRequester,
                onQueryChange = {
                    query = it
                    scope.launch { listState.scrollToItem(0) }
                },
                onSearch = { hideKeyboard() },
                onDismiss = { closeSearch() },
                onOpen = {
                    requestKeyboard = true
                    opened = true
                },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .then(insetDock)
                    .padding(start = AppSpace.page, end = AppSpace.page, bottom = SearchPillMargin)
                    .widthIn(max = SearchWidth)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SettingsSearchPill(
    expanded: Boolean,
    query: String,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier
) {
    val hint = stringResource(R.string.settings_search_hint)
    val discovery = discovery()
    val glass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    LiquidGlassSurface(
        controlEdge = glass,
        floatingGlass = FloatingGlass.Search,
        shape = CircleShape,
        fallbackColor = AppColors.CardBg,
        modifier = if (glass) modifier else modifier.shadow(5.dp, CircleShape, ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow),
        interactive = !expanded,
        pressFeedbackEnabled = false
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(SearchPillHeight)
                .then(
                    if (expanded) Modifier.testTag("settings-search-field")
                    else Modifier.testTag("settings-search-launcher").clickable(role = Role.Button) {
                        discovery.read(NewFeature.SETTINGS_SEARCH)
                        onOpen()
                    }
                )
                .padding(start = AppSpace.md, end = if (expanded) AppSpace.xs else AppSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(AppIcons.MagnifyingGlass, contentDescription = null, modifier = Modifier.size(22.dp), tint = AppColors.TextSecondary)
            Spacer(Modifier.width(AppSpace.sm))
            if (expanded) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester)
                        .semantics { contentDescription = hint }.testTag("settings-search-input"),
                    singleLine = true,
                    textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = AppType.Body),
                    cursorBrush = SolidColor(AppColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    decorationBox = { field ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) SearchHint(hint)
                            field()
                        }
                    }
                )
                IconButton(onClick = if (query.isEmpty()) onDismiss else ({ onQueryChange("") })) {
                    Icon(
                        AppIcons.X,
                        contentDescription = stringResource(if (query.isEmpty()) R.string.close else R.string.clear),
                        tint = AppColors.TextSecondary
                    )
                }
            } else {
                SearchHint(hint)
                FeatureMark(NewFeature.SETTINGS_SEARCH, Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun SearchHint(hint: String) {
    Text(hint, color = AppColors.TextSecondary, fontSize = AppType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SettingsSearchResults(
    query: String,
    index: List<IndexedSetting>,
    recentIds: List<String>,
    listState: LazyListState,
    modifier: Modifier,
    onOpen: (IndexedSetting) -> Unit
) {
    val matches = remember(index, query) { findSettings(index, query) }
    val recent = remember(index, recentIds) {
        val byId = index.associateBy(IndexedSetting::id)
        recentIds.mapNotNull(byId::get)
    }
    val suggestions = remember(index, recent) {
        val recentIdsSet = recent.map { it.id }.toSet()
        suggestedSettings.mapNotNull { title ->
            index.firstOrNull { it.entry.title == title && it.id !in recentIdsSet }
        }
    }
    LazyColumn(
        modifier = modifier.testTag("settings-search-results"),
        state = listState,
        contentPadding = PaddingValues(bottom = AppSpace.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
    ) {
        if (query.isBlank()) {
            if (suggestions.isNotEmpty()) {
                item("suggestions-title") { GroupedSectionTitle(stringResource(R.string.settings_search_suggestions)) }
                item("suggestions") { SettingsSearchGroup(suggestions, onOpen) }
            }
            if (recent.isNotEmpty()) {
                item("recents-title") { GroupedSectionTitle(stringResource(R.string.settings_search_recents)) }
                item("recents") { SettingsSearchGroup(recent, onOpen) }
            }
        } else if (matches.isEmpty()) {
            item("no-results") { GroupedSectionTitle(stringResource(R.string.search_no_results)) }
        } else {
            item("matches") {
                SettingsSearchGroup(matches, onOpen)
            }
        }
    }
}

@Composable
private fun SettingsSearchGroup(settings: List<IndexedSetting>, onOpen: (IndexedSetting) -> Unit) {
    GroupedCard {
        settings.forEachIndexed { position, item ->
            if (position > 0) GroupedRowDivider(startInset = AppSpace.md + SettingsIconTileGap + SettingsIconTileSize)
            SettingsSearchResult(item, onOpen)
        }
    }
}

@Composable
private fun SettingsSearchResult(item: IndexedSetting, onOpen: (IndexedSetting) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onOpen(item) }
            .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(item.entry.icon, item.entry.color)
        Spacer(Modifier.width(SettingsIconTileGap))
        Column {
            Text(item.title, color = AppColors.TextPrimary, fontSize = AppType.Body, fontWeight = FontWeight.Medium)
            if (item.path.isNotEmpty()) {
                Text(item.path, color = AppColors.TextSecondary, fontSize = AppType.Caption)
            }
        }
    }
}
