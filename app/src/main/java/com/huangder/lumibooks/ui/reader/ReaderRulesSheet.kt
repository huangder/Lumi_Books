package com.huangder.lumibooks.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.AppBottomSheet
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LiquidGlassSegmentedControl
import com.huangder.lumibooks.ui.components.appSheetMaxHeight
import com.huangder.lumibooks.ui.components.appSheetPadding
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.settings.RuleManagement
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType

/** The reader's rule sheets; each opens on its own and links only to its own management page. */
internal enum class ReaderRuleTab(val titleRes: Int, val managementCategory: String) {
    REPLACEMENT(R.string.rules_replacement, RuleManagement.REPLACEMENT),
    TOC(R.string.rules_toc, RuleManagement.TOC),
    HIGHLIGHT(R.string.rules_highlight, RuleManagement.HIGHLIGHT)
}

/**
 * The shared bottom container style for purification, TOC and highlight rules. Each kind opens
 * its own sheet; the header's Manage button opens that kind's settings page, where import,
 * export and batch deletion live. A pane that enters an editing step provides its own header.
 */
@Composable
internal fun ReaderRulesSheet(
    tab: ReaderRuleTab,
    onDismiss: () -> Unit,
    replacementPane: @Composable (modifier: Modifier, onEditingChange: (Boolean) -> Unit) -> Unit,
    tocPane: @Composable (modifier: Modifier, onEditingChange: (Boolean) -> Unit) -> Unit,
    highlightPane: @Composable (modifier: Modifier) -> Unit
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { editing = false }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = appSheetMaxHeight())
                .imePadding().padding(appSheetPadding())
        ) {
            if (!editing) {
                AppSheetHeader(
                    title = stringResource(tab.titleRes),
                    onClose = onDismiss,
                    actions = {
                        LiquidGlassButton(
                            onClick = { context.startActivity(RuleManagement.intent(context, tab.managementCategory)) },
                            compact = true,
                            tintedColor = AppColors.BgGray,
                            contentColor = AppColors.TextPrimary
                        ) {
                            Icon(AppIcons.Gear, null, Modifier.size(16.dp), tint = AppColors.TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.rules_manage), fontSize = AppType.Footnote,
                                fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                        }
                    }
                )
            }
            val paneModifier = Modifier.weight(1f, fill = false)
            when (tab) {
                ReaderRuleTab.REPLACEMENT -> replacementPane(paneModifier) { editing = it }
                ReaderRuleTab.TOC -> tocPane(paneModifier) { editing = it }
                ReaderRuleTab.HIGHLIGHT -> highlightPane(paneModifier)
            }
        }
    }
}
