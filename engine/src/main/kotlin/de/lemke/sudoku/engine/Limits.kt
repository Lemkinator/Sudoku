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

private const val SOLVE_NODES = 100_000
private const val BOARD_NODES = 5_000
private const val CHECK_NODES = 500
private const val PUZZLE_NODES = 5_000
private const val TRIES = 500

/**
 * How much a search does before it gives up. A node is one search state, so the same input ends the same way on every device.
 * [tries] is the number of puzzles a level looks at.
 */
internal data class Limits(
    val solveNodes: Int = SOLVE_NODES,
    val boardNodes: Int = BOARD_NODES,
    val checkNodes: Int = CHECK_NODES,
    val puzzleNodes: Int = PUZZLE_NODES,
    val tries: Int = TRIES,
)
