package ru.kafpin.eventplanner.ui.auth

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.databinding.FragmentRegisterBinding
import ru.kafpin.eventplanner.ui.applyFormInsets

class RegisterFragment : Fragment(R.layout.fragment_register) {
    private val viewModel: AuthViewModel by viewModels { authViewModelFactory(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentRegisterBinding.bind(view)
        binding.root.applyFormInsets()

        viewModel.authState.observe(viewLifecycleOwner) { state ->
            val loading = state is AuthState.Loading
            binding.regProgressBar.isVisible = loading
            binding.btnRegister.isEnabled = !loading
            binding.btnBackToLogin.isEnabled = !loading
            binding.authError.isVisible = state is AuthState.Error
            binding.authError.text = (state as? AuthState.Error)?.message
            if (state is AuthState.Success && findNavController().currentDestination?.id == R.id.registerFragment) {
                Toast.makeText(requireContext(), R.string.auth_registered, Toast.LENGTH_SHORT).show()
                findNavController().navigate(R.id.action_registerFragment_to_eventListFragment)
            }
        }

        binding.btnRegister.setOnClickListener {
            viewModel.register(
                email = binding.etRegEmail.text.toString(),
                pass = binding.etRegPassword.text.toString(),
                confirmPass = binding.etConfirmPassword.text.toString(),
                firstName = binding.etFirstName.text.toString(),
                lastName = binding.etLastName.text.toString(),
                phone = binding.etPhone.text.toString().ifBlank { null }
            )
        }
        binding.btnBackToLogin.setOnClickListener { findNavController().navigateUp() }
    }
}
