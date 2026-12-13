package ru.kafpin.eventplanner.ui.events

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.EventResponseDto
import ru.kafpin.eventplanner.databinding.ItemEventBinding
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

data class EventRow(val event: EventResponseDto, val invitation: Boolean, val actionsEnabled: Boolean)

class EventAdapter(
    private val onEventClick: (EventResponseDto) -> Unit,
    private val onRespond: (Long, Boolean) -> Unit
) : ListAdapter<EventRow, EventAdapter.EventViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder =
        EventViewHolder(ItemEventBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) = holder.bind(getItem(position))

    inner class EventViewHolder(private val binding: ItemEventBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: EventRow) {
            val event = row.event
            val context = binding.root.context
            binding.tvEventTitle.text = event.title
            binding.tvEventType.text = event.eventTypeName
            binding.tvDescription.text = event.description
            binding.tvDescription.isVisible = !event.description.isNullOrBlank()
            binding.tvOrganizer.text = context.getString(R.string.events_organizer, event.creatorName)
            binding.tvDate.text = event.finalDate?.let(::displayEventDate) ?: context.getString(R.string.events_date_pending)
            binding.tvLocation.text = event.finalLocation
            binding.tvLocation.isVisible = !event.finalLocation.isNullOrBlank()
            binding.chipStatus.setText(if (row.invitation) R.string.events_invited else eventStatusLabel(event.status))

            binding.invitationActions.isVisible = row.invitation
            binding.acceptInvitation.isEnabled = row.actionsEnabled
            binding.declineInvitation.isEnabled = row.actionsEnabled
            binding.acceptInvitation.setOnClickListener { onRespond(event.eventId, true) }
            binding.declineInvitation.setOnClickListener { onRespond(event.eventId, false) }
            binding.root.setOnClickListener(if (row.invitation) null else android.view.View.OnClickListener { onEventClick(event) })
            binding.root.isClickable = !row.invitation
        }
    }

    private object Diff : DiffUtil.ItemCallback<EventRow>() {
        override fun areItemsTheSame(old: EventRow, new: EventRow): Boolean =
            old.event.eventId == new.event.eventId && old.invitation == new.invitation

        override fun areContentsTheSame(old: EventRow, new: EventRow): Boolean = old == new
    }
}

internal fun eventStatusLabel(status: String?): Int = when (status) {
    "PLANNING" -> R.string.events_status_planning
    "VOTING" -> R.string.events_status_voting
    "CONFIRMED" -> R.string.events_status_confirmed
    "COMPLETED" -> R.string.events_status_completed
    "CANCELLED" -> R.string.events_status_cancelled
    else -> R.string.events_status_unknown
}

private val eventDateFormatter = DateTimeFormatter.ofPattern("d MMMM uuuu, HH:mm", Locale.forLanguageTag("ru"))

internal fun displayEventDate(value: String): String = try {
    LocalDateTime.parse(value, DateTimeFormatter.ISO_DATE_TIME).format(eventDateFormatter)
} catch (_: DateTimeParseException) {
    value
}
