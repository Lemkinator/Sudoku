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

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView.NO_POSITION
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.singleLaunchActivity
import de.lemke.commonutils.ui.utils.toast
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.FragmentTabLevelBinding
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.SudokuActivity
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.utils.SudokuListAdapter
import de.lemke.sudoku.ui.utils.SudokuListAdapter.Mode.LEVEL
import de.lemke.sudoku.ui.utils.TopPaddingDecoration
import dev.oneuiproject.oneui.app.AbsFloatingScrollFragment
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.recyclerview.ktx.enableCoreSeslFeatures
import dev.oneuiproject.oneui.utils.ItemDecorRule.ALL
import dev.oneuiproject.oneui.utils.ItemDecorRule.NONE
import dev.oneuiproject.oneui.utils.SemItemDecoration

@AndroidEntryPoint
class SudokuLevelTab : AbsFloatingScrollFragment(R.layout.fragment_tab_level) {
    internal lateinit var binding: FragmentTabLevelBinding
    internal val viewModel: SudokuLevelTabViewModel by viewModels()
    internal val sudokuListAdapter: SudokuListAdapter by lazy { SudokuListAdapter(requireContext(), mode = LEVEL) }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        binding = FragmentTabLevelBinding.bind(view)
        initRecycler()
        collectState(viewModel.state) { state ->
            sudokuListAdapter.submitList(state.sudokuLevel) { revealPending() }
            binding.sudokuLevelsRecycler.isVisible = !state.isLoading
            binding.tabLevelProgressBar.isVisible = state.isLoading || state.isGeneratingNextLevel
        }
        collectState(viewModel.reveal, minActiveState = RESUMED) { revealPending() }
        collectState(viewModel.loadFailed, minActiveState = RESUMED) { failed ->
            if (failed) {
                toast(R.string.error_loading_sudoku_level_failed)
                viewModel.onLoadFailureHandled()
            }
        }
        collectState(viewModel.levelStart, minActiveState = RESUMED) { if (it is LevelStart.Result) onLevelStartResult(it) }
    }

    override fun getScrollingView(): SeslScrollable = binding.sudokuLevelsRecycler

    override fun autoApplyBottomPadding(): Boolean = true

    private fun onLevelStartResult(result: LevelStart.Result) {
        val handled =
            when (result) {
                is LevelStart.Open -> openSudoku(result.sudokuId)
                LevelStart.Failed -> true.also { toast(R.string.error_starting_sudoku_level_failed) }
            }
        if (!handled) return
        viewModel.onLevelStartHandled(result)
    }

    private fun openSudoku(sudokuId: SudokuId): Boolean {
        val intent = Intent(requireContext(), SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudokuId.value)
        return requireActivity().singleLaunchActivity(intent)
    }

    private fun revealPending() {
        val sudokuId = viewModel.reveal.value ?: return
        if (!isResumed || sudokuListAdapter.currentList != viewModel.state.value.sudokuLevel) return
        viewModel.onRevealHandled(sudokuId)
        val position = sudokuListAdapter.revealPositionOf(sudokuId)
        if (position != NO_POSITION) {
            showClosedTitle()
            scrollSmoothlyTo(position)
        }
    }

    /** A title that is scrolled away takes the top of the list with it, so the first level would stay behind the floating tabs. */
    private fun showClosedTitle() {
        val toolbarLayout = (requireActivity() as ToolbarLayoutHost).getLayout()
        if (!toolbarLayout.isExpanded) toolbarLayout.isExpanded = false
    }

    /**
     * `smoothScrollToPosition` of the library adds the height of the floating tabs to the top padding that already leaves room for them.
     * It scrolls too far up then, which opens the title. A scroller of its own only knows the padding.
     */
    private fun scrollSmoothlyTo(position: Int) {
        val scroller = LinearSmoothScroller(requireContext()).apply { targetPosition = position }
        (binding.sudokuLevelsRecycler.layoutManager as LinearLayoutManager).startSmoothScroll(scroller)
    }

    private fun initRecycler() {
        binding.sudokuLevelsRecycler.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = sudokuListAdapter.also { it.setupOnClickListeners() }
            itemAnimator = null
            addItemDecoration(SemItemDecoration(context, ALL, NONE).apply { setDividerInsetStart(64.dpToPx(resources)) })
            addItemDecoration(TopPaddingDecoration(context))
            enableCoreSeslFeatures()
        }
    }

    private fun SudokuListAdapter.setupOnClickListeners() {
        onClickItem = { _, sudokuListItem, _ ->
            if (sudokuListItem is SudokuItem && viewModel.levelStart.value != LevelStart.Running) {
                viewModel.confirmSudokuStart(sudokuListItem.summary.info.id)
            }
        }
    }

    companion object {
        const val KEY_SIZE = "size"

        fun newInstance(size: SudokuSize): SudokuLevelTab = SudokuLevelTab().apply { arguments = bundleOf(KEY_SIZE to size.value) }
    }
}
