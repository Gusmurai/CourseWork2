package ru.kafpin.eventplanner.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*
import ru.kafpin.eventplanner.data.remote.dto.*

interface TaskApi {
    @GET("api/events/{eventId}/tasks")
    suspend fun getEventTasks(@Path("eventId") eventId: Long): Response<List<TaskResponseDto>>

    @POST("api/events/{eventId}/tasks")
    suspend fun createTask(
        @Path("eventId") eventId: Long,
        @Body request: CreateTaskRequestDto
    ): Response<TaskResponseDto>

    @PUT("api/tasks/{taskId}")
    suspend fun updateTask(@Path("taskId") taskId: Long, @Body request: CreateTaskRequestDto): Response<TaskResponseDto>

    @DELETE("api/tasks/{taskId}")
    suspend fun deleteTask(@Path("taskId") taskId: Long): Response<Unit>

    @POST("api/tasks/{taskId}/book")
    suspend fun bookTask(
        @Path("taskId") taskId: Long,
        @Body request: BookTaskRequestDto
    ): Response<Unit>

    @POST("api/tasks/{taskId}/assign")
    suspend fun assignTask(
        @Path("taskId") taskId: Long,
        @Body request: AssignTaskRequestDto
    ): Response<Unit>

    @PUT("api/assignments/{assignmentId}/complete")
    suspend fun completeAssignment(
        @Path("assignmentId") assignmentId: Long,
        @Body request: CompleteTaskRequestDto
    ): Response<Unit>

    @DELETE("api/assignments/{assignmentId}")
    suspend fun cancelAssignment(@Path("assignmentId") assignmentId: Long): Response<Unit>

    @PUT("api/assignments/{assignmentId}/verify-onsite")
    suspend fun verifyAssignment(@Path("assignmentId") assignmentId: Long): Response<Unit>

    @PUT("api/tasks/{taskId}/moderation")
    suspend fun moderateTask(@Path("taskId") taskId: Long, @Query("approve") approve: Boolean): Response<Unit>
}

interface VotingApi {
    @PUT("api/events/{eventId}/voting-deadline")
    suspend fun setDeadline(@Path("eventId") eventId: Long, @Body deadline: Map<String, String>): Response<Unit>

    @GET("api/events/{eventId}/options")
    suspend fun getOptions(@Path("eventId") eventId: Long): Response<List<EventOptionResponseDto>>

    @POST("api/events/{eventId}/options")
    suspend fun addOption(
        @Path("eventId") eventId: Long,
        @Body request: CreateOptionRequestDto
    ): Response<EventOptionResponseDto>

    @POST("api/options/{optionId}/vote")
    suspend fun vote(@Path("optionId") optionId: Long): Response<Unit>

    @DELETE("api/options/{optionId}/vote")
    suspend fun removeVote(@Path("optionId") optionId: Long): Response<Unit>

    @POST("api/events/{eventId}/finalize-voting")
    suspend fun finalizeVoting(
        @Path("eventId") eventId: Long,
        @Body request: FinalizeVotingRequestDto
    ): Response<Unit>
}

interface ChatApi {
    @GET("api/events/{eventId}/chat")
    suspend fun getMessages(@Path("eventId") eventId: Long): Response<List<ChatMessageResponseDto>>

    @POST("api/events/{eventId}/chat")
    suspend fun sendMessage(
        @Path("eventId") eventId: Long,
        @Body request: SendChatMessageRequestDto
    ): Response<ChatMessageResponseDto>
}

interface FinanceApi {
    @GET("api/events/{eventId}/finance/discipline")
    suspend fun getDiscipline(@Path("eventId") eventId: Long): Response<DisciplineReportDto>

    @Streaming
    @GET("api/events/{eventId}/finance/discipline/export/excel")
    suspend fun downloadDisciplineExcel(@Path("eventId") eventId: Long): Response<ResponseBody>

    @Streaming
    @GET("api/events/{eventId}/finance/discipline/export/pdf")
    suspend fun downloadDisciplinePdf(@Path("eventId") eventId: Long): Response<ResponseBody>

    @GET("api/events/{eventId}/finance/summary")
    suspend fun getSummary(@Path("eventId") eventId: Long): Response<FinanceSummaryResponseDto>

    @Streaming
    @GET("api/events/{eventId}/finance/export/excel")
    suspend fun downloadExcel(@Path("eventId") eventId: Long): Response<ResponseBody>

    @Streaming
    @GET("api/events/{eventId}/finance/export/pdf")
    suspend fun downloadPdf(@Path("eventId") eventId: Long): Response<ResponseBody>
}
