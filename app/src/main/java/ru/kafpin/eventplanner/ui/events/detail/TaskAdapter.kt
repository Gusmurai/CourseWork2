package ru.kafpin.eventplanner.ui.events.detail

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.TaskResponseDto
import ru.kafpin.eventplanner.databinding.ItemTaskBinding
import java.math.BigDecimal

class TaskAdapter(
    private var canEdit: Boolean,
    private var staff: Boolean,
    private val book: (TaskResponseDto) -> Unit,
    private val assign: (TaskResponseDto) -> Unit,
    private val review: (TaskResponseDto) -> Unit,
    private val showAssignments: (TaskResponseDto) -> Unit,
    private val manage: (TaskResponseDto) -> Unit
) : ListAdapter<TaskResponseDto, TaskAdapter.Holder>(Diff) {

    fun updatePermissions(canEdit: Boolean, staff: Boolean) {
        if (this.canEdit == canEdit && this.staff == staff) return
        this.canEdit = canEdit
        this.staff = staff
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemTaskBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(task: TaskResponseDto) {
            val context = binding.root.context
            val approved = task.status == "APPROVED"
            val assignments = task.assignments.orEmpty()
            binding.tvTaskTitle.text = task.title
            val progress = task.progress()
            binding.tvTaskStatus.setText(progress.label)
            progress.background?.let { binding.root.setCardBackgroundColor(ContextCompat.getColor(context, it)) }
                ?: binding.root.setCardBackgroundColor(com.google.android.material.color.MaterialColors.getColor(
                    binding.root, com.google.android.material.R.attr.colorSurfaceContainerLow
                ))
            binding.tvTaskCategory.text = task.categoryName
            binding.tvTaskDescription.text = task.description
            binding.tvTaskDescription.isVisible = !task.description.isNullOrBlank()
            val participants = assignments.filterNot { it.status == "CANCELLED" }.map { it.participantName }.distinct()
            binding.taskParticipants.isVisible = participants.isNotEmpty()
            binding.taskParticipants.text = context.getString(R.string.tasks_participants, participants.joinToString(", "))
            binding.tvQuantityInfo.text = if (approved) context.getString(
                R.string.tasks_remaining_of, task.remainingQuantity.display(), task.requiredQuantity.display(),
                task.unitShortName
            ) else context.getString(R.string.tasks_required, task.requiredQuantity.display(), task.unitShortName)
            val minimum = if (task.unitShortName.isPieceUnit()) BigDecimal.ONE else BigDecimal("0.01")
            val canAllocate = canEdit && approved && task.remainingQuantity >= minimum
            binding.btnBook.isVisible = canAllocate
            binding.btnBook.setOnClickListener { book(task) }
            binding.btnAssign.isVisible = canAllocate && staff
            binding.btnAssign.setOnClickListener { assign(task) }
            binding.btnManageTask.isVisible = canEdit && task.editable
            binding.btnManageTask.setOnClickListener { manage(task) }
            binding.btnReview.isVisible = canEdit && staff && task.status == "PENDING"
            binding.btnReview.setOnClickListener { review(task) }
            binding.btnAssignments.isVisible = assignments.isNotEmpty()
            binding.btnAssignments.text = context.getString(R.string.tasks_assignments_count, assignments.size)
            binding.btnAssignments.setOnClickListener { showAssignments(task) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<TaskResponseDto>() {
        override fun areItemsTheSame(old: TaskResponseDto, new: TaskResponseDto) = old.taskId == new.taskId
        override fun areContentsTheSame(old: TaskResponseDto, new: TaskResponseDto) = old == new
    }
}

internal fun BigDecimal.display(): String = stripTrailingZeros().toPlainString().replace('.', ',')

internal fun String.isPieceUnit() = trim().replace(".", "").equals("шт", ignoreCase = true)

internal enum class TaskProgress(val label: Int, val background: Int?) {
    AVAILABLE(R.string.tasks_status_available, R.color.task_available),
    BOOKED(R.string.tasks_booking_open, R.color.task_booked),
    COMPLETED(R.string.tasks_booking_done, R.color.task_completed),
    VERIFIED(R.string.tasks_booking_verified, R.color.task_verified),
    PENDING(R.string.tasks_status_pending, null),
    REJECTED(R.string.tasks_status_rejected, null),
    CANCELLED(R.string.tasks_status_cancelled, null)
}

internal fun TaskResponseDto.progress(): TaskProgress {
    return when (status) {
        "PENDING" -> TaskProgress.PENDING
        "REJECTED" -> TaskProgress.REJECTED
        "APPROVED" -> {
            val verified = assignments.orEmpty().filter { it.status == "CONFIRMED_ON_SITE" }.sumOf { it.quantity }
            val completed = assignments.orEmpty().filter { it.status == "COMPLETED" }.sumOf { it.quantity }
            when {
                remainingQuantity.signum() > 0 -> TaskProgress.AVAILABLE
                verified >= requiredQuantity -> TaskProgress.VERIFIED
                verified + completed >= requiredQuantity -> TaskProgress.COMPLETED
                else -> TaskProgress.BOOKED
            }
        }
        else -> TaskProgress.CANCELLED
    }
}
