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
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs

private const val EXPERT = 4
private const val GAMES = 200L

private val ENGINE = SudokuEngine()

/** The games whose way needs what earlier steps ruled out. */
private val FALLBACK_SEEDS = setOf(13L, 23L, 34L, 177L)

private fun expert(seed: Long) = ENGINE.generate(RULES, LEVELS_9X9, EXPERT, seed).puzzle

private fun player(
    example: String,
    vararg notes: Pair<String, String>,
): HintPlayer {
    val masks = notes.associate { (name, digits) -> cell(name) to digits.sumOf { bit(it.digitToInt()) } }
    return EXAMPLES.getValue(example).let { HintPlayer(RULES, it.puzzle, it.position, masks) }
}

private fun HintPlayer.shouldHint(
    technique: Technique,
    step: String,
) {
    val hint = hint().shouldNotBeNull()
    val places = if ('=' in step) Candidate(cell(step), step.last().digitToInt()) else null
    withClue("${hint.technique} ${hint.places} ${hint.removes}") {
        hint.technique shouldBe technique
        hint.places shouldBe places
        hint.removes shouldBe removes(step)
    }
    carryOut(hint)
}

class HintSearchTest : ShouldSpec() {
    init {
        should("lead from the pointing pair of example 4 to the digits it opens") {
            val player = player("4")

            player.shouldHint(Technique.POINTING, "r4c9:8 r6c9:8")
            player.shouldHint(Technique.LINE_SINGLE, "r4c7=8")
            player.shouldHint(Technique.FULL_HOUSE, "r6c7=5")
        }

        should("lead from the X-Wing of example 10 to the digit it opens") {
            val player = player("10")

            player.shouldHint(Technique.X_WING, "r4c3:5 r8c3:5 r9c3:5 r6c8:5 r9c8:5")
            player.shouldHint(Technique.LINE_SINGLE, "r4c5=5")
        }

        should("repeat a removal while the notes still hold the digit") {
            player("4", "r4c9" to "38", "r6c9" to "2368").shouldHint(Technique.POINTING, "r4c9:8 r6c9:8")
        }

        should("repeat a removal while one of its cells has no notes") {
            // Other strategies take the 5 out of r8c3, r9c3 and r6c8, but none takes it out of r4c3 alone.
            player("10", "r4c3" to "1", "r8c3" to "1", "r9c3" to "1", "r6c8" to "1")
                .shouldHint(Technique.X_WING, "r4c3:5 r9c8:5")
        }

        should("name only what is left when a harder strategy proves a part that the notes already show") {
            // A kite alone takes the 8 out of r6c9.
            player("4", "r4c9" to "38", "r6c9" to "236").shouldHint(Technique.POINTING, "r4c9:8")
        }

        should("give the digit at once when a harder strategy proves the one removal it needs") {
            // A finned fish alone takes the 8 out of r4c9.
            player("4", "r4c9" to "3").shouldHint(Technique.LINE_SINGLE, "r4c7=8")
        }

        should("give the digit at once when the notes already show the removal before it") {
            player("4", "r4c9" to "3", "r6c9" to "236").shouldHint(Technique.LINE_SINGLE, "r4c7=8")
        }

        should("give the lowest cell without a selected one and else the step that changes it") {
            val position = EXAMPLES.getValue("2").position
            val places = ENGINE.steps(RULES, position, Technique.BOX_SINGLE).map { it.places.shouldNotBeNull() }
            val player = player("2")

            player.hint()?.places shouldBe places.minBy { it.cell }
            places.forEach { place -> player.hint(near = place.cell)?.places?.cell shouldBe place.cell }
            player.hint(near = cell("r1c2"))?.places shouldBe places.minBy { it.cell }
        }

        should("solve the Expert games of $GAMES seeds by hints alone") {
            val fallbacks = mutableSetOf<Long>()
            for (seed in 0 until GAMES) {
                withClue("seed $seed") {
                    val puzzle = expert(seed)
                    val player = HintPlayer(RULES, puzzle.puzzleDigits())
                    while (player.openCells > 0) {
                        val step = player.hint().shouldNotBeNull()
                        step.mistakes(puzzle.solution).shouldBeEmpty()
                        if (step.usesEarlierNotes) fallbacks += seed
                        player.carryOut(step)
                    }
                    player.hint().shouldBeNull()
                }
            }
            fallbacks shouldBe FALLBACK_SEEDS
        }

        should("bring back what earlier steps ruled out once a digit has taken their pattern away") {
            val player = HintPlayer(RULES, expert(13).puzzleDigits())
            val steps = generateSequence { player.hint()?.takeIf { !it.usesEarlierNotes }?.also(player::carryOut) }.toList()

            steps.size shouldBe 35
            player.openCells shouldBe 27
            player.shouldHint(Technique.BOX_SINGLE, "r8c9=8")
        }

        should("give a true step on $GAMES Expert boards with any correct digits and any notes") {
            for (seed in 0 until GAMES) {
                withClue("seed $seed") {
                    val puzzle = expert(seed)
                    val random = SplitMix64(seed)
                    val share = random.below(100)
                    val givens = puzzle.puzzleDigits()
                    val digits = givens.mapIndexed { cell, given -> if (random.below(100) < share) puzzle.solution[cell] else given }
                    val notes = digits.indices.filter { digits[it] == 0 }.associateWith { random.below(RULES.allDigits + 1) }
                    val player = HintPlayer(RULES, givens, digits, notes)

                    if (player.openCells > 0) {
                        player
                            .hint()
                            .shouldNotBeNull()
                            .mistakes(puzzle.solution)
                            .shouldBeEmpty()
                    }
                }
            }
        }

        should("end without a step when a puzzle needs more than the techniques") {
            val puzzle = checkNotNull(javaClass.getResourceAsStream("/own-hard-9x9.txt")).bufferedReader().use { it.readLines() }[6]
            val givens = puzzle.map { it.digitToInt() }
            val solution = ENGINE.solve(RULES, givens).shouldBeInstanceOf<Solutions.Unique>().board
            val player = HintPlayer(RULES, givens)

            val steps = generateSequence { player.hint()?.also(player::carryOut) }.toList()

            steps.first().places shouldBe Candidate(cell("r1c3"), 9)
            steps.flatMap { it.mistakes(solution) }.shouldBeEmpty()
            steps.size shouldBe 12
            player.openCells shouldBe 53
        }

        should("pass on what the cancellation check throws and check no further") {
            val player = player("4")
            var total = 0
            player.hint { total++ }

            listOf(1, total).forEach { cancelAt ->
                val cancelled = IllegalStateException("cancelled")
                var calls = 0

                val thrown = shouldThrow<IllegalStateException> { player.hint { if (++calls == cancelAt) throw cancelled } }

                thrown shouldBeSameInstanceAs cancelled
                calls shouldBe cancelAt
            }
        }

        should("refuse givens, digits and notes that do not fit the board") {
            val empty = List(81) { 0 }
            val short = List(80) { 0 }

            listOf(
                PlayedBoard(givens = short, digits = empty, notes = empty),
                PlayedBoard(givens = empty, digits = short, notes = empty),
                PlayedBoard(givens = empty, digits = empty, notes = short),
            ).forEach { board -> shouldThrow<IllegalArgumentException> { ENGINE.hint(RULES, board, near = null) } }
        }
    }
}
