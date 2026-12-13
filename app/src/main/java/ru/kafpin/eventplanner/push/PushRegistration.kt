package ru.kafpin.eventplanner.push

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.PushToken
import ru.kafpin.eventplanner.data.remote.PushTokenApi
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Последовательно регистрирует актуальный токен, удаляет прежние привязки и завершает сессию. */
object PushRegistration {
    private const val REQUEST_TIMEOUT = 10_000L
    private val lock = Mutex()

    fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    suspend fun sync(context: Context, refreshedToken: String? = null) {
        if (!isConfigured(context)) return
        val app = context.applicationContext
        val completed = withTimeoutOrNull(REQUEST_TIMEOUT) {
            lock.withLock {
                val session = TokenManager(app)
                if (session.getUserRole() == "ROLE_ADMIN") return@withLock
                val jwt = session.getToken() ?: return@withLock
                val messaging = FirebaseMessaging.getInstance()
                try {
                    messaging.isAutoInitEnabled = true
                    val token = refreshedToken ?: messaging.token.awaitCompletion()
                    val api = ApiClient.getClient(app).create(PushTokenApi::class.java)
                    // Сохраняем токен до отправки, чтобы суметь снять привязку после сетевого тайм-аута.
                    session.savePushTokens(session.getPushTokens() + token)
                    if (api.register("Bearer $jwt", PushToken(token)).isSuccessful) {
                        removeTokens(api, session, jwt, session.getPushTokens() - token)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("PushRegistration", "Не удалось обновить регистрацию Push")
                }
            }
        }
        if (completed == null) Log.w("PushRegistration", "Истекло время обновления регистрации Push")
    }

    suspend fun signOut(context: Context): Boolean = lock.withLock {
        val app = context.applicationContext
        val session = TokenManager(app)
        val jwt = session.getToken()
        val messaging = if (isConfigured(app)) FirebaseMessaging.getInstance() else null
        val registered = session.getPushTokens()
        val removed = if (registered.isEmpty() || jwt == null) {
            true
        } else {
            try {
                val api = ApiClient.getClient(app).create(PushTokenApi::class.java)
                withTimeoutOrNull(REQUEST_TIMEOUT) { removeTokens(api, session, jwt, registered) } == true
            } catch (_: IOException) {
                false
            }
        }

        if (!removed) {
            // Если сервер недоступен, Firebase может отозвать текущий токен на своей стороне.
            if (messaging == null || !revokeCurrentToken(messaging, session.getPushTokens())) return@withLock false
        }
        messaging?.isAutoInitEnabled = false
        session.clearSession()
        app.getSystemService(NotificationManager::class.java)?.cancelAll()
        true
    }

    private suspend fun removeTokens(api: PushTokenApi, session: TokenManager, jwt: String, tokens: Set<String>): Boolean {
        for (token in tokens) {
            if (!api.unregister("Bearer $jwt", PushToken(token)).isSuccessful) return false
            session.savePushTokens(session.getPushTokens() - token)
        }
        return true
    }

    private suspend fun revokeCurrentToken(messaging: FirebaseMessaging, tokens: Set<String>): Boolean {
        return try {
            withTimeoutOrNull(REQUEST_TIMEOUT) {
                if (tokens != setOf(messaging.token.awaitCompletion())) {
                    return@withTimeoutOrNull false
                }
                messaging.isAutoInitEnabled = false
                messaging.deleteToken().awaitCompletion()
                true
            } == true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            false
        }
    }
}

private suspend fun <T> Task<T>.awaitCompletion(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        when {
            task.isCanceled -> continuation.cancel()
            task.isSuccessful -> continuation.resume(task.result)
            else -> continuation.resumeWithException(task.exception ?: IOException("Firebase task failed"))
        }
    }
}
