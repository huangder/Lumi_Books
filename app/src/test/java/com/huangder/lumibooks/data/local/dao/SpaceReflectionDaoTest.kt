package com.huangder.lumibooks.data.local.dao

import android.app.Application
import androidx.room.Room
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SpaceReflectionDaoTest {
    @Test fun deleteAndUndoKeepIdentityAndNeverOverwriteANewerSync() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.spaceReflectionDao()
            val reply = SpaceReflectionEntity(
                id = "reply", kind = SpaceReflectionEntity.KIND_REUNION_REPLY, text = "Same text",
                noteSyncId = "highlight", bookId = "book", createdAt = 10
            )
            val word = reply.copy(id = "word", kind = SpaceReflectionEntity.KIND_BOOK_WORDS, noteSyncId = null)
            dao.upsertAll(listOf(reply, word))
            assertEquals(1, dao.setDeleted(reply.id, 10, true, 11))
            assertEquals(listOf(word), dao.observeActive().first())
            assertEquals(reply.copy(deleted = true, updatedAt = 11), dao.getAll().single { it.id == reply.id })
            assertEquals(1, dao.setDeleted(reply.id, 11, false, 12))
            assertEquals(listOf(reply.copy(updatedAt = 12), word), dao.observeActive().first())
            assertEquals(0, dao.setDeleted(reply.id, 10, true, 13))
            assertEquals(1, dao.setDeleted(word.id, 10, true, 14))
            val newer = word.copy(text = "Newer", deleted = true, updatedAt = 15)
            dao.upsert(newer)
            assertEquals(0, dao.setDeleted(word.id, 14, false, 16))
            assertEquals(newer, dao.getAll().single { it.id == word.id })
        } finally {
            db.close()
        }
    }
}
