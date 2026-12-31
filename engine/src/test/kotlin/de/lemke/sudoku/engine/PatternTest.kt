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
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private val ENGINE = SudokuEngine()

private val BOX_1 = listOf(0, 1, 2, 9, 10, 11, 18, 19, 20)
private val BOX_3 = listOf(6, 7, 8, 15, 16, 17, 24, 25, 26)

private val BOX_4 = listOf(27, 28, 29, 36, 37, 38, 45, 46, 47)
private val BOX_5 = listOf(30, 31, 32, 39, 40, 41, 48, 49, 50)
private val BOX_6 = listOf(33, 34, 35, 42, 43, 44, 51, 52, 53)
private val BOX_9 = listOf(60, 61, 62, 69, 70, 71, 78, 79, 80)

/** The units and groups of an example, the groups written like its removals. */
private class Reason(
    val number: String,
    val units: List<List<Int>>,
    vararg val groups: String,
)

private fun row(number: Int) = List(9) { (number - 1) * 9 + it }

private fun column(number: Int) = List(9) { it * 9 + number - 1 }

private val REASONS =
    listOf(
        Reason("6", listOf(column(9)), "r5c9:35 r7c9:35"),
        Reason("7", listOf(row(2)), "r2c4:35 r2c5:35"),
        Reason("10", listOf(row(5), row(7), column(3), column(8)), "r5c3:5 r5c8:5 r7c3:5 r7c8:5"),
        Reason("11", listOf(row(4), row(9)), "r4c3:3 r9c2:3", "r4c7:3 r9c7:3"),
        Reason("12", listOf(row(3), column(1), BOX_1), "r3c9:7 r4c1:7", "r3c3:7 r2c1:7"),
        Reason("13", listOf(row(7), BOX_9), "r7c8:35", "r7c2:25 r8c9:23"),
        Reason("14", listOf(row(1)), "r6c4:38 r8c5:38", "r1c4:3 r1c5:3"),
        Reason("16", listOf(row(4), row(5), column(6), column(7)), "r4c6:37 r4c7:37 r5c6:37 r5c7:37", "r4c6:1"),
        Reason("21", listOf(BOX_3, column(9), row(5), BOX_4, column(1)), "r2c8:58 r5c9:58 r6c1:58", "r3c9:58 r5c3:58 r1c1:58"),
        Reason("22", listOf(BOX_6, column(1)), "r4c9:6 r5c7:6 r5c9:6", "r5c1:6 r9c1:6"),
        Reason("23b", listOf(row(5), row(6), column(1), column(4)), "r5c1:46 r5c4:46 r6c1:46 r6c4:46", "r5c4:18 r6c4:18 r9c4:18"),
        Reason("25", listOf(BOX_5, row(6), column(5)), "r6c5:8"),
        Reason("27a", listOf(row(3), row(7), column(5), column(9)), "r3c5:4 r3c9:4 r7c5:4 r7c9:4", "r7c4:4"),
    )

private fun notesOf(
    digit: Int,
    vararg cells: Int,
) = cells.map { Candidate(it, digit) }.toSet()

private fun stepOf(example: Example): HintStep =
    ENGINE
        .steps(RULES, example.position, TECHNIQUES.getValue(example.number))
        .single { it.places == example.places && it.removes == example.removes }

private fun stepOf(number: String) = stepOf(EXAMPLES.getValue(number))

