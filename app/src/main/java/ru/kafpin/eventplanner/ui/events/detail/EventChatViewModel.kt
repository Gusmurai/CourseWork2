package ru.kafpin.eventplanner.ui.events.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.data.remote.dto.ChatMessageResponseDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest

internal data class ChatState(
    val messages: List<ChatMessageResponseDto> = emptyList(),
    val draft: String = "",
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val sending: Boolean = false,
    val historyError: EventRequestException? = null,
    val sendError: EventRequestException? = null,
    val lastSentId: Long? = null
) {
    val busy get() = loading || sending
}

internal class EventChatViewModel(
    private val eventId: Long,
    private val repository: EventDetailRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {
    private val mutableState = MutableStateFlow(ChatState(draft = savedState[DRAFT_KEY] ?: ""))
    val state = mutableState.asStateFlow()

    fun updateDraft(text: String) {
        savedState[DRAFT_KEY] = text
        mutableState.update { it.copy(draft = text) }
    }

    fun refresh() {
        if (state.value.busy) return
        viewModelScope.launch { loadHistory() }
    }

    fun send() {
        val current = state.value
        if (current.busy || !current.loaded || current.historyError != null || current.draft.isBlank()) return

        mutableState.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch {
            val error = eventRequest {
                val sent = repository.sendMessage(eventId, current.draft.trim())
                if (state.value.draft == current.draft) {
                    updateDraft("")
                }
                mutableState.update {
                    it.copy(
                        messages = (it.messages.filterNot { message -> message.messageId == sent.messageId } + sent)
                            .sortedWith(messageOrder),
                        lastSentId = sent.messageId
                    )
                }
            }

            mutableState.update { it.copy(sending = false, sendError = error) }
            if (error == null) loadHistory()
        }
    }

    private suspend fun loadHistory() {
        mutableState.update { it.copy(loading = true, historyError = null) }
        var offlineNotice: EventRequestException? = null
        val error = eventRequest {
            val snapshot = repository.getMessages(eventId)
            offlineNotice = snapshot.offlineNotice()
            mutableState.update { it.copy(messages = snapshot.data.sortedWith(messageOrder), loaded = true) }
        }
        mutableState.update {
            it.copy(loading = false, historyError = error ?: offlineNotice,
                messages = if (error == null) it.messages else emptyList(), loaded = error == null)
        }
    }

    private companion object {
        const val DRAFT_KEY = "chatDraft"
        val messageOrder = compareBy(ChatMessageResponseDto::sentAt, ChatMessageResponseDto::messageId)
    }
}
