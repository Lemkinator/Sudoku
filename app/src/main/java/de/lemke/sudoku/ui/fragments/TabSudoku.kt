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

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.SeslSeekBar
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle.State.RESUMED
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.onSingleLaunchClick
import de.lemke.commonutils.ui.utils.toast
import de.lemke.commonutils.ui.utils.transformToActivity
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.FragmentTabSudokuBinding
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.DailySudokuActivity
import de.lemke.sudoku.ui.SudokuActivity
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.SudokuLevelActivity
import dev.oneuiproject.oneui.delegates.AppBarAwareYTranslator
import dev.oneuiproject.oneui.delegates.ViewYTranslator
import dev.oneuiproject.oneui.layout.DrawerLayout

@AndroidEntryPoint
class TabSudoku : Fragment(), ViewYTranslator by AppBarAwareYTranslator() {
    private lateinit var binding: FragmentTabSudokuBinding
    private val viewModel: TabSudokuViewModel by viewModels()

    private val SeslSeekBar.sudokuSize: SudokuSize get() = SudokuSize.entries[progress]

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = FragmentTabSudokuBinding.inflate(inflater, container, false).also { binding = it }.root

    @SuppressLint("RestrictedApi")
    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        binding.newSudokuLayout.translateYWithAppBar(requireActivity().findViewById<DrawerLayout>(R.id.drawerLayout).appBarLayout, this)
        binding.sizeSeekbar.setSeamless(true)
        binding.sizeSeekbar.max = SudokuSize.entries.lastIndex
        binding.difficultySeekbar.setSeamless(true)
        binding.difficultySeekbar.max = Difficulty.max
        binding.newGameButton.onSingleLaunchClick {
            viewModel.onNewGame(binding.sizeSeekbar.sudokuSize, Difficulty.fromInt(binding.difficultySeekbar.progress))
        }
        binding.dailyButton.onSingleLaunchClick {
            binding.dailyButton.transformToActivity(
                Intent(requireActivity(), DailySudokuActivity::class.java),
                "DailySudokuActivityTransition", // transitionNames should be unique within the view hierarchy
            )
        }
        binding.dailyAvailableButton.onSingleLaunchClick {
            binding.dailyAvailableButton.transformToActivity(
                Intent(requireActivity(), DailySudokuActivity::class.java),
                "DailySudokuActivityTransition", // transitionNames should be unique within the view hierarchy
            )
        }
        binding.levelsButton.onSingleLaunchClick {
            binding.levelsButton.transformToActivity(
                Intent(requireActivity(), SudokuLevelActivity::class.java),
                "SudokuLevelActivityTransition", // transitionNames should be unique within the view hierarchy
            )
        }
        binding.difficultySeekbar.progress = viewModel.difficultySliderValue
        binding.difficultySeekbar.setOnSeekBarChangeListener(
            object : SeslSeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(seekBar: SeslSeekBar?) { /* no-op */ }

                override fun onStopTrackingTouch(seekBar: SeslSeekBar?) { /* no-op */ }

                override fun onProgressChanged(
                    seekBar: SeslSeekBar?,
                    progress: Int,
                    fromUser: Boolean,
                ) {
                    viewModel.difficultySliderValue = progress
                }
            },
        )
        binding.sizeSeekbar.progress = viewModel.sizeSliderValue
        binding.sizeSeekbar.setOnSeekBarChangeListener(
            object : SeslSeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(seekBar: SeslSeekBar?) { /* no-op */ }

                override fun onStopTrackingTouch(seekBar: SeslSeekBar?) { /* no-op */ }

                override fun onProgressChanged(
                    seekBar: SeslSeekBar?,
                    progress: Int,
                    fromUser: Boolean,
                ) {
                    viewModel.sizeSliderValue = progress
                }
            },
        )
        collectState(viewModel.startTab) { render(it) }
        collectState(viewModel.newGame) { binding.newSudokuProgressBar.isInvisible = it != NewGame.Generating }
        collectState(viewModel.newGame, minActiveState = RESUMED) { if (it is NewGame.Result) onNewGameResult(it) }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onStartTabShown()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onStartTabShown()
        viewModel.onStartTabResumed()
    }

    override fun onPause() {
        super.onPause()
        if (!requireActivity().isChangingConfigurations) viewModel.onStartTabPaused()
    }

    override fun onStop() {
        super.onStop()
        if (!requireActivity().isChangingConfigurations) viewModel.onStartTabStopped()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) viewModel.onStartTabShown()
    }

    private fun onNewGameResult(result: NewGame.Result) {
        val handled =
            when (result) {
                is NewGame.Created -> {
                    binding.newGameButton.transformToActivity(
                        Intent(requireActivity(), SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, result.sudokuId.value),
                    )
                }

                NewGame.Failed -> {
                    toast(R.string.error_creating_sudoku_failed)
                    true
                }
            }
        if (handled) viewModel.onNewGameHandled(result)
    }

    private fun render(state: StartTabUiState) {
        when (state) {
            StartTabUiState.Loading -> {
                binding.newGameRow.isInvisible = true
                binding.levelsRow.isInvisible = true
            }

            is StartTabUiState.Loaded -> {
                val sudoku = state.continuable
                if (sudoku != null) {
                    binding.continueGameButton.text =
                        getString(
                            R.string.continue_game,
                            sudoku.info.size.getLocalString(resources),
                            sudoku.info.difficulty.getLocalString(resources),
                        )
                    binding.continueGameButton.onSingleLaunchClick {
                        binding.continueGameButton.transformToActivity(
                            Intent(requireActivity(), SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudoku.info.id.value),
                        )
                    }
                }
                binding.continueGameButton.isVisible = sudoku != null
                binding.dailyAvailableButton.isVisible = !state.dailyCompleted
                binding.dailyButton.isVisible = state.dailyCompleted
                showRows()
            }

            StartTabUiState.LoadFailed -> {
                binding.continueGameButton.isVisible = false
                binding.dailyAvailableButton.isVisible = false
                binding.dailyButton.isVisible = true
                showRows()
            }
        }
    }

    private fun showRows() {
        binding.newGameRow.isVisible = true
        binding.levelsRow.isVisible = true
    }
}
