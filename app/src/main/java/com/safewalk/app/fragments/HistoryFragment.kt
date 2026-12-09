package com.safewalk.app.fragments

import android.os.Bundle
import android.view.View
import com.safewalk.app.adapters.JourneyAdapter
import com.safewalk.app.databinding.FragmentHistoryBinding
import com.safewalk.app.utils.SampleData

class HistoryFragment : BaseFragment<FragmentHistoryBinding>(FragmentHistoryBinding::inflate) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.rvHistory.adapter = JourneyAdapter(SampleData.journeys)
    }
}