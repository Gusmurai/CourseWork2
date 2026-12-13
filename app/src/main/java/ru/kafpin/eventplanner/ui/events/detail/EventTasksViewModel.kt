package ru.kafpin.eventplanner.ui.events.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.data.remote.dto.TaskResponseDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest

data class TaskState(
    val tasks: List<TaskResponseDto> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val offline: Boolean = false,
    val error: EventRequestException? = null
)

class EventTasksViewModel(private val eventId: Long, val repository: EventDetailRepository) : ViewModel() {
    private val _state = MutableStateFlow(TaskState())
    val state = _state.asStateFlow()
    private var loadJob: Job? = null

    fun reload() {
        loadJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            val error = eventRequest {
                val tasks = repository.getTasks(eventId)
                _state.update { it.copy(tasks = tasks.data, offline = tasks.offline, loading = false) }
            }
            if (error != null) {
                _state.update { it.copy(tasks = emptyList(), loading = false, error = error) }
            }
        }
    }

    suspend fun mutate(operation: suspend EventDetailRepository.() -> Unit): EventRequestException? {
        if (state.value.offline) return EventRequestException(null, ru.kafpin.eventplanner.R.string.event_offline_read_only)
        loadJob?.cancel()
        _state.update { it.copy(loading = false, saving = true) }
        try {
            val error = eventRequest { repository.operation() }
            reload()
            return error
        } finally {
            _state.update { it.copy(saving = false) }
        }
    }
}
