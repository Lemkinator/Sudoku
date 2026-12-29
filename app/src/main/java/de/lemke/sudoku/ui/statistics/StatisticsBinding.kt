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
import android.content.res.ColorStateList
import android.graphics.Typeface.BOLD
import android.graphics.Typeface.NORMAL
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.text.bold
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import com.google.android.material.tabs.TabLayout
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.StatisticsFigureBinding
import de.lemke.sudoku.databinding.StatisticsItemActivityBinding
import de.lemke.sudoku.databinding.StatisticsItemDailyBinding
import de.lemke.sudoku.databinding.StatisticsItemDifficultyBinding
import de.lemke.sudoku.databinding.StatisticsItemEffortBinding
import de.lemke.sudoku.databinding.StatisticsItemPerfectStreakBinding
import de.lemke.sudoku.databinding.StatisticsItemRecordsBinding
import de.lemke.sudoku.databinding.StatisticsItemStartedBinding
import de.lemke.sudoku.databinding.StatisticsItemTimeWinBinding
import de.lemke.sudoku.databinding.StatisticsItemTimesBinding
import de.lemke.sudoku.databinding.StatisticsItemUsageBinding
import de.lemke.sudoku.databinding.StatisticsItemWhenBinding
import de.lemke.sudoku.databinding.StatisticsRowGroupBinding
import de.lemke.sudoku.databinding.StatisticsRowLegendBinding
import de.lemke.sudoku.databinding.StatisticsRowLevelsBinding
import de.lemke.sudoku.databinding.StatisticsRowRecordBinding
import de.lemke.sudoku.databinding.StatisticsRowStartedBinding
import de.lemke.sudoku.databinding.StatisticsRowTimeBinding
import de.lemke.sudoku.databinding.StatisticsUsageRingBinding
import de.lemke.sudoku.domain.model.Assist
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.GameType
import de.lemke.sudoku.domain.model.Records
import de.lemke.sudoku.domain.model.Share
import de.lemke.sudoku.domain.model.SolveTimes
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.monthAndYear
import de.lemke.sudoku.ui.statistics.chart.CalendarMonth
import de.lemke.sudoku.ui.statistics.chart.RingSlice
import dev.oneuiproject.oneui.widget.RoundedTabLayout
import java.time.format.TextStyle
import java.util.Locale
import de.lemke.commonutils.R as commonutilsR
import de.lemke.commonutils.android.R as commonutilsAndroidR

private const val DISABLED_ALPHA = 0.4f
private const val MIN_WINS_FOR_PLAY_TIMES = 5
private const val TREND_COLUMN = 2
private const val RINGS_PER_ROW = 4
private const val COMPACT_RINGS_PER_ROW = 2
private const val ROW_GAP_DP = 10
private const val FIGURE_GAP_DP = 8
private const val LEGEND_GAP_DP = 20
private const val LEGEND_TOP_DP = 12
private const val DOT_DP = 8
private const val DOT_GAP_DP = 4
private const val NO_VALUE = "–"

/** What the switches and arrows of the page change. */
interface StatisticsListener {
    fun onPeriodSelected(period: ActivityPeriod)

    fun onActivityMoved(steps: Int)

    fun onSizeSelected(size: SudokuSize)

    fun onMonthMoved(steps: Int)

    fun onPlayTimeSelected(playTime: PlayTime)

    fun onEffortSelected(effort: Effort)
}

private val View.inflater: LayoutInflater get() = LayoutInflater.from(context)

private fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

/** Shows [selected] as the tab of [values] in this order. */
private fun <T> RoundedTabLayout.bindSwitch(
    values: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
) {
    clearOnTabSelectedListeners()
    selectTab(getTabAt(values.indexOf(selected)))
    boldSelectedTab()
    addOnTabSelectedListener(
        object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                boldSelectedTab()
                onSelected(values[tab.position])
            }

            override fun onTabUnselected(tab: TabLayout.Tab) { /* no-op */ }

            override fun onTabReselected(tab: TabLayout.Tab) { /* no-op */ }
        },
    )
}

