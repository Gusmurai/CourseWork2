package ru.kafpin.eventplanner.ui.notifications

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.InboxNotificationDto
import ru.kafpin.eventplanner.data.repository.eventRequest
import ru.kafpin.eventplanner.data.repository.requireBody
import ru.kafpin.eventplanner.databinding.FragmentNotificationInboxBinding
import ru.kafpin.eventplanner.databinding.ItemInboxNotificationBinding
import ru.kafpin.eventplanner.ui.applyFormInsets
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal const val OPEN_EVENT_INVITATIONS = "openEventInvitations"
internal const val OPEN_FRIEND_REQUESTS = "openFriendRequests"

class NotificationInboxFragment : Fragment(R.layout.fragment_notification_inbox) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentNotificationInboxBinding.bind(view)
        val api = ApiClient.getEventApi(requireContext().applicationContext)
        val adapter = NotificationAdapter()
        val scope = viewLifecycleOwner.lifecycleScope
        var items = emptyList<InboxNotificationDto>()
        var nextBefore: Long? = null
        var pageJob: Job? = null
        var failedCursor: Long? = null

        binding.root.applyFormInsets()
        binding.notificationsList.layoutManager = LinearLayoutManager(requireContext())
        binding.notificationsList.adapter = adapter
        binding.notificationsList.addItemDecoration(DividerItemDecoration(requireContext(), RecyclerView.VERTICAL))
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.friendRequests.setOnClickListener {
            findNavController().navigate(R.id.friendsFragment, bundleOf(OPEN_FRIEND_REQUESTS to true))
        }
        binding.eventInvitations.setOnClickListener {
            val nav = findNavController()
            nav.previousBackStackEntry?.savedStateHandle?.set(OPEN_EVENT_INVITATIONS, true)
            nav.navigateUp()
        }

        suspend fun refreshCounts() {
            eventRequest {
                val counts = api.getPendingCounts().requireBody()
                binding.friendRequests.text = getString(
                    R.string.notifications_count_label, getString(R.string.notifications_friend_requests), counts.friendRequests
                )
                binding.eventInvitations.text = getString(
                    R.string.notifications_count_label, getString(R.string.notifications_event_invitations), counts.eventInvitations
                )
            }
        }

        fun loadPage(before: Long? = null) {
            pageJob?.cancel()
            binding.refreshNotifications.isRefreshing = before == null
            binding.olderNotifications.isEnabled = false
            binding.retryNotifications.isVisible = false
            binding.inboxMessage.isVisible = false
            pageJob = scope.launch {
                val error = eventRequest {
                    val page = api.getNotifications(before).requireBody()
                    items = if (before == null) page.items else items + page.items
                    nextBefore = page.nextBefore
                    adapter.submitList(items)
                }
                failedCursor = before
                binding.refreshNotifications.isRefreshing = false
                binding.olderNotifications.isEnabled = true
                binding.olderNotifications.isVisible = nextBefore != null
                binding.retryNotifications.isVisible = error != null
                binding.inboxMessage.isVisible = error != null || items.isEmpty()
                binding.inboxMessage.text = if (error == null) getString(R.string.notifications_empty)
                    else error.detail ?: getString(error.fallback)
            }
        }

        binding.refreshNotifications.setOnRefreshListener {
            loadPage()
            scope.launch { refreshCounts() }
        }
        binding.olderNotifications.setOnClickListener { nextBefore?.let { loadPage(it) } }
        binding.retryNotifications.setOnClickListener {
            loadPage(failedCursor)
            scope.launch { refreshCounts() }
        }
        scope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    refreshCounts()
                    delay(30_000)
                }
            }
        }
        loadPage()
    }

    private class NotificationAdapter :
        ListAdapter<InboxNotificationDto, NotificationAdapter.Holder>(object : DiffUtil.ItemCallback<InboxNotificationDto>() {
            override fun areItemsTheSame(old: InboxNotificationDto, new: InboxNotificationDto) = old.id == new.id
            override fun areContentsTheSame(old: InboxNotificationDto, new: InboxNotificationDto) = old == new
        }) {
        private val timestamp = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)

        class Holder(val binding: ItemInboxNotificationBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemInboxNotificationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
            val item = getItem(position)
            notificationSubject.text = item.subject
            notificationBody.text = item.body
            notificationTime.text = runCatching {
                OffsetDateTime.parse(item.createdAt).atZoneSameInstant(ZoneId.systemDefault()).format(timestamp)
            }.getOrDefault(item.createdAt)
        }
    }
}
