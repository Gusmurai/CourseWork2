package ru.kafpin.eventplanner.data.repository

import ru.kafpin.eventplanner.data.remote.EventApi
import ru.kafpin.eventplanner.data.remote.dto.UpdateProfileRequestDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

internal class ProfileRepository(private val api: EventApi) {
    suspend fun getProfile() = api.getMyProfile().requireBody()

    suspend fun updateProfile(request: UpdateProfileRequestDto) = api.updateMyProfile(request).requireBody()

    suspend fun uploadAvatar(bytes: ByteArray) = api.uploadAvatar(
        MultipartBody.Part.createFormData("photo", "avatar.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
    ).requireBody()

    suspend fun getFriends() = api.getFriends().requireBody()

    suspend fun getRequests() = api.getFriends("PENDING").requireBody()

    suspend fun searchUsers(query: String) = api.searchUsers(query).requireBody()

    suspend fun sendRequest(userId: Long) = api.sendFriendRequest(userId).checkStatus()

    suspend fun removeFriend(userId: Long) = api.removeFriend(userId).checkStatus()

    suspend fun respond(userId: Long, accept: Boolean) = api.respondToFriendRequest(userId, accept).checkStatus()
}
