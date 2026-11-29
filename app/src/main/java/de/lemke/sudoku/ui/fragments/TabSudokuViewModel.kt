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
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.GenerateSudokuUseCase
import de.lemke.sudoku.domain.ObserveDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.ObserveRecentlyUpdatedNormalSudokuUseCase
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameSummary
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The generation of a new sudoku. The fragment opens a [Created] game, which makes it [Opened] once handled, or shows the error of a
 * [Failed] one, which makes it [Idle] once handled. The start tab keeps the rows it shows from the tap until the tab resumes after the
 * game opened, or stops.
 */
sealed interface NewGame {
    sealed interface Result : NewGame

    data object Idle : NewGame

    data object Generating : NewGame

    data class Created(val sudokuId: SudokuId) : Result

    data object Failed : Result

    /** The game is opening and the tab is still resumed. */
    data object Opened : NewGame

    /** The tab paused behind the open game. A rotation keeps this state. */
    data object Left : NewGame
}

/** What the start tab draws: its buttons show once [Loaded] and keep their shape until the data changes. */
sealed interface StartTabUiState {
    data object Loading : StartTabUiState

    /** [continuable] is the sudoku the player can continue, and [dailyCompleted] says whether today's daily is done. */
    data class Loaded(
        val continuable: GameSummary?,
        val dailyCompleted: Boolean,
    ) : StartTabUiState

    /** The first load failed: the tab draws its layout defaults. */
    data object LoadFailed : StartTabUiState
}

private const val TAG = "TabSudokuViewModel"
private const val START_TAB_STOP_TIMEOUT_MS = 5_000L

@HiltViewModel
class TabSudokuViewModel @Inject constructor(
    private val userSettings: UserSettings,
    private val generateSudoku: GenerateSudokuUseCase,
    private val saveSudoku: SaveSudokuUseCase,
    observeRecentSudoku: ObserveRecentlyUpdatedNormalSudokuUseCase,
    observeDailySudokuCompleted: ObserveDailySudokuCompletedUseCase,
    private val gameTime: GameTime,
) : ViewModel() {
    var difficultySliderValue: Int
        get() = userSettings.difficultySliderValue
        set(value) {
            userSettings.difficultySliderValue = value
        }

    var sizeSliderValue: Int
        get() = userSettings.sizeSliderValue
        set(value) {
            userSettings.sizeSliderValue = value
        }

    val newGame: StateFlow<NewGame>
        field = MutableStateFlow<NewGame>(NewGame.Idle)

    private val today = MutableStateFlow(gameTime.today())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val startTabData: Flow<StartTabUiState> =
        combine(
            observeRecentSudoku(),
            today.flatMapLatest { observeDailySudokuCompleted(it) },
            userSettings.errorLimitFlow,
        ) { recent, dailyCompleted, errorLimit ->
            StartTabUiState.Loaded(
                continuable = recent?.takeIf { !it.completed && !it.info.errorLimitReached(errorLimit) },
                dailyCompleted = dailyCompleted,
            )
        }.catch<StartTabUiState> { e ->
            Log.e(TAG, "Failed to load the sudoku tab", e)
            emit(StartTabUiState.LoadFailed)
        }.runningReduce { shown, next -> if (next is StartTabUiState.LoadFailed) shown else next }

    val startTab: StateFlow<StartTabUiState> =
        combine(startTabData, newGame.map { it != NewGame.Idle }.distinctUntilChanged()) { data, holding -> data to holding }
            .scan<Pair<StartTabUiState, Boolean>, StartTabUiState>(StartTabUiState.Loading) { shown, (data, holding) ->
                if (holding && shown != StartTabUiState.Loading) shown else data
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(START_TAB_STOP_TIMEOUT_MS, replayExpirationMillis = 0),
                StartTabUiState.Loading,
            )

    fun onStartTabShown() {
        today.value = gameTime.today()
    }

    fun onStartTabPaused() {
        newGame.compareAndSet(NewGame.Opened, NewGame.Left)
    }

    fun onStartTabResumed() {
        newGame.compareAndSet(NewGame.Left, NewGame.Idle)
    }

    fun onStartTabStopped() {
        newGame.compareAndSet(NewGame.Left, NewGame.Idle) || newGame.compareAndSet(NewGame.Opened, NewGame.Idle)
    }

    fun onNewGame(
        size: SudokuSize,
        difficulty: Difficulty,
    ) {
        val current = newGame.value
        if (current == NewGame.Generating || current is NewGame.Result) return
        newGame.value = NewGame.Generating
        viewModelScope.launch { newGame.value = createGame(size, difficulty) }
    }

    fun onNewGameHandled(result: NewGame.Result) {
        val next =
            when (result) {
                is NewGame.Created -> NewGame.Opened
                NewGame.Failed -> NewGame.Idle
            }
        newGame.compareAndSet(result, next)
    }

    private suspend fun createGame(
        size: SudokuSize,
        difficulty: Difficulty,
    ): NewGame.Result =
        runCatching {
            val sudoku = generateSudoku(size, difficulty)
            saveSudoku(sudoku)
            NewGame.Created(sudoku.info.id)
        }.getOrElse { e ->
            currentCoroutineContext().ensureActive()
            Log.e(TAG, "Failed to create a new game", e)
            NewGame.Failed
        }
}
