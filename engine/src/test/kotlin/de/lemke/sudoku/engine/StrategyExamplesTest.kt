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

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private class Example(
    val number: String,
    val puzzle: List<Int>,
    val position: List<Int>,
    val places: Candidate?,
    val removes: Set<Candidate>,
)

internal val TECHNIQUES =
    mapOf(
        "1" to Technique.FULL_HOUSE,
        "2" to Technique.BOX_SINGLE,
        "3" to Technique.NAKED_SINGLE,
        "4" to Technique.POINTING,
        "5" to Technique.CLAIMING,
        "6" to Technique.NAKED_PAIR,
        "7" to Technique.HIDDEN_PAIR,
        "8" to Technique.NAKED_TRIPLE,
        "9" to Technique.HIDDEN_TRIPLE,
        "10" to Technique.X_WING,
        "11" to Technique.SKYSCRAPER,
        "12" to Technique.TWO_STRING_KITE,
        "13" to Technique.XY_WING,
        "14" to Technique.W_WING,
        "15" to Technique.SWORDFISH,
        "16" to Technique.UNIQUE_RECTANGLE_1,
        "17" to Technique.NAKED_QUAD,
        "18" to Technique.HIDDEN_QUAD,
        "19" to Technique.XYZ_WING,
        "20a" to Technique.SIMPLE_COLORING,
        "20b" to Technique.SIMPLE_COLORING,
        "21" to Technique.REMOTE_PAIRS,
        "22" to Technique.EMPTY_RECTANGLE,
        "23a" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "23b" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "23c" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "23d" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "24" to Technique.HIDDEN_RECTANGLE,
        "25" to Technique.BUG_PLUS_ONE,
        "26" to Technique.JELLYFISH,
        "27a" to Technique.FINNED_FISH,
        "27b" to Technique.FINNED_FISH,
        "28" to Technique.XY_CHAIN,
    )

/** Examples whose position also offers an easier step than the one they show. */
private val EASIER_STEPS =
    mapOf(
        "3" to Technique.BOX_SINGLE,
        "15" to Technique.W_WING,
        "21" to Technique.SIMPLE_COLORING,
        "26" to Technique.EMPTY_RECTANGLE,
    )

private val RULES = Rules.boxes(3, 3)

private fun cell(name: String) = (name[1].digitToInt() - 1) * 9 + name[3].digitToInt() - 1

private fun board(text: String) = text.map { if (it == '.') 0 else it.digitToInt() }

/** A step is written `r4c3=7` to place a digit, or `r4c9:38` for the digits that leave a cell. */
private fun removes(step: String): Set<Candidate> =
    step
        .split(' ')
        .filter { ':' in it }
        .flatMap { part -> part.substringAfter(':').map { Candidate(cell(part), it.digitToInt()) } }
        .toSet()

private val UNIQUENESS_RECTANGLES =
    listOf(Technique.UNIQUE_RECTANGLE_1, Technique.UNIQUE_RECTANGLES_2_TO_6, Technique.HIDDEN_RECTANGLE)

private fun example(line: String): Example {
    val (number, puzzle, position, step) = line.split('|')
    val parts = step.split(' ')
    val places = parts.singleOrNull { '=' in it }?.let { Candidate(cell(it), it.last().digitToInt()) }
    return Example(number, board(puzzle), board(position), places, removes(step))
}

/** A board without givens whose named cells keep only the named digits. */
private fun notesWith(
    vararg cells: Pair<String, String>,
    rules: Rules = RULES,
): Notes {
    val notes = Notes(rules, List(81) { 0 })
    cells.forEach { (name, kept) ->
        val removes = (1..9).filter { it.digitToChar() !in kept }.map { Candidate(cell("$name:"), it) }.toSet()
        notes.apply(Step(Technique.NAKED_SINGLE, places = null, removes))
    }
    return notes
}

private fun mirrored(cell: Int) = cell / 9 * 9 + 8 - cell % 9

private fun transposed(cell: Int) = cell % 9 * 9 + cell / 9

