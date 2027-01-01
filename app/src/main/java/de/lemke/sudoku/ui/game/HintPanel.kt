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

package de.lemke.sudoku.ui.game

import de.lemke.sudoku.engine.HintStep

/** What the open hint shows. The player walks through its stages; the board changes only when a step is carried out. */
sealed interface HintPanel {
    /** The number in [cell] is wrong, which costs no hint. */
    data class WrongNumber(val cell: Int) : HintPanel

    data class Look(val step: HintStep) : HintPanel

    data class Why(val step: HintStep) : HintPanel

    data class NumberDone(
        val cell: Int,
        val digit: Int,
    ) : HintPanel

    /** The notes of [step] are gone. The search for the next step belongs to the same hint. */
    data class NotesDone(
        val step: HintStep,
        val searching: Boolean,
    ) : HintPanel

    /** No strategy finds a step. */
    data object Unexplained : HintPanel
}
