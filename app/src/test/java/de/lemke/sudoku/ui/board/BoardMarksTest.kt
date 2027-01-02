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

package de.lemke.sudoku.ui.board

import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.engine.Candidate
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

private val BOX_1 = setOf(0, 1, 2, 9, 10, 11, 18, 19, 20)
private val BOX_3 = setOf(6, 7, 8, 15, 16, 17, 24, 25, 26)
private val COLUMN_9 = setOf(8, 17, 26, 35, 44, 53, 62, 71, 80)

private fun Board.withoutNote(
    index: Int,
    digit: Int,
) = with(index, this[index].copy(notes = this[index].notes - digit))

private fun BoardRender.cellsWithMissingNotes() = board.cells.indices.filter { !missingNotesOf(it).isEmpty() }

class BoardMarksTest : ShouldSpec(
    {
        should("mark only the first unit while the player looks for the step") {
            marksOf(POINTING.step, HintStage.LOOK) shouldBe BoardMarks(area = BOX_3)
        }

        should("mark the units, the reasons and the notes that go when it tells why") {
            val marks = marksOf(POINTING.step, HintStage.WHY)

            marks.area shouldBe BOX_3 + COLUMN_9
            marks.filled shouldBe notesOf(8, 8, 26)
            marks.outlined.shouldBeEmpty()
            marks.ruledOut shouldBe notesOf(8, 35, 53)
            marks.blockers.shouldBeEmpty()
            marks.target.shouldBeNull()
        }

        should("mark the filled cells that prove a single and the cell that gets the digit") {
            marksOf(HIDDEN_SINGLE.step, HintStage.WHY) shouldBe BoardMarks(area = BOX_1, blockers = setOf(6, 23, 37), target = 11)
        }

        should("fill one color of a coloring and outline the other") {
            val marks = marksOf(COLORING.step, HintStage.WHY)

            setOf(marks.filled, marks.outlined) shouldBe setOf(notesOf(7, 10, 76), notesOf(7, 18, 73))
            marks.ruledOut shouldBe notesOf(7, 22)
        }

        should("mark only the changed cells once the step is done") {
            marksOf(POINTING.step, HintStage.DONE) shouldBe BoardMarks(changed = setOf(35, 53))
            marksOf(HIDDEN_SINGLE.step, HintStage.DONE) shouldBe BoardMarks(changed = setOf(11))
            BoardMarks(area = BOX_1, changed = setOf(35, 53)).markedCells shouldBe setOf(35, 53)
        }

        should("name its marks part by part") {
            val marks =
                BoardMarks(
                    area = BOX_1,
                    blockers = setOf(6),
                    filled = notesOf(4, 10),
                    outlined = notesOf(7, 10),
                    ruledOut = notesOf(7, 22),
                    target = 11,
                )

            marks.of(MarkPart.AREA) shouldBe listOf(Mark.Area)
            marks.of(MarkPart.REASONS) shouldBe
                listOf(
                    Mark.Number(6),
                    Mark.Note(Candidate(10, 4), NoteSpot.FILLED),
                    Mark.Note(Candidate(10, 7), NoteSpot.OUTLINED),
                )
            marks.of(MarkPart.RESULT) shouldBe listOf(Mark.RuledOut(Candidate(22, 7)), Mark.Ring(11))
            BoardMarks().of(MarkPart.AREA).shouldBeEmpty()
        }

        should("give the area and the target their tones and leave the blockers to their discs") {
            val render = HIDDEN_SINGLE.render(HintStage.WHY)

            listOf(0, 6, 11, 3, 8).map(render::toneOf) shouldBe
                listOf(CellTone.PEER, CellTone.NONE, CellTone.SELECTED, CellTone.BOX_TINT, CellTone.NONE)
            render.ringed shouldBe setOf(11)
        }

        should("show no ring while no mark has a target") {
            BoardRender(POINTING.board, selected = 5, marks = marksOf(POINTING.step, HintStage.WHY)).ringed.shouldBeEmpty()
        }

        should("hide the selection of the player behind the marks and show it again without") {
            val highlights = BoardRender(HIDDEN_SINGLE.board, selected = 40, showPeers = true)
            val marked = highlights.copy(marks = marksOf(HIDDEN_SINGLE.step, HintStage.WHY))
            val plain = HIDDEN_SINGLE.render(HintStage.WHY, HIDDEN_SINGLE.board)
            val cells = HIDDEN_SINGLE.board.cells.indices

            cells.map(marked::toneOf) shouldBe cells.map(plain::toneOf)
            marked.ringed shouldBe setOf(11)
            marked.selected shouldBe 40

            val unmarked = marked.copy(marks = null)
            listOf(40, 37, 11).map(unmarked::toneOf) shouldBe listOf(CellTone.SELECTED, CellTone.PEER, CellTone.NONE)
            unmarked.ringed shouldBe setOf(40)
        }

        should("keep the highlighted digit visible beside the marks") {
            val render = BoardRender(HIDDEN_SINGLE.board, highlightedDigit = 5, marks = BoardMarks(area = BOX_3, target = 11))

            listOf(3, 6, 16).map(render::toneOf) shouldBe listOf(CellTone.SAME_DIGIT, CellTone.PEER, CellTone.SAME_DIGIT)
            render.isEmphasizedNote(5) shouldBe true
        }

        should("show the notes that the player lacks pale") {
            val board = POINTING.noted(8, 53)
            val render = POINTING.render(HintStage.WHY, board)

            render.board shouldBeSameInstanceAs board
            render.cellsWithMissingNotes() shouldBe listOf(8, 53)
            render.missingNotesOf(8) shouldBe NoteMask.of(7, 8)
            render.missingNotesOf(53) shouldBe NoteMask.of(2, 3, 6, 8)
            render.markOf(8, 8) shouldBe NoteMark(NoteSpot.FILLED, ruledOut = false, pale = true)
            render.markOf(26, 8) shouldBe NoteMark(NoteSpot.FILLED, ruledOut = false, pale = false)
            render.markOf(53, 2) shouldBe NoteMark(NoteSpot.NONE, ruledOut = false, pale = true)
            render.markOf(35, 8) shouldBe NoteMark(NoteSpot.NONE, ruledOut = true, pale = false)
        }

        should("show only the lacking half of the notes pale") {
            val render = POINTING.render(HintStage.WHY, POINTING.noted().withoutNote(53, 2).withoutNote(53, 8))

            render.notesOf(53) shouldBe NoteMask.of(2, 3, 6, 8)
            render.missingNotesOf(53) shouldBe NoteMask.of(2, 8)
        }

        should("hide a note of the player that is ruled out already") {
            val board = POINTING.noted()
            val withOldNote = board.with(35, board[35].copy(notes = NoteMask.of(3, 5, 8)))

            POINTING.render(HintStage.WHY, withOldNote).notesOf(35) shouldBe NoteMask.of(3, 8)
        }

        should("show the notes of the player in a cell without a marked note") {
            val board = POINTING.noted()
            val withOwnNote = board.with(3, board[3].copy(notes = NoteMask.of(1)))

            val render = POINTING.render(HintStage.WHY, withOwnNote)

            render.notesOf(3) shouldBe NoteMask.of(1)
            render.markOf(3, 1) shouldBe NoteMark.PLAIN
        }

        should("show no pale note before the reason and after the step") {
            listOf(HintStage.LOOK, HintStage.DONE).forEach { stage ->
                POINTING.render(stage, POINTING.board).cellsWithMissingNotes().shouldBeEmpty()
            }
        }

        should("show only the marked notes of a marked cell on 16x16, large") {
            val render = KITE_16.render(HintStage.WHY, KITE_16.noted(191))

            listOf(191, 127).map(render::notesOf) shouldBe listOf(NoteMask.of(2), NoteMask.of(2))
            render.missingNotesOf(191) shouldBe NoteMask.of(2)
            render.notesOf(1) shouldBe KITE_16.noted()[1].notes
            listOf(191, 127, 1).map(render::hasBigNotes) shouldBe listOf(true, true, false)
        }

        should("keep the notes small on 16x16 without a marked note and on every smaller board") {
            KITE_16.render(HintStage.LOOK).hasBigNotes(191) shouldBe false
            BoardRender(KITE_16.noted()).hasBigNotes(191) shouldBe false
            POINTING.render(HintStage.WHY).hasBigNotes(8) shouldBe false
        }
    },
)