class StrategyExamplesTest : ShouldSpec() {
    init {
        val examples =
            checkNotNull(javaClass.getResourceAsStream("/strategy-examples.txt")).bufferedReader().use { reader ->
                reader.readLines().map(::example)
            }

        should("keep the 4 of r8c9 in example 27a, which does not see the fin") {
            val notes = Notes(RULES, examples.single { it.number == "27a" }.position)

            val removed = notes.steps(Technique.FINNED_FISH).flatMap { it.removes }

            removed shouldNotContain Candidate(cell("r8c9"), 4)
        }

        listOf("mirrored" to ::mirrored, "transposed" to ::transposed).forEach { (name, move) ->
            should("offer the $name step of example 14 on the $name board") {
                val position = examples.single { it.number == "14" }.position
                val moved = MutableList(81) { 0 }
                position.forEachIndexed { cell, digit -> moved[move(cell)] = digit }

                val steps = Notes(RULES, moved).steps(Technique.W_WING)

                steps.map { it.removes } shouldContain setOf(Candidate(move(cell("r6c5")), 8))
            }
        }

        should("offer no XY-Chain of three cells, which is an XY-Wing") {
            val notes = notesWith("r5c1" to "19", "r5c5" to "12", "r1c5" to "29")

            notes.steps(Technique.XY_WING).shouldNotBeEmpty()
            notes.steps(Technique.XY_CHAIN).shouldBeEmpty()
        }

        should("offer no XY-Chain that visits a cell twice") {
            // From r5c1 the 9 reaches r8c5 only around the loop r5c5, r4c4, r1c4, r1c5 and through r5c5 a second time.
            val notes = notesWith("r5c1" to "19", "r5c5" to "12", "r4c4" to "23", "r1c4" to "34", "r1c5" to "24", "r8c5" to "19")

            notes.steps(Technique.XY_CHAIN).shouldBeEmpty()
        }

        should("offer no step that needs a box on rules without boxes") {
            val rowsAndColumns = Rules(9, 81, RULES.units.take(18))
            // The 5 has two places in r1 and two in c1, with one of each in the top left box.
            val cells =
                (listOf(1, 3, 4, 5, 6, 8, 9).map { "r1c$it" } + listOf(2, 4, 5, 6, 7, 9).map { "r${it}c1" })
                    .map { it to "12346789" }
                    .toTypedArray()

            val boxed = notesWith(*cells).steps(Technique.TWO_STRING_KITE)
            val boxless = notesWith(*cells, rules = rowsAndColumns)

            boxed.map { it.removes } shouldContain removes("r8c7:5")
            boxless.steps(Technique.TWO_STRING_KITE).shouldBeEmpty()
            boxless.steps(Technique.FINNED_FISH).shouldBeEmpty()
        }

        should("offer nothing for a rectangle over four boxes") {
            val notes = notesWith("r1c1" to "37", "r1c4" to "37", "r4c1" to "37", "r4c4" to "137")

            UNIQUENESS_RECTANGLES.flatMap(notes::steps).shouldBeEmpty()
        }

        should("take the extra digit of two diagonal corners from the cells that see both, as type 5 does") {
            val notes = notesWith("r1c1" to "357", "r1c2" to "37", "r4c1" to "37", "r4c2" to "357")

            val steps = notes.steps(Technique.UNIQUE_RECTANGLES_2_TO_6)

            steps.map { it.removes } shouldContainExactly listOf(removes("r2c2:5 r3c2:5 r5c1:5 r6c1:5"))
        }

        should("take the extra digit of three corners from the cells that see all of them, as type 5 does") {
            val notes = notesWith("r1c1" to "357", "r1c2" to "357", "r4c1" to "37", "r4c2" to "357")

            val steps = notes.steps(Technique.UNIQUE_RECTANGLES_2_TO_6)

            steps.map { it.removes } shouldContain removes("r2c2:5 r3c2:5")
        }

        examples.forEach { example ->
            val technique = TECHNIQUES.getValue(example.number)

            should("offer the step of example ${example.number} among the $technique steps") {
                val steps = Notes(RULES, example.position).steps(technique)

                steps.map { it.places to it.removes } shouldContain (example.places to example.removes)
            }

            val easiest = EASIER_STEPS[example.number] ?: technique

            should("offer nothing easier than $easiest in example ${example.number}") {
                val notes = Notes(RULES, example.position)

                Technique.entries.first { notes.steps(it).isNotEmpty() } shouldBe easiest
            }

            should("offer no step against the solution in example ${example.number}") {
                val solved = SudokuEngine().solve(RULES, example.puzzle).shouldBeInstanceOf<Solutions.Unique>()
                val notes = Notes(RULES, example.position)

                Technique.entries.forEach { offered ->
                    withClue(offered) {
                        val steps = notes.steps(offered)
                        steps.mapNotNull { it.places }.filter { solved.board[it.cell] != it.digit }.shouldBeEmpty()
                        steps.flatMap { it.removes }.filter { solved.board[it.cell] == it.digit }.shouldBeEmpty()
                    }
                }
            }
        }
    }
}
