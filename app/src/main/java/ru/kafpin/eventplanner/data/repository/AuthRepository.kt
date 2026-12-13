package ru.kafpin.eventplanner.data.repository

import com.google.gson.Gson
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.AuthApi
import ru.kafpin.eventplanner.data.remote.dto.AuthResponseDto
import ru.kafpin.eventplanner.data.remote.dto.ErrorResponseDto
import ru.kafpin.eventplanner.data.remote.dto.LoginRequestDto
import ru.kafpin.eventplanner.data.remote.dto.RegisterRequestDto

/**
 * Репозиторий аутентификации. Отвечает за вызов сетевых методов и сохранение сессии.
 */
class AuthRepository(
    private val authApi: AuthApi,
    private val tokenManager: TokenManager
) {
    suspend fun login(email: String, password: String): Result<AuthResponseDto> {
        return try {
            val response = authApi.login(LoginRequestDto(email, password))
            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                tokenManager.saveAuthData(data.token, data.userId, data.role, data.fullName)
                Result.success(data)
            } else {
                val errorMsg = parseError(response.errorBody()?.string())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Не удалось подключиться к серверу. Проверьте соединение."))
        }
    }

    suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        phone: String?
    ): Result<AuthResponseDto> {
        return try {
            val request = RegisterRequestDto(email, password, firstName, lastName, phone)
            val response = authApi.register(request)
            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                tokenManager.saveAuthData(data.token, data.userId, data.role, data.fullName)
                Result.success(data)
            } else {
                val errorMsg = parseError(response.errorBody()?.string())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка сети: ${e.localizedMessage}"))
        }
    }

    private fun parseError(json: String?): String {
        return try {
            if (!json.isNullOrBlank()) {
                val err = Gson().fromJson(json, ErrorResponseDto::class.java)
                err.message ?: "Произошла ошибка при выполнении запроса"
            } else {
                "Неизвестная ошибка сервера"
            }
        } catch (_: Exception) {
            "Ошибка обработки ответа сервера"
        }
    }
}