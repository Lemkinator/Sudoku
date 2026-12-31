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

/** Pointing and claiming: all places of a digit in a unit of [from] lie in a unit of [into], so the rest of that unit loses it. */
internal fun Notes.lockedCandidates(
    technique: Technique,
    from: List<IntArray>,
    into: List<IntArray>,
): List<Step> =
    buildList {
        from.forEach { unit ->
            rules.allDigits.forEachBit { digit ->
                val places = cellsWith(unit, 1 shl digit)
                if (places.isNotEmpty()) {
                    into
                        .filter { other -> places.all { it in other } }
                        .forEach { other ->
                            removalOrNull(technique, other.filter { it !in unit }, 1 shl digit) {
                                Pattern(listOf(unit.toList(), other.toList()), listOf(candidatesIn(places, 1 shl digit)))
                            }?.let(::add)
                        }
                }
            }
        }
    }
