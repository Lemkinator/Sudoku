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

import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import kotlin.math.sqrt

private class Human(
    val seconds: Double,
    val rating: Rating?,
)

/** The place of each value in the sorted list, the mean place for equal values. */
private fun ranks(values: List<Double>): List<Double> {
    val places = values.sorted().withIndex().groupBy({ it.value }, { it.index })
    return values.map { places.getValue(it).average() }
}

private fun correlation(
    first: List<Double>,
    second: List<Double>,
): Double {
    val firstMean = first.average()
    val secondMean = second.average()
    val product = first.indices.sumOf { (first[it] - firstMean) * (second[it] - secondMean) }
    val firstSquares = first.sumOf { (it - firstMean) * (it - firstMean) }
    val secondSquares = second.sumOf { (it - secondMean) * (it - secondMean) }
    return product / sqrt(firstSquares * secondSquares)
}

/** Spearman's rank correlation of effort and time; a puzzle without rating counts as the highest effort. */
private fun rankCorrelation(puzzles: List<Human>) =
    correlation(ranks(puzzles.map { it.rating?.effort ?: Double.MAX_VALUE }), ranks(puzzles.map { it.seconds }))

class HumanTimesTest : ShouldSpec() {
    init {
        val rules = Rules.boxes(3, 3)
        val humans by lazy {
            checkNotNull(HumanTimesTest::class.java.getResourceAsStream("/wang-2025.csv")).bufferedReader().use { reader ->
                reader
                    .readLines()
                    .filterNot { it.startsWith('#') }
                    .map { line ->
                        val (puzzle, seconds) = line.split(',')
                        Human(seconds.toDouble(), rate(rules, puzzle.map { if (it == '.') 0 else it.digitToInt() }))
                    }
            }
        }

        should("group the human puzzles by their hardest step") {
            val groups = humans.groupingBy { it.rating?.hardest?.let { hardest -> maxOf(hardest, Technique.BOX_SINGLE) } }.eachCount()

            humans.size shouldBe 1_533
            groups[Technique.BOX_SINGLE] shouldBe 401
            groups[Technique.LINE_SINGLE] shouldBe 857
            groups[Technique.NAKED_SINGLE] shouldBe 137
            groups[null] shouldBe 5
            humans.count { it.rating == null || it.rating.hardest > Technique.NAKED_SINGLE } shouldBe 138
        }

        should("order all human puzzles by effort about as their solving times do") {
            rankCorrelation(humans) shouldBeGreaterThanOrEqual 0.65
        }

        should("order the human puzzles that need only singles by effort about as their solving times do") {
            val singles = humans.filter { it.rating != null && it.rating.hardest <= Technique.NAKED_SINGLE }

            singles.size shouldBe 1_395
            rankCorrelation(singles) shouldBeGreaterThanOrEqual 0.60
        }
    }
}
