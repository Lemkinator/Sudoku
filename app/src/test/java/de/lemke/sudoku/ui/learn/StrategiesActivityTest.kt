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

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.reflect.DeviceInfo
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.shouldBePopOverTo
import de.lemke.sudoku.TestDispatchers
import de.lemke.sudoku.ui.board.BoardMarks
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import javax.inject.Inject
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36], qualifiers = "+h3000dp")
class StrategiesActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var testDispatchers: TestDispatchers

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        unmockkStatic(DeviceInfo::class)
        testDispatchers.reset()
    }

    private fun launch(block: (StrategiesActivity) -> Unit) {
        ActivityScenario.launch(StrategiesActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity(block)
        }
    }

    private val StrategiesActivity.holders: List<StrategyListAdapter.Holder>
        get() =
            with(binding.strategyList) {
                List(adapter.shouldNotBeNull().itemCount) { findViewHolderForAdapterPosition(it) as StrategyListAdapter.Holder }
            }

    private fun StrategiesActivity.rowOf(name: String): StrategyListAdapter.NameHolder =
        holders.filterIsInstance<StrategyListAdapter.NameHolder>().single {
            it.binding.name.text
                .toString() == name
        }

    private fun StrategyListAdapter.Holder.label(): String =
        when (this) {
            is StrategyListAdapter.GroupHolder -> "# ${textView.text}"
            is StrategyListAdapter.NameHolder -> binding.name.text.toString()
        }

    @Test
    fun `the list shows the pages below their groups`() =
        launch { activity ->
            activity.holders.map { it.label() } shouldBe
                listOf(
                    "# Start here",
                    "Full House",
                    "Hidden Single",
                    "Naked Single",
                    "# With notes",
                    "Pointing",
                    "Claiming",
                    "Naked Pair",
                    "Hidden Pair",
                    "Naked Triple",
                    "Hidden Triple",
                    "# Tricky patterns",
                    "X-Wing",
                    "Skyscraper",
                    "2-String Kite",
                    "Swordfish",
                    "XY-Wing",
                    "XYZ-Wing",
                    "W-Wing",
                    "# Links and chains",
                    "Strong and Weak Links",
                    "Remote Pairs",
                    "Simple Coloring",
                    "Empty Rectangle",
                    "XY-Chain",
                    "# Only one solution",
                    "Unique Rectangle",
                    "Unique Rectangle, Types 2–\u20606",
                    "Hidden Rectangle",
                    "BUG+1",
                    "# Rare finds",
                    "Finned Fish",
                    "Naked Quad",
                    "Hidden Quad",
                    "Jellyfish",
                    "There is more",
                )
            activity.holders.filter { ViewCompat.isAccessibilityHeading(it.itemView) }.map { it.label() } shouldBe
                listOf("# Start here", "# With notes", "# Tricky patterns", "# Links and chains", "# Only one solution", "# Rare finds")
        }

    @Test
    fun `each strategy has its pattern and the row with more names has none`() =
        launch { activity ->
            val rows = activity.holders.filterIsInstance<StrategyListAdapter.NameHolder>().map { it.binding }

            rows.map { it.board.isVisible } shouldBe List(StrategyPage.entries.size) { true } + false
            activity
                .rowOf("Hidden Single")
                .binding.board.marks.target shouldBe 11
            activity
                .rowOf("Strong and Weak Links")
                .binding.board.marks.filled
                .map { it.cell } shouldBe listOf(18, 73)
            activity
                .rowOf("Pointing")
                .binding.board.importantForAccessibility shouldBe View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    @Test
    fun `the list shows before the engine has found the patterns`() {
        val engine = StandardTestDispatcher()
        testDispatchers.default.redirectTo(engine)
        launch { activity ->
            val board = activity.rowOf("Hidden Single").binding.board
            board.isVisible.shouldBeTrue()
            board.marks shouldBe BoardMarks()

            engine.scheduler.advanceUntilIdle()
            idleMainLooper()

            board.marks.target shouldBe 11
            activity.rowOf("Hidden Single").binding.board shouldBeSameInstanceAs board
        }
    }

    @Test
    fun `English shows no second name`() =
        launch { activity ->
            val row = activity.rowOf("Pointing").binding
            row.summary.text.toString() shouldBe "A block points along a line."
            row.englishName.visibility shouldBe View.GONE
        }

    @Test
    @Config(qualifiers = "+de-h3000dp")
    fun `German shows the English name below its own`() =
        launch { activity ->
            val row = activity.rowOf("Zeigendes Paar").binding
            row.englishName.isVisible.shouldBeTrue()
            row.englishName.text.toString() shouldBe "Pointing"
        }

    @Test
    fun `a row opens its page once`() =
        launch { activity ->
            val row = activity.rowOf("Claiming").itemView
            repeat(2) { row.performClick() }

            val started = shadowOf(activity).nextStartedActivity.shouldNotBeNull()
            started.component?.className shouldBe StrategyActivity::class.java.name
            started.getSerializableExtra("page", StrategyPage::class.java) shouldBe StrategyPage.CLAIMING
            shadowOf(activity).nextStartedActivity shouldBe null
        }

    @Test
    fun `the last row opens more names once`() =
        launch { activity ->
            repeat(2) { activity.rowOf("There is more").itemView.performClick() }

            val started = shadowOf(activity).nextStartedActivity.shouldNotBeNull()
            started.component?.className shouldBe StrategyNamesActivity::class.java.name
            shadowOf(activity).nextStartedActivity shouldBe null
        }

    @Test
    @Config(qualifiers = "+sw600dp-h3000dp")
    fun `a page pops over on a One UI tablet`() {
        mockkStatic(DeviceInfo::class)
        every { DeviceInfo.isOneUI() } returns true
        launch { activity ->
            activity.rowOf("Claiming").itemView.performClick()

            val started = shadowOf(activity).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePopOverTo(StrategyActivity::class.java, started.options)
        }
    }
}
