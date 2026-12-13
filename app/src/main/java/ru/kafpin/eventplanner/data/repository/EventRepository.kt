package ru.kafpin.eventplanner.data.repository

import androidx.annotation.StringRes
import ru.kafpin.eventplanner.data.local.dao.EventDao
import ru.kafpin.eventplanner.data.local.entity.CachedEventEntity
import ru.kafpin.eventplanner.data.remote.EventApi
import ru.kafpin.eventplanner.data.remote.ReferenceApi
import ru.kafpin.eventplanner.data.remote.dto.CreateEventRequestDto
import ru.kafpin.eventplanner.data.remote.dto.CreateTemplateDto
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.data.remote.dto.EventTypeDto
import ru.kafpin.eventplanner.data.remote.dto.InviteUsersRequest
import ru.kafpin.eventplanner.data.remote.dto.RescheduleEventRequestDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateResponseDto
import java.io.IOException

data class EventSnapshot(val events: List<EventResponseDto>, val offline: Boolean = false)

data class InviteCandidate(val id: Long, val name: String, val email: String)

class EventRequestException(val detail: String?, @get:StringRes val fallback: Int) : Exception(detail)

class EventRepository(
    private val eventApi: EventApi,
    private val referenceApi: ReferenceApi,
    private val eventDao: EventDao,
    private val ownerId: Long
) {
    suspend fun getEvents(): EventSnapshot {
        val events = try {
            eventApi.getMyEvents().requireBody()
        } catch (_: IOException) {
            return EventSnapshot(eventDao.getAllEvents(ownerId).map { it.toDto() }, offline = true)
        }
        eventDao.replaceEvents(ownerId, events.map { it.toEntity(ownerId) })
        return EventSnapshot(events)
    }

    suspend fun getInvitations(): List<EventResponseDto> = eventApi.getInvitations().requireBody()

    private val sections = EventCache(eventDao, ownerId)

    suspend fun getEvent(eventId: Long): CachedRead<EventResponseDto> {
        val snapshot = try {
            sections.read(eventId, "event") { eventApi.getEvent(eventId) }
        } catch (error: IOException) {
            val event = eventDao.getEvent(ownerId, eventId)?.toDto() ?: throw error
            CachedRead(event, offline = true)
        }
        if (!snapshot.offline) eventDao.insertEvent(snapshot.data.toEntity(ownerId))
        return snapshot
    }

    suspend fun getEventMembers(eventId: Long) = eventApi.getEventMembers(eventId).requireBody()

    suspend fun removeEventMember(eventId: Long, userId: Long) = eventApi.removeEventMember(eventId, userId).checkStatus()

    suspend fun changeMemberRole(eventId: Long, userId: Long, role: String) =
        eventApi.changeMemberRole(eventId, userId, role).checkStatus()

    suspend fun rescheduleEvent(eventId: Long, newDate: String?, newLocation: String?) =
        cache(eventApi.rescheduleEvent(eventId, RescheduleEventRequestDto(newDate, newLocation)).requireBody())

    suspend fun cancelEvent(eventId: Long) = cache(eventApi.cancelEvent(eventId).requireBody())

    suspend fun completeEvent(eventId: Long) = cache(eventApi.completeEvent(eventId).requireBody())

    suspend fun respondToInvitation(eventId: Long, accept: Boolean) {
        val status = if (accept) "ACCEPTED" else "DECLINED"
        eventApi.respondToInvitation(eventId, status).checkStatus()
    }

    suspend fun getInviteCandidates(query: String?): List<InviteCandidate> =
        if (query == null) {
            eventApi.getFriends().requireBody().map { InviteCandidate(it.userId, it.fullName, it.email) }
        } else {
            eventApi.searchUsers(query).requireBody().map {
                InviteCandidate(it.userId, "${it.firstName} ${it.lastName}", it.email)
            }
        }

    suspend fun inviteUser(eventId: Long, userId: Long): Boolean =
        eventApi.inviteUsers(eventId, InviteUsersRequest(listOf(userId))).requireBody().invitedCount > 0

    suspend fun createEvent(request: CreateEventRequestDto): Result<EventResponseDto> = try {
        val created = eventApi.createEvent(request).requireBody()
        eventDao.insertEvent(created.toEntity(ownerId))
        Result.success(created)
    } catch (error: EventRequestException) {
        Result.failure(error)
    } catch (error: IOException) {
        Result.failure(error)
    }

    suspend fun getEventTypes(): List<EventTypeDto> = try {
        referenceApi.getEventTypes().requireBody()
    } catch (_: EventRequestException) {
        emptyList()
    } catch (_: IOException) {
        emptyList()
    }

    suspend fun getTemplates(): List<TemplateResponseDto> = try {
        referenceApi.getTemplates(usableOnly = true).requireBody()
    } catch (_: EventRequestException) {
        emptyList()
    } catch (_: IOException) {
        emptyList()
    }

    suspend fun createTemplate(eventId: Long, title: String, visibility: String) =
        referenceApi.createTemplate(CreateTemplateDto(eventId, title, visibility)).requireBody()

    suspend fun updateTemplateVisibility(templateId: Long, visibility: String) =
        referenceApi.updateTemplateVisibility(templateId, visibility).requireBody()

    private fun EventResponseDto.toEntity(ownerId: Long) = CachedEventEntity(
        ownerId, eventId, title, description, status, eventTypeName, creatorName,
        finalDate, finalLocation, createdAt, memberRole
    )

    private suspend fun cache(event: EventResponseDto): EventResponseDto {
        eventDao.insertEvent(event.toEntity(ownerId))
        sections.save(event.eventId, "event", event)
        return event
    }

    private fun CachedEventEntity.toDto() = EventResponseDto(
        eventId, title, description, status, eventTypeName, creatorName,
        finalDate, finalLocation, createdAt, memberRole
    )
}
