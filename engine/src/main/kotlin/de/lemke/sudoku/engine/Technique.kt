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

/** The ways to find a step, easiest first; [cost] weighs a step in the effort of a puzzle. */
enum class Technique(
    internal val cost: Int,
) {
    FULL_HOUSE(cost = 1),
    BOX_SINGLE(cost = 1),
    LINE_SINGLE(cost = 3),
    NAKED_SINGLE(cost = 5),
    POINTING(cost = 5),
    CLAIMING(cost = 5),
    NAKED_PAIR(cost = 5),
    HIDDEN_PAIR(cost = 5),
    NAKED_TRIPLE(cost = 5),
    HIDDEN_TRIPLE(cost = 5),
    NAKED_QUAD(cost = 10),
    HIDDEN_QUAD(cost = 10),
}
