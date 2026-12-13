package ru.kafpin.eventplanner.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.repository.AdminEntry
import ru.kafpin.eventplanner.data.repository.AdminRepository
import ru.kafpin.eventplanner.data.repository.AdminRequestException
import ru.kafpin.eventplanner.data.repository.AdminSection
import java.io.IOException

data class AdminState(
    val section: AdminSection = AdminSection.USERS,
    val entries: List<AdminEntry> = emptyList(),
    val loading: Boolean = true,
    val error: AdminRequestException? = null
)

class AdminViewModel(private val repository: AdminRepository) : ViewModel() {

    private val _state = MutableStateFlow(AdminState())
    val state = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        loadSection()
    }

    fun loadSection(section: AdminSection = state.value.section) {
        loadJob?.cancel()
        _state.value = AdminState(section = section)
        loadJob = viewModelScope.launch {
            val error = performRequest {
                _state.value = AdminState(section, repository.load(section), loading = false)
            }
            if (error != null) {
                _state.value = AdminState(section, loading = false, error = error)
            }
        }
    }

    suspend fun mutate(request: suspend AdminRepository.() -> Unit): AdminRequestException? {
        val error = performRequest { repository.request() }
        if (error == null) loadSection()
        return error
    }

    private suspend fun performRequest(request: suspend () -> Unit): AdminRequestException? = try {
        request()
        null
    } catch (error: AdminRequestException) {
        error
    } catch (_: IOException) {
        AdminRequestException(null, R.string.admin_error_network)
    }
}
