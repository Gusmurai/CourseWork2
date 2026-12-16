package ru.kafpin.eventplanner.ui.events.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.text.InputFilter
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.CreateTaskRequestDto
import ru.kafpin.eventplanner.data.remote.dto.EventMemberDto
import ru.kafpin.eventplanner.data.remote.dto.TaskAssignmentDto
import ru.kafpin.eventplanner.data.remote.dto.TaskResponseDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.eventRequest
import ru.kafpin.eventplanner.databinding.FragmentEventTasksBinding
import ru.kafpin.eventplanner.ui.events.isArchived
import java.math.BigDecimal
import java.math.RoundingMode

class EventTasksFragment : Fragment(R.layout.fragment_event_tasks) {

    private val eventId get() = requireArguments().getLong(ARG_EVENT_ID)
    private val bookingsOnly get() = requireArguments().getBoolean(ARG_BOOKINGS_ONLY)
    private val detailsViewModel get() = (requireParentFragment() as EventDetailFragment).detailsViewModel
    private val staff get() = detailsViewModel.state.value.let { state ->
        if (state.event == null) requireArguments().getBoolean(ARG_STAFF) else state.staff
    }
    private val archived get() = detailsViewModel.state.value.event?.isArchived() ?: requireArguments().getBoolean(ARG_ARCHIVED)
    private var dialog: AlertDialog? = null
    private var loadingForm = false
    private var selectedCategory: String? = null

