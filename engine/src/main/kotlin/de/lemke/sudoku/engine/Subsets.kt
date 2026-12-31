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

/** [size] cells of a unit that hold only [size] digits: the rest of the unit loses them. */
internal fun Notes.nakedSets(
    technique: Technique,
    size: Int,
): List<Step> =
    buildList {
        units.forEach { unit ->
            val open = unit.filter { mask(it).countOneBits() in 2..size }
            choose(IntArray(open.size) { mask(open[it]) }, size, limit = size) { chosen, digits ->
                val set = chosen.map { open[it] }
                removalOrNull(technique, unit.filter { it !in set }, digits) { setIn(unit, set, digits) }?.let(::add)
            }
        }
    }

/** [size] digits of a unit that fit only in the same [size] cells: these cells lose every other digit. */
internal fun Notes.hiddenSets(
    technique: Technique,
    size: Int,
): List<Step> =
    buildList {
        units.forEach { unit ->
            val digits = (0 until rules.digits).filter { positions(unit, 1 shl it).countOneBits() in 2..size }
            choose(IntArray(digits.size) { positions(unit, 1 shl digits[it]) }, size, limit = size) { chosen, places ->
                val kept = chosen.fold(0) { mask, index -> mask or (1 shl digits[index]) }
                val set = unit.filterIndexed { index, _ -> places and (1 shl index) != 0 }
                removalOrNull(technique, set, kept.inv()) { setIn(unit, set, kept) }?.let(::add)
            }
        }
    }

private fun Notes.setIn(
    unit: IntArray,
    cells: List<Int>,
    digits: Int,
) = Pattern(listOf(unit.toList()), listOf(candidatesIn(cells, digits)))

/**
 * Calls [found] with every choice of [size] indices of [masks] whose masks, together with [base], hold at most [limit] bits, and with
 * the union of these masks. The array of indices is reused between calls.
 */
internal fun choose(
    masks: IntArray,
    size: Int,
    limit: Int,
    base: Int = 0,
    found: (chosen: IntArray, union: Int) -> Unit,
) {
    val chosen = IntArray(size)

    fun extend(
        depth: Int,
        from: Int,
        union: Int,
    ) {
        if (depth == size) {
            found(chosen, union)
        } else {
            for (index in from..masks.size - size + depth) {
                val grown = union or masks[index]
                if (grown.countOneBits() <= limit) {
                    chosen[depth] = index
                    extend(depth + 1, index + 1, grown)
                }
            }
        }
    }

    extend(depth = 0, from = 0, union = base)
}
