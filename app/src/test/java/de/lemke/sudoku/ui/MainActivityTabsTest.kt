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

import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.appcompat.view.menu.SeslMenuItem
import androidx.appcompat.widget.SeslSeekBar
import androidx.core.view.descendants
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.ui.utils.onAppUpdateAvailable
import de.lemke.sudoku.R
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.time.Clock
import javax.inject.Inject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class MainActivityTabsTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var clock: Clock

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    @After
    fun unmockUpdateCheck() {
        unmockkStatic(Context::onAppUpdateAvailable)
    }

    @After
    fun restoreTouchMode() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun launch(block: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            block(scenario)
        }
    }

    private val MainActivity.tabLabels: List<String>
        get() =
            (0 until binding.bottomTab.tabCount).map {
                binding.bottomTab
                    .getTabAt(it)
                    ?.text
                    .toString()
            }

    private val MainActivity.selectedLabel: String
        get() = tabLabels[binding.bottomTab.selectedTabPosition]

    private val MainActivity.visiblePages: List<String?>
        get() = supportFragmentManager.fragments.filterNot { it.isHidden }.map { it.tag }

    private fun MainActivity.tap(tab: MainTab) {
        binding.bottomTab
            .findTab(tab.menuId)
            .shouldNotBeNull()
            .view
            .performClick()
        idleMainLooper()
    }

    @Test
    fun `the app starts on the home page alone`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tabLabels.take(3) shouldBe listOf("Home", "History", "Statistics")
                activity.selectedLabel shouldBe "Home"
                activity.visiblePages shouldBe listOf("SUDOKU")
            }
        }

    @Test
    fun `a tap on a tab shows its page alone`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tap(MainTab.STATISTICS)
                activity.visiblePages shouldBe listOf("STATISTICS")

                activity.tap(MainTab.HISTORY)
                activity.visiblePages shouldBe listOf("HISTORY")

                activity.tap(MainTab.SUDOKU)
                activity.visiblePages shouldBe listOf("SUDOKU")
            }
        }

    @Test
    fun `a restored activity shows the page it had and keeps the toolbar small`() =
        launch { scenario ->
            scenario.onActivity { it.tap(MainTab.HISTORY) }

            scenario.recreate()
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.selectedLabel shouldBe "History"
                activity.visiblePages shouldBe listOf("HISTORY")
                activity.binding.drawerLayout.isExpanded
                    .shouldBeFalse()
            }
        }

    @Test
    fun `a saved state that names no page opens the home page`() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val activity = controller.setup(Bundle()).get()
            idleMainLooper()

            activity.selectedLabel shouldBe "Home"
            activity.visiblePages shouldBe listOf("SUDOKU")
        }
    }

    @Test
    fun `only the home page has the light behind it`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.binding.homeBackground.isVisible
                    .shouldBeTrue()
                activity.binding.homeBackground.clock shouldBe clock

                activity.tap(MainTab.HISTORY)
                activity.binding.homeBackground.isVisible
                    .shouldBeFalse()

                activity.tap(MainTab.SUDOKU)
                activity.binding.homeBackground.isVisible
                    .shouldBeTrue()
            }
        }

    @Test
    fun `one card holds the labels and the sliders of a new game`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                val card = activity.findViewById<ViewGroup>(R.id.gameOptions)

                card.descendants
                    .filterIsInstance<TextView>()
                    .map { it.text.toString() }
                    .toList() shouldBe
                    listOf("4×4", "9×9", "16×16", "Very easy", "Medium", "Expert")
                card.descendants.count { it is SeslSeekBar } shouldBe 2
                activity.findViewById<View>(R.id.newGameButton).topInWindow() shouldBeGreaterThan card.bottomInWindow()
            }
        }

    // region More

    private fun MainActivity.shouldStay(page: String) {
        selectedLabel shouldBe page
        shownGrids.size shouldBe 1
        visiblePages shouldBe listOf("HISTORY")
        binding.drawerLayout.isExpanded.shouldBeFalse()
    }

    @Test
    fun `a phone has four tabs and the entries behind the last one`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tabLabels shouldBe listOf("Home", "History", "Statistics", "More")
                activity.touchMore().titles.take(6) shouldBe
                    listOf("Strategies", "Achievements", "Leaderboards", "Settings", "About Sudoku", "About me")
            }
        }

    @Test
    fun `a touch on More keeps the page and its tab`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tap(MainTab.HISTORY)

                activity.touchMore()

                activity.shouldStay("History")
            }
        }

    private fun shouldOpenTheEntries(openMore: (View) -> Unit) =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tap(MainTab.HISTORY)

                openMore(activity.moreTab.view)
                idleMainLooper()

                activity.shouldStay("History")
            }
        }

    @Test
    fun `a click of TalkBack on More opens the same entries`() =
        shouldOpenTheEntries { it.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null) }

    @Test
    fun `the Enter key on More opens the same entries`() {
        // The window takes over the touch mode as it opens.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        shouldOpenTheEntries { more ->
            more.requestFocus() shouldBe true
            listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { more.dispatchKeyEvent(KeyEvent(it, KeyEvent.KEYCODE_ENTER)) }
        }
    }

    @Test
    fun `an available update puts a dot on About and More and keeps the page`() {
        mockkStatic(Context::onAppUpdateAvailable)
        val onUpdate = mutableListOf<() -> Unit>()
        every { any<Context>().onAppUpdateAvailable(any()) } answers { onUpdate += secondArg<() -> Unit>() }
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tap(MainTab.HISTORY)

                onUpdate.forEach { it() }
                idleMainLooper()

                (activity.binding.bottomTab.findMenuItem(R.id.about_app_dest) as SeslMenuItem).badgeText shouldBe ""
                (activity.binding.bottomTab.findMenuItem(R.id.settings_dest) as SeslMenuItem).badgeText shouldBe null
                activity.selectedLabel shouldBe "History"
                activity.visiblePages shouldBe listOf("HISTORY")
                activity.binding.drawerLayout.isExpanded
                    .shouldBeFalse()
            }
        }
    }

    // endregion

    // region tablet

    private val MainActivity.checkedRows: List<String>
        get() =
            listOf(R.id.sudoku_dest, R.id.history_dest, R.id.statistics_dest, R.id.settings_dest)
                .map { binding.navigationView.findMenuItem(it).shouldNotBeNull() }
                .filter { it.isChecked }
                .map { it.title.toString() }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `a tablet has no tab bar and its drawer selects the pages`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.binding.bottomTab.isVisible
                    .shouldBeFalse()
                activity.checkedRows shouldBe listOf("Home")

                activity.tapEntry(R.id.statistics_dest)
                idleMainLooper()

                activity.checkedRows shouldBe listOf("Statistics")
                activity.visiblePages shouldBe listOf("STATISTICS")
            }
        }

    @Test
    @Config(qualifiers = "sw600dp")
    fun `the settings row of the drawer never becomes the selected page`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.tapEntry(R.id.settings_dest)
                idleMainLooper()

                activity.checkedRows shouldBe listOf("Home")
            }
        }

    // endregion
}
