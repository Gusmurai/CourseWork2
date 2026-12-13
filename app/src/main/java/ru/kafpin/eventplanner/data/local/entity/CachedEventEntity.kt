package ru.kafpin.eventplanner.data.local.entity

import androidx.room.Entity

/**
 * Локальная сущность Room (таблица SQLite) для офлайн-кэширования мероприятий.
 */
@Entity(tableName = "cached_events", primaryKeys = ["ownerId", "eventId"])
data class CachedEventEntity(
    val ownerId: Long,
    val eventId: Long,
    val title: String,
    val description: String?,
    val status: String,
    val eventTypeName: String,
    val creatorName: String,
    val finalDate: String?,
    val finalLocation: String?,
    val createdAt: String,
    val memberRole: String?
)
