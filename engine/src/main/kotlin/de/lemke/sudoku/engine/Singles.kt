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

internal fun Notes.fullHouses(): List<Step> =
    units.mapNotNull { unit ->
        unit.singleOrNull { mask(it) != 0 }?.let { placing(Technique.FULL_HOUSE, it, mask(it)) }
    }

/** A digit with one place left in one of [units]. */
internal fun Notes.hiddenSingles(
    technique: Technique,
    units: List<IntArray>,
): List<Step> =
    buildList {
        units.forEach { unit ->
            rules.allDigits.forEachBit { digit ->
                val places = positions(unit, 1 shl digit)
                if (places.countOneBits() == 1) add(placing(technique, unit[places.countTrailingZeroBits()], 1 shl digit))
            }
        }
    }

internal fun Notes.nakedSingles(): List<Step> =
    (0 until rules.cellCount)
        .filter { mask(it).countOneBits() == 1 }
        .map { placing(Technique.NAKED_SINGLE, it, mask(it)) }

private fun placing(
    technique: Technique,
    cell: Int,
    mask: Int,
) = Step(technique, Candidate(cell, mask.countTrailingZeroBits() + 1), emptySet())
