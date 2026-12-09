package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.safewalk.app.R
import com.safewalk.app.databinding.FragmentSplashBinding
import com.safewalk.app.viewmodels.SplashDestination
import com.safewalk.app.viewmodels.SplashViewModel

class SplashFragment : BaseFragment<FragmentSplashBinding>(FragmentSplashBinding::inflate) {

    private val viewModel: SplashViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.destination.observe(viewLifecycleOwner) { destination ->
            val actionId = when (destination) {
                SplashDestination.WELCOME -> R.id.action_splash_to_welcome
                SplashDestination.HOME -> R.id.action_splash_to_home
            }
            findNavController().navigate(actionId)
        }
    }
}