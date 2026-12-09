package com.huangder.lumibooks.ui.reader

import android.content.Context
import android.util.Log
import com.huangder.lumibooks.util.BookFileAccess
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal data class PdfOutlineEntry(val title: String, val depth: Int, val pageIndex: Int?)

internal suspend fun loadPdfOutline(context: Context, location: String): List<PdfOutlineEntry> =
    withContext(Dispatchers.IO) {
        try {
            BookFileAccess.openSeekable(context, location).use { source ->
                ensureActive()
                val memory = MemoryUsageSetting.setupMixed(32L * 1024 * 1024).apply {
                    tempDir = context.cacheDir
                }
                PDDocument.load(File(source.path), memory).use { it.readOutline() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PdfOutline", "Unable to read PDF outline", error)
            emptyList()
        }
    }

private suspend fun PDDocument.readOutline(): List<PdfOutlineEntry> {
    val catalog = documentCatalog
    val firstItem = catalog.documentOutline?.firstChild ?: return emptyList()
    val pageCount = numberOfPages
    val coroutineContext = currentCoroutineContext()
    val pageIndices by lazy {
        buildMap<COSDictionary, Int> {
            pages.forEachIndexed { index, page ->
                coroutineContext.ensureActive()
                put(page.cosObject, index)
            }
        }
    }

    fun pageIndexFor(item: PDOutlineItem): Int? {
        val destination = try {
            when (val target = item.destination ?: (item.action as? PDActionGoTo)?.destination) {
                is PDNamedDestination -> catalog.findNamedDestinationPage(target)
                is PDPageDestination -> target
                else -> null
            }
        } catch (_: IOException) {
            null
        } catch (_: ClassCastException) {
            null
        } ?: return null
        val pageIndex = destination.page?.let { pageIndices[it.cosObject] } ?: destination.pageNumber
        return pageIndex.takeIf { it in 0 until pageCount }
    }

    val visited = mutableSetOf<COSDictionary>()
    val remaining = ArrayDeque<Pair<PDOutlineItem, Int>>().apply { addLast(firstItem to 0) }
    val headings = ArrayDeque<PdfOutlineEntry>()
    return buildList {
        while (remaining.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (item, depth) = remaining.removeLast()
            if (!visited.add(item.cosObject)) continue
            while (headings.lastOrNull()?.let { it.depth >= depth } == true) headings.removeLast()

            val child = item.firstChild
            item.nextSibling?.let { remaining.addLast(it to depth) }
            child?.let { remaining.addLast(it to depth + 1) }

            val title = item.title?.trim().orEmpty()
            if (title.isBlank()) continue
            val pageIndex = pageIndexFor(item)
            val entry = PdfOutlineEntry(title, depth, pageIndex)
            if (pageIndex != null) {
                addAll(headings)
                headings.clear()
                add(entry)
            } else if (child != null) {
                headings.addLast(entry)
            }
        }
    }
}
