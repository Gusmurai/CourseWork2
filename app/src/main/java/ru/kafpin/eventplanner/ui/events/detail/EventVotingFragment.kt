package ru.kafpin.eventplanner.ui.events.detail

import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.dto.EventOptionResponseDto
import ru.kafpin.eventplanner.databinding.FragmentEventVotingBinding
import ru.kafpin.eventplanner.ui.events.displayEventDate
import ru.kafpin.eventplanner.ui.useTwoColumns
import java.time.LocalDateTime

class EventVotingFragment : Fragment(R.layout.fragment_event_voting) {
    private val viewModel get() = (requireParentFragment() as EventDetailFragment).detailsViewModel
    private var dialog: android.app.Dialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentEventVotingBinding.bind(view)
        binding.votingSections.useTwoColumns(binding.dateOptions, binding.locationOptions)
        binding.refreshVoting.setOnClickListener { viewModel.refresh() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(binding, it) }
            }
        }
    }

    private fun render(binding: FragmentEventVotingBinding, state: EventDetailsState) {
        val dates = state.options.filter { it.optionType == DATE_TIME }
        val locations = state.options.filter { it.optionType == LOCATION }
        val showGroups = state.event != null && (!state.loadFailed || state.options.isNotEmpty())
        val organizer = state.organizer
        val staff = state.staff

        binding.votingProgress.isVisible = state.busy
        binding.votingError.text = state.votingError?.let { it.detail ?: getString(it.fallback) }
        binding.votingError.isVisible = state.votingError != null
        binding.votingStatus.isVisible = showGroups
        binding.votingStatus.setText(if (state.votingOpen) R.string.voting_instructions else R.string.voting_closed)
        val deadline = state.event?.votingClosesAt?.let { getString(R.string.voting_deadline, displayEventDate(it)) }
        binding.votingDeadline.text = deadline
        binding.votingDeadline.isVisible = deadline != null
        binding.setVotingDeadline.isVisible = organizer && state.open
        binding.setVotingDeadline.isEnabled = state.canManage
        binding.setVotingDeadline.setText(if (state.votingOpen) R.string.voting_set_deadline else R.string.voting_start_again)
        binding.setVotingDeadline.setOnClickListener {
            if (state.votingOpen) pickDeadline()
            else MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.voting_start_again_confirmation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ -> pickDeadline() }
                .show().also { dialog = it }
        }
        binding.refreshVoting.isEnabled = !state.busy
        binding.refreshVoting.setText(if (state.loadFailed) R.string.events_retry else R.string.voting_refresh)
        binding.dateOptions.isVisible = showGroups
        binding.locationOptions.isVisible = showGroups
        renderOptions(binding.dateOptions, dates, R.string.voting_dates, state.canVote)
        renderOptions(binding.locationOptions, locations, R.string.voting_locations, state.canVote)

        if (showGroups && staff && state.votingOpen) {
            addOptionButton(binding.dateOptions, R.string.voting_add_date, state.canAdd, ::pickDate)
            addOptionButton(binding.locationOptions, R.string.voting_add_location, state.canAdd, ::enterLocation)
        }
        binding.finalizeVoting.isVisible = showGroups && organizer && state.open && (state.votingOpen || state.event?.votingClosed == true)
        val finalization = buildMap<Int, () -> Unit> {
            if (dates.isNotEmpty() && locations.isNotEmpty()) {
                put(R.string.voting_finalize_both) {
                    chooseOption(R.string.voting_choose_date, dates, R.string.voting_next) { date ->
                        chooseOption(R.string.voting_choose_location, locations, R.string.voting_finalize) { location ->
                            viewModel.finalize(date.optionId, location.optionId)
                        }
                    }
                }
            }
            if (dates.isNotEmpty() && !state.event?.finalLocation.isNullOrBlank()) {
                put(R.string.voting_finalize_date_only) {
                    chooseOption(R.string.voting_choose_date, dates, R.string.voting_finalize) { date ->
                        viewModel.finalize(date.optionId, null)
                    }
                }
            }
            if (locations.isNotEmpty() && !state.event?.finalDate.isNullOrBlank()) {
                put(R.string.voting_finalize_location_only) {
                    chooseOption(R.string.voting_choose_location, locations, R.string.voting_finalize) { location ->
                        viewModel.finalize(null, location.optionId)
                    }
                }
            }
        }
        binding.finalizeVoting.isEnabled = state.canFinalize && finalization.isNotEmpty()
        binding.finalizeVoting.setOnClickListener {
            if (finalization.size == 1) finalization.values.first().invoke()
            else {
                val distribution = finalization.entries.toList()
                dialog = MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.voting_finalize)
                    .setItems(distribution.map { getString(it.key) }.toTypedArray()) { _, index ->
                        distribution[index].value.invoke()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun renderOptions(
        group: LinearLayout,
        options: List<EventOptionResponseDto>,
        title: Int,
        enabled: Boolean
    ) {
        group.removeAllViews()
        group.addView(MaterialTextView(requireContext()).apply {
            setText(title)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        })
        if (options.isEmpty()) {
            group.addView(MaterialTextView(requireContext()).apply { setText(R.string.voting_no_options) })
        }
        options.forEach { option ->
            group.addView(MaterialCheckBox(requireContext()).apply {
                text = optionLabel(option)
                textSize = 18f
                setSingleLine(false)
                isChecked = option.votedByMe
                isEnabled = enabled
                setOnClickListener {
                    isChecked = option.votedByMe
                    viewModel.toggle(option.optionId)
                }
            })
        }
    }

    private fun addOptionButton(group: LinearLayout, title: Int, enabled: Boolean, action: () -> Unit) {
        group.addView(MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(title)
            isEnabled = enabled
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.CENTER_HORIZONTAL })
    }

    private fun optionLabel(option: EventOptionResponseDto): String {
        val value = if (option.optionType == DATE_TIME) displayEventDate(option.optionValue) else option.optionValue
        return getString(R.string.voting_option_count, value, option.votesCount)
    }

    private fun chooseOption(
        title: Int,
        options: List<EventOptionResponseDto>,
        positiveText: Int,
        onSelected: (EventOptionResponseDto) -> Unit
    ) {
        var index = -1
        val labels = ArrayAdapter(requireContext(), R.layout.item_event_single_choice, options.map(::optionLabel))
        val picker = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(labels, -1) { choiceDialog, selected ->
                index = selected
                (choiceDialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(positiveText) { _, _ -> options.getOrNull(index)?.let(onSelected) }
            .show()
        picker.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
        dialog = picker
    }

    private fun pickDate() {
        pickEventDateTime(requireContext(), LocalDateTime.now(), show = {
            dialog = it.apply { show() }
        }) { date -> viewModel.addOption(DATE_TIME, date.toString()) }
    }

    private fun pickDeadline() {
        pickEventDateTime(requireContext(), LocalDateTime.now().plusHours(1), futureDatesOnly = true, show = {
            dialog = it.apply { show() }
        }) { date -> viewModel.setDeadline(date) }
    }

    private fun enterLocation() {
        val container = TextInputLayout(requireContext()).apply {
            hint = getString(R.string.voting_location_hint)
        }
        val input = TextInputEditText(container.context).apply {
            filters = arrayOf(InputFilter.LengthFilter(255))
            setSingleLine()
        }
        container.addView(input)
        val editor = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.voting_add_location)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.voting_add) { _, _ ->
                viewModel.addOption(LOCATION, input.text.toString().trim())
            }
            .show()
        val addButton = editor.getButton(AlertDialog.BUTTON_POSITIVE)
        addButton.isEnabled = false
        input.doAfterTextChanged { addButton.isEnabled = !it.isNullOrBlank() }
        dialog = editor
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        super.onDestroyView()
    }

    private companion object {
        const val DATE_TIME = "DATE_TIME"
        const val LOCATION = "LOCATION"
    }
}
