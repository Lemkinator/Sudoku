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

package de.lemke.sudoku.ui

import de.lemke.sudoku.R
import de.lemke.sudoku.ui.game.HintButton
import de.lemke.sudoku.ui.game.HintPanel
import de.lemke.sudoku.ui.learn.StrategyPage

/** The page that explains the strategy of [panel], null while it names none or has no page. */
internal fun strategyPageOf(panel: HintPanel): StrategyPage? = if (panel is HintPanel.Why) StrategyPage.of(panel.step.technique) else null

/** The buttons under [panel]. The last one goes on, the first one leaves the hint. */
internal fun SudokuViewModel.hintButtonsOf(panel: HintPanel): List<HintButton> {
    val close = HintButton(R.string.hint_close) { onHintClosed() }
    val done = HintButton(R.string.hint_done) { onHintClosed() }
    return when (panel) {
        is HintPanel.WrongNumber -> {
            listOf(close, HintButton(R.string.hint_delete_number) { onWrongNumberDeleted(panel) })
        }

        is HintPanel.Look -> {
            listOf(close, HintButton(R.string.hint_why) { onHintExplained(panel) })
        }

        is HintPanel.Why -> {
            listOf(
                close,
                HintButton(R.string.hint_back) { onHintBack(panel) },
                HintButton(R.string.hint_do) { onHintCarriedOut(panel) },
            )
        }

        is HintPanel.NumberDone -> {
            listOf(done)
        }

        is HintPanel.NotesDone -> {
            listOf(done, HintButton(R.string.hint_next, enabled = !panel.searching) { onNextHint(panel) })
        }

        HintPanel.Unexplained -> {
            listOf(close, HintButton(R.string.hint_fill_in) { onHintFilledIn() })
        }
    }
}
