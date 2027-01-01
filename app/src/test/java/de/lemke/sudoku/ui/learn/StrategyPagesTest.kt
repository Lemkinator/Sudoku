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

import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.engine.Candidate
import de.lemke.sudoku.engine.Rules
import de.lemke.sudoku.engine.Solutions
import de.lemke.sudoku.engine.SudokuEngine
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.ui.board.BoardMarks
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private val RULES = Rules.boxes(3, 3)

private fun cellsOf(vararg names: String): List<Int> = names.map { (it[1].digitToInt() - 1) * 9 + it[3].digitToInt() - 1 }

private fun notes(
    digit: Int,
    vararg names: String,
): Set<Candidate> = cellsOf(*names).map { Candidate(it, digit) }.toSet()

private fun row(number: Int): List<Int> = List(9) { (number - 1) * 9 + it }

private fun column(number: Int): List<Int> = List(9) { it * 9 + number - 1 }

private fun block(number: Int): List<Int> = List(9) { ((number - 1) / 3 * 3 + it / 3) * 9 + (number - 1) % 3 * 3 + it % 3 }

/** What the step of a page must be, so that its texts stay true. */
private class Told(
    val units: List<List<Int>>,
    val removes: Set<Candidate>,
    val reasons: Set<Candidate>,
    val outlined: Set<Candidate> = emptySet(),
)

private val TOLD_REMOVALS =
    mapOf(
        StrategyPage.POINTING to
            Told(listOf(block(3), column(9)), notes(8, "r4c9", "r6c9"), notes(8, "r1c9", "r3c9")),
        StrategyPage.CLAIMING to
            Told(listOf(row(6), block(5)), notes(9, "r4c4", "r4c6", "r5c4", "r5c5"), notes(9, "r6c4", "r6c5", "r6c6")),
        StrategyPage.NAKED_PAIR to
            Told(
                units = listOf(column(9)),
                removes = notes(3, "r3c9", "r9c9") + notes(5, "r3c9"),
                reasons = notes(3, "r5c9", "r7c9") + notes(5, "r5c9", "r7c9"),
            ),
        StrategyPage.HIDDEN_PAIR to
            Told(
                units = listOf(row(2)),
                removes = notes(6, "r2c4", "r2c5") + notes(2, "r2c5") + notes(8, "r2c5"),
                reasons = notes(3, "r2c4", "r2c5") + notes(5, "r2c4", "r2c5"),
            ),
        StrategyPage.NAKED_TRIPLE to
            Told(
                units = listOf(row(9)),
                removes = notes(5, "r9c2") + notes(4, "r9c3") + notes(2, "r9c9"),
                reasons = notes(2, "r9c7", "r9c8") + notes(4, "r9c4", "r9c7", "r9c8") + notes(5, "r9c4", "r9c8"),
            ),
        StrategyPage.HIDDEN_TRIPLE to
            Told(
                units = listOf(block(9)),
                removes = notes(1, "r7c8") + notes(5, "r7c9") + notes(3, "r8c9"),
                reasons = notes(2, "r7c8", "r7c9") + notes(7, "r7c9", "r8c9") + notes(8, "r7c8", "r7c9", "r8c9"),
            ),
        StrategyPage.X_WING to
            Told(
                units = listOf(row(5), row(7), column(3), column(8)),
                removes = notes(5, "r4c3", "r6c8", "r8c3", "r9c3", "r9c8"),
                reasons = notes(5, "r5c3", "r5c8", "r7c3", "r7c8"),
            ),
        StrategyPage.SKYSCRAPER to
            Told(
                units = listOf(row(4), row(9)),
                removes = notes(3, "r5c2", "r8c3"),
                reasons = notes(3, "r4c3", "r9c2"),
                outlined = notes(3, "r4c7", "r9c7"),
            ),
        StrategyPage.TWO_STRING_KITE to
            Told(
                units = listOf(row(3), column(1), block(1)),
                removes = notes(7, "r4c9"),
                reasons = notes(7, "r3c9", "r4c1"),
                outlined = notes(7, "r3c3", "r2c1"),
            ),
        StrategyPage.SWORDFISH to
            Told(
                units = listOf(row(2), row(3), row(7), column(1), column(5), column(9)),
                removes = notes(2, "r1c5", "r1c9", "r8c1", "r9c1", "r9c9"),
                reasons = notes(2, "r2c5", "r2c9", "r3c1", "r3c5", "r7c1", "r7c9"),
            ),
        StrategyPage.XY_WING to
            Told(
                units = listOf(row(7), block(9)),
                removes = notes(2, "r8c2"),
                reasons = notes(3, "r7c8") + notes(5, "r7c8"),
                outlined = notes(2, "r7c2", "r8c9") + notes(5, "r7c2") + notes(3, "r8c9"),
            ),
        StrategyPage.XYZ_WING to
            Told(
                units = listOf(row(4), column(6)),
                removes = notes(5, "r4c5"),
                reasons = notes(1, "r4c6") + notes(5, "r4c6") + notes(8, "r4c6"),
                outlined = notes(5, "r4c7", "r6c6") + notes(8, "r4c7") + notes(1, "r6c6"),
            ),
        StrategyPage.W_WING to
            Told(
                units = listOf(row(1)),
                removes = notes(8, "r6c5"),
                reasons = notes(3, "r6c4", "r8c5") + notes(8, "r6c4", "r8c5"),
                outlined = notes(3, "r1c4", "r1c5"),
            ),
    )

