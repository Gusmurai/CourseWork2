package ru.kafpin.eventplanner.data.remote.dto

data class UserProfileDto(
    val email: String,
    val firstName: String,
    val lastName: String,
    val phone: String?,
    val avatarUrl: String?,
    val reliabilityRating: Double?
)

data class UpdateProfileRequestDto(
    val firstName: String,
    val lastName: String,
    val phone: String?,
    val avatarUrl: String?
)
