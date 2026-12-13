package ru.kafpin.eventplanner.ui.events

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.data.remote.dto.CreateEventRequestDto
import ru.kafpin.eventplanner.data.remote.dto.EventTypeDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateResponseDto
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest

class CreateEventViewModel(private val repository: EventRepository) : ViewModel() {

    private val _eventTypes = MutableLiveData<List<EventTypeDto>>()
    val eventTypes: LiveData<List<EventTypeDto>> = _eventTypes

    private val _templates = MutableLiveData<List<TemplateResponseDto>>()
    val templates: LiveData<List<TemplateResponseDto>> = _templates

    private val _creationSuccess = MutableLiveData<Boolean>()
    val creationSuccess: LiveData<Boolean> = _creationSuccess

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage
    private val _saving = MutableLiveData(false)
    val saving: LiveData<Boolean> = _saving
    init {
        viewModelScope.launch {
            _eventTypes.value = repository.getEventTypes()
            _templates.value = repository.getTemplates()
        }
    }

    fun createEvent(title: String, description: String?, typeId: Int, templateId: Long?, date: String? = null, location: String? = null) {
        if (_saving.value == true) return
        if (title.isBlank()) {
            _errorMessage.value = "Введите название мероприятия"
            return
        }
        _errorMessage.value = null
        _saving.value = true
        viewModelScope.launch {
            val request = CreateEventRequestDto(title.trim(), description?.trim(), typeId, templateId, date, location)
            val result = repository.createEvent(request)
            _saving.value = false
            result.onSuccess { _creationSuccess.value = true }
            result.onFailure { _errorMessage.value = (it as? EventRequestException)?.detail ?: "Не удалось создать мероприятие" }
        }
    }

    internal fun updateVisibility(template: TemplateResponseDto, visibility: TemplateVisibility) {
        if (_saving.value == true) return
        _errorMessage.value = null
        _saving.value = true
        viewModelScope.launch {
            val error = eventRequest {
                val changed = repository.updateTemplateVisibility(template.templateId, visibility.name)
                _templates.value = _templates.value.orEmpty().map {
                    if (it.templateId == changed.templateId) changed else it
                }
            }
            _errorMessage.value = error?.let { it.detail ?: "Не удалось изменить видимость шаблона" }
            _saving.value = false
        }
    }
}
