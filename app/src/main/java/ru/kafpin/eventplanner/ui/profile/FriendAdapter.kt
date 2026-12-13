package ru.kafpin.eventplanner.ui.profile

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.databinding.ItemFriendBinding

internal class FriendAdapter(
    private val onSend: (FriendRow) -> Unit,
    private val onRespond: (FriendRow, Boolean) -> Unit,
    private val onRemove: (FriendRow) -> Unit
) : ListAdapter<FriendRow, FriendAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemFriendBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemFriendBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: FriendRow) {
            binding.friendAvatar.display(row.avatarUrl)
            binding.friendName.text = row.name
            binding.friendEmail.text = row.email
            val status = when (row.relation) {
                FriendRelation.FRIEND -> R.string.friends_status_friend
                FriendRelation.INCOMING -> R.string.friends_status_incoming
                FriendRelation.OUTGOING -> R.string.friends_status_outgoing
                FriendRelation.CANDIDATE -> null
            }
            binding.friendStatus.isVisible = status != null
            status?.let { binding.friendStatus.setText(it) }

            binding.sendRequest.isVisible = row.relation == FriendRelation.CANDIDATE
            binding.removeFriend.isVisible = row.relation == FriendRelation.FRIEND
            binding.removeFriend.isEnabled = row.actionsEnabled
            binding.removeFriend.setOnClickListener { onRemove(row) }
            binding.requestActions.isVisible = row.relation == FriendRelation.INCOMING
            binding.sendRequest.isEnabled = row.actionsEnabled
            binding.acceptRequest.isEnabled = row.actionsEnabled
            binding.declineRequest.isEnabled = row.actionsEnabled
            binding.sendRequest.setOnClickListener { onSend(row) }
            binding.acceptRequest.setOnClickListener { onRespond(row, true) }
            binding.declineRequest.setOnClickListener { onRespond(row, false) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<FriendRow>() {
        override fun areItemsTheSame(old: FriendRow, new: FriendRow) = old.userId == new.userId
        override fun areContentsTheSame(old: FriendRow, new: FriendRow) = old == new
    }
}
