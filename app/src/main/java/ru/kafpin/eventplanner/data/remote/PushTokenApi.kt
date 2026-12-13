package ru.kafpin.eventplanner.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.PUT

interface PushTokenApi {
    @PUT("api/users/me/push-tokens")
    suspend fun register(@Header("Authorization") session: String, @Body token: PushToken): Response<Unit>

    @HTTP(method = "DELETE", path = "api/users/me/push-tokens", hasBody = true)
    suspend fun unregister(@Header("Authorization") session: String, @Body token: PushToken): Response<Unit>
}

data class PushToken(val token: String)
