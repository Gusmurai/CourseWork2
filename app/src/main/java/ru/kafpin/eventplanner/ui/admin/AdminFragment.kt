package ru.kafpin.eventplanner.ui.admin

import android.os.Bundle
import android.text.InputFilter
import android.view.View
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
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
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.AdminUserDto
import ru.kafpin.eventplanner.data.remote.dto.UpdateAdminUserDto
import ru.kafpin.eventplanner.data.repository.AdminEntry
import ru.kafpin.eventplanner.data.repository.AdminRepository
import ru.kafpin.eventplanner.data.repository.AdminRequestException
import ru.kafpin.eventplanner.data.repository.AdminSection
import ru.kafpin.eventplanner.databinding.DialogAdminEditBinding
import ru.kafpin.eventplanner.databinding.FragmentAdminBinding
import ru.kafpin.eventplanner.push.PushRegistration

class AdminFragment : Fragment(R.layout.fragment_admin) {

    private val viewModel: AdminViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                AdminViewModel(AdminRepository(ApiClient.getAdminApi(context), ApiClient.getReferenceApi(context)))
            }
        }
    }

    private var activeDialog: AlertDialog? = null
    private var confirmationDialog: AlertDialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val session = TokenManager(requireContext())
        if (session.getUserRole() != "ROLE_ADMIN") {
            findNavController().popBackStack()
            return
        }

        val binding = FragmentAdminBinding.bind(view)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
        binding.toolbar.navigationIcon = null
        val signOut = binding.toolbar.menu.add(R.string.events_sign_out)
        signOut.setOnMenuItemClickListener {
            signOut.isEnabled = false
            val context = requireContext().applicationContext
            viewLifecycleOwner.lifecycleScope.launch {
                if (PushRegistration.signOut(context)) {
                    findNavController().navigate(R.id.action_adminFragment_to_loginFragment)
                } else {
                    signOut.isEnabled = true
                    Snackbar.make(binding.root, R.string.push_sign_out_failed, Snackbar.LENGTH_LONG).show()
                }
            }
            true
        }

        val adapter = AdminAdapter { entry ->
            when (entry) {
                is AdminEntry.User -> editUser(entry.account, session.getUserId())
                is AdminEntry.Reference -> editReference(entry.section, entry)
            }
        }
        binding.entries.layoutManager = LinearLayoutManager(requireContext())
        binding.entries.adapter = adapter

        AdminSection.entries.forEach { section ->
            binding.sections.addTab(binding.sections.newTab().setText(section.label()), section == viewModel.state.value.section)
        }
        binding.sections.addTab(binding.sections.newTab().setText(R.string.templates_title), false)
        binding.sections.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val section = AdminSection.entries.getOrNull(tab.position)
                if (section == null) {
                    binding.sections.getTabAt(viewModel.state.value.section.ordinal)?.select()
                    findNavController().navigate(R.id.templatesFragment)
                    return
                }
                if (section == viewModel.state.value.section) return
                binding.entries.isVisible = false
                binding.add.isEnabled = false
                viewModel.loadSection(section)
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        binding.add.setOnClickListener { editReference(viewModel.state.value.section, null) }
        binding.retry.setOnClickListener { viewModel.loadSection() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    adapter.submitList(state.entries)
                    binding.entries.isVisible = !state.loading && state.error == null
                    binding.add.isVisible = state.section != AdminSection.USERS
                    binding.add.isEnabled = !state.loading && state.error == null
                    binding.progress.isVisible = state.loading
                    binding.retry.isVisible = state.error != null
                    binding.message.isVisible = !state.loading && state.entries.isEmpty()
                    binding.message.text = state.error?.let(::messageFor) ?: getString(R.string.admin_empty)
                }
            }
        }
    }

    private fun editReference(section: AdminSection, reference: AdminEntry.Reference?) {
        val editor = DialogAdminEditBinding.inflate(layoutInflater)
        val isUnit = section == AdminSection.UNITS
        editor.name.setText(reference?.name.orEmpty())
        editor.name.filters = arrayOf(InputFilter.LengthFilter(if (isUnit) 30 else 50))
        editor.extraLayout.isVisible = isUnit
        editor.extraLayout.hint = getString(R.string.admin_abbreviation)
        editor.extra.setText(reference?.abbreviation.orEmpty())
        editor.extra.filters = arrayOf(InputFilter.LengthFilter(10))

        val dialog = showEditor(
            if (reference == null) R.string.admin_add_reference else R.string.admin_edit_reference,
            editor,
            R.string.admin_delete_reference.takeIf { reference != null }
        ) {
            val name = editor.name.text.toString().trim()
            val abbreviation = editor.extra.text.toString().trim()
            editor.nameLayout.error = requiredError(name)
            editor.extraLayout.error = if (isUnit) requiredError(abbreviation) else null
            if (editor.nameLayout.error == null && editor.extraLayout.error == null) {
                submit(it, editor) { saveReference(section, reference?.id, name, abbreviation) }
            }
        }
        if (reference != null) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                confirmAction(
                    R.string.admin_delete_reference,
                    getString(R.string.admin_delete_reference_message, reference.name),
                    R.string.admin_delete_reference
                ) {
                    submit(dialog, editor, R.string.admin_reference_deleted) {
                        deleteReference(reference.section, reference.id)
                    }
                }
            }
        }
    }

    private fun editUser(user: AdminUserDto, currentUserId: Long) {
        val editor = DialogAdminEditBinding.inflate(layoutInflater)
        editor.nameLayout.hint = getString(R.string.admin_first_name)
        editor.name.setText(user.firstName)
        editor.extraLayout.isVisible = true
        editor.extraLayout.hint = getString(R.string.admin_last_name)
        editor.extra.setText(user.lastName)
        editor.phoneLayout.isVisible = true
        editor.phone.setText(user.phone.orEmpty())

        val statusAction = statusAction(user).takeIf { user.userId != currentUserId }
        val dialog = showEditor(R.string.admin_edit_user, editor, statusAction) {
            val firstName = editor.name.text.toString().trim()
            val lastName = editor.extra.text.toString().trim()
            val phone = editor.phone.text.toString().trim().ifEmpty { null }
            editor.nameLayout.error = requiredError(firstName)
            editor.extraLayout.error = requiredError(lastName)
            if (editor.nameLayout.error == null && editor.extraLayout.error == null) {
                submit(it, editor) { updateUser(user.userId, UpdateAdminUserDto(firstName, lastName, phone)) }
            }
        }
        if (statusAction != null) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                confirmAction(statusAction, user.email, R.string.admin_confirm) {
                    submit(dialog, editor) { setActive(user.userId, !user.active) }
                }
            }
        }
    }

    private fun showEditor(
        @StringRes title: Int,
        editor: DialogAdminEditBinding,
        @StringRes secondaryAction: Int? = null,
        onSave: (AlertDialog) -> Unit
    ): AlertDialog {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setView(editor.root)
            .setNegativeButton(R.string.admin_cancel, null)
            .setPositiveButton(R.string.admin_save, null)
        if (secondaryAction != null) builder.setNeutralButton(secondaryAction, null)
        val dialog = builder.create()
        activeDialog = dialog
        dialog.setOnDismissListener { if (activeDialog == dialog) activeDialog = null }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { onSave(dialog) }
        return dialog
    }

    private fun confirmAction(
        @StringRes title: Int,
        message: String,
        @StringRes action: Int,
        onConfirm: () -> Unit
    ) {
        val confirmation = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(R.string.admin_cancel, null)
            .setPositiveButton(action) { _, _ -> onConfirm() }
            .create()
        confirmationDialog = confirmation
        confirmation.setOnDismissListener { confirmationDialog = null }
        confirmation.show()
    }

    private fun submit(
        dialog: AlertDialog,
        editor: DialogAdminEditBinding,
        @StringRes successMessage: Int = R.string.admin_saved,
        request: suspend AdminRepository.() -> Unit
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            dialog.setCancelable(false)
            val actionButtons = listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)
                .mapNotNull { dialog.getButton(it) }
            actionButtons.forEach { it.isEnabled = false }
            editor.error.isVisible = false
            try {
                val error = viewModel.mutate(request)
                if (error == null) {
                    dialog.dismiss()
                    Snackbar.make(requireView(), successMessage, Snackbar.LENGTH_SHORT).show()
                } else {
                    editor.error.text = messageFor(error)
                    editor.error.isVisible = true
                }
            } finally {
                actionButtons.forEach { it.isEnabled = true }
                dialog.setCancelable(true)
            }
        }
    }

    private fun requiredError(value: String): String? =
        if (value.isBlank()) getString(R.string.admin_required) else null

    private fun messageFor(error: AdminRequestException): String = error.detail ?: getString(error.fallback)

    @StringRes
    private fun statusAction(user: AdminUserDto): Int =
        if (user.active) R.string.admin_block else R.string.admin_unblock

    @StringRes
    private fun AdminSection.label(): Int = when (this) {
        AdminSection.USERS -> R.string.admin_users
        AdminSection.EVENT_TYPES -> R.string.admin_event_types
        AdminSection.TASK_CATEGORIES -> R.string.admin_categories
        AdminSection.UNITS -> R.string.admin_units
    }

    override fun onDestroyView() {
        confirmationDialog?.dismiss()
        activeDialog?.dismiss()
        super.onDestroyView()
    }
}
