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
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

private class Table(
    val boxRows: Int,
    val boxColumns: Int,
    val levels: List<Level>,
    val seeds: Int,
)

private val TABLES = listOf(Table(2, 2, LEVELS_4X4, 200), Table(3, 3, LEVELS_9X9, 200), Table(4, 4, LEVELS_16X16, 20))

private const val EXPERT = 4
private const val HARD = 3
private const val MEDIUM = 2

private fun Level.withoutEffort() =
    Level(givens = givens, mostGivens = mostGivens, easiest = easiest, hardest = hardest, leastEffort = 0.0, mostEffort = 0.0)

class LevelsTest : ShouldSpec() {
    init {
        val engine = SudokuEngine()
        val oneTry = SudokuEngine(Limits(tries = 1))
        val nine = Rules.boxes(3, 3)

        fun rating(puzzle: LeveledPuzzle) = rate(nine, puzzle.puzzle.puzzleDigits()).shouldNotBeNull()

        TABLES.forEach { table ->
            val side = table.boxRows * table.boxColumns

            should("hold five ${side}x$side levels that leave no rating without a level") {
                table.levels.size shouldBe 5
                table.levels.first().easiest shouldBe Technique.FULL_HOUSE
                table.levels.zipWithNext().forEach { (lower, upper) ->
                    upper.easiest.ordinal shouldBeLessThanOrEqual lower.hardest.ordinal + 1
                }
            }

            table.levels.forEachIndexed { wanted, level ->
                should("generate ${side}x$side puzzles of level $wanted within its givens, steps and effort") {
                    val rules = Rules.boxes(table.boxRows, table.boxColumns)

                    (0L until table.seeds).forEach { seed ->
                        withClue("seed $seed") {
                            val leveled = engine.generate(rules, table.levels, wanted, seed)
                            val puzzle = leveled.puzzle.puzzleDigits()
                            val rating = rate(rules, puzzle).shouldNotBeNull()

                            leveled.level shouldBe wanted
                            engine.solve(rules, puzzle) shouldBe Solutions.Unique(leveled.puzzle.solution)
                            leveled.puzzle.givens.size shouldBeInRange level.givens..level.mostGivens
                            (rating.hardest in level.easiest..level.hardest) shouldBe true
                            (rating.effort in level.leastEffort..level.mostEffort) shouldBe true
                        }
                    }
                }
            }
        }

        should("return the first try when its step and effort fit") {
            val expert = oneTry.generate(nine, LEVELS_9X9, EXPERT, seed = 1)
            val golden = GOLDEN.single { it.boxRows == 3 && it.seed == 1L }

            expert.level shouldBe EXPERT
            expert.puzzle.puzzleDigits() shouldBe golden.puzzle.map { it.digitToInt() }
        }

        should("give a puzzle whose step is too easy the level of that step") {
            val expert = oneTry.generate(nine, LEVELS_9X9, EXPERT, seed = 2)

            rating(expert).hardest shouldBe Technique.LINE_SINGLE
            expert.level shouldBe MEDIUM
        }

        should("keep Hard for a naked single and give Medium for a line single") {
            val hit = oneTry.generate(nine, LEVELS_9X9, HARD, seed = 6)
            val miss = oneTry.generate(nine, LEVELS_9X9, HARD, seed = 4)

            rating(hit).hardest shouldBe Technique.NAKED_SINGLE
            rating(hit).effort shouldBe (51.2 plusOrMinus 0.01)
            hit.level shouldBe HARD
            rating(miss).hardest shouldBe Technique.LINE_SINGLE
            miss.level shouldBe MEDIUM
        }

        should("keep Medium for a line single and give Easy for a box single") {
            val hit = oneTry.generate(nine, LEVELS_9X9, MEDIUM, seed = 4)
            val miss = oneTry.generate(nine, LEVELS_9X9, MEDIUM, seed = 1)

            rating(hit).hardest shouldBe Technique.LINE_SINGLE
            rating(hit).effort shouldBe (37.76 plusOrMinus 0.01)
            hit.level shouldBe MEDIUM
            rating(miss).hardest shouldBe Technique.BOX_SINGLE
            miss.level shouldBe 1
        }

        should("fail when no try needs only known steps") {
            shouldThrow<IllegalStateException> { oneTry.generate(Rules.boxes(4, 4), LEVELS_16X16, EXPERT, seed = 3) }
        }

        should("fail when every try keeps more givens than the level allows") {
            shouldThrow<IllegalStateException> { oneTry.generate(Rules.boxes(2, 2), LEVELS_4X4, EXPERT, seed = 1) }
        }

        should("keep the wanted level for the right step with an effort outside of it") {
            val levels = LEVELS_9X9.dropLast(1) + LEVELS_9X9.last().withoutEffort()

            val expert = oneTry.generate(nine, levels, EXPERT, seed = 1)

            expert.level shouldBe EXPERT
        }

        should("return the harder of two tries that both miss") {
            val levels = LEVELS_9X9.dropLast(1) + LEVELS_9X9.last().withoutEffort()
            val twoTries = SudokuEngine(Limits(tries = 2))
            val winners =
                (0L until 30L).mapNotNull { seed ->
                    val tries = listOf(seed, SplitMix64(seed).next()).map { engine.generate(nine, 23, it) }
                    val steps =
                        tries.map { generated ->
                            val rated = rate(nine, generated.puzzleDigits(), Technique.XY_CHAIN)
                            rated?.hardest.takeIf { generated.givens.size <= LEVELS_9X9.last().mostGivens }
                        }
                    if (steps.any { it == null }) return@mapNotNull null
                    val harder = if (checkNotNull(steps[1]) > checkNotNull(steps[0])) 1 else 0

                    withClue("seed $seed") {
                        twoTries.generate(nine, levels, EXPERT, seed).puzzle.givens shouldBe tries[harder].givens
                    }
                    harder
                }

            winners shouldContainAll listOf(0, 1)
        }

        should("give the same puzzle for the same seed") {
            val first = engine.generate(nine, LEVELS_9X9, EXPERT, seed = 2)
            val second = engine.generate(nine, LEVELS_9X9, EXPERT, seed = 2)

            second.puzzle.givens shouldBe first.puzzle.givens
            second.puzzle.solution shouldBe first.puzzle.solution
        }

        should("refuse a wanted level that the table lacks") {
            listOf(-1, 5).forEach { wanted ->
                shouldThrow<IllegalArgumentException> { engine.generate(nine, LEVELS_9X9, wanted, seed = 1) }
            }
        }

        should("pass on what the cancel check of a leveled puzzle throws and check no further") {
            var total = 0
            engine.generate(nine, LEVELS_9X9, EXPERT, seed = 2) { total++ }

            listOf(1, total / 2, total).forEach { cancelAt ->
                val cancellation = IllegalStateException("cancelled")
                var calls = 0

                val thrown =
                    shouldThrow<IllegalStateException> {
                        engine.generate(nine, LEVELS_9X9, EXPERT, seed = 2) { if (++calls == cancelAt) throw cancellation }
                    }

                thrown shouldBeSameInstanceAs cancellation
                calls shouldBe cancelAt
            }
        }
    }
}
