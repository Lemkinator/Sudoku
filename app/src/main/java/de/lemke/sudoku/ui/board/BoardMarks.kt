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

import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.engine.Candidate
import de.lemke.sudoku.engine.HintStep

/** How far an explanation has come: where to look, why the step holds, the step is done. */
enum class HintStage {
    LOOK,
    WHY,
    DONE,
}

/** The spot behind a note. A pattern with two groups fills one and outlines the other. */
enum class NoteSpot {
    NONE,
    FILLED,
    OUTLINED,
}

/** How the board draws one note. A [pale] one is missing in the notes of the player. */
data class NoteMark(
    val spot: NoteSpot,
    val ruledOut: Boolean,
    val pale: Boolean,
) {
    companion object {
        val PLAIN = NoteMark(NoteSpot.NONE, ruledOut = false, pale = false)
    }
}

/**
 * What an explanation shows on top of a board. [area] is where to look, [blockers] are the filled cells that prove a digit and
 * [target] is the cell that gets it. [filled] and [outlined] are the notes that prove a removal, [ruledOut] those that go.
 * [candidates] holds the notes that the explanation needs, for each cell with a marked note.
 */
data class BoardMarks(
    val area: Set<Int>,
    val blockers: Set<Int> = emptySet(),
    val filled: Set<Candidate> = emptySet(),
    val outlined: Set<Candidate> = emptySet(),
    val ruledOut: Set<Candidate> = emptySet(),
    val target: Int? = null,
    val candidates: Map<Int, NoteMask> = emptyMap(),
) {
    /** Whether the words must tell the two groups of notes apart. */
    val hasTwoGroups: Boolean get() = outlined.isNotEmpty()

    /** The cells with a mark of their own, or the area as long as there are none. */
    val markedCells: Set<Int>
        get() = (blockers + (filled + outlined + ruledOut).map { it.cell } + setOfNotNull(target)).ifEmpty { area }

    fun isReason(cell: Int): Boolean = cell in blockers || filled.any { !hasTwoGroups && it.cell == cell }

    fun digitsFilledIn(cell: Int): NoteMask = filled.digitsIn(cell)

    fun digitsOutlinedIn(cell: Int): NoteMask = outlined.digitsIn(cell)

    fun digitsRuledOutIn(cell: Int): NoteMask = ruledOut.digitsIn(cell)

    fun markedDigitsIn(cell: Int): NoteMask = (filled + outlined + ruledOut).digitsIn(cell)

    private fun Set<Candidate>.digitsIn(cell: Int): NoteMask = NoteMask.of(filter { it.cell == cell }.map { it.digit })
}

/** The marks of [step] at [stage], null once the board shows the result. */
fun marksOf(
    step: HintStep,
    stage: HintStage,
): BoardMarks? =
    when (stage) {
        HintStage.LOOK -> {
            BoardMarks(
                area =
                    step.pattern.units
                        .first()
                        .toSet(),
            )
        }

        HintStage.WHY -> {
            val groups = step.pattern.groups
            val notedCells = (groups.flatten() + step.removes).map { it.cell }.toSet()
            BoardMarks(
                area =
                    step.pattern.units
                        .flatten()
                        .toSet(),
                blockers = step.pattern.blockers,
                filled = groups.firstOrNull().orEmpty(),
                outlined = groups.getOrNull(1).orEmpty(),
                ruledOut = step.removes,
                target = step.places?.cell,
                candidates = notedCells.associateWith { NoteMask(step.candidates[it]) },
            )
        }

        HintStage.DONE -> {
            null
        }
    }
