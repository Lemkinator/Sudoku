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
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView.NO_POSITION
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.restoreSearchAndActionMode
import de.lemke.commonutils.ui.utils.saveSearchAndActionMode
import de.lemke.commonutils.ui.utils.showOnce
import de.lemke.commonutils.ui.utils.singleLaunchActivity
import de.lemke.commonutils.ui.utils.startSelectionFromLongClick
import de.lemke.commonutils.ui.utils.toast
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.FragmentTabHistoryBinding
import de.lemke.sudoku.domain.model.SudokuListItem
import de.lemke.sudoku.domain.model.SudokuListItem.SeparatorItem
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.ui.SudokuActivity
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.utils.SudokuListAdapter
import dev.oneuiproject.oneui.dialog.ProgressDialog
import dev.oneuiproject.oneui.dialog.ProgressDialog.ProgressStyle.CIRCLE
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.layout.DrawerLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout.AllSelectorState
import dev.oneuiproject.oneui.layout.startActionMode
import dev.oneuiproject.oneui.recyclerview.ktx.enableCoreSeslFeatures
import dev.oneuiproject.oneui.utils.ItemDecorRule.SELECTED
import dev.oneuiproject.oneui.utils.SemItemDecoration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class TabHistory :
    Fragment(),
    ScrollingTab {
    internal lateinit var binding: FragmentTabHistoryBinding
    private lateinit var drawerLayout: DrawerLayout
    private val host: ScrollingTabHost get() = requireActivity() as ScrollingTabHost
    override val scrollingView: SeslScrollable?
        get() = view?.let { if (binding.noEntryView.isVisible) binding.noEntryView.scrollingView else binding.sudokuHistoryList }
    private val allSelectorStateFlow: MutableStateFlow<AllSelectorState> = MutableStateFlow(AllSelectorState())
    internal val sudokuListAdapter: SudokuListAdapter by lazy {
        SudokuListAdapter(
            requireContext(),
            onAllSelectorStateChanged = { allSelectorStateFlow.value = it },
            onBlockActionMode = ::launchActionMode,
        )
    }
    private val viewModel: TabHistoryViewModel by viewModels()
    private var deleteProgressDialog: ProgressDialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = FragmentTabHistoryBinding.inflate(inflater, container, false).also { binding = it }.root

    @SuppressLint("RestrictedApi")
    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        drawerLayout = requireActivity().findViewById(R.id.drawerLayout)
        initRecycler()
        savedInstanceState?.restoreSearchAndActionMode(
            onActionMode = { selected ->
                // The selection bar needs the views of the restored activity, so it waits for the next main thread message.
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.Main) { launchActionMode(selected) }
            },
        )
        collectState(viewModel.sudokuHistory, minActiveState = RESUMED) { history ->
            updateRecyclerView(history)
        }
        collectState(viewModel.reveal, minActiveState = RESUMED) { revealPending() }
        collectState(viewModel.loadFailed, minActiveState = RESUMED) { failed ->
            if (failed) {
                toast(R.string.error_loading_sudoku_history_failed)
                viewModel.onLoadFailureHandled()
            }
        }
        collectState(viewModel.errorLimit) { limit ->
            if (limit != sudokuListAdapter.errorLimit) {
                sudokuListAdapter.errorLimit = limit
                sudokuListAdapter.notifyItemRangeChanged(0, sudokuListAdapter.itemCount)
            }
        }
        collectState(viewModel.deletion) { renderDeleteProgress(it) }
        collectState(viewModel.deletion, minActiveState = RESUMED) { if (it is HistoryDeletion.Result) onDeletionResult(it) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        dismissDeleteProgress()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!this::binding.isInitialized) return
        outState.saveSearchAndActionMode(
            isActionMode = drawerLayout.isActionMode,
            selectedIds = sudokuListAdapter.getSelectedIds(),
        )
    }

    private fun initRecycler() {
        binding.sudokuHistoryList.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = sudokuListAdapter.also { it.setupOnClickListeners() }
            itemAnimator = null
            addItemDecoration(
                SemItemDecoration(
                    context,
                    dividerRule = SELECTED { it.itemViewType == SudokuItem.VIEW_TYPE },
                    subHeaderRule = SELECTED { it.itemViewType == SeparatorItem.VIEW_TYPE },
                ).apply { setDividerInsetStart(64.dpToPx(resources)) },
            )
            enableCoreSeslFeatures()
            sudokuListAdapter.configureWith(this)
        }
        updateRecyclerView(viewModel.sudokuHistory.value)
    }

    private fun updateRecyclerView(sudokuHistory: List<SudokuListItem>) {
        sudokuListAdapter.submitList(sudokuHistory) { revealPending() }
        binding.noEntryView.updateVisibilityWith(sudokuHistory, binding.sudokuHistoryList)
        host.onScrollingViewChanged()
    }

    private fun revealPending() {
        val sudokuId = viewModel.reveal.value ?: return
        if (!isResumed || sudokuListAdapter.currentList != viewModel.sudokuHistory.value) return
        viewModel.onRevealHandled(sudokuId)
        val position = sudokuListAdapter.revealPositionOf(sudokuId)
        if (position != NO_POSITION) {
            (binding.sudokuHistoryList.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(position, 0)
        }
    }

    private fun SudokuListAdapter.setupOnClickListeners() {
        onClickItem = { position, sudokuListItem, _ ->
            if (isActionMode) {
                toggleItem(sudokuListItem.stableId, position)
            } else {
                if (sudokuListItem is SudokuItem) {
                    requireActivity().singleLaunchActivity(
                        Intent(requireActivity(), SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudokuListItem.summary.info.id.value),
                    )
                }
            }
        }
        onLongClickItem = { row ->
            binding.sudokuHistoryList.startSelectionFromLongClick(row, { if (!isActionMode) launchActionMode() }) {
                toggleItem(getItemId(it), it)
            }
        }
    }

    internal fun launchActionMode(initialSelected: Set<Long>? = null) {
        host.showTabBar(false)
        sudokuListAdapter.toggleActionMode(true, initialSelected)
        drawerLayout.startActionMode(
            onInflateMenu = { menu, menuInflater -> menuInflater.inflate(R.menu.delete_menu, menu) },
            onEnd = {
                sudokuListAdapter.toggleActionMode(false)
                host.showTabBar(true)
            },
            onSelectMenuItem = { menuItem ->
                when (menuItem.itemId) {
                    R.id.menuButtonDelete -> {
                        deleteSelectedSudokus()
                        true
                    }

                    else -> {
                        false
                    }
                }
            },
            onSelectAll = { isChecked: Boolean -> sudokuListAdapter.onToggleSelectAll(isChecked) },
            allSelectorStateFlow = allSelectorStateFlow,
        )
    }

    private fun deleteSelectedSudokus() {
        val selectedIds = sudokuListAdapter.getSelectedIds()
        val selectedSudokus =
            viewModel.sudokuHistory.value
                .filterIsInstance<SudokuItem>()
                .filter { it.stableId in selectedIds }
                .map { it.summary.info.id }
        viewModel.onDeleteSelected(selectedSudokus)
    }

    private fun renderDeleteProgress(deletion: HistoryDeletion) {
        when (deletion) {
            HistoryDeletion.Running -> showDeleteProgress()
            HistoryDeletion.Idle, HistoryDeletion.Finished, HistoryDeletion.Failed -> dismissDeleteProgress()
        }
    }

    private fun showDeleteProgress() {
        if (deleteProgressDialog != null) return
        deleteProgressDialog =
            ProgressDialog(requireContext()).apply {
                setProgressStyle(CIRCLE)
                setCancelable(false)
                showOnce(DELETE_PROGRESS_DIALOG_TAG)
            }
    }

    private fun dismissDeleteProgress() {
        deleteProgressDialog?.dismiss()
        deleteProgressDialog = null
    }

    private fun onDeletionResult(result: HistoryDeletion.Result) {
        when (result) {
            HistoryDeletion.Finished -> drawerLayout.endActionMode()
            HistoryDeletion.Failed -> toast(R.string.error_deleting_sudokus_failed)
        }
        viewModel.onDeletionHandled(result)
    }

    private companion object {
        const val DELETE_PROGRESS_DIALOG_TAG = "deleteProgress"
    }
}
