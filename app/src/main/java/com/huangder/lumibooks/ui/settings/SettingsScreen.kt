package com.huangder.lumibooks.ui.settings
import androidx.compose.foundation.layout.widthIn
import com.huangder.lumibooks.ui.theme.usesFlatLumiChrome
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.heightIn
import com.huangder.lumibooks.ui.components.lumiRowClickable
import com.huangder.lumibooks.ui.icons.AppIcons

import com.huangder.lumibooks.ui.components.lumiCardSurface
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.huangder.lumibooks.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import coil.compose.AsyncImage
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.components.LiquidGlassDialog
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.huangder.lumibooks.ui.components.DisclosureChevron
import com.huangder.lumibooks.ui.components.GroupedCard
import com.huangder.lumibooks.ui.theme.cardOutline
import com.huangder.lumibooks.ui.components.GroupedRowDivider
import com.huangder.lumibooks.ui.components.SettingsIconTile
import com.huangder.lumibooks.ui.components.SettingsIconTileGap
import com.huangder.lumibooks.ui.components.SettingsIconTileSize
import com.huangder.lumibooks.ui.components.SettingsTileColors
import com.huangder.lumibooks.edition.editionSettingsSearchEntries
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassCapability

// ─── 设置主页（分类列表）────────────────────────────────────────

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 昵称编辑对话框状态
    var showNicknameDialog by remember { mutableStateOf(false) }

    // 头像选择
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            scope.launch {
                val avatarPath = withContext(Dispatchers.IO) {
                    runCatching {
                        val avatarDir = File(context.filesDir, "avatars").apply { mkdirs() }
                        val avatarFile = File(avatarDir, "avatar.jpg")
                        val temporaryFile = File(avatarDir, "avatar.jpg.tmp")
                        try {
                            val input = context.contentResolver.openInputStream(selectedUri)
                                ?: error("Unable to open selected image")
                            input.use { source ->
                                temporaryFile.outputStream().use { output -> source.copyTo(output) }
                            }
                            if (!temporaryFile.exists() || temporaryFile.length() <= 0L) {
                                error("Selected image is empty")
                            }
                            if (avatarFile.exists() && !avatarFile.delete()) {
                                error("Unable to replace avatar")
                            }
                            if (!temporaryFile.renameTo(avatarFile)) {
                                temporaryFile.copyTo(avatarFile, overwrite = true)
                                temporaryFile.delete()
                            }
                            avatarFile.absolutePath
                        } catch (error: Throwable) {
                            temporaryFile.delete()
                            throw error
                        }
                    }.getOrNull()
                }
                if (avatarPath != null) {
                    viewModel.saveAvatar(avatarPath)
                } else {
                    Toast.makeText(context, R.string.epub_image_save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val selectAvatar: () -> Boolean = remember(photoPicker, context) {
        {
            runCatching {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }.onFailure {
                Toast.makeText(context, R.string.epub_image_load_failed, Toast.LENGTH_SHORT).show()
            }.isSuccess
        }
    }
    val glass = LocalLiquidGlassCapability.current
    val editionEntries = editionSettingsSearchEntries()
    val showAccentColor = uiState.appTheme != "material3" && !uiState.eInkModeEnabled
    val showGlass = uiState.appTheme == "liquid_glass" && !uiState.eInkModeEnabled && glass.supported
    val showWebdavSync = uiState.webdavConfig.enabled && uiState.webdavHasToken
    val searchEntries = remember(context, showAccentColor, showGlass, glass.hdrSupported, showWebdavSync, selectAvatar, editionEntries) {
        settingsSearchCatalog(
            context, showAccentColor, showGlass, glass.hdrSupported, showWebdavSync,
            onEditNickname = { showNicknameDialog = true },
            onSelectAvatar = selectAvatar
        ) + editionEntries
    }
    AdaptiveSettingsOverview(
        onBack = onNavigateBack,
        searchEntries = searchEntries,
        actions = {
            LiquidGlassIconButton(
                imageVector = AppIcons.ChatCircle,
                contentDescription = stringResource(R.string.notice_history_title),
                onClick = { context.startActivity(DetailActivity.createIntent(context, NOTICE_HISTORY_CATEGORY)) }
            )
        },
        overview = {
            Spacer(Modifier.height(AppSpace.sm))

                // 头像快捷入口
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpace.page)
                        .padding(bottom = AppSpace.lg)
                        .shadow(8.dp, AppRoundedCornerShape(AppRadius.lg), ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow)
                        .clip(AppRoundedCornerShape(AppRadius.lg))
                        .lumiCardSurface(shape = AppRoundedCornerShape(AppRadius.lg))
                        .padding(horizontal = AppSpace.md, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                // 头像——点击打开相册
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(AppColors.BgGray)
                        .border(1.dp, AppColors.Divider, CircleShape)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { selectAvatar() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.avatarUri != null) {
                        AsyncImage(
                            model = File(uiState.avatarUri!!),
                            contentDescription = stringResource(R.string.avatar),
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            AppIcons.UserCircle,
                            stringResource(R.string.default_avatar),
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }
                Spacer(Modifier.width(AppSpace.md))
                // 昵称——点击编辑昵称
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { showNicknameDialog = true }
                        )
                ) {
                    Text(uiState.nickname, fontSize = AppType.Section, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.tap_to_change_nickname), fontSize = AppType.Footnote, color = AppColors.TextSecondary)
                }
                DisclosureChevron()
            }

                com.huangder.lumibooks.edition.EditionMembershipEntry()

                CategoryItem(AppIcons.Tile.Folders, stringResource(R.string.authorized_folders_title), tileColor = SettingsTileColors.Blue) {
                    context.startActivity(Intent(context, AuthorizedFoldersActivity::class.java))
                }
                Spacer(Modifier.height(AppSpace.lg))

                com.huangder.lumibooks.edition.EditionTagManagementSettingsEntry()

        },
        preferences = {
                // 分类列表：按设置域分组，组内使用细分隔线保持扫描节奏。
                SettingsCategoryGroup {
                    CategoryItem(AppIcons.Tile.Reading, stringResource(R.string.title_reading_settings), showRuleBadge = true, grouped = true, tileColor = SettingsTileColors.Orange) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "reading"))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.Display, stringResource(R.string.category_display), grouped = true, tileColor = SettingsTileColors.Blue) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "display"))
                    }
                    SettingsTileDivider()
                    // iOS Settings shows the current choice before the chevron.
                    CategoryItem(AppIcons.Tile.Language, stringResource(R.string.category_language), grouped = true, tileColor = SettingsTileColors.Gray,
                        value = com.huangder.lumibooks.util.LocaleHelper.LANGUAGE_DISPLAY_NAMES[uiState.appLanguage]) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "language"))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.Privacy, stringResource(R.string.category_privacy), grouped = true, tileColor = SettingsTileColors.Indigo) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "privacy"))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.Storage, stringResource(R.string.category_storage), grouped = true, tileColor = SettingsTileColors.Green) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "storage"))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.Backup, stringResource(R.string.category_backup), grouped = true, tileColor = SettingsTileColors.Teal) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "backup"))
                    }
                }
                Spacer(Modifier.height(AppSpace.lg))
                SettingsCategoryGroup {
                    CategoryItem(AppIcons.Tile.Services, stringResource(R.string.category_third_party_services), grouped = true, tileColor = SettingsTileColors.Cyan) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "third_party_services"))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.About, stringResource(R.string.category_about), grouped = true, tileColor = SettingsTileColors.Gray) {
                        context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "about"))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.Sponsor, stringResource(R.string.category_sponsor), grouped = true, tileColor = SettingsTileColors.Pink) {
                        context.startActivity(Intent(context, SponsorActivity::class.java))
                    }
                    SettingsTileDivider()
                    CategoryItem(AppIcons.Tile.Feedback, stringResource(R.string.category_feedback), grouped = true, tileColor = SettingsTileColors.Red) {
                        context.startActivity(Intent(context, FeedbackActivity::class.java))
                    }
                }
                androidx.compose.material3.TextButton(
                    onClick = { viewModel.saveSpaceHomeEnabled(!uiState.spaceHomeEnabled) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpace.page)
                ) {
                    Text(
                        stringResource(if (uiState.spaceHomeEnabled) R.string.space_switch_classic else R.string.space_switch_space),
                        color = AppColors.Accent, fontSize = AppType.BodySmall
                    )
                }
        }
    )

    // ── 昵称编辑对话框（卡片风格） ──
    if (showNicknameDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showNicknameDialog = false },
            modifier = Modifier.imePadding(),
            backgroundScrimColor = Color.Black.copy(alpha = 0.20f),
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.huangder.lumibooks.ui.components.EditInputDialog(
                        title = stringResource(R.string.edit_nickname),
                        fields = listOf(
                            Triple(stringResource(R.string.nickname_label), "", uiState.nickname)
                        ),
                        onBack = { showNicknameDialog = false },
                        onConfirm = { values ->
                            viewModel.saveNickname(values[0])
                            showNicknameDialog = false
                        }
                    )
        }
    }
}

