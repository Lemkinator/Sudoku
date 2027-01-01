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

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.Serializable
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

private const val KEY_STATE = "state"

data class StrategyState(
    val page: StrategyPage,
    private val sceneIndex: Int = 0,
) : Serializable {
    val scene: Scene get() = page.example.scenes[sceneIndex]

    val sceneNumber: Int get() = sceneIndex + 1

    val sceneCount: Int get() = page.example.scenes.size

    fun forward(): StrategyState = copy(sceneIndex = (sceneIndex + 1).coerceAtMost(sceneCount - 1))

    fun back(): StrategyState = copy(sceneIndex = (sceneIndex - 1).coerceAtLeast(0))

    private companion object {
        private const val serialVersionUID: Long = 1
    }
}

@HiltViewModel
class StrategyViewModel @Inject constructor(savedStateHandle: SavedStateHandle) : ViewModel() {
    val state: StateFlow<StrategyState>
        field =
        savedStateHandle.getMutableStateFlow(
            KEY_STATE,
            StrategyState(savedStateHandle[StrategyActivity.KEY_PAGE] ?: StrategyPage.entries.first()),
        )

    fun onNext() = state.update { it.forward() }

    fun onBack() = state.update { it.back() }

    fun onPageOpened(page: StrategyPage) {
        state.value = StrategyState(page)
    }
}
