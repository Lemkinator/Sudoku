/*
 * Copyright 2022-2026 Leonard Lemke
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package de.lemke.sudoku.ui.fragments

import android.os.Bundle
import android.text.format.DateFormat.is24HourFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle.State.RESUMED
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.toast
import de.lemke.sudoku.R
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.databinding.FragmentTabStatisticsBinding
import de.lemke.sudoku.ui.statistics.StatisticsPage
import de.lemke.sudoku.ui.statistics.cards
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class TabStatistics :
    Fragment(),
    ScrollingTab {
    internal lateinit var binding: FragmentTabStatisticsBinding
    private val viewModel: TabStatisticsViewModel by viewModels()

    @Inject
    lateinit var userSettings: UserSettings

    override val scrollingView: SeslScrollable?
        get() = view?.let { if (binding.noEntryView.isVisible) binding.noEntryView.scrollingView else binding.statisticsPage.root }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = FragmentTabStatisticsBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val page = StatisticsPage(binding.statisticsPage, viewModel, viewModel.grownCharts) { userSettings.animationsEnabled }
        collectState(viewModel.state, minActiveState = RESUMED) { state ->
            val statistics = state.statistics ?: return@collectState
            val started = statistics.wins.whole > 0
            page.cards =
                if (started) {
                    statistics.cards(
                        selection = state.selection,
                        firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek,
                        is24Hour = is24HourFormat(requireContext()),
                    )
                } else {
                    emptyList()
                }
            // Showing the empty view again would restart its animation.
            if (binding.noEntryView.isVisible == started) {
                binding.noEntryView.updateVisibility(!started, binding.statisticsPage.root)
                (requireActivity() as ScrollingTabHost).onScrollingViewChanged()
            }
        }
        collectState(viewModel.loadFailed, minActiveState = RESUMED) { failed ->
            if (failed) {
                toast(R.string.error_loading_statistics_failed)
                viewModel.onLoadFailureHandled()
            }
        }
    }
}