@Composable
fun ThirdPartyServicesDetail(viewModel: SettingsViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    SettingsSectionTitle(stringResource(R.string.settings_section_services_reading), "services_reading")
    SettingsCategoryGroup {
        CategoryItem(
            label = stringResource(R.string.dictionary_title),
            supportingText = stringResource(R.string.dictionary_management_intro),
            grouped = true
        ) {
            com.huangder.lumibooks.dictionary.openDictionarySettings(context)
        }
        SettingsGroupDivider()
        CategoryItem(
            label = stringResource(R.string.translation_title),
            supportingText = stringResource(R.string.translation_description),
            grouped = true
        ) {
            com.huangder.lumibooks.translation.openTranslationSettings(context)
        }
        SettingsGroupDivider()
        CategoryItem(
            label = stringResource(R.string.category_mineru),
            supportingText = when (uiState.mineruMode) {
                "agent" -> stringResource(R.string.mineru_mode_agent_short)
                "precise" -> stringResource(R.string.mineru_mode_precise_short)
                else -> stringResource(R.string.mineru_not_configured)
            },
            grouped = true
        ) {
            context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "mineru"))
        }
    }

    Spacer(Modifier.height(AppSpace.sm))
    SettingsSectionTitle(stringResource(R.string.settings_section_services_listening), "services_listening")
    SettingsCategoryGroup {
        CategoryItem(
            label = stringResource(R.string.category_external_tts),
            supportingText = when {
                uiState.externalTtsSettings.enabled &&
                    uiState.ttsProviderSelection == com.huangder.lumibooks.tts.TtsProviderSelection.AiModel ->
                    stringResource(R.string.external_tts_selected_status)
                uiState.externalTtsSettings.enabled ->
                    stringResource(R.string.external_tts_configured_status)
                else -> stringResource(R.string.external_tts_not_configured)
            },
            grouped = true
        ) {
            context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "external_tts"))
        }
    }

    Spacer(Modifier.height(AppSpace.sm))
    SettingsSectionTitle(stringResource(R.string.settings_section_services_sync), "services_sync")
    SettingsCategoryGroup {
        CategoryItem(
            label = stringResource(R.string.category_webdav),
            supportingText = when {
                uiState.webdavConfig.enabled -> stringResource(R.string.webdav_enabled_status)
                else -> stringResource(R.string.webdav_not_configured)
            },
            grouped = true
        ) {
            context.startActivity(Intent(context, DetailActivity::class.java).putExtra("category", "webdav"))
        }
        SettingsGroupDivider()
        CategoryItem(
            icon = AppIcons.Globe,
            label = stringResource(R.string.remote_library_opds_title),
            supportingText = stringResource(R.string.remote_library_settings_opds_summary),
            grouped = true
        ) {
            context.startActivity(com.huangder.lumibooks.ui.home.remote.RemoteLibraryActivity.createIntent(
                context, com.huangder.lumibooks.data.remote.RemoteSourceType.OPDS, null
            ))
        }
        SettingsGroupDivider()
        CategoryItem(
            icon = AppIcons.Cloud,
            label = stringResource(R.string.remote_library_webdav_title),
            supportingText = stringResource(R.string.remote_library_settings_webdav_summary),
            grouped = true
        ) {
            context.startActivity(com.huangder.lumibooks.ui.home.remote.RemoteLibraryActivity.createIntent(
                context, com.huangder.lumibooks.data.remote.RemoteSourceType.WEBDAV, null
            ))
        }
    }
}

