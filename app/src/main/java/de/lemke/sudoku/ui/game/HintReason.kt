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

/** The sentence [text], whose first argument lists [digits] and whose second one, if any, lists [otherDigits]. */
class HintReason(
    @param:StringRes val text: Int,
    val digits: Set<Int>,
    val otherDigits: Set<Int> = emptySet(),
)

/** The name of a strategy in the language of the app and in English, which most guides use. */
class StrategyName(
    @param:StringRes val local: Int,
    @param:StringRes val english: Int,
)

internal val Technique.strategyName: StrategyName
    get() =
        when (this) {
            Technique.FULL_HOUSE -> {
                StrategyName(R.string.strategy_full_house, R.string.strategy_full_house_english)
            }

            Technique.BOX_SINGLE, Technique.LINE_SINGLE -> {
                StrategyName(
                    R.string.strategy_hidden_single,
                    R.string.strategy_hidden_single_english,
                )
            }

            Technique.NAKED_SINGLE -> {
                StrategyName(R.string.strategy_naked_single, R.string.strategy_naked_single_english)
            }

            Technique.POINTING -> {
                StrategyName(R.string.strategy_pointing, R.string.strategy_pointing_english)
            }

            Technique.CLAIMING -> {
                StrategyName(R.string.strategy_claiming, R.string.strategy_claiming_english)
            }

            Technique.NAKED_PAIR -> {
                StrategyName(R.string.strategy_naked_pair, R.string.strategy_naked_pair_english)
            }

            Technique.HIDDEN_PAIR -> {
                StrategyName(R.string.strategy_hidden_pair, R.string.strategy_hidden_pair_english)
            }

            Technique.NAKED_TRIPLE -> {
                StrategyName(R.string.strategy_naked_triple, R.string.strategy_naked_triple_english)
            }

            Technique.HIDDEN_TRIPLE -> {
                StrategyName(R.string.strategy_hidden_triple, R.string.strategy_hidden_triple_english)
            }

            Technique.X_WING -> {
                StrategyName(R.string.strategy_x_wing, R.string.strategy_x_wing_english)
            }

            Technique.SKYSCRAPER -> {
                StrategyName(R.string.strategy_skyscraper, R.string.strategy_skyscraper_english)
            }

            Technique.TWO_STRING_KITE -> {
                StrategyName(R.string.strategy_kite, R.string.strategy_kite_english)
            }

            Technique.XY_WING -> {
                StrategyName(R.string.strategy_xy_wing, R.string.strategy_xy_wing_english)
            }

            Technique.W_WING -> {
                StrategyName(R.string.strategy_w_wing, R.string.strategy_w_wing_english)
            }

            Technique.SWORDFISH -> {
                StrategyName(R.string.strategy_swordfish, R.string.strategy_swordfish_english)
            }

            Technique.UNIQUE_RECTANGLE_1, Technique.UNIQUE_RECTANGLES_2_TO_6 -> {
                StrategyName(
                    R.string.strategy_unique_rectangle,
                    R.string.strategy_unique_rectangle_english,
                )
            }

            Technique.NAKED_QUAD -> {
                StrategyName(R.string.strategy_naked_quad, R.string.strategy_naked_quad_english)
            }

            Technique.HIDDEN_QUAD -> {
                StrategyName(R.string.strategy_hidden_quad, R.string.strategy_hidden_quad_english)
            }

            Technique.XYZ_WING -> {
                StrategyName(R.string.strategy_xyz_wing, R.string.strategy_xyz_wing_english)
            }

            Technique.SIMPLE_COLORING -> {
                StrategyName(R.string.strategy_simple_coloring, R.string.strategy_simple_coloring_english)
            }

            Technique.REMOTE_PAIRS -> {
                StrategyName(R.string.strategy_remote_pairs, R.string.strategy_remote_pairs_english)
            }

            Technique.EMPTY_RECTANGLE -> {
                StrategyName(R.string.strategy_empty_rectangle, R.string.strategy_empty_rectangle_english)
            }

            Technique.HIDDEN_RECTANGLE -> {
                StrategyName(R.string.strategy_hidden_rectangle, R.string.strategy_hidden_rectangle_english)
            }

            Technique.BUG_PLUS_ONE -> {
                StrategyName(R.string.strategy_bug, R.string.strategy_bug_english)
            }

            Technique.JELLYFISH -> {
                StrategyName(R.string.strategy_jellyfish, R.string.strategy_jellyfish_english)
            }

            Technique.FINNED_FISH -> {
                StrategyName(R.string.strategy_finned_fish, R.string.strategy_finned_fish_english)
            }

            Technique.XY_CHAIN -> {
                StrategyName(R.string.strategy_xy_chain, R.string.strategy_xy_chain_english)
            }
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
        Technique.UNIQUE_RECTANGLES_2_TO_6, Technique.HIDDEN_RECTANGLE -> HintReason(rectangleText(), digitsOfGroup(0))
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

/** Cells outside the rectangle form a set with the numbers that its corners hold besides the pair. */
private fun HintStep.rectangleText(): Int {
    val (corners, outlined) = pattern.groups.map { group -> group.map { it.cell }.toSet() }
    return if (corners.containsAll(outlined)) R.string.hint_why_rectangle else R.string.hint_why_rectangle_set
}

/** A color that meets itself falls as a whole. */
private fun HintStep.coloringText(): Int =
    if (pattern.groups.any { it.containsAll(removes) }) R.string.hint_why_coloring_clash else R.string.hint_why_coloring
