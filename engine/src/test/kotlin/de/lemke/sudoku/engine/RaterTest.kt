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
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

/** The hardest step of each example puzzle from its givens, where it differs from the step the example shows. */
private val HARDEST_OF_PUZZLE =
    mapOf(
        "1" to Technique.LINE_SINGLE,
        "2" to Technique.LINE_SINGLE,
        "3" to Technique.LINE_SINGLE,
        "9" to Technique.XY_CHAIN,
        "12" to Technique.XY_WING,
        "15" to Technique.XYZ_WING,
        "21" to Technique.SIMPLE_COLORING,
    )

private class Rated(
    val name: String,
    val hardest: Technique?,
    val effort: Double = 0.0,
)

/** In the order of the golden puzzles of [GoldenSeedTest]. */
private val GOLDEN_RATINGS =
    listOf(
        Rated("4x4 seed 1", Technique.BOX_SINGLE, 6.6167),
        Rated("4x4 seed 2", Technique.BOX_SINGLE, 8.8333),
        null,
        Rated("6x6 seed 1", Technique.BOX_SINGLE, 15.0333),
        Rated("6x6 seed 2", Technique.BOX_SINGLE, 15.5833),
        Rated("6x6 seed 3", Technique.BOX_SINGLE, 15.2333),
        Rated("9x9 seed 1", Technique.XY_WING, 74.2500),
        Rated("9x9 seed 2", Technique.LINE_SINGLE, 41.9500),
        Rated("9x9 seed 3", Technique.W_WING, 110.5833),
        Rated("16x16 seed 1", Technique.XY_CHAIN, 213.9071),
        Rated("16x16 seed 2", Technique.NAKED_SINGLE, 128.4385),
        Rated("16x16 seed 3", hardest = null),
    )

private class Sample(
    val boxRows: Int,
    val boxColumns: Int,
    val givens: Int,
    val puzzles: Int,
)

private val SOUNDNESS = listOf(Sample(3, 3, 23, 500), Sample(2, 3, 12, 500), Sample(4, 4, 116, 50))

/** Walks the path of [rate] and checks the steps of every technique in every state, not only those it applies. */
private fun wrongStepsOnThePath(
    rules: Rules,
    puzzle: List<Int>,
    solution: List<Int>,
): List<String> {
    val notes = Notes(rules, puzzle)
    val wrong = mutableListOf<String>()
    while (!notes.isComplete) {
        val offered = Technique.entries.map { it to notes.steps(it) }
        offered.forEach { (technique, steps) ->
            val places = steps.mapNotNull { it.places }.filter { solution[it.cell] != it.digit }
            val removes = steps.flatMap { it.removes }.filter { solution[it.cell] == it.digit }
            (places + removes).forEach { wrong += "$technique $it" }
        }
        val easiest = offered.firstOrNull { it.second.isNotEmpty() } ?: break
        easiest.second.forEach(notes::apply)
    }
    return wrong
}

private fun Golden.puzzleDigits() = puzzle.map { it.digitToInt(17) }

private fun Generated.puzzle() = solution.mapIndexed { cell, digit -> if (cell in givens) digit else 0 }

class RaterTest : ShouldSpec() {
    init {
        val engine = SudokuEngine()
        val nine = Rules.boxes(3, 3)

        resourceLines("/strategy-examples.txt").forEach { line ->
            val (number, puzzle) = line.split('|')
            val expected = HARDEST_OF_PUZZLE[number] ?: TECHNIQUES.getValue(number)

            should("need $expected for the puzzle of example $number") {
                rate(nine, puzzle.map { if (it == '.') 0 else it.digitToInt() })?.hardest shouldBe expected
            }
        }

        GOLDEN.zip(GOLDEN_RATINGS).forEach { (golden, rated) ->
            if (rated == null) return@forEach
            should("rate the golden ${rated.name}") {
                val rating = rate(Rules.boxes(golden.boxRows, golden.boxColumns), golden.puzzleDigits())

                if (rated.hardest == null) {
                    rating.shouldBeNull()
                } else {
                    rating.shouldNotBeNull().hardest shouldBe rated.hardest
                    rating.effort shouldBe (rated.effort plusOrMinus 0.001)
                }
            }
        }

        should("give no rating when a puzzle needs more than the hardest allowed step") {
            val golden = GOLDEN.single { it.boxRows == 3 && it.seed == 1L }

            rate(nine, golden.puzzleDigits(), hardest = Technique.CLAIMING).shouldBeNull()
        }

        should("leave a unit with fewer cells than digits out of the singles") {
            val square = Rules(2, 4, listOf(listOf(0, 1), listOf(2, 3), listOf(0, 2), listOf(1, 3), listOf(1)))

            val rating = rate(square, listOf(1, 0, 0, 0)).shouldNotBeNull()

            rating.hardest shouldBe Technique.FULL_HOUSE
            rating.effort shouldBe (2.5 plusOrMinus 0.001)
        }

        should("pass on what the cancellation check throws") {
            val golden = GOLDEN.single { it.boxRows == 3 && it.seed == 1L }
            val cancelled = IllegalStateException("cancelled")

            val thrown = shouldThrow<IllegalStateException> { rate(nine, golden.puzzleDigits()) { throw cancelled } }

            thrown shouldBeSameInstanceAs cancelled
        }

        SOUNDNESS.forEach { sample ->
            val side = sample.boxRows * sample.boxColumns
            should("offer no step against the solution on the paths of ${sample.puzzles} ${side}x$side puzzles") {
                val rules = Rules.boxes(sample.boxRows, sample.boxColumns)

                (0L until sample.puzzles).forEach { seed ->
                    val generated = engine.generate(rules, sample.givens, seed)

                    withClue("seed $seed") {
                        wrongStepsOnThePath(rules, generated.puzzle(), generated.solution).shouldBeEmpty()
                    }
                }
            }
        }
    }
}

private fun resourceLines(resource: String) =
    checkNotNull(RaterTest::class.java.getResourceAsStream(resource)).bufferedReader().use { it.readLines() }
