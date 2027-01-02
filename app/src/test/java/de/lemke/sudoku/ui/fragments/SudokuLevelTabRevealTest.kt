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
import android.view.View
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.viewpager2.widget.ViewPager2
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.awaitMainLooperUntil
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.isSettled
import de.lemke.commonutils.read
import de.lemke.sudoku.R
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.di.PuzzleGeneratorModule
import de.lemke.sudoku.domain.PuzzleGenerator
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.NAVIGATION_BAR_HEIGHT
import de.lemke.sudoku.ui.SudokuLevelActivity
import de.lemke.sudoku.ui.assertLastRowAbove
import de.lemke.sudoku.ui.bottomInWindow
import de.lemke.sudoku.ui.page
import de.lemke.sudoku.ui.showNavigationBar
import de.lemke.sudoku.ui.topInWindow
import de.lemke.sudoku.ui.utils.listSudoku
import dev.oneuiproject.oneui.layout.ToolbarLayout
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.Duration
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@UninstallModules(PuzzleGeneratorModule::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class SudokuLevelTabRevealTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @BindValue
    @JvmField
    val puzzleGenerator: PuzzleGenerator = TestPuzzleGenerator()

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
        userSettings.levelSize = SudokuSize.FOUR
        (1..COMPLETED_LEVELS).forEach { save(completedLevel(SudokuId.generate(), it)) }
    }

    @Test
    fun `a level solved while the level flow still ran shows its next level at the top after returning`() {
        launchLevels { scenario ->
            scenario.read { it.levelList().firstVisiblePosition() } shouldBe 0
            scenario.moveToState(Lifecycle.State.CREATED)
            solveTopLevel { scenario.read { it } }
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            scenario.onActivity { activity ->
                activity.levelList().firstVisiblePosition() shouldBe 0
                activity.levelList().levelTextAt(0) shouldBe "Level ${COMPLETED_LEVELS + 2}"
                activity.progressBarShown(SudokuSize.FOUR) shouldBe false
            }
        }
    }

    @Test
    fun `a level solved after the level flow stopped shows its next level at the top after returning`() {
        launchLevels { scenario ->
            val solvedId = scenario.read { it.topLevelId() }
            scenario.moveToState(Lifecycle.State.CREATED)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
            save(completedLevel(solvedId, COMPLETED_LEVELS + 1))
            idleMainLooper()
            scenario.read { it.topLevelLabel() } shouldBe "${COMPLETED_LEVELS + 1}"
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil {
                scenario.read {
                    it.topLevelLabel() == "${COMPLETED_LEVELS + 2}" && it.adapterHoldsViewModelLevels() && it.levelList().isSettled
                }
            }
            val nextLevelId = scenario.read { it.topLevelId() }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            scenario.onActivity { activity ->
                activity.levelList().firstVisiblePosition() shouldBe 0
                activity.levelList().levelTextAt(0) shouldBe "Level ${COMPLETED_LEVELS + 2}"
                activity.topLevelId() shouldBe nextLevelId
                activity.committedLevelId(1) shouldBe solvedId
                activity.progressBarShown(SudokuSize.FOUR) shouldBe false
            }
        }
    }

    @Test
    fun `a next level event handled before the list commits the level reveals it`() {
        launchLevels { scenario ->
            scenario.scrollLevelsToBottom()
            scenario.moveToState(Lifecycle.State.CREATED)
            solveTopLevel { scenario.read { it } }
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            scenario.onActivity { activity ->
                activity.levelList().firstVisiblePosition() shouldBe 0
                activity.levelList().levelTextAt(0) shouldBe "Level ${COMPLETED_LEVELS + 2}"
            }
        }
    }

    @Test
    fun `a next level event handled after the list committed the level reveals it`() {
        val controller = Robolectric.buildActivity(SudokuLevelActivity::class.java).setup()
        try {
            awaitMainLooperUntil { controller.get().adapterHoldsViewModelLevels() && controller.get().levelList().isSettled }
            controller.get().levelList().scrollToPosition(COMPLETED_LEVELS)
            idleMainLooper()
            controller.get().levelList().firstVisiblePosition() shouldNotBe 0
            controller.pause().stop()
            solveTopLevel { controller.get() }
            controller.start()
            awaitMainLooperUntil { controller.get().adapterHoldsViewModelLevels() }
            controller.get().levelList().firstVisiblePosition() shouldNotBe 0
            controller.resume()
            awaitMainLooperUntil { controller.get().levelList().isSettled }
            controller.get().levelList().firstVisiblePosition() shouldBe 0
            controller.get().levelList().levelTextAt(0) shouldBe "Level ${COMPLETED_LEVELS + 2}"
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun `a next level replaced before the list shows it leaves the scroll position alone`() {
        launchLevels { scenario ->
            val solvedId = scenario.read { it.topLevelId() }
            val scrolledTo = scenario.scrollLevelsToBottom()
            scenario.moveToState(Lifecycle.State.CREATED)
            save(completedLevel(solvedId, COMPLETED_LEVELS + 1))
            awaitMainLooperUntil { scenario.read { it.topLevelLabel() } == "${COMPLETED_LEVELS + 2}" }
            val replacementId = SudokuId.generate()
            save(openLevel(replacementId, COMPLETED_LEVELS + 2))
            awaitMainLooperUntil { scenario.read { it.topLevelId() } == replacementId }
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            scenario.onActivity { activity ->
                activity.levelList().adapter?.itemCount shouldBe COMPLETED_LEVELS + 2
                activity.committedLevelId(0) shouldBe replacementId
                activity.committedLevelId(1) shouldBe solvedId
                activity.levelList().firstVisiblePosition() shouldBe scrolledTo + 1
            }
        }
    }

    @Test
    fun `returning from an older completed level keeps the position and the next level`() {
        launchLevels { scenario ->
            val nextLevelId = scenario.read { it.topLevelId() }
            val scrolledTo = scenario.scrollLevelsToBottom()
            scenario.moveToState(Lifecycle.State.CREATED)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() } }
            scenario.onActivity { activity ->
                activity.levelList().firstVisiblePosition() shouldBe scrolledTo
                activity.topLevelId() shouldBe nextLevelId
                activity.levelList().adapter?.itemCount shouldBe COMPLETED_LEVELS + 1
                activity.progressBarShown(SudokuSize.FOUR) shouldBe false
            }
        }
    }

    @Test
    fun `recreating the activity twice and swiping the size tabs keeps the position and the next levels`() {
        launchLevels { scenario ->
            val nextLevelId = scenario.read { it.topLevelId() }
            // Not the end of the list: how far that scrolls depends on the height of the app bar.
            val scrolledTo = 3
            scenario.onActivity { (it.levelList().layoutManager as LinearLayoutManager).scrollToPositionWithOffset(scrolledTo, 0) }
            idleMainLooper()

            repeat(2) {
                scenario.recreate()
                awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() } }
            }
            listOf(1 to SudokuSize.NINE, 2 to SudokuSize.SIXTEEN, 0 to SudokuSize.FOUR).forEach { (page, size) ->
                scenario.onActivity { it.findViewById<ViewPager2>(R.id.viewPagerLevel).currentItem = page }
                awaitMainLooperUntil { scenario.read { it.levelTab(size).lifecycle.currentState == Lifecycle.State.RESUMED } }
                userSettings.levelSize shouldBe size
                scenario.read { it.levelList(size).firstVisiblePosition() } shouldBe if (size == SudokuSize.FOUR) scrolledTo else 0
            }

            scenario.onActivity { activity ->
                activity.levelList().firstVisiblePosition() shouldBe scrolledTo
                activity.topLevelId() shouldBe nextLevelId
                activity.levelList().adapter?.itemCount shouldBe COMPLETED_LEVELS + 1
                SudokuSize.entries.forEach { size ->
                    activity.progressBarShown(size) shouldBe false
                }
                activity.levelTab(SudokuSize.NINE).sudokuListAdapter.itemCount shouldBe 1
                activity.levelTab(SudokuSize.SIXTEEN).sudokuListAdapter.itemCount shouldBe 1
            }
        }
    }

    @Test
    fun `a new next level leaves the title closed when the list is at the top`() {
        launchLevels { scenario ->
            scenario.onActivity { it.assertTopLevelBelowClosedTitle(COMPLETED_LEVELS + 1) }
        }
    }

    @Test
    fun `a new next level revealed from further down leaves the title closed`() {
        launchLevels { scenario ->
            scenario.scrollLevelsToBottom()
            scenario.moveToState(Lifecycle.State.CREATED)
            solveTopLevel { scenario.read { it } }
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            scenario.onActivity { it.assertTopLevelBelowClosedTitle(COMPLETED_LEVELS + 2) }
        }
    }

    @Test
    fun `a new next level revealed while the title is scrolled away shows below the closed title`() {
        launchLevels { scenario ->
            scenario.onActivity { it.levelList().scrollTitleAway() }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            scenario.read { it.levelList().getChildAt(0).topInWindow() < it.sizeTabs.bottomInWindow() } shouldBe true
            scenario.moveToState(Lifecycle.State.CREATED)
            solveTopLevel { scenario.read { it } }
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            scenario.onActivity { it.assertTopLevelBelowClosedTitle(COMPLETED_LEVELS + 2) }
        }
    }

    @Test
    fun `a new next level leaves a title open that the player opened`() {
        launchLevels { scenario ->
            scenario.onActivity { it.findViewById<ToolbarLayout>(R.id.levelToolbarLayout).setExpanded(expanded = true, animate = false) }
            idleMainLooper()
            scenario.moveToState(Lifecycle.State.CREATED)
            solveTopLevel { scenario.read { it } }
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            scenario.onActivity { activity ->
                activity.findViewById<ToolbarLayout>(R.id.levelToolbarLayout).isExpanded shouldBe true
                activity.levelList().levelTextAt(0) shouldBe "Level ${COMPLETED_LEVELS + 2}"
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h480dp")
    fun `the levels start below the size tabs and end above the navigation bar`() {
        launchLevels { scenario ->
            scenario.onActivity { activity ->
                activity.showNavigationBar()
                val tabs = activity.findViewById<View>(R.id.fragmentLevelSubTabs)
                val list = activity.levelList()
                activity
                    .levelTab(SudokuSize.FOUR)
                    .binding.tabLevelProgressBar.isVisible = true
                idleMainLooper()

                list.getChildAt(0).topInWindow() shouldBeGreaterThanOrEqual tabs.bottomInWindow()
                activity
                    .levelTab(SudokuSize.FOUR)
                    .binding.tabLevelProgressBar
                    .topInWindow() shouldBeGreaterThanOrEqual
                    tabs.bottomInWindow()
                assertLastRowAbove(activity.page.bottomInWindow() - NAVIGATION_BAR_HEIGHT, list)
            }
        }
    }

    @Test
    fun `another size takes the floating bars over`() {
        launchLevels { scenario ->
            scenario.onActivity { activity ->
                activity.showNavigationBar()
                val toolbarLayout = activity.findViewById<ToolbarLayout>(R.id.levelToolbarLayout)
                toolbarLayout.activeScrollable shouldBe activity.levelList(SudokuSize.FOUR)

                activity.findViewById<ViewPager2>(R.id.viewPagerLevel).setCurrentItem(1, false)
                idleMainLooper()

                toolbarLayout.activeScrollable shouldBe activity.levelList(SudokuSize.NINE)
                activity.levelList(SudokuSize.NINE).paddingBottom shouldBeGreaterThan 0
            }
        }
    }

    private fun completedLevel(
        sudokuId: SudokuId,
        level: Int,
    ): Sudoku =
        listSudoku(
            sudokuId = sudokuId,
            mode = GameMode.Level(level),
            filled = 16,
            errorsMade = 0,
            seconds = 40,
            created = LocalDateTime.of(2026, 1, 15, 9, 0).plusMinutes(level.toLong()),
        )

    private fun openLevel(
        sudokuId: SudokuId,
        level: Int,
    ): Sudoku =
        listSudoku(
            sudokuId = sudokuId,
            mode = GameMode.Level(level),
            filled = 0,
            errorsMade = 0,
            seconds = 0,
            created = LocalDateTime.of(2026, 1, 15, 9, 0).plusMinutes(level.toLong()),
        )

    private fun solveTopLevel(activity: () -> SudokuLevelActivity) {
        save(completedLevel(activity().topLevelId(), COMPLETED_LEVELS + 1))
        awaitMainLooperUntil { activity().topLevelLabel() == "${COMPLETED_LEVELS + 2}" }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
    }

    private fun save(sudoku: Sudoku) = runBlocking { saveSudoku(sudoku) }

    private fun launchLevels(block: (ActivityScenario<SudokuLevelActivity>) -> Unit) =
        ActivityScenario.launch(SudokuLevelActivity::class.java).use { scenario ->
            awaitMainLooperUntil { scenario.read { it.levelList().adapter?.itemCount } == COMPLETED_LEVELS + 1 }
            awaitMainLooperUntil { scenario.read { it.adapterHoldsViewModelLevels() && it.levelList().isSettled } }
            block(scenario)
        }

    private fun ActivityScenario<SudokuLevelActivity>.scrollLevelsToBottom(): Int {
        onActivity { it.levelList().scrollToPosition(COMPLETED_LEVELS) }
        idleMainLooper()
        return read { it.levelList().firstVisiblePosition() }.also { it shouldNotBe 0 }
    }

    private fun SudokuLevelActivity.assertTopLevelBelowClosedTitle(level: Int) {
        val list = levelList()
        findViewById<ToolbarLayout>(R.id.levelToolbarLayout).isExpanded shouldBe false
        list.levelTextAt(0) shouldBe "Level $level"
        checkNotNull(list.layoutManager).getDecoratedTop(list.getChildAt(0)) shouldBe list.paddingTop
        list.getChildAt(0).topInWindow() shouldBeGreaterThanOrEqual sizeTabs.bottomInWindow()
    }

    private fun RecyclerView.scrollTitleAway() {
        startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL, ViewCompat.TYPE_TOUCH)
        dispatchNestedPreScroll(0, height, IntArray(2), null, ViewCompat.TYPE_TOUCH)
        stopNestedScroll(ViewCompat.TYPE_TOUCH)
    }

    private val SudokuLevelActivity.sizeTabs: View
        get() = findViewById(R.id.fragmentLevelSubTabs)

    private fun SudokuLevelActivity.levelTab(size: SudokuSize): SudokuLevelTab =
        supportFragmentManager.fragments
            .filterIsInstance<SudokuLevelTab>()
            .first { it.arguments?.getInt(SudokuLevelTab.KEY_SIZE) == size.value }

    private fun SudokuLevelActivity.progressBarShown(size: SudokuSize): Boolean = levelTab(size).binding.tabLevelProgressBar.isVisible

    private fun SudokuLevelActivity.levelList(size: SudokuSize = SudokuSize.FOUR): RecyclerView =
        levelTab(size).binding.sudokuLevelsRecycler

    private fun SudokuLevelActivity.committedLevelId(position: Int): SudokuId =
        (levelTab(SudokuSize.FOUR).sudokuListAdapter.currentList[position] as SudokuItem).summary.info.id

    private fun SudokuLevelActivity.topLevelItem(): SudokuItem =
        levelTab(SudokuSize.FOUR)
            .viewModel.state.value.sudokuLevel
            .first() as SudokuItem

    private fun SudokuLevelActivity.topLevelId(): SudokuId = topLevelItem().summary.info.id

    private fun SudokuLevelActivity.topLevelLabel(): String = topLevelItem().label

    private fun SudokuLevelActivity.adapterHoldsViewModelLevels(): Boolean {
        val tab = levelTab(SudokuSize.FOUR)
        val levels = tab.viewModel.state.value.sudokuLevel
        val committed = tab.sudokuListAdapter.currentList
        return committed.size == levels.size && levels.indices.all { committed[it] === levels[it] }
    }

    private fun RecyclerView.firstVisiblePosition(): Int = (layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()

    private fun RecyclerView.levelTextAt(position: Int): String? =
        findViewHolderForAdapterPosition(position)
            ?.itemView
            ?.findViewById<TextView>(R.id.item_text)
            ?.text
            ?.toString()

    private companion object {
        const val COMPLETED_LEVELS = 20
    }
}
