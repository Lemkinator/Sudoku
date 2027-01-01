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
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.rules.ExternalResource

/** Builds view-models over a fake repository, the real settings and a clock a test advances. Needs Robolectric. */
@OptIn(ExperimentalCoroutinesApi::class)
class SudokuViewModelRig : ExternalResource() {
    val clock = AdjustableClock(Instant.parse("2026-01-15T12:00:00Z"))
    val repository = FakeSudokusRepository()
    val dailyNotifications = FakeDailyNotifications()
    private val settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
    val userSettings = UserSettings(freshTestPreferences(), settingsScope)

    private val saveScope = CoroutineScope(SupervisorJob())
    private val queueSudokuSave by lazy { QueueSudokuSaveUseCase(repository, saveScope, Dispatchers.Main) }

    override fun after() {
        settingsScope.cancel()
        saveScope.cancel()
    }

    fun playing(sudoku: Sudoku): SudokuViewModel = ready(sudoku).also { it.onGameStarted(SudokuGame.Ready(sudoku)) }

    fun ready(sudoku: Sudoku): SudokuViewModel {
        repository.store(sudoku)
        val dispatcher = Dispatchers.Main
        val generateFields = GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator())
        return SudokuViewModel(
            SavedStateHandle(mapOf(KEY_SUDOKU_ID to sudoku.info.id.value)),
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
            dailyNotifications,
            FindHintUseCase(dispatcher),
        ).also { idleMainLooper() }
    }
}