    private val viewModel: EventTasksViewModel by viewModels(ownerProducer = { requireParentFragment() }) {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                EventTasksViewModel(eventId, EventDetailRepository.create(context))
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentEventTasksBinding.bind(view)
        selectedCategory = savedInstanceState?.getString("taskCategoryFilter") ?: selectedCategory
        val adapter = TaskAdapter(!archived, staff, ::book, ::assign, ::review, ::showAssignments, ::manageTask)
        val bookingsAdapter = BookingAdapter { task, assignment ->
            assignmentActions(task, assignment, bookingLabel(task, assignment))
        }
        binding.rvTasks.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTasks.adapter = if (bookingsOnly) bookingsAdapter else adapter
        binding.taskListHeader.isVisible = !bookingsOnly
        binding.fabAddTask.apply {
            isVisible = !bookingsOnly && !archived
            setText(if (staff) R.string.tasks_add else R.string.tasks_propose)
            setOnClickListener { openTaskEditor() }
        }
        binding.btnShareList.setOnClickListener { share() }
        binding.swipeRefreshTasks.setOnRefreshListener {
            if (!viewModel.state.value.saving) viewModel.reload() else binding.swipeRefreshTasks.isRefreshing = false
        }
        binding.retryTasks.setOnClickListener { viewModel.reload() }
        fun render(state: TaskState) {
            val tasks = if (bookingsOnly) state.tasks.filter { task -> task.assignments.orEmpty().any { it.mine } } else state.tasks
            val filtered = tasks.filter { selectedCategory == null || it.categoryName == selectedCategory }
            binding.taskCategoryFilter.text = selectedCategory?.let { getString(R.string.tasks_filter_category_selected, it) }
                ?: getString(R.string.tasks_all_categories)
            val empty = if (bookingsOnly) {
                val bookings = filtered.flatMap { task ->
                    task.assignments.orEmpty().filter { it.mine }.map { task to it }
                }
                bookingsAdapter.submitList(bookings)
                bookings.isEmpty()
            } else {
                adapter.submitList(filtered.sortedBy { it.progress().ordinal })
                filtered.isEmpty()
            }
            binding.eventReadiness.isVisible = !bookingsOnly && !state.loading && state.error == null
            binding.eventReadiness.text = getString(R.string.tasks_readiness, readiness(state.tasks))
            binding.swipeRefreshTasks.isRefreshing = state.loading
            binding.tasksOffline.isVisible = state.offline && state.error == null
            binding.tasksEmpty.isVisible = !state.loading && (empty || state.error != null)
            binding.tasksMessage.text = state.error?.let(::messageFor)
                ?: getString(when {
                    selectedCategory != null -> R.string.tasks_no_matches
                    bookingsOnly -> R.string.tasks_no_bookings
                    else -> R.string.tasks_empty
                })
            binding.retryTasks.isVisible = state.error != null || state.offline
            adapter.updatePermissions(canEdit(), staff)
            binding.fabAddTask.isEnabled = canEdit()
            binding.btnShareList.isEnabled = state.tasks.any { it.status == "APPROVED" }
        }
        binding.taskCategoryFilter.setOnClickListener {
            val categories = (viewModel.state.value.tasks.filter { task ->
                !bookingsOnly || task.assignments.orEmpty().any { it.mine }
            }.map { it.categoryName } + listOfNotNull(selectedCategory)).distinct().sorted()
            val labels = listOf(getString(R.string.tasks_all_categories)) + categories
            show(MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.tasks_category)
                .setSingleChoiceItems(labels.toTypedArray(), categories.indexOf(selectedCategory) + 1) { dialog, index ->
                    selectedCategory = categories.getOrNull(index - 1)
                    dialog.dismiss()
                    render(viewModel.state.value)
                }
                .setNegativeButton(R.string.action_cancel_ru, null))
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state.collect { render(it) }
                }
                launch {
                    var previousStaff = staff
                    detailsViewModel.state.map { it.event }.distinctUntilChanged().collect {
                        adapter.updatePermissions(canEdit(), staff)
                        binding.fabAddTask.isVisible = !bookingsOnly && !archived
                        binding.fabAddTask.setText(if (staff) R.string.tasks_add else R.string.tasks_propose)
                        if (archived) dialog?.dismiss()
                        if (staff != previousStaff) viewModel.reload()
                        previousStaff = staff
                    }
                }
            }
        }
        if (!bookingsOnly) viewModel.reload()
    }

    override fun onResume() {
        super.onResume()
        if (bookingsOnly && !viewModel.state.value.saving) viewModel.reload()
    }

    private fun manageTask(task: TaskResponseDto) {
        if (!canEdit() || !task.editable) return
        val actions = if (task.deletable) listOf(R.string.tasks_edit, R.string.tasks_delete) else listOf(R.string.tasks_edit)
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(task.title)
            .setItems(actions.map(::getString).toTypedArray()) { _, index ->
                if (actions[index] == R.string.tasks_edit) openTaskEditor(task) else confirmDelete(task)
            }
            .setNegativeButton(R.string.action_cancel_ru, null))
    }

    private fun confirmDelete(task: TaskResponseDto) {
        val confirmation = if (task.bookedQuantity.signum() > 0) R.string.tasks_delete_with_bookings else R.string.tasks_delete_confirm
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.tasks_delete)
            .setMessage(getString(confirmation, task.title))
            .setPositiveButton(R.string.tasks_delete) { _, _ ->
                submit(R.string.tasks_deleted) { deleteTask(task.taskId) }
            }
            .setNegativeButton(R.string.action_cancel_ru, null))
    }

    private fun openTaskEditor(task: TaskResponseDto? = null) {
        if (!canEdit() || loadingForm) return
        loadingForm = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val repository = viewModel.repository
                val error = eventRequest {
                    val categories = repository.getCategories()
                    val units = repository.getUnits()
                    if (categories.isEmpty() || units.isEmpty()) {
                        message(getString(R.string.tasks_references_missing))
                        return@eventRequest
                    }
                    val form = formColumn()
                    val title = form.field(R.string.tasks_title, maxLength = 100)
                    val description = form.field(R.string.tasks_description)
                    val category = form.selector(R.string.tasks_category, categories.map { it.name })
                    val unit = form.selector(R.string.tasks_unit, units.map { it.fullName })
                    val quantity = form.field(R.string.tasks_quantity, numeric = true)
                    val cost = form.field(R.string.tasks_estimate, numeric = true)
                    if (task != null) {
                        val categoryIndex = categories.indexOfFirst { it.categoryId == task.categoryId }
                        val unitIndex = units.indexOfFirst { it.unitId == task.unitId }
                        if (categoryIndex < 0 || unitIndex < 0) {
                            message(getString(R.string.tasks_references_missing))
                            return@eventRequest
                        }
                        title.editText?.setText(task.title)
                        description.editText?.setText(task.description)
                        category.setSelection(categoryIndex)
                        unit.setSelection(unitIndex)
                        unit.isEnabled = task.bookedQuantity.signum() == 0
                        quantity.editText?.setText(task.requiredQuantity.display())
                        cost.editText?.setText(task.estimatedCost?.display())
                    }
                    val label = when {
                        task != null -> R.string.tasks_edit
                        staff -> R.string.tasks_add
                        else -> R.string.tasks_propose
                    }
                    editor(label, form) { current ->
                        val name = title.value()
                        val amount = taskDecimal(quantity.value())
                        val planned = taskDecimal(cost.value())
                        title.error = if (name.isBlank()) getString(R.string.admin_required) else null
                        val selectedUnit = units[unit.selectedItemPosition]
                        quantity.error = when {
                            amount == null || amount.signum() <= 0 -> getString(R.string.tasks_positive)
                            task != null && amount < task.bookedQuantity ->
                                getString(R.string.tasks_minimum_booked, task.bookedQuantity.display())
                            selectedUnit.shortName.isPieceUnit() && amount.stripTrailingZeros().scale() > 0 ->
                                getString(R.string.tasks_whole_pieces)
                            else -> null
                        }
                        cost.error = if (cost.value().isNotBlank() && planned == null) getString(R.string.tasks_decimal) else null
                        if (title.error == null && quantity.error == null && cost.error == null && amount != null) {
                            val request = CreateTaskRequestDto(
                                name, description.value().ifBlank { null },
                                categories[category.selectedItemPosition].categoryId,
                                selectedUnit.unitId, amount, planned
                            )
                            current.dismiss()
                            if (task == null) submit(R.string.tasks_saved) { createTask(eventId, request) }
                            else submit(R.string.tasks_updated) { updateTask(task.taskId, request) }
                        }
                    }
                }
                if (error != null) message(messageFor(error))
            } finally {
                loadingForm = false
            }
        }
    }

    private fun book(task: TaskResponseDto) {
        if (!canEdit()) return
        openAllocationForm(task)
    }

    private fun assign(task: TaskResponseDto) {
        if (!canEdit() || !staff || loadingForm) return
        loadingForm = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val error = eventRequest {
                    val members = detailsViewModel.getMembers()
                    if (members.isEmpty()) {
                        message(getString(R.string.manage_no_members))
                    } else if (canEdit() && staff) {
                        openAllocationForm(task, members)
                    }
                }
                if (error != null) message(messageFor(error))
            } finally {
                loadingForm = false
            }
        }
    }

    private fun openAllocationForm(task: TaskResponseDto, members: List<EventMemberDto> = emptyList()) {
        val form = formColumn()
        val assignee = members.takeIf { it.isNotEmpty() }?.let {
            val names = listOf(getString(R.string.tasks_choose_assignee)) + it.map(EventMemberDto::fullName)
            form.selector(R.string.tasks_assignee, names)
        }
        val whole = task.unitShortName.isPieceUnit()
        val field = form.field(R.string.tasks_quantity, numeric = true)
        if (whole) field.editText?.inputType = InputType.TYPE_CLASS_NUMBER
        val title = if (assignee == null) R.string.tasks_book else R.string.tasks_assign
        editor(title, form, getString(
            R.string.tasks_available, task.title, task.remainingQuantity.display(), task.unitShortName
        )) { current ->
            val selected = assignee?.let { members.getOrNull(it.selectedItemPosition - 1) }
            val amount = taskDecimal(field.value())
            if (assignee != null && selected == null) {
                assignee.performClick()
            } else if (whole && amount != null && amount.stripTrailingZeros().scale() > 0) {
                field.error = getString(R.string.tasks_whole_pieces)
            } else if (amount == null || amount.signum() <= 0 || amount > task.remainingQuantity) {
                field.error = getString(R.string.tasks_limit, task.remainingQuantity.display())
            } else {
                current.dismiss()
                if (selected == null) {
                    submit(R.string.tasks_booked) { bookTask(task.taskId, amount) }
                } else if (staff) {
                    submit(R.string.tasks_assigned) { assignTask(task.taskId, selected.userId, amount) }
                }
            }
        }
    }

    private fun review(task: TaskResponseDto) {
        if (!canEdit()) return
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.tasks_review)
            .setMessage(task.title)
            .setPositiveButton(R.string.tasks_approve) { _, _ ->
                submit(R.string.tasks_approved) { moderateTask(task.taskId, true) }
            }
            .setNegativeButton(R.string.tasks_reject) { _, _ ->
                submit(R.string.tasks_rejected) { moderateTask(task.taskId, false) }
            }
            .setNeutralButton(android.R.string.cancel, null))
    }

    private fun showAssignments(task: TaskResponseDto) {
        val assignments = task.assignments.orEmpty()
        if (assignments.isEmpty()) return
        val rows = assignments.map { bookingLabel(task, it) }.toTypedArray()
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(task.title)
            .setItems(rows) { _, index -> assignmentActions(task, assignments[index], rows[index]) }
            .setNegativeButton(android.R.string.cancel, null))
    }

    private inner class BookingAdapter(
        private val open: (TaskResponseDto, TaskAssignmentDto) -> Unit
    ) : ListAdapter<Pair<TaskResponseDto, TaskAssignmentDto>, BookingHolder>(
        object : DiffUtil.ItemCallback<Pair<TaskResponseDto, TaskAssignmentDto>>() {
            override fun areItemsTheSame(old: Pair<TaskResponseDto, TaskAssignmentDto>, new: Pair<TaskResponseDto, TaskAssignmentDto>) =
                old.second.assignmentId == new.second.assignmentId
            override fun areContentsTheSame(old: Pair<TaskResponseDto, TaskAssignmentDto>, new: Pair<TaskResponseDto, TaskAssignmentDto>) =
                old == new
        }
    ) {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = BookingHolder(
            LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false)
        )
        override fun onBindViewHolder(holder: BookingHolder, position: Int) {
            val (task, assignment) = getItem(position)
            holder.title.text = task.title
            holder.details.text = bookingLabel(task, assignment)
            holder.itemView.setOnClickListener { open(task, assignment) }
        }
    }

    private class BookingHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(android.R.id.text1)
        val details: TextView = view.findViewById(android.R.id.text2)
    }

    private fun bookingLabel(task: TaskResponseDto, assignment: TaskAssignmentDto): String {
        val label = getString(R.string.tasks_booking_summary, assignment.participantName,
            assignment.quantity.display(), task.unitShortName, assignmentStatus(assignment.status))
        val expense = assignment.actualExpense
        return if (expense != null && assignment.status in listOf("COMPLETED", "CONFIRMED_ON_SITE")) {
            label + "\n" + getString(R.string.tasks_booking_expense, expense.display())
        } else label
    }

    private fun readiness(tasks: List<TaskResponseDto>): Int {
        val approved = tasks.filter { it.status == "APPROVED" && it.requiredQuantity.signum() > 0 }
        if (approved.isEmpty()) return 0
        val total = approved.fold(BigDecimal.ZERO) { sum, task ->
            val completed = task.assignments.orEmpty().filter {
                it.status == "COMPLETED" || it.status == "CONFIRMED_ON_SITE"
            }.fold(BigDecimal.ZERO) { quantity, assignment -> quantity + assignment.quantity }
            sum + completed.min(task.requiredQuantity).divide(task.requiredQuantity, 10, RoundingMode.DOWN)
        }
        return total.multiply(BigDecimal(100)).divide(BigDecimal(approved.size), 0, RoundingMode.DOWN).toInt()
    }

    private fun assignmentActions(task: TaskResponseDto, assignment: TaskAssignmentDto, label: String) {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(task.title)
            .setMessage(label)
            .setNeutralButton(android.R.string.cancel, null)
        if (canEdit() && assignment.mine && assignment.status == "BOOKED") {
            builder.setPositiveButton(R.string.tasks_complete) { _, _ -> complete(assignment) }
            builder.setNegativeButton(R.string.tasks_cancel_booking) { _, _ ->
                submit(R.string.tasks_cancelled) { cancelAssignment(assignment.assignmentId) }
            }
        } else if (canEdit() && staff && (assignment.status == "COMPLETED" || assignment.status == "BOOKED")) {
            builder.setPositiveButton(R.string.tasks_verify) { _, _ ->
                submit(R.string.tasks_verified) { verifyAssignment(assignment.assignmentId) }
            }
        }
        show(builder)
    }

    private fun complete(assignment: TaskAssignmentDto) {
        val form = formColumn()
        val field = form.field(R.string.tasks_actual, numeric = true)
        editor(R.string.tasks_complete, form) { current ->
            val expense = taskDecimal(field.value())
            if (field.value().isNotBlank() && expense == null) {
                field.error = getString(R.string.tasks_decimal)
            } else {
                current.dismiss()
                submit(R.string.tasks_completed) { completeAssignment(assignment.assignmentId, expense) }
            }
        }
    }

    private fun canEdit(): Boolean = !archived && viewModel.state.value.let { !it.saving && !it.loading && !it.offline && it.error == null }

    private fun submit(success: Int, operation: suspend EventDetailRepository.() -> Unit) {
        if (!canEdit()) return
        viewLifecycleOwner.lifecycleScope.launch {
            val error = viewModel.mutate(operation)
            message(error?.let(::messageFor) ?: getString(success))
        }
    }

    private fun share() {
        val tasks = viewModel.state.value.tasks.filter { it.status == "APPROVED" }
        if (tasks.isEmpty()) return
        val text = tasks.joinToString("\n", prefix = getString(R.string.tasks_title_list) + "\n\n") {
            val mark = if (it.remainingQuantity.signum() == 0) "[✓]" else "[ ]"
            val quantity = getString(R.string.tasks_remaining_of, it.remainingQuantity.display(),
                it.requiredQuantity.display(), it.unitShortName)
            "$mark ${it.title} · $quantity"
        }
        requireContext().getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(getString(R.string.tasks_title_list), text))
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.tasks_share)))
    }

    private fun editor(title: Int, form: LinearLayout, body: String? = null, save: (AlertDialog) -> Unit) {
        val content = ScrollView(requireContext()).apply { addView(form) }
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setView(content)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
        body?.let(builder::setMessage)
        val current = show(builder)
        current.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { save(current) }
    }

    private fun show(builder: MaterialAlertDialogBuilder): AlertDialog = builder.show().also { dialog = it }

    private fun formColumn() = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(8), dp(24), dp(8))
    }

    private fun LinearLayout.field(label: Int, numeric: Boolean = false, maxLength: Int = 0): TextInputLayout {
        val field = TextInputLayout(context).apply { hint = getString(label) }
        val input = TextInputEditText(field.context).apply {
            setSingleLine()
            if (numeric) useTaskDecimalInput()
            else inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            if (maxLength > 0) filters = arrayOf(InputFilter.LengthFilter(maxLength))
        }
        field.addView(input)
        addView(field, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        return field
    }

    private fun LinearLayout.selector(label: Int, labels: List<String>): Spinner {
        val selector = Spinner(context).apply {
            id = View.generateViewId()
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, labels).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
        }
        addView(TextView(context).apply {
            setText(label)
            labelFor = selector.id
            setPadding(0, dp(8), 0, 0)
        })
        addView(selector, LinearLayout.LayoutParams(-1, dp(48)))
        return selector
    }

    private fun TextInputLayout.value() = editText?.text?.toString()?.trim().orEmpty()

    private fun assignmentStatus(status: String) = getString(when (status) {
        "BOOKED" -> R.string.tasks_booking_open
        "COMPLETED" -> R.string.tasks_booking_done
        "CONFIRMED_ON_SITE" -> R.string.tasks_booking_verified
        else -> R.string.tasks_booking_cancelled
    })

    private fun messageFor(error: EventRequestException) = error.detail ?: getString(error.fallback)
    private fun message(text: String) = Snackbar.make(requireView(), text, Snackbar.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("taskCategoryFilter", selectedCategory)
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_EVENT_ID = "arg_event_id"
        private const val ARG_STAFF = "arg_staff"
        private const val ARG_ARCHIVED = "arg_archived"
        private const val ARG_BOOKINGS_ONLY = "arg_bookings_only"

        fun newInstance(eventId: Long, staff: Boolean, archived: Boolean, bookingsOnly: Boolean = false) = EventTasksFragment().apply {
            arguments = Bundle().apply {
                putLong(ARG_EVENT_ID, eventId)
                putBoolean(ARG_STAFF, staff)
                putBoolean(ARG_ARCHIVED, archived)
                putBoolean(ARG_BOOKINGS_ONLY, bookingsOnly)
            }
        }
    }
}

internal fun TextInputEditText.useTaskDecimalInput() {
    keyListener = DigitsKeyListener.getInstance("0123456789.,")
    setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
}

private val taskDecimalPattern = Regex("[0-9]{1,8}([.,][0-9]{1,2})?")

internal fun taskDecimal(value: String): BigDecimal? =
    value.takeIf(taskDecimalPattern::matches)?.replace(',', '.')?.toBigDecimalOrNull()
