package ru.kafpin.eventplanner.data.repository

import com.google.gson.Gson
import retrofit2.Response
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.AdminApi
import ru.kafpin.eventplanner.data.remote.ReferenceApi
import ru.kafpin.eventplanner.data.remote.dto.AdminUserDto
import ru.kafpin.eventplanner.data.remote.dto.ErrorResponseDto
import ru.kafpin.eventplanner.data.remote.dto.NamedReferenceRequest
import ru.kafpin.eventplanner.data.remote.dto.UnitReferenceRequest
import ru.kafpin.eventplanner.data.remote.dto.UpdateAdminUserDto

enum class AdminSection {
    USERS, EVENT_TYPES, TASK_CATEGORIES, UNITS
}

sealed interface AdminEntry {
    data class User(val account: AdminUserDto) : AdminEntry
    data class Reference(val section: AdminSection, val id: Int, val name: String, val abbreviation: String? = null) : AdminEntry
}

class AdminRequestException(val detail: String?, val fallback: Int) : Exception(detail)

class AdminRepository(
    private val adminApi: AdminApi,
    private val referenceApi: ReferenceApi
) {
    suspend fun load(section: AdminSection): List<AdminEntry> = when (section) {
        AdminSection.USERS -> adminApi.getUsers().requireBody().map { AdminEntry.User(it) }
        AdminSection.EVENT_TYPES -> referenceApi.getEventTypes().requireBody()
            .map { AdminEntry.Reference(section, it.typeId, it.name) }.sortedBy { it.name }
        AdminSection.TASK_CATEGORIES -> referenceApi.getTaskCategories().requireBody()
            .map { AdminEntry.Reference(section, it.categoryId, it.name) }.sortedBy { it.name }
        AdminSection.UNITS -> referenceApi.getUnitsOfMeasure().requireBody()
            .map { AdminEntry.Reference(section, it.unitId, it.fullName, it.shortName) }.sortedBy { it.name }
    }

    suspend fun saveReference(section: AdminSection, id: Int?, name: String, abbreviation: String) {
        val response = when (section) {
            AdminSection.UNITS -> {
                val request = UnitReferenceRequest(abbreviation, name)
                if (id == null) adminApi.createUnit(request) else adminApi.updateUnit(id, request)
            }
            AdminSection.EVENT_TYPES, AdminSection.TASK_CATEGORIES -> saveNamedReference(section.referenceResource(), id, name)
            AdminSection.USERS -> error("A user is not a reference entry")
        }
        response.checkStatus()
    }

    suspend fun deleteReference(section: AdminSection, id: Int) {
        adminApi.deleteReference(section.referenceResource(), id).checkStatus()
    }

    private fun AdminSection.referenceResource(): String = when (this) {
        AdminSection.EVENT_TYPES -> "event-types"
        AdminSection.TASK_CATEGORIES -> "task-categories"
        AdminSection.UNITS -> "units-of-measure"
        AdminSection.USERS -> error("A user is not a reference entry")
    }

    private suspend fun saveNamedReference(resource: String, id: Int?, name: String): Response<Unit> {
        val request = NamedReferenceRequest(name)
        return if (id == null) adminApi.createNamedReference(resource, request)
        else adminApi.updateNamedReference(resource, id, request)
    }

    suspend fun updateUser(id: Long, request: UpdateAdminUserDto) {
        adminApi.updateUser(id, request).checkStatus()
    }

    suspend fun setActive(id: Long, active: Boolean) {
        adminApi.setActive(id, active).checkStatus()
    }

    private fun <T> Response<T>.requireBody(): T {
        checkStatus()
        return body() ?: throw AdminRequestException(null, R.string.admin_error_generic)
    }

    private fun Response<*>.checkStatus() {
        if (isSuccessful) return
        val detail = errorBody()?.use { body ->
            runCatching { Gson().fromJson(body.charStream(), ErrorResponseDto::class.java)?.message }.getOrNull()
        }
        val fallback = when (code()) {
            401, 403 -> R.string.admin_error_access
            else -> R.string.admin_error_generic
        }
        throw AdminRequestException(detail, fallback)
    }
}
