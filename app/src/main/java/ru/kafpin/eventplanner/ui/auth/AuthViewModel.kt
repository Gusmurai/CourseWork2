package ru.kafpin.eventplanner.ui.auth

import android.util.Patterns
import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.AuthResponseDto
import ru.kafpin.eventplanner.data.repository.AuthRepository

private val registrationPhonePattern = Regex(
    """(?=(?:[^0-9]*[0-9]){7,15}[^0-9]*$)\+?(?:[0-9]+[ -]?)?(?:\([0-9]+\)[ -]?)?[0-9](?:[ -]?[0-9])*"""
)

/**
 * Состояние экрана авторизации (UI State).
 */
sealed class AuthState {
    object Idle : AuthState()
    object Loading : AuthState()
    data class Success(val user: AuthResponseDto) : AuthState()
    data class Error(val message: String) : AuthState()
}

/**
 * ViewModel для управления состоянием входа и регистрации.
 */
class AuthViewModel(private val repository: AuthRepository) : ViewModel() {

    private val _authState = MutableLiveData<AuthState>(AuthState.Idle)
    val authState: LiveData<AuthState> = _authState

    fun login(email: String, password: String) {
        if (_authState.value == AuthState.Loading) return
        if (!validateEmail(email)) {
            _authState.value = AuthState.Error("Введите корректный E-mail")
            return
        }
        if (password.isBlank()) {
            _authState.value = AuthState.Error("Введите пароль")
            return
        }

        _authState.value = AuthState.Loading
        viewModelScope.launch {
            val result = repository.login(email.trim(), password)
            result.onSuccess { _authState.value = AuthState.Success(it) }
            result.onFailure { _authState.value = AuthState.Error(it.message ?: "Ошибка входа") }
        }
    }

    fun register(email: String, pass: String, confirmPass: String, firstName: String, lastName: String, phone: String?) {
        if (_authState.value == AuthState.Loading) return
        if (firstName.isBlank() || lastName.isBlank()) {
            _authState.value = AuthState.Error("Заполните имя и фамилию")
            return
        }
        if (!validateEmail(email)) {
            _authState.value = AuthState.Error("Некорректный формат E-mail")
            return
        }
        if (pass.length < 6) {
            _authState.value = AuthState.Error("Пароль должен содержать минимум 6 символов")
            return
        }
        if (pass != confirmPass) {
            _authState.value = AuthState.Error("Пароли не совпадают")
            return
        }

        val normalizedPhone = phone?.trim()?.takeIf { it.isNotEmpty() }
        if (normalizedPhone != null && (normalizedPhone.length > 20 || !registrationPhonePattern.matches(normalizedPhone))) {
            _authState.value = AuthState.Error("Некорректный номер телефона. Пример: +7 (999) 123-45-67")
            return
        }

        _authState.value = AuthState.Loading
        viewModelScope.launch {
            val result = repository.register(email.trim(), pass, firstName.trim(), lastName.trim(), normalizedPhone)
            result.onSuccess { _authState.value = AuthState.Success(it) }
            result.onFailure { _authState.value = AuthState.Error(it.message ?: "Ошибка регистрации") }
        }
    }

    private fun validateEmail(email: String): Boolean =
        email.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
}

internal fun authViewModelFactory(context: Context) = viewModelFactory {
    initializer {
        val app = context.applicationContext
        AuthViewModel(AuthRepository(ApiClient.getAuthApi(app), TokenManager(app)))
    }
}
