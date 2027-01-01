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

import android.os.Bundle
import androidx.core.widget.SeslScrollable
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.ActivityStrategiesBinding
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.layout.ToolbarLayout
import java.text.Collator

/** Lists other names of the explained strategies, each with the way to its page, and the names of strategies without one. */
class StrategyNamesActivity : AbsFloatingScrollActivity() {
    internal lateinit var binding: ActivityStrategiesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStrategiesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.setTitle(getString(R.string.strategy_names))
        binding.strategyList.showStrategyRows(rows())
    }

    override fun getLayout(): ToolbarLayout = binding.root

    override fun getScrollingView(): SeslScrollable = binding.strategyList

    override fun autoApplyBottomPadding(): Boolean = true

    private fun rows(): List<StrategyRow> {
        val known = StrategyName.entries.map { rowOf(it) }
        val others = resources.getStringArray(R.array.strategy_names_only_list).map { StrategyRow.Name(it) }
        return listOf(StrategyRow.Group(getString(R.string.strategy_names_known))) + known.byName() +
            StrategyRow.Group(getString(R.string.strategy_names_only)) + others.byName()
    }

    private fun rowOf(name: StrategyName) =
        StrategyRow.Name(
            getString(name.title),
            name.englishTitle(this),
            getString(R.string.strategy_names_page, getString(name.page.texts.title)),
        ) { openStrategyPage(name.page) }
}

private fun List<StrategyRow.Name>.byName(): List<StrategyRow.Name> = sortedWith(compareBy(Collator.getInstance()) { it.name })
