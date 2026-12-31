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

import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import com.google.android.material.tabs.TabLayout
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.statistics.finishSmoothScroll
import dev.oneuiproject.oneui.layout.DrawerLayout
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class MainActivityTabReselectTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    private fun launch(block: (MainActivity) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity(block)
        }
    }

    private fun reselect(
        activity: MainActivity,
        page: MainTab,
    ): TabLayout.Tab {
        val tab =
            activity.binding.bottomTab
                .findTab(page.menuId)
                .shouldNotBeNull()
        tab.select()
        idleMainLooper()
        tab.select()
        idleMainLooper()
        return tab
    }

    @Test
    fun `reselecting the history tab does not crash`() =
        launch { activity ->
            val tab = reselect(activity, MainTab.HISTORY)
            activity.binding.bottomTab.selectedTabPosition shouldBe tab.position
        }

    @Test
    fun `a second tap on the home tab expands and collapses the toolbar`() =
        launch { activity ->
            val home =
                activity.binding.bottomTab
                    .findTab(R.id.sudoku_dest)
                    .shouldNotBeNull()
            val drawerLayout = activity.findViewById<DrawerLayout>(R.id.drawerLayout)
            drawerLayout.isExpanded.shouldBeFalse()

            home.select()
            repeat(5) { idleMainLooper() }
            drawerLayout.isExpanded.shouldBeTrue()

            home.select()
            repeat(5) { idleMainLooper() }
            drawerLayout.isExpanded.shouldBeFalse()
        }

    @Test
    fun `reselecting the statistics tab does not crash`() =
        launch { activity ->
            val tab = reselect(activity, MainTab.STATISTICS)
            activity.binding.bottomTab.selectedTabPosition shouldBe tab.position
        }

    private fun historySudoku(): Sudoku = testSudoku(size = SudokuSize.FOUR, difficulty = Difficulty.VERY_EASY)

    @Test
    fun `reselecting the history tab scrolls to top when the list is scrolled down`() {
        runBlocking { repeat(30) { saveSudoku(historySudoku()) } }
        launch { activity ->
            val tab = activity.binding.bottomTab.findTab(R.id.history_dest)
            tab?.select()
            idleMainLooper()

            val historyRecyclerView = activity.findViewById<RecyclerView>(R.id.sudokuHistoryList)
            historyRecyclerView.scrollBy(0, 3000)
            idleMainLooper()
            historyRecyclerView.canScrollVertically(-1).shouldBeTrue()

            tab?.select()
            repeat(5) { idleMainLooper() }
            historyRecyclerView.canScrollVertically(-1).shouldBeFalse()
        }
    }

    @Test
    fun `reselecting the statistics tab expands a collapsed toolbar at the top`() =
        launch { activity ->
            activity.selectTab(MainTab.STATISTICS)
            idleMainLooper()
            val drawer = activity.findViewById<DrawerLayout>(R.id.drawerLayout)
            drawer.isExpanded.shouldBeFalse()

            activity.binding.bottomTab
                .findTab(R.id.statistics_dest)
                ?.select()
            repeat(5) { idleMainLooper() }

            drawer.isExpanded.shouldBeTrue()
        }

    @Test
    fun `reselecting the statistics tab collapses an expanded drawer`() =
        launch { activity ->
            val tab = activity.binding.bottomTab.findTab(R.id.statistics_dest)
            tab?.select()
            idleMainLooper()

            val drawerLayout = activity.findViewById<DrawerLayout>(R.id.drawerLayout)
            drawerLayout.setExpanded(true, false)
            idleMainLooper()
            drawerLayout.isExpanded.shouldBeTrue()

            tab?.select()
            repeat(5) { idleMainLooper() }
            drawerLayout.isExpanded.shouldBeFalse()
        }

    @Test
    fun `reselecting the statistics tab scrolls to top when the drawer is collapsed and the list is scrolled down`() {
        runBlocking { saveSudoku(testSudoku(size = SudokuSize.FOUR, completed = true)) }
        launch { activity ->
            val tab = activity.binding.bottomTab.findTab(R.id.statistics_dest)
            tab?.select()
            idleMainLooper()

            val drawerLayout = activity.findViewById<DrawerLayout>(R.id.drawerLayout)
            drawerLayout.isExpanded.shouldBeFalse()

            val statisticsPage = activity.findViewById<NestedScrollView>(R.id.statisticsPage)
            statisticsPage.scrollBy(0, 3000)
            idleMainLooper()
            statisticsPage.canScrollVertically(-1).shouldBeTrue()

            tab?.select()
            statisticsPage.finishSmoothScroll()
            statisticsPage.canScrollVertically(-1).shouldBeFalse()
        }
    }
}
