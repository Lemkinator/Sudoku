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
private const val VIEW_TYPE_NAME = 1

class StrategyListAdapter(rows: List<StrategyRow>) : RecyclerView.Adapter<StrategyListAdapter.Holder>() {
    /** New rows are the same ones with other content. */
    var rows: List<StrategyRow> = rows
        set(value) {
            field = value
            // With a payload the list keeps the views of its rows, so that they do not fade.
            notifyItemRangeChanged(0, value.size, Unit)
        }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int =
        when (rows[position]) {
            is StrategyRow.Group -> VIEW_TYPE_GROUP
            is StrategyRow.Name -> VIEW_TYPE_NAME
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
            NameHolder(StrategyListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) {
        when (val row = rows[position]) {
            is StrategyRow.Group -> (holder as GroupHolder).textView.text = row.title
            is StrategyRow.Name -> (holder as NameHolder).binding.bind(row)
        }
    }

    private fun StrategyListItemBinding.bind(row: StrategyRow.Name) {
        board.isVisible = row.marks != null
        row.marks?.let { board.marks = it }
        name.text = row.name
        englishName.text = row.english
        englishName.isVisible = row.english != null
        summary.text = row.summary
        summary.isVisible = row.summary != null
        root.onSingleLaunchClick { row.onClick?.invoke() }
        root.isClickable = row.onClick != null
    }

    sealed class Holder(view: View) : RecyclerView.ViewHolder(view)

    class GroupHolder(val textView: TextView) : Holder(textView)

    class NameHolder(val binding: StrategyListItemBinding) : Holder(binding.root)
}
