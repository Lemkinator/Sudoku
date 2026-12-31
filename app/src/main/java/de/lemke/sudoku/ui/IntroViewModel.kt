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

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.sudoku.ui.game.InputTap
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

private const val KEY_STATE = "intro_state"

@HiltViewModel
class IntroViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val openedFromSettings: Boolean = savedStateHandle[IntroActivity.KEY_OPENED_FROM_SETTINGS] ?: false

    val state: StateFlow<IntroState>
        field = savedStateHandle.getMutableStateFlow(KEY_STATE, IntroState())

    fun onNext() = state.update { it.next() }

    fun onTap(tap: InputTap) = state.update { it.tap(tap) }

    fun onNotesToggled() = state.update { it.toggleNotes() }

    fun onErased(index: Int) = state.update { it.erase(index) }
}