/** The library makes a selected tab bold and never takes that back. */
private fun TabLayout.boldSelectedTab() {
    (getChildAt(0) as ViewGroup).children.forEachIndexed { index, tab ->
        val text = tab.findViewById<TextView>(android.R.id.text1)
        text.setTypeface(android.graphics.Typeface.create(text.typeface, if (index == selectedTabPosition) BOLD else NORMAL))
    }
}

private fun ImageButton.bindArrow(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    isEnabled = enabled
    alpha = if (enabled) 1f else DISABLED_ALPHA
    setOnClickListener { onClick() }
}

private fun StatisticsFigureBinding.render(
    @StringRes title: Int,
    number: String,
    of: String? = null,
) {
    label.setText(title)
    value.text = number
    suffix.text = of
    suffix.isVisible = of != null
}

/** Puts the figures of a card side by side, or below each other in a narrow column. */
private fun LinearLayout.arrangeFigures(compact: Boolean) {
    orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    children.filterNot { it is Space }.drop(1).forEach {
        it.updateLayoutParams<LinearLayout.LayoutParams> { marginStart = if (compact) 0 else dp(FIGURE_GAP_DP) }
    }
}

internal fun StatisticsItemDifficultyBinding.render(
    card: StatisticsCard.Difficulties,
    compact: Boolean,
) {
    val context = root.context
    val solved = card.solved.values.sumOf { it.part }
    content.orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    legend.updateLayoutParams<LinearLayout.LayoutParams> {
        width = if (compact) MATCH_PARENT else 0
        weight = if (compact) 0f else 1f
        marginStart = if (compact) 0 else root.dp(LEGEND_GAP_DP)
        topMargin = if (compact) root.dp(LEGEND_TOP_DP) else 0
    }
    ring.slices = Difficulty.entries.map { RingSlice(card.solved.getValue(it).part, context.getColor(it.colorRes)) }
    ring.whole = solved
    total.text = formatCount(solved)
    legend.removeAllViews()
    Difficulty.entries.forEach { difficulty ->
        val row = StatisticsRowLegendBinding.inflate(root.inflater, legend, true)
        val count = card.solved.getValue(difficulty).part
        val name = difficulty.getLocalString(context.resources)
        val percent = context.resources.formatPercent(Share(count, solved))
        row.dot.backgroundTintList = ColorStateList.valueOf(context.getColor(difficulty.colorRes))
        row.name.text = name
        row.count.text = formatCount(count)
        row.percent.text = percent
        row.root.contentDescription =
            context.getString(R.string.chart_entry, name, "${context.formatPlural(R.plurals.solved_count, count)}, $percent")
    }
}

/** Puts the two cards of a pair side by side, or below each other in a narrow column. */
private fun LinearLayout.arrangePair(
    first: View,
    second: View,
    compact: Boolean,
) {
    orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    for (card in listOf(first, second)) {
        card.updateLayoutParams<LinearLayout.LayoutParams> {
            width = if (compact) MATCH_PARENT else 0
            height = if (compact) WRAP_CONTENT else MATCH_PARENT
            weight = if (compact) 0f else 1f
        }
    }
    // A spacer between the cards would keep a wrapping row from taking their height.
    second.updateLayoutParams<LinearLayout.LayoutParams> {
        val gap = 2 * resources.getDimensionPixelSize(R.dimen.statistics_card_margin)
        topMargin = if (compact) gap else 0
        marginStart = if (compact) 0 else gap
    }
}

internal fun StatisticsItemTimeWinBinding.render(
    card: StatisticsCard.TimeAndWinRate,
    compact: Boolean,
) {
    val context = root.context
    pair.arrangePair(first.root, second.root, compact)
    first.title.setText(R.string.time_played)
    first.sub.isVisible = card.firstGame != null
    first.sub.text = card.firstGame?.let { context.getString(R.string.since_month, it.monthAndYear) }
    first.number.text = context.resources.formatDuration(card.secondsPlayed)
    first.detail.isVisible = card.averageSeconds != null
    first.detail.text = card.averageSeconds?.let { context.getString(R.string.average_time, formatGameTime(it)) }
    second.title.setText(R.string.win_rate)
    second.sub.text = context.getString(R.string.solved_of_started, formatCount(card.wins.part), formatCount(card.wins.whole))
    second.number.text = context.resources.formatPercent(card.wins)
    second.bar.isVisible = true
    second.bar.progress = card.wins.percent
}

