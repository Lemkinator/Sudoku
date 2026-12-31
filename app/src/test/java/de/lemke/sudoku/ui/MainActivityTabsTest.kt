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
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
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
}
