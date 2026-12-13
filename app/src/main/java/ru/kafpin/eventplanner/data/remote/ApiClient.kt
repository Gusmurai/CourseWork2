package ru.kafpin.eventplanner.data.remote

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.util.Constants
import java.util.concurrent.TimeUnit

/**
 * Централизованный конфигуратор Retrofit клиента.
 */
object ApiClient {

    private var retrofit: Retrofit? = null

    fun getClient(context: Context): Retrofit {
        if (retrofit == null) {
            val tokenManager = TokenManager(context.applicationContext)

            // Сохраняем в Logcat методы и статусы запросов без данных из форм.
            val loggingInterceptor = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }

            val okHttpClient = OkHttpClient.Builder()
                .addInterceptor(loggingInterceptor)
                .addInterceptor(AuthInterceptor(tokenManager))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()

            retrofit = Retrofit.Builder()
                .baseUrl(Constants.baseUrl)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
        }
        return retrofit!!
    }

    fun getAuthApi(context: Context): AuthApi = getClient(context).create(AuthApi::class.java)

    fun getEventApi(context: Context): EventApi = getClient(context).create(EventApi::class.java)
    fun getReferenceApi(context: Context): ReferenceApi = getClient(context).create(ReferenceApi::class.java)

    fun getTaskApi(context: Context): TaskApi = getClient(context).create(TaskApi::class.java)
    fun getVotingApi(context: Context): VotingApi = getClient(context).create(VotingApi::class.java)
    fun getChatApi(context: Context): ChatApi = getClient(context).create(ChatApi::class.java)
    fun getFinanceApi(context: Context): FinanceApi = getClient(context).create(FinanceApi::class.java)
    fun getAdminApi(context: Context): AdminApi = getClient(context).create(AdminApi::class.java)
}
