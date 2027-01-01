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

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.accessibility.AccessibilityManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.getSystemService
import androidx.core.view.ViewCompat
import androidx.core.view.allViews
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import com.google.android.material.tabs.TabLayout
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.statistics.chart.BarChartView
import de.lemke.sudoku.ui.statistics.chart.ChartView
import de.lemke.sudoku.ui.statistics.chart.GROW_MILLIS
import de.lemke.sudoku.ui.statistics.chart.RingView
import de.lemke.sudoku.ui.statistics.chart.ShareBarView
import de.lemke.sudoku.ui.statistics.chart.ShareFill
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import de.lemke.commonutils.R as commonutilsR
import de.lemke.commonutils.android.R as commonutilsAndroidR

private const val DIFFICULTIES = 0
private const val TIME_AND_WIN_RATE = 1
private const val ACTIVITY = 2
private const val TIMES = 3
private const val DAILY = 4
private const val PLAY_TIMES = 5
private const val EFFORTS = 6
private const val PERFECT_AND_STREAK = 7
private const val ASSISTS = 8
private const val STARTED = 9
private const val RECORDS = 10
private const val PAST_THE_END = 100_000
private const val WHEEL_NOTCHES = 100
private const val FRAMES_TO_SHOW = 10
private const val FRAMES_TO_GROW = 60
private const val FRAMES_ON_EMPTY_PAGE = 20
private const val FILLING_PAGE_HEIGHT = 1600

/** Low enough for the old scroll position to end below the ring of the assists card at the new width. */
private const val REACHING_PAGE_HEIGHT = 1450
private val FRAME = Duration.ofMillis(16)
private val TABLET_COLUMNS = listOf(listOf(0, 3, 5, 7, 8, 10), listOf(1, 2, 4, 6, 9))
private val ONE_COLUMN = listOf((DIFFICULTIES..RECORDS).toList(), emptyList())

private fun View.texts(): List<String> =
    allViews
        .filterIsInstance<TextView>()
        .filter { it.isShown }
        .map { it.text.toString() }
        .toList()

