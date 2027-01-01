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

import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import io.kotest.assertions.withClue
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeSorted
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContainDuplicates
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36], qualifiers = "+h6000dp")
class StrategyNamesActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    private fun launch(block: (StrategyNamesActivity) -> Unit) {
        ActivityScenario.launch(StrategyNamesActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity(block)
        }
    }

    private val StrategyNamesActivity.holders: List<StrategyListAdapter.Holder>
        get() =
            with(binding.strategyList) {
                List(adapter.shouldNotBeNull().itemCount) { findViewHolderForAdapterPosition(it) as StrategyListAdapter.Holder }
            }

    private val StrategyListAdapter.Holder.name: String
        get() =
            (this as StrategyListAdapter.NameHolder)
                .binding.name.text
                .toString()

    /** The rows below the first and below the second heading. */
    private val StrategyNamesActivity.names: Pair<List<StrategyListAdapter.Holder>, List<StrategyListAdapter.Holder>>
        get() {
            val (known, others) = holders.withIndex().filter { it.value is StrategyListAdapter.GroupHolder }.map { it.index }
            known shouldBe 0
            return holders.subList(1, others) to holders.drop(others + 1)
        }

    private fun StrategyNamesActivity.shouldListEachNameOnce() {
        val (known, others) = names
        known shouldHaveSize StrategyName.entries.size
        others shouldHaveSize 23
        ((known + others).map { it.name } + StrategyPage.entries.map { getString(it.texts.title) }).shouldNotContainDuplicates()
    }

    @Test
    fun `the names come in two groups in the order of the alphabet`() =
        launch { activity ->
            activity.binding.root.collapsedTitle
                .toString() shouldBe "More names"
            activity.holders.filterIsInstance<StrategyListAdapter.GroupHolder>().map { it.textView.text.toString() } shouldBe
                listOf("Same strategy, other name", "Not explained here, only names to look up")
            activity.holders.count { ViewCompat.isAccessibilityHeading(it.itemView) } shouldBe 2
            activity.names.first
                .map { it.name.lowercase().replace("-", "") }
                .shouldBeSorted()
            activity.names.second
                .first()
                .name shouldBe "3D Medusa"
            activity.names.second
                .last()
                .name shouldBe "X-Chain"
            activity.shouldListEachNameOnce()
        }

    @Test
    @Config(qualifiers = "+de-h6000dp")
    fun `German lists each name once`() = launch { it.shouldListEachNameOnce() }

    @Test
    @Config(qualifiers = "+es-h6000dp")
    fun `Spanish lists each name once`() = launch { it.shouldListEachNameOnce() }

    @Test
    @Config(qualifiers = "+de-h6000dp")
    fun `a name tells its page and its English form where that differs`() =
        launch { activity ->
            val row = (activity.names.first.single { it.name == "Y-Flügel" } as StrategyListAdapter.NameHolder).binding
            row.englishName.text.toString() shouldBe "Y-Wing"
            row.summary.text.toString() shouldBe "Siehe: XY-Wing"
            val hinge = (activity.names.first.single { it.name == "Hinge" } as StrategyListAdapter.NameHolder).binding
            hinge.englishName.isVisible.shouldBeFalse()
        }

    @Test
    fun `each other name opens its page`() {
        StrategyName.entries.distinctBy { it.page }.forEach { name ->
            launch { activity ->
                withClue(name) {
                    val row = activity.names.first.single { it.name == activity.getString(name.title) }
                    row.itemView.isClickable.shouldBeTrue()
                    repeat(2) { row.itemView.performClick() }

                    val started = shadowOf(activity).nextStartedActivity.shouldNotBeNull()
                    started.component?.className shouldBe StrategyActivity::class.java.name
                    started.getSerializableExtra("page", StrategyPage::class.java) shouldBe name.page
                    shadowOf(activity).nextStartedActivity.shouldBeNull()
                }
            }
        }
    }

    @Test
    fun `a name without a page opens nothing`() =
        launch { activity ->
            activity.names.second.forEach { row ->
                row.itemView.isClickable.shouldBeFalse()
                (row as StrategyListAdapter.NameHolder)
                    .binding.summary.isVisible
                    .shouldBeFalse()
            }
            activity.names.second
                .first()
                .itemView
                .performClick()

            shadowOf(activity).nextStartedActivity.shouldBeNull()
        }
}
