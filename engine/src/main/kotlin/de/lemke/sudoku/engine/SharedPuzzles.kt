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

private const val KIND_SHIFT = 56
private const val DIGITS_SHIFT = 40
private const val NUMBER_MASK = (1L shl DIGITS_SHIFT) - 1
private const val DAILY = 1L
private const val LEVEL = 2L
private const val DAILY_LEVEL = 3L

/** The level of a day, one digit per tenth: 30, 40, 20 and 10 percent. */
private const val DAILY_LEVELS = "0001111223"

/** The seeds of the puzzles that everyone gets. A changed seed changes the puzzle on every device. */
object SharedPuzzles {
    fun dailySeed(
        digits: Int,
        epochDay: Long,
    ): Long = seed(DAILY, digits, epochDay)

    /** The index into the level table. */
    fun dailyLevel(
        digits: Int,
        epochDay: Long,
    ): Int = DAILY_LEVELS[SplitMix64(seed(DAILY_LEVEL, digits, epochDay)).below(DAILY_LEVELS.length)].digitToInt()

    fun levelSeed(
        digits: Int,
        number: Int,
    ): Long = seed(LEVEL, digits, number.toLong())

    private fun seed(
        kind: Long,
        digits: Int,
        number: Long,
    ): Long = kind shl KIND_SHIFT or (digits.toLong() shl DIGITS_SHIFT) or (number and NUMBER_MASK)
}
