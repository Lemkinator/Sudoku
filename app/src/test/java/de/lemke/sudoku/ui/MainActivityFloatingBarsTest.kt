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

import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.fragments.ScrollingTab
import de.lemke.sudoku.ui.fragments.TabHistory
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36], qualifiers = "w360dp-h640dp")
class MainActivityFloatingBarsTest {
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

    private fun launch(block: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            block(scenario)
        }
    }

    private fun save(count: Int) = runBlocking { repeat(count) { saveSudoku(testSudoku(size = SudokuSize.FOUR, completed = true)) } }

    private fun MainActivity.show(tab: MainTab) {
        selectTab(tab)
        idleMainLooper()
    }

    private inline fun <reified T> MainActivity.page(): T = supportFragmentManager.fragments.filterIsInstance<T>().single()

    private val MainActivity.boundView: View?
        get() = binding.drawerLayout.activeScrollable as View?

    private val MainActivity.barTop: Int
        get() = binding.bottomTab.topInWindow()

    @Test
    fun `the last sudoku of the history ends above the tab bar`() {
        save(20)
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.showNavigationBar()
                activity.show(MainTab.HISTORY)

                assertLastRowAbove(activity.barTop, activity.page<TabHistory>().binding.sudokuHistoryList)
            }
        }
    }

    @Test
    fun `the last statistics card ends above the tab bar`() {
        save(1)
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.showNavigationBar()
                activity.show(MainTab.STATISTICS)
                val page = activity.findViewById<NestedScrollView>(R.id.statisticsPage)

                page.scrollTo(0, Int.MAX_VALUE)
                idleMainLooper()
                page.scrollTo(0, Int.MAX_VALUE)

                val cards = activity.findViewById<ViewGroup>(R.id.firstColumn)
                page.canScrollVertically(1).shouldBeFalse()
                cards.getChildAt(cards.childCount - 1).bottomInWindow() shouldBeLessThanOrEqual activity.barTop
            }
        }
    }

    @Test
    fun `the bars follow the page that shows, also after a restore`() {
        save(1)
        launch { scenario ->
            scenario.onActivity { activity ->
                MainTab.entries.reversed().forEach { tab ->
                    activity.show(tab)
                    val page = activity.supportFragmentManager.findFragmentByTag(tab.name) as ScrollingTab

                    activity.boundView.shouldNotBeNull() shouldBeSameInstanceAs page.scrollingView
                    activity.boundView.shouldNotBeNull().paddingBottom shouldBeGreaterThan 0
                }
                activity.show(MainTab.STATISTICS)
            }

            scenario.recreate()
            idleMainLooper()

            scenario.onActivity { it.boundView?.id shouldBe R.id.statisticsPage }
        }
    }

    @Test
    fun `the bars follow an empty page until its first sudoku`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.show(MainTab.HISTORY)
                val history = activity.page<TabHistory>()
                activity.boundView shouldBeSameInstanceAs history.binding.noEntryView.scrollingView

                save(1)
                idleMainLooper()

                activity.boundView shouldBeSameInstanceAs history.binding.sudokuHistoryList
            }
        }

    @Test
    fun `another tab brings a hidden tab bar back and keeps an expanded toolbar`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                val bar = activity.binding.drawerLayout.floatingBottomLayout
                bar.setLayoutVisibility(show = false, animation = false, force = true)
                idleMainLooper()
                bar.alpha shouldBe 0f

                activity.show(MainTab.HISTORY)
                bar.alpha shouldBe 1f
                activity.binding.drawerLayout.isExpanded
                    .shouldBeFalse()

                activity.binding.drawerLayout.setExpanded(expanded = true, animate = false)
                idleMainLooper()
                activity.show(MainTab.STATISTICS)
                activity.binding.drawerLayout.isExpanded
                    .shouldBeTrue()
            }
        }

    @Test
    fun `a selection takes the place of the tab bar, also after a restore`() {
        save(3)
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.show(MainTab.HISTORY)
                val adapter = activity.page<TabHistory>().sudokuListAdapter
                activity.page<TabHistory>().launchActionMode(setOf(adapter.getItemId(1)))
                idleMainLooper()
                activity.binding.bottomTab.isVisible
                    .shouldBeFalse()
            }

            scenario.recreate()
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.binding.drawerLayout.isActionMode
                    .shouldBeTrue()
                activity
                    .page<TabHistory>()
                    .sudokuListAdapter
                    .getSelectedIds()
                    .size shouldBe 1
                activity.binding.bottomTab.isVisible
                    .shouldBeFalse()

                activity.binding.drawerLayout.endActionMode()
                idleMainLooper()

                activity.binding.bottomTab.isVisible
                    .shouldBeTrue()
            }
        }
    }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `a tablet shows no tab bar after a selection`() {
        save(1)
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.show(MainTab.HISTORY)
                activity.page<TabHistory>().launchActionMode()
                idleMainLooper()
                activity.binding.drawerLayout.endActionMode()
                idleMainLooper()

                activity.binding.bottomTab.isVisible
                    .shouldBeFalse()
            }
        }
    }
}
