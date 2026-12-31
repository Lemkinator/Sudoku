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

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.ui.showNavigationBar
import javax.inject.Inject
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
class HowToPlayActivityScreenshotTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: UserSettings

    @Before
    fun setup() {
        hiltRule.inject()
        ApplicationProvider.getApplicationContext<HiltTestApplication>().startColorOnPrimaryCheck()
        settings.bypassOobe()
        settings.animationsEnabled = false
    }

    private fun capture(
        name: String,
        prepare: (HowToPlayActivity) -> Unit = {},
    ) {
        ActivityScenario.launch(HowToPlayActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                prepare(activity)
                activity.showNavigationBar()
            }
            onView(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun howToPlay_default() = capture("how_to_play_default")

    @Test
    @Config(qualifiers = "+night")
    fun howToPlay_default_dark() = capture("how_to_play_default_dark")

    @Test
    @Config(qualifiers = "+land")
    fun howToPlay_landscape() = capture("how_to_play_landscape")

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xlarge-port-mdpi")
    fun howToPlay_tablet() = capture("how_to_play_tablet")

    @Test
    fun howToPlay_end() = capture("how_to_play_end") { it.solveLesson() }
}
