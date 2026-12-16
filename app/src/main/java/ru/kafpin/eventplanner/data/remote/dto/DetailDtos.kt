package ru.kafpin.eventplanner.data.remote.dto

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

// --- ЗАДАЧИ ---
data class TaskResponseDto(
    @SerializedName("taskId") val taskId: Long,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("categoryName") val categoryName: String,
    @SerializedName("unitShortName") val unitShortName: String,
    @SerializedName("requiredQuantity") val requiredQuantity: BigDecimal,
    @SerializedName("bookedQuantity") val bookedQuantity: BigDecimal,
    @SerializedName("remainingQuantity") val remainingQuantity: BigDecimal,
    @SerializedName("estimatedCost") val estimatedCost: BigDecimal?,
    @SerializedName("deadline") val deadline: String?,
    @SerializedName("status") val status: String,
    @SerializedName("authorName") val authorName: String,
    @SerializedName("assignments") val assignments: List<TaskAssignmentDto>?,
    val categoryId: Int? = null,
    val unitId: Int? = null,
    val editable: Boolean = false,
    val deletable: Boolean = false
)

data class TaskAssignmentDto(
    val assignmentId: Long,
    val participantName: String,
    val quantity: BigDecimal,
    val actualExpense: BigDecimal?,
    val status: String,
    val mine: Boolean
)

data class BookTaskRequestDto(
    @SerializedName("allocatedQuantity") val allocatedQuantity: BigDecimal
)

data class AssignTaskRequestDto(
    @SerializedName("assigneeId") val assigneeId: Long,
    @SerializedName("allocatedQuantity") val allocatedQuantity: BigDecimal
)

data class CompleteTaskRequestDto(
    @SerializedName("actualExpense") val actualExpense: BigDecimal?
)

data class CreateTaskRequestDto(
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("categoryId") val categoryId: Int,
    @SerializedName("unitId") val unitId: Int,
    @SerializedName("requiredQuantity") val requiredQuantity: BigDecimal,
    @SerializedName("estimatedCost") val estimatedCost: BigDecimal?
)

data class TaskCategoryDto(
    @SerializedName("categoryId") val categoryId: Int,
    @SerializedName("name") val name: String
)

data class UnitOfMeasureDto(
    @SerializedName("unitId") val unitId: Int,
    @SerializedName("shortName") val shortName: String,
    @SerializedName("fullName") val fullName: String
)

// --- ГОЛОСОВАНИЕ ---
data class EventOptionResponseDto(
    @SerializedName("optionId") val optionId: Long,
    @SerializedName("optionType") val optionType: String,
    @SerializedName("optionValue") val optionValue: String,
    @SerializedName("votesCount") val votesCount: Long,
    @SerializedName("votedByMe") val votedByMe: Boolean
)

data class CreateOptionRequestDto(
    @SerializedName("optionType") val optionType: String,
    @SerializedName("optionValue") val optionValue: String
)

data class FinalizeVotingRequestDto(
    @SerializedName("dateOptionId") val dateOptionId: Long?,
    @SerializedName("locationOptionId") val locationOptionId: Long?
)

// --- ЧАТ ---
data class ChatMessageResponseDto(
    @SerializedName("messageId") val messageId: Long,
    @SerializedName("senderId") val senderId: Long,
    @SerializedName("senderName") val senderName: String,
    @SerializedName("messageText") val messageText: String,
    @SerializedName("sentAt") val sentAt: String
)

data class SendChatMessageRequestDto(
    @SerializedName("messageText") val messageText: String
)

// --- ФИНАНСЫ ---
data class FinanceSummaryResponseDto(
    @SerializedName("totalPlanned") val totalPlanned: BigDecimal?,
    @SerializedName("totalSpent") val totalSpent: BigDecimal,
    @SerializedName("acceptedMemberCount") val acceptedMemberCount: Int,
    @SerializedName("sharePerPerson") val sharePerPerson: BigDecimal,
    @SerializedName("balances") val balances: List<MemberBalanceDto>,
    @SerializedName("transfers") val transfers: List<TransferDto>?
) {
    data class MemberBalanceDto(
        @SerializedName("userId") val userId: Long,
        @SerializedName("fullName") val fullName: String,
        @SerializedName("totalPaid") val totalPaid: BigDecimal,
        @SerializedName("share") val share: BigDecimal?,
        @SerializedName("balance") val balance: BigDecimal,
        @SerializedName("reliabilityRating") val reliabilityRating: Double?
    )

    data class TransferDto(
        val fromUserId: Long,
        val fromName: String,
        val toUserId: Long,
        val toName: String,
        val amount: BigDecimal
    )
}

data class DisciplineReportDto(val eventTitle: String, val guests: List<Guest>) {
    data class Guest(
        val fullName: String,
        val taken: Long,
        val completedOnTime: Long,
        val cancelled: Long,
        val reliabilityIndex: Double?
    )
}
