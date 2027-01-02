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

private class Entry(
    val startMillis: Long,
    val lengthMillis: Long,
)

/** How the marks of a part enter: each takes [lengthMillis], and the next part starts [holdMillis] after the last of them has started. */
private enum class Pace(
    val lengthMillis: Long,
    val holdMillis: Long,
    val stepMillis: Long,
    val spreadMillis: Long,
) {
    AREA(lengthMillis = 300, holdMillis = 400, stepMillis = 0, spreadMillis = 0),
    REASONS(lengthMillis = 300, holdMillis = 400, stepMillis = 180, spreadMillis = 800),
    RESULT(lengthMillis = 350, holdMillis = 350, stepMillis = 180, spreadMillis = 500),
    ;

    /** Many marks follow each other faster, so that all of them start within [spreadMillis]. */
    fun gapMillis(count: Int): Long = if (count == 1) 0 else minOf(stepMillis, spreadMillis / (count - 1))
}

private val MarkPart.pace: Pace
    get() =
        when (this) {
            MarkPart.AREA -> Pace.AREA
            MarkPart.REASONS -> Pace.REASONS
            MarkPart.RESULT -> Pace.RESULT
        }

/**
 * When each of [marks] enters a board that showed [before] until then: where to look first, then the reasons one by one, then the
 * result. A mark that was there before stands still.
 */
internal class MarkTimeline(
    marks: BoardMarks,
    before: BoardMarks?,
) {
    private val entries: Map<Mark, Entry>

    /** The marks that enter last. If nothing enters, the last part of all. */
    val newest: Set<Mark>

    /** The time until every mark is there. */
    val enterMillis: Long

    /** The cells of the area that were in it before. */
    val standingArea: Set<Int> = before?.area.orEmpty() intersect marks.area

    init {
        val parts = MarkPart.entries.map { part -> part.pace to marks.of(part) }
        val standing = before?.standingIn(marks).orEmpty()
        val entering = parts.map { (pace, all) -> pace to all - standing }.filter { (_, new) -> new.isNotEmpty() }
        var start = 0L
        entries =
            buildMap {
                for ((pace, new) in entering) {
                    val gap = pace.gapMillis(new.size)
                    new.forEachIndexed { index, mark -> put(mark, Entry(start + index * gap, pace.lengthMillis)) }
                    start += (new.size - 1) * gap + pace.holdMillis
                }
            }
        enterMillis = start
        newest =
            entering
                .ifEmpty { parts.filter { (_, all) -> all.isNotEmpty() } }
                .lastOrNull()
                ?.second
                .orEmpty()
                .toSet()
    }

    /** How much of [mark] is there after [elapsedMillis], from 0 to 1. */
    fun progressOf(
        mark: Mark,
        elapsedMillis: Long,
    ): Float {
        val entry = entries[mark] ?: return 1f
        return ((elapsedMillis - entry.startMillis).toFloat() / entry.lengthMillis).coerceIn(0f, 1f)
    }

    /** An area that grows enters again. */
    private fun BoardMarks.standingIn(marks: BoardMarks): Set<Mark> {
        val all = MarkPart.entries.flatMap(::of).toSet()
        return if (area.containsAll(marks.area)) all else all - Mark.Area
    }
}
