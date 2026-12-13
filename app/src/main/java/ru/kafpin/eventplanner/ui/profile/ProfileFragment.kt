package ru.kafpin.eventplanner.ui.profile

import android.os.Bundle
import android.view.View
import android.widget.EditText
import androidx.core.view.isVisible
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.launch
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.data.remote.ApiClient
import ru.kafpin.eventplanner.data.repository.ProfileRepository
import ru.kafpin.eventplanner.databinding.FragmentProfileBinding
import ru.kafpin.eventplanner.ui.applyFormInsets
import java.text.NumberFormat
import java.util.Locale

class ProfileFragment : Fragment(R.layout.fragment_profile) {
    private val choosePhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.uploadAvatar(requireContext().applicationContext.contentResolver, uri)
    }
    private val viewModel: ProfileViewModel by viewModels {
        viewModelFactory {
            initializer {
                ProfileViewModel(ProfileRepository(ApiClient.getEventApi(requireContext().applicationContext)))
            }
        }
    }

    private val ratingFormat = NumberFormat.getPercentInstance(Locale.forLanguageTag("ru-RU")).apply {
        maximumFractionDigits = 1
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentProfileBinding.bind(view)
        binding.root.applyFormInsets()
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.profileFriends.setOnClickListener {
            findNavController().navigate(R.id.action_profileFragment_to_friendsFragment)
        }
        binding.profileRetry.setOnClickListener { viewModel.load() }
        binding.chooseProfilePhoto.setOnClickListener { choosePhoto.launch("image/*") }

        val fields = listOf(binding.profileFirstName, binding.profileLastName, binding.profilePhone)
        var rendering = false
        fun draft() = ProfileDraft(
            binding.profileFirstName.text.toString(),
            binding.profileLastName.text.toString(),
            binding.profilePhone.text.toString(),
            viewModel.state.value.draft.avatarUrl
        )
        fields.forEach { field ->
            field.doAfterTextChanged {
                if (!rendering) viewModel.updateDraft(draft())
                if (field == binding.profileFirstName) binding.profileFirstNameLayout.error = null
                if (field == binding.profileLastName) binding.profileLastNameLayout.error = null
            }
        }
        binding.profileSave.setOnClickListener {
            val input = draft()
            binding.profileFirstNameLayout.error =
                if (input.firstName.isBlank()) getString(R.string.profile_first_required) else null
            binding.profileLastNameLayout.error =
                if (input.lastName.isBlank()) getString(R.string.profile_last_required) else null
            viewModel.save()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    rendering = true
                    setText(binding.profileFirstName, state.draft.firstName)
                    setText(binding.profileLastName, state.draft.lastName)
                    setText(binding.profilePhone, state.draft.phone)
                    binding.profilePhoto.display(state.profile?.avatarUrl)
                    rendering = false

                    binding.profileForm.isVisible = state.profile != null
                    binding.profileEmail.text = state.profile?.let { getString(R.string.profile_email, it.email) }
                    val rating = state.profile?.reliabilityRating?.let { ratingFormat.format(it / 100) }
                    binding.profileRating.text = if (rating == null) {
                        getString(R.string.profile_rating_unavailable)
                    } else {
                        getString(R.string.profile_rating, rating)
                    }
                    binding.profileProgress.isVisible = state.busy
                    val error = state.error?.let { it.detail ?: getString(it.fallback) }
                    binding.profileError.text = error
                    binding.profileError.isVisible = error != null && state.profile == null
                    binding.profileSaveError.text = error
                    binding.profileSaveError.isVisible = error != null && state.profile != null
                    binding.profileRetry.isVisible = state.error != null && state.profile == null
                    binding.profileSaved.isVisible = state.saved
                    fields.forEach { it.isEnabled = !state.busy }
                    binding.profileSave.isEnabled = !state.busy
                    binding.chooseProfilePhoto.isEnabled = !state.busy
                }
            }
        }
    }

    private fun setText(field: EditText, value: String) {
        if (field.text.toString() != value) {
            field.setText(value)
            field.setSelection(value.length)
        }
    }
}
