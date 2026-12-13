package ru.kafpin.eventplanner.ui.events

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.SimpleAdapter
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.AppDatabase
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.data.repository.InviteCandidate
import ru.kafpin.eventplanner.databinding.FragmentInviteEventBinding
import java.io.IOException

class InviteEventFragment : Fragment(R.layout.fragment_invite_event) {

    private var confirmation: AlertDialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentInviteEventBinding.bind(view)
        val eventId = requireArguments().getLong("eventId")
        val context = requireContext()
        val repository = EventRepository(
            ApiClient.getEventApi(context), ApiClient.getReferenceApi(context),
            AppDatabase.getDatabase(context).eventDao(), TokenManager(context).getUserId()
        )
        val scope = viewLifecycleOwner.lifecycleScope
        var candidates = emptyList<InviteCandidate>()
        var loadJob: Job? = null
        var sending = false

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }

        fun refresh(query: String?) {
            if (sending) return
            loadJob?.cancel()
            binding.results.isVisible = false
            binding.inviteMessage.isVisible = false
            binding.inviteProgress.isVisible = true
            loadJob = scope.launch {
                try {
                    candidates = repository.getInviteCandidates(query)
                    val rows = candidates.map { mapOf("name" to it.name, "email" to it.email) }
                    binding.results.adapter = SimpleAdapter(
                        context, rows, android.R.layout.simple_list_item_2, arrayOf("name", "email"),
                        intArrayOf(android.R.id.text1, android.R.id.text2)
                    )
                    binding.results.isVisible = candidates.isNotEmpty()
                    if (candidates.isEmpty()) {
                        binding.inviteMessage.setText(
                            if (query == null) R.string.events_no_friends else R.string.events_no_candidates
                        )
                        binding.inviteMessage.isVisible = true
                    }
                } catch (error: EventRequestException) {
                    binding.inviteMessage.text = error.detail ?: getString(error.fallback)
                    binding.inviteMessage.isVisible = true
                } catch (_: IOException) {
                    binding.inviteMessage.setText(R.string.events_network_error)
                    binding.inviteMessage.isVisible = true
                }
                binding.inviteProgress.isVisible = false
            }
        }

        fun search() {
            val query = binding.inviteQuery.text.toString().trim()
            if (query.isBlank()) {
                binding.inviteQueryLayout.error = getString(R.string.events_invite_required)
                return
            }
            binding.inviteQueryLayout.error = null
            WindowCompat.getInsetsController(requireActivity().window, binding.root).hide(WindowInsetsCompat.Type.ime())
            refresh(query)
        }
        binding.findUsers.setOnClickListener { search() }
        binding.showFriends.setOnClickListener {
            binding.inviteQueryLayout.error = null
            refresh(null)
        }
        binding.inviteQuery.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                search()
                true
            } else false
        }
        binding.results.setOnItemClickListener { _, _, position, _ ->
            if (!sending) {
                val candidate = candidates[position]
                confirmation = MaterialAlertDialogBuilder(context)
                    .setMessage(getString(R.string.events_invite_confirmation, candidate.name))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.events_invite) { _, _ ->
                        sending = true
                        binding.inviteProgress.isVisible = true
                        scope.launch {
                            val message = try {
                                val added = repository.inviteUser(eventId, candidate.id)
                                getString(if (added) R.string.events_invite_sent else R.string.events_invite_exists)
                            } catch (error: EventRequestException) {
                                error.detail ?: getString(error.fallback)
                            } catch (_: IOException) {
                                getString(R.string.events_network_error)
                            } finally {
                                binding.inviteProgress.isVisible = false
                                sending = false
                            }
                            Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
                        }
                    }
                    .show()
            }
        }
        refresh(null)
    }

    override fun onDestroyView() {
        confirmation?.dismiss()
        confirmation = null
        super.onDestroyView()
    }
}
