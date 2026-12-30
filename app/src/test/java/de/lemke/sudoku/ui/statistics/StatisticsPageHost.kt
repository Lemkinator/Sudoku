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

import android.os.Looper
import android.text.format.DateFormat.is24HourFormat
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.StatisticsPageBinding
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.Statistics
import de.lemke.sudoku.domain.model.SudokuSize
import java.time.DayOfWeek
import java.time.Duration
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import dev.oneuiproject.oneui.design.R as designR

private const val SCROLL_FRAMES = 60
private const val FRAME_MILLIS = 16L

internal class RecordingListener : StatisticsListener {
    val events = mutableListOf<String>()

    override fun onPeriodSelected(period: ActivityPeriod) {
        events += "period $period"
    }

    override fun onActivityMoved(steps: Int) {
        events += "activity $steps"
    }

    override fun onSizeSelected(size: SudokuSize) {
        events += "size $size"
    }

    override fun onMonthMoved(steps: Int) {
        events += "month $steps"
    }

    override fun onPlayTimeSelected(playTime: PlayTime) {
        events += "playTime $playTime"
    }

    override fun onEffortSelected(effort: Effort) {
        events += "effort $effort"
    }
}

internal fun idle() = shadowOf(Looper.getMainLooper()).idle()

/** Runs a smooth scroll to its end: it follows the clock and moves in `computeScroll`, which Robolectric draws never call. */
internal fun NestedScrollView.finishSmoothScroll() =
    repeat(SCROLL_FRAMES) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MILLIS))
        computeScroll()
    }

/** The page in a plain activity: the real layout and cards, as tall as the cards. */
internal class StatisticsPageHost(
    animationsEnabled: Boolean = false,
    pageWidth: Int = MATCH_PARENT,
    val grownCharts: MutableSet<ChartId> = mutableSetOf(),
) {
    val activity: AppCompatActivity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
    val listener = RecordingListener()
    var animations = animationsEnabled
    private val frame = FrameLayout(activity)
    private val binding = StatisticsPageBinding.inflate(activity.layoutInflater, frame, false)
    val root = binding.root
    val page = StatisticsPage(binding, listener, grownCharts) { animations }

    /** The height of the page in pixels, or null for a page as tall as its cards, up to the height of the window. */
    var pageHeight: Int? = null
        set(value) {
            field = value
            layOut()
        }

    init {
        val padding = activity.resources.getDimensionPixelSize(R.dimen.statistics_list_padding)
        root.setPadding(padding, padding, padding, 0)
        root.setBackgroundColor(activity.getColor(designR.color.oui_des_round_and_bgcolor))
        frame.addView(root, FrameLayout.LayoutParams(pageWidth, WRAP_CONTENT))
        activity.setContentView(frame)
    }

    fun show(
        statistics: Statistics,
        selection: StatisticsSelection = StatisticsSelection(),
        is24Hour: Boolean = is24HourFormat(activity),
    ) {
        page.cards = statistics.cards(selection, DayOfWeek.MONDAY, is24Hour)
        layOut()
    }

    private fun layOut() {
        root.updateLayoutParams { height = pageHeight ?: WRAP_CONTENT }
        idle()
    }

    /** The view of the card at [position]. */
    fun card(position: Int): View = page.cardViews[position]

    /** The positions of the cards in each column, from the top. */
    fun columns(): List<List<Int>> =
        listOf(binding.firstColumn, binding.secondColumn).map { column -> column.children.map(page.cardViews::indexOf).toList() }

    val secondColumnShown: Boolean get() = binding.secondColumn.isVisible

    fun text(
        position: Int,
        id: Int,
    ): String = card(position).findViewById<TextView>(id).text.toString()
}
