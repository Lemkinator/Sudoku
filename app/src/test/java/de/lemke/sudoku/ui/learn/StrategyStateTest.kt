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

import de.lemke.sudoku.R
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

class StrategyStateTest : ShouldSpec(
    {
        should("tell what to look for before the scenes") {
            val first = StrategyState(StrategyPage.POINTING)

            first.stepCount shouldBe 5
            first.text shouldBe R.string.strategy_pointing_look
            first.sceneIndex shouldBe 1
            first.forward() shouldBe StrategyState(StrategyPage.POINTING, stepIndex = 1)
            first.forward()?.text shouldBe R.string.strategy_pointing_area
            first.forward()?.sceneIndex shouldBe 0
        }

        should("show the area or the chain first where no scene gives a reason") {
            StrategyState(StrategyPage.FULL_HOUSE).sceneIndex shouldBe 0
            StrategyState(StrategyPage.LINKS).sceneIndex shouldBe 3
        }

        should("lead from the last step to the next page") {
            val last = StrategyState(StrategyPage.POINTING, stepIndex = 4)

            last.isLast shouldBe true
            last.forward() shouldBe StrategyState(StrategyPage.CLAIMING)
            last.back() shouldBe StrategyState(StrategyPage.POINTING, stepIndex = 3)
        }

        should("lead from the first step to the first step of the page before") {
            StrategyState(StrategyPage.POINTING).back() shouldBe StrategyState(StrategyPage.NAKED_SINGLE)
        }

        should("end before the first page and after the last one") {
            val lastPage = StrategyPage.entries.last()

            StrategyState(StrategyPage.FULL_HOUSE).back() shouldBe null
            StrategyState(lastPage, stepIndex = lastPage.example.scenes.size).forward() shouldBe null
        }
    },
)