private fun StrategyPage.marks(stage: SceneStage): BoardMarks = example.render(stage).marks.shouldNotBeNull()

/** The cells of [unit] that still hold a note of [digit] after the step. */
private fun StrategyPage.placesAfter(
    digit: Int,
    unit: List<Int>,
): List<Int> = unit.filter { digit in example.render(SceneStage.DONE).board[it].notes }

class StrategyPagesTest : ShouldSpec(
    {
        should("explain sixteen strategies in three groups, from easy to hard") {
            StrategyPage.entries.groupBy { it.group } shouldBe
                mapOf(
                    StrategyGroup.START to listOf(StrategyPage.FULL_HOUSE, StrategyPage.HIDDEN_SINGLE, StrategyPage.NAKED_SINGLE),
                    StrategyGroup.NOTES to
                        listOf(
                            StrategyPage.POINTING,
                            StrategyPage.CLAIMING,
                            StrategyPage.NAKED_PAIR,
                            StrategyPage.HIDDEN_PAIR,
                            StrategyPage.NAKED_TRIPLE,
                            StrategyPage.HIDDEN_TRIPLE,
                        ),
                    StrategyGroup.PATTERNS to
                        listOf(
                            StrategyPage.X_WING,
                            StrategyPage.SKYSCRAPER,
                            StrategyPage.TWO_STRING_KITE,
                            StrategyPage.SWORDFISH,
                            StrategyPage.XY_WING,
                            StrategyPage.XYZ_WING,
                            StrategyPage.W_WING,
                        ),
                )
            StrategyPage.entries.map { it.group } shouldBe StrategyPage.entries.map { it.group }.sorted()
        }

        should("find the page of a technique") {
            StrategyPage.of(Technique.BOX_SINGLE) shouldBe StrategyPage.HIDDEN_SINGLE
            StrategyPage.of(Technique.LINE_SINGLE) shouldBe StrategyPage.HIDDEN_SINGLE
            StrategyPage.of(Technique.CLAIMING) shouldBe StrategyPage.CLAIMING
            StrategyPage.of(Technique.NAKED_QUAD).shouldBeNull()
        }

        should("explain no technique twice") {
            StrategyPage.entries
                .flatMap { it.techniques }
                .groupBy { it }
                .filterValues { it.size > 1 }
                .keys
                .shouldBeEmpty()
        }

        StrategyPage.entries.forEach { page ->
            val example = page.example

            should("show a puzzle with one solution on the page $page") {
                val digits = example.puzzle.map { if (it == '.') 0 else it.digitToInt() }

                SudokuEngine()
                    .solve(RULES, digits)
                    .shouldBeInstanceOf<Solutions.Unique>()
                    .board
                    .joinToString("") shouldBe example.solution
                example.position.indices.forEach { index ->
                    withClue(index) {
                        example.position[index] shouldBeIn listOf('.', example.solution[index])
                        if (example.puzzle[index] != '.') example.position[index] shouldBe example.puzzle[index]
                    }
                }
            }

            should("show a step of its own technique that fits the solution on the page $page") {
                val step = example.step

                step.technique shouldBeIn page.techniques
                step.places?.let { example.solution[it.cell].digitToInt() shouldBe it.digit }
                step.removes.filter { example.solution[it.cell].digitToInt() == it.digit }.shouldBeEmpty()
            }

            should("tell the page $page in three to five scenes that end with the result") {
                example.scenes.size shouldBeInRange 3..5
                example.scenes.map { it.stage } shouldBe example.scenes.map { it.stage }.sorted()
                example.scenes.filter { it.stage == SceneStage.DONE } shouldBe listOf(example.scenes.last())
            }

            should("show no pale note on the page $page") {
                SceneStage.entries.forEach { stage ->
                    val render = example.render(stage)
                    render.board.cells.indices
                        .filter { !render.missingNotesOf(it).isEmpty() }
                        .shouldBeEmpty()
                }
            }
        }

        should("place the 7 into the last free cell of the third column") {
            StrategyPage.FULL_HOUSE.example.step.places shouldBe Candidate(29, 7)
            StrategyPage.FULL_HOUSE.example.step.pattern.units shouldContainExactly listOf(column(3))
        }

        should("place the 8 of the first block, which three other 8s block") {
            val step = StrategyPage.HIDDEN_SINGLE.example.step

            step.places shouldBe Candidate(11, 8)
            step.pattern.units shouldContainExactly listOf(block(1))
            step.pattern.blockers shouldBe cellsOf("r1c7", "r3c6", "r5c2").toSet()
            NoteMask(step.candidates[11]) shouldBe NoteMask.of(7, 8)
        }

        should("place the 4 into a cell that sees the eight other digits") {
            val step = StrategyPage.NAKED_SINGLE.example.step

            step.places shouldBe Candidate(0, 4)
            step.pattern.units.first() shouldBe block(1)
            step.pattern.blockers
                .map {
                    StrategyPage.NAKED_SINGLE.example.position[it]
                        .digitToInt()
                }.sorted() shouldBe
                listOf(1, 2, 3, 5, 6, 7, 8, 9)
        }

        TOLD_REMOVALS.forEach { (page, told) ->
            should("show what the texts of the page $page tell") {
                val step = page.example.step

                step.places.shouldBeNull()
                step.pattern.units shouldBe told.units
                step.pattern.groups shouldBe listOf(told.reasons, told.outlined).filter { it.isNotEmpty() }
                step.removes shouldBe told.removes
            }
        }

        should("leave only the notes in the cells that the last scenes name") {
            mapOf(
                StrategyPage.SKYSCRAPER to mapOf("r5c2" to 5, "r8c3" to 7),
                StrategyPage.TWO_STRING_KITE to mapOf("r4c9" to 6),
                StrategyPage.XY_WING to mapOf("r8c2" to 5),
                StrategyPage.XYZ_WING to mapOf("r4c5" to 3),
            ).forEach { (page, lastNotes) ->
                val board = page.example.render(SceneStage.DONE).board
                withClue(page) {
                    board.cells.indices.filter { board[it].notes.count == 1 } shouldBe cellsOf(*lastNotes.keys.toTypedArray())
                    lastNotes.forEach { (name, digit) -> board[cellsOf(name).single()].notes shouldBe NoteMask.of(digit) }
                }
            }
            StrategyPage.X_WING.placesAfter(5, row(4)) shouldBe cellsOf("r4c5")
            StrategyPage.XY_WING.placesAfter(2, block(7)) shouldBe cellsOf("r7c2")
            StrategyPage.W_WING.placesAfter(8, row(6)) shouldBe cellsOf("r6c4")
        }

        should("open what the last scenes of the note pages promise") {
            StrategyPage.POINTING.placesAfter(8, row(4)) shouldBe cellsOf("r4c7")
            StrategyPage.NAKED_PAIR.example
                .render(SceneStage.DONE)
                .board[26]
                .notes shouldBe NoteMask.of(7)
            StrategyPage.HIDDEN_TRIPLE.placesAfter(1, column(8)) shouldBe cellsOf("r5c8")
        }

        should("move the marks of a removal on from the area to the result") {
            val page = StrategyPage.POINTING

            page.marks(SceneStage.AREA) shouldBe BoardMarks(area = block(3).toSet())
            val reason = page.marks(SceneStage.REASON)
            reason.area shouldBe (block(3) + column(9)).toSet()
            reason.filled shouldBe notes(8, "r1c9", "r3c9")
            reason.ruledOut.shouldBeEmpty()
            page.marks(SceneStage.RESULT) shouldBe reason.copy(ruledOut = notes(8, "r4c9", "r6c9"))
            val done = page.example.render(SceneStage.DONE)
            done.marks.shouldBeNull()
            done.board[35].notes shouldBe NoteMask.of(3)
            done.board[53].notes shouldBe NoteMask.of(2, 3, 6)
        }

        should("move the marks of a single on from the blockers to the digit") {
            val page = StrategyPage.HIDDEN_SINGLE

            page.marks(SceneStage.REASON).target.shouldBeNull()
            page.marks(SceneStage.RESULT).target shouldBe 11
            page.example
                .render(SceneStage.RESULT)
                .board[11]
                .value
                .shouldBeNull()
            val done = page.example.render(SceneStage.DONE)
            done.marks.shouldBeNull()
            done.board[11].value shouldBe 8
            done.board.cells
                .filter { !it.notes.isEmpty() }
                .shouldBeEmpty()
        }
    },
)
