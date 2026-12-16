package ru.kafpin.eventplanner.data.repository

import android.content.Context
import okhttp3.ResponseBody
import ru.kafpin.eventplanner.data.local.AppDatabase
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.*
import ru.kafpin.eventplanner.data.remote.dto.*
import java.math.BigDecimal

class EventDetailRepository private constructor(
    private val taskApi: TaskApi,
    private val votingApi: VotingApi,
    private val chatApi: ChatApi,
    private val financeApi: FinanceApi,
    private val referenceApi: ReferenceApi,
    private val cache: EventCache
) {
    // Задачи
    suspend fun getTasks(eventId: Long) = cache.read(eventId, "tasks") { taskApi.getEventTasks(eventId) }

    suspend fun bookTask(taskId: Long, quantity: BigDecimal) =
        taskApi.bookTask(taskId, BookTaskRequestDto(quantity)).checkStatus()

    suspend fun assignTask(taskId: Long, assigneeId: Long, quantity: BigDecimal) =
        taskApi.assignTask(taskId, AssignTaskRequestDto(assigneeId, quantity)).checkStatus()

    suspend fun createTask(eventId: Long, request: CreateTaskRequestDto) =
        taskApi.createTask(eventId, request).checkStatus()

    suspend fun updateTask(taskId: Long, request: CreateTaskRequestDto) =
        taskApi.updateTask(taskId, request).checkStatus()

    suspend fun deleteTask(taskId: Long) = taskApi.deleteTask(taskId).checkStatus()

    suspend fun moderateTask(taskId: Long, approve: Boolean) = taskApi.moderateTask(taskId, approve).checkStatus()

    suspend fun cancelAssignment(assignmentId: Long) = taskApi.cancelAssignment(assignmentId).checkStatus()

    suspend fun completeAssignment(assignmentId: Long, expense: BigDecimal?) =
        taskApi.completeAssignment(assignmentId, CompleteTaskRequestDto(expense)).checkStatus()

    suspend fun verifyAssignment(assignmentId: Long) = taskApi.verifyAssignment(assignmentId).checkStatus()

    suspend fun getCategories(): List<TaskCategoryDto> = referenceApi.getTaskCategories().requireBody()

    suspend fun getUnits(): List<UnitOfMeasureDto> = referenceApi.getUnitsOfMeasure().requireBody()

    // Голосование
    suspend fun getOptions(eventId: Long) = cache.read(eventId, "votes") { votingApi.getOptions(eventId) }

    suspend fun setVotingDeadline(eventId: Long, closesAt: String) =
        votingApi.setDeadline(eventId, mapOf("closesAt" to closesAt)).checkStatus()

    suspend fun addOption(eventId: Long, request: CreateOptionRequestDto) =
        votingApi.addOption(eventId, request).checkStatus()

    suspend fun vote(optionId: Long) = votingApi.vote(optionId).checkStatus()

    suspend fun removeVote(optionId: Long) = votingApi.removeVote(optionId).checkStatus()

    suspend fun finalizeVoting(eventId: Long, request: FinalizeVotingRequestDto) =
        votingApi.finalizeVoting(eventId, request).checkStatus()

    // Чат
    suspend fun getMessages(eventId: Long) = cache.read(eventId, "chat") { chatApi.getMessages(eventId) }

    suspend fun sendMessage(eventId: Long, text: String): ChatMessageResponseDto =
        chatApi.sendMessage(eventId, SendChatMessageRequestDto(text)).requireBody()

    // Финансы и отчеты
    suspend fun getFinanceSummary(eventId: Long) = cache.read(eventId, "finance") { financeApi.getSummary(eventId) }

    suspend fun downloadExcel(eventId: Long): ResponseBody = financeApi.downloadExcel(eventId).requireBody()
    suspend fun downloadPdf(eventId: Long): ResponseBody = financeApi.downloadPdf(eventId).requireBody()

    suspend fun getDiscipline(eventId: Long) = cache.read(eventId, "discipline-v2") { financeApi.getDiscipline(eventId) }
    suspend fun downloadDisciplineExcel(eventId: Long) = financeApi.downloadDisciplineExcel(eventId).requireBody()
    suspend fun downloadDisciplinePdf(eventId: Long) = financeApi.downloadDisciplinePdf(eventId).requireBody()

    companion object {
        fun create(context: Context) = EventDetailRepository(
            ApiClient.getTaskApi(context), ApiClient.getVotingApi(context), ApiClient.getChatApi(context),
            ApiClient.getFinanceApi(context), ApiClient.getReferenceApi(context),
            EventCache(AppDatabase.getDatabase(context).eventDao(), TokenManager(context).getUserId())
        )
    }
}
