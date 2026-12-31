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

import android.app.Application
import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.ObserveStatisticsUseCase
import de.lemke.sudoku.ui.statistics.ChartId
import io.kotest.matchers.shouldBe
import java.time.Clock
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TabStatisticsViewModelSavedStateTest {
    private val settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
    private val userSettings = UserSettings(FakeSharedPreferences(), settingsScope)

    private fun viewModel(savedStateHandle: SavedStateHandle) =
        TabStatisticsViewModel(
            ObserveStatisticsUseCase(
                FakeSudokusRepository(),
                userSettings,
                GameTime(Clock.systemUTC(), Clock.systemUTC(), TimeSource.Monotonic),
                UnconfinedTestDispatcher(),
            ),
            savedStateHandle,
        )

    /** The saved state of [savedStateHandle] after a round trip through a parcel, as the system restores it after process death. */
    private fun restoredHandle(savedStateHandle: SavedStateHandle): SavedStateHandle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(savedStateHandle.savedStateProvider().saveState())
            parcel.setDataPosition(0)
            val savedState: Bundle = requireNotNull(parcel.readBundle(TabStatisticsViewModel::class.java.classLoader))
            return SavedStateHandle.createHandle(savedState, null)
        } finally {
            parcel.recycle()
        }
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
    }

    @Test
    fun `the grown charts survive process death, also those added after a restore`() {
        val first = SavedStateHandle()
        viewModel(first).grownCharts += ChartId(card = 2, index = 0)

        val second = restoredHandle(first)
        viewModel(second).grownCharts += ChartId(card = 10, index = 1)

        viewModel(restoredHandle(second)).grownCharts shouldBe setOf(ChartId(card = 2, index = 0), ChartId(card = 10, index = 1))
    }
}
