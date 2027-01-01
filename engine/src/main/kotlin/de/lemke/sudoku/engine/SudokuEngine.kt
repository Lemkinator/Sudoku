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

private const val SOLUTIONS_TO_TELL_APART = 2

private class Try(
    val puzzle: Generated,
    val rating: Rating,
)

private fun Level.fits(rating: Rating) = rating.hardest >= easiest && rating.effort in leastEffort..mostEffort

class SudokuEngine internal constructor(
    private val limits: Limits,
) {
    constructor() : this(Limits())

    /**
     * Makes a puzzle with one solution. It aims for [givens] clues and can end with more. The same [seed] gives the same puzzle on every
     * device. [checkCancelled] runs at every search state and before every clue removal; what it throws leaves this call.
     */
    internal fun generate(
        rules: Rules,
        givens: Int,
        seed: Long,
        checkCancelled: () -> Unit = {},
    ): Generated {
        require(givens in 0..rules.cellCount) { "A board of ${rules.cellCount} cells cannot have $givens givens" }
        val random = SplitMix64(seed)
        val board = BoardFactory(limits).create(rules, random, checkCancelled)
        val removal = ClueRemoval(rules, limits).remove(board, givens, random, checkCancelled)
        return Generated(board.toList(), removal.givens)
    }

    /**
     * Makes a puzzle with one solution of the level [wanted] of [levels]. It tries one puzzle after another until one fits. If none does,
     * it returns the one with the hardest step, and as its level the hardest one up to [wanted] that has this step. The same [seed]
     * gives the same puzzle on every device. [checkCancelled] runs as in the other calls and before every search for a step.
     *
     * The first of [levels] starts at the first technique, and none starts more than one technique above the end of the one before.
     */
    fun generate(
        rules: Rules,
        levels: List<Level>,
        wanted: Int,
        seed: Long,
        checkCancelled: () -> Unit = {},
    ): LeveledPuzzle {
        require(wanted in levels.indices) { "There is no level $wanted among ${levels.size}" }
        val level = levels[wanted]
        var hardestMiss: Try? = null
        for (next in generateSequence(seed) { SplitMix64(it).next() }.take(limits.tries)) {
            val attempt = attempt(rules, level, next, checkCancelled) ?: continue
            if (level.fits(attempt.rating)) return LeveledPuzzle(attempt.puzzle, wanted)
            if (hardestMiss == null || attempt.rating.hardest > hardestMiss.rating.hardest) hardestMiss = attempt
        }
        val miss = checkNotNull(hardestMiss) { "No puzzle of level $wanted within ${limits.tries} tries" }
        return LeveledPuzzle(miss.puzzle, (wanted downTo 0).first { levels[it].easiest <= miss.rating.hardest })
    }

    /** A puzzle with its rating, null if it has too many givens or needs a step beyond the hardest of [level]. */
    private fun attempt(
        rules: Rules,
        level: Level,
        seed: Long,
        checkCancelled: () -> Unit,
    ): Try? {
        val generated = generate(rules, level.givens, seed, checkCancelled)
        if (generated.givens.size > level.mostGivens) return null
        val puzzle = generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 }
        return rate(rules, puzzle, level.hardest, checkCancelled)?.let { Try(generated, it) }
    }

    /**
     * The next step for the player of [board], null if it is complete or if its puzzle needs more than the techniques here. A digit
     * comes before a removal, and an easy technique before a hard one. A removal that the notes of the player already show is done and
     * does not come again. A technique that assumes a single solution is left out if the givens have several. Among the steps of one
     * technique the first is one that changes the cell [near]. [checkCancelled] runs before every search for steps and while the
     * solutions are counted; what it throws leaves this call.
     */
    fun hint(
        rules: Rules,
        board: PlayedBoard,
        near: Int?,
        checkCancelled: () -> Unit = {},
    ): HintStep? {
        requireBoard(rules, board.givens)
        requireBoard(rules, board.digits)
        require(board.notes.size == rules.cellCount) { "There are notes for ${board.notes.size} cells, the board has ${rules.cellCount}" }
        return HintSearch(rules, board, near, checkCancelled) {
            solve(rules, board.givens, checkCancelled) is Solutions.Unique
        }.next()
    }

    /**
     * Every step that [technique] offers now, each with its reason. [digits] holds one correct digit per cell, 0 for an empty cell. The
     * notes are those that [digits] leave.
     */
    fun steps(
        rules: Rules,
        digits: List<Int>,
        technique: Technique,
    ): List<HintStep> {
        requireBoard(rules, digits)
        val notes = Notes(rules, digits, explain = true)
        return notes.steps(technique).map { notes.hintOf(it, usesEarlierNotes = false) }
    }

    /**
     * Tells how many ways [puzzle] can be completed. It holds one digit per cell, 0 for an empty cell. [checkCancelled] runs at every
     * search state; what it throws leaves this call.
     */
    fun solve(
        rules: Rules,
        puzzle: List<Int>,
        checkCancelled: () -> Unit = {},
    ): Solutions {
        requireBoard(rules, puzzle)
        val candidates = IntArray(puzzle.size) { if (puzzle[it] == 0) rules.allDigits else 1 shl puzzle[it].dec() }
        val outcome = Search(rules).run(candidates, SOLUTIONS_TO_TELL_APART, limits.solveNodes, checkCancelled)
        return when {
            outcome.solutions >= SOLUTIONS_TO_TELL_APART -> Solutions.Multiple
            outcome.limitHit -> Solutions.Undecided
            else -> outcome.board?.let { Solutions.Unique(it.toList()) } ?: Solutions.None
        }
    }

    private fun requireBoard(
        rules: Rules,
        puzzle: List<Int>,
    ) {
        require(puzzle.size == rules.cellCount) { "The puzzle has ${puzzle.size} cells, the board ${rules.cellCount}" }
        require(puzzle.all { it in 0..rules.digits }) { "The puzzle holds a digit outside 0..${rules.digits}" }
    }
}
