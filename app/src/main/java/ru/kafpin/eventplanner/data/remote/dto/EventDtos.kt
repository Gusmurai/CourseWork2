package ru.kafpin.eventplanner.data.remote.dto

import com.google.gson.annotations.SerializedName

data class EventResponseDto(
    @SerializedName("eventId") val eventId: Long,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("status") val status: String,
    @SerializedName("eventTypeName") val eventTypeName: String,
    @SerializedName("creatorName") val creatorName: String,
    @SerializedName("finalDate") val finalDate: String?,
    @SerializedName("finalLocation") val finalLocation: String?,
    @SerializedName("createdAt") val createdAt: String,
    @SerializedName("memberRole") val memberRole: String? = null,
    val votingClosesAt: String? = null,
    val votingClosed: Boolean = false
)

data class InviteUsersRequest(val userIds: List<Long>)
data class InviteUsersResponse(val invitedCount: Int)
data class EventMemberDto(
    val userId: Long, val fullName: String, val email: String?, val role: String,
    val removable: Boolean = false, val avatarUrl: String? = null
)
data class RescheduleEventRequestDto(val newDate: String?, val newLocation: String?)

data class UserSearchDto(val userId: Long, val firstName: String, val lastName: String, val email: String, val avatarUrl: String? = null)
data class FriendSummaryDto(
    val userId: Long,
    val fullName: String,
    val email: String,
    @SerializedName(value = "incomingRequest", alternate = ["isIncomingRequest"])
    val incomingRequest: Boolean = false,
    val avatarUrl: String? = null
)

data class CreateEventRequestDto(
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("typeId") val typeId: Int,
    @SerializedName("templateId") val templateId: Long? = null,
    val finalDate: String? = null,
    val finalLocation: String? = null
)

data class EventTypeDto(
    @SerializedName("typeId") val typeId: Int,
    @SerializedName("name") val name: String
)

data class TemplateResponseDto(
    @SerializedName("templateId") val templateId: Long,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("eventTypeName") val eventTypeName: String,
    @SerializedName("isSystem") val isSystem: Boolean,
    val visibility: String? = null,
    val owned: Boolean = false,
    val typeId: Int? = null,
    val saved: Boolean = false,
    val author: String? = null,
    val items: List<TemplateItemPreviewDto>? = null
)

data class CreateTemplateDto(val eventId: Long, val title: String, val visibility: String)

data class TemplateItemPreviewDto(
    val title: String,
    val quantity: java.math.BigDecimal,
    val unit: String,
    val categoryId: Int? = null,
    val unitId: Int? = null,
    val estimatedCost: java.math.BigDecimal? = null
)

data class TemplateDraftDto(val typeId: Int, val title: String, val description: String?, val visibility: String?,
    val items: List<TemplateItemDraftDto>)

data class TemplateItemDraftDto(val title: String, val categoryId: Int, val unitId: Int,
    val quantity: java.math.BigDecimal, val estimatedCost: java.math.BigDecimal?)
