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

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

private const val FIRST_DAY = 20_819L
private const val LEVELS_PER_16X16_LEVEL = 4

/** The last numbered level of each difficulty in the app; Expert has no end. */
private val LAST_NUMBERS = listOf(30, 100, 200, 500)

class SharedPuzzlesLongRunTest : ShouldSpec() {
    private val engine = SudokuEngine()
    private val longRun = System.getProperty("engine.longRun")?.toInt()

    private fun checkLevels(
        boxRows: Int,
        boxColumns: Int,
        levels: List<Level>,
        count: Int,
    ) {
        val rules = Rules.boxes(boxRows, boxColumns)
        for (number in 1..count) {
            val wanted = LAST_NUMBERS.count { number > it }
            withClue("${rules.digits}x${rules.digits} level $number") {
                engine.generate(rules, levels, wanted, SharedPuzzles.levelSeed(rules.digits, number)).level shouldBe wanted
            }
        }
    }

    private fun checkDailies(count: Int) {
        val rules = Rules.boxes(3, 3)
        for (day in FIRST_DAY until FIRST_DAY + count) {
            val wanted = SharedPuzzles.dailyLevel(rules.digits, day)
            withClue("day $day") {
                engine.generate(rules, LEVELS_9X9, wanted, SharedPuzzles.dailySeed(rules.digits, day)).level shouldBe wanted
            }
        }
    }

    init {
        should("make every shared level and daily with its wanted difficulty").config(
            enabled = longRun != null,
            timeout = LONG_RUN_LIMIT,
            invocationTimeout = LONG_RUN_LIMIT,
        ) {
            val count = checkNotNull(longRun)

            checkLevels(2, 2, LEVELS_4X4, count)
            checkLevels(2, 3, LEVELS_6X6, count)
            checkLevels(3, 3, LEVELS_9X9, count)
            checkLevels(4, 4, LEVELS_16X16, count / LEVELS_PER_16X16_LEVEL)
            checkDailies(count)
        }
    }
}
