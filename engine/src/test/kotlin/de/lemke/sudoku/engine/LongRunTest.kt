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
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import kotlin.time.Duration.Companion.hours

/** The seeds of the other tests stay below this one. */
private const val FIRST_NEW_SEED = 1_000_000L
private const val SEEDS_PER_16X16_SEED = 50

/** Kotest ends a test after ten minutes without its own limit. */
private val LONG_RUN_LIMIT = 3.hours

class LongRunTest : ShouldSpec() {
    private val engine = SudokuEngine()
    private val longRun = System.getProperty("engine.longRun")?.toInt()
    private val puzzleFile = System.getProperty("engine.puzzleFile")
    private val firstSeed = System.getProperty("engine.firstSeed")?.toLong() ?: FIRST_NEW_SEED

    private fun recheck(
        rules: Rules,
        givens: Int,
        seeds: Int,
    ) {
        for (seed in firstSeed until firstSeed + seeds) {
            withClue("${rules.digits}x${rules.digits}, seed $seed") {
                val generated = engine.generate(rules, givens, seed)
                val puzzle = generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 }

                generated.givens.size shouldBeGreaterThanOrEqual givens
                rules.units.forEach { unit -> unit.map { generated.solution[it] }.toSet().size shouldBe rules.digits }
                engine.solve(rules, puzzle) shouldBe Solutions.Unique(generated.solution)
            }
        }
    }

    init {
        should("recheck puzzles of new seeds").config(
            enabled = longRun != null,
            timeout = LONG_RUN_LIMIT,
            invocationTimeout = LONG_RUN_LIMIT,
        ) {
            val seeds = checkNotNull(longRun)

            recheck(Rules.boxes(3, 3), givens = 23, seeds)
            recheck(Rules.boxes(4, 4), givens = 116, seeds / SEEDS_PER_16X16_SEED)
        }

        should("find one solution for every puzzle of a file").config(
            enabled = puzzleFile != null,
            timeout = LONG_RUN_LIMIT,
            invocationTimeout = LONG_RUN_LIMIT,
        ) {
            val rules = Rules.boxes(3, 3)

            File(checkNotNull(puzzleFile)).useLines { lines ->
                lines.filter { it.isNotBlank() }.forEach { line ->
                    val puzzle = line.map { it.digitToIntOrNull() ?: 0 }

                    withClue(line) { engine.solve(rules, puzzle).shouldBeInstanceOf<Solutions.Unique>() }
                }
            }
        }
    }
}
