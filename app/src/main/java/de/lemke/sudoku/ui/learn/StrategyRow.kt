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

package de.lemke.sudoku.ui.learn

import de.lemke.sudoku.ui.board.BoardMarks

/** A row of a list of strategies. */
sealed interface StrategyRow {
    data class Group(val title: String) : StrategyRow

    /** A name that opens something, or a mere name without [onClick]. [marks] are the pattern that stands for it. */
    data class Name(
        val name: String,
        val english: String? = null,
        val summary: String? = null,
        val marks: BoardMarks? = null,
        val onClick: (() -> Unit)? = null,
    ) : StrategyRow
}
