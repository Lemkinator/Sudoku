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
    X_WING(cost = 5),
    SKYSCRAPER(cost = 5),
    TWO_STRING_KITE(cost = 5),
    XY_WING(cost = 5),
    W_WING(cost = 10),
    SWORDFISH(cost = 10),
    UNIQUE_RECTANGLE_1(cost = 10),
    NAKED_QUAD(cost = 10),
    HIDDEN_QUAD(cost = 10),
    XYZ_WING(cost = 10),
    SIMPLE_COLORING(cost = 10),
    REMOTE_PAIRS(cost = 10),
    EMPTY_RECTANGLE(cost = 10),
    UNIQUE_RECTANGLES_2_TO_6(cost = 10),
    HIDDEN_RECTANGLE(cost = 10),
    BUG_PLUS_ONE(cost = 10),
    JELLYFISH(cost = 10),
    FINNED_FISH(cost = 10),
    XY_CHAIN(cost = 10),
}
