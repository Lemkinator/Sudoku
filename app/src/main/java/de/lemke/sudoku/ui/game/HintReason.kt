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

import androidx.annotation.StringRes
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.engine.HintStep
import de.lemke.sudoku.engine.Technique

/** The sentence [text] with one digit or a list of digits for each of its arguments. */
class HintReason(
    @param:StringRes val text: Int,
    vararg val digits: Set<Int>,
)

@get:StringRes
internal val Technique.hintName: Int
    get() =
        when (this) {
            Technique.FULL_HOUSE -> R.string.strategy_full_house
            Technique.BOX_SINGLE, Technique.LINE_SINGLE -> R.string.strategy_hidden_single
            Technique.NAKED_SINGLE -> R.string.strategy_naked_single
            Technique.POINTING -> R.string.strategy_pointing
            Technique.CLAIMING -> R.string.strategy_claiming
            Technique.NAKED_PAIR -> R.string.strategy_naked_pair
            Technique.HIDDEN_PAIR -> R.string.strategy_hidden_pair
            Technique.NAKED_TRIPLE -> R.string.strategy_naked_triple
            Technique.HIDDEN_TRIPLE -> R.string.strategy_hidden_triple
            Technique.X_WING -> R.string.strategy_x_wing
            Technique.SKYSCRAPER -> R.string.strategy_skyscraper
            Technique.TWO_STRING_KITE -> R.string.strategy_kite
            Technique.XY_WING -> R.string.strategy_xy_wing
            Technique.W_WING -> R.string.strategy_w_wing
            Technique.SWORDFISH -> R.string.strategy_swordfish
            Technique.UNIQUE_RECTANGLE_1, Technique.UNIQUE_RECTANGLES_2_TO_6 -> R.string.strategy_unique_rectangle
            Technique.NAKED_QUAD -> R.string.strategy_naked_quad
            Technique.HIDDEN_QUAD -> R.string.strategy_hidden_quad
            Technique.XYZ_WING -> R.string.strategy_xyz_wing
            Technique.SIMPLE_COLORING -> R.string.strategy_simple_coloring
            Technique.REMOTE_PAIRS -> R.string.strategy_remote_pairs
            Technique.EMPTY_RECTANGLE -> R.string.strategy_empty_rectangle
            Technique.HIDDEN_RECTANGLE -> R.string.strategy_hidden_rectangle
            Technique.BUG_PLUS_ONE -> R.string.strategy_bug
            Technique.JELLYFISH -> R.string.strategy_jellyfish
            Technique.FINNED_FISH -> R.string.strategy_finned_fish
            Technique.XY_CHAIN -> R.string.strategy_xy_chain
        }

/** Why the step holds on [board]. */
internal fun HintStep.reasonOn(board: Board): HintReason {
    val changed = (removes + setOfNotNull(places)).map { it.digit }.toSet()
    return when (technique) {
        Technique.FULL_HOUSE -> HintReason(R.string.hint_why_full_house, changed)
        Technique.BOX_SINGLE, Technique.LINE_SINGLE -> HintReason(hiddenSingleText(board), changed)
        Technique.NAKED_SINGLE -> HintReason(nakedSingleText(board), changed)
        Technique.POINTING -> HintReason(R.string.hint_why_pointing, changed)
        Technique.CLAIMING -> HintReason(R.string.hint_why_claiming, changed)
        Technique.NAKED_PAIR -> HintReason(R.string.hint_why_naked_pair, digitsOfGroup(0))
        Technique.HIDDEN_PAIR -> HintReason(R.string.hint_why_hidden_pair, digitsOfGroup(0))
        Technique.NAKED_TRIPLE -> HintReason(R.string.hint_why_naked_triple, digitsOfGroup(0))
        Technique.HIDDEN_TRIPLE -> HintReason(R.string.hint_why_hidden_triple, digitsOfGroup(0))
        Technique.X_WING -> HintReason(R.string.hint_why_x_wing, changed)
        Technique.SKYSCRAPER -> HintReason(R.string.hint_why_skyscraper, changed)
        Technique.TWO_STRING_KITE -> HintReason(R.string.hint_why_kite, changed)
        Technique.XY_WING -> HintReason(R.string.hint_why_xy_wing, changed)
        Technique.W_WING -> HintReason(R.string.hint_why_w_wing, changed, digitsOfGroup(1))
        Technique.SWORDFISH -> HintReason(R.string.hint_why_swordfish, changed)
        Technique.UNIQUE_RECTANGLE_1 -> HintReason(R.string.hint_why_unique_rectangle, digitsOfGroup(0))
        Technique.NAKED_QUAD -> HintReason(R.string.hint_why_naked_quad, digitsOfGroup(0))
        Technique.HIDDEN_QUAD -> HintReason(R.string.hint_why_hidden_quad, digitsOfGroup(0))
        Technique.XYZ_WING -> HintReason(R.string.hint_why_xyz_wing, changed)
        Technique.SIMPLE_COLORING -> HintReason(coloringText(), changed)
        Technique.REMOTE_PAIRS -> HintReason(R.string.hint_why_remote_pairs, digitsOfGroup(0))
        Technique.EMPTY_RECTANGLE -> HintReason(R.string.hint_why_empty_rectangle, changed)
        Technique.UNIQUE_RECTANGLES_2_TO_6, Technique.HIDDEN_RECTANGLE -> HintReason(R.string.hint_why_rectangle, digitsOfGroup(0))
        Technique.BUG_PLUS_ONE -> HintReason(R.string.hint_why_bug, digitsOfGroup(0))
        Technique.JELLYFISH -> HintReason(R.string.hint_why_jellyfish, changed)
        Technique.FINNED_FISH -> HintReason(R.string.hint_why_finned_fish, changed)
        Technique.XY_CHAIN -> HintReason(R.string.hint_why_xy_chain, changed)
    }
}

private fun HintStep.digitsOfGroup(index: Int): Set<Int> = pattern.groups[index].map { it.digit }.toSet()

private fun HintStep.hiddenSingleText(board: Board): Int {
    val seen = pattern.blockers.flatMap(board::peers).toSet()
    val open = pattern.units.first().filter { board[it].value == null } - setOfNotNull(places).map { it.cell }.toSet()
    return if (seen.containsAll(open)) R.string.hint_why_hidden_single else R.string.hint_why_hidden_single_notes
}

private fun HintStep.nakedSingleText(board: Board): Int {
    val otherDigits = board.size.value - 1
    return if (pattern.blockers.size == otherDigits) R.string.hint_why_naked_single else R.string.hint_why_naked_single_notes
}

/** A color that meets itself falls as a whole. */
private fun HintStep.coloringText(): Int =
    if (pattern.groups.any { it.containsAll(removes) }) R.string.hint_why_coloring_clash else R.string.hint_why_coloring
