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

data class Candidate(
    val cell: Int,
    val digit: Int,
)

/**
 * Why a step holds. [units] tells where to look, the best place first. [groups] holds the candidates that prove it: a chain or a
 * coloring splits them by turn, a finned fish into fish and fins. [blockers] are the filled cells that prove a single.
 */
class Pattern(
    val units: List<List<Int>>,
    val groups: List<Set<Candidate>>,
    val blockers: Set<Int> = emptySet(),
)

/**
 * A step with its reason: it either [places] a digit or [removes] candidates. [candidates] holds the notes of each cell before the
 * step, bit `digit - 1` for each digit and 0 for a filled cell. [usesEarlierNotes] tells that [candidates] also lack digits which
 * only steps on the way from the givens ruled out.
 */
class HintStep(
    val technique: Technique,
    val places: Candidate?,
    val removes: Set<Candidate>,
    val pattern: Pattern,
    val candidates: List<Int>,
    val usesEarlierNotes: Boolean,
)