class PatternTest : ShouldSpec() {
    init {
        should("show the box of a hidden single and the filled cells that keep the digit out of the others") {
            val step = stepOf("2")

            step.places shouldBe Candidate(11, 8)
            step.pattern.units shouldContainExactly listOf(BOX_1)
            step.pattern.groups.shouldBeEmpty()
            step.pattern.blockers shouldBe setOf(6, 23, 37)
        }

        should("show a box of two rows and three columns on a 6x6 board") {
            val digits = List(36) { if (it in setOf(9, 19, 26)) 1 else 0 }

            val step = ENGINE.steps(Rules.boxes(2, 3), digits, Technique.BOX_SINGLE).single { it.places == Candidate(0, 1) }

            step.pattern.units shouldContainExactly listOf(listOf(0, 1, 2, 6, 7, 8))
            step.pattern.blockers shouldBe setOf(9, 19, 26)
        }

        should("show the box, the row and the column of a naked single and a filled cell for each other digit") {
            val step = stepOf("3")

            step.pattern.units shouldContainExactly listOf(BOX_1, row(1), column(1))
            step.pattern.groups.shouldBeEmpty()
            step.pattern.blockers shouldBe setOf(1, 2, 3, 4, 5, 6, 9, 36)
        }

        should("show the box of a pointing pair before the line that loses the digit") {
            val step = stepOf("4")

            step.pattern.units shouldContainExactly listOf(BOX_3, column(9))
            step.pattern.groups shouldContainExactly listOf(notesOf(8, 8, 26))
            step.removes shouldBe notesOf(8, 35, 53)
        }

        should("show the box of a link whose row has more places for the digit") {
            val notes = Notes(RULES, List(81) { 0 }, explain = true)
            val outsideLink = BOX_1 - setOf(0, 1)
            notes.ruleOut(outsideLink.map { Candidate(it, 1) }.toSet())
            listOf(cell("r5c1"), cell("r8c2")).forEach { end -> notes.ruleOut((3..9).map { Candidate(end, it) }.toSet()) }

            val step = notes.steps(Technique.W_WING).single()

            step.removes shouldBe removes("r4c2:2 r5c2:2 r6c2:2 r7c1:2 r8c1:2 r9c1:2")
            step.pattern.units shouldContainExactly listOf(BOX_1)
            step.pattern.groups shouldContainExactly listOf(removes("r5c1:12 r8c2:12"), removes("r1c1:1 r1c2:1"))
        }

        should("split a coloring into its two colors and show the units of its links") {
            val step = stepOf("20a")

            step.pattern.units shouldContainExactlyInAnyOrder listOf(BOX_1, column(2), row(9))
            step.pattern.groups shouldContainExactlyInAnyOrder listOf(notesOf(7, 10, 76), notesOf(7, 18, 73))
            step.removes shouldBe notesOf(7, 22)
        }

        should("show one XY-Chain whose cells share a digit with the next one") {
            val (odd, even) = stepOf("28").pattern.groups.map { group -> group.groupBy({ it.cell }, { it.digit }).toList() }
            val chain = List(odd.size + even.size) { if (it % 2 == 0) odd[it / 2] else even[it / 2] }

            chain.size shouldBeGreaterThanOrEqual 4
            chain.forEach { (_, digits) -> digits.size shouldBe 2 }
            chain.zipWithNext { (cell, digits), (next, nextDigits) ->
                RULES.units.any { cell in it && next in it } shouldBe true
                digits.intersect(nextDigits.toSet()).shouldNotBeEmpty()
            }
        }

        REASONS.forEach { reason ->
            should("name the units and the candidates that prove example ${reason.number}") {
                val pattern = stepOf(reason.number).pattern

                pattern.units shouldContainExactly reason.units
                pattern.groups shouldContainExactly reason.groups.map(::removes)
                pattern.blockers.shouldBeEmpty()
            }
        }

        EXAMPLES.values.forEach { example ->
            should("give a reason for example ${example.number} that its notes hold") {
                val solved = ENGINE.solve(RULES, example.puzzle).shouldBeInstanceOf<Solutions.Unique>().board
                val step = stepOf(example)

                step.usesEarlierNotes shouldBe false
                step.pattern.units.shouldNotBeEmpty()
                step.pattern.groups.isEmpty() shouldBe (step.places != null)
                step.pattern.groups.forEach { it.shouldNotBeEmpty() }
                step.removes.filter { solved[it.cell] == it.digit }.shouldBeEmpty()
                (step.pattern.groups.flatten() + step.removes).filter { step.candidates[it.cell] and bit(it.digit) == 0 }.shouldBeEmpty()
                step.pattern.blockers
                    .filter { example.position[it] == 0 }
                    .shouldBeEmpty()
            }
        }

        should("refuse digits that do not fit the board") {
            shouldThrow<IllegalArgumentException> { ENGINE.steps(RULES, List(80) { 0 }, Technique.FULL_HOUSE) }
            shouldThrow<IllegalArgumentException> { ENGINE.steps(RULES, List(81) { 10 }, Technique.FULL_HOUSE) }
        }
    }
}
