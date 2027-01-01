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
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs

private const val EXPERT = 4
private const val GAMES = 200L
private const val SMALL_GAMES = 20L
private const val MULTIPLE_GAMES = 60L

private val ASSUMING_ONE_SOLUTION =
    setOf(Technique.UNIQUE_RECTANGLE_1, Technique.UNIQUE_RECTANGLES_2_TO_6, Technique.HIDDEN_RECTANGLE, Technique.BUG_PLUS_ONE)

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
    near: String? = null,
) {
    val hint = hint(near?.let(::cell)).shouldNotBeNull()
    val places = if ('=' in step) Candidate(cell(step), step.last().digitToInt()) else null
    withClue("${hint.technique} ${hint.places} ${hint.removes}") {
        hint.technique shouldBe technique
        hint.places shouldBe places
        hint.removes shouldBe removes(step)
    }
    carryOut(hint)
}

/** Counts the checks of one search and expects each of [cancelAt] to be the last one if it throws. */
private fun HintPlayer.shouldCheck(
    times: Int,
    cancelAt: List<Int>,
) {
    var total = 0
    hint { total++ }
    total shouldBe times

    cancelAt.forEach { last ->
        val cancelled = IllegalStateException("cancelled")
        var calls = 0

        val thrown = shouldThrow<IllegalStateException> { hint { if (++calls == last) throw cancelled } }

        thrown shouldBeSameInstanceAs cancelled
        calls shouldBe last
    }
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

        should("give the removal that changes the selected cell before the one with the lowest cell") {
            player("4").shouldHint(Technique.POINTING, "r6c7:8 r6c9:8", near = "r6c7")
            player("4").shouldHint(Technique.POINTING, "r4c9:8 r6c9:8", near = "r6c9")
        }

        should("give the lower digit of two removals with the same lowest cell, also if it removes more") {
            val position = board("47..681.918.49..7.369....8.8.6725.9.....8...7......8.....8569..6.893175.9512....8")
            val removals = ENGINE.steps(RULES, position, Technique.POINTING).map { it.removes }
            removals shouldContainAll listOf(removes("r5c3:2 r6c3:2 r7c3:2"), removes("r5c3:5 r6c3:5"))

            HintPlayer(RULES, position).shouldHint(Technique.POINTING, "r5c3:2 r6c3:2 r7c3:2")
        }

        should("give the smaller of two removals with the same lowest cell and digit") {
            val position = board(".3479....589..6...67.583.49316275498748639.5.925814637.57..8..4.9........6.....2.")
            val removals = ENGINE.steps(RULES, position, Technique.NAKED_PAIR).map { it.removes }
            removals shouldContainAll listOf(removes("r1c7:12 r1c8:1 r1c9:12"), removes("r1c7:12 r2c7:12 r7c7:1 r8c7:1 r9c7:1"))

            HintPlayer(RULES, position).shouldHint(Technique.NAKED_PAIR, "r1c7:12 r1c8:1 r1c9:12")
        }

        should("solve 6x6 Expert games by hints alone") {
            val rules = Rules.boxes(2, 3)
            for (seed in 0 until SMALL_GAMES) {
                withClue("seed $seed") {
                    val puzzle = ENGINE.generate(rules, LEVELS_6X6, EXPERT, seed).puzzle
                    val player = HintPlayer(rules, puzzle.puzzleDigits())
                    while (player.openCells > 0) {
                        val step = player.hint().shouldNotBeNull()
                        step.mistakes(puzzle.solution).shouldBeEmpty()
                        player.carryOut(step)
                    }
                }
            }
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

        should("give no step that assumes a single solution where the givens have several") {
            for (seed in 0 until MULTIPLE_GAMES) {
                withClue("seed $seed") {
                    val puzzle = expert(seed)
                    val random = SplitMix64(seed)
                    val givens = puzzle.puzzleDigits().toMutableList()
                    while (ENGINE.solve(RULES, givens) is Solutions.Unique) givens[random.below(givens.size)] = 0
                    val player = HintPlayer(RULES, givens)

                    val steps = generateSequence { player.hint()?.also(player::carryOut) }.toList()

                    steps.flatMap { it.mistakes(puzzle.solution) }.shouldBeEmpty()
                    steps.map { it.technique }.filter { it in ASSUMING_ONE_SOLUTION }.shouldBeEmpty()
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

        should("check for a cancellation before each of the 29 searches for the step of example 4") {
            player("4").shouldCheck(times = 29, cancelAt = listOf(1, 15, 29))
        }

        should("check for a cancellation on the way from the givens too") {
            val player = HintPlayer(RULES, expert(13).puzzleDigits())
            repeat(35) { player.carryOut(player.hint().shouldNotBeNull()) }

            // The checks 59 to 190 belong to the way from the givens, 9 of them to the count of its solutions.
            player.shouldCheck(times = 192, cancelAt = listOf(59, 120, 190))
        }

        should("search a board once when nothing is ruled out on the way from the givens") {
            val player = HintPlayer(RULES, List(81) { 0 })

            player.hint().shouldBeNull()
            player.shouldCheck(times = 58, cancelAt = listOf(1, 30, 58))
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
