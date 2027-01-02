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
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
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
        StrategyPage.REMOTE_PAIRS to
            Told(
                units = listOf(block(3), column(9), row(5), block(4), column(1)),
                removes = notes(5, "r2c2") + notes(8, "r2c2"),
                reasons = notes(5, "r2c8", "r5c9", "r6c1") + notes(8, "r2c8", "r5c9", "r6c1"),
                outlined = notes(5, "r1c1", "r3c9", "r5c3") + notes(8, "r1c1", "r3c9", "r5c3"),
            ),
        StrategyPage.SIMPLE_COLORING to
            Told(
                units = listOf(column(2), block(1), row(9)),
                removes = notes(7, "r3c5"),
                reasons = notes(7, "r3c1", "r9c2"),
                outlined = notes(7, "r2c2", "r9c5"),
            ),
        StrategyPage.EMPTY_RECTANGLE to
            Told(
                units = listOf(block(6), column(1)),
                removes = notes(6, "r9c9"),
                reasons = notes(6, "r4c9", "r5c7", "r5c9"),
                outlined = notes(6, "r5c1", "r9c1"),
            ),
        StrategyPage.XY_CHAIN to
            Told(
                units = listOf(column(2), row(9), column(7)),
                removes = notes(6, "r4c1", "r4c2", "r6c9"),
                reasons = notes(6, "r6c2") + notes(9, "r6c2") + notes(1, "r9c7") + notes(8, "r9c7"),
                outlined = notes(1, "r4c7") + notes(6, "r4c7") + notes(8, "r9c2") + notes(9, "r9c2"),
            ),
        StrategyPage.UNIQUE_RECTANGLE_1 to
            Told(
                units = listOf(row(4), row(5), column(6), column(7)),
                removes = notes(3, "r4c6") + notes(7, "r4c6"),
                reasons = notes(3, "r4c6", "r4c7", "r5c6", "r5c7") + notes(7, "r4c6", "r4c7", "r5c6", "r5c7"),
                outlined = notes(1, "r4c6"),
            ),
        StrategyPage.UNIQUE_RECTANGLES_2_TO_6 to
            Told(
                units = listOf(row(3), row(8), column(4), column(6)),
                removes = notes(9, "r1c6", "r3c1"),
                reasons = notes(5, "r3c4", "r3c6", "r8c4", "r8c6") + notes(7, "r3c4", "r3c6", "r8c4", "r8c6"),
                outlined = notes(9, "r3c4", "r3c6"),
            ),
        StrategyPage.HIDDEN_RECTANGLE to
            Told(
                units = listOf(row(5), row(7), column(7), column(8)),
                removes = notes(3, "r7c8"),
                reasons = notes(3, "r5c7", "r5c8", "r7c7", "r7c8") + notes(7, "r5c7", "r5c8", "r7c7", "r7c8"),
                outlined = notes(8, "r5c8") + notes(9, "r7c7", "r7c8"),
            ),
        StrategyPage.BUG_PLUS_ONE to
            Told(
                units = listOf(block(5), row(6), column(5)),
                removes = notes(2, "r6c5") + notes(4, "r6c5"),
                reasons = notes(8, "r6c5"),
            ),
        StrategyPage.FINNED_FISH to
            Told(
                units = listOf(row(3), row(7), column(5), column(9)),
                removes = notes(4, "r9c5"),
                reasons = notes(4, "r3c5", "r3c9", "r7c5", "r7c9"),
                outlined = notes(4, "r7c4"),
            ),
        StrategyPage.NAKED_QUAD to
            Told(
                units = listOf(block(3)),
                removes = notes(3, "r1c7", "r2c7", "r2c8") + notes(9, "r1c7") + notes(6, "r2c7", "r2c8", "r3c7"),
                reasons =
                    notes(3, "r1c8", "r1c9", "r2c9") + notes(6, "r2c9", "r3c9") + notes(7, "r1c9", "r3c9") + notes(9, "r1c8", "r1c9"),
            ),
        StrategyPage.HIDDEN_QUAD to
            Told(
                units = listOf(block(7)),
                removes = notes(2, "r7c1") + notes(6, "r7c1", "r8c1") + notes(7, "r7c1", "r7c3") + notes(4, "r7c3", "r8c3"),
                reasons = notes(1, "r7c1", "r8c1") + notes(3, "r7c3", "r8c3") + notes(8, "r7c1", "r7c3") + notes(9, "r8c1", "r8c3"),
            ),
        StrategyPage.JELLYFISH to
            Told(
                units = listOf(row(2), row(4), row(5), row(8), column(1), column(2), column(6), column(9)),
                removes = notes(7, "r1c2", "r3c1", "r3c2", "r6c1", "r6c6", "r7c1"),
                reasons =
                    notes(7, "r2c1", "r2c2", "r2c6", "r4c2", "r4c6", "r4c9") +
                        notes(7, "r5c1", "r5c2", "r5c6", "r5c9", "r8c2", "r8c9"),
            ),
    )

