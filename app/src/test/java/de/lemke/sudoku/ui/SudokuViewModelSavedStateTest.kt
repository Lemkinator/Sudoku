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

package de.lemke.sudoku.ui

import android.app.Application
import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import de.lemke.commonutils.freshTestPreferences
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.AdjustableClock
import de.lemke.sudoku.LooperTimeSource
import de.lemke.sudoku.data.FakeDailyNotifications
import de.lemke.sudoku.data.FakeSudokuShareFiles
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.CalculatePlayGamesSyncUseCase
import de.lemke.sudoku.domain.FindHintUseCase
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.GenerateDailySudokuUseCase
import de.lemke.sudoku.domain.GenerateFieldsUseCase
import de.lemke.sudoku.domain.GenerateSudokuLevelUseCase
import de.lemke.sudoku.domain.GenerateSudokuUseCase
import de.lemke.sudoku.domain.GetMaxSudokuLevelUseCase
import de.lemke.sudoku.domain.GetSudokuUseCase
import de.lemke.sudoku.domain.InitDailySudokusUseCase
import de.lemke.sudoku.domain.QueueSudokuSaveUseCase
import de.lemke.sudoku.domain.ShareSudokuUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.WinAftermath
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.FollowUp
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_OPENS_TODAYS_DAILY
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import io.kotest.matchers.shouldBe
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class SudokuViewModelSavedStateTest {
    private val completed = testSudoku(completed = true)
    private val repository = FakeSudokusRepository()
    private val settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
    private val userSettings = UserSettings(freshTestPreferences(), settingsScope)
    private val saveScope = CoroutineScope(SupervisorJob())
    private val queueSudokuSave by lazy { QueueSudokuSaveUseCase(repository, saveScope, Dispatchers.Main) }
    private val clock = AdjustableClock(Instant.parse("2026-01-15T12:00:00Z"))

    private fun viewModel(savedStateHandle: SavedStateHandle): SudokuViewModel {
        val dispatcher = Dispatchers.Main
        val generateFields = GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator())
        return SudokuViewModel(
            savedStateHandle,
            GetSudokuUseCase(repository, dispatcher),
            InitDailySudokusUseCase(
                repository,
                queueSudokuSave,
                GenerateDailySudokuUseCase(generateFields, clock, dispatcher),
                clock,
                dispatcher,
            ),
            queueSudokuSave,
            ShareSudokuUseCase(FakeSudokuShareFiles(File("game.sudoku")), clock, dispatcher),
            WinAftermath(
                GetMaxSudokuLevelUseCase(repository, dispatcher),
                GenerateSudokuUseCase(generateFields, clock, dispatcher),
                GenerateSudokuLevelUseCase(generateFields, clock, dispatcher),
                CalculatePlayGamesSyncUseCase(repository, dispatcher),
            ),
            userSettings,
            GameTime(clock, clock, LooperTimeSource),
            FakeDailyNotifications(),
            FindHintUseCase(dispatcher),
        ).also { idleMainLooper() }
    }

    private fun Bundle.throughParcel(): Bundle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(this)
            parcel.setDataPosition(0)
            return requireNotNull(parcel.readBundle(SudokuViewModel::class.java.classLoader))
        } finally {
            parcel.recycle()
        }
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        saveScope.cancel()
    }

    @Test
    fun `today's daily keeps its id through a parcel into the next day`() {
        val savedStateHandle = SavedStateHandle(mapOf(KEY_OPENS_TODAYS_DAILY to true))
        viewModel(savedStateHandle)
        val id =
            repository.saves
                .single()
                .info.id
        val savedState = savedStateHandle.savedStateProvider().saveState().throughParcel()
        clock.advanceTo(Instant.parse("2026-01-16T12:00:00Z"))

        val restored = viewModel(SavedStateHandle.createHandle(savedState, null))

        (restored.game.value as SudokuGame.Ready).sudoku.info.id shouldBe id
        repository.saves.size shouldBe 1
    }

    @Test
    fun `a pending summary survives a saved state written to a parcel and read back`() {
        val almost = completed.copy(board = completed.board.with(1, completed.board[1].copy(value = null)))
        repository.store(almost)
        val savedStateHandle = SavedStateHandle(mapOf(KEY_SUDOKU_ID to completed.info.id.value))
        val viewModel = viewModel(savedStateHandle)
        viewModel.onGameStarted(SudokuGame.Ready(almost))
        viewModel.onResumed()
        val won = checkNotNull(viewModel.onMove(BoardMove.Enter(1, completed.board[1].solution)))
        idleMainLooper()
        viewModel.completion.value shouldBe SudokuCompletion.Summary(won, FollowUp.NEW_GAME)

        val savedState = savedStateHandle.savedStateProvider().saveState().throughParcel()
        var summaryReads = 0
        repository.beforeGetCompletedSummaries = { summaryReads++ }
        val restored = viewModel(SavedStateHandle.createHandle(savedState, null))

        restored.game.value shouldBe SudokuGame.Ready(won)
        restored.completion.value shouldBe SudokuCompletion.Summary(won, FollowUp.NEW_GAME)
        restored.playGamesSync.value shouldBe null
        summaryReads shouldBe 0
    }
}
