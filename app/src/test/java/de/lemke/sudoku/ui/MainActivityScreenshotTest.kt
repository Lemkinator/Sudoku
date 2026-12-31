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
import androidx.annotation.IdRes
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.airbnb.lottie.LottieCompositionFactory
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.SynchronousLottieRule
import de.lemke.commonutils.awaitMainLooperUntil
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.pinLottieAnimations
import de.lemke.commonutils.read
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.commonutils.ui.utils.play
import de.lemke.commonutils.ui.widget.NoEntryView
import de.lemke.sudoku.R
import de.lemke.sudoku.di.ClockModule
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.fragments.TabHistory
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@UninstallModules(ClockModule::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityScreenshotTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @get:Rule(order = 1)
    val synchronousLottie = SynchronousLottieRule()

    @BindValue
    @JvmField
    val clock: Clock =
        Clock.fixed(
            Instant.parse(if ("night" in RuntimeEnvironment.getQualifiers().split("-")) "2026-12-30T22:00:00Z" else "2026-12-30T12:00:00Z"),
            ZoneOffset.UTC,
        )

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setup() {
        hiltRule.inject()
        // A cached face keeps the screen density of the test that loaded it.
        LottieCompositionFactory.clearCache(ApplicationProvider.getApplicationContext())
        ApplicationProvider.getApplicationContext<HiltTestApplication>().startColorOnPrimaryCheck()
        settings.bypassOobe()
        // MainActivity talks to PlayGames on launch; the SDK is normally auto-initialized by its
        // manifest-merged ContentProvider, which Robolectric does not run under HiltTestApplication.
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    private fun capture(
        name: String,
        tab: MainTab = MainTab.SUDOKU,
        @IdRes content: Int = if (tab == MainTab.SUDOKU) R.id.gameOptions else R.id.noEntryView,
        prepare: (MainActivity) -> Unit = {},
    ) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.selectTab(tab) }
            awaitMainLooperUntil { scenario.read { it.viewOf(tab).findViewById<View>(content).isVisible } }
            scenario.onActivity { activity ->
                // The face starts with a delay, also after it is pinned. A start without a delay replaces the pending one.
                activity
                    .viewOf(tab)
                    .findViewById<NoEntryView>(R.id.noEntryView)
                    ?.lottieAnimationView
                    ?.play()
                (activity.page as ViewGroup).pinLottieAnimations(1f)
                prepare(activity)
            }
            idleMainLooper()
            onView(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    /** The view of [tab] alone: History and Statistics both hold a `noEntryView`. */
    private fun MainActivity.viewOf(tab: MainTab): View = supportFragmentManager.fragments.single { it.tag == tab.name }.requireView()

    private fun saveSudokus() =
        runBlocking {
            saveSudoku(testSudoku(created = LocalDateTime.of(2024, 3, 15, 10, 30)))
            saveSudoku(testSudoku(created = LocalDateTime.of(2024, 2, 10, 9, 0)))
        }

    private fun MainActivity.selectFirstSudoku() {
        val history = supportFragmentManager.fragments.filterIsInstance<TabHistory>().single()
        history.launchActionMode(setOf(history.sudokuListAdapter.getItemId(1)))
    }

    @Test
    fun mainActivity_default() = capture("main_default")

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_default_dark() = capture("main_default_dark")

    @Test
    @Config(qualifiers = "+sw600dp-w960dp-h600dp-land")
    fun mainActivity_tablet() = capture("main_tablet")

    @Test
    @Config(qualifiers = "+sw600dp-w960dp-h600dp-land-night")
    fun mainActivity_tablet_dark() = capture("main_tablet_dark")

    @Test
    fun mainActivity_more() = captureMore("main_more")

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_more_dark() = captureMore("main_more_dark")

    @Test
    fun mainActivity_history() = capture("main_history", tab = MainTab.HISTORY)

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_history_dark() = capture("main_history_dark", tab = MainTab.HISTORY)

    @Test
    fun mainActivity_history_withSudokus() {
        saveSudokus()
        capture("main_history_sudokus", tab = MainTab.HISTORY, content = R.id.sudokuHistoryList)
    }

    @Test
    fun mainActivity_history_selection() {
        saveSudokus()
        capture("main_history_selection", tab = MainTab.HISTORY, content = R.id.sudokuHistoryList) { it.selectFirstSudoku() }
    }

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_history_selection_dark() {
        saveSudokus()
        capture("main_history_selection_dark", tab = MainTab.HISTORY, content = R.id.sudokuHistoryList) { it.selectFirstSudoku() }
    }

    @Test
    fun mainActivity_statistics() = capture("main_statistics", tab = MainTab.STATISTICS)

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_statistics_dark() = capture("main_statistics_dark", tab = MainTab.STATISTICS)

    @OptIn(ExperimentalRoborazziApi::class)
    private fun captureMore(name: String) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { it.touchMore() }
            captureScreenRoboImage("src/test/screenshots/$name.png")
        }
    }
}