internal fun StatisticsItemActivityBinding.render(
    card: StatisticsCard.Activity,
    listener: StatisticsListener,
    compact: Boolean,
) {
    val context = root.context
    tabs.bindSwitch(ActivityPeriod.entries, card.period, listener::onPeriodSelected)
    header.orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    header.gravity = if (compact) Gravity.END else Gravity.CENTER_VERTICAL
    totals.updateLayoutParams<LinearLayout.LayoutParams> {
        width = if (compact) MATCH_PARENT else 0
        weight = if (compact) 0f else 1f
    }
    label.setText(
        when {
            !card.isCurrent -> R.string.solved_title
            card.period == ActivityPeriod.WEEK -> R.string.solved_this_week
            card.period == ActivityPeriod.MONTH -> R.string.solved_this_month
            else -> R.string.solved_this_year
        },
    )
    total.text = formatCount(card.total)
    comparison.showComparison(card)
    range.text =
        when (card.period) {
            ActivityPeriod.WEEK -> context.formatDays(card.start, card.period.move(card.start, 1))
            ActivityPeriod.MONTH -> card.start.monthAndYear
            ActivityPeriod.YEAR -> card.start.year.toString()
        }
    earlier.bindArrow(card.hasEarlier) { listener.onActivityMoved(-1) }
    later.bindArrow(!card.isCurrent) { listener.onActivityMoved(1) }
    chart.chart = context.activityChart(card)
}

/** The change against the period before. A current period that is not ahead yet states the other total without judging it. */
private fun TextView.showComparison(card: StatisticsCard.Activity) {
    val previous = card.previous
    val more = previous != null && card.total > previous
    val judged = more || !card.isCurrent
    text = previous?.let { context.comparisonText(card, it) }
    setTextColor(
        context.getColor(
            if (judged) {
                commonutilsR.color.commonutils_primary_text_icon_color
            } else {
                commonutilsAndroidR.color.commonutils_secondary_text_icon_color
            },
        ),
    )
    setCompoundDrawablesRelativeWithIntrinsicBounds(if (more) R.drawable.ic_statistics_up else 0, 0, 0, 0)
}

private fun Context.comparisonText(
    card: StatisticsCard.Activity,
    previous: Int,
): String {
    val difference = card.total - previous
    return when {
        card.isCurrent && difference > 0 -> {
            val more =
                when (card.period) {
                    ActivityPeriod.WEEK -> R.string.more_than_last_week
                    ActivityPeriod.MONTH -> R.string.more_than_last_month
                    ActivityPeriod.YEAR -> R.string.more_than_last_year
                }
            getString(more, formatCount(difference))
        }

        card.isCurrent -> {
            val last =
                when (card.period) {
                    ActivityPeriod.WEEK -> R.string.last_week_value
                    ActivityPeriod.MONTH -> R.string.last_month_value
                    ActivityPeriod.YEAR -> R.string.last_year_value
                }
            getString(last, formatCount(previous))
        }

        difference > 0 -> {
            getString(R.string.more_than_before, formatCount(difference))
        }

        difference < 0 -> {
            getString(R.string.fewer_than_before, formatCount(-difference))
        }

        else -> {
            getString(R.string.same_as_before)
        }
    }
}

internal fun StatisticsItemTimesBinding.render(
    card: StatisticsCard.Times,
    listener: StatisticsListener,
    compact: Boolean,
) {
    val context = root.context
    tabs.bindSwitch(SudokuSize.entries, card.size, listener::onSizeSelected)
    sentence.isVisible = card.times.isEmpty()
    sentence.text = context.getString(R.string.times_empty, card.size.getLocalString(context.resources))
    table.isVisible = card.times.isNotEmpty()
    table.removeViews(1, table.childCount - 1)
    table.setColumnCollapsed(TREND_COLUMN, compact)
    Difficulty.entries.forEach { difficulty ->
        val row = StatisticsRowTimeBinding.inflate(root.inflater, table, false)
        table.addView(row.root)
        row.render(difficulty, card.times[difficulty])
    }
}

