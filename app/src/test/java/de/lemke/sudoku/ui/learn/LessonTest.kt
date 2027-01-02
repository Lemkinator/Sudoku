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
import de.lemke.sudoku.engine.Rules
import de.lemke.sudoku.engine.Solutions
import de.lemke.sudoku.engine.SudokuEngine
import de.lemke.sudoku.ui.board.BoardMarks
import de.lemke.sudoku.ui.game.BoardInput
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.Selection
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private fun LessonState.enter(
    index: Int,
    digit: Int,
): LessonState = tap(InputTap.Cell(index)).tap(InputTap.Digit(digit))

private fun LessonState.enterBothNotes(): LessonState = toggleNotes().enter(15, 1).enter(15, 2)

private val atColumn = LessonState().enter(2, 1)
private val atBlock = atColumn.enter(6, 2)
private val atAll = atBlock.enter(7, 4)
private val atNotes = atAll.enter(13, 3)
private val atCleanup = atNotes.enterBothNotes()
private val atFree = atCleanup.toggleNotes().enter(11, 2)

/** A tap on a number button; the button of a complete number is off. */
private fun LessonState.press(digit: Int): LessonState = if (digit in board.completedDigits) this else tap(InputTap.Digit(digit))

private fun LessonState.canToggleNotes(): Boolean = task >= LessonTask.NOTES

/** Every state one input of the player can lead to, without the count of the replies, which never ends. */
private fun LessonState.next(): List<LessonState> =
    (
        (0..15).map { tap(InputTap.Cell(it)) } +
            (1..4).map { press(it) } +
            task.cells.map { erase(it) } +
            listOfNotNull(if (canToggleNotes()) toggleNotes() else null)
    ).map { it.copy(replyCount = 0) }

private fun reachableStates(): Set<LessonState> {
    val seen = mutableSetOf(LessonState())
    val open = ArrayDeque(seen)
    while (open.isNotEmpty()) {
        open += open.removeFirst().next().filter { it.end == null && seen.add(it) }
    }
    return seen
}

/** Does what the shown text says, and reads it again as soon as it changes. */
private fun LessonState.follow(cellFirst: Boolean): LessonState {
    val wantsNotes = task == LessonTask.NOTES
    if (canToggleNotes() && input.notesMode != wantsNotes) return toggleNotes()
    val cell = task.cells.first { !board[it].correct }
    val digit = if (wantsNotes) listOf(1, 2).first { it !in board[cell].notes } else board[cell].solution
    val first = if (cellFirst) tap(InputTap.Cell(cell)) else press(digit)
    val textChanged = first.task != task || first.end != null || first.reply !in setOf(null, reply)
    return when {
        textChanged -> first
        cellFirst -> first.press(digit)
        else -> first.tap(InputTap.Cell(cell))
    }
}

private fun LessonState.endsWhenFollowed(cellFirst: Boolean): Boolean =
    generateSequence(this) { if (it.end == null) it.follow(cellFirst) else null }.take(60).any { it.end == LessonEnd.SOLVED }

