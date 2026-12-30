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

package de.lemke.sudoku.ui.statistics

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.PluralsRes
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.EffortStatistics
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.monthAndYear
import de.lemke.sudoku.ui.statistics.chart.Bar
import de.lemke.sudoku.ui.statistics.chart.BarChart
import de.lemke.sudoku.ui.statistics.chart.BarSegment
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private const val DAYS_PER_WEEK = 7
private const val LABELLED_HOURS = 6
private const val LAST_LABELLED_DAY = 29
private val LABELLED_DAYS = 1..LAST_LABELLED_DAY step DAYS_PER_WEEK

@get:ColorRes
internal val Difficulty.colorRes: Int
    get() =
        when (this) {
            Difficulty.VERY_EASY -> R.color.difficulty_very_easy
            Difficulty.EASY -> R.color.difficulty_easy
            Difficulty.MEDIUM -> R.color.difficulty_medium
            Difficulty.HARD -> R.color.difficulty_hard
            Difficulty.EXPERT -> R.color.difficulty_expert
        }

@get:PluralsRes
private val Effort.countRes: Int
    get() =
        when (this) {
            Effort.ERRORS -> R.plurals.error_count
            Effort.HINTS -> R.plurals.hint_count
            Effort.NOTES -> R.plurals.note_count
        }

internal fun Context.formatPlural(
    @PluralsRes plural: Int,
    count: Int,
): String = resources.getQuantityString(plural, count, formatCount(count))

private fun Context.solvedEntry(
    name: String,
    count: Int,
): String = getString(R.string.chart_entry, name, formatPlural(R.plurals.solved_count, count))

/** The wins per day or month, stacked by difficulty with the easiest at the bottom. */
internal fun Context.activityChart(card: StatisticsCard.Activity): BarChart {
    val locale = Locale.getDefault()
    val bars =
        card.bars.map { bar ->
            val (label, name) =
                when (card.period) {
                    ActivityPeriod.WEEK -> {
                        bar.start.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale) to formatWeekday(bar.start)
                    }

                    ActivityPeriod.MONTH -> {
                        formatCount(bar.start.dayOfMonth).takeIf { bar.start.dayOfMonth in LABELLED_DAYS } to formatWeekday(bar.start)
                    }

                    ActivityPeriod.YEAR -> {
                        bar.start.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale) to bar.start.monthAndYear
                    }
                }
            val wins = Difficulty.entries.mapNotNull { difficulty -> bar.wins[difficulty]?.let { difficulty to it } }
            val parts = wins.joinToString { (difficulty, count) -> "${difficulty.getLocalString(resources)} ${formatCount(count)}" }
            val entry = solvedEntry(name, bar.total)
            Bar(
                segments = wins.map { (difficulty, count) -> BarSegment(count, getColor(difficulty.colorRes)) },
                label = label,
                strongLabel = bar.isToday,
                value = null,
                description = if (wins.isEmpty()) entry else "$entry. $parts",
            )
        }
    return BarChart(bars, showAxis = true)
}

/** One bar per count, the one at [stressed] in the accent color and the others muted. */
private fun Context.accentBars(
    counts: List<Int>,
    stressed: Int,
    label: (Int) -> String?,
    value: (Int) -> String?,
    description: (Int) -> String,
): BarChart {
    val accent = getColor(R.color.primary_color_themed)
    val muted = getColor(R.color.statistics_accent_muted)
    val bars =
        counts.mapIndexed { index, count ->
            Bar(
                segments = listOf(BarSegment(count, if (index == stressed) accent else muted)),
                label = label(index),
                strongLabel = false,
                value = value(index),
                description = description(index),
            )
        }
    return BarChart(bars, showAxis = false)
}

/** The wins per hour of the day, named by [hours]. */
internal fun Context.hourChart(
    byHour: List<Int>,
    hours: List<String>,
): BarChart =
    accentBars(
        counts = byHour,
        stressed = byHour.indexOf(byHour.max()),
        label = { hour -> hours[hour].takeIf { hour % LABELLED_HOURS == 0 } },
        value = { null },
        description = { hour -> solvedEntry(getString(R.string.range_from_to, hours[hour], hours[hour + 1]), byHour[hour]) },
    )

/** The weekdays in the order of a week that starts on [firstDayOfWeek]. */
internal fun weekdays(firstDayOfWeek: DayOfWeek): List<DayOfWeek> = List(DAYS_PER_WEEK) { firstDayOfWeek.plus(it.toLong()) }

internal fun Context.weekdayChart(
    byWeekday: Map<DayOfWeek, Int>,
    firstDayOfWeek: DayOfWeek,
): BarChart {
    val locale = Locale.getDefault()
    val days = weekdays(firstDayOfWeek)
    val counts = days.map(byWeekday::getValue)
    return accentBars(
        counts = counts,
        stressed = counts.indexOf(counts.max()),
        label = { days[it].getDisplayName(TextStyle.SHORT_STANDALONE, locale) },
        value = { null },
        description = { solvedEntry(days[it].getDisplayName(TextStyle.FULL_STANDALONE, locale), counts[it]) },
    )
}

/** The highest solved level of each size, the highest of them stressed. */
internal fun Context.levelChart(levels: Map<SudokuSize, Int>): BarChart {
    val sizes = SudokuSize.entries
    val highest = sizes.map(levels::getValue)
    val names = sizes.map { it.getLocalString(resources) }
    return accentBars(
        counts = highest,
        stressed = highest.indexOf(highest.max()),
        label = { names[it] },
        value = { formatCount(highest[it]) },
        description = { getString(R.string.chart_entry, names[it], formatCount(highest[it])) },
    )
}

/** The solved games by their number of errors, hints or notes; the games without any are stressed. */
internal fun Context.effortChart(
    effort: Effort,
    values: EffortStatistics,
): BarChart {
    val limits = effort.bucketLimits
    val lowest = listOf(0) + limits.map { it + 1 }
    return accentBars(
        counts = values.buckets,
        stressed = 0,
        label = { bucket ->
            val low = lowest[bucket]
            val high = limits.getOrNull(bucket)
            when (high) {
                null -> "${formatCount(low)}+"
                low -> formatCount(low)
                else -> "${formatCount(low)}–${formatCount(high)}"
            }
        },
        value = { formatCount(values.buckets[it]) },
        description = { bucket ->
            val low = lowest[bucket]
            val high = limits.getOrNull(bucket)
            val name =
                when (high) {
                    null -> getString(R.string.or_more, formatPlural(effort.countRes, low))
                    low -> formatPlural(effort.countRes, low)
                    else -> getString(R.string.range_from_to, formatCount(low), formatPlural(effort.countRes, high))
                }
            solvedEntry(name, values.buckets[bucket])
        },
    )
}
