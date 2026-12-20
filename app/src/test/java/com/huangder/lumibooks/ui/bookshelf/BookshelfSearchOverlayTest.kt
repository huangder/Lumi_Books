package com.huangder.lumibooks.ui.bookshelf

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w360dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookshelfSearchOverlayTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun shortResultsCoverTheUnblurredShelfToTheBottom() {
        lateinit var view: View
        var expected = 0
        val books = (1..3).map {
            Book(id = "$it", title = "Match $it", author = "Author", filePath = "$it.epub",
                coverPath = null, format = BookFormat.EPUB, lastReadTime = 0L,
                readingProgress = 0f, createdAt = 0L)
        }
        compose.setContent {
            EBookReaderTheme(appTheme = "lumi", eInkMode = true) {
                view = LocalView.current
                expected = AppColors.WindowBg.toArgb()
                Box(Modifier.fillMaxSize().background(Color.Magenta)) {
                    BookshelfSearchOverlay(
                        visible = true, shelfBlurred = false, backgroundProgress = { 1f },
                        query = "Match", books = books, tagNamesByBook = emptyMap(),
                        expandedBookId = null, deletingBookIds = emptySet(), syncedBookIds = emptySet(),
                        downloadStates = emptyMap(), launcherBounds = Rect.Zero,
                        onQueryChange = {}, onDismiss = {}, onExpandedBookChange = {}, onBookClick = {},
                        onEditInfo = {}, onBookDetails = {}, onMoveToFolder = {}, onDelete = {},
                        onFavorite = {}, onCustomCover = {}, onRemoveCustomCover = {}, onTags = {},
                        onBookmarksNotes = {}, onExportBook = {}, onToggleReadStatus = {}
                    )
                }
            }
        }
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                assertEquals(expected, bitmap.getPixel(view.width / 2, view.height * 9 / 10))
            } finally {
                bitmap.recycle()
            }
        }
    }
}
