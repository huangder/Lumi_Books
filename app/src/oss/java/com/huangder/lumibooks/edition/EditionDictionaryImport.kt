package com.huangder.lumibooks.edition

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun EditionDictionaryImport(
    content: @Composable (importButton: (@Composable (Modifier) -> Unit)?) -> Unit
) = content(null)
