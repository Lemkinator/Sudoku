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

/**
 * A puzzle in play, one entry per cell. [givens] holds the digits it started with and [digits] those it has now without the wrong
 * ones, 0 for an empty cell. [notes] holds what the player noted, bit `digit - 1` for each digit and 0 for a cell without a note.
 */
class PlayedBoard(
    val givens: List<Int>,
    val digits: List<Int>,
    val notes: List<Int>,
)
