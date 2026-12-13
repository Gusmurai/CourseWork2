package ru.kafpin.eventplanner.data.remote.dto

data class InboxNotificationDto(val id: Long, val subject: String, val body: String, val createdAt: String)

data class InboxPageDto(val items: List<InboxNotificationDto>, val nextBefore: Long?)

data class PendingCountsDto(val friendRequests: Int, val eventInvitations: Int) {
    val total get() = friendRequests + eventInvitations
}
