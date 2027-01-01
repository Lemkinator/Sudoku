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

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.core.widget.SeslScrollable
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import de.lemke.commonutils.ui.utils.popOverOrStartActivity
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.ActivityStrategiesBinding
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.recyclerview.ktx.enableCoreSeslFeatures
import dev.oneuiproject.oneui.utils.ItemDecorRule.SELECTED
import dev.oneuiproject.oneui.utils.SemItemDecoration

/** Lists the explained strategies by group, easiest first. */
class StrategiesActivity : AbsFloatingScrollActivity() {
    internal lateinit var binding: ActivityStrategiesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStrategiesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.strategyList.showStrategyRows(rows())
    }

    override fun getLayout(): ToolbarLayout = binding.root

    override fun getScrollingView(): SeslScrollable = binding.strategyList

    override fun autoApplyBottomPadding(): Boolean = true

    private fun rows(): List<StrategyRow> =
        StrategyPage.entries.groupBy { it.group }.flatMap { (group, pages) ->
            listOf(StrategyRow.Group(getString(group.title))) + pages.map { rowOf(it) }
        } +
            StrategyRow.Name(getString(R.string.strategies_more), summary = getString(R.string.strategies_more_summary)) {
                popOverOrStartActivity(Intent(this, StrategyNamesActivity::class.java))
            }

    private fun rowOf(page: StrategyPage) =
        StrategyRow.Name(getString(page.texts.title), page.englishTitle(this), getString(page.texts.summary)) { openStrategyPage(page) }
}

internal fun Activity.openStrategyPage(page: StrategyPage) =
    popOverOrStartActivity(Intent(this, StrategyActivity::class.java).putExtra(StrategyActivity.KEY_PAGE, page))

/** Shows [rows] as a One UI list with rounded groups. */
internal fun RecyclerView.showStrategyRows(rows: List<StrategyRow>) {
    layoutManager = LinearLayoutManager(context)
    adapter = StrategyListAdapter(rows)
    addItemDecoration(
        SemItemDecoration(
            context,
            dividerRule = SELECTED { it is StrategyListAdapter.NameHolder },
            subHeaderRule = SELECTED { it is StrategyListAdapter.GroupHolder },
        ),
    )
    enableCoreSeslFeatures()
}
