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

import android.provider.Settings
import android.view.View
import android.view.View.MeasureSpec
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import com.google.android.material.tabs.TabLayout
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.returnFromLaunchedScreen
import de.lemke.sudoku.R
import de.lemke.sudoku.data.database.AppDatabase
import de.lemke.sudoku.di.ClockModule
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.MainActivity
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

private const val PLAY_TIMES = 5

@OptIn(ExperimentalCoroutinesApi::class)
@UninstallModules(ClockModule::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36], qualifiers = "en-rUS-w412dp-h3000dp")
class TabStatisticsFragmentTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Inject
    lateinit var database: AppDatabase

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
        // Robolectric skips the Play Games SDK's auto-init ContentProvider under HiltTestApplication.
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    @BindValue
    val clock: Clock = Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC)

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    private fun TabStatistics.resize(width: Int) {
        val height = (3000 * resources.displayMetrics.density).toInt()
        page.forceLayout()
        page.measure(exactly(width), exactly(height))
        page.layout(0, 0, width, height)
    }

    private fun saveWin(weeksAgo: Long = 0) {
        val day = LocalDateTime.now(clock).minusWeeks(weeksAgo)
        runBlocking { saveSudoku(testSudoku(created = day, completed = true)) }
    }

    private fun MainActivity.statistics(): TabStatistics = supportFragmentManager.fragments.filterIsInstance<TabStatistics>().first()

    private fun onStatistics(block: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.onTabItemSelected(2) }
            idleMainLooper()
            block(scenario)
        }
    }

    private fun ActivityScenario<MainActivity>.onFragment(block: (TabStatistics) -> Unit) = onActivity { block(it.statistics()) }

    private val TabStatistics.page: NestedScrollView get() = binding.statisticsPage.root

    private fun TabStatistics.cardViews(): List<View> =
        listOf(binding.statisticsPage.firstColumn, binding.statisticsPage.secondColumn).flatMap { it.children.toList() }

    private fun TabStatistics.activityCard(): View = cardViews().single { it.findViewById<View>(R.id.comparison) != null }

    private fun TabStatistics.period(): String = activityCard().findViewById<TextView>(R.id.label).text.toString()

    private fun TabStatistics.selectPeriod(index: Int) = activityCard().findViewById<TabLayout>(R.id.tabs).getTabAt(index)!!.select()

    @Test
    fun `asks for a first game without one`() =
        onStatistics { scenario ->
            scenario.onFragment { fragment ->
                fragment.binding.noEntryView.isVisible shouldBe true
                fragment.binding.noEntryView.text shouldBe "Play your first Sudoku to see your statistics."
                fragment.page.isVisible shouldBe false
            }
        }

    @Test
    fun `asks for a first game while no puzzle is opened`() {
        runBlocking { saveSudoku(testSudoku()) }
        onStatistics { scenario ->
            scenario.onFragment { it.binding.noEntryView.isVisible shouldBe true }
        }
    }

    @Test
    fun `shows all cards after one own win`() {
        saveWin()
        onStatistics { scenario ->
            scenario.onFragment { fragment ->
                fragment.binding.noEntryView.isVisible shouldBe false
                fragment.cardViews().size shouldBe 11
            }
        }
    }

    @Test
    fun `replaces the request for a first game with the cards once a game is saved`() =
        onStatistics { scenario ->
            saveWin()
            idleMainLooper()

            scenario.onFragment { fragment ->
                fragment.binding.noEntryView.isVisible shouldBe false
                fragment.cardViews().size shouldBe 11
            }
        }

    @Test
    fun `renders another period into the shown card`() {
        saveWin()
        onStatistics { scenario ->
            var card: View? = null
            scenario.onFragment { fragment ->
                card = fragment.activityCard()
                fragment.selectPeriod(1)
            }
            idleMainLooper()

            scenario.onFragment { fragment ->
                fragment.activityCard() shouldBeSameInstanceAs card
                fragment.period() shouldBe "Solved this month"
            }
        }
    }

    private fun setTimeFormat(hours: String) {
        val resolver = ApplicationProvider.getApplicationContext<HiltTestApplication>().contentResolver
        Settings.System.putString(resolver, Settings.System.TIME_12_24, hours)
    }

    @Test
    fun `names the hours in the time format that changed while the screen was left`() {
        setTimeFormat("12")
        repeat(5) { saveWin(weeksAgo = it.toLong()) }

        fun TabStatistics.hours(): String =
            cardViews()[PLAY_TIMES]
                .findViewById<TextView>(R.id.value)
                .text
                .toString()
                .replace('\u202f', ' ')

        onStatistics { scenario ->
            scenario.onFragment { it.hours() shouldBe "12:00 PM and 1:00 PM" }

            setTimeFormat("24")
            scenario.returnFromLaunchedScreen()
            idleMainLooper()

            scenario.onFragment { it.hours() shouldBe "12:00 and 13:00" }
        }
    }

    @Test
    fun `calculates only while the tab shows`() =
        onStatistics { scenario ->
            scenario.onFragment { it.viewLifecycleOwner.lifecycle.currentState shouldBe Lifecycle.State.RESUMED }
            scenario.onActivity { it.onTabItemSelected(1) }
            idleMainLooper()
            scenario.onFragment { it.viewLifecycleOwner.lifecycle.currentState shouldBe Lifecycle.State.STARTED }

            saveWin()
            idleMainLooper()
            scenario.onFragment { it.binding.noEntryView.isVisible shouldBe true }

            scenario.onActivity { it.onTabItemSelected(2) }
            idleMainLooper()
            scenario.onFragment { it.binding.noEntryView.isVisible shouldBe false }
        }

    @Test
    fun `does not resume the tab before it shows`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()

            scenario.onFragment { it.viewLifecycleOwner.lifecycle.currentState shouldBe Lifecycle.State.STARTED }
        }
    }

    @Test
    fun `moves two periods for two taps in one frame`() {
        saveWin(weeksAgo = 3)
        onStatistics { scenario ->
            scenario.onFragment { fragment ->
                val earlier = fragment.activityCard().findViewById<View>(R.id.earlier)
                earlier.performClick()
                earlier.performClick()
            }
            idleMainLooper()

            scenario.onFragment { fragment ->
                ViewModelProvider(fragment)[TabStatisticsViewModel::class.java]
                    .state.value.selection.activityDate shouldBe
                    LocalDate.of(2026, 12, 12)
            }
        }
    }

    @Test
    fun `arranges two columns after a rotation and keeps the chosen period`() {
        saveWin()
        onStatistics { scenario ->
            scenario.onFragment { fragment ->
                fragment.binding.statisticsPage.secondColumn.isVisible shouldBe false
                fragment.selectPeriod(1)
            }
            idleMainLooper()

            RuntimeEnvironment.setQualifiers("w915dp-h1500dp-land")
            scenario.onActivity { it.onConfigurationChanged(it.resources.configuration) }
            // The new qualifiers recreate the activity, which opens on the Sudoku tab.
            scenario.onActivity { it.onTabItemSelected(2) }
            // Robolectric keeps the window's size over a change of the qualifiers, so the page takes its new width here.
            scenario.onFragment { it.resize((900 * it.resources.displayMetrics.density).toInt()) }
            idleMainLooper()
            scenario.onFragment { it.resize(it.page.width) }
            idleMainLooper()

            scenario.onFragment { fragment ->
                fragment.binding.statisticsPage.secondColumn.isVisible shouldBe true
                fragment.period() shouldBe "Solved this month"
            }
        }
    }

    @Test
    fun `a failing query shows the statistics load error once and marks it handled`() {
        saveWin()
        onStatistics { scenario ->
            ShadowToast.showedToast("Failed to load statistics") shouldBe false

            // Room notifies its observers when a transaction ends, never after a raw write alone.
            database.runInTransaction {
                database.openHelper.writableDatabase.execSQL("UPDATE game SET seconds = seconds")
                database.openHelper.writableDatabase.execSQL("DROP TABLE game")
            }
            idleMainLooper()

            ShadowToast.showedToast("Failed to load statistics") shouldBe true
            scenario.onFragment { fragment ->
                ViewModelProvider(fragment)[TabStatisticsViewModel::class.java].loadFailed.value shouldBe false
            }
            val shownToasts = ShadowToast.shownToastCount()

            scenario.returnFromLaunchedScreen()
            idleMainLooper()

            ShadowToast.shownToastCount() shouldBe shownToasts
        }
    }
}
