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

import android.app.Application
import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import de.lemke.sudoku.ui.game.BoardInput
import de.lemke.sudoku.ui.game.Selection
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class IntroViewModelSavedStateTest {
    /** The saved state of [savedStateHandle] after a round trip through a parcel, as the system restores it after process death. */
    private fun restoredHandle(savedStateHandle: SavedStateHandle): SavedStateHandle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(savedStateHandle.savedStateProvider().saveState())
            parcel.setDataPosition(0)
            val savedState: Bundle = requireNotNull(parcel.readBundle(IntroViewModel::class.java.classLoader))
            return SavedStateHandle.createHandle(savedState, null)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun `every selection and the entered numbers of the lesson state survive a parcel`() {
        listOf(Selection.Cell(4), Selection.Digit(2), Selection.Delete, Selection.Hint).forEach { selection ->
            val state = IntroState(IntroStep.TOOLS, BoardInput(selection, notesMode = true), mapOf(4 to 5, 24 to 3))
            val savedStateHandle = SavedStateHandle().also { it["state"] = state }

            restoredHandle(savedStateHandle).get<IntroState>("state") shouldBe state
        }
    }
}
