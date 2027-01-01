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

import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import androidx.core.view.ViewCompat
import androidx.core.view.allViews
import androidx.core.view.doOnNextLayout
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import de.lemke.sudoku.R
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
import de.lemke.sudoku.databinding.StatisticsPageBinding
import de.lemke.sudoku.ui.statistics.chart.ChartView
import de.lemke.sudoku.ui.statistics.chart.GROW_MILLIS
import java.io.Serializable

private const val TWO_COLUMNS_FROM_DP = 580
private const val TREND_FROM_DP = 320
private const val WIDE_FROM_DP = 340

/** The room a column gives the parts of its cards. */
internal enum class ColumnWidth {
    /** The parts of a card stand below each other, and the times show no trend. */
    TIGHT,

    /** The parts of a card stand below each other. */
    NARROW,

    /** The parts of a card stand side by side. */
    WIDE,
}

/** The chart at [index] among those of the card at [card]. */
data class ChartId(
    val card: Int,
    val index: Int,
) : Serializable {
    private companion object {
        private const val serialVersionUID: Long = 1
    }
}

/** A card at the top edge and how far the page is scrolled past its top. */
private class Place(
    val card: View,
    val offset: Int,
)

/**
 * The cards of the statistics page in one column, or in two if the page is wide enough and no screen reader runs. A chart grows when it
 * first shows, unless it is in [grownCharts], which takes each one as it first shows.
 */
