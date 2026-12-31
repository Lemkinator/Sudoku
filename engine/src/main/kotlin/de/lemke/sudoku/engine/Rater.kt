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

/**
 * Solves [puzzle], which must have one solution, with the easiest steps there are, all of one technique at a time. A step counts its
 * cost divided by the number of places that offer it. Null if it needs more than [hardest]. [checkCancelled] runs before every
 * search for steps. The steps hold only on a board that can still be solved: a wrong digit in [puzzle] breaks them.
 */
internal fun rate(
    rules: Rules,
    puzzle: List<Int>,
    hardest: Technique = Technique.entries.last(),
    checkCancelled: () -> Unit = {},
): Rating? {
    val notes = Notes(rules, puzzle)
    val allowed = Technique.entries.subList(0, hardest.ordinal + 1)
    var needed = Technique.FULL_HOUSE
    var effort = 0.0
    while (!notes.isComplete) {
        val steps = notes.easiestSteps(allowed, checkCancelled).ifEmpty { return null }
        val technique = steps.first().technique
        effort += technique.cost * (1..steps.size).sumOf { 1.0 / it }
        needed = maxOf(needed, technique)
        steps.forEach(notes::apply)
    }
    return Rating(needed, effort)
}

/** Every step of the first of [techniques] that offers one. */
internal fun Notes.easiestSteps(
    techniques: List<Technique>,
    checkCancelled: () -> Unit,
): List<Step> =
    techniques
        .firstNotNullOfOrNull { technique ->
            checkCancelled()
            steps(technique).ifEmpty { null }
        }.orEmpty()
