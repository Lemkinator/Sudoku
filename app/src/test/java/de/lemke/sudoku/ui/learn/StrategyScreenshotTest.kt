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
import de.lemke.sudoku.ui.showNavigationBar
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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

    @Before
    fun setup() {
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
        scene: Int = 2,
    ) {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), StrategyActivity::class.java)
                .putExtra(StrategyActivity.KEY_PAGE, page)
        ActivityScenario.launch<StrategyActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                repeat(scene) {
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
    fun strategy_links() = capturePage("strategy_links", StrategyPage.LINKS, scene = 3)

    @Test
    fun strategy_rectangle() = capturePage("strategy_rectangle", StrategyPage.UNIQUE_RECTANGLE_1)

    @Test
    @Config(qualifiers = "+de")
    fun strategy_names_de() {
        ActivityScenario.launch(StrategyNamesActivity::class.java).use {
            onView(isRoot()).captureRoboImage("src/test/screenshots/strategy_names_de.png")
        }
    }
}
