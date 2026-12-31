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
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.testSudoku
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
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
class MainActivityScreenshotTest {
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
        // MainActivity talks to PlayGames on launch; the SDK is normally auto-initialized by its
        // manifest-merged ContentProvider, which Robolectric does not run under HiltTestApplication.
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    private fun captureMainScreenshot(
        fileName: String,
        tab: MainTab? = null,
    ) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            if (tab != null) scenario.onActivity { it.selectTab(tab) }
            idleMainLooper()
            onView(isRoot()).captureRoboImage(fileName)
        }
    }

    @Test
    fun mainActivity_default() {
        captureMainScreenshot("src/test/screenshots/main_default.png")
    }

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_default_dark() {
        captureMainScreenshot("src/test/screenshots/main_default_dark.png")
    }

    @Test
    fun mainActivity_history() {
        captureMainScreenshot("src/test/screenshots/main_history.png", tab = MainTab.HISTORY)
    }

    @Test
    fun mainActivity_history_withSudokus() {
        runBlocking {
            saveSudoku(testSudoku(created = LocalDateTime.of(2024, 3, 15, 10, 30)))
            saveSudoku(testSudoku(created = LocalDateTime.of(2024, 2, 10, 9, 0)))
        }
        captureMainScreenshot("src/test/screenshots/main_history_sudokus.png", tab = MainTab.HISTORY)
    }

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_history_dark() {
        captureMainScreenshot("src/test/screenshots/main_history_dark.png", tab = MainTab.HISTORY)
    }

    @Test
    fun mainActivity_statistics() {
        captureMainScreenshot("src/test/screenshots/main_statistics.png", tab = MainTab.STATISTICS)
    }

    @Test
    @Config(qualifiers = "+night")
    fun mainActivity_statistics_dark() {
        captureMainScreenshot("src/test/screenshots/main_statistics_dark.png", tab = MainTab.STATISTICS)
    }
}
