package ru.kafpin.eventplanner.data.remote.dto

import com.google.gson.annotations.SerializedName

/**
 * DTO запроса на аутентификацию (Вход).
 */
data class LoginRequestDto(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

/**
 * DTO запроса на регистрацию нового пользователя.
 */
data class RegisterRequestDto(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("firstName") val firstName: String,
    @SerializedName("lastName") val lastName: String,
    @SerializedName("phone") val phone: String? = null
)

/**
 * DTO ответа сервера с JWT-токеном и базовой информацией о пользователе.
 */
data class AuthResponseDto(
    @SerializedName("token") val token: String,
    @SerializedName("userId") val userId: Long,
    @SerializedName("email") val email: String,
    @SerializedName("fullName") val fullName: String,
    @SerializedName("role") val role: String
)

/**
 * DTO стандартизированной ошибки от сервера Spring Boot.
 */
data class ErrorResponseDto(
    @SerializedName("message") val message: String?,
    @SerializedName("error") val error: String?,
    @SerializedName("status") val status: Int?
)