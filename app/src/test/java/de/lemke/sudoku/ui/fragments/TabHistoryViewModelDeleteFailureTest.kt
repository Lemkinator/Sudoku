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

import android.app.Application
import androidx.lifecycle.viewModelScope
import de.lemke.commonutils.freshTestPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.DeleteSudokusUseCase
import de.lemke.sudoku.domain.ObserveAllNormalSudokusUseCase
import de.lemke.sudoku.domain.ObserveSudokuHistoryUseCase
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TabHistoryViewModelDeleteFailureTest {
    private val repository = FakeSudokusRepository()
    private val dispatcher = UnconfinedTestDispatcher()
    private val settingsScope = CoroutineScope(Job() + dispatcher)
    private val sudoku = testSudoku()
    private lateinit var viewModel: TabHistoryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository.store(sudoku)
        viewModel =
            TabHistoryViewModel(
                UserSettings(freshTestPreferences(), settingsScope),
                ObserveSudokuHistoryUseCase(ObserveAllNormalSudokusUseCase(repository, dispatcher), dispatcher),
                DeleteSudokusUseCase(repository, dispatcher),
            )
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `a failed deletion ends as failed, handling it returns to idle, and the next deletion runs`() {
        repository.beforeDelete = { throw IllegalStateException("disk full") }

        viewModel.onDeleteSelected(listOf(sudoku.info.id))

        viewModel.deletion.value shouldBe HistoryDeletion.Failed
        repository.storedIds shouldBe listOf(sudoku.info.id)
        viewModel.onDeletionHandled(HistoryDeletion.Failed)
        viewModel.deletion.value shouldBe HistoryDeletion.Idle

        repository.beforeDelete = {}
        viewModel.onDeleteSelected(listOf(sudoku.info.id))

        viewModel.deletion.value shouldBe HistoryDeletion.Finished
        repository.storedIds shouldBe emptyList()
    }

    @Test
    fun `a CancellationException that does not cancel the view model scope is a failed deletion`() {
        repository.beforeDelete = { throw CancellationException("timed out") }

        viewModel.onDeleteSelected(listOf(sudoku.info.id))

        viewModel.deletion.value shouldBe HistoryDeletion.Failed
    }

    @Test
    fun `cancelling the view model scope during the deletion is no failed deletion`() {
        repository.beforeDelete = { CompletableDeferred<Unit>().await() }
        viewModel.onDeleteSelected(listOf(sudoku.info.id))

        viewModel.viewModelScope.cancel()

        viewModel.deletion.value shouldNotBe HistoryDeletion.Failed
    }
}
