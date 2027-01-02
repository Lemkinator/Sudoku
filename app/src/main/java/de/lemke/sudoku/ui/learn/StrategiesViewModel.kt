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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.di.DefaultDispatcher
import de.lemke.commonutils.ui.utils.stateInViewModel
import de.lemke.sudoku.ui.board.BoardMarks
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

@HiltViewModel
class StrategiesViewModel @Inject constructor(
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ViewModel() {
    /** The pattern of each page, empty until the engine has found the steps of all examples. */
    val patterns: StateFlow<Map<StrategyPage, BoardMarks>> =
        flow { emit(StrategyPage.entries.associateWith { it.example.pattern }) }
            .flowOn(dispatcher)
            .stateInViewModel(viewModelScope, emptyMap())
}
