package ru.kafpin.eventplanner

import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import ru.kafpin.eventplanner.data.local.dao.EventDao
import ru.kafpin.eventplanner.data.local.entity.CachedEventSection
import ru.kafpin.eventplanner.data.repository.EventCache
import ru.kafpin.eventplanner.data.repository.EventRequestException
import java.io.IOException
import java.lang.reflect.Proxy

class EventCacheTest {
    private data class Message(val text: String)
    private data class Key(val user: Long, val event: Long, val section: String)

    private val rows = mutableMapOf<Key, String>()
    private val dao = Proxy.newProxyInstance(EventDao::class.java.classLoader, arrayOf(EventDao::class.java)) { _, method, args ->
        when (method.name) {
            "saveSection" -> {
                val row = args[0] as CachedEventSection
                rows[Key(row.ownerId, row.eventId, row.section)] = row.payload
                Unit
            }
            "getSection" -> rows[Key(args[0] as Long, args[1] as Long, args[2] as String)]
            "clearSections" -> {
                rows.keys.removeAll { key -> key.user == args[0] && key.event == args[1] &&
                    (args[2] == null || key.section == args[2]) }
                Unit
            }
            else -> error("Unexpected DAO call: " + method.name)
        }
    } as EventDao

    @Test
    fun loadsTypedSnapshotAndKeepsAccountsSeparate() {
        runBlocking {
            val messages = listOf(Message("Привет!"))
            val current = EventCache(dao, 7L)
            val fresh = current.read(42L, "chat") { Response.success(messages) }
            assertFalse(fresh.offline)

            val cached = current.read<List<Message>>(42L, "chat") { throw IOException() }
            assertTrue(cached.offline)
            assertEquals(messages, cached.data)

            assertTrue(runCatching {
                EventCache(dao, 8L).read<List<Message>>(42L, "chat") { throw IOException() }
            }.exceptionOrNull() is IOException)
        }
    }

    @Test
    fun emptySnapshotsAreSavedAndForbiddenResponsesInvalidateThem() {
        runBlocking {
            val cache = EventCache(dao, 7L)
            cache.read(42L, "chat") { Response.success(emptyList<Message>()) }
            assertTrue(cache.read<List<Message>>(42L, "chat") { throw IOException() }.data.isEmpty())

            assertTrue(runCatching {
                cache.read<List<Message>>(42L, "chat") {
                    Response.error(403, "{}".toResponseBody())
                }
            }.exceptionOrNull() is EventRequestException)

            assertTrue(runCatching {
                cache.read<List<Message>>(42L, "chat") { throw IOException() }
            }.exceptionOrNull() is IOException)
        }
    }
}

