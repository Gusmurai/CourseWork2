package ru.kafpin.eventplanner

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.ui.events.EventSection
import ru.kafpin.eventplanner.ui.events.eventsFor

class EventSectionsTest {
    @Test
    fun closedEventsGoToHistoryAndCurrentEventsStartWithTheNearestDate() {
        val events = listOf(
            event(1, "PLANNING", null),
            event(2, "COMPLETED", "2026-12-03T10:00:00"),
            event(3, "CONFIRMED", "2026-12-18T10:00:00"),
            event(4, "CONFIRMED", "2026-12-12T10:00:00"),
            event(5, "CANCELLED", "2026-12-05T10:00:00"),
            event(6, "VOTING", null)
        )

        assertEquals(listOf(4L, 3L, 6L, 1L), eventsFor(EventSection.CURRENT, events).map { it.eventId })
        assertEquals(listOf(5L, 2L), eventsFor(EventSection.HISTORY, events).map { it.eventId })
    }

    @Test
    fun invitationsKeepOpenEventsWithoutRequiringAConfirmedDate() {
        val events = listOf(
            event(1, "VOTING", null),
            event(2, "CONFIRMED", "2026-12-18T10:00:00")
        )

        assertEquals(listOf(2L, 1L), eventsFor(EventSection.INVITATIONS, events).map { it.eventId })
    }

    private fun event(id: Long, status: String, date: String?) = EventResponseDto(
        eventId = id,
        title = "Event $id",
        description = null,
        status = status,
        eventTypeName = "Picnic",
        creatorName = "Demo",
        finalDate = date,
        finalLocation = null,
        createdAt = "2026-12-0${id}T09:00:00"
    )
}
