package ru.kafpin.eventplanner.data.repository

import com.google.gson.Gson
import retrofit2.Response
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.ErrorResponseDto
import java.io.IOException

internal suspend fun eventRequest(operation: suspend () -> Unit): EventRequestException? = try {
    operation()
    null
} catch (error: EventRequestException) {
    error
} catch (_: IOException) {
    EventRequestException(null, R.string.events_network_error)
}

internal fun <T> Response<T>.requireBody(): T {
    checkStatus()
    return body() ?: throw EventRequestException(null, R.string.events_request_error)
}

internal fun Response<*>.checkStatus() {
    if (isSuccessful) return
    val error = errorBody()?.use {
        runCatching { Gson().fromJson(it.charStream(), ErrorResponseDto::class.java)?.message }.getOrNull()
    }
    val fallback = when (code()) {
        401, 403 -> R.string.events_access_error
        else -> R.string.events_request_error
    }
    throw EventRequestException(error, fallback)
}
