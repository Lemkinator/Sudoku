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
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTimedValue

/** The seeds of the other tests stay below this one. */
private const val FIRST_NEW_SEED = 1_000_000L
private const val SEEDS_PER_16X16_SEED = 50
private const val SEEDS_PER_16X16_LEVEL_SEED = 3
private const val PERCENT = 100

/** Kotest ends a test after ten minutes without its own limit. */
internal val LONG_RUN_LIMIT = 3.hours

/** What 99 of 100 searches for a hint on 9x9 must stay below. */
private val HINT_LIMIT = 20.milliseconds

private class LevelRows(
    val boxRows: Int,
    val boxColumns: Int,
    val levels: List<Level>,
    private val seedsPerSeed: Int,
) {
    /** The part of [seeds] that this size plays, at least one. */
    fun share(seeds: Int): Int = maxOf(1, seeds / seedsPerSeed)
}

private fun <T> List<T>.percentile(percent: Int) = this[(size - 1) * percent / PERCENT]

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
                val puzzle = generated.puzzleDigits()

                generated.givens.size shouldBeGreaterThanOrEqual givens
                rules.units.forEach { unit -> unit.map { generated.solution[it] }.toSet().size shouldBe rules.digits }
                engine.solve(rules, puzzle) shouldBe Solutions.Unique(generated.solution)
            }
        }
    }

    /** Which try of [seed] made [puzzle]. */
    private fun tryOf(
        rules: Rules,
        level: Level,
        seed: Long,
        puzzle: Generated,
    ): Int =
        generateSequence(seed) { SplitMix64(it).next() }
            .indexOfFirst { engine.generate(rules, level.givens, it).solution == puzzle.solution } + 1

    /** Prints what the gate of a level asks for. The effort comes from a run with open borders, as they are what it checks. */
    private fun measure(
        rows: LevelRows,
        seeds: Int,
    ) {
        val rules = Rules.boxes(rows.boxRows, rows.boxColumns)
        rows.levels.forEachIndexed { wanted, level ->
            val open =
                Level(
                    givens = level.givens,
                    mostGivens = level.mostGivens,
                    easiest = level.easiest,
                    hardest = level.hardest,
                    leastEffort = 0.0,
                    mostEffort = Double.MAX_VALUE,
                )
            val openLevels = rows.levels.toMutableList().also { it[wanted] = open }
            val efforts = mutableListOf<Double>()
            val tries = mutableListOf<Int>()
            var misses = 0
            for (seed in firstSeed until firstSeed + rows.share(seeds)) {
                withClue("${rules.digits}x${rules.digits} level $wanted, seed $seed") {
                    val unbounded = engine.generate(rules, openLevels, wanted, seed)
                    val bounded = engine.generate(rules, rows.levels, wanted, seed)
                    val (effort, hardest) = ratingOf(rules, unbounded.puzzle).let { it.effort to it.hardest }
                    val rating = ratingOf(rules, bounded.puzzle)

                    efforts += effort
                    tries += tryOf(rules, level, seed, bounded.puzzle)
                    val fits = rating.hardest in level.easiest..level.hardest && rating.effort in level.leastEffort..level.mostEffort
                    if (!fits || bounded.level != wanted) misses++
                    hardest shouldBeLessThanOrEqualTo level.hardest
                    listOf(unbounded, bounded).forEach { it.solveToOne(rules) }
                }
            }
            tries.sort()
            efforts.sort()
            println(
                "LEVEL ${rules.digits} $wanted tries p99 ${tries.percentile(99)} max ${tries.last()} misses $misses " +
                    "effort p10 ${efforts.percentile(10)} p90 ${efforts.percentile(90)}",
            )
        }
    }

    /** Plays the hardest level and prints how long a search takes. */
    private fun playByHints(
        rows: LevelRows,
        seeds: Int,
    ) {
        val rules = Rules.boxes(rows.boxRows, rows.boxColumns)
        val searches = mutableListOf<Duration>()
        val stuck = mutableListOf<Long>()
        val fallbacks = mutableListOf<Long>()
        val games = firstSeed until firstSeed + rows.share(seeds)
        for (seed in games) {
            withClue("${rules.digits}x${rules.digits}, seed $seed") {
                val puzzle = engine.generate(rules, rows.levels, rows.levels.lastIndex, seed).puzzle
                val player = HintPlayer(rules, puzzle.puzzleDigits())
                var usesEarlierNotes = false
                while (player.openCells > 0) {
                    val (step, time) = measureTimedValue { player.hint() }
                    searches += time
                    if (step == null) {
                        stuck += seed
                        break
                    }
                    step.mistakes(puzzle.solution).shouldBeEmpty()
                    usesEarlierNotes = usesEarlierNotes || step.usesEarlierNotes
                    player.carryOut(step)
                }
                if (usesEarlierNotes) fallbacks += seed
            }
        }
        searches.sort()
        println(
            "HINTS ${rules.digits} seeds $games stuck ${stuck.size} fallback ${fallbacks.size} searches ${searches.size} " +
                "p50 ${searches.percentile(50)} p99 ${searches.percentile(99)} max ${searches.last()}",
        )
        stuck.shouldBeEmpty()
        if (rules.digits == 9) searches.percentile(99) shouldBeLessThan HINT_LIMIT
    }

    private fun ratingOf(
        rules: Rules,
        puzzle: Generated,
    ) = checkNotNull(rate(rules, puzzle.puzzleDigits()))

    private fun LeveledPuzzle.solveToOne(rules: Rules) {
        engine.solve(rules, puzzle.puzzleDigits()) shouldBe Solutions.Unique(puzzle.solution)
    }

    init {
        should("measure the tries and efforts of every level").config(
            enabled = longRun != null,
            timeout = LONG_RUN_LIMIT,
            invocationTimeout = LONG_RUN_LIMIT,
        ) {
            val seeds = checkNotNull(longRun)

            measure(LevelRows(2, 2, LEVELS_4X4, seedsPerSeed = 1), seeds)
            measure(LevelRows(2, 3, LEVELS_6X6, seedsPerSeed = 1), seeds)
            measure(LevelRows(3, 3, LEVELS_9X9, seedsPerSeed = 1), seeds)
            measure(LevelRows(4, 4, LEVELS_16X16, seedsPerSeed = SEEDS_PER_16X16_LEVEL_SEED), seeds)
        }

        should("recheck puzzles of new seeds").config(
            enabled = longRun != null,
            timeout = LONG_RUN_LIMIT,
            invocationTimeout = LONG_RUN_LIMIT,
        ) {
            val seeds = checkNotNull(longRun)

            recheck(Rules.boxes(3, 3), givens = 23, seeds)
            recheck(Rules.boxes(4, 4), givens = 116, seeds / SEEDS_PER_16X16_SEED)
        }

        should("solve new Expert games by hints alone").config(
            enabled = longRun != null,
            timeout = LONG_RUN_LIMIT,
            invocationTimeout = LONG_RUN_LIMIT,
        ) {
            val seeds = checkNotNull(longRun)

            playByHints(LevelRows(2, 3, LEVELS_6X6, seedsPerSeed = 1), seeds)
            playByHints(LevelRows(3, 3, LEVELS_9X9, seedsPerSeed = 1), seeds)
            playByHints(LevelRows(4, 4, LEVELS_16X16, seedsPerSeed = SEEDS_PER_16X16_SEED), seeds)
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
