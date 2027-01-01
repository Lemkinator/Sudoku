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

private val PLACING = Technique.entries.filter { it <= Technique.NAKED_SINGLE }
private val REMOVING = Technique.entries - PLACING.toSet()

/** They rule out what gives the puzzle a second solution, so they prove nothing for one that has several. */
private val ASSUMING_ONE_SOLUTION =
    setOf(Technique.UNIQUE_RECTANGLE_1, Technique.UNIQUE_RECTANGLES_2_TO_6, Technique.HIDDEN_RECTANGLE, Technique.BUG_PLUS_ONE)

/**
 * Finds the next step for a player. What the player noted proves nothing: it only tells which of the proven removals are done, so a
 * wrong note leads to no wrong step. [hasOneSolution] is asked only when a step depends on it.
 */
internal class HintSearch(
    private val rules: Rules,
    private val board: PlayedBoard,
    near: Int?,
    private val checkCancelled: () -> Unit,
    hasOneSolution: () -> Boolean,
) {
    private val hasOneSolution by lazy(LazyThreadSafetyMode.NONE, hasOneSolution)

    private val order: Comparator<Step> =
        compareBy(
            { step -> step.changes.none { it.cell == near } },
            { step -> step.changes.map { it.cell }.min() },
            { step -> step.changes.map { it.digit }.min() },
            { step -> step.changes.size },
            { step ->
                step.changes
                    .map { it.cell * rules.digits + it.digit }
                    .sorted()
                    .toString()
            },
        )

    /**
     * A digit can take a pattern away, and the notes it had ruled out come back with a fresh start. If that leaves no step, the
     * removals on the way from the givens stand in for them.
     */
    fun next(): HintStep? =
        search(ruledOut = emptySet(), usesEarlierNotes = false)
            ?: removalsFromGivens().takeIf { it.isNotEmpty() }?.let { search(it, usesEarlierNotes = true) }

    private fun search(
        ruledOut: Set<Candidate>,
        usesEarlierNotes: Boolean,
    ): HintStep? {
        val notes = Notes(rules, board.digits, explain = true)
        notes.ruleOut(ruledOut)
        var offered = notes.easiestSteps(PLACING, checkCancelled)
        while (offered.isEmpty()) {
            val removals = REMOVING.map { technique -> notes.easiestSteps(listOf(technique), checkCancelled) }.filter { it.isNotEmpty() }
            val done = removals.flatten().filter { isDone(it) && holds(it.technique) }
            done.forEach(notes::apply)
            offered =
                if (done.isEmpty()) {
                    removals.firstOrNull { holds(it.first().technique) } ?: return null
                } else {
                    notes.easiestSteps(PLACING, checkCancelled)
                }
        }
        return notes.hintOf(offered.minWith(order), usesEarlierNotes)
    }

    private fun holds(technique: Technique): Boolean = technique !in ASSUMING_ONE_SOLUTION || hasOneSolution

    private fun isDone(removal: Step): Boolean =
        removal.removes.all { (cell, digit) -> board.notes[cell] != 0 && board.notes[cell] and bit(digit) == 0 }

    private fun removalsFromGivens(): Set<Candidate> {
        val notes = Notes(rules, board.givens)
        return generateSequence { notes.easiestProvenSteps()?.onEach(notes::apply) }
            .flatten()
            .flatMap { it.removes }
            .toSet()
    }

    private fun Notes.easiestProvenSteps(): List<Step>? =
        Technique.entries.firstNotNullOfOrNull { technique ->
            easiestSteps(listOf(technique), checkCancelled).takeIf { it.isNotEmpty() && holds(technique) }
        }
}

private val Step.changes: Collection<Candidate> get() = if (places != null) listOf(places) else removes