// ─── 分类条目 ──────────────────────────────────────────────────

@Composable
internal fun CategoryItem(
    icon: ImageVector? = null,
    label: String,
    supportingText: String? = null,
    grouped: Boolean = false,
    tileColor: Color? = null,
    value: String? = null,
    showRuleBadge: Boolean = false,
    onClick: () -> Unit
) {
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val shape = if (expressive && grouped) MaterialTheme.shapes.small else AppRoundedCornerShape(AppRadius.lg)
    val scheme = MaterialTheme.colorScheme
    val surface = when {
        expressive -> Modifier
            .then(if (grouped) Modifier else Modifier.cardOutline(shape))
            .clip(shape).background(scheme.surfaceContainerHigh)
        grouped -> Modifier
        else -> Modifier.clip(shape).lumiCardSurface(shape = shape)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (grouped) Modifier else Modifier.padding(horizontal = AppSpace.page, vertical = 1.dp))
            .then(if (grouped || flat || expressive) Modifier else Modifier.shadow(8.dp, shape,
                ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow))
            .then(surface)
            .lumiRowClickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(
                horizontal = AppSpace.md,
                vertical = if (icon != null && tileColor != null) 11.dp else AppSpace.md
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null && tileColor != null) {
            SettingsIconTile(icon, tileColor)
            Spacer(Modifier.width(SettingsIconTileGap))
        } else if (icon != null) {
            Icon(icon, null, tint = AppColors.TextSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(AppSpace.md))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = AppType.Body,
                    fontWeight = if (expressive || flat) FontWeight.Medium else FontWeight.Normal,
                    color = AppColors.TextPrimary)
                if (showRuleBadge) {
                    val model = com.huangder.lumibooks.ui.discovery()
                    if (model.unread("cleanup") || model.unread("toc"))
                        com.huangder.lumibooks.ui.FeatureMark("", dot = true)
                }
            }
            if (supportingText != null) {
                Spacer(Modifier.height(2.dp))
                Text(supportingText, fontSize = AppType.Caption, color = AppColors.TextSecondary)
            }
        }
        if (value != null) {
            Text(value, fontSize = AppType.BodySmall, color = AppColors.TextSecondary, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = AppSpace.sm, end = AppSpace.xs).widthIn(max = 160.dp))
        }
        DisclosureChevron()
    }
}

@Composable
private fun SettingsCategoryGroup(content: @Composable () -> Unit) {
    when {
        LocalUseMaterial3Theme.current -> {
            val shape = MaterialTheme.shapes.extraLarge
            Column(Modifier.fillMaxWidth().padding(horizontal = AppSpace.page).cardOutline(shape).clip(shape)) {
                content()
            }
        }
        usesFlatLumiChrome() -> {
            val shape = AppRoundedCornerShape(AppRadius.lg)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = AppSpace.page)
                    .clip(shape).lumiCardSurface(shape = shape, fallbackOutline = AppColors.Divider)
            ) { content() }
        }
        else -> GroupedCard { content() }
    }
}

@Composable
private fun SettingsGroupDivider() {
    if (LocalUseMaterial3Theme.current) Spacer(Modifier.height(2.dp))
    else GroupedRowDivider(startInset = 54.dp)
}

/** Divider of tiled rows, aligned with the label after the tile. */
@Composable
private fun SettingsTileDivider() {
    if (LocalUseMaterial3Theme.current) Spacer(Modifier.height(2.dp))
    else GroupedRowDivider(startInset = AppSpace.md + SettingsIconTileSize + SettingsIconTileGap)
}