private fun StatisticsRowTimeBinding.render(
    difficulty: Difficulty,
    times: SolveTimes?,
) {
    val context = root.context
    val color = context.getColor(difficulty.colorRes)
    val difficultyName = difficulty.getLocalString(context.resources)
    val solved = context.formatPlural(R.plurals.solved_count, times?.count ?: 0)
    val bestTime = times?.let { formatGameTime(it.best) }
    val averageTime = times?.let { formatGameTime(it.average) }
    val values = times?.trend.orEmpty()
    dot.backgroundTintList = ColorStateList.valueOf(color)
    name.text = difficultyName
    count.text = solved
    trend.lineColor = color
    trend.values = values
    best.text = bestTime ?: NO_VALUE
    average.text = averageTime ?: NO_VALUE
    val spoken =
        listOfNotNull(
            solved,
            bestTime?.let { "${context.getString(R.string.best)} $it" },
            averageTime?.let { "${context.getString(R.string.average)} $it" },
            values
                .takeIf { it.isNotEmpty() }
                ?.let { context.getString(R.string.trend_from_to, formatGameTime(it.first()), formatGameTime(it.last())) },
        )
    root.contentDescription = context.getString(R.string.chart_entry, difficultyName, spoken.joinToString())
}

internal fun StatisticsItemDailyBinding.render(
    card: StatisticsCard.Daily,
    listener: StatisticsListener,
    compact: Boolean,
) {
    val context = root.context
    val daily = card.daily
    figures.arrangeFigures(compact)
    listOf(streak, best, thisMonth).forEach { TextViewCompat.setTextAppearance(it.value, R.style.Statistics_Number_Large) }
    streak.render(R.string.days_in_a_row, formatCount(daily.streak))
    best.render(R.string.best_streak, formatCount(daily.bestStreak))
    thisMonth.render(
        R.string.this_month,
        formatCount(daily.thisMonth.part),
        daily.thisMonth.whole
            .takeIf { it > 0 }
            ?.let { context.getString(R.string.of_number, formatCount(it)) },
    )
    monthTitle.text = card.month.atDay(1).monthAndYear
    earlier.bindArrow(card.hasEarlier) { listener.onMonthMoved(-1) }
    later.bindArrow(card.hasLater) { listener.onMonthMoved(1) }
    calendar.month = CalendarMonth(card.month, card.firstDayOfWeek, daily.solved, card.today)
}

internal fun StatisticsItemWhenBinding.render(
    card: StatisticsCard.PlayTimes,
    listener: StatisticsListener,
) {
    val context = root.context
    tabs.bindSwitch(PlayTime.entries, card.playTime, listener::onPlayTimeSelected)
    val enough = card.byHour.sum() >= MIN_WINS_FOR_PLAY_TIMES
    sentence.isVisible = !enough
    sentence.setText(R.string.when_empty)
    content.isVisible = enough
    when (card.playTime) {
        PlayTime.HOUR -> {
            val hour = card.byHour.indexOf(card.byHour.max())
            label.setText(R.string.most_solved_between)
            value.text = context.getString(R.string.hour_range, context.formatHour(hour), context.formatHour(hour + 1))
            chart.chart = context.hourChart(card.byHour)
        }

        PlayTime.WEEKDAY -> {
            val day = weekdays(card.firstDayOfWeek).maxBy(card.byWeekday::getValue)
            label.setText(R.string.most_solved_on)
            value.text = day.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
            chart.chart = context.weekdayChart(card.byWeekday, card.firstDayOfWeek)
        }
    }
}

