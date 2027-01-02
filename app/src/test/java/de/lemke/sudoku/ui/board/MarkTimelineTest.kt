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

import de.lemke.sudoku.engine.Candidate
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

private val area = setOf(0, 1, 2)
private val marks = BoardMarks(area = area, blockers = setOf(3, 4, 5), ruledOut = notesOf(8, 0, 1), target = 2)

class MarkTimelineTest : ShouldSpec(
    {
        should("let the area enter first, then the reasons one by one and then the result") {
            val timeline = MarkTimeline(marks, before = null)

            timeline.progressOf(Mark.Area, 150) shouldBe 0.5f
            listOf(3, 4, 5).map { timeline.progressOf(Mark.Number(it), 730) } shouldBe listOf(1f, 0.5f, 0f)
            timeline.progressOf(Mark.RuledOut(Candidate(0, 8)), 1160) shouldBe 0f
            timeline.progressOf(Mark.RuledOut(Candidate(0, 8)), 1335) shouldBe 0.5f
            timeline.progressOf(Mark.Ring(2), 1870) shouldBe 1f
            timeline.enterMillis shouldBe 1870L
        }

        should("start with the first part that has a new mark") {
            val timeline = MarkTimeline(marks, before = BoardMarks(area = area))

            timeline.progressOf(Mark.Area, 0) shouldBe 1f
            timeline.progressOf(Mark.Number(3), 150) shouldBe 0.5f
            timeline.enterMillis shouldBe 1470L
        }

        should("let an area enter again that grows, but not one that shrinks") {
            val grown = MarkTimeline(BoardMarks(area = area + 9), before = BoardMarks(area = area))
            val shrunk = MarkTimeline(BoardMarks(area = area - 1), before = BoardMarks(area = area))

            grown.progressOf(Mark.Area, 0) shouldBe 0f
            grown.standingArea shouldBe area
            shrunk.progressOf(Mark.Area, 0) shouldBe 1f
            shrunk.enterMillis shouldBe 0L
        }

        should("start many marks closer together") {
            val timeline = MarkTimeline(BoardMarks(blockers = (0..8).toSet()), before = null)

            timeline.progressOf(Mark.Number(1), 250) shouldBe (0.5f plusOrMinus 0.001f)
            timeline.progressOf(Mark.Number(8), 800) shouldBe 0f
            timeline.enterMillis shouldBe 1200L
        }

        should("call the last part with a new mark the newest") {
            val result = setOf(Mark.RuledOut(Candidate(0, 8)), Mark.RuledOut(Candidate(1, 8)), Mark.Ring(2))

            MarkTimeline(marks, before = null).newest shouldBe result
            MarkTimeline(marks, before = marks.copy(blockers = setOf(3, 4))).newest shouldBe setOf(Mark.Number(5))
            MarkTimeline(marks, before = marks).newest shouldBe result
            MarkTimeline(BoardMarks(), before = null).newest.shouldBeEmpty()
        }
    },
)
