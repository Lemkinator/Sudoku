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
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private class Example(
    val number: String,
    val puzzle: List<Int>,
    val position: List<Int>,
    val places: Candidate?,
    val removes: Set<Candidate>,
)

private val TECHNIQUES =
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
        "17" to Technique.NAKED_QUAD,
        "18" to Technique.HIDDEN_QUAD,
    )

private val RULES = Rules.boxes(3, 3)

private fun cell(name: String) = (name[1].digitToInt() - 1) * 9 + name[3].digitToInt() - 1

private fun board(text: String) = text.map { if (it == '.') 0 else it.digitToInt() }

/** A step is written `r4c3=7` to place a digit, or `r4c9:38` for the digits that leave a cell. */
private fun example(line: String): Example {
    val (number, puzzle, position, step) = line.split('|')
    val parts = step.split(' ')
    val places = parts.singleOrNull { '=' in it }?.let { Candidate(cell(it), it.last().digitToInt()) }
    val removes =
        parts
            .filter { ':' in it }
            .flatMap { part -> part.substringAfter(':').map { Candidate(cell(part), it.digitToInt()) } }
            .toSet()
    return Example(number, board(puzzle), board(position), places, removes)
}

class StrategyExamplesTest : ShouldSpec() {
    init {
        val examples =
            checkNotNull(javaClass.getResourceAsStream("/strategy-examples.txt")).bufferedReader().use { reader ->
                reader.readLines().map(::example)
            }

        examples.forEach { example ->
            val technique = TECHNIQUES.getValue(example.number)

            should("offer the step of example ${example.number} among the $technique steps") {
                val steps = Notes(RULES, example.position).steps(technique)

                steps.map { it.places to it.removes } shouldContain (example.places to example.removes)
            }

            should("offer no step against the solution in example ${example.number}") {
                val solved = SudokuEngine().solve(RULES, example.puzzle).shouldBeInstanceOf<Solutions.Unique>()
                val notes = Notes(RULES, example.position)

                Technique.entries.forEach { offered ->
                    withClue(offered) {
                        val steps = notes.steps(offered)
                        steps.mapNotNull { it.places }.filter { solved.board[it.cell] != it.digit }.shouldBeEmpty()
                        steps.flatMap { it.removes }.filter { solved.board[it.cell] == it.digit }.shouldBeEmpty()
                    }
                }
            }
        }
    }
}