private val StrategyPage.stepExample: StepExample get() = example.shouldBeInstanceOf<StepExample>()

private fun StrategyPage.marks(stage: SceneStage): BoardMarks = stepExample.render(stage).marks.shouldNotBeNull()

/** The cells of [unit] that still hold a note of [digit] after the step. */
private fun StrategyPage.placesAfter(
    digit: Int,
    unit: List<Int>,
): List<Int> = unit.filter { digit in stepExample.render(SceneStage.DONE).board[it].notes }

class StrategyPagesTest : ShouldSpec(
    {
        should("explain 28 strategies and the links between notes in six groups, from easy to hard") {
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
                    StrategyGroup.LINKS to
                        listOf(
                            StrategyPage.LINKS,
                            StrategyPage.REMOTE_PAIRS,
                            StrategyPage.SIMPLE_COLORING,
                            StrategyPage.EMPTY_RECTANGLE,
                            StrategyPage.XY_CHAIN,
                        ),
                    StrategyGroup.ONE_SOLUTION to
                        listOf(
                            StrategyPage.UNIQUE_RECTANGLE_1,
                            StrategyPage.UNIQUE_RECTANGLES_2_TO_6,
                            StrategyPage.HIDDEN_RECTANGLE,
                            StrategyPage.BUG_PLUS_ONE,
                        ),
                    StrategyGroup.RARE to
                        listOf(
                            StrategyPage.FINNED_FISH,
                            StrategyPage.NAKED_QUAD,
                            StrategyPage.HIDDEN_QUAD,
                            StrategyPage.JELLYFISH,
                        ),
                )
            StrategyPage.entries.map { it.group } shouldBe StrategyPage.entries.map { it.group }.sorted()
        }

        should("find the page of a technique") {
            StrategyPage.of(Technique.BOX_SINGLE) shouldBe StrategyPage.HIDDEN_SINGLE
            StrategyPage.of(Technique.LINE_SINGLE) shouldBe StrategyPage.HIDDEN_SINGLE
            StrategyPage.of(Technique.CLAIMING) shouldBe StrategyPage.CLAIMING
        }

        should("explain each technique on exactly one page") {
            StrategyPage.entries.flatMap { it.techniques } shouldContainExactlyInAnyOrder Technique.entries
        }

        should("tell only of the strategies for one solution that they need it") {
            StrategyPage.entries.filter { it.needsOneSolution }.flatMap { it.techniques } shouldContainExactlyInAnyOrder
                listOf(
                    Technique.UNIQUE_RECTANGLE_1,
                    Technique.UNIQUE_RECTANGLES_2_TO_6,
                    Technique.HIDDEN_RECTANGLE,
                    Technique.BUG_PLUS_ONE,
                )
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

            should("tell the page $page in three to five scenes") {
                example.scenes.size shouldBeInRange 3..5
            }

            should("show no pale note on the page $page") {
                example.scenes.indices.forEach { scene ->
                    val render = example.render(scene)
                    render.board.cells.indices
                        .filter { !render.missingNotesOf(it).isEmpty() }
                        .shouldBeEmpty()
                }
            }
        }

        StrategyPage.entries.filter { it.example is StepExample }.forEach { page ->
            val example = page.stepExample

            should("show a step of its own technique that fits the solution on the page $page") {
                val step = example.step

                step.technique shouldBeIn page.techniques
                step.places?.let { example.solution[it.cell].digitToInt() shouldBe it.digit }
                step.removes.filter { example.solution[it.cell].digitToInt() == it.digit }.shouldBeEmpty()
            }

            should("end the scenes of the page $page with the result") {
                example.scenes.map { it.stage } shouldBe example.scenes.map { it.stage }.sorted()
                example.scenes.filter { it.stage == SceneStage.DONE } shouldBe listOf(example.scenes.last())
            }
        }

        should("explain the links between notes without a technique") {
            StrategyPage.entries.filter { it.techniques.isEmpty() } shouldBe listOf(StrategyPage.LINKS)
            StrategyPage.LINKS.example.shouldBeInstanceOf<HandMarkedExample>()
        }

        should("mark every place of the 7 in the lines that the page about links names") {
            val example = StrategyPage.LINKS.example
            val (strong, weak) = listOf(0, 1).map { example.render(it).marks.shouldNotBeNull() }

            strong.area shouldBe column(2).toSet()
            strong.filled shouldBe notes(7, "r2c2", "r9c2")
            weak.area shouldBe row(3).toSet()
            weak.filled shouldBe notes(7, "r3c1", "r3c5", "r3c7")
            listOf(strong, weak).forEach { marks ->
                val board = example.render(0).board
                marks.area.filter { 7 in board[it].notes } shouldBe marks.filled.map { it.cell }
                marks.outlined.shouldBeEmpty()
            }
        }

        should("mark both notes of a cell as a strong link") {
            val render = StrategyPage.LINKS.example.render(2)
            val marks = render.marks.shouldNotBeNull()

            marks.area shouldBe cellsOf("r9c5").toSet()
            marks.filled shouldBe notes(5, "r9c5") + notes(7, "r9c5")
            render.board[76].notes shouldBe NoteMask.of(5, 7)
        }

        should("join the strong links to a chain whose ends are never wrong together") {
            val example = StrategyPage.LINKS.example
            val chain = example.render(3).marks.shouldNotBeNull()
            val ends = example.render(4).marks.shouldNotBeNull()
            val coloring = StrategyPage.SIMPLE_COLORING.stepExample

            chain.area shouldBe (block(1) + column(2) + row(9)).toSet()
            listOf(chain.filled, chain.outlined) shouldBe coloring.step.pattern.groups
            ends.filled shouldBe notes(7, "r3c1")
            ends.outlined shouldBe notes(7, "r9c5")
            ends.area shouldBe cellsOf("r3c1", "r9c5").toSet()
            example.cellsOf(3) shouldBe cellsOf("r2c2", "r3c1", "r9c2", "r9c5")
            example.cellsOf(4) shouldBe cellsOf("r3c1", "r9c5")
            example.position shouldBe coloring.position
        }

        should("place the 7 into the last free cell of the third column") {
            StrategyPage.FULL_HOUSE.stepExample.step.places shouldBe Candidate(29, 7)
            StrategyPage.FULL_HOUSE.stepExample.step.pattern.units shouldContainExactly listOf(column(3))
        }

        should("place the 8 of the first block, which three other 8s block") {
            val step = StrategyPage.HIDDEN_SINGLE.stepExample.step

            step.places shouldBe Candidate(11, 8)
            step.pattern.units shouldContainExactly listOf(block(1))
            step.pattern.blockers shouldBe cellsOf("r1c7", "r3c6", "r5c2").toSet()
            NoteMask(step.candidates[11]) shouldBe NoteMask.of(7, 8)
        }

        should("place the 4 into a cell that sees the eight other digits") {
            val step = StrategyPage.NAKED_SINGLE.stepExample.step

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
                val step = page.stepExample.step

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
                StrategyPage.REMOTE_PAIRS to mapOf("r2c2" to 1),
                StrategyPage.SIMPLE_COLORING to mapOf("r3c5" to 6),
                StrategyPage.EMPTY_RECTANGLE to mapOf("r9c9" to 9),
                StrategyPage.XY_CHAIN to mapOf("r4c1" to 5, "r4c2" to 3, "r6c9" to 1),
                StrategyPage.UNIQUE_RECTANGLE_1 to mapOf("r4c6" to 1),
                StrategyPage.BUG_PLUS_ONE to mapOf("r6c5" to 8),
                StrategyPage.FINNED_FISH to mapOf("r9c5" to 8),
            ).forEach { (page, lastNotes) ->
                val board = page.stepExample.render(SceneStage.DONE).board
                withClue(page) {
                    board.cells.indices.filter { board[it].notes.count == 1 } shouldBe cellsOf(*lastNotes.keys.toTypedArray())
                    lastNotes.forEach { (name, digit) -> board[cellsOf(name).single()].notes shouldBe NoteMask.of(digit) }
                }
            }
            StrategyPage.X_WING.placesAfter(5, row(4)) shouldBe cellsOf("r4c5")
            StrategyPage.XY_WING.placesAfter(2, block(7)) shouldBe cellsOf("r7c2")
            StrategyPage.W_WING.placesAfter(8, row(6)) shouldBe cellsOf("r6c4")
            StrategyPage.UNIQUE_RECTANGLES_2_TO_6.placesAfter(9, block(1)) shouldBe cellsOf("r2c1")
            StrategyPage.HIDDEN_RECTANGLE.placesAfter(3, row(7)) shouldBe cellsOf("r7c5", "r7c7")
            StrategyPage.NAKED_QUAD.placesAfter(6, column(8)) shouldBe cellsOf("r6c8")
            StrategyPage.HIDDEN_QUAD.placesAfter(4, column(3)) shouldBe cellsOf("r2c3")
        }

        should("fill the board of the page about BUG+1 with naked singles") {
            val steps =
                generateSequence(
                    StrategyPage.BUG_PLUS_ONE.stepExample
                        .render(SceneStage.DONE)
                        .board.cells
                        .map { it.value to it.notes },
                ) { cells ->
                    val single = cells.indices.firstOrNull { cells[it].second.count == 1 } ?: return@generateSequence null
                    val digit = (1..9).single { it in cells[single].second }
                    val units = (1..9).flatMap { listOf(row(it), column(it), block(it)) }.filter { single in it }.flatten()
                    cells.mapIndexed { index, (value, notes) ->
                        when (index) {
                            single -> digit to NoteMask.of()
                            in units -> value to notes - digit
                            else -> value to notes
                        }
                    }
                }

            steps.last().joinToString("") { it.first.toString() } shouldBe StrategyPage.BUG_PLUS_ONE.example.solution
        }

        should("open what the last scenes of the note pages promise") {
            StrategyPage.POINTING.placesAfter(8, row(4)) shouldBe cellsOf("r4c7")
            StrategyPage.NAKED_PAIR.stepExample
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
            val done = page.stepExample.render(SceneStage.DONE)
            done.marks shouldBe BoardMarks(changed = setOf(35, 53))
            done.board[35].notes shouldBe NoteMask.of(3)
            done.board[53].notes shouldBe NoteMask.of(2, 3, 6)
        }

        should("move the marks of a single on from the blockers to the digit") {
            val page = StrategyPage.HIDDEN_SINGLE

            page.marks(SceneStage.REASON).target.shouldBeNull()
            page.marks(SceneStage.RESULT).target shouldBe 11
            page.stepExample
                .render(SceneStage.RESULT)
                .board[11]
                .value
                .shouldBeNull()
            val done = page.stepExample.render(SceneStage.DONE)
            done.marks shouldBe BoardMarks(changed = setOf(11))
            done.board[11].value shouldBe 8
            done.board.cells
                .filter { !it.notes.isEmpty() }
                .shouldBeEmpty()
        }
    },
)
