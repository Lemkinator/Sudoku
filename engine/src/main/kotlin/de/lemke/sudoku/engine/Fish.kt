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

/** In [size] lines a digit fits only in the same [size] crossing lines, so these lose it everywhere else. */
internal fun Notes.fish(
    technique: Technique,
    size: Int,
): List<Step> =
    buildList {
        listOf(rows to columns, columns to rows).forEach { (base, cover) ->
            rules.allDigits.forEachBit { digit ->
                val mask = 1 shl digit
                val places = IntArray(base.size) { positions(base[it], mask) }
                val open = base.indices.filter { places[it].countOneBits() in 2..size }
                choose(IntArray(open.size) { places[open[it]] }, size, limit = size) { chosen, crossing ->
                    val used = chosen.map { open[it] }
                    removalOrNull(technique, outside(cover, crossing, used), mask) {
                        fishPattern(used.map { base[it] }, cover, crossing, mask)
                    }?.let(::add)
                }
            }
        }
    }

/**
 * A fish with more places, the fins, all in one box: what the fish removes and sees every fin loses the digit. It covers the sashimi
 * fish, where a line keeps only one place without the fins.
 */
internal fun Notes.finnedFish(
    technique: Technique,
    size: Int,
): List<Step> =
    buildList {
        listOf(rows to columns, columns to rows).forEach { (base, cover) ->
            val finsPerLine = boxes.firstOrNull()?.count { it in base.first() } ?: return@buildList
            rules.allDigits.forEachBit { digit ->
                val mask = 1 shl digit
                val places = IntArray(base.size) { positions(base[it], mask) }
                val open = base.indices.filter { places[it].countOneBits() in 2..size + finsPerLine }
                choose(IntArray(open.size) { places[open[it]] }, size, limit = size + finsPerLine) { chosen, union ->
                    val used = chosen.map { open[it] }
                    forEachSubset(union, size) { covered ->
                        val box = finBox(base, used, places, covered)
                        if (box != NO_BOX) {
                            removalOrNull(technique, outside(cover, covered, used).filter { boxOf(it) == box }, mask) {
                                fishPattern(used.map { base[it] }, cover, covered, mask)
                            }?.let(::add)
                        }
                    }
                }
            }
        }
    }

/** The digit of [mask] in the [base] lines: where the [cover] lines in [crossing] meet them, and in a second group the fins. */
private fun Notes.fishPattern(
    base: List<IntArray>,
    cover: List<IntArray>,
    crossing: Int,
    mask: Int,
): Pattern {
    val covers = cover.filterIndexed { index, _ -> crossing and (1 shl index) != 0 }
    val (body, fins) = base.flatMap { cellsWith(it, mask) }.partition { cell -> covers.any { cell in it } }
    return Pattern((base + covers).map { it.toList() }, listOf(body, fins).filter { it.isNotEmpty() }.map { candidatesIn(it, mask) })
}

/** Calls [action] with every subset of the bits of [mask] that has [size] of them. */
private inline fun forEachSubset(
    mask: Int,
    size: Int,
    action: (Int) -> Unit,
) {
    var subset = mask
    while (subset != 0) {
        if (subset.countOneBits() == size) action(subset)
        subset = subset - 1 and mask
    }
}

/** The cells of the [cover] lines in [crossing] that lie in none of the [used] base lines. */
private fun outside(
    cover: List<IntArray>,
    crossing: Int,
    used: List<Int>,
): List<Int> =
    buildList {
        crossing.forEachBit { line -> cover[line].forEachIndexed { index, cell -> if (index !in used) add(cell) } }
    }

/** The one box that holds every fin, [NO_BOX] without fins, with fins in two boxes or with a base line that has only fins. */
private fun Notes.finBox(
    base: List<IntArray>,
    used: List<Int>,
    places: IntArray,
    covered: Int,
): Int {
    var box = NO_BOX
    used.forEach { line ->
        (places[line] and covered.inv()).forEachBit {
            val found = boxOf(base[line][it])
            if (box != NO_BOX && box != found) return NO_BOX
            box = found
        }
    }
    return if (used.any { places[it] and covered == 0 }) NO_BOX else box
}
