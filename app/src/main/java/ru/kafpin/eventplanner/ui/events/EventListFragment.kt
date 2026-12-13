package ru.kafpin.eventplanner.ui.events

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.AppDatabase
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.data.repository.eventRequest
import ru.kafpin.eventplanner.data.repository.requireBody
import ru.kafpin.eventplanner.databinding.FragmentEventListBinding
import ru.kafpin.eventplanner.push.PushRegistration
import ru.kafpin.eventplanner.ui.notifications.OPEN_EVENT_INVITATIONS

class EventListFragment : Fragment(R.layout.fragment_event_list) {

    private var selectedType: String? = null

    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val viewModel: EventListViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                EventListViewModel(EventRepository(
                    ApiClient.getEventApi(context), ApiClient.getReferenceApi(context),
                    AppDatabase.getDatabase(context).eventDao(), TokenManager(context).getUserId()
                ))
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentEventListBinding.bind(view)
        val session = TokenManager(requireContext())
        if (session.getUserRole() == "ROLE_ADMIN") {
            findNavController().navigate(R.id.action_eventListFragment_to_adminFragment)
            return
        }
        val adapter = EventAdapter(::openEvent, viewModel::respond)
        val api = ApiClient.getEventApi(requireContext().applicationContext)
        val scope = viewLifecycleOwner.lifecycleScope
        val nav = findNavController()
        var countsJob: Job? = null

