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
        unit.singleOrNull { mask(it) != 0 }?.let { cell ->
            val place = firstCandidate(cell)
            placing(Technique.FULL_HOUSE, place) { singleIn(unit, place) }
        }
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
                if (places.countOneBits() == 1) {
                    val place = Candidate(unit[places.countTrailingZeroBits()], digit + 1)
                    add(placing(technique, place) { singleIn(unit, place) })
                }
            }
        }
    }

internal fun Notes.nakedSingles(): List<Step> =
    (0 until rules.cellCount)
        .filter { mask(it).countOneBits() == 1 }
        .map { cell ->
            placing(Technique.NAKED_SINGLE, firstCandidate(cell)) {
                Pattern(unitsAround(cell), groups = emptyList(), blockersOf(cell))
            }
        }

private fun Notes.firstCandidate(cell: Int) = Candidate(cell, mask(cell).countTrailingZeroBits() + 1)

private fun Notes.singleIn(
    unit: IntArray,
    place: Candidate,
) = Pattern(listOf(unit.toList()), groups = emptyList(), blockersIn(unit, place))
