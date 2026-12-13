package ru.kafpin.eventplanner.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import ru.kafpin.eventplanner.data.remote.dto.AuthResponseDto
import ru.kafpin.eventplanner.data.remote.dto.LoginRequestDto
import ru.kafpin.eventplanner.data.remote.dto.RegisterRequestDto

/**
 * Retrofit интерфейс для работы с эндпоинтами аутентификации сервера Spring Boot.
 */
interface AuthApi {

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequestDto): Response<AuthResponseDto>

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequestDto): Response<AuthResponseDto>
}