        fun refreshCounts() {
            countsJob?.cancel()
            countsJob = scope.launch {
                eventRequest {
                    val counts = api.getPendingCounts().requireBody()
                    binding.notificationBadge.isVisible = counts.total > 0
                    binding.notificationBadge.text = if (counts.total > 99) getString(R.string.notifications_badge_overflow)
                        else counts.total.toString()
                    binding.openNotifications.contentDescription = if (counts.total == 0) getString(R.string.notifications_title)
                        else resources.getQuantityString(R.plurals.notifications_bell_description, counts.total, counts.total)
                    val invitations = getString(R.string.events_invitations)
                    binding.eventSections.getTabAt(EventSection.INVITATIONS.ordinal)?.text =
                        if (counts.eventInvitations == 0) invitations
                        else getString(R.string.notifications_count_label, invitations, counts.eventInvitations)
                }
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
        binding.rvEvents.layoutManager = LinearLayoutManager(requireContext())
        binding.rvEvents.adapter = adapter
        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadEvents()
            refreshCounts()
        }
        binding.retryEvents.setOnClickListener { viewModel.loadEvents() }
        binding.fabCreateEvent.setOnClickListener {
            findNavController().navigate(R.id.action_eventListFragment_to_createEventFragment)
        }
        binding.signOut.setOnClickListener {
            binding.signOut.isEnabled = false
            val context = requireContext().applicationContext
            viewLifecycleOwner.lifecycleScope.launch {
                if (PushRegistration.signOut(context)) {
                    findNavController().navigate(R.id.action_eventListFragment_to_loginFragment)
                } else {
                    binding.signOut.isEnabled = true
                    Snackbar.make(binding.root, R.string.push_sign_out_failed, Snackbar.LENGTH_LONG).show()
                }
            }
        }
        binding.openProfile.setOnClickListener {
            findNavController().navigate(R.id.action_eventListFragment_to_profileFragment)
        }
        binding.openNotifications.setOnClickListener { nav.navigate(R.id.notificationInboxFragment) }

        EventSection.entries.forEach { section ->
            val selected = section == viewModel.state.value.section
            binding.eventSections.addTab(binding.eventSections.newTab().setText(section.label()), selected)
        }
        binding.eventSections.addTab(binding.eventSections.newTab().setText(R.string.templates_title), false)
        binding.eventSections.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val section = EventSection.entries.getOrNull(tab.position)
                if (section != null) {
                    if (section != viewModel.state.value.section) viewModel.loadEvents(section)
                } else {
                    binding.eventSections.getTabAt(viewModel.state.value.section.ordinal)?.select()
                    nav.navigate(R.id.templatesFragment)
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        selectedType = savedInstanceState?.getString("eventTypeFilter") ?: selectedType
        fun render(state: EventListState) {
            val invitations = state.section == EventSection.INVITATIONS
            val query = binding.eventQuery.text.toString().trim()
            val filtered = if (invitations) state.events else state.events.filter {
                it.title.contains(query, ignoreCase = true) && (selectedType == null || it.eventTypeName == selectedType)
            }
            adapter.submitList(filtered.map { EventRow(it, invitations, state.respondingTo == null) })
            binding.eventFilters.isVisible = !invitations
            binding.eventTypeFilter.text = selectedType?.let { getString(R.string.events_filter_type_selected, it) }
                ?: getString(R.string.events_all_types)
            binding.swipeRefresh.isRefreshing = state.loading
            binding.eventsOffline.isVisible = state.offline
            binding.eventsEmpty.isVisible = !state.loading && filtered.isEmpty()
            binding.eventsMessage.text = state.error?.let { it.detail ?: getString(it.fallback) }
                ?: getString(if (!invitations && (query.isNotEmpty() || selectedType != null)) R.string.events_no_matches
                    else state.section.emptyMessage())
            binding.retryEvents.isVisible = state.error != null
            binding.fabCreateEvent.isVisible = state.section == EventSection.CURRENT
        }
        binding.eventQuery.doAfterTextChanged { render(viewModel.state.value) }
        binding.eventTypeFilter.setOnClickListener {
            val types = (viewModel.state.value.events.map { it.eventTypeName } + listOfNotNull(selectedType))
                .filter { it.isNotBlank() }.distinct().sorted()
            val labels = listOf(getString(R.string.events_all_types)) + types
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.events_filter_type)
                .setSingleChoiceItems(labels.toTypedArray(), types.indexOf(selectedType) + 1) { dialog, index ->
                    selectedType = types.getOrNull(index - 1)
                    dialog.dismiss()
                    render(viewModel.state.value)
                }
                .setNegativeButton(R.string.action_cancel_ru, null)
                .show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state.collect { state ->
                        render(state)
                    }
                }
                launch {
                    viewModel.notices.collect { notice ->
                        if (notice.stringId == R.string.events_accepted || notice.stringId == R.string.events_declined) {
                            refreshCounts()
                        }
                        Snackbar.make(binding.root, notice.detail ?: getString(notice.stringId), Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
        }
        val navigationResult = nav.currentBackStackEntry?.savedStateHandle
        scope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    while (true) {
                        refreshCounts()
                        delay(30_000)
                    }
                }
                navigationResult?.getStateFlow(OPEN_EVENT_INVITATIONS, false)?.collect { open ->
                    if (open) {
                        navigationResult[OPEN_EVENT_INVITATIONS] = false
                        if (viewModel.state.value.section == EventSection.INVITATIONS) viewModel.loadEvents()
                        else binding.eventSections.getTabAt(EventSection.INVITATIONS.ordinal)?.select()
                    }
                }
            }
        }
        viewModel.loadEvents()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("eventTypeFilter", selectedType)
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext().applicationContext
        if (!PushRegistration.isConfigured(context)) return

        viewLifecycleOwner.lifecycleScope.launch { PushRegistration.sync(context) }
        val preferences = context.getSharedPreferences("notification_permissions", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !preferences.getBoolean("requested", false)
        ) {
            preferences.edit().putBoolean("requested", true).apply()
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openEvent(event: EventResponseDto) {
        val arguments = Bundle().apply {
            putLong("eventId", event.eventId)
            putString("eventTitle", event.title)
            putString("memberRole", event.memberRole)
            putString("eventStatus", event.status)
            putBoolean("archived", event.isArchived())
            putString("finalDate", event.finalDate)
            putString("finalLocation", event.finalLocation)
        }
        findNavController().navigate(R.id.action_eventListFragment_to_eventDetailFragment, arguments)
    }

    private fun EventSection.label(): Int = when (this) {
        EventSection.CURRENT -> R.string.events_current
        EventSection.INVITATIONS -> R.string.events_invitations
        EventSection.HISTORY -> R.string.events_history
    }

    private fun EventSection.emptyMessage(): Int = when (this) {
        EventSection.CURRENT -> R.string.events_no_current
        EventSection.INVITATIONS -> R.string.events_no_invitations
        EventSection.HISTORY -> R.string.events_no_history
    }
}