internal class StatisticsPage(
    private val binding: StatisticsPageBinding,
    private val listener: StatisticsListener,
    private val grownCharts: MutableSet<ChartId>,
    private val animationsEnabled: () -> Boolean,
) {
    private val page = binding.root
    private val columns = listOf(binding.firstColumn, binding.secondColumn)
    private val inflater = LayoutInflater.from(page.context)

    /** The height of the cards in each column. */
    private val heights = IntArray(columns.size)

    /** 0 until the page has its first width. */
    private var columnCount = 0

    /** The width of the columns, without the padding of the page. */
    private var columnsWidth = 0

    /** The place of the page as it last showed. */
    private var place: Place? = null

    private val nextCard = Runnable(::addNextCard)

    private val firstCards =
        Runnable {
            arrange()
            build()
        }

    var columnWidth = ColumnWidth.WIDE
        private set

    /** The views of the cards built so far, in card order. */
    var cardViews: List<View> = emptyList()
        private set

    var cards: List<StatisticsCard> = emptyList()
        set(value) {
            val previous = field
            field = value
            when {
                columnCount == 0 -> {
                    Unit
                }

                previous.size != value.size -> {
                    build()
                }

                else -> {
                    val kept = edgePlace()
                    cardViews.indices.filter { previous[it] != value[it] }.forEach(::render)
                    showAt(kept)
                }
            }
        }

    init {
        page.seslSetGoToTopEnabled(true)
        page.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, _, _, _ ->
                place = edgePlace()
                // A layout request during a layout pass gets lost.
                if (!page.isInLayout && cardViews.size < cards.size) addCard()
            },
        )
        // The width of the columns decides, not the window: the toolbar layout insets the page on wide screens. An activity that handles
        // rotation keeps the view.
        binding.columns.onNewWidth = ::onColumnsWidth
    }

    private fun onColumnsWidth(width: Int) {
        columnsWidth = width
        if (columnCount == 0) {
            // The first cards fill the height of the page, which it has only after this pass.
            page.removeCallbacks(firstCards)
            page.post(firstCards)
            return
        }
        val kept = place
        // Moving a card takes the focus from its views.
        val focused = page.findFocus()
        val previousWidth = columnWidth
        if (arrange()) {
            if (columnWidth != previousWidth) cardViews.indices.forEach(::fit)
            deal()
            // The card at the edge can only keep its place among all the cards.
            while (cardViews.size < cards.size) addCard()
        }
        // Restored before the frame, so a chart that waits to show sees the place where it will stand.
        page.doOnNextLayout {
            restore(kept)
            focused?.requestFocus()
        }
    }

    /** Takes the column count and width that fit [columnsWidth] and returns whether they differ from the ones before. */
    private fun arrange(): Boolean {
        val resources = page.resources
        val density = resources.displayMetrics.density
        val isWide = columnsWidth + page.paddingLeft + page.paddingRight >= TWO_COLUMNS_FROM_DP * density
        val count = if (isWide && !binding.columns.needsSingleColumn) 2 else 1
        val column = columnsWidth / count - 2 * resources.getDimensionPixelSize(R.dimen.statistics_card_margin)
        val scaled = column / density / resources.configuration.fontScale
        val room =
            when {
                scaled < TREND_FROM_DP -> ColumnWidth.TIGHT
                scaled < WIDE_FROM_DP -> ColumnWidth.NARROW
                else -> ColumnWidth.WIDE
            }
        if (count == columnCount && room == columnWidth) return false
        columnCount = count
        columnWidth = room
        return true
    }

    /** Fills the visible part at once and the rest later, as all cards together would hold the first frame back. */
    private fun build() {
        page.removeCallbacks(nextCard)
        cardViews = emptyList()
        deal()
        while (cardViews.size < cards.size && heights.take(columnCount).min() < page.height) addCard()
        showAt(null)
        // Building a card takes longer than a frame on a weak phone, which would stop the growth of the first charts.
        if (cardViews.size < cards.size) page.doOnPreDraw { scheduleNextCard(if (animationsEnabled()) GROW_MILLIS else 0) }
    }

    private fun scheduleNextCard(delay: Long = 0) {
        page.removeCallbacks(nextCard)
        page.postDelayed(nextCard, delay)
    }

    private fun addNextCard() {
        if (cardViews.size < cards.size) {
            addCard()
            scheduleNextCard()
        }
    }

    private fun addCard() {
        val position = cardViews.size
        val view = inflater.inflate(cards[position].layout, binding.firstColumn, false)
        view.allViews.filter { it.id == R.id.title }.forEach { ViewCompat.setAccessibilityHeading(it, true) }
        cardViews += view
        render(position)
        fit(position)
        place(view)
    }

    private fun deal() {
        columns.forEach { it.removeAllViews() }
        binding.secondColumn.isVisible = columnCount == 2
        heights.fill(0)
        cardViews.forEach(::place)
    }

    /** Gives the card to the column that is shorter so far; the first one wins a tie. */
    private fun place(view: View) {
        val width = MeasureSpec.makeMeasureSpec(columnsWidth / columnCount, MeasureSpec.EXACTLY)
        val height = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val shortest = (0 until columnCount).minBy { heights[it] }
        val params = view.layoutParams as MarginLayoutParams
        // Measuring the card alone: a column that no layout pass has placed yet would measure all of its cards again.
        view.measure(ViewGroup.getChildMeasureSpec(width, params.marginStart + params.marginEnd, params.width), height)
        columns[shortest].addView(view)
        heights[shortest] += view.measuredHeight + params.topMargin + params.bottomMargin
    }

    /** The first card in card order that reaches below the top edge; a page at its top has no place to keep. */
    private fun edgePlace(): Place? =
        cardViews
            .firstOrNull { it.bottom > page.scrollY }
            ?.takeIf { page.scrollY > 0 }
            ?.let { Place(it, page.scrollY - it.top) }

    /** Restores [kept] in the next frame, which has the new arrangement laid out. */
    private fun showAt(kept: Place?) {
        // A change that needs no layout would leave a layout listener waiting until a later, unrelated layout.
        page.doOnPreDraw { restore(kept) }
    }

    /** Scrolls the laid out cards to [kept]. */
    private fun restore(kept: Place?) {
        kept?.run { page.scrollTo(0, card.top + offset) }
        place = edgePlace()
    }

    private fun growWhenShown(position: Int) {
        if (!animationsEnabled()) return
        cardViews[position].allViews.filterIsInstance<ChartView>().forEachIndexed { index, chart ->
            val id = ChartId(position, index)
            if (id !in grownCharts) chart.growWhenShown(animationsEnabled) { grownCharts += id }
        }
    }

    /** Arranges the parts of the card at [position] for [columnWidth]. */
    private fun fit(position: Int) {
        val view = cardViews[position]
        val compact = columnWidth != ColumnWidth.WIDE
        when (cards[position]) {
            is StatisticsCard.Difficulties -> StatisticsItemDifficultyBinding.bind(view).fit(compact)

            is StatisticsCard.TimeAndWinRate -> StatisticsItemTimeWinBinding.bind(view).fit(compact)

            is StatisticsCard.Activity -> StatisticsItemActivityBinding.bind(view).fit(compact)

            is StatisticsCard.Times -> StatisticsItemTimesBinding.bind(view).fit(showsTrend = columnWidth != ColumnWidth.TIGHT)

            is StatisticsCard.PerfectAndStreak -> StatisticsItemPerfectStreakBinding.bind(view).fit(compact)

            is StatisticsCard.Assists -> StatisticsItemUsageBinding.bind(view).fit(compact)

            is StatisticsCard.Daily,
            is StatisticsCard.PlayTimes,
            is StatisticsCard.Efforts,
            is StatisticsCard.Started,
            is StatisticsCard.BestOnes,
            -> Unit
        }
    }

    /** Shows the values of the card at [position]. */
    private fun render(position: Int) {
        val view = cardViews[position]
        when (val card = cards[position]) {
            is StatisticsCard.Difficulties -> {
                StatisticsItemDifficultyBinding.bind(view).render(card)
            }

            is StatisticsCard.TimeAndWinRate -> {
                StatisticsItemTimeWinBinding.bind(view).render(card)
            }

            is StatisticsCard.Activity -> {
                StatisticsItemActivityBinding.bind(view).render(card, listener)
            }

            is StatisticsCard.Times -> {
                StatisticsItemTimesBinding.bind(view).render(card, listener)
            }

            is StatisticsCard.Daily -> {
                StatisticsItemDailyBinding.bind(view).render(card, listener)
            }

            is StatisticsCard.PlayTimes -> {
                StatisticsItemWhenBinding.bind(view).render(card, listener)
            }

            is StatisticsCard.Efforts -> {
                StatisticsItemEffortBinding.bind(view).render(card, listener)
            }

            is StatisticsCard.PerfectAndStreak -> {
                StatisticsItemPerfectStreakBinding.bind(view).render(card)
            }

            is StatisticsCard.Assists -> {
                StatisticsItemUsageBinding.bind(view).render(card)
            }

            is StatisticsCard.Started -> {
                StatisticsItemStartedBinding.bind(view).render(card)
            }

            is StatisticsCard.BestOnes -> {
                StatisticsItemRecordsBinding.bind(view).render(card)
            }
        }
        growWhenShown(position)
    }
}

private val StatisticsCard.layout: Int
    get() =
        when (this) {
            is StatisticsCard.Difficulties -> R.layout.statistics_item_difficulty
            is StatisticsCard.TimeAndWinRate -> R.layout.statistics_item_time_win
            is StatisticsCard.Activity -> R.layout.statistics_item_activity
            is StatisticsCard.Times -> R.layout.statistics_item_times
            is StatisticsCard.Daily -> R.layout.statistics_item_daily
            is StatisticsCard.PlayTimes -> R.layout.statistics_item_when
            is StatisticsCard.Efforts -> R.layout.statistics_item_effort
            is StatisticsCard.PerfectAndStreak -> R.layout.statistics_item_perfect_streak
            is StatisticsCard.Assists -> R.layout.statistics_item_usage
            is StatisticsCard.Started -> R.layout.statistics_item_started
            is StatisticsCard.BestOnes -> R.layout.statistics_item_records
        }
