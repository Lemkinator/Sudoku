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

import android.content.Context
import androidx.annotation.StringRes
import de.lemke.sudoku.R

/** What other apps and books call an explained strategy, and the [page] that explains it here. */
enum class StrategyName(
    @param:StringRes val title: Int,
    @param:StringRes val english: Int,
    val page: StrategyPage,
) {
    LAST_DIGIT(R.string.strategy_name_last_digit, R.string.strategy_name_last_digit_english, StrategyPage.FULL_HOUSE),
    LAST_FREE_CELL(R.string.strategy_name_last_free_cell, R.string.strategy_name_last_free_cell_english, StrategyPage.FULL_HOUSE),
    LAST_REMAINING_CELL(
        R.string.strategy_name_last_remaining_cell,
        R.string.strategy_name_last_remaining_cell_english,
        StrategyPage.HIDDEN_SINGLE,
    ),
    PINNED_DIGIT(R.string.strategy_name_pinned_digit, R.string.strategy_name_pinned_digit, StrategyPage.HIDDEN_SINGLE),
    LAST_POSSIBLE_NUMBER(
        R.string.strategy_name_last_possible_number,
        R.string.strategy_name_last_possible_number_english,
        StrategyPage.NAKED_SINGLE,
    ),
    OBVIOUS_SINGLE(R.string.strategy_name_obvious_single, R.string.strategy_name_obvious_single_english, StrategyPage.NAKED_SINGLE),
    SOLE_CANDIDATE(R.string.strategy_name_sole_candidate, R.string.strategy_name_sole_candidate_english, StrategyPage.NAKED_SINGLE),
    FORCED_DIGIT(R.string.strategy_name_forced_digit, R.string.strategy_name_forced_digit, StrategyPage.NAKED_SINGLE),
    LOCKED_CANDIDATES_1(
        R.string.strategy_name_locked_candidates_1,
        R.string.strategy_name_locked_candidates_1_english,
        StrategyPage.POINTING,
    ),
    POINTING_TRIPLE(R.string.strategy_name_pointing_triple, R.string.strategy_name_pointing_triple_english, StrategyPage.POINTING),
    CANDIDATE_LINES(R.string.strategy_name_candidate_lines, R.string.strategy_name_candidate_lines, StrategyPage.POINTING),
    LOCKED_CANDIDATES_2(
        R.string.strategy_name_locked_candidates_2,
        R.string.strategy_name_locked_candidates_2_english,
        StrategyPage.CLAIMING,
    ),
    BOX_LINE_REDUCTION(R.string.strategy_name_box_line_reduction, R.string.strategy_name_box_line_reduction_english, StrategyPage.CLAIMING),
    OBVIOUS_PAIR(R.string.strategy_name_obvious_pair, R.string.strategy_name_obvious_pair_english, StrategyPage.NAKED_PAIR),
    OBVIOUS_TRIPLE(R.string.strategy_name_obvious_triple, R.string.strategy_name_obvious_triple_english, StrategyPage.NAKED_TRIPLE),
    Y_WING(R.string.strategy_name_y_wing, R.string.strategy_name_y_wing_english, StrategyPage.XY_WING),
    SINGLES_CHAINS(R.string.strategy_name_singles_chains, R.string.strategy_name_singles_chains_english, StrategyPage.SIMPLE_COLORING),
    HINGE(R.string.strategy_name_hinge, R.string.strategy_name_hinge, StrategyPage.EMPTY_RECTANGLE),
    RECTANGLE_ELIMINATION(
        R.string.strategy_name_rectangle_elimination,
        R.string.strategy_name_rectangle_elimination,
        StrategyPage.EMPTY_RECTANGLE,
    ),
    UNIQUENESS_TEST_1(
        R.string.strategy_name_uniqueness_test_1,
        R.string.strategy_name_uniqueness_test_1_english,
        StrategyPage.UNIQUE_RECTANGLE_1,
    ),
    UNIQUENESS_TEST_2_TO_6(
        R.string.strategy_name_uniqueness_test_2_to_6,
        R.string.strategy_name_uniqueness_test_2_to_6_english,
        StrategyPage.UNIQUE_RECTANGLES_2_TO_6,
    ),
    BIVALUE_UNIVERSAL_GRAVE(
        R.string.strategy_name_bivalue_universal_grave,
        R.string.strategy_name_bivalue_universal_grave_english,
        StrategyPage.BUG_PLUS_ONE,
    ),
    FINNED_X_WING(R.string.strategy_name_finned_x_wing, R.string.strategy_name_finned_x_wing_english, StrategyPage.FINNED_FISH),
    SASHIMI_X_WING(R.string.strategy_name_sashimi_x_wing, R.string.strategy_name_sashimi_x_wing_english, StrategyPage.FINNED_FISH),
    ;

    /** The English name, null where the name in the language of the app is the same. */
    fun englishTitle(context: Context): String? = context.getString(english).takeIf { it != context.getString(title) }
}
