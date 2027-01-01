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

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.MarginLayoutParams
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import de.lemke.commonutils.ui.utils.onSingleLaunchClick
import de.lemke.sudoku.databinding.StrategyListItemBinding
import dev.oneuiproject.oneui.widget.Separator

private const val VIEW_TYPE_GROUP = 0
private const val VIEW_TYPE_PAGE = 1

class StrategyListAdapter(private val onPageClick: (StrategyPage) -> Unit) : RecyclerView.Adapter<StrategyListAdapter.Holder>() {
    private sealed interface Row {
        data class Group(val group: StrategyGroup) : Row

        data class Page(val page: StrategyPage) : Row
    }

    private val rows: List<Row> =
        StrategyPage.entries.groupBy { it.group }.flatMap { (group, pages) -> listOf(Row.Group(group)) + pages.map { Row.Page(it) } }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int =
        when (rows[position]) {
            is Row.Group -> VIEW_TYPE_GROUP
            is Row.Page -> VIEW_TYPE_PAGE
        }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): Holder =
        if (viewType == VIEW_TYPE_GROUP) {
            val separator = Separator(parent.context).apply { layoutParams = MarginLayoutParams(MATCH_PARENT, WRAP_CONTENT) }
            ViewCompat.setAccessibilityHeading(separator, true)
            GroupHolder(separator)
        } else {
            PageHolder(StrategyListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) {
        when (val row = rows[position]) {
            is Row.Group -> (holder as GroupHolder).textView.setText(row.group.title)
            is Row.Page -> (holder as PageHolder).binding.bind(row.page)
        }
    }

    private fun StrategyListItemBinding.bind(page: StrategyPage) {
        val english = page.englishTitle(root.context)
        name.setText(page.texts.title)
        englishName.text = english
        englishName.isVisible = english != null
        summary.setText(page.texts.summary)
        root.onSingleLaunchClick { onPageClick(page) }
    }

    sealed class Holder(view: View) : RecyclerView.ViewHolder(view)

    class GroupHolder(val textView: TextView) : Holder(textView)

    class PageHolder(val binding: StrategyListItemBinding) : Holder(binding.root)
}
