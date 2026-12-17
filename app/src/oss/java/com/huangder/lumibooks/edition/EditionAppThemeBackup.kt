package com.huangder.lumibooks.edition

import android.content.Context
import com.huangder.lumibooks.data.backup.AppThemeBackup
import java.io.File

internal object EditionAppThemeBackup {
    suspend fun capture(context: Context, staging: File): Map<String, File> =
        AppThemeBackup.stageStoredLibrary(context, staging)

    suspend fun restore(context: Context, files: Map<String, File>, apply: suspend () -> Unit) = apply()
}
