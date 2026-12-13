package ru.kafpin.eventplanner.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.DELETE
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import ru.kafpin.eventplanner.data.remote.dto.CreateTemplateDto
import ru.kafpin.eventplanner.data.remote.dto.EventTypeDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateResponseDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateDraftDto

interface ReferenceApi {

    @GET("api/references/event-types")
    suspend fun getEventTypes(): Response<List<EventTypeDto>>

    @GET("api/templates")
    suspend fun getTemplates(@Query("usableOnly") usableOnly: Boolean = false): Response<List<TemplateResponseDto>>

    @GET("api/admin/templates")
    suspend fun getSystemTemplates(): Response<List<TemplateResponseDto>>

    @POST("api/admin/templates")
    suspend fun createSystemTemplate(@Body draft: TemplateDraftDto): Response<TemplateResponseDto>

    @POST("api/templates/drafts")
    suspend fun createTemplateDraft(@Body draft: TemplateDraftDto): Response<TemplateResponseDto>

    @PUT("api/templates/{id}/draft")
    suspend fun updateTemplateDraft(@Path("id") id: Long, @Body draft: TemplateDraftDto): Response<TemplateResponseDto>

    @PUT("api/admin/templates/{id}")
    suspend fun updateSystemTemplate(@Path("id") id: Long, @Body draft: TemplateDraftDto): Response<TemplateResponseDto>

    @PUT("api/templates/{id}/saved")
    suspend fun saveTemplate(@Path("id") id: Long): Response<Unit>

    @DELETE("api/templates/{id}/saved")
    suspend fun unsaveTemplate(@Path("id") id: Long): Response<Unit>

    @POST("api/templates")
    suspend fun createTemplate(@Body request: CreateTemplateDto): Response<TemplateResponseDto>

    @PUT("api/templates/{id}/visibility")
    suspend fun updateTemplateVisibility(@Path("id") id: Long, @Query("visibility") visibility: String): Response<TemplateResponseDto>

    @GET("api/references/task-categories")
    suspend fun getTaskCategories(): Response<List<ru.kafpin.eventplanner.data.remote.dto.TaskCategoryDto>>

    @GET("api/references/units-of-measure")
    suspend fun getUnitsOfMeasure(): Response<List<ru.kafpin.eventplanner.data.remote.dto.UnitOfMeasureDto>>
}
