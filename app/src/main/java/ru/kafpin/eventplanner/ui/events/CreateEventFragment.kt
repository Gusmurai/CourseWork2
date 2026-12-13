package ru.kafpin.eventplanner.ui.events

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.local.AppDatabase
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.remote.dto.EventTypeDto
import ru.kafpin.eventplanner.data.remote.dto.TemplateResponseDto
import ru.kafpin.eventplanner.data.repository.EventRepository
import ru.kafpin.eventplanner.databinding.FragmentCreateEventBinding
import ru.kafpin.eventplanner.ui.applyFormInsets
import ru.kafpin.eventplanner.ui.events.detail.pickEventDateTime
import java.time.LocalDateTime

class CreateEventFragment : Fragment(R.layout.fragment_create_event) {
    private val viewModel: CreateEventViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = requireContext().applicationContext
                CreateEventViewModel(EventRepository(
                    ApiClient.getEventApi(context), ApiClient.getReferenceApi(context),
                    AppDatabase.getDatabase(context).eventDao(), TokenManager(context).getUserId()
                ))
            }
        }
    }
    private var binding: FragmentCreateEventBinding? = null
    private var eventTypes = emptyList<EventTypeDto>()
    private var templates = emptyList<TemplateResponseDto>()
    private var selectedDate: String? = null
    private var dateDialog: Dialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCreateEventBinding.bind(view).also { this.binding = it }
        binding.root.applyFormInsets()
        selectedDate = savedInstanceState?.getString("eventStart")
        selectedDate?.let { binding.createDate.text = displayEventDate(it) }
        binding.createDate.setOnClickListener {
            pickEventDateTime(requireContext(), LocalDateTime.now().plusHours(1), futureDatesOnly = true, show = { dialog ->
                dateDialog = dialog
                dialog.show()
            }) { date ->
                selectedDate = date.toString()
                binding.createDate.text = displayEventDate(date.toString())
            }
        }
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        var restoreType = savedInstanceState?.getInt(SELECTED_TYPE, -1)
        var restoreTemplate = savedInstanceState?.getLong(SELECTED_TEMPLATE, -1)
        binding.spinnerEventType.isSaveEnabled = false
        binding.spinnerTemplate.isSaveEnabled = false

        viewModel.eventTypes.observe(viewLifecycleOwner) { types ->
            val selected = restoreType ?: eventTypes.getOrNull(binding.spinnerEventType.selectedItemPosition)?.typeId
            eventTypes = types
            binding.spinnerEventType.adapter = choices(types.map { it.name })
            val index = types.indexOfFirst { it.typeId == selected }
            if (index >= 0) binding.spinnerEventType.setSelection(index)
            restoreType = null
        }
        viewModel.templates.observe(viewLifecycleOwner) { items ->
            val selected = restoreTemplate ?: templates.getOrNull(binding.spinnerTemplate.selectedItemPosition - 1)?.templateId
            templates = items
            val labels = items.map {
                val visibility = TemplateVisibility.entries.firstOrNull { type -> type.name == it.visibility }
                    ?: if (it.isSystem) TemplateVisibility.SYSTEM else TemplateVisibility.PRIVATE
                getString(R.string.template_choice, it.title, getString(visibility.label))
            }
            binding.manageTemplates.isVisible = items.any { it.owned }
            binding.spinnerTemplate.adapter = choices(listOf(getString(R.string.create_no_template)) + labels)
            binding.spinnerTemplate.setSelection(items.indexOfFirst { it.templateId == selected } + 1)
            restoreTemplate = null
        }
        viewModel.creationSuccess.observe(viewLifecycleOwner) { success ->
            if (success && findNavController().currentDestination?.id == R.id.createEventFragment) {
                Toast.makeText(requireContext(), R.string.create_done, Toast.LENGTH_SHORT).show()
                findNavController().navigateUp()
            }
        }
        viewModel.errorMessage.observe(viewLifecycleOwner) { message -> showError(binding, message) }
        viewModel.saving.observe(viewLifecycleOwner) { saving ->
            binding.createProgress.isVisible = saving
            binding.btnSubmitCreate.isEnabled = !saving
            binding.btnBack.isEnabled = !saving
        }
        binding.btnSubmitCreate.setOnClickListener {
            val type = eventTypes.getOrNull(binding.spinnerEventType.selectedItemPosition)
            if (type == null) {
                showError(binding, getString(R.string.create_pick_type))
                return@setOnClickListener
            }
            val templateId = templates.getOrNull(binding.spinnerTemplate.selectedItemPosition - 1)?.templateId
            viewModel.createEvent(
                binding.etTitle.text.toString(), binding.etDescription.text.toString().ifBlank { null },
                type.typeId, templateId, selectedDate, binding.createLocation.text.toString().trim().ifBlank { null }
            )
        }
        binding.manageTemplates.setOnClickListener { showTemplateSettings() }
    }

    private fun showTemplateSettings() {
        val owned = templates.filter { it.owned }
        val options = templateVisibilityOptions(TokenManager(requireContext()).getUserRole() == "ROLE_ADMIN")
        MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.template_manage)
            .setItems(owned.map { it.title }.toTypedArray()) { _, index ->
                val template = owned[index]
                MaterialAlertDialogBuilder(requireContext()).setTitle(template.title)
                    .setItems(options.map { getString(it.label) }.toTypedArray()) { _, choice ->
                        viewModel.updateVisibility(template, options[choice])
                    }.setNegativeButton(android.R.string.cancel, null).show()
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("eventStart", selectedDate)
        binding?.let {
            eventTypes.getOrNull(it.spinnerEventType.selectedItemPosition)?.let { type ->
                outState.putInt(SELECTED_TYPE, type.typeId)
            }
            templates.getOrNull(it.spinnerTemplate.selectedItemPosition - 1)?.let { template ->
                outState.putLong(SELECTED_TEMPLATE, template.templateId)
            }
        }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        dateDialog?.dismiss()
        dateDialog = null
        binding = null
        super.onDestroyView()
    }

    private fun choices(labels: List<String>) =
        ArrayAdapter(requireContext(), R.layout.item_event_spinner_label, labels).apply {
            setDropDownViewResource(R.layout.item_event_spinner_label)
        }

    private fun showError(binding: FragmentCreateEventBinding, message: String?) {
        binding.createError.text = message
        binding.createError.isVisible = !message.isNullOrBlank()
    }

    private companion object {
        const val SELECTED_TYPE = "selectedEventType"
        const val SELECTED_TEMPLATE = "selectedEventTemplate"
    }
}
