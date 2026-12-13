package ru.kafpin.eventplanner.data.remote

import okhttp3.MultipartBody
import okhttp3.ResponseBody

import retrofit2.Response
import retrofit2.http.*
import ru.kafpin.eventplanner.data.remote.dto.CreateEventRequestDto
import ru.kafpin.eventplanner.data.remote.dto.EventMemberDto
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.data.remote.dto.FriendSummaryDto
import ru.kafpin.eventplanner.data.remote.dto.InboxPageDto
import ru.kafpin.eventplanner.data.remote.dto.InviteUsersRequest
import ru.kafpin.eventplanner.data.remote.dto.InviteUsersResponse
import ru.kafpin.eventplanner.data.remote.dto.PendingCountsDto
import ru.kafpin.eventplanner.data.remote.dto.RescheduleEventRequestDto
import ru.kafpin.eventplanner.data.remote.dto.UpdateProfileRequestDto
import ru.kafpin.eventplanner.data.remote.dto.UserProfileDto
import ru.kafpin.eventplanner.data.remote.dto.UserSearchDto

interface EventApi {
    @GET("api/notifications")
    suspend fun getNotifications(@Query("before") before: Long?): Response<InboxPageDto>

    @GET("api/notifications/pending-counts")
    suspend fun getPendingCounts(): Response<PendingCountsDto>

    @GET("api/events/{id}")
    suspend fun getEvent(@Path("id") eventId: Long): Response<EventResponseDto>

    @GET("api/events/{id}/members")
    suspend fun getEventMembers(@Path("id") eventId: Long): Response<List<EventMemberDto>>

    @DELETE("api/events/{id}/members/{userId}")
    suspend fun removeEventMember(@Path("id") eventId: Long, @Path("userId") userId: Long): Response<Unit>

    @PUT("api/events/{id}/members/{userId}/role")
    suspend fun changeMemberRole(
        @Path("id") eventId: Long,
        @Path("userId") userId: Long,
        @Query("role") role: String
    ): Response<Unit>

    @PUT("api/events/{id}/reschedule")
    suspend fun rescheduleEvent(
        @Path("id") eventId: Long,
        @Body request: RescheduleEventRequestDto
    ): Response<EventResponseDto>

    @PUT("api/events/{id}/cancel")
    suspend fun cancelEvent(@Path("id") eventId: Long): Response<EventResponseDto>

    @PUT("api/events/{id}/complete")
    suspend fun completeEvent(@Path("id") eventId: Long): Response<EventResponseDto>

    @GET("api/events")
    suspend fun getMyEvents(@Query("status") status: String? = null): Response<List<EventResponseDto>>

    @GET("api/events/invitations")
    suspend fun getInvitations(): Response<List<EventResponseDto>>

    @PUT("api/events/{id}/invitation/respond")
    suspend fun respondToInvitation(@Path("id") eventId: Long, @Query("status") status: String): Response<Unit>

    @POST("api/events/{id}/invitations")
    suspend fun inviteUsers(@Path("id") eventId: Long, @Body request: InviteUsersRequest): Response<InviteUsersResponse>

    @GET("api/users")
    suspend fun searchUsers(@Query("query") query: String): Response<List<UserSearchDto>>

    @GET("api/users/friends")
    suspend fun getFriends(@Query("status") status: String = "ACCEPTED"): Response<List<FriendSummaryDto>>

    @GET("api/users/me")
    suspend fun getMyProfile(): Response<UserProfileDto>

    @Multipart
    @PUT("api/users/me/avatar")
    suspend fun uploadAvatar(@Part photo: MultipartBody.Part): Response<UserProfileDto>

    @GET("api/users/{id}/avatar")
    suspend fun getAvatar(@Path("id") userId: Long, @Query("v") version: String): Response<ResponseBody>

    @PUT("api/users/me")
    suspend fun updateMyProfile(@Body request: UpdateProfileRequestDto): Response<UserProfileDto>

    @POST("api/users/friends/{id}")
    suspend fun sendFriendRequest(@Path("id") userId: Long): Response<Unit>

    @DELETE("api/users/friends/{id}")
    suspend fun removeFriend(@Path("id") userId: Long): Response<Unit>

    @PUT("api/users/friends/{id}/response")
    suspend fun respondToFriendRequest(@Path("id") userId: Long, @Query("accept") accept: Boolean): Response<Unit>

    @POST("api/events")
    suspend fun createEvent(@Body request: CreateEventRequestDto): Response<EventResponseDto>
}
