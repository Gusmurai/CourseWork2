package ru.kafpin.eventplanner.data.remote.dto

data class AdminUserDto(
    val userId: Long,
    val email: String,
    val firstName: String,
    val lastName: String,
    val phone: String?,
    val role: String,
    val active: Boolean
)

data class UpdateAdminUserDto(val firstName: String, val lastName: String, val phone: String?)

data class NamedReferenceRequest(val name: String)

data class UnitReferenceRequest(val shortName: String, val fullName: String)
