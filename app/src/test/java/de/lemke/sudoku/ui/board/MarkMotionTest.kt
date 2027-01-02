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

package de.lemke.sudoku.ui.board

import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

private val marks = BoardMarks(area = setOf(0, 1), target = 1)
private val ring = Mark.Ring(1)
private const val ENTER_MILLIS = 750L

class MarkMotionTest : ShouldSpec(
    {
        should("let the marks enter and then the newest breathe") {
            val motion = MarkMotion.entering(marks, before = null)

            motion.isEntering shouldBe true
            motion.progressOf(ring) shouldBe 0f
            motion.breathOf(ring) shouldBe 0f

            motion.advance(ENTER_MILLIS)
            motion.isEntering shouldBe false
            motion.progressOf(ring) shouldBe 1f
            motion.breathOf(ring) shouldBe 0f

            motion.advance(500)
            motion.breathOf(ring) shouldBe (0.5f plusOrMinus 0.001f)
            motion.advance(500)
            motion.breathOf(ring) shouldBe 1f
            motion.breathOf(Mark.Area) shouldBe 0f
            motion.advance(1000)
            motion.breathOf(ring) shouldBe 0f
        }

        should("keep a paused breath until it goes on") {
            val motion = MarkMotion.entering(marks, before = null)
            motion.advance(ENTER_MILLIS + 1000)

            motion.togglePause()
            motion.advance(500)
            motion.isPaused shouldBe true
            motion.breathOf(ring) shouldBe 1f

            motion.togglePause()
            motion.advance(500)
            motion.breathOf(ring) shouldBe (0.5f plusOrMinus 0.001f)
        }

        should("show every mark at once if it is paused while they enter") {
            val motion = MarkMotion.entering(marks, before = null)
            motion.advance(100)

            motion.togglePause()

            motion.isPaused shouldBe true
            motion.progressOf(ring) shouldBe 1f
        }

        should("stand still until a tap if nothing is new") {
            val motion = MarkMotion.standing(marks)
            motion.advance(500)

            motion.progressOf(ring) shouldBe 1f
            motion.breathOf(ring) shouldBe 0f

            motion.togglePause()
            motion.advance(1000)
            motion.breathOf(ring) shouldBe 1f
        }

        should("have nothing to let go on without a mark") {
            val motion = MarkMotion.standing(BoardMarks())

            motion.togglePause()

            motion.isPaused shouldBe true
        }

        should("end at rest") {
            val motion = MarkMotion.entering(marks, before = null)
            motion.advance(ENTER_MILLIS + 1000)

            motion.settle()

            motion.isPaused shouldBe true
            motion.breathOf(ring) shouldBe 0f
        }
    },
)
