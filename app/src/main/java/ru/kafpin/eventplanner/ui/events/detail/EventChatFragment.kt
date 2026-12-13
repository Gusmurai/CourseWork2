package ru.kafpin.eventplanner.ui.events.detail

import android.os.Bundle
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.ChatMessageResponseDto
import ru.kafpin.eventplanner.data.repository.EventDetailRepository
import ru.kafpin.eventplanner.data.repository.EventRequestException
import ru.kafpin.eventplanner.databinding.FragmentEventChatBinding

class EventChatFragment : Fragment(R.layout.fragment_event_chat) {
    private val viewModel: EventChatViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                EventChatViewModel(
                    requireArguments().getLong(ARG_EVENT_ID),
                    EventDetailRepository.create(context),
                    createSavedStateHandle()
                )
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentEventChatBinding.bind(view)
        val adapter = ChatMessageAdapter().apply {
            stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
        }
        binding.rvChatMessages.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        binding.rvChatMessages.adapter = adapter
        binding.chatRefresh.setOnClickListener { viewModel.refresh() }
        binding.btnSend.setOnClickListener { viewModel.send() }
        binding.etMessage.doAfterTextChanged { viewModel.updateDraft(it?.toString().orEmpty()) }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(bottom = (keyboard.bottom - bars.bottom).coerceAtLeast(0))
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)

        var submittedMessages: List<ChatMessageResponseDto>? = null
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    render(binding, state)
                    if (submittedMessages != state.messages) {
                        val sentMessageIsNew = state.lastSentId != null &&
                            adapter.currentList.none { it.messageId == state.lastSentId }
                        val firstHistory = submittedMessages.isNullOrEmpty() && savedInstanceState == null
                        val atBottom = adapter.itemCount > 0 && !binding.rvChatMessages.canScrollVertically(1)
                        val followLatest = firstHistory || sentMessageIsNew || atBottom
                        submittedMessages = state.messages
                        adapter.submitList(state.messages) {
                            if (followLatest && adapter.itemCount > 0) {
                                binding.rvChatMessages.scrollToPosition(adapter.itemCount - 1)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun render(binding: FragmentEventChatBinding, state: ChatState) {
        if (binding.etMessage.text.toString() != state.draft) {
            binding.etMessage.setText(state.draft)
            binding.etMessage.setSelection(state.draft.length)
        }
        binding.etMessage.isEnabled = state.loaded && state.historyError == null && !state.busy
        binding.btnSend.isEnabled = state.loaded && state.historyError == null && !state.busy && state.draft.isNotBlank()
        binding.btnSend.setText(if (state.sending) R.string.chat_sending else R.string.chat_send)
        binding.chatRefresh.isEnabled = !state.busy
        binding.chatRefresh.setText(if (state.historyError != null) R.string.events_retry else R.string.chat_refresh)
        binding.chatProgress.isVisible = state.loading
        binding.chatEmpty.isVisible = state.loaded && !state.loading && state.messages.isEmpty()
        binding.chatHistoryError.isVisible = state.historyError != null
        binding.chatHistoryError.text = state.historyError?.let {
            getString(R.string.chat_history_error, description(it))
        }
        binding.chatSendError.isVisible = state.sendError != null
        binding.chatSendError.text = state.sendError?.let {
            getString(R.string.chat_send_error, description(it))
        }
    }

    private fun description(error: EventRequestException): String = error.detail ?: getString(error.fallback)

    companion object {
        private const val ARG_EVENT_ID = "arg_event_id"

        fun newInstance(eventId: Long) = EventChatFragment().apply {
            arguments = Bundle().apply { putLong(ARG_EVENT_ID, eventId) }
        }
    }
}
