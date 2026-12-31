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

/** The levels of 4x4, the easiest first. */
val LEVELS_4X4: List<Level> =
    listOf(
        Level(
            givens = 10,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 3.3,
            mostEffort = 4.3,
        ),
        Level(
            givens = 9,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 3.8,
            mostEffort = 4.8,
        ),
        Level(
            givens = 7,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 5.2,
            mostEffort = 7.0,
        ),
        Level(
            givens = 6,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 5.3,
            mostEffort = 7.7,
        ),
        Level(
            givens = 4,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 4.8,
            mostEffort = 8.8,
        ),
    )

/** The levels of 6x6, the easiest first. */
val LEVELS_6X6: List<Level> =
    listOf(
        Level(
            givens = 23,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 6.2,
            mostEffort = 9.0,
        ),
        Level(
            givens = 19,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 7.2,
            mostEffort = 11.5,
        ),
        Level(
            givens = 15,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 10.2,
            mostEffort = 15.0,
        ),
        Level(
            givens = 11,
            easiest = Technique.LINE_SINGLE,
            hardest = Technique.LINE_SINGLE,
            leastEffort = 19.7,
            mostEffort = 23.7,
        ),
        Level(
            givens = 9,
            mostGivens = 10,
            easiest = Technique.NAKED_SINGLE,
            hardest = Technique.XY_CHAIN,
            leastEffort = 26.8,
            mostEffort = 48.0,
        ),
    )

/** The levels of 9x9, the easiest first. */
val LEVELS_9X9: List<Level> =
    listOf(
        Level(
            givens = 50,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 10.1,
            mostEffort = 15.8,
        ),
        Level(
            givens = 40,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.LINE_SINGLE,
            leastEffort = 16.5,
            mostEffort = 24.4,
        ),
        Level(
            givens = 35,
            easiest = Technique.LINE_SINGLE,
            hardest = Technique.LINE_SINGLE,
            leastEffort = 30.3,
            mostEffort = 38.2,
        ),
        Level(
            givens = 30,
            easiest = Technique.NAKED_SINGLE,
            hardest = Technique.CLAIMING,
            leastEffort = 42.9,
            mostEffort = 60.8,
        ),
        Level(
            givens = 23,
            mostGivens = 27,
            easiest = Technique.NAKED_PAIR,
            hardest = Technique.XY_CHAIN,
            leastEffort = 68.6,
            mostEffort = 135.6,
        ),
    )

/** The levels of 16x16, the easiest first. */
val LEVELS_16X16: List<Level> =
    listOf(
        Level(
            givens = 196,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 11.3,
            mostEffort = 18.0,
        ),
        Level(
            givens = 176,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.BOX_SINGLE,
            leastEffort = 17.5,
            mostEffort = 25.0,
        ),
        Level(
            givens = 156,
            easiest = Technique.FULL_HOUSE,
            hardest = Technique.LINE_SINGLE,
            leastEffort = 25.3,
            mostEffort = 36.4,
        ),
        Level(
            givens = 136,
            easiest = Technique.LINE_SINGLE,
            hardest = Technique.LINE_SINGLE,
            leastEffort = 56.2,
            mostEffort = 75.2,
        ),
        Level(
            givens = 116,
            easiest = Technique.NAKED_SINGLE,
            hardest = Technique.XY_CHAIN,
            leastEffort = 111.2,
            mostEffort = 225.8,
        ),
    )
