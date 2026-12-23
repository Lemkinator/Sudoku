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

private const val GAMMA = 0x9E3779B97F4A7C15uL
private const val FIRST_MIX = 0xBF58476D1CE4E5B9uL
private const val SECOND_MIX = 0x94D049BB133111EBuL
private const val FIRST_SHIFT = 30
private const val SECOND_SHIFT = 27
private const val LAST_SHIFT = 31
private const val DROPPED_BITS = 33

/** The SplitMix64 generator: a seed gives the same numbers on every device, which `kotlin.random.Random` does not promise. */
internal class SplitMix64(
    seed: Long,
) {
    private var state = seed.toULong()

    fun next(): Long {
        state += GAMMA
        var mixed = state
        mixed = (mixed xor (mixed shr FIRST_SHIFT)) * FIRST_MIX
        mixed = (mixed xor (mixed shr SECOND_SHIFT)) * SECOND_MIX
        return (mixed xor (mixed shr LAST_SHIFT)).toLong()
    }

    /** A number in `0 until bound`, from the upper bits of [next]. */
    fun below(bound: Int): Int = ((next() ushr DROPPED_BITS) * bound ushr Long.SIZE_BITS - DROPPED_BITS).toInt()

    fun shuffle(values: IntArray) {
        for (last in values.lastIndex downTo 1) {
            val other = below(last + 1)
            values[last] = values[other].also { values[other] = values[last] }
        }
    }
}
