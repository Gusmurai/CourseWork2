package ru.kafpin.eventplanner.ui.profile

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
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
import com.google.android.material.tabs.TabLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.repository.ProfileRepository
import ru.kafpin.eventplanner.databinding.FragmentFriendsBinding
import ru.kafpin.eventplanner.ui.applyFormInsets
import ru.kafpin.eventplanner.ui.notifications.OPEN_FRIEND_REQUESTS

class FriendsFragment : Fragment(R.layout.fragment_friends) {
    private val viewModel: FriendsViewModel by viewModels {
        viewModelFactory {
            initializer {
                FriendsViewModel(ProfileRepository(ApiClient.getEventApi(requireContext().applicationContext)))
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentFriendsBinding.bind(view)
        val adapter = FriendAdapter(viewModel::send, viewModel::respond) { friend ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.friends_remove)
                .setMessage(getString(R.string.friends_remove_prompt, friend.name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.friends_remove) { _, _ -> viewModel.remove(friend) }
                .show()
        }
        binding.friendsList.layoutManager = LinearLayoutManager(requireContext())
        binding.friendsList.adapter = adapter
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.root.applyFormInsets()

        if (savedInstanceState == null && arguments?.getBoolean(OPEN_FRIEND_REQUESTS) == true) {
            viewModel.select(FriendsSection.INCOMING)
        }
        FriendsSection.entries.forEach { section ->
            val tab = binding.friendsSections.newTab().setText(section.label)
            binding.friendsSections.addTab(tab, section == viewModel.state.value.section)
        }
        binding.friendsSections.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                binding.friendsList.scrollToPosition(0)
                viewModel.select(FriendsSection.entries[tab.position])
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        binding.friendsRefresh.setOnClickListener { viewModel.refresh() }
        binding.friendsQuery.setText(viewModel.state.value.query)
        binding.friendsQuery.doAfterTextChanged { viewModel.updateQuery(it?.toString().orEmpty()) }
        fun search() {
            viewModel.search()
            ViewCompat.getWindowInsetsController(binding.root)?.hide(WindowInsetsCompat.Type.ime())
        }
        binding.friendsFind.setOnClickListener { search() }
        binding.friendsQuery.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            search()
            true
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    val rows = state.rows()
                    adapter.submitList(rows)
                    render(binding, state, rows.isEmpty())
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun render(binding: FragmentFriendsBinding, state: FriendsState, isEmpty: Boolean) {
        val incoming = state.contacts?.requests?.count { it.incomingRequest } ?: 0
        val label = getString(R.string.friends_incoming)
        binding.friendsSections.getTabAt(FriendsSection.INCOMING.ordinal)?.text =
            if (incoming == 0) label else getString(R.string.notifications_count_label, label, incoming)
        val search = state.section == FriendsSection.SEARCH
        binding.friendsSearchForm.isVisible = search
        binding.friendsFind.isEnabled = !state.searching && state.query.isNotBlank()
        binding.friendsRefresh.isVisible = state.contactsError != null
        binding.friendsRefresh.isEnabled = !state.contactsBusy
        binding.friendsRefresh.setText(R.string.events_retry)
        binding.friendsProgress.isVisible = state.contactsBusy || (search && state.searching)

        val error = state.actionError ?: (if (search) state.searchError else null) ?: state.contactsError
        binding.friendsError.isVisible = error != null
        binding.friendsError.text = error?.let { it.detail ?: getString(it.fallback) }
        binding.friendsNotice.isVisible = state.notice != null
        binding.friendsNotice.text = state.notice?.let { getString(it) }

        val emptyMessage = when {
            !isEmpty || (search && state.searching) || (!search && state.contactsBusy) -> null
            search && state.searchError != null -> null
            search && state.results == null -> R.string.friends_search_prompt
            !search && state.contacts == null -> null
            else -> state.section.emptyMessage
        }
        binding.friendsEmpty.isVisible = emptyMessage != null
        binding.friendsEmpty.text = emptyMessage?.let { getString(it) }
    }
}
