package ru.kafpin.eventplanner.ui.events.detail

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayoutMediator
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.AppDatabase
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.EventMemberDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.data.repository.eventRequest
import ru.kafpin.eventplanner.databinding.DialogRescheduleEventBinding
import ru.kafpin.eventplanner.databinding.FragmentEventDetailBinding
import ru.kafpin.eventplanner.ui.events.displayEventDate
import ru.kafpin.eventplanner.ui.events.eventStatusLabel
import ru.kafpin.eventplanner.ui.events.templateVisibilityOptions
import ru.kafpin.eventplanner.ui.profile.AvatarView
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

class EventDetailFragment : Fragment(R.layout.fragment_event_detail) {
    private val eventId get() = requireArguments().getLong("eventId")
    private val initialRole get() = arguments?.getString("memberRole")
    private val initialArchived get() = arguments?.getBoolean("archived") == true
    private val compactHeight get() = resources.configuration.screenHeightDp < 480
    private var tabMediator: TabLayoutMediator? = null
    private var binding: FragmentEventDetailBinding? = null
    private var dialog: Dialog? = null
    private var reschedulePicker: Dialog? = null
    private var loadingMembers = false

    internal val detailsViewModel: EventDetailsViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                val referenceApi = ApiClient.getReferenceApi(context)
                EventDetailsViewModel(
                    eventId,
                    EventRepository(
                        ApiClient.getEventApi(context), referenceApi,
                        AppDatabase.getDatabase(context).eventDao(), TokenManager(context).getUserId()
                    ),
                    EventDetailRepository.create(context)
                )
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentEventDetailBinding.bind(view).also { this.binding = it }
        binding.toolbar.title = arguments?.getString("eventTitle") ?: getString(R.string.event_detail_title)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.toolbar.setOnClickListener { showEventDetails() }
        binding.confirmedLocation.setOnClickListener { showEventDetails() }
        run {
            binding.toolbar.inflateMenu(R.menu.menu_event_detail_compact)
            binding.toolbar.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.compact_event_details -> showEventDetails()
                    R.id.compact_event_invite -> openInvite()
                    R.id.compact_event_members -> openMembers()
                    R.id.event_save_template -> showSaveTemplate()
                    R.id.event_edit_schedule -> showRescheduleForm()
                    R.id.compact_event_manage -> openManagement()
                    else -> return@setOnMenuItemClickListener false
                }
                true
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            binding.eventSummary.isVisible = !insets.isVisible(WindowInsetsCompat.Type.ime())
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)
        binding.inviteFromDetail.setOnClickListener { openInvite() }
        binding.eventMembers.setOnClickListener { openMembers() }
        binding.manageEvent.setOnClickListener { openManagement() }
        binding.retryEventDetail.setOnClickListener { detailsViewModel.refresh() }

        binding.viewPager.adapter = EventPagerAdapter(
            this, eventId, initialRole == "ORGANIZER" || initialRole == "HELPER", initialArchived
        )
        val tabs = listOf(R.string.event_tab_tasks, R.string.tasks_my_bookings, R.string.event_tab_voting,
            R.string.event_tab_finance, R.string.event_tab_chat)
        tabMediator = TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.setText(tabs[position])
        }.also { it.attach() }

        render(binding, detailsViewModel.state.value)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { detailsViewModel.state.collect { render(binding, it) } }
                launch {
                    detailsViewModel.notices.collect { notice ->
                        message(notice.detail ?: getString(notice.stringId))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        detailsViewModel.refresh()
    }

    private fun render(binding: FragmentEventDetailBinding, state: EventDetailsState) {
        val event = state.event
        val date = if (event != null) event.finalDate else arguments?.getString("finalDate")
        val location = if (event != null) event.finalLocation else arguments?.getString("finalLocation")
        val status = event?.status ?: arguments?.getString("eventStatus")
        val role = if (event != null) event.memberRole else initialRole
        val open = if (event != null) state.open else !initialArchived
        val organizer = role == "ORGANIZER"
        val canInvite = organizer || role == "HELPER"

        if (event != null) binding.toolbar.title = event.title
        binding.eventStatus.setText(eventStatusLabel(status))
        binding.eventStatus.isVisible = status != null
        binding.confirmedDate.isVisible = !compactHeight && !date.isNullOrBlank()
        binding.confirmedDate.text = date?.let { getString(R.string.voting_final_date, displayEventDate(it)) }
        binding.confirmedLocation.isVisible = !compactHeight && !location.isNullOrBlank()
        binding.confirmedLocation.text = location?.let { getString(R.string.voting_final_location, it) }

        binding.detailActions.isVisible = !compactHeight && (role != null || state.event != null)
        binding.eventMembers.isEnabled = !loadingMembers && state.event != null
        binding.manageEvent.isVisible = open && organizer
        binding.manageEvent.isEnabled = state.canManage && !loadingMembers
        binding.inviteFromDetail.isVisible = open && canInvite
        binding.inviteFromDetail.isEnabled = state.canInvite
        binding.toolbar.menu.findItem(R.id.compact_event_manage)?.apply {
            isVisible = compactHeight && open && organizer
            isEnabled = state.canManage && !loadingMembers
        }
        binding.toolbar.menu.findItem(R.id.compact_event_invite)?.apply {
            isVisible = compactHeight && open && canInvite
            isEnabled = state.canInvite
        }
        binding.toolbar.menu.findItem(R.id.compact_event_details)?.isVisible = compactHeight
        binding.toolbar.menu.findItem(R.id.compact_event_members)?.apply {
            isVisible = compactHeight
            isEnabled = !loadingMembers && state.event != null
        }
        binding.toolbar.menu.findItem(R.id.event_save_template)?.apply {
            isVisible = state.organizer
            isEnabled = !state.busy && state.eventError == null
        }
        binding.toolbar.menu.findItem(R.id.event_edit_schedule)?.apply {
            isVisible = open && organizer
            isEnabled = state.canReschedule
        }
        binding.eventDetailProgress.isVisible = state.busy || loadingMembers
        binding.retryEventDetail.isVisible = state.eventError != null
        binding.retryEventDetail.isEnabled = !state.busy
        binding.eventDetailError.isVisible = state.eventError != null
        binding.eventDetailError.text = state.eventError?.let { it.detail ?: getString(it.fallback) }
    }

    private fun showSaveTemplate() {
        val event = detailsViewModel.state.value.event ?: return
        val title = android.widget.EditText(requireContext()).apply {
            hint = getString(R.string.template_name)
            setText(event.title)
            filters = arrayOf(android.text.InputFilter.LengthFilter(100))
        }
        val admin = TokenManager(requireContext()).getUserRole() == "ROLE_ADMIN"
        val options = templateVisibilityOptions(admin)
        val visibility = android.widget.Spinner(requireContext()).apply {
            adapter = ArrayAdapter(requireContext(), R.layout.item_event_spinner_label, options.map { getString(it.label) })
        }
        val form = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val margin = (24 * resources.displayMetrics.density).toInt()
            setPadding(margin, 0, margin, 0)
            addView(title)
            addView(visibility)
        }
        val editor = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.template_save).setView(form)
            .setNegativeButton(R.string.action_cancel_ru, null)
            .setPositiveButton(android.R.string.ok, null).create()
        show(editor)
        editor.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val name = title.text.toString().trim()
            if (name.isEmpty()) {
                title.error = getString(R.string.admin_required)
                return@setOnClickListener
            }
            detailsViewModel.saveTemplate(name, options[visibility.selectedItemPosition].name)
            editor.dismiss()
        }
    }

    private fun openInvite() {
        if (!detailsViewModel.state.value.canInvite) return
        val args = Bundle().apply { putLong("eventId", eventId) }
        findNavController().navigate(R.id.action_eventDetailFragment_to_inviteEventFragment, args)
    }

    private fun openManagement() {
        val state = detailsViewModel.state.value
        if (!state.canManage || loadingMembers) return
        val actions = ManagementAction.entries.filter { it != ManagementAction.RESCHEDULE || state.canReschedule }
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.manage_title)
            .setItems(actions.map { getString(it.label) }.toTypedArray()) { _, index ->
                when (actions[index]) {
                    ManagementAction.MEMBERS -> openMembers()
                    ManagementAction.RESCHEDULE -> showRescheduleForm()
                    ManagementAction.COMPLETE -> confirmChange(ManagementAction.COMPLETE, R.string.manage_complete_prompt) {
                        detailsViewModel.complete()
                    }
                    ManagementAction.CANCEL -> confirmChange(ManagementAction.CANCEL, R.string.manage_cancel_prompt) {
                        detailsViewModel.cancel()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    private fun openMembers() {
        if (loadingMembers || detailsViewModel.state.value.event == null) return
        loadingMembers = true
        binding?.let { render(it, detailsViewModel.state.value) }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val error = eventRequest {
                    showMembers(detailsViewModel.getMembers())
                }
                if (error != null) message(error.detail ?: getString(error.fallback))
            } finally {
                loadingMembers = false
                binding?.let { render(it, detailsViewModel.state.value) }
            }
        }
    }

    private fun showMembers(members: List<EventMemberDto>) {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.members_title)
            .setNegativeButton(android.R.string.cancel, null)
        if (members.isEmpty()) {
            builder.setMessage(R.string.manage_no_members)
        } else {
            val labels = members.map { member ->
                val role = getString(when (member.role) {
                    "ORGANIZER" -> R.string.members_role_organizer
                    "HELPER" -> R.string.manage_role_helper
                    else -> R.string.manage_role_guest
                })
                listOfNotNull("${member.fullName} · $role", member.email).joinToString("\n")
            }
            val canManage = detailsViewModel.state.value.canManage
            val adapter = object : ArrayAdapter<String>(requireContext(), R.layout.item_event_spinner_label, labels) {
                override fun areAllItemsEnabled() = false
                override fun isEnabled(position: Int) = canManage && members[position].role != "ORGANIZER"

                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val view = convertView as? android.widget.LinearLayout ?: createMemberRow()
                    (view.getChildAt(0) as AvatarView).display(members[position].avatarUrl)
                    (view.getChildAt(1) as android.widget.TextView).text = labels[position]
                    return view
                }
            }
            builder.setAdapter(adapter) { _, index -> memberActions(members[index]) }
        }
        show(builder.create())
    }

    private fun createMemberRow() = android.widget.LinearLayout(requireContext()).apply {
        val density = resources.displayMetrics.density
        val margin = (16 * density).toInt()
        val size = (44 * density).toInt()
        gravity = android.view.Gravity.CENTER_VERTICAL
        setPadding(margin, margin / 2, margin, margin / 2)
        addView(AvatarView(context), android.widget.LinearLayout.LayoutParams(size, size))
        val label = layoutInflater.inflate(R.layout.item_event_spinner_label, this, false)
        addView(label, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun memberActions(member: EventMemberDto) {
        val roleAction = if (member.role == "HELPER") R.string.manage_remove_helper else R.string.manage_make_helper
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(member.fullName)
            .setPositiveButton(roleAction) { _, _ -> confirmRole(member) }
            .setNeutralButton(android.R.string.cancel, null)
        if (member.removable) {
            builder.setNegativeButton(R.string.members_remove) { _, _ -> confirmRemoval(member) }
        } else {
            builder.setMessage(R.string.members_removal_unavailable)
        }
        show(builder.create())
    }

    private fun confirmRemoval(member: EventMemberDto) {
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.members_remove)
            .setMessage(getString(R.string.members_remove_prompt, member.fullName))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.members_remove) { _, _ -> detailsViewModel.removeMember(member) }
            .create())
    }

    private fun confirmRole(member: EventMemberDto) {
        val isHelper = member.role == "HELPER"
        val label = if (isHelper) R.string.manage_remove_helper else R.string.manage_make_helper
        val prompt = if (isHelper) R.string.manage_remove_helper_prompt else R.string.manage_make_helper_prompt
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(label)
            .setMessage(getString(prompt, member.fullName))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(label) { _, _ -> detailsViewModel.changeMemberRole(member) }
            .create())
    }

    private fun showRescheduleForm() {
        val state = detailsViewModel.state.value
        if (!state.canReschedule) return
        val event = state.event ?: return
        val oldDate = try {
            event.finalDate?.let(LocalDateTime::parse)
        } catch (_: DateTimeParseException) {
            null
        }
        val oldLocation = event.finalLocation.orEmpty()
        val form = DialogRescheduleEventBinding.inflate(layoutInflater)
        var newDate: LocalDateTime? = null
        form.location.setText(oldLocation)

        fun renderDate() {
            form.date.text = (newDate ?: oldDate)?.let {
                displayEventDate(it.toString())
            } ?: getString(R.string.manage_pick_date)
        }
        renderDate()
        form.date.setOnClickListener {
            val now = LocalDateTime.now()
            val initial = (newDate ?: oldDate)?.takeIf { it.isAfter(now) } ?: now.plusHours(1)
            pickEventDateTime(requireContext(), initial, futureDatesOnly = true, show = { picker ->
                reschedulePicker?.dismiss()
                reschedulePicker = picker
                picker.show()
            }) { date ->
                if (!date.isAfter(LocalDateTime.now())) {
                    form.date.error = getString(R.string.manage_future_date)
                } else {
                    form.date.error = null
                    newDate = date.takeUnless { it == oldDate }
                    renderDate()
                }
            }
        }

        val editor = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.manage_reschedule)
            .setView(form.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.manage_reschedule, null)
            .create()
        show(editor)
        editor.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val location = form.location.text.toString().trim()
            val newLocation = location.takeUnless { it == oldLocation }
            if (newLocation != null && newLocation.isEmpty()) {
                form.locationLayout.error = getString(R.string.manage_location_required)
                return@setOnClickListener
            }
            if (form.date.error != null) return@setOnClickListener
            if (newDate != null || newLocation != null) detailsViewModel.reschedule(newDate, newLocation)
            editor.dismiss()
        }
    }

    private fun confirmChange(action: ManagementAction, prompt: Int, onConfirm: () -> Unit) {
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(action.label)
            .setMessage(prompt)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(action.label) { _, _ -> onConfirm() }
            .create())
    }

    private fun showEventDetails() {
        val event = detailsViewModel.state.value.event
        val title = event?.title ?: arguments?.getString("eventTitle") ?: getString(R.string.event_detail_title)
        val status = event?.status ?: arguments?.getString("eventStatus")
        val date = if (event == null) arguments?.getString("finalDate") else event.finalDate
        val location = if (event == null) arguments?.getString("finalLocation") else event.finalLocation
        val description = buildList {
            add(title)
            if (status != null) add(getString(eventStatusLabel(status)))
            if (!date.isNullOrBlank()) add(getString(R.string.voting_final_date, displayEventDate(date)))
            if (!location.isNullOrBlank()) add(getString(R.string.voting_final_location, location))
        }.joinToString("\n\n")
        show(MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.event_full_details)
            .setMessage(description)
            .setPositiveButton(android.R.string.ok, null)
            .create())
    }

    private fun show(next: Dialog) {
        dialog?.dismiss()
        dialog = next
        next.show()
    }

    private fun message(text: String) {
        binding?.root?.let { Snackbar.make(it, text, Snackbar.LENGTH_LONG).show() }
    }

    override fun onDestroyView() {
        reschedulePicker?.dismiss()
        reschedulePicker = null
        dialog?.dismiss()
        dialog = null
        tabMediator?.detach()
        tabMediator = null
        binding?.viewPager?.adapter = null
        binding = null
        super.onDestroyView()
    }

    private enum class ManagementAction(val label: Int) {
        MEMBERS(R.string.manage_members),
        RESCHEDULE(R.string.manage_reschedule),
        COMPLETE(R.string.manage_complete),
        CANCEL(R.string.manage_cancel)
    }
}