class LessonTest : ShouldSpec(
    {
        should("the puzzle has one solution, and it is the one of the lesson") {
            val puzzle = listOf(4, 2, 0, 3, 3, 0, 0, 0, 1, 4, 3, 0, 0, 0, 4, 0)
            val solution = listOf(4, 2, 1, 3, 3, 1, 2, 4, 1, 4, 3, 2, 2, 3, 4, 1)

            SudokuEngine().solve(Rules.boxes(2, 2), puzzle) shouldBe Solutions.Unique(solution)
            lessonSudoku.board.cells.map { it.value ?: 0 } shouldBe puzzle
            lessonSudoku.board.cells.map { it.solution } shouldBe solution
        }

        should("each task takes its number and hands over to the next one") {
            LessonState().task shouldBe LessonTask.ROW
            atColumn.task shouldBe LessonTask.COLUMN
            atBlock.task shouldBe LessonTask.BLOCK
            atAll.task shouldBe LessonTask.ALL
            atNotes.task shouldBe LessonTask.NOTES
            atCleanup.task shouldBe LessonTask.CLEANUP
            atFree.task shouldBe LessonTask.FREE
        }

        should("the last three numbers solve the puzzle") {
            val solved = atFree.enter(5, 1).enter(12, 2).enter(15, 1)

            solved.end shouldBe LessonEnd.SOLVED
            solved.board.completed shouldBe true
        }

        should("a number selected first enters it with one tap on the cell") {
            val next = LessonState().tap(InputTap.Digit(1)).tap(InputTap.Cell(2))

            next.task shouldBe LessonTask.COLUMN
            next.input shouldBe BoardInput()
        }

        should("each task marks the cells its text talks about") {
            LessonState().marks shouldBe BoardMarks(area = setOf(0, 1, 2, 3), target = 2)
            atColumn.marks shouldBe BoardMarks(area = setOf(2, 6, 10, 14), target = 6)
            atBlock.marks shouldBe BoardMarks(area = setOf(2, 3, 6, 7), target = 7)
            atAll.marks shouldBe BoardMarks(area = setOf(1, 5, 8, 9, 12, 13, 14, 15), target = 13)
            atNotes.marks shouldBe BoardMarks(target = 15)
            atCleanup.marks shouldBe BoardMarks(target = 11)
            atFree.marks shouldBe null
        }

        should("a tap on another cell points to the right one and selects nothing") {
            val next = LessonState().tap(InputTap.Cell(6))

            next.reply shouldBe LessonReply.Elsewhere(2)
            next.input shouldBe BoardInput()
        }

        should("the free task ignores taps on filled cells without a reply") {
            atFree.tap(InputTap.Cell(0)) shouldBe atFree
        }

        should("a wrong number stays on the board and the reply names the region of the task") {
            val wrong = LessonState().enter(2, 3)

            wrong.board[2].value shouldBe 3
            wrong.task shouldBe LessonTask.ROW
            wrong.reply shouldBe LessonReply.AlreadyIn(Region.ROW, 3)
            atColumn.enter(6, 3).reply shouldBe LessonReply.AlreadyIn(Region.COLUMN, 3)
            atBlock.enter(7, 3).reply shouldBe LessonReply.AlreadyIn(Region.BLOCK, 3)
        }

        should("the reply names the next region when the first one does not hold the number") {
            atAll.enter(13, 4).reply shouldBe LessonReply.AlreadyIn(Region.ROW, 4)
            atAll.enter(13, 2).reply shouldBe LessonReply.AlreadyIn(Region.COLUMN, 2)
            atAll.enter(13, 1).reply shouldBe LessonReply.AlreadyIn(Region.BLOCK, 1)
        }

        should("a task without a region of its own names the first region that holds the number") {
            atCleanup.toggleNotes().enter(11, 1).reply shouldBe LessonReply.AlreadyIn(Region.ROW, 1)
            atFree.enter(12, 3).reply shouldBe LessonReply.AlreadyIn(Region.ROW, 3)
        }

        should("Delete removes the notes of the selected cell") {
            val noted = atNotes.toggleNotes().enter(15, 1)

            noted
                .tap(InputTap.Cell(15))
                .tap(InputTap.Delete)
                .board[15]
                .notes shouldBe NoteMask.EMPTY
        }

        should("the right number replaces a wrong one") {
            LessonState().enter(2, 3).enter(2, 1).task shouldBe LessonTask.COLUMN
        }

        should("the same wrong number again changes nothing on the board and gets the same reply") {
            val wrong = LessonState().enter(2, 3)
            val again = wrong.enter(2, 3)

            again.board shouldBe wrong.board
            again.reply shouldBe LessonReply.AlreadyIn(Region.ROW, 3)
            again.replyCount shouldBe 2
        }

        should("a number on a cell that is right already changes nothing and gets no reply") {
            val one = atFree.enter(5, 1)

            one.enter(5, 2) shouldBe one
        }

        should("a tap that selects a cell brings the text of the task back") {
            val next = LessonState().enter(2, 3).tap(InputTap.Cell(2))

            next.reply.shouldBeNull()
            next.input.selection shouldBe Selection.Cell(2)
        }

        should("a long press erases a number of the player and nothing else") {
            val wrong = LessonState().enter(2, 3)

            wrong.erase(2) shouldBe LessonState(replyCount = 1)
            wrong.erase(0) shouldBe wrong
            LessonState().erase(2) shouldBe LessonState()
        }

        should("the notes task refuses a number while Note is off and keeps the cell selected") {
            val refused = atNotes.enter(15, 1)

            refused.reply shouldBe LessonReply.NotesOff
            refused.input.selection shouldBe Selection.Cell(15)
            refused.board shouldBe atNotes.board
        }

        should("the notes task starts with 3 and 4 complete and no number selected, so only 1 and 2 are left") {
            atNotes.board.completedDigits shouldBe setOf(3, 4)
            atNotes.input.selection.shouldBeNull()
        }

        should("the first note asks for the second one, and a removed note asks for nothing") {
            val first = atNotes.toggleNotes().enter(15, 2)

            first.reply shouldBe LessonReply.SecondNote
            first.task shouldBe LessonTask.NOTES
            first.enter(15, 2).reply.shouldBeNull()
        }

        should("the text after a first note works when the number was selected first") {
            val first = atNotes.toggleNotes().tap(InputTap.Digit(1)).tap(InputTap.Cell(15))
            first.reply shouldBe LessonReply.SecondNote

            first.tap(InputTap.Cell(15)).tap(InputTap.Digit(2)).task shouldBe LessonTask.CLEANUP
        }

        should("the texts lead to the end from every state, cell first and number first") {
            val states = reachableStates()

            states.map { it.task }.toSet() shouldBe LessonTask.entries.toSet()
            states.firstOrNull { !it.endsWhenFollowed(cellFirst = true) }.shouldBeNull()
            states.firstOrNull { !it.endsWhenFollowed(cellFirst = false) }.shouldBeNull()
        }

        should("the cleanup task refuses a note while Note is on") {
            val refused = atCleanup.enter(11, 2)

            refused.reply shouldBe LessonReply.NotesOn
            refused.board[11].notes shouldBe NoteMask.EMPTY
        }

        should("the entered 2 removes the note 2 from the cell below") {
            atCleanup.board[15].notes shouldBe NoteMask.of(1, 2)
            atFree.board[15].notes shouldBe NoteMask.of(1)
        }

        should("skip ends the lesson, and nothing changes it after that") {
            val skipped = LessonState().skip()

            skipped.end shouldBe LessonEnd.SKIPPED
            skipped.tap(InputTap.Cell(2)) shouldBe skipped
            skipped.erase(2) shouldBe skipped
            skipped.toggleNotes() shouldBe skipped
            atFree
                .enter(5, 1)
                .enter(12, 2)
                .enter(15, 1)
                .skip()
                .end shouldBe LessonEnd.SOLVED
        }
    },
)
