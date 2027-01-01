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
import de.lemke.sudoku.engine.Technique

enum class StrategyGroup(
    @param:StringRes val title: Int,
) {
    START(R.string.strategies_start),
    NOTES(R.string.strategies_notes),
}

class StrategyTexts(
    @param:StringRes val title: Int,
    @param:StringRes val english: Int,
    @param:StringRes val summary: Int,
    @param:StringRes val lookFor: Int,
    @param:StringRes val tip: Int,
)

/** The explained strategies in reading order. A page can cover several [techniques] of the engine; its [example] shows one of them. */
enum class StrategyPage(
    val group: StrategyGroup,
    val texts: StrategyTexts,
    val example: Example,
    val techniques: Set<Technique> = setOf(example.technique),
) {
    FULL_HOUSE(
        group = StrategyGroup.START,
        texts =
            StrategyTexts(
                title = R.string.strategy_full_house,
                english = R.string.strategy_full_house_english,
                summary = R.string.strategy_full_house_summary,
                lookFor = R.string.strategy_full_house_look,
                tip = R.string.strategy_full_house_tip,
            ),
        example =
            Example(
                puzzle = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
                position = "9235..81.1.8239.56.65..8329.1..5.69..8649.135.59...2..891625..35.2..49616.49..582",
                solution = "923576814148239756765148329417352698286497135359861247891625473532784961674913582",
                technique = Technique.FULL_HOUSE,
                result = "r4c3:7",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_full_house_area),
                        Scene(SceneStage.RESULT, R.string.strategy_full_house_result),
                        Scene(SceneStage.DONE, R.string.strategy_full_house_done),
                    ),
            ),
    ),
    HIDDEN_SINGLE(
        group = StrategyGroup.START,
        texts =
            StrategyTexts(
                title = R.string.strategy_hidden_single,
                english = R.string.strategy_hidden_single_english,
                summary = R.string.strategy_hidden_single_summary,
                lookFor = R.string.strategy_hidden_single_look,
                tip = R.string.strategy_hidden_single_tip,
            ),
        example =
            Example(
                puzzle = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
                position = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
                solution = "923576814148239756765148329417352698286497135359861247891625473532784961674913582",
                technique = Technique.BOX_SINGLE,
                result = "r2c3:8",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_hidden_single_area),
                        Scene(SceneStage.REASON, R.string.strategy_hidden_single_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_hidden_single_result),
                        Scene(SceneStage.DONE, R.string.strategy_hidden_single_done),
                    ),
            ),
        techniques = setOf(Technique.BOX_SINGLE, Technique.LINE_SINGLE),
    ),
    NAKED_SINGLE(
        group = StrategyGroup.START,
        texts =
            StrategyTexts(
                title = R.string.strategy_naked_single,
                english = R.string.strategy_naked_single_english,
                summary = R.string.strategy_naked_single_summary,
                lookFor = R.string.strategy_naked_single_look,
                tip = R.string.strategy_naked_single_tip,
            ),
        example =
            Example(
                puzzle = ".319286..59..6..........31...9.7..6875.........26....4....9.8.3.8..1.....635.4.9.",
                position = ".319286..59..6..........31...9.7..6875.........26....4....9.8.3.8..1.....635.4.9.",
                solution = "431928675597361482628457319349175268756842931812639754175296843984713526263584197",
                technique = Technique.NAKED_SINGLE,
                result = "r1c1:4",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_naked_single_area),
                        Scene(SceneStage.REASON, R.string.strategy_naked_single_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_naked_single_result),
                        Scene(SceneStage.DONE, R.string.strategy_naked_single_done),
                    ),
            ),
    ),
    POINTING(
        group = StrategyGroup.NOTES,
        texts =
            StrategyTexts(
                title = R.string.strategy_pointing,
                english = R.string.strategy_pointing_english,
                summary = R.string.strategy_pointing_summary,
                lookFor = R.string.strategy_pointing_look,
                tip = R.string.strategy_pointing_tip,
            ),
        example =
            Example(
                puzzle = "......63.8.7.5.2...6.....5.6.24.1.....8......41.............32...329..859..3.5..1",
                position = "245.1.63.897653214361.2495.6.2471.9.7.8...14.419....7.586147329173296485924385761",
                solution = "245918637897653214361724958652471893738569142419832576586147329173296485924385761",
                technique = Technique.POINTING,
                result = "r4c9:8 r6c9:8",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_pointing_area),
                        Scene(SceneStage.REASON, R.string.strategy_pointing_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_pointing_result),
                        Scene(SceneStage.DONE, R.string.strategy_pointing_done),
                    ),
            ),
    ),
    CLAIMING(
        group = StrategyGroup.NOTES,
        texts =
            StrategyTexts(
                title = R.string.strategy_claiming,
                english = R.string.strategy_claiming_english,
                summary = R.string.strategy_claiming_summary,
                lookFor = R.string.strategy_claiming_look,
                tip = R.string.strategy_claiming_tip,
            ),
        example =
            Example(
                puzzle = "..........8.42...6765....3.4.....8.1.....47..31.......6....5.1..392.85.......6..8",
                position = "241..3987983427156765..14324...3.8.18....47.331....645678345219139278564524..6378",
                solution = "241563987983427156765891432457632891896154723312789645678345219139278564524916378",
                technique = Technique.CLAIMING,
                result = "r4c4:9 r4c6:9 r5c4:9 r5c5:9",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_claiming_area),
                        Scene(SceneStage.REASON, R.string.strategy_claiming_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_claiming_result),
                        Scene(SceneStage.DONE, R.string.strategy_claiming_done),
                    ),
            ),
    ),
    NAKED_PAIR(
        group = StrategyGroup.NOTES,
        texts =
            StrategyTexts(
                title = R.string.strategy_naked_pair,
                english = R.string.strategy_naked_pair_english,
                summary = R.string.strategy_naked_pair_summary,
                lookFor = R.string.strategy_naked_pair_look,
                tip = R.string.strategy_naked_pair_tip,
            ),
        example =
            Example(
                puzzle = "63...21..7.1.45..9..916.....74..38921......4...2.5....8..7.......3.......57..9...",
                position = "635972184781345269429168...574613892168297.4.392854...8467.19..9135.64..2574.9...",
                solution = "635972184781345269429168357574613892168297543392854716846731925913526478257489631",
                technique = Technique.NAKED_PAIR,
                result = "r3c9:35 r9c9:3",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_naked_pair_area),
                        Scene(SceneStage.REASON, R.string.strategy_naked_pair_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_naked_pair_result),
                        Scene(SceneStage.DONE, R.string.strategy_naked_pair_done),
                    ),
            ),
    ),
    HIDDEN_PAIR(
        group = StrategyGroup.NOTES,
        texts =
            StrategyTexts(
                title = R.string.strategy_hidden_pair,
                english = R.string.strategy_hidden_pair_english,
                summary = R.string.strategy_hidden_pair_summary,
                lookFor = R.string.strategy_hidden_pair_look,
                tip = R.string.strategy_hidden_pair_tip,
            ),
        example =
            Example(
                puzzle = ".93..1..5......7.1.5.9......6.8.3.........42..49...58..34.15...57...8.62.........",
                position = ".93..1.454.....79115.9.4.38265843917.1...942..491..58.6342158795714983629.....154",
                solution = "793681245486352791152974638265843917817569423349127586634215879571498362928736154",
                technique = Technique.HIDDEN_PAIR,
                result = "r2c4:6 r2c5:268",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_hidden_pair_area),
                        Scene(SceneStage.REASON, R.string.strategy_hidden_pair_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_hidden_pair_result),
                        Scene(SceneStage.DONE, R.string.strategy_hidden_pair_done),
                    ),
            ),
    ),
    NAKED_TRIPLE(
        group = StrategyGroup.NOTES,
        texts =
            StrategyTexts(
                title = R.string.strategy_naked_triple,
                english = R.string.strategy_naked_triple_english,
                summary = R.string.strategy_naked_triple_summary,
                lookFor = R.string.strategy_naked_triple_look,
                tip = R.string.strategy_naked_triple_tip,
            ),
        example =
            Example(
                puzzle = "..56.3..84.9.5...31..7....498...5.....3..26...........2......1.3..2.18.......7...",
                position = "725643198469158..313872956498.365...5439.268.6.28.49352...8631.3..2918..8...37...",
                solution = "725643198469158723138729564981365472543972681672814935294586317357291846816437259",
                technique = Technique.NAKED_TRIPLE,
                result = "r9c2:5 r9c3:4 r9c9:2",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_naked_triple_area),
                        Scene(SceneStage.REASON, R.string.strategy_naked_triple_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_naked_triple_result),
                        Scene(SceneStage.DONE, R.string.strategy_naked_triple_done),
                    ),
            ),
    ),
    HIDDEN_TRIPLE(
        group = StrategyGroup.NOTES,
        texts =
            StrategyTexts(
                title = R.string.strategy_hidden_triple,
                english = R.string.strategy_hidden_triple_english,
                summary = R.string.strategy_hidden_triple_summary,
                lookFor = R.string.strategy_hidden_triple_look,
                tip = R.string.strategy_hidden_triple_tip,
            ),
        example =
            Example(
                puzzle = "...3..67.3..1..25.7.15.....5....97........8..42..8..............6...4.9..9.81...6",
                position = "9523486713.619725.7.15.....5186.97..67.4..8..42.78..6..349......652.4.9.29781...6",
                solution = "952348671386197254741562389518629743679453812423781965134976528865234197297815436",
                technique = Technique.HIDDEN_TRIPLE,
                result = "r7c8:1 r7c9:5 r8c9:3",
                scenes =
                    listOf(
                        Scene(SceneStage.AREA, R.string.strategy_hidden_triple_area),
                        Scene(SceneStage.REASON, R.string.strategy_hidden_triple_reason),
                        Scene(SceneStage.RESULT, R.string.strategy_hidden_triple_result),
                        Scene(SceneStage.DONE, R.string.strategy_hidden_triple_done),
                    ),
            ),
    ),
    ;

    val next: StrategyPage? get() = entries.getOrNull(ordinal + 1)

    /** The English name, null where the name in the language of the app is the same. */
    fun englishTitle(context: Context): String? = context.getString(texts.english).takeIf { it != context.getString(texts.title) }

    companion object {
        /** The page that explains [technique], null while it has none. */
        fun of(technique: Technique): StrategyPage? = entries.find { technique in it.techniques }
    }
}
