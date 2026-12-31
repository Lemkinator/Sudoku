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

internal class Example(
    val number: String,
    val puzzle: List<Int>,
    val position: List<Int>,
    val places: Candidate?,
    val removes: Set<Candidate>,
)

internal val TECHNIQUES =
    mapOf(
        "1" to Technique.FULL_HOUSE,
        "2" to Technique.BOX_SINGLE,
        "3" to Technique.NAKED_SINGLE,
        "4" to Technique.POINTING,
        "5" to Technique.CLAIMING,
        "6" to Technique.NAKED_PAIR,
        "7" to Technique.HIDDEN_PAIR,
        "8" to Technique.NAKED_TRIPLE,
        "9" to Technique.HIDDEN_TRIPLE,
        "10" to Technique.X_WING,
        "11" to Technique.SKYSCRAPER,
        "12" to Technique.TWO_STRING_KITE,
        "13" to Technique.XY_WING,
        "14" to Technique.W_WING,
        "15" to Technique.SWORDFISH,
        "16" to Technique.UNIQUE_RECTANGLE_1,
        "17" to Technique.NAKED_QUAD,
        "18" to Technique.HIDDEN_QUAD,
        "19" to Technique.XYZ_WING,
        "20a" to Technique.SIMPLE_COLORING,
        "20b" to Technique.SIMPLE_COLORING,
        "21" to Technique.REMOTE_PAIRS,
        "22" to Technique.EMPTY_RECTANGLE,
        "23a" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "23b" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "23c" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "23d" to Technique.UNIQUE_RECTANGLES_2_TO_6,
        "24" to Technique.HIDDEN_RECTANGLE,
        "25" to Technique.BUG_PLUS_ONE,
        "26" to Technique.JELLYFISH,
        "27a" to Technique.FINNED_FISH,
        "27b" to Technique.FINNED_FISH,
        "28" to Technique.XY_CHAIN,
    )

internal val RULES = Rules.boxes(3, 3)

internal fun cell(name: String) = (name[1].digitToInt() - 1) * 9 + name[3].digitToInt() - 1

internal fun board(text: String) = text.map { if (it == '.') 0 else it.digitToInt() }

/** A step is written `r4c3=7` to place a digit, or `r4c9:38` for the digits that leave a cell. */
internal fun removes(step: String): Set<Candidate> =
    step
        .split(' ')
        .filter { ':' in it }
        .flatMap { part -> part.substringAfter(':').map { Candidate(cell(part), it.digitToInt()) } }
        .toSet()

private fun example(line: String): Example {
    val (number, puzzle, position, step) = line.split('|')
    val parts = step.split(' ')
    val places = parts.singleOrNull { '=' in it }?.let { Candidate(cell(it), it.last().digitToInt()) }
    return Example(number, board(puzzle), board(position), places, removes(step))
}

internal val EXAMPLES: Map<String, Example> =
    checkNotNull(Example::class.java.getResourceAsStream("/strategy-examples.txt")).bufferedReader().use { reader ->
        reader.readLines().map(::example).associateBy { it.number }
    }
