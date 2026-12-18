package com.v2ray.ang.ui.main

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.v2ray.ang.handler.Announcement
import com.v2ray.ang.handler.AnnouncementDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementHistoryTest {
    @Test
    fun historyPreservesReadAndDeliveryStateAndFiltersPersonalItems() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AnnouncementDatabase::class.java).build()
        try {
            val dao = database.announcements()
            val general = Announcement("", "public", "General", "Announcement", 100, 200)
            val personal = general.copy(owner = "first", id = "shared-id")
            val other = personal.copy(owner = "second")
            dao.insert(listOf(general, personal, other))
            assertEquals(setOf(general, personal), dao.history("first").first().toSet())
            assertEquals(setOf(general, other), dao.history("second").first().toSet())
            assertEquals(listOf(general), dao.history("").first())
            assertEquals(1, dao.claim("first", personal.id))
            dao.markRead("first", personal.id)
            dao.insert(listOf(personal))
            val saved = dao.history("first").first().single { it.owner == "first" }
            assertTrue(saved.read)
            assertTrue(saved.delivered)
            assertEquals(0, dao.claim("first", personal.id))
            assertEquals(listOf(other), dao.pending("second", 150))
            assertTrue(dao.pending("second", 201).isEmpty())
        } finally {
            database.close()
        }
    }
}
