package com.huangder.lumibooks.ui.bookshelf

import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog

@Composable
internal fun BackupFileDialog(book: Book, onDismiss: () -> Unit, onChoose: () -> Unit) {
    val context = LocalContext.current
    LiquidGlassAlertDialog(
        onDismissRequest = onDismiss,
        titleText = book.title,
        text = { Text(stringResource(R.string.backup_file_message, book.format.name)) },
        actions = buildList {
            add(AppDialogAction(stringResource(R.string.backup_file_choose), onChoose, AppDialogActionRole.Primary))
            if (!book.isHidden) {
                add(AppDialogAction(stringResource(R.string.bookmarks_notes), {
                    onDismiss()
                    context.startActivity(Intent(context, BookNotesActivity::class.java)
                        .putExtra(BookNotesActivity.EXTRA_BOOK_ID, book.id))
                }))
            }
            add(AppDialogAction(stringResource(R.string.cancel), onDismiss, AppDialogActionRole.Cancel))
        }
    )
}
