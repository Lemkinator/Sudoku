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

package de.lemke.sudoku.engine

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.util.concurrent.CyclicBarrier
import kotlin.concurrent.thread

/** [exact] counts the puzzles of the seeds that must end with exactly [givens]; none may end below. */
private class Target(
    val boxRows: Int,
    val boxColumns: Int,
    val givens: Int,
    val seeds: Int,
    val exact: IntRange = seeds..seeds,
    val most: Int = givens,
)

private val TARGETS =
    listOf(10, 9, 7, 6).map { Target(2, 2, it, seeds = 1_000) } +
        Target(2, 2, 4, seeds = 1_000, exact = 600..800, most = 16) +
        listOf(24, 16).map { Target(2, 3, it, seeds = 500) } +
        Target(2, 3, 12, seeds = 500, exact = 495..500, most = 36) +
        listOf(50, 40, 35, 30).map { Target(3, 3, it, seeds = 1_000) } +
        Target(3, 3, 23, seeds = 1_000, exact = 150..300, most = 30) +
        listOf(196, 176, 156, 136, 116).map { Target(4, 4, it, seeds = 100) }

private fun Generated.puzzle() = solution.mapIndexed { cell, digit -> if (cell in givens) digit else 0 }

private fun assertSame(
    actual: Generated,
    expected: Generated,
) {
    actual.solution shouldBe expected.solution
    actual.givens shouldBe expected.givens
}

class GenerateTest : ShouldSpec() {
    private val engine = SudokuEngine()

    init {
        TARGETS.forEach { target ->
            val side = target.boxRows * target.boxColumns
            should("generate ${side}x$side puzzles with one solution and ${target.givens} givens wanted") {
                val rules = Rules.boxes(target.boxRows, target.boxColumns)
                val counts =
                    (0L until target.seeds).map { seed ->
                        val generated = engine.generate(rules, target.givens, seed)

                        withClue("seed $seed") { engine.solve(rules, generated.puzzle()) shouldBe Solutions.Unique(generated.solution) }
                        generated.givens.size
                    }

                counts.min() shouldBe target.givens
                counts.max() shouldBeInRange target.givens..target.most
                counts.count { it == target.givens } shouldBeInRange target.exact
            }
        }

        should("have only the generated solution of a 9x9 puzzle for a naive solver") {
            val rules = Rules.boxes(3, 3)
            val naive = NaiveSolver(3, 3)

            (0L until 50L).forEach { seed ->
                val generated = engine.generate(rules, 30, seed)

                withClue("seed $seed") { naive.solutions(generated.puzzle(), stopAt = 2) shouldBe listOf(generated.solution) }
            }
        }

        should("give the same puzzle for the same seed and another board for another one") {
            val rules = Rules.boxes(3, 3)

            assertSame(engine.generate(rules, 30, seed = 1), engine.generate(rules, 30, seed = 1))
            engine.generate(rules, 30, seed = 1).solution shouldNotBe engine.generate(rules, 30, seed = 2).solution
        }

        should("keep every clue when no check may search") {
            val generated = SudokuEngine(Limits(checkNodes = 0)).generate(Rules.boxes(3, 3), 23, seed = 1)

            generated.givens shouldContainExactly (0 until 81).toList()
        }

        should("end the pass once the checks of a puzzle have spent their nodes") {
            val rules = Rules.boxes(3, 3)
            val board = BoardFactory(Limits()).create(rules, SplitMix64(1)) {}

            val removal = ClueRemoval(rules, Limits(puzzleNodes = 10)).remove(board, 23, SplitMix64(1)) {}

            removal.nodes shouldBe 10
            removal.givens.size shouldBe 71
        }

        should("give a check only the nodes that the puzzle has left") {
            val rules = Rules.boxes(3, 3)
            val board = BoardFactory(Limits()).create(rules, SplitMix64(1)) {}

            val removal = ClueRemoval(rules, Limits(puzzleNodes = 52)).remove(board, 23, SplitMix64(1)) {}

            removal.nodes shouldBe 52
        }

        should("return the full board when every cell is wanted") {
            val generated = engine.generate(Rules.boxes(3, 3), 81, seed = 1)

            generated.givens shouldContainExactly (0 until 81).toList()
        }

        should("reject a number of givens that the board cannot have") {
            val rules = Rules.boxes(3, 3)

            shouldThrow<IllegalArgumentException> { engine.generate(rules, -1, seed = 1) }
            shouldThrow<IllegalArgumentException> { engine.generate(rules, 82, seed = 1) }
        }

        should("pass on what the cancel check throws and check no further") {
            val rules = Rules.boxes(4, 4)
            var total = 0
            engine.generate(rules, 116, seed = 1) { total++ }

            listOf(1, total / 2, total).forEach { cancelAt ->
                val cancellation = IllegalStateException("cancelled")
                var calls = 0

                val thrown =
                    shouldThrow<IllegalStateException> {
                        engine.generate(rules, 116, seed = 1) { if (++calls == cancelAt) throw cancellation }
                    }

                thrown shouldBeSameInstanceAs cancellation
                calls shouldBe cancelAt
            }
        }

        should("generate the same puzzles on two threads of one engine as one after the other") {
            val rules = Rules.boxes(3, 3)
            val seeds = listOf(0L until 50L, 50L until 100L)
            val start = CyclicBarrier(seeds.size)
            val results = seeds.map { mutableListOf<Generated>() }

            seeds
                .mapIndexed { index, range ->
                    thread {
                        start.await()
                        range.forEach { results[index] += engine.generate(rules, 23, it) }
                    }
                }.forEach { it.join() }

            results.flatten().zip(seeds.flatten()).forEach { (generated, seed) ->
                assertSame(generated, engine.generate(rules, 23, seed))
            }
            results.map { it.size } shouldBe listOf(50, 50)
        }
    }
}
