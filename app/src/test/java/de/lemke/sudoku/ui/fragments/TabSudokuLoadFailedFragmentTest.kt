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

import android.database.sqlite.SQLiteException
import android.view.View
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.R
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.data.database.SudokusRepository
import de.lemke.sudoku.di.SudokusRepositoryModule
import de.lemke.sudoku.ui.MainActivity
import io.kotest.matchers.shouldBe
import javax.inject.Inject
import kotlinx.coroutines.flow.onStart
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UninstallModules(SudokusRepositoryModule::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class TabSudokuLoadFailedFragmentTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @BindValue
    @JvmField
    val repository: SudokusRepository =
        FakeSudokusRepository().apply {
            observedRecentlyUpdatedNormal = { it.onStart { throw SQLiteException("no such table: game") } }
        }

    @Inject
    lateinit var settings: SettingsRepository

    @Before
    fun setup() {
        hiltRule.inject()
        settings.bypassOobe()
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `a failed load draws the layout defaults`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity ->
                val visible = listOf(R.id.newGameRow, R.id.levelsRow, R.id.newGameButton, R.id.levelsButton, R.id.dailyButton)
                visible.map { activity.findViewById<View>(it).isVisible } shouldBe listOf(true, true, true, true, true)
                val hidden = listOf(R.id.continueGameButton, R.id.dailyAvailableButton)
                hidden.map { activity.findViewById<View>(it).isVisible } shouldBe listOf(false, false)
            }
        }
    }

    @Test
    fun `a rotation keeps the layout defaults after a failed load`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()

            scenario.recreate()
            idleMainLooper()

            scenario.onActivity { activity ->
                val visible = listOf(R.id.newGameRow, R.id.levelsRow, R.id.newGameButton, R.id.levelsButton, R.id.dailyButton)
                visible.map { activity.findViewById<View>(it).isVisible } shouldBe listOf(true, true, true, true, true)
                val hidden = listOf(R.id.continueGameButton, R.id.dailyAvailableButton)
                hidden.map { activity.findViewById<View>(it).isVisible } shouldBe listOf(false, false)
            }
        }
    }
}
