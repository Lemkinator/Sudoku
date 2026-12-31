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
 * A pivot of [pivotSize] candidates and two cells of two that it sees: one of the three holds the digit the two share, or one of the
 * two if the pivot cannot take it. What sees all of them loses it.
 */
internal fun Notes.xyWings(
    technique: Technique,
    pivotSize: Int,
): List<Step> =
    buildList {
        cellsWithCount(pivotSize).forEach { pivot ->
            val wings = rules.peers[pivot].filter { mask(it).countOneBits() == 2 }
            wings.forEachIndexed { index, first ->
                wings.drop(index + 1).forEach { second ->
                    val shared = mask(first) and mask(second)
                    val union = mask(first) or mask(second)
                    if (shared.countOneBits() == 1 && union == mask(pivot) or shared) {
                        val holders = if (mask(pivot) and shared == 0) listOf(first, second) else listOf(pivot, first, second)
                        removalSeenByAllOrNull(technique, shared, holders) { wingPattern(pivot, listOf(first, second)) }?.let(::add)
                    }
                }
            }
        }
    }

private fun Notes.wingPattern(
    pivot: Int,
    wings: List<Int>,
) = Pattern(
    wings.map { unitWith(pivot, it) }.distinct(),
    listOf(candidatesIn(listOf(pivot), rules.allDigits), candidatesIn(wings, rules.allDigits)),
)

/** Two equal cells of two candidates, joined by a strong link on one of them: what sees both loses the other. */
internal fun Notes.wWings(): List<Step> =
    buildList {
        val pairs = cellsWithCount(2)
        rules.allDigits.forEachBit { digit ->
            val linked = 1 shl digit
            val links = links(linked)
            val holders = pairs.filter { mask(it) and linked != 0 }
            holders.forEachIndexed { index, first ->
                val pair = mask(first)
                holders.drop(index + 1).filter { mask(it) == pair && !sees(first, it) }.forEach { second ->
                    val ends = listOf(first, second)
                    links
                        .firstOrNull { joins(it, first, second) || joins(it, second, first) }
                        ?.let { link ->
                            removalSeenByAllOrNull(Technique.W_WING, pair - linked, ends) {
                                Pattern(
                                    listOf(unitOfLink(link, linked)),
                                    listOf(candidatesIn(ends, pair), candidatesIn(link.asList(), linked)),
                                )
                            }
                        }?.let(::add)
                }
            }
        }
    }

private fun Notes.joins(
    link: IntArray,
    first: Int,
    second: Int,
): Boolean = sees(link[0], first) && sees(link[1], second)
