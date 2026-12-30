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
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Rules
import de.lemke.sudoku.engine.Solutions
import de.lemke.sudoku.engine.SudokuEngine
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** [exact] is false where one removal pass can end above the wanted givens. */
private class Expected(
    val size: SudokuSize,
    val difficulty: Difficulty,
    val givens: Int,
    val mostGivens: Int = givens,
)

private val EXPECTED =
    listOf(
        Expected(SudokuSize.FOUR, Difficulty.VERY_EASY, 10),
        Expected(SudokuSize.FOUR, Difficulty.EASY, 9),
        Expected(SudokuSize.FOUR, Difficulty.MEDIUM, 7),
        Expected(SudokuSize.FOUR, Difficulty.HARD, 6),
        Expected(SudokuSize.FOUR, Difficulty.EXPERT, 4),
        Expected(SudokuSize.NINE, Difficulty.VERY_EASY, 50),
        Expected(SudokuSize.NINE, Difficulty.EASY, 40),
        Expected(SudokuSize.NINE, Difficulty.MEDIUM, 35),
        Expected(SudokuSize.NINE, Difficulty.HARD, 30),
        Expected(SudokuSize.NINE, Difficulty.EXPERT, 23, mostGivens = 27),
        Expected(SudokuSize.SIXTEEN, Difficulty.VERY_EASY, 196),
        Expected(SudokuSize.SIXTEEN, Difficulty.EASY, 176),
        Expected(SudokuSize.SIXTEEN, Difficulty.MEDIUM, 156),
        Expected(SudokuSize.SIXTEEN, Difficulty.HARD, 136),
        Expected(SudokuSize.SIXTEEN, Difficulty.EXPERT, 116),
    )

private fun Board.givenCells() = cells.indices.filter { cells[it].origin == CellOrigin.GIVEN }

private fun Board.puzzle() = cells.map { it.value ?: 0 }

class EnginePuzzleGeneratorTest : ShouldSpec(
    {
        EXPECTED.forEach { expected ->
            val name = "${expected.size.value}x${expected.size.value} ${expected.difficulty}"
            should("make a $name puzzle with one solution and ${expected.givens} givens wanted") {
                val puzzle = EnginePuzzleGenerator { 1L }.generate(expected.size, expected.difficulty, GameMode.Normal)
                val board = puzzle.board

                val rules = Rules.boxes(expected.size.blockSize, expected.size.blockSize)
                puzzle.difficulty shouldBe expected.difficulty
                board.size shouldBe expected.size
                SudokuEngine().solve(rules, board.puzzle()) shouldBe Solutions.Unique(board.cells.map { it.solution })
                board.cells.filter { it.origin == CellOrigin.PLAYER }.forEach { it.value shouldBe null }
                board.givenCells().size shouldBeInRange expected.givens..expected.mostGivens
            }
        }

        should("make the same board for the same seed and another one for another seed") {
            val seeds = mutableListOf(1L, 1L, 2L)
            val generator = EnginePuzzleGenerator { seeds.removeAt(0) }

            val boards = List(3) { generator.generate(SudokuSize.NINE, Difficulty.HARD, GameMode.Normal) }

            boards[1] shouldBe boards[0]
            boards[2] shouldNotBe boards[0]
        }

        should("make another board on each call without a given seed") {
            val generator = EnginePuzzleGenerator()

            val first = generator.generate(SudokuSize.NINE, Difficulty.HARD, GameMode.Normal)

            generator.generate(SudokuSize.NINE, Difficulty.HARD, GameMode.Normal) shouldNotBe first
        }

        should("make no board for a cancelled caller") {
            var result: Result<Puzzle>? = null

            launch {
                cancel()
                result = runCatching { EnginePuzzleGenerator { 1L }.generate(SudokuSize.NINE, Difficulty.EXPERT, GameMode.Normal) }
            }.join()

            withClue("result $result") { result.shouldNotBeNull().exceptionOrNull().shouldBeInstanceOf<CancellationException>() }
        }

        should("stop when the caller is cancelled during the generation") {
            lateinit var job: Job
            var result: Result<Puzzle>? = null
            val generator =
                EnginePuzzleGenerator {
                    job.cancel()
                    1L
                }
            job =
                launch(start = CoroutineStart.LAZY) {
                    result = runCatching { generator.generate(SudokuSize.SIXTEEN, Difficulty.EXPERT, GameMode.Normal) }
                }

            job.join()

            withClue("result $result") { result.shouldNotBeNull().exceptionOrNull().shouldBeInstanceOf<CancellationException>() }
        }
    },
)
