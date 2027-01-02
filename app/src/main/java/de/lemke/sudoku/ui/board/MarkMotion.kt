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

import kotlin.math.PI
import kotlin.math.cos

private const val BREATH_MILLIS = 2000L

/** Moves the marks along their [timeline]: they enter, then the newest ones breathe until they are paused. */
internal class MarkMotion private constructor(
    val timeline: MarkTimeline,
    private var elapsedMillis: Long,
    isPaused: Boolean,
) {
    var isPaused: Boolean = isPaused
        private set

    val isEntering: Boolean get() = elapsedMillis < timeline.enterMillis

    fun advance(millis: Long) {
        if (!isPaused) elapsedMillis += millis
    }

    /** Pauses the marks or lets them go on. Marks that still enter are there at once. Without a mark nothing goes on. */
    fun togglePause() {
        if (isEntering) elapsedMillis = timeline.enterMillis
        isPaused = !isPaused || timeline.newest.isEmpty()
    }

    /** Ends all motion with every mark at rest. */
    fun settle() {
        elapsedMillis = timeline.enterMillis
        isPaused = true
    }

    fun progressOf(mark: Mark): Float = timeline.progressOf(mark, elapsedMillis)

    /** How far [mark] has breathed in, from 0 at rest to 1. */
    fun breathOf(mark: Mark): Float {
        if (isEntering || mark !in timeline.newest) return 0f
        val turn = (elapsedMillis - timeline.enterMillis) % BREATH_MILLIS / BREATH_MILLIS.toFloat()
        return ((1 - cos(2 * PI * turn)) / 2).toFloat()
    }

    companion object {
        /** The [marks] enter a board that showed [before]. */
        fun entering(
            marks: BoardMarks,
            before: BoardMarks?,
        ) = MarkMotion(MarkTimeline(marks, before), elapsedMillis = 0, isPaused = false)

        /** The [marks] stand still from the start. */
        fun standing(marks: BoardMarks) = MarkMotion(MarkTimeline(marks, before = marks), elapsedMillis = 0, isPaused = true)
    }
}
