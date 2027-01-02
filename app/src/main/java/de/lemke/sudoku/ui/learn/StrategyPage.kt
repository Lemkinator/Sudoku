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

/** The scene of the page about links that shows a whole chain. */
private const val LINK_CHAIN_SCENE = 3

enum class StrategyGroup(
    @param:StringRes val title: Int,
) {
    START(R.string.strategies_start),
    NOTES(R.string.strategies_notes),
    PATTERNS(R.string.strategies_patterns),
    LINKS(R.string.strategies_links),
    ONE_SOLUTION(R.string.strategies_one_solution),
    RARE(R.string.strategies_rare),
}

class StrategyTexts(
    @param:StringRes val title: Int,
    @param:StringRes val english: Int,
    @param:StringRes val summary: Int,
    @param:StringRes val lookFor: Int,
    @param:StringRes val tip: Int,
)

/**
 * The explained strategies in reading order. A page can cover several [techniques] of the engine, and its [example] shows one of them.
 * A page that explains an idea behind them has none.
 */
enum class StrategyPage(
    val group: StrategyGroup,
    val texts: StrategyTexts,
    val example: Example,
    val techniques: Set<Technique> = setOfNotNull((example as? StepExample)?.technique),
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
            StepExample(
                puzzle = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
                position = "9235..81.1.8239.56.65..8329.1..5.69..8649.135.59...2..891625..35.2..49616.49..582",
                solution = "923576814148239756765148329417352698286497135359861247891625473532784961674913582",
                technique = Technique.FULL_HOUSE,
                result = "r4c3:7",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_full_house_area),
                        StepScene(SceneStage.RESULT, R.string.strategy_full_house_result),
                        StepScene(SceneStage.DONE, R.string.strategy_full_house_done),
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
            StepExample(
                puzzle = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
                position = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
                solution = "923576814148239756765148329417352698286497135359861247891625473532784961674913582",
                technique = Technique.BOX_SINGLE,
                result = "r2c3:8",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_hidden_single_area),
                        StepScene(SceneStage.REASON, R.string.strategy_hidden_single_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_hidden_single_result),
                        StepScene(SceneStage.DONE, R.string.strategy_hidden_single_done),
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
            StepExample(
                puzzle = ".319286..59..6..........31...9.7..6875.........26....4....9.8.3.8..1.....635.4.9.",
                position = ".319286..59..6..........31...9.7..6875.........26....4....9.8.3.8..1.....635.4.9.",
                solution = "431928675597361482628457319349175268756842931812639754175296843984713526263584197",
                technique = Technique.NAKED_SINGLE,
                result = "r1c1:4",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_naked_single_area),
                        StepScene(SceneStage.REASON, R.string.strategy_naked_single_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_naked_single_result),
                        StepScene(SceneStage.DONE, R.string.strategy_naked_single_done),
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
            StepExample(
                puzzle = "......63.8.7.5.2...6.....5.6.24.1.....8......41.............32...329..859..3.5..1",
                position = "245.1.63.897653214361.2495.6.2471.9.7.8...14.419....7.586147329173296485924385761",
                solution = "245918637897653214361724958652471893738569142419832576586147329173296485924385761",
                technique = Technique.POINTING,
                result = "r4c9:8 r6c9:8",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_pointing_area),
                        StepScene(SceneStage.REASON, R.string.strategy_pointing_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_pointing_result),
                        StepScene(SceneStage.DONE, R.string.strategy_pointing_done),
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
            StepExample(
                puzzle = "..........8.42...6765....3.4.....8.1.....47..31.......6....5.1..392.85.......6..8",
                position = "241..3987983427156765..14324...3.8.18....47.331....645678345219139278564524..6378",
                solution = "241563987983427156765891432457632891896154723312789645678345219139278564524916378",
                technique = Technique.CLAIMING,
                result = "r4c4:9 r4c6:9 r5c4:9 r5c5:9",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_claiming_area),
                        StepScene(SceneStage.REASON, R.string.strategy_claiming_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_claiming_result),
                        StepScene(SceneStage.DONE, R.string.strategy_claiming_done),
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
            StepExample(
                puzzle = "63...21..7.1.45..9..916.....74..38921......4...2.5....8..7.......3.......57..9...",
                position = "635972184781345269429168...574613892168297.4.392854...8467.19..9135.64..2574.9...",
                solution = "635972184781345269429168357574613892168297543392854716846731925913526478257489631",
                technique = Technique.NAKED_PAIR,
                result = "r3c9:35 r9c9:3",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_naked_pair_area),
                        StepScene(SceneStage.REASON, R.string.strategy_naked_pair_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_naked_pair_result),
                        StepScene(SceneStage.DONE, R.string.strategy_naked_pair_done),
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
            StepExample(
                puzzle = ".93..1..5......7.1.5.9......6.8.3.........42..49...58..34.15...57...8.62.........",
                position = ".93..1.454.....79115.9.4.38265843917.1...942..491..58.6342158795714983629.....154",
                solution = "793681245486352791152974638265843917817569423349127586634215879571498362928736154",
                technique = Technique.HIDDEN_PAIR,
                result = "r2c4:6 r2c5:268",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_hidden_pair_area),
                        StepScene(SceneStage.REASON, R.string.strategy_hidden_pair_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_hidden_pair_result),
                        StepScene(SceneStage.DONE, R.string.strategy_hidden_pair_done),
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
            StepExample(
                puzzle = "..56.3..84.9.5...31..7....498...5.....3..26...........2......1.3..2.18.......7...",
                position = "725643198469158..313872956498.365...5439.268.6.28.49352...8631.3..2918..8...37...",
                solution = "725643198469158723138729564981365472543972681672814935294586317357291846816437259",
                technique = Technique.NAKED_TRIPLE,
                result = "r9c2:5 r9c3:4 r9c9:2",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_naked_triple_area),
                        StepScene(SceneStage.REASON, R.string.strategy_naked_triple_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_naked_triple_result),
                        StepScene(SceneStage.DONE, R.string.strategy_naked_triple_done),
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
            StepExample(
                puzzle = "...3..67.3..1..25.7.15.....5....97........8..42..8..............6...4.9..9.81...6",
                position = "9523486713.619725.7.15.....5186.97..67.4..8..42.78..6..349......652.4.9.29781...6",
                solution = "952348671386197254741562389518629743679453812423781965134976528865234197297815436",
                technique = Technique.HIDDEN_TRIPLE,
                result = "r7c8:1 r7c9:5 r8c9:3",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_hidden_triple_area),
                        StepScene(SceneStage.REASON, R.string.strategy_hidden_triple_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_hidden_triple_result),
                        StepScene(SceneStage.DONE, R.string.strategy_hidden_triple_done),
                    ),
            ),
    ),
    X_WING(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_x_wing,
                english = R.string.strategy_x_wing_english,
                summary = R.string.strategy_x_wing_summary,
                lookFor = R.string.strategy_x_wing_look,
                tip = R.string.strategy_x_wing_tip,
            ),
        example =
            StepExample(
                puzzle = "..38...2.982.45.....6.3....8..1....773...69....4.....84..96.1........7493..4.....",
                position = "5738..42698264537114673289586.1.423773.2869.42.4.....842.96.1.36...2.7493..4....2",
                solution = "573891426982645371146732895869154237731286954254379618425967183618523749397418562",
                technique = Technique.X_WING,
                result = "r4c3:5 r6c8:5 r8c3:5 r9c3:5 r9c8:5",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_x_wing_area),
                        StepScene(SceneStage.REASON, R.string.strategy_x_wing_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_x_wing_result),
                        StepScene(SceneStage.DONE, R.string.strategy_x_wing_done),
                    ),
            ),
    ),
    SKYSCRAPER(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_skyscraper,
                english = R.string.strategy_skyscraper_english,
                summary = R.string.strategy_skyscraper_summary,
                lookFor = R.string.strategy_skyscraper_look,
                tip = R.string.strategy_skyscraper_tip,
            ),
        example =
            StepExample(
                puzzle = "..4.....226....93.3..8...4....2...89...4.....9.13...7.5..713........6......5.8..6",
                position = "1946378522681549373..89264164.271.897.248916.98136527452671349881.946.2.4.9528.16",
                solution = "194637852268154937375892641643271589752489163981365274526713498817946325439528716",
                technique = Technique.SKYSCRAPER,
                result = "r5c2:3 r8c3:3",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_skyscraper_area),
                        StepScene(SceneStage.REASON, R.string.strategy_skyscraper_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_skyscraper_result),
                        StepScene(SceneStage.DONE, R.string.strategy_skyscraper_done),
                    ),
            ),
    ),
    TWO_STRING_KITE(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_kite,
                english = R.string.strategy_kite_english,
                summary = R.string.strategy_kite_summary,
                lookFor = R.string.strategy_kite_look,
                tip = R.string.strategy_kite_tip,
            ),
        example =
            StepExample(
                puzzle = "5...76....3...1...1.....3...........4...25...6.9.17.5.....8...23.1..9..4.4.5..97.",
                position = "59.376..8.38..1...16...83......93...4.3.25...6894172539..184632321769584846532971",
                solution = "594376128238941765167258349752893416413625897689417253975184632321769584846532971",
                technique = Technique.TWO_STRING_KITE,
                result = "r4c9:7",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_kite_area),
                        StepScene(SceneStage.REASON, R.string.strategy_kite_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_kite_result),
                        StepScene(SceneStage.DONE, R.string.strategy_kite_done),
                    ),
            ),
    ),
    SWORDFISH(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_swordfish,
                english = R.string.strategy_swordfish_english,
                summary = R.string.strategy_swordfish_summary,
                lookFor = R.string.strategy_swordfish_look,
                tip = R.string.strategy_swordfish_tip,
            ),
        example =
            StepExample(
                puzzle = "1..6.....34....1....94..6.79.8....25...79.....2.3........9.857..1..43..6......3..",
                position = "17.6.9...3468.71...894.16.7938164725.5.792....2.385....6391857..1..43..6.9..763..",
                solution = "175639248346827159289451637938164725651792483724385961463918572517243896892576314",
                technique = Technique.SWORDFISH,
                result = "r1c5:2 r1c9:2 r8c1:2 r9c1:2 r9c9:2",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_swordfish_area),
                        StepScene(SceneStage.REASON, R.string.strategy_swordfish_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_swordfish_result),
                        StepScene(SceneStage.DONE, R.string.strategy_swordfish_done),
                    ),
            ),
    ),
    XY_WING(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_xy_wing,
                english = R.string.strategy_xy_wing_english,
                summary = R.string.strategy_xy_wing_summary,
                lookFor = R.string.strategy_xy_wing_look,
                tip = R.string.strategy_xy_wing_tip,
            ),
        example =
            StepExample(
                puzzle = "...1.....3.....27.....238.9.82....6.56.8...1.4.75....8..4.69...7....1.9..31.5....",
                position = "279148...3486952716157238491829347655638729144975163288.4.691.77.6.81.9.931.57.8.",
                solution = "279148536348695271615723849182934765563872914497516328824369157756281493931457682",
                technique = Technique.XY_WING,
                result = "r8c2:2",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_xy_wing_area),
                        StepScene(SceneStage.REASON, R.string.strategy_xy_wing_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_xy_wing_result),
                        StepScene(SceneStage.DONE, R.string.strategy_xy_wing_done),
                    ),
            ),
    ),
    XYZ_WING(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_xyz_wing,
                english = R.string.strategy_xyz_wing_english,
                summary = R.string.strategy_xyz_wing_summary,
                lookFor = R.string.strategy_xyz_wing_look,
                tip = R.string.strategy_xyz_wing_tip,
            ),
        example =
            StepExample(
                puzzle = ".4.7....5.9.52.7.8....8.941.........5.92.....7...9..3.1......866....325....8.....",
                position = "8467193253915247682753869414..6...975.92...147.849..321..9..4866871432599.486.173",
                solution = "846719325391524768275386941412635897539278614768491532123957486687143259954862173",
                technique = Technique.XYZ_WING,
                result = "r4c5:5",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_xyz_wing_area),
                        StepScene(SceneStage.REASON, R.string.strategy_xyz_wing_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_xyz_wing_result),
                        StepScene(SceneStage.DONE, R.string.strategy_xyz_wing_done),
                    ),
            ),
    ),
    W_WING(
        group = StrategyGroup.PATTERNS,
        texts =
            StrategyTexts(
                title = R.string.strategy_w_wing,
                english = R.string.strategy_w_wing_english,
                summary = R.string.strategy_w_wing_summary,
                lookFor = R.string.strategy_w_wing_look,
                tip = R.string.strategy_w_wing_tip,
            ),
        example =
            StepExample(
                puzzle = "8....62.....541.....4......97.........54..18...2..9......2....769......54.1....6.",
                position = "819..6254236541798754...63197861..423654..189142..9.765832649176971..425421...863",
                solution = "819376254236541798754982631978613542365427189142859376583264917697138425421795863",
                technique = Technique.W_WING,
                result = "r6c5:8",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_w_wing_area),
                        StepScene(SceneStage.REASON, R.string.strategy_w_wing_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_w_wing_result),
                        StepScene(SceneStage.DONE, R.string.strategy_w_wing_done),
                    ),
            ),
    ),
    LINKS(
        group = StrategyGroup.LINKS,
        texts =
            StrategyTexts(
                title = R.string.strategy_links,
                english = R.string.strategy_links_english,
                summary = R.string.strategy_links_summary,
                lookFor = R.string.strategy_links_look,
                tip = R.string.strategy_links_tip,
            ),
        example =
            HandMarkedExample(
                puzzle = ".6352.9..9.....2.........835.7...1..2...4.......89..7...54...28.....6...1....83.9",
                position = "86352.9..9.1.8.2...521.9.83587..2194219745836.3.891572.9541..28.289.6...1..2.83.9",
                solution = "863527941971384265452169783587632194219745836634891572795413628328956417146278359",
                scenes =
                    listOf(
                        HandMarkedScene(R.string.strategy_links_strong, units = "c2", filled = "r2c2:7 r9c2:7"),
                        HandMarkedScene(R.string.strategy_links_weak, units = "r3", filled = "r3c1:7 r3c5:7 r3c7:7"),
                        HandMarkedScene(R.string.strategy_links_cell, filled = "r9c5:57"),
                        HandMarkedScene(
                            text = R.string.strategy_links_chain,
                            units = "b1 c2 r9",
                            filled = "r3c1:7 r9c2:7",
                            outlined = "r2c2:7 r9c5:7",
                        ),
                        HandMarkedScene(R.string.strategy_links_ends, filled = "r3c1:7", outlined = "r9c5:7"),
                    ),
                searchSceneIndex = LINK_CHAIN_SCENE,
            ),
    ),
    REMOTE_PAIRS(
        group = StrategyGroup.LINKS,
        texts =
            StrategyTexts(
                title = R.string.strategy_remote_pairs,
                english = R.string.strategy_remote_pairs_english,
                summary = R.string.strategy_remote_pairs_summary,
                lookFor = R.string.strategy_remote_pairs_look,
                tip = R.string.strategy_remote_pairs_tip,
            ),
        example =
            StepExample(
                puzzle = "....3..29..9..2..7......46.4.1.2.6..23..6..7....39..1.1...7....7..6..54..6...4...",
                position = "....361296.9.423.73..9..46.491.2.6.323.46197..7639.2141...738967.36.954.96...473.",
                solution = "547836129619542387382917465491728653235461978876395214154273896723689541968154732",
                technique = Technique.REMOTE_PAIRS,
                result = "r2c2:58",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_remote_pairs_area),
                        StepScene(SceneStage.REASON, R.string.strategy_remote_pairs_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_remote_pairs_result),
                        StepScene(SceneStage.DONE, R.string.strategy_remote_pairs_done),
                    ),
            ),
    ),
    SIMPLE_COLORING(
        group = StrategyGroup.LINKS,
        texts =
            StrategyTexts(
                title = R.string.strategy_simple_coloring,
                english = R.string.strategy_simple_coloring_english,
                summary = R.string.strategy_simple_coloring_summary,
                lookFor = R.string.strategy_simple_coloring_look,
                tip = R.string.strategy_simple_coloring_tip,
            ),
        example =
            StepExample(
                puzzle = ".6352.9..9.....2.........835.7...1..2...4.......89..7...54...28.....6...1....83.9",
                position = "86352.9..9.1.8.2...521.9.83587..2194219745836.3.891572.9541..28.289.6...1..2.83.9",
                solution = "863527941971384265452169783587632194219745836634891572795413628328956417146278359",
                technique = Technique.SIMPLE_COLORING,
                result = "r3c5:7",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_simple_coloring_area),
                        StepScene(SceneStage.REASON, R.string.strategy_simple_coloring_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_simple_coloring_result),
                        StepScene(SceneStage.DONE, R.string.strategy_simple_coloring_done),
                    ),
            ),
    ),
    EMPTY_RECTANGLE(
        group = StrategyGroup.LINKS,
        texts =
            StrategyTexts(
                title = R.string.strategy_empty_rectangle,
                english = R.string.strategy_empty_rectangle_english,
                summary = R.string.strategy_empty_rectangle_summary,
                lookFor = R.string.strategy_empty_rectangle_look,
                tip = R.string.strategy_empty_rectangle_tip,
            ),
        example =
            StepExample(
                puzzle = "1..9..5...3.6.........2.8.35.....4....2.9..8..84....9.9.3..17.........12.2.4.8...",
                position = "1..983524238645.7.4..1278635..8.243...2.94.8..84..629.9.32.174884...9.12.214.8.5.",
                solution = "167983524238645971495127863519872436672394185384516297953261748846759312721438659",
                technique = Technique.EMPTY_RECTANGLE,
                result = "r9c9:6",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_empty_rectangle_area),
                        StepScene(SceneStage.REASON, R.string.strategy_empty_rectangle_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_empty_rectangle_result),
                        StepScene(SceneStage.RESULT, R.string.strategy_empty_rectangle_result_other),
                        StepScene(SceneStage.DONE, R.string.strategy_empty_rectangle_done),
                    ),
            ),
    ),
    XY_CHAIN(
        group = StrategyGroup.LINKS,
        texts =
            StrategyTexts(
                title = R.string.strategy_xy_chain,
                english = R.string.strategy_xy_chain_english,
                summary = R.string.strategy_xy_chain_summary,
                lookFor = R.string.strategy_xy_chain_look,
                tip = R.string.strategy_xy_chain_tip,
            ),
        example =
            StepExample(
                puzzle = ".5.6......4.7......76.8..92.......8...4.16.......4532.21.....4......4.7....2.3...",
                position = "958632417142759.3.376481592...927.848243167597..84532.217568943...19427.4..273.6.",
                solution = "958632417142759836376481592531927684824316759769845321217568943683194275495273168",
                technique = Technique.XY_CHAIN,
                result = "r4c1:6 r4c2:6 r6c9:6",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_xy_chain_area),
                        StepScene(SceneStage.REASON, R.string.strategy_xy_chain_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_xy_chain_result),
                        StepScene(SceneStage.DONE, R.string.strategy_xy_chain_done),
                    ),
            ),
    ),
    UNIQUE_RECTANGLE_1(
        group = StrategyGroup.ONE_SOLUTION,
        texts =
            StrategyTexts(
                title = R.string.strategy_unique_rectangle,
                english = R.string.strategy_unique_rectangle_english,
                summary = R.string.strategy_unique_rectangle_summary,
                lookFor = R.string.strategy_unique_rectangle_look,
                tip = R.string.strategy_unique_rectangle_tip,
            ),
        example =
            StepExample(
                puzzle = "...6.9.....4...2...7......8....4..85..9....1....52.6...3.286..9..........2..1.4.3",
                position = "...639147394178256176452938...94..8554986..12...52.694431286579...394821928715463",
                solution = "285639147394178256176452938762941385549863712813527694431286579657394821928715463",
                technique = Technique.UNIQUE_RECTANGLE_1,
                result = "r4c6:37",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_unique_rectangle_area),
                        StepScene(SceneStage.REASON, R.string.strategy_unique_rectangle_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_unique_rectangle_result),
                        StepScene(SceneStage.DONE, R.string.strategy_unique_rectangle_done),
                    ),
            ),
    ),
    UNIQUE_RECTANGLES_2_TO_6(
        group = StrategyGroup.ONE_SOLUTION,
        texts =
            StrategyTexts(
                title = R.string.strategy_rectangles_2_to_6,
                english = R.string.strategy_rectangles_2_to_6_english,
                summary = R.string.strategy_rectangles_2_to_6_summary,
                lookFor = R.string.strategy_rectangles_2_to_6_look,
                tip = R.string.strategy_rectangles_2_to_6_tip,
            ),
        example =
            StepExample(
                puzzle = "4..1.......26.8..4..1....2.2.9....73....7.5....84.3.1..93.1....6...8.2..5...9.4..",
                position = "4.51......726.81.4..1.4..2.249..1.73136.7.54.7584.391.893214...614.8.239527396481",
                solution = "485127396972638154361549827249851673136972548758463912893214765614785239527396481",
                technique = Technique.UNIQUE_RECTANGLES_2_TO_6,
                result = "r1c6:9 r3c1:9",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_rectangles_2_to_6_area),
                        StepScene(SceneStage.REASON, R.string.strategy_rectangles_2_to_6_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_rectangles_2_to_6_result),
                        StepScene(SceneStage.DONE, R.string.strategy_rectangles_2_to_6_done),
                    ),
            ),
    ),
    HIDDEN_RECTANGLE(
        group = StrategyGroup.ONE_SOLUTION,
        texts =
            StrategyTexts(
                title = R.string.strategy_hidden_rectangle,
                english = R.string.strategy_hidden_rectangle_english,
                summary = R.string.strategy_hidden_rectangle_summary,
                lookFor = R.string.strategy_hidden_rectangle_look,
                tip = R.string.strategy_hidden_rectangle_tip,
            ),
        example =
            StepExample(
                puzzle = "...4....7.1.......728...6.3....5..2.9.5.........869.5.4....8..137.1..8.....79....",
                position = "6934825175146..2..7289156431.635..2.9.52.1..623786915446.5.8..137.1..8.585179.4.2",
                solution = "693482517514673289728915643146357928985241376237869154462538791379124865851796432",
                technique = Technique.HIDDEN_RECTANGLE,
                result = "r7c8:3",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_hidden_rectangle_area),
                        StepScene(SceneStage.REASON, R.string.strategy_hidden_rectangle_reason),
                        StepScene(SceneStage.REASON, R.string.strategy_hidden_rectangle_reason_opposite),
                        StepScene(SceneStage.RESULT, R.string.strategy_hidden_rectangle_result),
                        StepScene(SceneStage.DONE, R.string.strategy_hidden_rectangle_done),
                    ),
            ),
    ),
    BUG_PLUS_ONE(
        group = StrategyGroup.ONE_SOLUTION,
        texts =
            StrategyTexts(
                title = R.string.strategy_bug,
                english = R.string.strategy_bug_english,
                summary = R.string.strategy_bug_summary,
                lookFor = R.string.strategy_bug_look,
                tip = R.string.strategy_bug_tip,
            ),
        example =
            StepExample(
                puzzle = "...5..9.....7....2.4....56.....3.8..4.6.5....7.9....1...5....8.91.2...4......1..7",
                position = "6235149785917..432847...561152637894486159723739...615275...189918275346364..1257",
                solution = "623514978591768432847923561152637894486159723739482615275346189918275346364891257",
                technique = Technique.BUG_PLUS_ONE,
                result = "r6c5:24",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_bug_area),
                        StepScene(SceneStage.REASON, R.string.strategy_bug_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_bug_result),
                        StepScene(SceneStage.DONE, R.string.strategy_bug_done),
                    ),
            ),
    ),
    FINNED_FISH(
        group = StrategyGroup.RARE,
        texts =
            StrategyTexts(
                title = R.string.strategy_finned_fish,
                english = R.string.strategy_finned_fish_english,
                summary = R.string.strategy_finned_fish_summary,
                lookFor = R.string.strategy_finned_fish_look,
                tip = R.string.strategy_finned_fish_tip,
            ),
        example =
            StepExample(
                puzzle = ".5..6...8.24.........8..39......49..4.6.1...77....3.419......8.6.1.9..7......75..",
                position = "359.61.28824....1.1678..39.51...493.436.1..5779...3.41975..618.6.1.9..7.2.31.7569",
                solution = "359461728824739615167825394518274936436918257792653841975346182681592473243187569",
                technique = Technique.FINNED_FISH,
                result = "r9c5:4",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_finned_fish_area),
                        StepScene(SceneStage.REASON, R.string.strategy_finned_fish_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_finned_fish_result),
                        StepScene(SceneStage.RESULT, R.string.strategy_finned_fish_result_other),
                        StepScene(SceneStage.DONE, R.string.strategy_finned_fish_done),
                    ),
            ),
    ),
    NAKED_QUAD(
        group = StrategyGroup.RARE,
        texts =
            StrategyTexts(
                title = R.string.strategy_naked_quad,
                english = R.string.strategy_naked_quad_english,
                summary = R.string.strategy_naked_quad_summary,
                lookFor = R.string.strategy_naked_quad_look,
                tip = R.string.strategy_naked_quad_tip,
            ),
        example =
            StepExample(
                puzzle = "...4.....9..758.......93.5........181.6.2.....98.3...28....6..4.5.2...71.243...8.",
                position = "...462...9..758......193.5.....4..181.682.....98.317.28...76..465.284.7172431..8.",
                solution = "385462197961758243247193856532647918176829435498531762813976524659284371724315689",
                technique = Technique.NAKED_QUAD,
                result = "r1c7:39 r2c7:36 r2c8:36 r3c7:6",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_naked_quad_area),
                        StepScene(SceneStage.REASON, R.string.strategy_naked_quad_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_naked_quad_result),
                        StepScene(SceneStage.DONE, R.string.strategy_naked_quad_done),
                    ),
            ),
    ),
    HIDDEN_QUAD(
        group = StrategyGroup.RARE,
        texts =
            StrategyTexts(
                title = R.string.strategy_hidden_quad,
                english = R.string.strategy_hidden_quad_english,
                summary = R.string.strategy_hidden_quad_summary,
                lookFor = R.string.strategy_hidden_quad_look,
                tip = R.string.strategy_hidden_quad_tip,
            ),
        example =
            StepExample(
                puzzle = "..1.......8.69...3.3..548...16...72..9.......3.2....4......5......7.2.8.....4839.",
                position = "..1873....8.691..3.3.2548..416389725.9.427.3.372516948...9.5......7.258....14839.",
                solution = "251873469784691253639254817416389725895427136372516948128935674943762581567148392",
                technique = Technique.HIDDEN_QUAD,
                result = "r7c1:267 r7c3:47 r8c1:6 r8c3:4",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_hidden_quad_area),
                        StepScene(SceneStage.REASON, R.string.strategy_hidden_quad_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_hidden_quad_result),
                        StepScene(SceneStage.DONE, R.string.strategy_hidden_quad_done),
                    ),
            ),
    ),
    JELLYFISH(
        group = StrategyGroup.RARE,
        texts =
            StrategyTexts(
                title = R.string.strategy_jellyfish,
                english = R.string.strategy_jellyfish_english,
                summary = R.string.strategy_jellyfish_summary,
                lookFor = R.string.strategy_jellyfish_look,
                tip = R.string.strategy_jellyfish_tip,
            ),
        example =
            StepExample(
                puzzle = ".....2.....294.318...3..6.26.548.1....16..9...8......5.26......1..5...3..54.71...",
                position = "8....2..9..294.318...3.86.26.548.12...16..98..8.....65.268....11.85..23.354271896",
                solution = "837162549562947318419358672695483127741625983283719465926834751178596234354271896",
                technique = Technique.JELLYFISH,
                result = "r1c2:7 r3c1:7 r3c2:7 r6c1:7 r6c6:7 r7c1:7",
                scenes =
                    listOf(
                        StepScene(SceneStage.AREA, R.string.strategy_jellyfish_area),
                        StepScene(SceneStage.REASON, R.string.strategy_jellyfish_reason),
                        StepScene(SceneStage.RESULT, R.string.strategy_jellyfish_result),
                        StepScene(SceneStage.DONE, R.string.strategy_jellyfish_done),
                    ),
            ),
    ),
    ;

    /** Whether the strategy proves something only on a puzzle with exactly one solution. */
    val needsOneSolution: Boolean get() = group == StrategyGroup.ONE_SOLUTION

    val next: StrategyPage? get() = entries.getOrNull(ordinal + 1)

    val previous: StrategyPage? get() = entries.getOrNull(ordinal - 1)

    /** The English name, null where the name in the language of the app is the same. */
    fun englishTitle(context: Context): String? = context.getString(texts.english).takeIf { it != context.getString(texts.title) }

    companion object {
        /** The page that explains [technique]. */
        fun of(technique: Technique): StrategyPage = entries.first { technique in it.techniques }
    }
}
