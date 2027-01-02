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
import android.os.Looper
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.sudoku.data.UserSettings
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import java.time.Duration
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HowToPlayMarksTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: UserSettings

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
    }

    private fun launch(block: (ActivityScenario<HowToPlayActivity>) -> Unit) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), HowToPlayActivity::class.java)
        ActivityScenario.launch<HowToPlayActivity>(intent).use(block)
    }

    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun HowToPlayActivity.marksMove(): Boolean {
        pass(1000)
        val before = binding.board.drawToBitmap()
        pass(500)
        return !binding.board.drawToBitmap().sameAs(before)
    }

    @Test
    fun `the cell of a task breathes, and no cell does in the free task`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.marksMove().shouldBeTrue()
                activity.solveToNotes()
                activity.marksMove().shouldBeTrue()
                activity.binding.controls.noteButton
                    .performClick()
                activity.enter(15, 1)
                activity.enter(15, 2)
                activity.binding.controls.noteButton
                    .performClick()
                activity.enter(11, 2)
                activity.marksMove().shouldBeFalse()
            }
        }

    @Test
    fun `a wrong number lets a paused cell breathe again`() =
        launch { scenario ->
            scenario.onActivity { activity ->
                activity.marksMove().shouldBeTrue()
                activity.binding.board.marksMove = false
                activity.binding.board.marksMove = true
                activity.marksMove().shouldBeFalse()

                activity.enter(2, 3)

                activity.marksMove().shouldBeTrue()
            }
        }

    @Test
    fun `the marks stand still on a recreated screen`() =
        launch { scenario ->
            scenario.recreate()

            scenario.onActivity { it.marksMove().shouldBeFalse() }
        }

    @Test
    fun `the marks stand still without animations`() {
        settings.animationsEnabled = false
        launch { scenario -> scenario.onActivity { it.marksMove().shouldBeFalse() } }
    }
}
