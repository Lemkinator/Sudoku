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
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.di.DefaultDispatcher
import de.lemke.commonutils.ui.utils.stateInViewModel
import de.lemke.sudoku.ui.board.BoardRender
import java.io.Serializable
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private const val KEY_STATE = "state"

/** A step of [page]: the first one tells what to look for, each of the others tells a scene. */
data class StrategyState(
    val page: StrategyPage,
    val stepIndex: Int = 0,
) : Serializable {
    val isFirst: Boolean get() = stepIndex == 0

    val isLast: Boolean get() = stepIndex == page.example.scenes.size

    val stepNumber: Int get() = stepIndex + 1

    val stepCount: Int get() = page.example.scenes.size + 1

    val text: Int get() = if (isFirst) page.texts.lookFor else page.example.scenes[sceneIndex].text

    /** The scene that the board shows. */
    val sceneIndex: Int get() = if (isFirst) page.example.searchSceneIndex else stepIndex - 1

    /** The next step, which can be the first one of the next page; null at the end of all. */
    fun forward(): StrategyState? = if (isLast) page.next?.let(::StrategyState) else copy(stepIndex = stepIndex + 1)

    /** The step before. A page leads back to the first step of the page before it. */
    fun back(): StrategyState? = if (isFirst) page.previous?.let(::StrategyState) else copy(stepIndex = stepIndex - 1)

    private companion object {
        private const val serialVersionUID: Long = 1
    }
}

/** The board of a [step] and the [cells] that it is about. */
data class StrategyBoard(
    val step: StrategyState,
    val render: BoardRender,
    val cells: List<Int>,
)

@HiltViewModel
class StrategyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    val state: StateFlow<StrategyState>
        field =
        savedStateHandle.getMutableStateFlow(
            KEY_STATE,
            StrategyState(savedStateHandle[StrategyActivity.KEY_PAGE] ?: StrategyPage.entries.first()),
        )

    /** The board of the [state], null until the engine has found the step of the first example. */
    val board: StateFlow<StrategyBoard?> =
        state
            .map { StrategyBoard(it, it.page.example.render(it.sceneIndex), it.page.example.cellsOf(it.sceneIndex)) }
            .flowOn(dispatcher)
            .stateInViewModel(viewModelScope, null)

    /** False at the end of the last page. */
    fun onNext(): Boolean = goTo(state.value.forward())

    fun onBack() {
        goTo(state.value.back())
    }

    private fun goTo(next: StrategyState?): Boolean {
        if (next == null) return false
        state.value = next
        return true
    }
}
