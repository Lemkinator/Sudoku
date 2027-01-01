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

package de.lemke.sudoku.ui.game

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import de.lemke.sudoku.databinding.HintPanelBinding
import dev.oneuiproject.oneui.widget.RoundedLinearLayout

/** One button of the hint panel. [getsFocus] says that TalkBack goes on here and not at the title. */
class HintButton(
    @param:StringRes val label: Int,
    val enabled: Boolean = true,
    val getsFocus: Boolean = false,
    val onClick: () -> Unit,
)

/** Shows a hint in place of the controls. */
class HintPanelView(
    context: Context,
    attrs: AttributeSet?,
) : RoundedLinearLayout(context, attrs) {
    private val binding = HintPanelBinding.inflate(LayoutInflater.from(context), this)
    private val buttonViews = with(binding) { listOf(hintButton1, hintButton2, hintButton3) }

    init {
        ViewCompat.setAccessibilityHeading(binding.hintTitle, true)
    }

    fun bind(
        text: HintText,
        buttons: List<HintButton>,
    ) {
        isVisible = true
        binding.hintTitle.text = text.title
        binding.hintEnglishTitle.isVisible = text.englishTitle != null
        binding.hintEnglishTitle.text = text.englishTitle
        if (binding.hintText.text.toString() != text.text) binding.hintText.text = text.text
        binding.hintScroll.scrollTo(0, 0)
        buttonViews.forEachIndexed { index, view -> view.bind(buttons.getOrNull(index)) }
        val focused = buttons.indexOfFirst { it.getsFocus }
        val target = if (focused >= 0) buttonViews[focused] else binding.hintTitle
        target.performAccessibilityAction(ACTION_ACCESSIBILITY_FOCUS, null)
    }

    private fun StackedIconButton.bind(button: HintButton?) {
        isVisible = button != null
        if (button == null) return
        setText(button.label)
        isEnabled = button.enabled
        setOnClickListener { button.onClick() }
    }
}
