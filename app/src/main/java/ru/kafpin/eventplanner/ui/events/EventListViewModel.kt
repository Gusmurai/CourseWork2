package ru.kafpin.eventplanner.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.EventSnapshot
import java.io.IOException

enum class EventSection {
    CURRENT, INVITATIONS, HISTORY
}

data class EventListState(
    val section: EventSection = EventSection.CURRENT,
    val events: List<EventResponseDto> = emptyList(),
    val loading: Boolean = true,
    val respondingTo: Long? = null,
    val offline: Boolean = false,
    val error: EventRequestException? = null
)

data class EventNotice(val stringId: Int, val detail: String? = null)

class EventListViewModel(private val repository: EventRepository) : ViewModel() {

    private val _state = MutableStateFlow(EventListState())
    val state = _state.asStateFlow()
    private val noticesChannel = Channel<EventNotice>(Channel.BUFFERED)
    val notices = noticesChannel.receiveAsFlow()
    private var loadJob: Job? = null

    fun loadEvents(section: EventSection = state.value.section) {
        loadJob?.cancel()
        _state.update { current ->
            if (section == current.section) current.copy(loading = true, error = null)
            else EventListState(section = section, respondingTo = current.respondingTo)
        }
        loadJob = viewModelScope.launch {
            try {
                val snapshot = if (section == EventSection.INVITATIONS) {
                    EventSnapshot(repository.getInvitations())
                } else {
                    repository.getEvents()
                }
                _state.update {
                    it.copy(events = eventsFor(section, snapshot.events), loading = false, offline = snapshot.offline)
                }
            } catch (error: EventRequestException) {
                showLoadError(error)
            } catch (_: IOException) {
                showLoadError(EventRequestException(null, R.string.events_network_error))
            }
        }
    }

    fun respond(eventId: Long, accept: Boolean) {
        val current = state.value
        if (current.respondingTo != null || current.section != EventSection.INVITATIONS ||
            current.events.none { it.eventId == eventId }) return
        _state.update { it.copy(respondingTo = eventId) }
        viewModelScope.launch {
            try {
                repository.respondToInvitation(eventId, accept)
                _state.update {
                    if (it.section == EventSection.INVITATIONS) {
                        it.copy(events = it.events.filterNot { event -> event.eventId == eventId })
                    } else it
                }
                noticesChannel.send(EventNotice(if (accept) R.string.events_accepted else R.string.events_declined))
            } catch (error: EventRequestException) {
                noticesChannel.send(EventNotice(error.fallback, error.detail))
            } catch (_: IOException) {
                noticesChannel.send(EventNotice(R.string.events_network_error))
            } finally {
                _state.update { it.copy(respondingTo = null) }
            }
            loadEvents()
        }
    }

    private fun showLoadError(error: EventRequestException) {
        _state.update { it.copy(loading = false, error = error, events = emptyList(), offline = false) }
    }
}

internal fun eventsFor(section: EventSection, events: List<EventResponseDto>): List<EventResponseDto> =
    when (section) {
        EventSection.CURRENT -> events.filterNot { it.isArchived() }
            .sortedWith(compareBy<EventResponseDto> { it.finalDate == null }.thenBy { it.finalDate }.thenByDescending { it.createdAt })
        EventSection.HISTORY -> events.filter { it.isArchived() }.sortedByDescending { it.finalDate ?: it.createdAt }
        EventSection.INVITATIONS -> events.sortedByDescending { it.createdAt }
    }

internal fun EventResponseDto.isArchived(): Boolean = status == "COMPLETED" || status == "CANCELLED"