internal fun StatisticsItemEffortBinding.render(
    card: StatisticsCard.Efforts,
    listener: StatisticsListener,
    compact: Boolean,
) {
    val values = card.values
    tabs.bindSwitch(Effort.entries, card.effort, listener::onEffortSelected)
    sentence.isVisible = card.wins == 0
    sentence.setText(R.string.effort_empty)
    content.isVisible = card.wins > 0
    val counted = values.games > 0
    figures.isVisible = counted
    figures.arrangeFigures(compact)
    chartTitle.isVisible = counted
    chart.isVisible = counted
    normalOnly.isVisible = card.effort == Effort.HINTS
    without.render(R.string.wins_without, formatCount(values.without))
    average.render(R.string.average, formatAverage(values.average))
    most.render(R.string.most, formatCount(values.most))
    chartTitle.setText(
        when (card.effort) {
            Effort.ERRORS -> R.string.solved_by_errors
            Effort.HINTS -> R.string.solved_by_hints
            Effort.NOTES -> R.string.solved_by_notes
        },
    )
    chart.chart = root.context.effortChart(card.effort, values)
}

internal fun StatisticsItemPerfectStreakBinding.render(
    card: StatisticsCard.PerfectAndStreak,
    compact: Boolean,
) {
    val context = root.context
    val share = card.perfect.share
    pair.arrangePair(first.root, second.root, compact)
    first.title.setText(R.string.perfect_games)
    first.sub.text = context.formatPlural(R.plurals.perfect_games_count, share.part)
    first.number.text = if (share.whole == 0) NO_VALUE else context.resources.formatPercent(share)
    first.line.isVisible = card.perfect.trend.isNotEmpty()
    first.line.values = card.perfect.trend
    second.title.setText(R.string.win_streak)
    second.sub.text = context.formatPlural(R.plurals.best_win_streak_games, card.streak.best)
    second.number.text = formatCount(card.streak.current)
    second.dots.isVisible = card.streak.recent.isNotEmpty()
    second.dots.showOutcomes(card.streak.recent)
}

/** One dot per game, the oldest first. */
private fun LinearLayout.showOutcomes(outcomes: List<Boolean>) {
    removeAllViews()
    outcomes.forEach { won ->
        val dot = View(context)
        dot.setBackgroundResource(R.drawable.statistics_dot)
        dot.backgroundTintList =
            ColorStateList.valueOf(context.getColor(if (won) R.color.primary_color_themed else R.color.statistics_track))
        addView(dot, LinearLayout.LayoutParams(dp(DOT_DP), dp(DOT_DP)).apply { marginEnd = dp(DOT_GAP_DP) })
    }
}

internal fun StatisticsItemUsageBinding.render(
    card: StatisticsCard.Assists,
    compact: Boolean,
) {
    rings.removeAllViews()
    Assist.entries.chunked(if (compact) COMPACT_RINGS_PER_ROW else RINGS_PER_ROW).forEachIndexed { rowIndex, assists ->
        val row = LinearLayout(root.context)
        val params = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        if (rowIndex > 0) params.topMargin = row.dp(ROW_GAP_DP)
        rings.addView(row, params)
        assists.forEachIndexed { index, assist ->
            if (index > 0) row.addView(Space(root.context), LinearLayout.LayoutParams(0, 0, 1f))
            val ring = StatisticsUsageRingBinding.inflate(root.inflater, row, false)
            row.addView(ring.root)
            ring.render(assist, card.shares.getValue(assist))
        }
    }
}

private fun StatisticsUsageRingBinding.render(
    assist: Assist,
    share: Share,
) {
    val context = root.context
    val title =
        context.getString(
            when (assist) {
                Assist.HINTS -> R.string.hints
                Assist.NOTES -> R.string.notes
                Assist.ERASER -> R.string.eraser
                Assist.HIGHLIGHTING -> R.string.highlighting
            },
        )
    val value = context.resources.formatPercent(share)
    ring.slices = listOf(RingSlice(share.part, context.getColor(R.color.primary_color_themed)))
    ring.whole = share.whole
    percent.text = value
    name.text = title
    root.contentDescription = context.getString(R.string.chart_entry, title, value)
}

