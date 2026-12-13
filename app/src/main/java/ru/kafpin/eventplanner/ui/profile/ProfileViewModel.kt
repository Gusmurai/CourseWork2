package ru.kafpin.eventplanner.ui.profile

import android.content.ContentResolver
import android.net.Uri

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.kafpin.eventplanner.R
import java.io.IOException
import ru.kafpin.eventplanner.data.remote.dto.UpdateProfileRequestDto
import ru.kafpin.eventplanner.data.remote.dto.UserProfileDto
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.ProfileRepository
import ru.kafpin.eventplanner.data.repository.eventRequest

internal data class ProfileDraft(
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val avatarUrl: String = ""
) {
    fun toRequest() = UpdateProfileRequestDto(
        firstName.trim(), lastName.trim(),
        phone.trim().takeIf(String::isNotEmpty), avatarUrl.trim().takeIf(String::isNotEmpty)
    )
}

internal data class ProfileState(
    val profile: UserProfileDto? = null,
    val draft: ProfileDraft = ProfileDraft(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: EventRequestException? = null
) {
    val busy get() = loading || saving
}

internal class ProfileViewModel(private val repository: ProfileRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileState())
    val state = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (state.value.busy || state.value.profile != null) return
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val error = eventRequest { setProfile(repository.getProfile(), saved = false) }
            mutableState.update { it.copy(loading = false, error = error) }
        }
    }

    fun updateDraft(draft: ProfileDraft) {
        mutableState.update { if (it.draft == draft) it else it.copy(draft = draft, saved = false) }
    }

    fun save() {
        val current = state.value
        if (current.busy || current.profile == null) return
        val request = current.draft.toRequest()
        if (request.firstName.isBlank() || request.lastName.isBlank()) return

        mutableState.update { it.copy(saving = true, error = null, saved = false) }
        viewModelScope.launch {
            val error = eventRequest { setProfile(repository.updateProfile(request), saved = true) }
            mutableState.update { it.copy(saving = false, error = error) }
        }
    }

    fun uploadAvatar(resolver: ContentResolver, uri: Uri) {
        if (state.value.busy || state.value.profile == null) return
        mutableState.update { it.copy(saving = true, error = null, saved = false) }
        viewModelScope.launch {
            val error = eventRequest {
                val data = try {
                    withContext(Dispatchers.IO) { encodeAvatar(resolver, uri) }
                } catch (_: IOException) {
                    throw EventRequestException(null, R.string.avatar_read_error)
                } catch (_: SecurityException) {
                    throw EventRequestException(null, R.string.avatar_read_error)
                }
                val profile = repository.uploadAvatar(data)
                mutableState.update { it.copy(profile = profile, draft = it.draft.copy(avatarUrl = profile.avatarUrl.orEmpty())) }
            }
            mutableState.update { it.copy(saving = false, error = error) }
        }
    }

    private fun setProfile(profile: UserProfileDto, saved: Boolean) {
        val draft = ProfileDraft(
            profile.firstName, profile.lastName, profile.phone.orEmpty(), profile.avatarUrl.orEmpty()
        )
        mutableState.update { it.copy(profile = profile, draft = draft, saved = saved) }
    }
}