private fun View.descriptions(): List<String> = allViews.mapNotNull { it.contentDescription?.toString() }.toList()

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "en-rUS-w412dp-h4000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StatisticsPageTest {
    private fun host(
        selection: StatisticsSelection = StatisticsSelection(),
        little: Boolean = false,
    ) = StatisticsPageHost().also { it.show(if (little) littleStatistics else mockupStatistics, selection) }

    private fun StatisticsPageHost.tabs(position: Int): TabLayout = card(position).findViewById(R.id.tabs)

    private fun StatisticsPageHost.boldTabs(position: Int): List<Boolean> {
        val tabs = tabs(position)
        return (0 until tabs.tabCount).map {
            tabs
                .getTabAt(it)!!
                .customView!!
                .findViewById<TextView>(android.R.id.text1)
                .typeface.isBold
        }
    }

    private fun StatisticsPageHost.view(
        position: Int,
        id: Int,
    ): View = card(position).findViewById(id)

    private fun StatisticsPageHost.comparisonColor(): Int = (view(ACTIVITY, R.id.comparison) as TextView).currentTextColor

    private fun StatisticsPageHost.hasTriangle(): Boolean =
        (view(ACTIVITY, R.id.comparison) as TextView).compoundDrawablesRelative[0] != null

    @Test
    fun `shows the cards in page order with a heading each`() {
        val host = host()

        val titles =
            (DIFFICULTIES..RECORDS).flatMap { position ->
                host
                    .card(position)
                    .allViews
                    .filter { it.id == R.id.title }
                    .toList()
            }

        titles.map { (it as TextView).text.toString() } shouldBe
            listOf(
                "Solved by difficulty",
                "Time played",
                "Win rate",
                "Activity",
                "Times",
                "Daily Sudoku",
                "When you play",
                "Errors, hints and notes",
                "Perfect games",
                "Win streak",
                "Used in your games",
                "Started and solved",
                "Records",
            )
        titles.all { ViewCompat.isAccessibilityHeading(it) } shouldBe true
    }

    @Test
    fun `lists the solved games by difficulty with their percent`() {
        val host = host()

        host.text(DIFFICULTIES, R.id.total) shouldBe "248"
        host.card(DIFFICULTIES).descriptions() shouldContain "Very easy: 40 solved, 16%"
        host.card(DIFFICULTIES).findViewById<RingView>(R.id.ring).whole shouldBe 248
    }

    @Test
    fun `shows the time played and the win rate`() {
        val card = host().card(TIME_AND_WIN_RATE)

        card.texts() shouldBe listOf("Time played", "Since March 2024", "2 d 3 h", "Average 11:07", "Win rate", "248 of 270 started", "92%")
        card.allViews
            .filterIsInstance<ShareBarView>()
            .single { it.isShown }
            .fill shouldBe ShareFill(part = 92, max = 100)
    }

    @Test
    fun `compares the current week with the one before`() {
        val host = host()

        host.text(ACTIVITY, R.id.label) shouldBe "Solved this week"
        host.text(ACTIVITY, R.id.total) shouldBe "13"
        host.text(ACTIVITY, R.id.comparison) shouldBe "4 more than last week"
        host.text(ACTIVITY, R.id.range).replace('\u2009', ' ') shouldBe "Dec 21 – 27, 2026"
        host.comparisonColor() shouldBe host.activity.getColor(commonutilsR.color.commonutils_primary_text_icon_color)
        host.hasTriangle() shouldBe true
        host.view(ACTIVITY, R.id.later).isEnabled shouldBe false
        host.view(ACTIVITY, R.id.later).alpha shouldBe 0.4f
        host.view(ACTIVITY, R.id.earlier).isEnabled shouldBe true
    }

    @Test
    fun `names the days of the week chart for TalkBack`() {
        val chart = host().card(ACTIVITY).findViewById<BarChartView>(R.id.chart)

        chart.chart!!.bars[0].description shouldBe "Monday, December 21: 2 solved. Easy 1, Medium 1"
        chart.chart!!.bars[6].description shouldBe "Sunday, December 27: 0 solved"
        chart.chart!!.bars.map { it.label } shouldBe listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    }

    @Test
    fun `states the total of the period before without judging a current one`() {
        val statistics =
            mockupStatistics.copy(activity = mockupStatistics.activity.filterKeys { it <= LocalDate.of(2026, 12, 21) })
        val host = StatisticsPageHost()
        val secondary = host.activity.getColor(commonutilsAndroidR.color.commonutils_secondary_text_icon_color)

        host.show(statistics)

        host.text(ACTIVITY, R.id.comparison) shouldBe "Last week: 9"
        host.comparisonColor() shouldBe secondary
        host.hasTriangle() shouldBe false
        host.show(statistics, StatisticsSelection(period = ActivityPeriod.MONTH))
        host.text(ACTIVITY, R.id.label) shouldBe "Solved this month"
        host.text(ACTIVITY, R.id.range) shouldBe "December 2026"
        host.text(ACTIVITY, R.id.comparison) shouldBe ""
        host.show(statistics, StatisticsSelection(period = ActivityPeriod.YEAR))
        host.text(ACTIVITY, R.id.label) shouldBe "Solved this year"
        host.text(ACTIVITY, R.id.range) shouldBe "2026"
    }

    @Test
    fun `words the comparison of each period`() {
        val day = LocalDate.of(2026, 12, 26)

        fun comparisonOf(
            period: ActivityPeriod,
            before: Int,
            now: Int,
        ): String {
            val previous = period.move(day, -1)
            val activity =
                mapOf(
                    previous.minusYears(1) to mapOf(Difficulty.EASY to 1),
                    previous to mapOf(Difficulty.EASY to before),
                    day to mapOf(Difficulty.EASY to now),
                )
            val host = StatisticsPageHost()
            host.show(mockupStatistics.copy(activity = activity), StatisticsSelection(period = period))
            return host.text(ACTIVITY, R.id.comparison)
        }

        comparisonOf(ActivityPeriod.MONTH, before = 1, now = 3) shouldBe "2 more than last month"
        comparisonOf(ActivityPeriod.YEAR, before = 1, now = 3) shouldBe "2 more than last year"
        comparisonOf(ActivityPeriod.MONTH, before = 3, now = 3) shouldBe "Last month: 3"
        comparisonOf(ActivityPeriod.YEAR, before = 3, now = 1) shouldBe "Last year: 3"
    }

    @Test
    fun `compares a past period in plain words`() {
        val easy = Difficulty.EASY
        val activity =
            listOf(4, 1, 3, 3)
                .mapIndexed { week, count -> LocalDate.of(2026, 11, 23).plusWeeks(week.toLong()) to mapOf(easy to count) }
                .toMap()
        val statistics = mockupStatistics.copy(activity = activity)
        val host = StatisticsPageHost()

        fun comparisonAt(day: LocalDate): String {
            host.show(statistics, StatisticsSelection(activityDate = day))
            return host.text(ACTIVITY, R.id.comparison)
        }

        comparisonAt(LocalDate.of(2026, 12, 7)) shouldBe "2 more than before"
        host.text(ACTIVITY, R.id.label) shouldBe "Solved"
        host.hasTriangle() shouldBe true
        comparisonAt(LocalDate.of(2026, 12, 14)) shouldBe "Same as before"
        host.hasTriangle() shouldBe false
        comparisonAt(LocalDate.of(2026, 11, 30)) shouldBe "3 fewer than before"
        host.comparisonColor() shouldBe host.activity.getColor(commonutilsR.color.commonutils_primary_text_icon_color)
    }

    @Test
    fun `labels every seventh day of a month and the months of a year`() {
        val month = host(StatisticsSelection(period = ActivityPeriod.MONTH)).card(ACTIVITY).findViewById<BarChartView>(R.id.chart)
        val year = host(StatisticsSelection(period = ActivityPeriod.YEAR)).card(ACTIVITY).findViewById<BarChartView>(R.id.chart)

        month.chart!!.bars.mapNotNull { it.label } shouldBe listOf("1", "8", "15", "22", "29")
        year.chart!!
            .bars
            .first()
            .label shouldBe "Jan"
        year.chart!!
            .bars
            .last()
            .description shouldBe "December 2026: 22 solved. Very easy 1, Easy 6, Medium 12, Hard 2, Expert 1"
    }

    @Test
    fun `speaks a time row with its trend`() {
        val card = host().card(TIMES)

        card.descriptions() shouldContain "Very easy: 14 solved, Best 2:31, Average 4:10, Trend from 6:00 to 3:36"
        card.findViewById<View>(R.id.sentence).isVisible shouldBe false
        card.findViewById<TableLayout>(R.id.table).childCount shouldBe 6
    }

    @Test
    fun `shows a row without a win as zero`() {
        val card = host(little = true).card(TIMES)

        card.descriptions() shouldContain "Hard: 0 solved"
        card.descriptions() shouldContain "Easy: 1 solved, Best 5:00, Average 5:00"
        card.texts() shouldNotContain "–"
    }

    @Test
    fun `asks for a game of a size without a win`() {
        val card = host(StatisticsSelection(size = SudokuSize.FOUR)).card(TIMES)

        card.texts() shouldContain "Solve a 4×4 Sudoku to see your times."
        card.findViewById<View>(R.id.table).isVisible shouldBe false
    }

    @Test
    fun `shows the daily figures and pages the calendar`() {
        val host = host()

        host.card(DAILY).texts() shouldBe
            listOf("Daily Sudoku", "Days in a row", "6", "Best", "21", "This month", "22", "of 26", "December 2026")
        host.view(DAILY, R.id.earlier).performClick()
        host.view(DAILY, R.id.later).isEnabled shouldBe false
        host.listener.events shouldBe listOf("month -1")
        host.show(mockupStatistics, StatisticsSelection(month = java.time.YearMonth.of(2026, 11)))
        host.view(DAILY, R.id.later).performClick()
        host.listener.events shouldBe listOf("month -1", "month 1")
    }

    @Test
    fun `leaves the month out of nothing without a daily`() {
        host(little = true).card(DAILY).texts() shouldBe
            listOf("Daily Sudoku", "Days in a row", "0", "Best", "0", "This month", "0", "December 2026")
    }

    @Test
    fun `names the hour with most solved games`() {
        val card = host().card(PLAY_TIMES)
        val chart = card.findViewById<BarChartView>(R.id.chart).chart!!

        card
            .findViewById<TextView>(R.id.value)
            .text
            .toString()
            .replace(' ', ' ') shouldBe "8:00 PM and 9:00 PM"
        chart.bars[20].description.replace(' ', ' ') shouldBe "8:00 PM to 9:00 PM: 31 solved"
        chart.bars.count { it.label != null } shouldBe 4
    }

    @Test
    fun `names the hours again when the time format changes`() {
        val host = host()

        host.show(mockupStatistics, is24Hour = true)

        val bars = (host.view(PLAY_TIMES, R.id.chart) as BarChartView).chart!!.bars
        host.text(PLAY_TIMES, R.id.value) shouldBe "20:00 and 21:00"
        bars[23].description shouldBe "23:00 to 00:00: 9 solved"
        bars.mapNotNull { it.label } shouldBe listOf("00:00", "06:00", "12:00", "18:00")
    }

    @Test
    fun `names the weekday with most solved games`() {
        val card = host(StatisticsSelection(playTime = PlayTime.WEEKDAY)).card(PLAY_TIMES)

        card.findViewById<TextView>(R.id.label).text.toString() shouldBe "Most games solved on"
        card.findViewById<TextView>(R.id.value).text.toString() shouldBe "Sunday"
        card
            .findViewById<BarChartView>(R.id.chart)
            .chart!!
            .bars[0]
            .description shouldBe "Monday: 21 solved"
    }

    @Test
    fun `asks for five wins before it says when you play`() {
        val card = host(little = true).card(PLAY_TIMES)

        card.findViewById<View>(R.id.content).isVisible shouldBe false
        card.texts() shouldContain "Solve 5 Sudokus to see when you play."
    }

    @Test
    fun `shows the errors of the solved games`() {
        val card = host().card(EFFORTS)
        val bars = card.findViewById<BarChartView>(R.id.chart).chart!!.bars

        card.texts() shouldBe
            listOf(
                "Errors, hints and notes",
                "Errors",
                "Hints",
                "Notes",
                "Wins without",
                "178",
                "Average",
                "0.6",
                "Most",
                "9",
                "Solved games by number of errors",
            )
        bars.map { it.label } shouldBe listOf("0", "1", "2", "3", "4", "5+")
        bars[1].description shouldBe "1 error: 38 solved"
        bars[5].description shouldBe "5 errors or more: 3 solved"
    }

    @Test
    fun `shows ranges of notes`() {
        val card = host(StatisticsSelection(effort = Effort.NOTES)).card(EFFORTS)
        val bars = card.findViewById<BarChartView>(R.id.chart).chart!!.bars

        card.texts() shouldContain "Solved games by number of notes"
        bars.map { it.label } shouldBe listOf("0", "1–10", "11–20", "21–40", "41–80", "81+")
        bars[1].description shouldBe "1 to 10 notes: 90 solved"
    }

    @Test
    fun `says that only normal games allow hints`() {
        val selection = StatisticsSelection(effort = Effort.HINTS)
        val host = host(selection)

        host.card(EFFORTS).texts() shouldContain "Only normal games allow hints."
        host.card(EFFORTS).texts() shouldContain "Solved games by number of hints"
        host.show(
            mockupStatistics.copy(
                efforts = mockupStatistics.efforts + (Effort.HINTS to mockupStatistics.efforts.getValue(Effort.HINTS).copy(games = 0)),
            ),
            selection,
        )
        host.card(EFFORTS).texts() shouldBe listOf("Errors, hints and notes", "Errors", "Hints", "Notes", "Only normal games allow hints.")
    }

    @Test
    fun `asks for a win before it shows errors`() {
        val statistics =
            mockupStatistics.copy(
                efforts = mockupStatistics.efforts.mapValues { it.value.copy(games = 0) },
            )
        val host = StatisticsPageHost()

        host.show(statistics)

        host.card(EFFORTS).texts() shouldBe
            listOf("Errors, hints and notes", "Errors", "Hints", "Notes", "Solve a Sudoku to see your errors, hints and notes.")
    }

    @Test
    fun `shows perfect games and the streak`() {
        val card = host().card(PERFECT_AND_STREAK)

        card.texts() shouldBe
            listOf("Perfect games", "151 without errors or hints", "61%", "Win streak", "Best: 43 games", "17")
    }

    @Test
    fun `shows zero percent with an empty bar before the first win and no line under twenty wins`() {
        val statistics =
            littleStatistics.copy(
                perfect =
                    littleStatistics.perfect.copy(
                        share =
                            de.lemke.sudoku.domain.model
                                .Share(0, 0),
                    ),
                streak =
                    de.lemke.sudoku.domain.model
                        .WinStreak(0, 0),
            )
        val host = StatisticsPageHost()

        host.show(statistics)

        val card = host.card(PERFECT_AND_STREAK)
        card.texts() shouldBe listOf("Perfect games", "0 without errors or hints", "0%", "Win streak", "Best: 0 games", "0")
        val bar = card.findViewById<View>(R.id.first).findViewById<ShareBarView>(R.id.bar)
        bar.isShown shouldBe true
        bar.fill shouldBe ShareFill(part = 0, max = 100)
        card.findViewById<View>(R.id.first).findViewById<View>(R.id.line).isVisible shouldBe false
    }

    @Test
    fun `leaves out the start month without a first game`() {
        val host = StatisticsPageHost()

        host.show(mockupStatistics.copy(firstGame = null))

        host.card(TIME_AND_WIN_RATE).texts() shouldBe
            listOf("Time played", "2 d 3 h", "Average 11:07", "Win rate", "248 of 270 started", "92%")
    }

    @Test
    fun `stacks the parts once the page gets narrow`() {
        val host = host()

        host.root.updateLayoutParams {
            width = 300 *
                host.activity.resources.displayMetrics.density
                    .toInt()
        }
        idle()

        host.page.columnWidth shouldBe ColumnWidth.TIGHT
        (host.view(ACTIVITY, R.id.header) as LinearLayout).orientation shouldBe LinearLayout.VERTICAL
    }

    @Test
    fun `shows one perfect game without a plural and no average without a win`() {
        val host = StatisticsPageHost()

        host.show(littleStatistics.copy(averageSeconds = null))

        host.card(PERFECT_AND_STREAK).texts() shouldContain "1 without errors or hints"
        host.card(TIME_AND_WIN_RATE).texts() shouldBe
            listOf("Time played", "Since December 2026", "5 min", "Win rate", "2 of 2 started", "100%")
    }

    @Test
    fun `gives each tab a single focus stop`() {
        val host = host()

        listOf(ACTIVITY, TIMES, PLAY_TIMES, EFFORTS).forEach { card ->
            val tabs = host.tabs(card)
            (0 until tabs.tabCount).map { tabs.getTabAt(it)!!.view }.forEach { tab ->
                tab.allViews.filter { it.isFocusable }.toList() shouldBe listOf(tab)
            }
        }
    }

    @Test
    fun `names the sizes on the times tabs in their order`() {
        val host = host()
        val tabs = host.tabs(TIMES)

        (0 until tabs.tabCount).map {
            tabs
                .getTabAt(it)!!
                .text
                .toString()
        } shouldBe SudokuSize.entries.map { it.getLocalString(host.activity.resources) }
    }

    private fun StatisticsPageHost.figures(position: Int): FigureRow = view(position, R.id.figures) as FigureRow

    /** The left and top edge of each figure of the card at [position]. */
    private fun StatisticsPageHost.figureCorners(position: Int): List<Pair<Int, Int>> =
        figures(position).children.map { it.left to it.top }.toList()

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `keeps the figures side by side and the trend in a column just too narrow for the other parts`() {
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        RuntimeEnvironment.setFontScale(1.1f)
        val host = StatisticsPageHost(pageWidth = (772 * density).toInt())

        host.show(mockupStatistics)

        host.page.columnWidth shouldBe ColumnWidth.NARROW
        listOf(DAILY, EFFORTS).forEach { position ->
            host.figures(position).stacked shouldBe false
            val corners = host.figureCorners(position)
            corners.map { it.second } shouldBe listOf(0, 0, 0)
            corners.first().first shouldBe 0
            host
                .figures(position)
                .children
                .last()
                .right shouldBe host.figures(position).width
        }
        (host.view(TIMES, R.id.table) as TableLayout).isColumnCollapsed(2) shouldBe false
        (host.view(PERFECT_AND_STREAK, R.id.pair) as LinearLayout).orientation shouldBe LinearLayout.VERTICAL
    }

    @Test
    fun `stacks the figures that do not fit side by side`() {
        RuntimeEnvironment.setFontScale(2f)
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val host = StatisticsPageHost(pageWidth = (300 * density).toInt())

        host.show(mockupStatistics)

        listOf(DAILY, EFFORTS).forEach { position ->
            host.figures(position).stacked shouldBe true
            val corners = host.figureCorners(position)
            corners.map { it.first } shouldBe listOf(0, 0, 0)
            corners.map { it.second }.distinct().size shouldBe 3
        }
    }

    @Test
    @Config(qualifiers = "ar-rXB-ldrtl-w412dp-h4000dp")
    fun `starts the figures at the right edge of a right-to-left layout`() {
        val host = host()
        val figures = host.figures(EFFORTS)

        figures.layoutDirection shouldBe View.LAYOUT_DIRECTION_RTL
        figures.children.first().right shouldBe figures.width
        figures.children.last().left shouldBe 0
    }

    @Test
    fun `speaks each usage ring`() {
        host().card(ASSISTS).descriptions() shouldBe listOf("Hints: 38%", "Notes: 81%", "Eraser: 24%", "Highlighting: 92%")
    }

    @Test
    fun `shows started and solved games in three groups on one scale`() {
        val card = host().card(STARTED)
        val bars = card.allViews.filterIsInstance<ShareBarView>().toList()

        card.texts().filter { it in setOf("Difficulty", "Board size", "Game type") } shouldBe
            listOf("Difficulty", "Board size", "Game type")
        card.texts() shouldContain "35 of 39"
        card.descriptions() shouldContain "Hard: 35 of 39 started"
        bars.map { it.fill.max }.distinct() shouldBe listOf(168)
        bars.size shouldBe 11
        bars.first().fill shouldBe ShareFill(part = 40, max = 168, behind = 42)
    }

    @Test
    fun `lists the records`() {
        host().card(RECORDS).descriptions() shouldBe
            listOf(
                "Most games in one day, November 14, 2026: 9",
                "Best month, November 2026: 41",
                "Shortest solved game, 4×4 Very easy, February 8, 2026: 0:21",
                "Longest solved game, 16×16 Expert, May 3, 2026: 1:52:08",
                "Highest level: 4×4: 35, 9×9: 52, 16×16: 4",
            )
    }

    private fun StatisticsPageHost.levels(): BarChartView = card(RECORDS).findViewById(R.id.chart)

    @Test
    fun `shows the highest level of each size as a column with its number, the highest one stressed`() {
        val host = host()
        val bars = host.levels().chart!!.bars
        val accent = host.activity.getColor(R.color.primary_color_themed)

        bars.map { it.label } shouldBe listOf("4×4", "9×9", "16×16")
        bars.map { it.value } shouldBe listOf("35", "52", "4")
        bars.map { it.total } shouldBe listOf(35, 52, 4)
        bars.map { bar -> bar.segments.single().color == accent } shouldBe listOf(false, true, false)
        host.levels().isShown shouldBe true
        host.levels().isFocusable shouldBe false
        host.card(RECORDS).texts() shouldNotContain "No level solved yet"
    }

    @Test
    fun `says that no level is solved instead of empty columns`() {
        val host = host(little = true)

        host.levels().isShown shouldBe false
        host.card(RECORDS).texts() shouldContain "No level solved yet"
        host.card(RECORDS).descriptions() shouldContain "Highest level: No level solved yet"
        host.show(littleStatistics.copy(records = null))
        host.card(RECORDS).texts() shouldBe listOf("Records", "Solve a Sudoku to set your first records.")
    }

    @Test
    fun `keeps the left arrow in place while the text between the arrows takes a second line`() {
        RuntimeEnvironment.setFontScale(2f)
        val host = host()

        listOf(ACTIVITY to R.id.range, DAILY to R.id.monthTitle).forEach { (position, label) ->
            fun arrowTop(text: String): Int {
                (host.view(position, label) as TextView).text = text
                idle()
                val bounds = Rect()
                (host.card(position) as ViewGroup).offsetDescendantRectToMyCoords(host.view(position, R.id.earlier), bounds)
                return bounds.top
            }

            val oneLine = arrowTop("May 2026")

            arrowTop("September\n2026") shouldBe oneLine
            host.view(position, label).height shouldBeGreaterThan host.view(position, R.id.earlier).height
        }
    }

    @Test
    fun `passes each switch and arrow on`() {
        val host = host()

        host.tabs(ACTIVITY).getTabAt(1)!!.select()
        host.tabs(TIMES).getTabAt(0)!!.select()
        host.tabs(PLAY_TIMES).getTabAt(1)!!.select()
        host.tabs(EFFORTS).getTabAt(2)!!.select()
        host.view(ACTIVITY, R.id.earlier).performClick()

        host.listener.events shouldBe
            listOf("period MONTH", "size FOUR", "playTime WEEKDAY", "effort NOTES", "activity -1")
    }

    @Test
    fun `pages forward from a past period`() {
        val host = host(StatisticsSelection(activityDate = LocalDate.of(2026, 12, 14)))

        host.view(ACTIVITY, R.id.later).performClick()
        host.tabs(ACTIVITY).getTabAt(0)!!.select()

        host.listener.events shouldBe listOf("activity 1")
        (host.view(ACTIVITY, R.id.later) as ImageButton).alpha shouldBe 1f
    }

    @Test
    fun `makes only the selected tab bold, after each change`() {
        val host = host()
        host.boldTabs(TIMES) shouldBe listOf(false, true, false)

        host.tabs(TIMES).getTabAt(0)!!.select()
        host.tabs(TIMES).getTabAt(2)!!.select()

        host.boldTabs(TIMES) shouldBe listOf(false, false, true)
    }

    @Test
    fun `renders only the cards whose values changed`() {
        val host = host()
        val legendRow = host.card(DIFFICULTIES).findViewById<ViewGroup>(R.id.legend).getChildAt(0)

        host.show(mockupStatistics, StatisticsSelection(period = ActivityPeriod.MONTH))

        host.text(ACTIVITY, R.id.label) shouldBe "Solved this month"
        host.card(DIFFICULTIES).findViewById<ViewGroup>(R.id.legend).getChildAt(0) shouldBeSameInstanceAs legendRow
    }

    @Test
    fun `shows every card in one column on a phone`() {
        val host = host()

        host.columns() shouldBe ONE_COLUMN
        host.secondColumnShown shouldBe false
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `gives each card to the shorter column on a tablet`() {
        val host = host()

        host.columns() shouldBe TABLET_COLUMNS
        host.secondColumnShown shouldBe true
        host.page.columnWidth shouldBe ColumnWidth.WIDE
    }

    private fun exploreByTouch(enabled: Boolean) {
        val accessibility = RuntimeEnvironment.getApplication().getSystemService<AccessibilityManager>()
        shadowOf(accessibility).setTouchExplorationEnabled(enabled)
        idle()
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `shows every card in one column on a tablet while a screen reader explores by touch`() {
        exploreByTouch(true)

        val host = host()

        host.columns() shouldBe ONE_COLUMN
        host.secondColumnShown shouldBe false
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `deals the cards anew when a screen reader starts or stops`() {
        val host = host()

        exploreByTouch(true)
        host.columns() shouldBe ONE_COLUMN

        exploreByTouch(false)
        host.columns() shouldBe TABLET_COLUMNS
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `deals the cards anew when the page comes back after a screen reader started`() {
        val host = host()
        val frame = host.root.parent as ViewGroup
        frame.removeView(host.root)
        exploreByTouch(true)

        frame.addView(host.root)
        idle()

        host.columns() shouldBe ONE_COLUMN
    }

    @Test
    fun `keeps the card at the edge in place when a screen reader starts`() {
        val host = scrolledTablet()
        host.scrollTo(host.card(TIMES).top + 40)
        val edge = (DIFFICULTIES..RECORDS).map(host::card).first { it.bottom > host.root.scrollY }
        val offset = host.root.scrollY - edge.top

        exploreByTouch(true)

        host.columns() shouldBe ONE_COLUMN
        edge shouldBeSameInstanceAs host.card(ACTIVITY)
        host.root.scrollY - edge.top shouldBe offset
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `a page that left the window no longer follows a screen reader`() {
        val host = host()
        val columns = host.root.findViewById<View>(R.id.columns)
        (host.root.parent as ViewGroup).removeView(host.root)
        columns.isLayoutRequested shouldBe false

        exploreByTouch(true)

        columns.isLayoutRequested shouldBe false
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `deals the cards of narrow columns by their own heights`() {
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val host = StatisticsPageHost(pageWidth = (600 * density).toInt())

        host.show(mockupStatistics)

        // Each card goes below the shorter column, so no card starts above the one before it.
        val tops = (DIFFICULTIES..RECORDS).map { host.card(it).top }
        tops shouldBe tops.sorted()
        host.columns().map { it.first() } shouldBe listOf(DIFFICULTIES, TIME_AND_WIN_RATE)
        host.page.columnWidth shouldBe ColumnWidth.TIGHT
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `takes a larger font for a narrow column`() {
        RuntimeEnvironment.setFontScale(2f)

        host().page.columnWidth shouldBe ColumnWidth.TIGHT
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `keeps every card in its column when a switch shrinks one`() {
        val host = host()
        val times = host.card(TIMES)

        host.show(mockupStatistics, StatisticsSelection(size = SudokuSize.FOUR))

        host.card(TIMES) shouldBeSameInstanceAs times
        host.text(TIMES, R.id.sentence) shouldBe "Solve a 4×4 Sudoku to see your times."
        host.columns() shouldBe TABLET_COLUMNS
    }

    private fun scrolledTablet(): StatisticsPageHost {
        RuntimeEnvironment.setQualifiers("w960dp-h600dp")
        return host().also { it.pageHeight = 600 }
    }

    /** Robolectric draws nothing for a scroll alone, so a chart would not see that it shows now. */
    private fun NestedScrollView.scrollAndDraw(y: Int) {
        scrollTo(0, y)
        requestLayout()
    }

    private fun StatisticsPageHost.scrollTo(y: Int) {
        root.scrollAndDraw(y)
        idle()
    }

    private fun StatisticsPageHost.firstTops(): List<Int> = listOf(card(0).top, card(1).top)

    @Test
    fun `starts both columns at the top after cards above the screen changed`() {
        val shrunkLeft: StatisticsPageHost.() -> Unit = { show(mockupStatistics, StatisticsSelection(size = SudokuSize.FOUR)) }
        val shrunkRight: StatisticsPageHost.() -> Unit = {
            show(mockupStatistics.copy(efforts = mockupStatistics.efforts.mapValues { it.value.copy(games = 0) }))
        }
        val replaced: StatisticsPageHost.() -> Unit = { show(littleStatistics) }

        listOf(replaced, shrunkLeft, shrunkRight).forEach { change ->
            val host = scrolledTablet()
            host.scrollTo(PAST_THE_END)

            host.change()
            host.root.smoothScrollTo(0, 0)
            host.root.finishSmoothScroll()

            host.columns() shouldBe TABLET_COLUMNS
            host.root.scrollY shouldBe 0
            host.firstTops() shouldBe listOf(0, 0)
        }
    }

    @Test
    fun `starts both columns at the top after the mouse wheel`() {
        val host = scrolledTablet()
        host.scrollTo(PAST_THE_END)
        host.show(littleStatistics)

        repeat(WHEEL_NOTCHES) {
            host.root.dispatchGenericMotionEvent(wheelUp())
            idle()
        }

        host.root.scrollY shouldBe 0
        host.firstTops() shouldBe listOf(0, 0)
    }

    private fun wheelUp(): MotionEvent {
        val pointer = MotionEvent.PointerProperties().apply { toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val coordinates = MotionEvent.PointerCoords().apply { setAxisValue(MotionEvent.AXIS_VSCROLL, 1f) }
        val time = SystemClock.uptimeMillis()
        return MotionEvent.obtain(
            time,
            time,
            MotionEvent.ACTION_SCROLL,
            1,
            arrayOf(pointer),
            arrayOf(coordinates),
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0,
        )
    }

    @Test
    fun `rests in mid-list while a switch shrinks a card below the edge`() {
        val host = scrolledTablet()

        host.scrollTo(300)

        host.root.scrollY shouldBe 300
        host.columns() shouldBe TABLET_COLUMNS
        host.show(mockupStatistics, StatisticsSelection(size = SudokuSize.FOUR))
        host.root.scrollY shouldBe 300
        host.columns() shouldBe TABLET_COLUMNS
    }

    @Test
    fun `keeps the card at the edge in place when a card above grows`() {
        val noEfforts = mockupStatistics.copy(efforts = mockupStatistics.efforts.mapValues { it.value.copy(games = 0) })
        val host = scrolledTablet()
        host.pageHeight = 200
        host.show(noEfforts)
        val efforts = host.card(EFFORTS)
        val shortEfforts = efforts.height
        host.scrollTo(host.card(ASSISTS).bottom + 10)
        val anchor = (DIFFICULTIES..RECORDS).map(host::card).first { it.bottom > host.root.scrollY }
        val offset = host.root.scrollY - anchor.top
        val scrolled = host.root.scrollY

        host.show(mockupStatistics)

        anchor shouldBeSameInstanceAs host.card(STARTED)
        efforts.height shouldBeGreaterThan shortEfforts
        host.root.scrollY shouldBe scrolled + efforts.height - shortEfforts
        host.root.scrollY - anchor.top shouldBe offset
        host.columns() shouldBe TABLET_COLUMNS
    }

    @Test
    fun `keeps the card at the edge in place when the column count changes`() {
        RuntimeEnvironment.setQualifiers("w960dp-h600dp-xhdpi")
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val host = StatisticsPageHost(pageWidth = (412 * density).toInt())
        host.show(mockupStatistics)
        host.pageHeight = 400

        fun resize(width: Int) {
            host.root.updateLayoutParams { this.width = width }
            idle()
        }
        host.scrollTo(host.card(TIMES).top + 40)

        resize(MATCH_PARENT)

        host.secondColumnShown shouldBe true
        host.root.scrollY - host.card(TIMES).top shouldBe 40

        val first = (DIFFICULTIES..RECORDS).map(host::card).first { it.bottom > host.root.scrollY }
        val offset = host.root.scrollY - first.top

        resize((412 * density).toInt())

        host.secondColumnShown shouldBe false
        host.root.scrollY - first.top shouldBe offset
    }

    private fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)

    /** Lays the page out at a new width without the frame that would follow. */
    private fun StatisticsPageHost.layOut(width: Int) {
        val height = root.height
        root.updateLayoutParams { this.width = width }
        root.measure(exactly(width), exactly(height))
        root.layout(0, 0, width, height)
    }

    /** Runs what waits for the next frame and returns whether it holds that frame back. */
    private fun StatisticsPageHost.holdsFrame(): Boolean = root.viewTreeObserver.dispatchOnPreDraw()

    @Test
    fun `has the new columns and the card at the edge in place after the first layout at a new width`() {
        val host = scrolledTablet()
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        host.scrollTo(300)
        val anchor = (DIFFICULTIES..RECORDS).map(host::card).first { it.bottom > host.root.scrollY }
        val offset = host.root.scrollY - anchor.top

        host.layOut((412 * density).toInt())

        host.columns() shouldBe ONE_COLUMN
        host.root.scrollY - anchor.top shouldBe offset
        host.root.allViews
            .filter { it.isShown && it.isLayoutRequested }
            .toList()
            .shouldBeEmpty()
        host.holdsFrame() shouldBe false
    }

    @Test
    fun `ends in the columns of the last width when the width changes back before a layout`() {
        val host = scrolledTablet()
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val tablet = host.root.width
        val height = host.root.height
        val columns = host.columns()

        host.root.requestLayout()

        fun measure(width: Int) = host.root.measure(exactly(width), exactly(height))
        measure(tablet)
        measure((412 * density).toInt())
        host.columns() shouldBe ONE_COLUMN
        measure(tablet)
        host.columns() shouldBe columns
        host.root.layout(0, 0, tablet, height)

        host.columns() shouldBe columns
        host.secondColumnShown shouldBe true
    }

    @Test
    fun `keeps the columns for a width of nothing`() {
        val host = scrolledTablet()
        val columns = host.columns()

        host.root.measure(exactly(0), exactly(host.root.height))

        host.columns() shouldBe columns
        host.secondColumnShown shouldBe true
    }

    @Test
    fun `keeps the keyboard focus when the cards move`() {
        val host = scrolledTablet()
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val tablet = host.root.width
        val legendRow = (host.view(DIFFICULTIES, R.id.legend) as ViewGroup).getChildAt(0)
        val ring = (host.view(ASSISTS, R.id.rings) as ViewGroup).allViews.filterIsInstance<RingView>().first()

        listOf(host.view(DAILY, R.id.calendar), legendRow, ring).forEach { focused ->
            focused.isFocusableInTouchMode = true
            focused.requestFocus() shouldBe true

            listOf((300 * density).toInt(), tablet).forEach { width ->
                host.layOut(width)

                host.root.findFocus() shouldBeSameInstanceAs focused
            }
        }
    }

    @Test
    fun `renders no card again when the columns change`() {
        val host = scrolledTablet()
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val tablet = host.root.width
        val texts = { host.page.cardViews.flatMap { card -> card.allViews.filterIsInstance<TextView>() } }
        host.page.cardViews.size shouldBe 11
        texts().forEach { it.text = "kept" }

        val widths = listOf((412 * density).toInt(), (300 * density).toInt(), tablet)
        val arrangements =
            widths.map { width ->
                host.layOut(width)
                texts().map { it.text.toString() }.distinct() shouldBe listOf("kept")
                host.secondColumnShown to host.page.columnWidth
            }

        arrangements shouldBe listOf(false to ColumnWidth.WIDE, false to ColumnWidth.TIGHT, true to ColumnWidth.WIDE)
    }

    /** All cards in their columns, as they draw now. */
    private fun StatisticsPageHost.picture(): Bitmap {
        val columns = root.getChildAt(0)
        return Bitmap.createBitmap(columns.width, columns.height, Bitmap.Config.ARGB_8888).also { columns.draw(Canvas(it)) }
    }

    @Test
    @Config(qualifiers = "w960dp-h4000dp")
    fun `looks after each change of the width like a page built at that width`() {
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val resized = host()
        val columnWidths = mutableSetOf<ColumnWidth>()

        listOf(300, 350, 960, 600, 412, 350, 300, 960).forEach { dp ->
            val width = (dp * density).toInt()
            resized.root.updateLayoutParams { this.width = width }
            idle()
            val built = StatisticsPageHost(pageWidth = width).also { it.show(mockupStatistics) }

            resized.columns() shouldBe built.columns()
            withClue("$dp dp") { resized.picture().sameAs(built.picture()) shouldBe true }
            columnWidths += resized.page.columnWidth
        }
        columnWidths shouldBe ColumnWidth.entries.toSet()
    }

    @Test
    fun `draws the frame of a new width that keeps the columns`() {
        val host = scrolledTablet()

        host.layOut(host.root.width - 2)

        host.holdsFrame() shouldBe false
    }

    @Test
    fun `keeps the card at the edge in place when a new width in the same columns moves it`() {
        RuntimeEnvironment.setQualifiers("w960dp-h600dp-xhdpi")
        RuntimeEnvironment.setFontScale(2f)
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val host = StatisticsPageHost(pageWidth = (560 * density).toInt())
        host.show(mockupStatistics)
        host.pageHeight = 400
        host.scrollTo(host.card(PLAY_TIMES).top + 40)
        val top = host.card(PLAY_TIMES).top

        host.root.updateLayoutParams { width = (360 * density).toInt() }
        idle()

        host.page.columnWidth shouldBe ColumnWidth.TIGHT
        host.secondColumnShown shouldBe false
        host.card(PLAY_TIMES).top shouldNotBe top
        host.root.scrollY - host.card(PLAY_TIMES).top shouldBe 40
    }

    @Test
    fun `removes the cards when no game is left`() {
        val host = host()

        host.page.cards = emptyList()
        idle()

        host.columns() shouldBe listOf(emptyList(), emptyList())
    }

    /** The pixels of [color] in the first chart of the card at [position], as it draws now. */
    private fun StatisticsPageHost.chartPixels(
        position: Int,
        @ColorRes color: Int = R.color.primary_color_themed,
    ): Int {
        val chart =
            card(position)
                .allViews
                .filterIsInstance<ChartView>()
                .first()
        val bitmap = Bitmap.createBitmap(chart.width, chart.height, Bitmap.Config.ARGB_8888)
        chart.draw(Canvas(bitmap))
        val drawn = activity.getColor(color)
        return (0 until chart.width).sumOf { x -> (0 until chart.height).count { bitmap.getPixel(x, it) == drawn } }
    }

    private fun frames(count: Int) = repeat(count) { shadowOf(Looper.getMainLooper()).idleFor(FRAME) }

    private fun finishAnimations() = frames(FRAMES_TO_GROW)

    @Test
    fun `grows a chart when its card first comes into view`() {
        // A running Choreographer plays a whole animation in one idle of the looper.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(FRAME)
        val host = StatisticsPageHost(animationsEnabled = true)
        host.pageHeight = 600

        host.show(mockupStatistics)
        repeat(FRAMES_TO_SHOW) {
            val shown =
                host.page.cardViews
                    .firstOrNull()
                    ?.isLaidOut == true
            if (!shown) shadowOf(Looper.getMainLooper()).idleFor(FRAME)
        }

        host.chartPixels(DIFFICULTIES, Difficulty.VERY_EASY.colorRes) shouldBe 0
        finishAnimations()
        host.chartPixels(DIFFICULTIES, Difficulty.VERY_EASY.colorRes) shouldBeGreaterThan 0
        host.chartPixels(ASSISTS) shouldBe 0

        host.root.scrollAndDraw(host.card(ASSISTS).top)

        host.chartPixels(ASSISTS) shouldBe 0
        finishAnimations()
        host.chartPixels(ASSISTS) shouldBeGreaterThan 0
        host.scrollTo(0)

        host.root.scrollAndDraw(host.card(ASSISTS).top)

        host.chartPixels(ASSISTS) shouldBeGreaterThan 0
        host.chartPixels(DIFFICULTIES, Difficulty.VERY_EASY.colorRes) shouldBeGreaterThan 0
    }

    /** A page of 600 px whose first charts have grown; the activity card starts below it. */
    private fun shortPage(): StatisticsPageHost {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(FRAME)
        return StatisticsPageHost(animationsEnabled = true).also {
            it.pageHeight = 600
            it.show(mockupStatistics)
            finishAnimations()
        }
    }

    private fun StatisticsPageHost.barPixels(): Int = chartPixels(ACTIVITY, Difficulty.EASY.colorRes)

    @Test
    fun `grows the charts of a card that a taller page brings into view`() {
        val host = shortPage()
        host.card(ACTIVITY).top shouldBeGreaterThan 600

        host.pageHeight = FILLING_PAGE_HEIGHT
        frames(1)

        host.barPixels() shouldBe 0
        finishAnimations()
        val grown = host.barPixels()
        grown shouldBeGreaterThan 0
        host.root.scrollAndDraw(1)
        host.barPixels() shouldBe grown
    }

    @Test
    fun `grows the charts of a card that comes into view with a new width in the same columns`() {
        val host = shortPage()
        host.card(ACTIVITY).top shouldBeGreaterThan 600

        host.root.updateLayoutParams {
            width = host.root.width - 2
            height = FILLING_PAGE_HEIGHT
        }
        finishAnimations()

        val grown = host.barPixels()
        grown shouldBeGreaterThan 0
        host.root.scrollAndDraw(1)
        host.barPixels() shouldBe grown
    }

    @Test
    fun `grows no chart while animations are off`() {
        val host = host()

        host.chartPixels(ASSISTS) shouldBeGreaterThan 0
    }

    @Test
    @Config(qualifiers = "w300dp-h6000dp")
    fun `stacks the parts of the cards in a narrow column`() {
        val host = host()

        host.page.columnWidth shouldBe ColumnWidth.TIGHT
        (host.view(DIFFICULTIES, R.id.content) as LinearLayout).orientation shouldBe LinearLayout.VERTICAL
        (host.view(TIME_AND_WIN_RATE, R.id.pair) as LinearLayout).orientation shouldBe LinearLayout.VERTICAL
        (host.view(ACTIVITY, R.id.header) as LinearLayout).orientation shouldBe LinearLayout.VERTICAL
        (host.view(TIMES, R.id.table) as TableLayout).isColumnCollapsed(2) shouldBe true
        (host.view(ASSISTS, R.id.rings) as LinearLayout).childCount shouldBe 2
    }

    /** A page that has its width and no cards yet. Its frames pass only when stepped, so it fills as far as a test lets it. */
    private fun emptyPage(
        animationsEnabled: Boolean,
        pageWidth: Int = MATCH_PARENT,
    ): StatisticsPageHost {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(FRAME)
        return StatisticsPageHost(animationsEnabled, pageWidth).also {
            it.pageHeight = FILLING_PAGE_HEIGHT
            frames(FRAMES_ON_EMPTY_PAGE)
        }
    }

    private fun StatisticsPageHost.fill(selection: StatisticsSelection = StatisticsSelection()) {
        page.cards = mockupStatistics.cards(selection, DayOfWeek.MONDAY, is24Hour = false)
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `shows the cards that fill the page first and the others after the growth`() {
        val host = emptyPage(animationsEnabled = true)

        host.fill()

        host.page.cardViews.size shouldBe 4
        frames(30)
        host.page.cardViews.size shouldBe 4
        frames(20)
        host.page.cardViews.size shouldBe 11
        host.columns() shouldBe ONE_COLUMN
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `adds the other cards right after the first frame while animations are off`() {
        val host = emptyPage(animationsEnabled = false)

        host.fill()

        host.page.cardViews.size shouldBe 4
        frames(12)
        host.page.cardViews.size shouldBe 11
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `adds a card with each scroll step while the page fills`() {
        val host = emptyPage(animationsEnabled = true)
        host.fill()
        frames(5)

        repeat(8) {
            host.root.scrollTo(0, PAST_THE_END)
            frames(1)
        }

        host.page.cardViews.size shouldBe 11
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `stays where a jump to the end stopped while more cards come below`() {
        val host = emptyPage(animationsEnabled = false)
        host.fill()
        frames(2)
        host.page.cardViews.size shouldBeLessThan 11

        host.root.scrollTo(0, PAST_THE_END)
        val stopped = host.root.scrollY
        frames(20)

        stopped shouldBeGreaterThan 0
        host.root.scrollY shouldBe stopped
        host.page.cardViews.size shouldBe 11
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `renders a switch in the cards present and in those that follow`() {
        val host = emptyPage(animationsEnabled = true)
        host.fill()
        frames(1)
        val first = host.card(DIFFICULTIES)

        host.fill(StatisticsSelection(period = ActivityPeriod.MONTH, size = SudokuSize.FOUR, playTime = PlayTime.WEEKDAY))

        host.page.cardViews.size shouldBe 4
        host.card(DIFFICULTIES) shouldBeSameInstanceAs first
        host.text(ACTIVITY, R.id.label) shouldBe "Solved this month"
        host.text(TIMES, R.id.sentence) shouldBe "Solve a 4×4 Sudoku to see your times."
        finishAnimations()
        host.text(PLAY_TIMES, R.id.label) shouldBe "Most games solved on"
        host.columns() shouldBe ONE_COLUMN
    }

    @Test
    @Config(qualifiers = "w960dp-h800dp-xhdpi")
    fun `adds the missing cards at once when the column count changes while the page fills`() {
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val host = emptyPage(animationsEnabled = true, pageWidth = (412 * density).toInt())
        host.fill()
        frames(2)
        host.root.scrollTo(0, host.card(TIME_AND_WIN_RATE).top + 40)
        frames(1)
        host.page.cardViews.size shouldBeLessThan 11

        host.root.updateLayoutParams { width = MATCH_PARENT }
        frames(FRAMES_TO_SHOW)

        host.columns() shouldBe TABLET_COLUMNS
        host.root.scrollY - host.card(TIME_AND_WIN_RATE).top shouldBe 40
    }

    @Test
    @Config(qualifiers = "w960dp-h800dp-xhdpi")
    fun `grows a card below the screen later, although the old scroll position reached it`() {
        val density =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val host = emptyPage(animationsEnabled = true, pageWidth = (412 * density).toInt())
        host.pageHeight = REACHING_PAGE_HEIGHT
        host.fill()
        frames(2)
        repeat(2) {
            host.root.scrollTo(0, PAST_THE_END)
            frames(1)
        }
        val oldPosition = host.root.scrollY
        host.page.cardViews.size shouldBeLessThan 11

        host.root.updateLayoutParams { width = MATCH_PARENT }
        finishAnimations()

        host.secondColumnShown shouldBe true
        val ring =
            host
                .card(ASSISTS)
                .allViews
                .filterIsInstance<ChartView>()
                .first()
        val bounds = Rect(0, 0, ring.width, ring.height)
        host.root.offsetDescendantRectToMyCoords(ring, bounds)
        bounds.top shouldBeGreaterThan host.root.scrollY + REACHING_PAGE_HEIGHT
        // A third of the ring is what lets it grow.
        bounds.top + ring.height / 3 shouldBeLessThan oldPosition + REACHING_PAGE_HEIGHT
        host.root.scrollAndDraw(host.card(ASSISTS).top)
        host.chartPixels(ASSISTS) shouldBe 0
        finishAnimations()
        host.chartPixels(ASSISTS) shouldBeGreaterThan 0
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `ends the filling when no game is left and starts it again with new games`() {
        val host = emptyPage(animationsEnabled = true)
        host.fill()
        frames(1)

        host.page.cards = emptyList()
        finishAnimations()

        host.columns() shouldBe listOf(emptyList(), emptyList())
        host.fill()
        finishAnimations()
        host.columns() shouldBe ONE_COLUMN
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `waits for the growth again when the cards come back before the others were added`() {
        val host = emptyPage(animationsEnabled = true)

        host.fill()
        host.page.cardViews.size shouldBe 4
        frames(20)
        host.page.cardViews.size shouldBe 4
        host.page.cards = emptyList()
        host.page.cardViews.size shouldBe 0
        host.fill()
        host.page.cardViews.size shouldBe 4
        frames(30)
        host.page.cardViews.size shouldBe 4
        frames(20)
        host.page.cardViews.size shouldBe 11
    }

    @Test
    @Config(qualifiers = "w412dp-h800dp-xhdpi")
    fun `grows the charts of a card that was added while the tab was left`() {
        val host = emptyPage(animationsEnabled = true)
        host.fill()
        frames(2)

        host.root.isVisible = false
        finishAnimations()
        host.page.cardViews.size shouldBe 11
        // A frame of the tab that took over runs the pre-draw listeners of the whole window, those of the hidden page too.
        host.root.viewTreeObserver.dispatchOnPreDraw()
        finishAnimations()
        host.root.isVisible = true
        frames(FRAMES_TO_SHOW)
        host.root.scrollAndDraw(host.card(ASSISTS).top)

        host.chartPixels(ASSISTS) shouldBe 0
        finishAnimations()
        host.chartPixels(ASSISTS) shouldBeGreaterThan 0
    }

    private fun StatisticsPageHost.pixels(
        chart: View,
        @ColorRes color: Int = R.color.primary_color_themed,
    ): Int {
        val bitmap = Bitmap.createBitmap(chart.width, chart.height, Bitmap.Config.ARGB_8888)
        chart.draw(Canvas(bitmap))
        val drawn = activity.getColor(color)
        return (0 until chart.width).sumOf { x -> (0 until chart.height).count { bitmap.getPixel(x, it) == drawn } }
    }

    /** The charts whose growth the page has to show: a bar, the calendar and the level columns. */
    private fun StatisticsPageHost.newlyAnimated(): List<View> =
        listOf(view(TIME_AND_WIN_RATE, R.id.second).findViewById(R.id.bar), view(DAILY, R.id.calendar), view(RECORDS, R.id.chart))

    private fun StatisticsPageHost.scrollToShow(
        chart: View,
        pixels: Int,
    ) {
        val bounds = Rect(0, 0, chart.width, chart.height)
        (root.getChildAt(0) as ViewGroup).offsetDescendantRectToMyCoords(chart, bounds)
        root.scrollAndDraw(bounds.top - root.height + pixels)
    }

    @Test
    fun `grows the win rate bar, the calendar days and the level columns, each when it shows`() {
        val host = shortPage()

        host.newlyAnimated().forEach { chart ->
            host.scrollToShow(chart, chart.height)
            frames(1)
            val started = host.pixels(chart)
            finishAnimations()

            host.pixels(chart) shouldBeGreaterThan started
        }
    }

    @Test
    fun `keeps a chart empty until a third of it shows, although its card shows already`() {
        val host = shortPage()
        val calendar = host.view(DAILY, R.id.calendar)

        host.scrollToShow(calendar, calendar.height / 4)
        finishAnimations()

        host.card(DAILY).top shouldBeLessThan host.root.scrollY + host.root.height
        host.pixels(calendar) shouldBe 0

        host.scrollToShow(calendar, calendar.height / 2)
        finishAnimations()

        host.pixels(calendar) shouldBeGreaterThan 0
    }

    @Test
    fun `shows the grown charts at once on the page of a recreated screen`() {
        val first = shortPage()
        first.grownCharts.shouldNotBeEmpty()
        val host = StatisticsPageHost(animationsEnabled = true, grownCharts = first.grownCharts)

        host.pageHeight = 600
        host.show(mockupStatistics)
        frames(FRAMES_TO_SHOW)
        val shownAtOnce = host.chartPixels(DIFFICULTIES, Difficulty.VERY_EASY.colorRes)
        finishAnimations()

        shownAtOnce shouldBeGreaterThan 0
        host.chartPixels(DIFFICULTIES, Difficulty.VERY_EASY.colorRes) shouldBe shownAtOnce
    }

    @Test
    fun `shows a grown chart in full right after a new selection and after new data`() {
        val host = shortPage()
        host.pageHeight = FILLING_PAGE_HEIGHT
        finishAnimations()
        val month = StatisticsSelection(period = ActivityPeriod.MONTH)
        val newWins = mockupStatistics.activity + (mockupStatistics.today to mapOf(Difficulty.EASY to 9))

        listOf(mockupStatistics, mockupStatistics.copy(activity = newWins)).forEach { statistics ->
            host.page.cards = statistics.cards(month, DayOfWeek.MONDAY, is24Hour = false)
            frames(1)
            val shownAtOnce = host.barPixels()
            finishAnimations()

            shownAtOnce shouldBeGreaterThan 0
            host.barPixels() shouldBe shownAtOnce
        }
    }

    @Test
    fun `shows a waiting chart without growth when animations were turned off before it shows`() {
        val host = shortPage()

        host.animations = false
        host.pageHeight = FILLING_PAGE_HEIGHT
        frames(1)
        val shownAtOnce = host.barPixels()
        finishAnimations()

        shownAtOnce shouldBeGreaterThan 0
        host.barPixels() shouldBe shownAtOnce
    }

    @Test
    fun `shows the final state at once while system animations are off`() {
        val application = RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(application.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        val host = StatisticsPageHost(animationsEnabled = true)
        host.show(mockupStatistics)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(GROW_MILLIS))

        host.newlyAnimated().forEach { host.pixels(it) shouldBeGreaterThan 0 }
        host.grownCharts.shouldBeEmpty()
    }
}
