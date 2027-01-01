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

import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

class SceneScrollTest : ShouldSpec(
    {
        should("stay where the part already shows") {
            scrollToShow(150..250, current = 100, height = 200) shouldBe 100
        }

        should("move up to the start of a part above") {
            scrollToShow(50..150, current = 100, height = 200) shouldBe 50
        }

        should("move down until the end of a part below shows") {
            scrollToShow(250..350, current = 100, height = 200) shouldBe 150
        }

        should("show the start of a part that is taller than the window") {
            scrollToShow(150..450, current = 100, height = 200) shouldBe 150
        }
    },
)
