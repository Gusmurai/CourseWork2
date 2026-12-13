package ru.kafpin.eventplanner.data.local.entity

import androidx.room.Entity

@Entity(tableName = "cached_event_sections", primaryKeys = ["ownerId", "eventId", "section"])
data class CachedEventSection(val ownerId: Long, val eventId: Long, val section: String, val payload: String)

