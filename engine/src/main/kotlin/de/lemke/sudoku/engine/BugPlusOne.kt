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

private const val PLACES_OF_THE_GRAVE = 2
private const val PLACES_WITH_THE_ODD_DIGIT = 3

/**
 * Every open cell has two candidates but one with three. With each digit in two places of each unit the board would have two
 * solutions, so the digit that has three places around that cell is its value.
 */
internal fun Notes.bugPlusOne(): List<Step> {
    val odd =
        (0 until rules.cellCount)
            .singleOrNull { mask(it) != 0 && mask(it).countOneBits() != PLACES_OF_THE_GRAVE }
            ?.takeIf { mask(it).countOneBits() == PLACES_WITH_THE_ODD_DIGIT }
            ?: return emptyList()
    val steps = mutableListOf<Step>()
    mask(odd).forEachBit { digit ->
        if (isGrave(odd, 1 shl digit)) {
            steps +=
                removal(Technique.BUG_PLUS_ONE, listOf(odd), mask(odd) - (1 shl digit)) {
                    Pattern(unitsAround(odd), listOf(candidatesIn(listOf(odd), 1 shl digit)))
                }
        }
    }
    return steps
}

/** Whether every digit has two or no places in each unit, apart from [extra] with three places around [cell]. */
private fun Notes.isGrave(
    cell: Int,
    extra: Int,
): Boolean =
    units.all { unit ->
        (0 until rules.digits).all { digit ->
            val count = positions(unit, 1 shl digit).countOneBits()
            if (cell in unit && extra == 1 shl digit) count == PLACES_WITH_THE_ODD_DIGIT else count == 0 || count == PLACES_OF_THE_GRAVE
        }
    }
