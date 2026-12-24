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

package de.lemke.sudoku.domain

import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Rules
import de.lemke.sudoku.engine.SudokuEngine
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class EnginePuzzleGenerator internal constructor(
    private val nextSeed: () -> Long,
) : PuzzleGenerator {
    @Inject constructor() : this({ Random.nextLong() })

    private val engine = SudokuEngine()

    override suspend fun generate(
        size: SudokuSize,
        difficulty: Difficulty,
    ): Board {
        val context = currentCoroutineContext()
        val rules = Rules.boxes(size.blockSize, size.blockSize)
        val wantedGivens = size.cellCount - difficulty.numbersToRemove(size)
        val generated = engine.generate(rules, wantedGivens, nextSeed()) { context.ensureActive() }
        return Board.of(size, generated.solution, generated.givens)
    }
}
