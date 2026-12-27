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

package de.lemke.sudoku.domain.model

/** What a game list, the statistics and the daily alarm need of a game: its info and its outcome, without the board. */
data class GameSummary(val info: GameInfo, val completed: Boolean, val progress: Int) {
    /** False for a puzzle that nobody opened yet. */
    val isStarted: Boolean get() = completed || info.seconds > 0

    val isOwnWin: Boolean get() = completed && info.source == GameSource.OWN
}