internal fun StatisticsItemStartedBinding.render(card: StatisticsCard.Started) {
    val resources = root.resources
    val highest = listOf(card.byDifficulty, card.bySize, card.byType).flatMap { it.values }.map { it.whole }.max()
    table.removeAllViews()
    addGroup(R.string.difficulty, card.byDifficulty.mapKeys { it.key.getLocalString(resources) }, highest)
    addGroup(R.string.board_size, card.bySize.mapKeys { it.key.getLocalString(resources) }, highest)
    addGroup(R.string.game_type, card.byType.mapKeys { resources.getString(it.key.labelRes) }, highest)
}

private val GameType.labelRes: Int
    @StringRes get() =
        when (this) {
            GameType.NORMAL -> R.string.type_normal
            GameType.DAILY -> R.string.type_daily
            GameType.LEVEL -> R.string.type_levels
        }

private fun StatisticsItemStartedBinding.addGroup(
    @StringRes title: Int,
    shares: Map<String, Share>,
    highest: Int,
) {
    val context = root.context
    val group = StatisticsRowGroupBinding.inflate(root.inflater, table, false)
    group.root.setText(title)
    table.addView(group.root)
    shares.forEach { (name, share) ->
        val row = StatisticsRowStartedBinding.inflate(root.inflater, table, false)
        val solved = formatCount(share.part)
        val started = formatCount(share.whole)
        row.name.text = name
        row.bar.max = highest
        row.bar.progress = share.part
        row.bar.secondaryProgress = share.whole
        row.value.text =
            buildSpannedString {
                bold { append(solved) }
                append(" ")
                color(context.getColor(commonutilsAndroidR.color.commonutils_secondary_text_icon_color)) {
                    append(context.getString(R.string.of_number, started))
                }
            }
        row.root.contentDescription =
            context.getString(R.string.chart_entry, name, context.getString(R.string.solved_of_started, solved, started))
        table.addView(row.root)
    }
}

internal fun StatisticsItemRecordsBinding.render(card: StatisticsCard.BestOnes) {
    sentence.isVisible = card.records == null
    sentence.setText(R.string.records_empty)
    rows.isVisible = card.records != null
    rows.removeAllViews()
    card.records?.let { addRecords(it) }
}

private fun StatisticsItemRecordsBinding.addRecords(records: Records) {
    val context = root.context

    fun add(
        @StringRes title: Int,
        detail: String,
        value: String,
    ) {
        val row = StatisticsRowRecordBinding.inflate(root.inflater, rows, true)
        row.name.setText(title)
        row.detail.text = detail
        row.value.text = value
        row.root.contentDescription = context.getString(R.string.chart_entry, "${context.getString(title)}, $detail", value)
    }
    add(R.string.most_games_in_one_day, formatDate(records.day.day), formatCount(records.day.games))
    add(
        R.string.best_month,
        records.month.month
            .atDay(1)
            .monthAndYear,
        formatCount(records.month.games),
    )
    listOf(R.string.shortest_solved_game to records.shortest, R.string.longest_solved_game to records.longest).forEach { (title, game) ->
        add(
            title,
            context.getString(
                R.string.game_detail,
                game.size.getLocalString(context.resources),
                game.difficulty.getLocalString(context.resources),
                formatDate(game.updated.toLocalDate()),
            ),
            formatGameTime(game.seconds),
        )
    }
    addLevels(records.levels)
}

/** A column per size; TalkBack reads them as one entry. */
private fun StatisticsItemRecordsBinding.addLevels(levels: Map<SudokuSize, Int>) {
    val context = root.context
    val row = StatisticsRowLevelsBinding.inflate(root.inflater, rows, true)
    val solved = levels.values.any { it > 0 }
    row.sentence.isVisible = !solved
    row.chart.isVisible = solved
    row.chart.isFocusable = false
    val chart = context.levelChart(levels)
    row.chart.chart = chart
    val spoken = if (solved) chart.bars.joinToString { it.description } else context.getString(R.string.levels_empty)
    row.root.contentDescription = context.getString(R.string.chart_entry, context.getString(R.string.highest_level), spoken)
}
