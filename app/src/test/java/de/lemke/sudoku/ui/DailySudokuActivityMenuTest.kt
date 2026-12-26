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

import android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK
import android.view.Gravity.START
import android.widget.PopupMenu
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.shouldBePlainStartTo
import de.lemke.sudoku.R
import de.lemke.sudoku.di.ClockModule
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem.SeparatorItem
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem

@OptIn(ExperimentalCoroutinesApi::class)
@UninstallModules(ClockModule::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class DailySudokuActivityMenuTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @BindValue
    @JvmField
    val testClock: Clock = Clock.fixed(ZonedDateTime.of(2026, 1, 15, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant(), ZoneId.of("UTC"))

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
    }

    private fun dailySudoku(sudokuId: SudokuId = SudokuId.generate()): Sudoku =
        testSudoku(
            size = SudokuSize.FOUR,
            mode = GameMode.Daily(LocalDate.now(testClock)),
            difficulty = Difficulty.VERY_EASY,
            sudokuId = sudokuId,
            created = LocalDateTime.now(testClock),
            completed = true,
        )

    private fun launch(block: (DailySudokuActivity) -> Unit) {
        ActivityScenario.launch(DailySudokuActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> block(activity) }
        }
    }

    private fun menuFor(activity: DailySudokuActivity) = PopupMenu(activity, activity.binding.root).menu

    @Test
    fun `a resting daily page has no enabled back callback`() =
        launch { activity ->
            idleMainLooper()
            activity.onBackPressedDispatcher.hasEnabledCallbacks().shouldBeFalse()
        }

    // region onPrepareOptionsMenu / onOptionsItemSelected

    @Test
    fun `onPrepareOptionsMenu shows only the show-only-completed item while dailyShowUncompleted is true`() =
        launch { activity ->
            activity.viewModel.dailyShowUncompleted = true
            val menu = menuFor(activity)
            activity.onCreateOptionsMenu(menu)
            activity.onPrepareOptionsMenu(menu)
            menu.findItem(R.id.menuitem_show_all_sudokus).isVisible.shouldBeFalse()
            menu.findItem(R.id.menuitem_show_only_completed_sudokus).isVisible.shouldBeTrue()
        }

    @Test
    fun `onPrepareOptionsMenu shows only the show-all item while dailyShowUncompleted is false`() =
        launch { activity ->
            activity.viewModel.dailyShowUncompleted = false
            val menu = menuFor(activity)
            activity.onCreateOptionsMenu(menu)
            activity.onPrepareOptionsMenu(menu)
            menu.findItem(R.id.menuitem_show_all_sudokus).isVisible.shouldBeTrue()
            menu.findItem(R.id.menuitem_show_only_completed_sudokus).isVisible.shouldBeFalse()
        }

    @Test
    fun `menuitem_daily_sudoku_info shows the info bottom sheet`() =
        launch { activity ->
            activity.onOptionsItemSelected(RoboMenuItem(R.id.menuitem_daily_sudoku_info)).shouldBeTrue()
            idleMainLooper()

            val sheet =
                activity.supportFragmentManager
                    .findFragmentByTag("InfoBottomSheet")
                    .shouldNotBeNull()
                    .requireView()
            val title = sheet.findViewById<TextView>(R.id.infoTitle)
            val message = sheet.findViewById<TextView>(R.id.infoMessage)
            title.text.toString() shouldBe "Daily Sudoku"
            message.text.toString() shouldStartWith "Daily Sudokus are generated for each user with random difficulties"
            title.gravity and RELATIVE_HORIZONTAL_GRAVITY_MASK shouldBe START
            message.gravity and RELATIVE_HORIZONTAL_GRAVITY_MASK shouldBe START
        }

    @Test
    fun `menuitem_show_all_sudokus enables showing uncompleted sudokus`() =
        launch { activity ->
            activity.viewModel.dailyShowUncompleted = false
            activity.onOptionsItemSelected(RoboMenuItem(R.id.menuitem_show_all_sudokus)).shouldBeTrue()
            activity.viewModel.dailyShowUncompleted.shouldBeTrue()
        }

    @Test
    fun `menuitem_show_only_completed_sudokus disables showing uncompleted sudokus`() =
        launch { activity ->
            activity.viewModel.dailyShowUncompleted = true
            activity.onOptionsItemSelected(RoboMenuItem(R.id.menuitem_show_only_completed_sudokus)).shouldBeTrue()
            activity.viewModel.dailyShowUncompleted.shouldBeFalse()
        }

    @Test
    fun `an unknown menu item falls through to the default behavior`() =
        launch { activity ->
            activity.onOptionsItemSelected(RoboMenuItem(-12345)).shouldBeFalse()
        }

    // endregion

    // region recycler click wiring

    @Test
    fun `clicking a sudoku item starts SudokuActivity for its id`() =
        launch { activity ->
            val sudoku = dailySudoku()
            runBlocking { saveSudoku(sudoku) }
            val holder = activity.sudokuListAdapter.onCreateViewHolder(activity.binding.dailySudokuRecycler, SudokuItem.VIEW_TYPE)
            val item = SudokuItem(sudoku.summary(), label = "label")

            val onClickItem = activity.sudokuListAdapter.onClickItem.shouldNotBeNull()
            onClickItem(0, item, holder)

            val started = shadowOf(activity).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePlainStartTo(SudokuActivity::class.java, started.options)
            started.intent.getStringExtra(KEY_SUDOKU_ID) shouldBe sudoku.info.id.value
        }

    @Test
    fun `clicking a separator item does not start anything`() =
        launch { activity ->
            val holder = activity.sudokuListAdapter.onCreateViewHolder(activity.binding.dailySudokuRecycler, SeparatorItem.VIEW_TYPE)
            activity.sudokuListAdapter.onClickItem?.invoke(0, SeparatorItem("label"), holder)
            shadowOf(activity).nextStartedActivity.shouldBe(null)
        }

    // endregion
}
