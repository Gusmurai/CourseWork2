package ru.kafpin.eventplanner.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import ru.kafpin.eventplanner.data.local.TokenManager

/**
 * OkHttp перехватчик для добавления JWT-токена в заголовок Authorization.
 */
class AuthInterceptor(private val tokenManager: TokenManager) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val token = tokenManager.getToken()

        val newRequest = if (originalRequest.header("Authorization") == null && !token.isNullOrBlank()) {
            originalRequest.newBuilder()
                .addHeader("Authorization", "Bearer $token")
                .build()
        } else {
            originalRequest
        }

        return chain.proceed(newRequest)
    }
}
