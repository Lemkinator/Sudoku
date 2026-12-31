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

import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.returnFromLaunchedScreen
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.AppDatabase
import de.lemke.sudoku.domain.DeleteSudokusUseCase
import de.lemke.sudoku.domain.ObserveSudokuHistoryUseCase
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.GameSummary
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.ui.MainActivity
import de.lemke.sudoku.ui.MainTab
import de.lemke.sudoku.ui.utils.awaitSmallText
import de.lemke.sudoku.ui.utils.listSudoku
import de.lemke.sudoku.updatedAt
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class TabHistoryListRefreshTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Inject
    lateinit var observeSudokuHistory: ObserveSudokuHistoryUseCase

    @Inject
    lateinit var deleteSudokus: DeleteSudokusUseCase

    @Inject
    lateinit var database: AppDatabase

    private val playedId = SudokuId.generate()

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
        // Robolectric skips the Play Games SDK's auto-init ContentProvider under HiltTestApplication.
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    private fun olderSudoku(): Sudoku =
        listSudoku(
            sudokuId = SudokuId.generate(),
            mode = GameMode.Normal,
            filled = 0,
            errorsMade = 0,
            seconds = 0,
            created = LocalDateTime.of(2026, 1, 15, 9, 0),
        )

    private fun playedSudoku(
        filled: Int,
        errorsMade: Int,
        seconds: Int,
        updated: LocalDateTime,
    ): Sudoku =
        listSudoku(
            sudokuId = playedId,
            mode = GameMode.Normal,
            filled = filled,
            errorsMade = errorsMade,
            seconds = seconds,
            created = LocalDateTime.of(2026, 1, 15, 10, 0),
        ).updatedAt(updated)

    private fun save(sudoku: Sudoku) = runBlocking { saveSudoku(sudoku) }

    @Test
    fun `the history carries the new stats when the top sudoku is saved again under the same id`() {
        save(olderSudoku())
        save(playedSudoku(filled = 0, errorsMade = 0, seconds = 0, updated = LocalDateTime.of(2026, 1, 15, 10, 0)))
        val viewModel = TabHistoryViewModel(userSettings, observeSudokuHistory, deleteSudokus)
        val collection = viewModel.sudokuHistory.launchIn(CoroutineScope(Dispatchers.Main))
        try {
            idleMainLooper()

            save(playedSudoku(filled = 16, errorsMade = 2, seconds = 75, updated = LocalDateTime.of(2026, 1, 15, 10, 30)))
            idleMainLooper()

            val sudoku = topSudoku(viewModel)
            sudoku.info.id shouldBe playedId
            sudoku.info.errorsMade shouldBe 2
            sudoku.info.seconds shouldBe 75
            sudoku.progress shouldBe 100
            sudoku.completed shouldBe true
        } finally {
            collection.cancel()
        }
    }

    @Test
    fun `resuming the history shows the stats saved while it was stopped`() {
        save(olderSudoku())
        save(playedSudoku(filled = 0, errorsMade = 0, seconds = 0, updated = LocalDateTime.of(2026, 1, 15, 10, 0)))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.selectTab(MainTab.HISTORY) }
            idleMainLooper()
            scenario.onActivity { activity ->
                historyList(activity).awaitSmallText(1, "00:00 | 0% | Errors: 0/3 | Hints: 0") shouldBe
                    "00:00 | 0% | Errors: 0/3 | Hints: 0"
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            save(playedSudoku(filled = 16, errorsMade = 2, seconds = 75, updated = LocalDateTime.of(2026, 1, 15, 10, 30)))
            idleMainLooper()
            scenario.onActivity { activity -> topSudoku(historyViewModel(activity)).info.seconds shouldBe 75 }
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            scenario.onActivity { activity ->
                historyList(activity).awaitSmallText(1, "01:15 | Errors: 2/3 | Hints: 0") shouldBe "01:15 | Errors: 2/3 | Hints: 0"
            }
        }
    }

    @Test
    fun `resuming the history after the stop timeout queries the stats saved while it was stopped`() {
        save(olderSudoku())
        save(playedSudoku(filled = 0, errorsMade = 0, seconds = 0, updated = LocalDateTime.of(2026, 1, 15, 10, 0)))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.selectTab(MainTab.HISTORY) }
            idleMainLooper()
            scenario.onActivity { activity ->
                historyList(activity).awaitSmallText(1, "00:00 | 0% | Errors: 0/3 | Hints: 0") shouldBe
                    "00:00 | 0% | Errors: 0/3 | Hints: 0"
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
            save(playedSudoku(filled = 16, errorsMade = 2, seconds = 75, updated = LocalDateTime.of(2026, 1, 15, 10, 30)))
            idleMainLooper()
            scenario.onActivity { activity -> topSudoku(historyViewModel(activity)).info.seconds shouldBe 0 }
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            scenario.onActivity { activity ->
                historyList(activity).awaitSmallText(1, "01:15 | Errors: 2/3 | Hints: 0") shouldBe "01:15 | Errors: 2/3 | Hints: 0"
                topSudoku(historyViewModel(activity)).info.seconds shouldBe 75
            }
        }
    }

    @Test
    fun `a failing query shows the history load error once and marks it handled`() {
        save(olderSudoku())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.selectTab(MainTab.HISTORY) }
            idleMainLooper()
            scenario.onActivity { activity ->
                historyList(activity).awaitSmallText(1, "00:00 | 0% | Errors: 0/3 | Hints: 0") shouldBe
                    "00:00 | 0% | Errors: 0/3 | Hints: 0"
            }
            ShadowToast.showedToast("Failed to load sudoku history") shouldBe false

            // Room notifies its observers when a transaction ends, never after a raw write alone.
            database.runInTransaction {
                database.openHelper.writableDatabase.execSQL("UPDATE game SET seconds = seconds")
                database.openHelper.writableDatabase.execSQL("DROP TABLE game")
            }
            idleMainLooper()

            ShadowToast.showedToast("Failed to load sudoku history") shouldBe true
            scenario.onActivity { activity -> historyViewModel(activity).loadFailed.value shouldBe false }
            val shownToasts = ShadowToast.shownToastCount()

            scenario.returnFromLaunchedScreen()
            idleMainLooper()

            ShadowToast.shownToastCount() shouldBe shownToasts
        }
    }

    private fun topSudoku(viewModel: TabHistoryViewModel): GameSummary =
        viewModel.sudokuHistory.value
            .filterIsInstance<SudokuItem>()
            .first()
            .summary

    private fun historyTab(activity: MainActivity) =
        activity.supportFragmentManager.fragments
            .filterIsInstance<TabHistory>()
            .first()

    private fun historyViewModel(activity: MainActivity) = ViewModelProvider(historyTab(activity))[TabHistoryViewModel::class.java]

    private fun historyList(activity: MainActivity) = historyTab(activity).binding.sudokuHistoryList
}
