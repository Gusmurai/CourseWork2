package ru.kafpin.eventplanner.ui.admin

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.repository.AdminEntry
import ru.kafpin.eventplanner.databinding.ItemAdminEntryBinding

class AdminAdapter(private val onEdit: (AdminEntry) -> Unit) :
    ListAdapter<AdminEntry, AdminAdapter.EntryHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EntryHolder {
        val binding = ItemAdminEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return EntryHolder(binding)
    }

    override fun onBindViewHolder(holder: EntryHolder, position: Int) = holder.bind(getItem(position))

    inner class EntryHolder(private val binding: ItemAdminEntryBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(entry: AdminEntry) {
            val context = binding.root.context
            when (entry) {
                is AdminEntry.User -> {
                    val user = entry.account
                    binding.title.text = context.getString(R.string.admin_full_name, user.firstName, user.lastName)
                    binding.subtitle.text = user.email
                    binding.subtitle.isVisible = true
                    binding.status.isVisible = true
                    val role = if (user.role == "ROLE_ADMIN") R.string.admin_role_admin else R.string.admin_role_user
                    val status = if (user.active) R.string.admin_active else R.string.admin_blocked
                    binding.status.text = context.getString(
                        R.string.admin_user_badge, context.getString(role), context.getString(status)
                    )
                }
                is AdminEntry.Reference -> {
                    binding.title.text = entry.name
                    binding.subtitle.text = entry.abbreviation
                    binding.subtitle.isVisible = entry.abbreviation != null
                    binding.status.isVisible = false
                }
            }
            binding.edit.contentDescription = context.getString(R.string.admin_edit_named, binding.title.text)
            binding.edit.setOnClickListener { onEdit(entry) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<AdminEntry>() {
        override fun areItemsTheSame(old: AdminEntry, new: AdminEntry): Boolean = when {
            old is AdminEntry.User && new is AdminEntry.User -> old.account.userId == new.account.userId
            old is AdminEntry.Reference && new is AdminEntry.Reference -> old.section == new.section && old.id == new.id
            else -> false
        }

        override fun areContentsTheSame(old: AdminEntry, new: AdminEntry): Boolean = old == new
    }
}
