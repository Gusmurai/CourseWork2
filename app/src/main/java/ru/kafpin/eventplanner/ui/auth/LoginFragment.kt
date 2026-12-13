package ru.kafpin.eventplanner.ui.auth

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import ru.kafpin.eventplanner.R
import ru.kafpin.eventplanner.databinding.FragmentLoginBinding
import ru.kafpin.eventplanner.ui.applyFormInsets

class LoginFragment : Fragment(R.layout.fragment_login) {
    private val viewModel: AuthViewModel by viewModels { authViewModelFactory(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentLoginBinding.bind(view)
        binding.root.applyFormInsets()

        viewModel.authState.observe(viewLifecycleOwner) { state ->
            val loading = state is AuthState.Loading
            binding.progressBar.isVisible = loading
            binding.btnLogin.isEnabled = !loading
            binding.btnGoToRegister.isEnabled = !loading
            binding.authError.isVisible = state is AuthState.Error
            binding.authError.text = (state as? AuthState.Error)?.message
            if (state is AuthState.Success && findNavController().currentDestination?.id == R.id.loginFragment) {
                val welcome = getString(R.string.auth_welcome, state.user.fullName)
                Toast.makeText(requireContext(), welcome, Toast.LENGTH_SHORT).show()
                findNavController().navigate(
                    if (state.user.role == "ROLE_ADMIN") R.id.action_loginFragment_to_adminFragment
                    else R.id.action_loginFragment_to_eventListFragment
                )
            }
        }

        binding.btnLogin.setOnClickListener {
            viewModel.login(binding.etEmail.text.toString(), binding.etPassword.text.toString())
        }
        binding.btnGoToRegister.setOnClickListener {
            findNavController().navigate(R.id.action_loginFragment_to_registerFragment)
        }
    }
}
