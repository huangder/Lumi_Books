package com.huangder.lumibooks.ui.space.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.animation.cardPressEffect
import com.huangder.lumibooks.ui.components.LumiTextField
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily

/**
 * Pick a book from the library to pin on the wall. Books already up show a tick; books taken
 * down earlier (or never pinned) can be put back. Recently read first, then the rest by title.
 */
@Composable
internal fun ComposerBookSheet(
    visible: Boolean,
    books: List<Book>,
    onWall: Set<String>,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onPick: (Book) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val sorted = remember(books) {
        val (read, unread) = books.partition { it.lastReadTime > 0L }
        read.sortedByDescending { it.lastReadTime } + unread.sortedBy { it.title }
    }
    val shown = remember(sorted, query) {
        val q = query.trim()
        if (q.isEmpty()) sorted
        else sorted.filter { it.title.contains(q, ignoreCase = true) || it.author.contains(q, ignoreCase = true) }
    }
    SpaceSheetScaffold(
        visible = visible,
        title = stringResource(R.string.space_book),
        colors = colors,
        glass = glass,
        onDismiss = onDismiss
    ) {
        LumiTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.space_book_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad)
        )
        Spacer(Modifier.height(AppSpace.md))
        if (shown.isEmpty()) {
            Text(
                stringResource(if (books.isEmpty()) R.string.space_book_empty else R.string.space_book_no_match),
                color = AppColors.TextSecondary, fontSize = AppType.BodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad, vertical = AppSpace.xl)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 92.dp),
                contentPadding = PaddingValues(start = ComposerSidePad, end = ComposerSidePad, bottom = AppSpace.lg),
                horizontalArrangement = Arrangement.spacedBy(AppSpace.md),
                verticalArrangement = Arrangement.spacedBy(AppSpace.md),
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)
            ) {
                items(shown, key = { it.id }) { book ->
                    BookCell(book, pinned = book.id in onWall, colors = colors) { onPick(book) }
                }
            }
        }
    }
}

@Composable
private fun BookCell(book: Book, pinned: Boolean, colors: SpaceColors, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .cardPressEffect()
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.7f)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (colors.eInk) Modifier.border(1.dp, Color.Black, shape) else Modifier.shadow(6.dp, shape, spotColor = Color.Black.copy(alpha = 0.3f)))
                    .clip(shape)
                    .background(AppColors.BgGray),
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
                        book.title, color = AppColors.TextPrimary, fontSize = AppType.Caption, fontFamily = resolveAppFontFamily(KaiTi),
                        maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(AppSpace.xs)
                    )
                }
            }
            if (pinned) {
                // Already on the wall.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (colors.eInk) Color.Black else AppColors.Accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Check, contentDescription = stringResource(R.string.space_book_on_wall), tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            book.title, color = AppColors.TextPrimary, fontSize = AppType.Caption,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
        )
    }
}
