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

package de.lemke.sudoku.data

import android.app.Application
import android.content.SharedPreferences
import de.lemke.commonutils.data.assertDelegatedKeys
import de.lemke.commonutils.freshTestPreferences
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pins Sudoku's own settings invariants (defaults, clamping, sanitizing) against the real [UserSettings]. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class UserSettingsTest {
    private lateinit var prefs: SharedPreferences
    private lateinit var settings: UserSettings
    private val settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())

    private fun reload() = UserSettings(prefs, settingsScope)

    @Before
    fun setUp() {
        prefs = freshTestPreferences()
        settings = reload()
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
    }

    @Test
    fun `defaults on fresh store`() {
        settings.difficultySliderValue shouldBe 2
        settings.newGameSize shouldBe SudokuSize.NINE
        settings.keepScreenOn.shouldBeTrue()
        settings.animationsEnabled.shouldBeTrue()
        settings.highlightRegional.shouldBeTrue()
        settings.highlightNumber.shouldBeTrue()
        settings.errorLimit shouldBe 3
        settings.dailyShowUncompleted.shouldBeTrue()
        settings.dailySudokuNotificationEnabled.shouldBeTrue()
        settings.dailySudokuNotificationHour shouldBe 9
        settings.dailySudokuNotificationMinute shouldBe 0
        settings.levelSize shouldBe SudokuSize.NINE
    }

    @Test
    fun `difficultySliderValue round-trips a value within range`() {
        settings.difficultySliderValue = Difficulty.max
        reload().difficultySliderValue shouldBe Difficulty.max
    }

    @Test
    fun `difficultySliderValue clamps to 0 when written below range`() {
        settings.difficultySliderValue = -1
        settings.difficultySliderValue shouldBe 0
    }

    @Test
    fun `difficultySliderValue clamps to Difficulty max when written above range`() {
        settings.difficultySliderValue = Difficulty.max + 1
        settings.difficultySliderValue shouldBe Difficulty.max
    }

    @Test
    fun `difficultySliderValue persists the clamped value rather than the raw write`() {
        settings.difficultySliderValue = Difficulty.max + 500
        prefs.getInt("difficultySliderValue", -1) shouldBe Difficulty.max
    }

    @Test
    fun `difficultySliderValue is always clamped into 0 until Difficulty max for any written value`() {
        runBlocking {
            checkAll(Arb.int()) { value ->
                settings.difficultySliderValue = value
                settings.difficultySliderValue.shouldBeInRange(0..Difficulty.max)
            }
        }
    }

    @Test
    fun `newGameSize persists as the value of the size`() {
        settings.newGameSize = SudokuSize.SIXTEEN
        prefs.getInt("newGameSize", -1) shouldBe 16
        reload().newGameSize shouldBe SudokuSize.SIXTEEN
    }

    @Test
    fun `newGameSize falls back to 9x9 for a stored value without a size`() {
        prefs.edit().putInt("newGameSize", 5).apply()
        reload().newGameSize shouldBe SudokuSize.NINE
    }

    @Test
    fun `levelSize persists as the value of the size`() {
        settings.levelSize = SudokuSize.SIXTEEN
        prefs.getInt("levelSize", -1) shouldBe 16
        reload().levelSize shouldBe SudokuSize.SIXTEEN
    }

    @Test
    fun `levelSize falls back to 9x9 for a stored value without a size`() {
        prefs.edit().putInt("levelSize", 5).apply()
        reload().levelSize shouldBe SudokuSize.NINE
    }

    @Test
    fun `keepScreenOn round-trips false`() {
        settings.keepScreenOn = false
        reload().keepScreenOn.shouldBeFalse()
    }

    @Test
    fun `errorLimit round-trips a value`() {
        settings.errorLimit = 7
        reload().errorLimit shouldBe 7
    }

    @Test
    fun `errorLimit clamps to 0 when written below range`() {
        settings.errorLimit = -1
        settings.errorLimit shouldBe 0
    }

    @Test
    fun `errorLimit persists as its string wire format`() {
        settings.errorLimit = 5
        prefs.getString("errorLimit", null) shouldBe "5"
    }

    @Test
    fun `errorLimit falls back to 0 on malformed stored string`() {
        prefs.edit().putString("errorLimit", "not-a-number").apply()
        reload().errorLimit shouldBe 0
    }

    @Test
    fun `errorLimit is always at least 0 for any written value`() {
        runBlocking {
            checkAll(Arb.int()) { value ->
                settings.errorLimit = value
                settings.errorLimit.shouldBeGreaterThanOrEqual(0)
            }
        }
    }

    @Test
    fun `dailySudokuNotificationHour round-trips`() {
        settings.dailySudokuNotificationHour = 21
        reload().dailySudokuNotificationHour shouldBe 21
    }

    @Test
    fun `dailyShowUncompletedFlow reflects current value`() {
        settings.dailyShowUncompleted = false
        settings.dailyShowUncompletedFlow.value.shouldBeFalse()
    }

    @Test
    fun `errorLimitFlow reflects current value`() {
        settings.errorLimit = 9
        settings.errorLimitFlow.value shouldBe 9
    }

    @Test
    fun `delegated keys are pinned`() {
        assertDelegatedKeys(
            UserSettings::class.java,
            setOf(
                "difficultySliderValue",
                "newGameSize",
                "keepScreenOn",
                "animationsEnabled",
                "highlightRegional",
                "highlightNumber",
                "errorLimit",
                "dailyShowUncompleted",
                "dailySudokuNotificationEnabled",
                "dailySudokuNotificationHour",
                "dailySudokuNotificationMinute",
                "levelSize",
            ),
        )
    }
}
