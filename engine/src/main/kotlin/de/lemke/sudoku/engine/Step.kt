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

/** The pattern of a step that nobody explains. */
internal val NO_PATTERN = Pattern(units = emptyList(), groups = emptyList())

/** What a [technique] finds: one digit to place, or candidates to remove. [pattern] shows why. */
internal class Step(
    val technique: Technique,
    val places: Candidate?,
    val removes: Set<Candidate>,
    val pattern: Pattern,
)

/** [step] on the notes as they stand. */
internal fun Notes.hintOf(
    step: Step,
    usesEarlierNotes: Boolean,
) = HintStep(step.technique, step.places, step.removes, step.pattern, List(rules.cellCount, ::mask), usesEarlierNotes)
