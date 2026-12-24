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

private const val MAX_STARTS = 100

internal class BoardFactory(
    private val limits: Limits,
) {
    /** A full board as digits. A start that spends its limit is followed by one with the next numbers of [random]. */
    fun create(
        rules: Rules,
        random: SplitMix64,
        checkCancelled: () -> Unit,
    ): IntArray {
        val search = Search(rules, random::shuffle)
        val empty = IntArray(rules.cellCount) { rules.allDigits }
        repeat(MAX_STARTS) {
            val outcome = search.run(empty, stopAt = 1, limits.boardNodes, checkCancelled)
            outcome.board?.let { board -> return board }
            check(outcome.limitHit) { "The rules have no board" }
        }
        error("No board within $MAX_STARTS starts")
    }
}
