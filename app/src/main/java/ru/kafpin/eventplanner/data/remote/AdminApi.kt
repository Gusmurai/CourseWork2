package ru.kafpin.eventplanner.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import ru.kafpin.eventplanner.data.remote.dto.AdminUserDto
import ru.kafpin.eventplanner.data.remote.dto.NamedReferenceRequest
import ru.kafpin.eventplanner.data.remote.dto.UnitReferenceRequest
import ru.kafpin.eventplanner.data.remote.dto.UpdateAdminUserDto

interface AdminApi {
    @GET("api/admin/users")
    suspend fun getUsers(): Response<List<AdminUserDto>>

    @PUT("api/admin/users/{id}")
    suspend fun updateUser(@Path("id") id: Long, @Body request: UpdateAdminUserDto): Response<Unit>

    @PUT("api/admin/users/{id}/status")
    suspend fun setActive(@Path("id") id: Long, @Query("active") active: Boolean): Response<Unit>

    @POST("api/admin/references/{reference}")
    suspend fun createNamedReference(
        @Path("reference") reference: String,
        @Body request: NamedReferenceRequest
    ): Response<Unit>

    @PUT("api/admin/references/{reference}/{id}")
    suspend fun updateNamedReference(
        @Path("reference") reference: String,
        @Path("id") id: Int,
        @Body request: NamedReferenceRequest
    ): Response<Unit>

    @DELETE("api/admin/references/{reference}/{id}")
    suspend fun deleteReference(@Path("reference") reference: String, @Path("id") id: Int): Response<Unit>

    @POST("api/admin/references/units-of-measure")
    suspend fun createUnit(@Body request: UnitReferenceRequest): Response<Unit>

    @PUT("api/admin/references/units-of-measure/{id}")
    suspend fun updateUnit(@Path("id") id: Int, @Body request: UnitReferenceRequest): Response<Unit>
}
