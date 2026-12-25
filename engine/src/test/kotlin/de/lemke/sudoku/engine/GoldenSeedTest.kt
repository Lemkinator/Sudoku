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

import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

internal data class Golden(
    val boxRows: Int,
    val boxColumns: Int,
    val givens: Int,
    val seed: Long,
    val puzzle: String,
    val solution: String,
    val rated: Rated? = null,
)

/** The rating of a golden puzzle, without a hardest step if it needs more than all of them. */
internal class Rated(
    val hardest: Technique?,
    val effort: Double = 0.0,
)

internal val GOLDEN =
    listOf(
        Golden(
            2,
            2,
            4,
            1,
            "0000031001023000",
            "1423231441323241",
            rated = Rated(Technique.BOX_SINGLE, 6.6167),
        ),
        Golden(
            2,
            2,
            4,
            2,
            "0340040000010000",
            "1342241342313124",
            rated = Rated(Technique.BOX_SINGLE, 8.8333),
        ),
        Golden(
            2,
            2,
            4,
            3,
            "0000302000410000",
            "4213312423411432",
        ),
        Golden(
            2,
            3,
            12,
            1,
            "001000625000000506500304030002004000",
            "341265625143413526562314136452254631",
            rated = Rated(Technique.BOX_SINGLE, 15.0333),
        ),
        Golden(
            2,
            3,
            12,
            2,
            "200000301602000030000200006005003106",
            "265413341652612534534261126345453126",
            rated = Rated(Technique.BOX_SINGLE, 15.5833),
        ),
        Golden(
            2,
            3,
            12,
            3,
            "000040060002302560000120000250600000",
            "231645564312312564456123143256625431",
            rated = Rated(Technique.BOX_SINGLE, 15.2333),
        ),
        Golden(
            3,
            3,
            23,
            1,
            "080067020004090000300000780608500000090000030451009000006000041007004000000000006",
            "189367524274895613365142789638571492792486135451239867826753941917624358543918276",
            rated = Rated(Technique.XY_WING, 74.2500),
        ),
        Golden(
            3,
            3,
            23,
            2,
            "100000097000040600000600508630010000050000800004000015000270000000506900005000204",
            "126358497583749621947621538639815742251437869874962315398274156412586973765193284",
            rated = Rated(Technique.LINE_SINGLE, 41.9500),
        ),
        Golden(
            3,
            3,
            23,
            3,
            "010000500005000047800900006254030700300040000070200000080007100000000000000396250",
            "416873592935162847827954316254639781368741925179285634583427169692518473741396258",
            rated = Rated(Technique.W_WING, 110.5833),
        ),
        Golden(
            4,
            4,
            116,
            1,
            "001000F34AC00000000574062008090BG80B2ED00795A0F002A00800DG03670E" +
                "6A00000B0009003000000C00E046000F00203D5E0B000000C050906001D20B00" +
                "0B02000D0500C00G000D03B00F600508000CF0E0002D0000108005043C000F02" +
                "E0BA56GC048120002190D00A50BEF0C00000020FGD0C000900780000023A0000",
            "761EG9F34ACB8D25FDC574A62E1839GBG83B2ED16795A4FC92A4B8C5DGF3671E" +
                "6AEF412BC8597G3DBGD1AC87E346529F89273D5EABGF4C61C4539F6G71D2EB8A" +
                "3BF21A9D85E7C64GA7GDC3B21F6495E8456CFGE8B92D1A731E8965743CAGDFB2" +
                "EFBA56GC948123D7219GD73A56BEF8C45346821FGD7CBEA9DC78EB49F23AG156",
            rated = Rated(Technique.XY_CHAIN, 213.9071),
        ),
        Golden(
            4,
            4,
            116,
            2,
            "1A0060B00F090043C00010000050FD0E0B2700000300CA0050F000000C010700" +
                "0EG2C0A000357009000A3BG000000E0400D05F20G900000000594000C0870032" +
                "21A070080DCF09E007300ECDB0A00800F0E50000907004000D0C945000086070" +
                "006000F0079D02C1E000D60520G0000A000000415E000G8D0G1000EC0BF00607",
            "1A8E6CBG7FD92543C94G1732A85BFD6EDB27E59F634GCA1856F3AD84EC2197GB" +
                "BEG2C8A6D43571F98C7A3BG9F612DE5434D15F27G9BE8CA66F5941DECA87GB32" +
                "21A47G683DCFB9E59736FECDB5A4182GF8E5231B9G76A4DCGDBC945A12E8637F" +
                "456BGAF3879DE2C1E398D67521GC4FBA72CFB9415E6A3G8DAG1D82EC4BF35697",
            rated = Rated(Technique.NAKED_SINGLE, 128.4385),
        ),
        Golden(
            4,
            4,
            116,
            3,
            "D00080400E00320AE03560DF0BG100C900000E09000400506100BC00805A000E" +
                "A0600100002C09700CD0A067E00010G01B5300000F00D0607940G0300600C0BF" +
                "4D0900G00C000007G0C003000040AB2D5F0BD0E0A702000003A0000B0D0GF000" +
                "B006027000D0E005802040060A0000010701EDA020650008300C900000700600",
            "DGBF8745CE96321AE2356ADF7BG148C9C87A3E19D2F46G5B6194BC2G835A7DFE" +
                "AE6GF1BD542C8973FCD8A467E9B315G21B53C982GFA7DE647942G53E168DCABF" +
                "4D192FGA6CEB5387G6CE7391F548AB2D5F8BD6E4A732G19C23A758CB9D1GF4E6" +
                "B4G6127C38D9EFA5852D4GF6BACE973197F1EDA32G65BC483AEC9B58417F26DG",
            rated = Rated(hardest = null),
        ),
    )

private const val RADIX = 17

private fun String.cells() = map { it.digitToInt(RADIX) }

class GoldenSeedTest : ShouldSpec() {
    init {
        GOLDEN.forEach { golden ->
            val side = golden.boxRows * golden.boxColumns
            should("give the recorded ${side}x$side puzzle for seed ${golden.seed}") {
                val generated = SudokuEngine().generate(Rules.boxes(golden.boxRows, golden.boxColumns), golden.givens, golden.seed)

                generated.solution shouldBe golden.solution.cells()
                generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 } shouldBe golden.puzzle.cells()
            }
        }

        GOLDEN.filter { it.boxRows * it.boxColumns <= 9 }.forEach { golden ->
            val side = golden.boxRows * golden.boxColumns
            should("have only the recorded solution of ${side}x$side seed ${golden.seed} for a naive solver") {
                val solutions = NaiveSolver(golden.boxRows, golden.boxColumns).solutions(golden.puzzle.cells(), stopAt = 2)

                solutions shouldBe listOf(golden.solution.cells())
            }
        }

        should("check no 9x9 clue of 1000 seeds with more than 57 nodes") {
            val rules = Rules.boxes(3, 3)

            val removals =
                (0L until 1_000).map { seed ->
                    val random = SplitMix64(seed)
                    val board = BoardFactory(Limits()).create(rules, random) {}
                    ClueRemoval(rules, Limits()).remove(board, 23, random) {}
                }

            removals.sumOf { it.spentChecks } shouldBe 0
            removals.maxOf { it.highestCheck } shouldBe 57
        }
    }
}
