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

package de.lemke.sudoku.ui.learn

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.ui.showNavigationBar
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StrategyScreenshotTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: UserSettings

    @Before
    fun setup() {
        hiltRule.inject()
        settings.animationsEnabled = false
        ApplicationProvider.getApplicationContext<HiltTestApplication>().startColorOnPrimaryCheck()
    }

    private fun captureList(name: String) {
        ActivityScenario.launch(StrategiesActivity::class.java).use {
            onView(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    private fun capturePage(
        name: String,
        page: StrategyPage = StrategyPage.POINTING,
        step: Int = 3,
    ) {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), StrategyActivity::class.java)
                .putExtra(StrategyActivity.KEY_PAGE, page)
        ActivityScenario.launch<StrategyActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                repeat(step) {
                    activity.binding.navigation.nextButton
                        .performClick()
                }
                activity.showNavigationBar()
            }
            onView(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun strategies_default() = captureList("strategies_default")

    @Test
    @Config(qualifiers = "+night")
    fun strategies_dark() = captureList("strategies_dark")

    @Test
    @Config(qualifiers = "+de")
    fun strategies_de() = captureList("strategies_de")

    @Test
    fun strategy_pointing() = capturePage("strategy_pointing")

    @Test
    @Config(qualifiers = "+night")
    fun strategy_pointing_dark() = capturePage("strategy_pointing_dark")

    @Test
    @Config(qualifiers = "+land")
    fun strategy_pointing_landscape() = capturePage("strategy_pointing_landscape")

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xlarge-port-mdpi")
    fun strategy_pointing_tablet() = capturePage("strategy_pointing_tablet")

    @Test
    fun strategy_coloring() = capturePage("strategy_coloring", StrategyPage.SIMPLE_COLORING)

    @Test
    fun strategy_links() = capturePage("strategy_links", StrategyPage.LINKS, step = 4)

    @Test
    fun strategy_rectangle() = capturePage("strategy_rectangle", StrategyPage.UNIQUE_RECTANGLE_1)

    @Test
    fun strategy_first_step() = capturePage("strategy_first_step", StrategyPage.UNIQUE_RECTANGLE_1, step = 0)

    @Test
    @Config(qualifiers = "+de-night")
    fun strategy_first_step_de_dark() = capturePage("strategy_first_step_de_dark", step = 0)

    @Test
    fun strategy_last_step() = capturePage("strategy_last_step", step = 4)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xlarge-land-mdpi")
    fun strategy_last_step_tablet_landscape() = capturePage("strategy_last_step_tablet_landscape", step = 4)

    @Test
    fun strategy_first_step_large_font() {
        RuntimeEnvironment.setFontScale(2f)
        capturePage("strategy_first_step_large_font", step = 0)
    }

    @Test
    @Config(qualifiers = "+de")
    fun strategy_names_de() {
        ActivityScenario.launch(StrategyNamesActivity::class.java).use {
            onView(isRoot()).captureRoboImage("src/test/screenshots/strategy_names_de.png")
        }
    }
}
