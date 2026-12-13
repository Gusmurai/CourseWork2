package ru.kafpin.eventplanner.ui.events.detail

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.kafpin.eventplanner.data.remote.dto.ChatMessageResponseDto
import ru.kafpin.eventplanner.databinding.ItemChatMessageBinding
import ru.kafpin.eventplanner.ui.events.displayEventDate

internal class ChatMessageAdapter :
    ListAdapter<ChatMessageResponseDto, ChatMessageAdapter.MessageViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder =
        MessageViewHolder(ItemChatMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) = holder.bind(getItem(position))

    class MessageViewHolder(private val binding: ItemChatMessageBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(message: ChatMessageResponseDto) {
            binding.messageAuthor.text = message.senderName
            binding.messageTime.text = displayEventDate(message.sentAt)
            binding.messageBody.text = message.messageText
        }
    }

    private object Diff : DiffUtil.ItemCallback<ChatMessageResponseDto>() {
        override fun areItemsTheSame(old: ChatMessageResponseDto, new: ChatMessageResponseDto) =
            old.messageId == new.messageId

        override fun areContentsTheSame(old: ChatMessageResponseDto, new: ChatMessageResponseDto) = old == new
    }
}
