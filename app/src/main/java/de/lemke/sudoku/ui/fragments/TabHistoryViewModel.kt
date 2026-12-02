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

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.coroutines.runCatchingContained
import de.lemke.commonutils.ui.utils.stateInViewModel
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.DeleteSudokusUseCase
import de.lemke.sudoku.domain.ObserveSudokuHistoryUseCase
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch

/**
 * The deletion of the selected sudokus. The tab ends its action mode on [Finished], shows the error on [Failed], and then reports the
 * result handled.
 */
sealed interface HistoryDeletion {
    sealed interface Result : HistoryDeletion

    data object Idle : HistoryDeletion

    data object Running : HistoryDeletion

    data object Finished : Result

    data object Failed : Result
}

private const val TAG = "TabHistoryViewModel"

@HiltViewModel
class TabHistoryViewModel @Inject constructor(
    userSettings: UserSettings,
    observeSudokuHistory: ObserveSudokuHistoryUseCase,
    private val deleteSudoku: DeleteSudokusUseCase,
) : ViewModel() {
    val errorLimit: StateFlow<Int> = userSettings.errorLimitFlow

    /** True after a load failed until the screen reports the error shown. */
    val loadFailed: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** The sudoku the list scrolls to, until the screen reports it revealed. */
    val reveal: StateFlow<SudokuId?>
        field = MutableStateFlow<SudokuId?>(null)

    private var previousUpdates: Map<SudokuId, LocalDateTime>? = null

    val sudokuHistory: StateFlow<List<SudokuListItem>> =
        observeSudokuHistory()
            .transform { newHistory ->
                val sudokus = newHistory.filterIsInstance<SudokuItem>().map { it.summary }
                val previous = previousUpdates
                previousUpdates = sudokus.associate { it.info.id to it.info.updated }
                emit(newHistory)
                if (previous != null) {
                    sudokus.firstOrNull { previous[it.info.id] != it.info.updated }?.let { reveal.value = it.info.id }
                }
            }.catch {
                currentCoroutineContext().ensureActive()
                loadFailed.value = true
            }.stateInViewModel(viewModelScope, emptyList())

    val deletion: StateFlow<HistoryDeletion>
        field = MutableStateFlow<HistoryDeletion>(HistoryDeletion.Idle)

    fun onDeleteSelected(ids: List<SudokuId>) {
        if (deletion.value == HistoryDeletion.Running) return
        deletion.value = HistoryDeletion.Running
        viewModelScope.launch { deletion.value = delete(ids) }
    }

    private suspend fun delete(ids: List<SudokuId>): HistoryDeletion.Result =
        runCatchingContained {
            deleteSudoku(ids)
            HistoryDeletion.Finished
        }.getOrElse { e ->
            Log.e(TAG, "Failed to delete the sudokus", e)
            HistoryDeletion.Failed
        }

    fun onDeletionHandled(result: HistoryDeletion.Result) {
        deletion.compareAndSet(result, HistoryDeletion.Idle)
    }

    fun onLoadFailureHandled() {
        loadFailed.value = false
    }

    fun onRevealHandled(sudokuId: SudokuId) {
        reveal.compareAndSet(sudokuId, null)
    }
}
