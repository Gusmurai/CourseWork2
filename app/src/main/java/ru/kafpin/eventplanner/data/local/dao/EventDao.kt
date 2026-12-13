package ru.kafpin.eventplanner.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import ru.kafpin.eventplanner.data.local.entity.CachedEventEntity

/**
 * Data Access Object (DAO) для выполнения SQL-запросов к локальной базе данных SQLite.
 */
@Dao
interface EventDao {
    @Query("SELECT * FROM cached_events WHERE ownerId = :ownerId AND eventId = :eventId")
    suspend fun getEvent(ownerId: Long, eventId: Long): CachedEventEntity?

    @Query("DELETE FROM cached_events WHERE ownerId = :ownerId AND eventId = :eventId")
    suspend fun removeEvent(ownerId: Long, eventId: Long)

    @Query("SELECT payload FROM cached_event_sections WHERE ownerId = :ownerId AND eventId = :eventId AND section = :section")
    suspend fun getSection(ownerId: Long, eventId: Long, section: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSection(section: ru.kafpin.eventplanner.data.local.entity.CachedEventSection)

    @Query("DELETE FROM cached_event_sections WHERE ownerId = :ownerId AND eventId = :eventId AND (:section IS NULL OR section = :section)")
    suspend fun clearSections(ownerId: Long, eventId: Long, section: String?)


    @Query("SELECT * FROM cached_events WHERE ownerId = :ownerId ORDER BY eventId DESC")
    suspend fun getAllEvents(ownerId: Long): List<CachedEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<CachedEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: CachedEventEntity)

    @Query("DELETE FROM cached_events WHERE ownerId = :ownerId")
    suspend fun clearEvents(ownerId: Long)

    @Transaction
    suspend fun replaceEvents(ownerId: Long, events: List<CachedEventEntity>) {
        clearEvents(ownerId)
        insertEvents(events)
    }
}
