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
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import de.lemke.commonutils.ui.utils.onSingleLaunchClick
import de.lemke.sudoku.databinding.HintPanelBinding
import dev.oneuiproject.oneui.widget.RoundedLinearLayout

/** One button of the hint panel. */
class HintButton(
    @param:StringRes val label: Int,
    val enabled: Boolean = true,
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

    /**
     * Shows a stage, with a link that runs [onAbout] if there is one. With [takesFocus] the keyboard goes on at the last button that is
     * on, as it does from stage to stage.
     */
    fun bind(
        text: HintText,
        buttons: List<HintButton>,
        onAbout: (() -> Unit)?,
        takesFocus: Boolean,
    ) {
        val movesFocus = takesFocus || hasFocus()
        ViewCompat.setAccessibilityPaneTitle(this, text.title)
        isVisible = true
        binding.hintTitle.text = text.title
        binding.hintEnglishTitle.isVisible = text.englishTitle != null
        binding.hintEnglishTitle.text = text.englishTitle
        if (binding.hintText.text.toString() != text.text) binding.hintText.text = text.text
        binding.hintAbout.isVisible = onAbout != null
        if (onAbout != null) binding.hintAbout.onSingleLaunchClick { onAbout() }
        binding.hintScroll.scrollTo(0, 0)
        buttonViews.forEachIndexed { index, view -> view.bind(buttons.getOrNull(index)) }
        if (movesFocus) buttonViews.last { it.isVisible && it.isEnabled }.requestFocus()
    }

    /** Hides the panel. Its text goes too, so that the live region reads the same hint again when it is opened again. */
    fun close() {
        isVisible = false
        binding.hintText.text = null
    }

    private fun StackedIconButton.bind(button: HintButton?) {
        isVisible = button != null
        if (button == null) return
        setText(button.label)
        isEnabled = button.enabled
        setOnClickListener { button.onClick() }
    }
}
