package ru.kafpin.eventplanner.ui.events.detail

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.CreateOptionRequestDto
import ru.kafpin.eventplanner.data.remote.dto.EventMemberDto
import ru.kafpin.eventplanner.data.remote.dto.EventOptionResponseDto
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.data.remote.dto.FinalizeVotingRequestDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest
import ru.kafpin.eventplanner.ui.events.EventNotice
import ru.kafpin.eventplanner.ui.events.isArchived
import java.time.LocalDateTime

internal data class EventDetailsState(
    val event: EventResponseDto? = null,
    val options: List<EventOptionResponseDto> = emptyList(),
    val busy: Boolean = false,
    val votesOffline: Boolean = false,
    val loadFailed: Boolean = false,
    val votingError: EventRequestException? = null,
    val eventError: EventRequestException? = null
) {
    val organizer get() = event?.memberRole == "ORGANIZER"
    val staff get() = organizer || event?.memberRole == "HELPER"
    val open get() = event?.isArchived() == false
    val canManage get() = organizer && open && !busy && eventError == null
    val canReschedule get() = canManage
    val canInvite get() = staff && open && !busy && eventError == null
    val votingOpen get() = (event?.status == "PLANNING" || event?.status == "VOTING") && event?.votingClosed != true
    val canVote get() = !votesOffline && votingOpen && !busy && !loadFailed && eventError == null
    val canAdd get() = canVote && staff
    val canFinalize get() = !votesOffline && canManage && !loadFailed && (votingOpen || event?.votingClosed == true)
}

internal class EventDetailsViewModel(
    private val eventId: Long,
    private val eventRepository: EventRepository,
    private val votingRepository: EventDetailRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(EventDetailsState())
    val state = mutableState.asStateFlow()
    private val noticeChannel = Channel<EventNotice>(Channel.BUFFERED)
    val notices = noticeChannel.receiveAsFlow()

    fun refresh() = votingRequest()

    fun setDeadline(date: LocalDateTime) {
        if (!state.value.canManage) return
        votingRequest { setVotingDeadline(eventId, date.toString()) }
    }

    fun toggle(optionId: Long) {
        val current = state.value
        if (!current.canVote) return
        val option = current.options.firstOrNull { it.optionId == optionId } ?: return
        votingRequest {
            if (option.votedByMe) removeVote(optionId) else vote(optionId)
        }
    }

    fun addOption(type: String, value: String) {
        if (!state.value.canAdd) return
        votingRequest { addOption(eventId, CreateOptionRequestDto(type, value)) }
    }

    fun finalize(dateId: Long?, locationId: Long?) {
        if (!state.value.canFinalize) return
        votingRequest { finalizeVoting(eventId, FinalizeVotingRequestDto(dateId, locationId)) }
    }

    suspend fun getMembers(): List<EventMemberDto> = eventRepository.getEventMembers(eventId)

    fun removeMember(member: EventMemberDto) {
        if (!member.removable) return
        manage(R.string.members_removed) {
            removeEventMember(eventId, member.userId)
            null
        }
    }

    fun changeMemberRole(member: EventMemberDto) {
        if (member.role != "GUEST" && member.role != "HELPER") return
        val makeHelper = member.role == "GUEST"
        manage(if (makeHelper) R.string.manage_helper_set else R.string.manage_helper_removed) {
            changeMemberRole(eventId, member.userId, if (makeHelper) "HELPER" else "GUEST")
            null
        }
    }

    fun reschedule(date: LocalDateTime?, location: String?) {
        if (!state.value.canReschedule || (date == null && location == null)) return
        manage(R.string.manage_rescheduled) { rescheduleEvent(eventId, date?.toString(), location) }
    }

    fun cancel() = manage(R.string.manage_cancelled) { cancelEvent(eventId) }

    fun complete() = manage(R.string.manage_completed) { completeEvent(eventId) }

    fun saveTemplate(title: String, visibility: String) {
        manage(R.string.template_saved, allowArchived = true) {
            createTemplate(eventId, title, visibility)
            null
        }
    }

    private fun manage(
        @StringRes message: Int, allowArchived: Boolean = false,
        operation: suspend EventRepository.() -> EventResponseDto?
    ) {
        val state = state.value
        if (!state.organizer || state.busy || state.eventError != null || (!allowArchived && !state.open)) return
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = eventRequest {
                val event = operation(eventRepository)
                if (event != null) mutableState.update { it.copy(event = event, eventError = null) }
            }
            if (error == null) {
                noticeChannel.send(EventNotice(message))
            } else {
                noticeChannel.send(EventNotice(error.fallback, error.detail))
                loadEvent()
            }
            mutableState.update { it.copy(busy = false) }
        }
    }

    private fun votingRequest(operation: (suspend EventDetailRepository.() -> Unit)? = null) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, votingError = null) }
        viewModelScope.launch {
            val operationError = operation?.let { eventRequest { it(votingRepository) } }
            val eventError = loadEvent()
            var offlineNotice: EventRequestException? = null
            val optionsError = if (state.value.event != null) {
                eventRequest {
                    val snapshot = votingRepository.getOptions(eventId)
                    offlineNotice = snapshot.offlineNotice()
                    mutableState.update {
                        it.copy(options = snapshot.data.sortedBy { option -> option.optionId }, votesOffline = snapshot.offline)
                    }
                }
            } else eventError
            if (optionsError != null) mutableState.update { it.copy(options = emptyList()) }
            mutableState.update {
                it.copy(busy = false, loadFailed = optionsError != null, votingError = operationError ?: optionsError ?: offlineNotice)
            }
        }
    }

    private suspend fun loadEvent(): EventRequestException? {
        var offlineNotice: EventRequestException? = null
        val error = eventRequest {
            val snapshot = eventRepository.getEvent(eventId)
            offlineNotice = snapshot.offlineNotice()
            mutableState.update { it.copy(event = snapshot.data) }
        }
        val notice = error ?: offlineNotice
        mutableState.update { it.copy(event = if (error == null) it.event else null, eventError = notice) }
        return notice
    }
}
