package com.huangder.lumibooks.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.room.withTransaction
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug builds only: fills LUMI Space with demo highlights, notes, reading time and written
 * words on the books already in the library, so the study can be judged with a full history.
 * Every demo row is tagged ([DEMO_PREFIX] / [DEMO_DEVICE]) and removed again by ACTION_CLEAR.
 * Demo highlights are marked stale so the reader never tries to draw them inside a book.
 *
 *   adb shell am broadcast -a com.huangder.lumibooks.DEBUG_SPACE_SEED  -n com.huangder.lumibooks/.debug.SpaceDemoSeedReceiver
 *   adb shell am broadcast -a com.huangder.lumibooks.DEBUG_SPACE_CLEAR -n com.huangder.lumibooks/.debug.SpaceDemoSeedReceiver
 */
@AndroidEntryPoint
class SpaceDemoSeedReceiver : BroadcastReceiver() {
    @Inject lateinit var database: AppDatabase

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_SEED && action != ACTION_CLEAR) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                clear()
                if (action == ACTION_SEED) seed()
                Log.i(TAG, "Space demo data ${if (action == ACTION_SEED) "seeded" else "cleared"}")
            } catch (error: Throwable) {
                Log.e(TAG, "Space demo data failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun clear() = database.withTransaction {
        val db = database.openHelper.writableDatabase
        db.execSQL("DELETE FROM notes WHERE syncId LIKE '$DEMO_PREFIX%'")
        db.execSQL("DELETE FROM reading_records WHERE sourceDeviceId = '$DEMO_DEVICE'")
        db.execSQL("DELETE FROM space_reflections WHERE id LIKE '$DEMO_PREFIX%'")
    }

    private suspend fun seed() {
        val books = database.bookDao().getAllBooksSnapshot()
            .filter { !it.isHidden }
            .sortedByDescending { it.lastReadTime }
            .take(8)
        if (books.isEmpty()) {
            Log.w(TAG, "No visible books; import a few books first")
            return
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val random = Random(20261211)
        fun at(day: LocalDate) = day.atTime(9 + random.nextInt(13), random.nextInt(60)).atZone(zone).toInstant().toEpochMilli()

        // Exact lookback days first, so week / month / year reunions always have material.
        val days = mutableListOf(
            today.minusWeeks(1), today.minusWeeks(1), today.minusMonths(1), today.minusMonths(1),
            today.minusYears(1), today.minusYears(1)
        )
        listOf(1, 2, 3, 4, 5, 9, 12, 15, 18, 22, 26, 33, 38, 41, 47, 52, 60, 68, 75, 83, 90, 104, 118,
            131, 150, 168, 190, 214, 240, 266, 290, 318, 341, 356)
            .forEach { days += today.minusDays(it.toLong()) }

        val notes = days.mapIndexed { index, day ->
            val line = LINES[index % LINES.size]
            val book = books[index % books.size]
            val note = if (index % 3 == 0) NOTES[(index / 3) % NOTES.size] else ""
            val created = at(day)
            NoteEntity(
                bookId = book.id,
                chapterIndex = 0,
                startPosition = 0,
                endPosition = 0,
                selectedText = line,
                note = note,
                color = COLORS[index % COLORS.size],
                createdAt = created,
                type = "highlight",
                syncId = "$DEMO_PREFIX$index",
                updatedAt = created,
                isStale = true
            )
        }

        val records = (0..75).mapNotNull { back ->
            val day = today.minusDays(back.toLong())
            if (back > 0 && random.nextInt(10) < 3) return@mapNotNull null
            val minutes = if (back == 0) 18 else 8 + random.nextInt(62)
            val book = books[random.nextInt(books.size)]
            val start = day.atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
            Triple(book.id, day.toString(), Pair(start, minutes * 60_000L))
        }

        val reflections = WORDS.mapIndexed { index, (age, text) ->
            val created = at(today.minusDays(age.toLong()))
            SpaceReflectionEntity(
                id = "${DEMO_PREFIX}r$index",
                kind = if (index % 2 == 0) SpaceReflectionEntity.KIND_REUNION_REPLY else SpaceReflectionEntity.KIND_BOOK_SEAL,
                text = text,
                noteSyncId = if (index % 2 == 0) "$DEMO_PREFIX${index + 10}" else null,
                bookId = books[index % books.size].id,
                createdAt = created
            )
        }

        database.withTransaction {
            database.noteDao().insertNotes(notes)
            val db = database.openHelper.writableDatabase
            records.forEach { (bookId, date, timing) ->
                val (start, duration) = timing
                db.execSQL(
                    "INSERT OR REPLACE INTO reading_records (bookId, date, duration, startTime, endTime, sourceDeviceId, updatedAt, listeningDuration) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, 0)",
                    arrayOf<Any>(bookId, date, duration, start, start + duration, DEMO_DEVICE, start + duration)
                )
            }
            database.spaceReflectionDao().upsertAll(reflections)
        }
        Log.i(TAG, "Seeded ${notes.size} highlights, ${records.size} reading days, ${reflections.size} reflections on ${books.size} books")
    }

    companion object {
        const val ACTION_SEED = "com.huangder.lumibooks.DEBUG_SPACE_SEED"
        const val ACTION_CLEAR = "com.huangder.lumibooks.DEBUG_SPACE_CLEAR"
        private const val TAG = "SpaceDemo"
        private const val DEMO_PREFIX = "lumi-demo-"
        private const val DEMO_DEVICE = "lumi-demo"

        private val COLORS = listOf("#FFF2C94C", "#FF9BD5A7", "#FF9CC7F0", "#FFF3A6B9")

        private val LINES = listOf(
            "有些日子不必被记住，只需要被好好地过完。",
            "雨落在旧窗上，像有人在很远的地方翻一本书。",
            "人往往要走很远的路，才认出出发时的那扇门。",
            "她把灯拧小了一点，好让夜晚不至于太亮。",
            "我们在别人的故事里，偶尔看清了自己的脸。",
            "风从河面上吹过来，带着一点刚割过的青草味。",
            "所谓长大，就是慢慢学会和遗憾坐在同一张桌子旁。",
            "那年冬天的雪下得很慢，慢得像是在等谁。",
            "沉默并不空，它只是装着还没说出口的话。",
            "他把信写了三遍，最后寄出去的是最短的那一封。",
            "书页翻动的声音，是这个房间里最温柔的钟。",
            "有些告别没有声音，只是某天忽然不再想起。",
            "光落在桌角，像一只安静的猫。",
            "她说，记忆不是仓库，是一条会改道的河。",
            "清晨的街道还没醒，只有面包店的灯先亮了。",
            "我们读书，是为了在某一页上遇见久别的自己。",
            "海并不辽阔，辽阔的是看海的人心里的空。",
            "每一个认真生活的人，都在悄悄地写一本书。",
            "夜里醒来，听见楼下有人轻轻哼着一首旧歌。",
            "原谅不是忘记，是终于肯把那一页翻过去。",
            "他种下一棵树，并不打算在树荫下乘凉。",
            "车窗外的田野一闪而过，像没来得及读完的句子。",
            "人和人的缘分，有时只是一同避过的一场雨。",
            "所有走过的弯路，都在为某个转角铺垫。"
        )

        private val NOTES = listOf(
            "读到这里停了很久。",
            "想起了外婆家的那扇窗。",
            "下次心烦的时候再读一遍。",
            "这句话适合抄在笔记本第一页。",
            "原来不只是我这样想。",
            "和上周看的那部电影好像。"
        )

        private val WORDS = listOf(
            10 to "今天又读到这句，比第一次更懂了一点。",
            25 to "这本书读完了。合上的时候，窗外刚好下雨。",
            50 to "给半年后的自己：别忘了你曾经为一句话停下来过。",
            90 to "那时候以为是在读别人，其实是在读自己。",
            140 to "读完这本，像送走了一位住了很久的朋友。"
        )
    }
}
