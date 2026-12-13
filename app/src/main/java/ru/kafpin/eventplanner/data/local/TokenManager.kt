package ru.kafpin.eventplanner.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import javax.crypto.AEADBadTagException

/**
 * Менеджер сессии для безопасного хранения JWT-токена и ID пользователя.
 */
class TokenManager(context: Context) {

    private val sharedPreferences = synchronized(preferencesLock) {
        openPreferences(context.applicationContext)
    }

    private fun openPreferences(context: Context): SharedPreferences = try {
        createEncryptedPreferences(context).also { it.getString(KEY_TOKEN, null) }
    } catch (error: Exception) {
        val cannotDecrypt = generateSequence<Throwable>(error) { it.cause }
            .any { it is AEADBadTagException }
        if (!cannotDecrypt || !context.deleteSharedPreferences(PREFERENCES_NAME)) throw error

        Log.w(TAG, "Reset unreadable session preferences. Sign-in is required.")
        createEncryptedPreferences(context)
    }

    private fun createEncryptedPreferences(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFERENCES_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveAuthData(token: String, userId: Long, role: String, fullName: String) {
        sharedPreferences.edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_USER_ID, userId)
            .putString(KEY_ROLE, role)
            .putString(KEY_FULL_NAME, fullName)
            .apply()
    }

    fun getToken(): String? = sharedPreferences.getString(KEY_TOKEN, null)

    fun getUserId(): Long = sharedPreferences.getLong(KEY_USER_ID, -1L)

    fun getUserRole(): String? = sharedPreferences.getString(KEY_ROLE, null)

    fun getFullName(): String? = sharedPreferences.getString(KEY_FULL_NAME, null)
    fun getPushTokens(): Set<String> = sharedPreferences.getStringSet(KEY_PUSH_TOKENS, null).orEmpty().toSet()

    fun savePushTokens(tokens: Set<String>) {
        sharedPreferences.edit().putStringSet(KEY_PUSH_TOKENS, tokens).apply()
    }


    fun clearSession() {
        sharedPreferences.edit().clear().apply()
    }

    fun isLoggedIn(): Boolean = !getToken().isNullOrBlank()

    companion object {
        private const val TAG = "TokenManager"
        private const val PREFERENCES_NAME = "secure_user_prefs"
        private val preferencesLock = Any()
        private const val KEY_TOKEN = "jwt_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_ROLE = "user_role"
        private const val KEY_FULL_NAME = "user_full_name"
        private const val KEY_PUSH_TOKENS = "push_tokens"
    }
}
