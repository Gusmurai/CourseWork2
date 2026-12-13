package ru.kafpin.eventplanner.data.repository

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import retrofit2.Response
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.dao.EventDao
import ru.kafpin.eventplanner.data.local.entity.CachedEventSection
import java.io.IOException

data class CachedRead<T>(val data: T, val offline: Boolean = false) {
    fun offlineNotice() = if (offline) EventRequestException(null, R.string.event_offline_read_only) else null
}

internal class EventCache(val dao: EventDao, val ownerId: Long) {
    val gson = Gson()

    suspend inline fun <reified T : Any> read(
        eventId: Long, section: String, request: () -> Response<T>
    ): CachedRead<T> {
        val response = try {
            request()
        } catch (error: IOException) {
            val payload = dao.getSection(ownerId, eventId, section) ?: throw error
            val data = gson.fromJson<T>(payload, object : TypeToken<T>() {}.type) ?: throw error
            return CachedRead(data, offline = true)
        }
        if (response.code() in listOf(401, 403, 404)) {
            dao.clearSections(ownerId, eventId, if (section == "event") null else section)
            if (section == "event") dao.removeEvent(ownerId, eventId)
        }
        val data = response.requireBody()
        save(eventId, section, data)
        return CachedRead(data)
    }

    suspend fun save(eventId: Long, section: String, data: Any) {
        dao.saveSection(CachedEventSection(ownerId, eventId, section, gson.toJson(data)))
    }
}

