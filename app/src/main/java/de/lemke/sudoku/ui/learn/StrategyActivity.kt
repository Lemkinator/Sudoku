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
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.ActivityStrategyBinding
import de.lemke.sudoku.ui.game.endAboveNavigationBar
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.layout.ToolbarLayout

/** Explains one strategy on a board that moves on scene by scene. */
@AndroidEntryPoint
class StrategyActivity : AbsFloatingScrollActivity() {
    internal lateinit var binding: ActivityStrategyBinding
    private val viewModel: StrategyViewModel by viewModels()
    private var renderedPage: StrategyPage? = null

    override fun getLayout(): ToolbarLayout = binding.toolbarLayout

    /** Null, because the page ends above the navigation bar instead of scrolling below it. */
    override fun getScrollingView(): SeslScrollable? = null

    override fun onBottomOcclusionChanged(
        bottomOcclusion: Int,
        navBarInset: Int,
        ablCurrentHeight: Int,
    ) = binding.content.endAboveNavigationBar(navBarInset, ablCurrentHeight)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStrategyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        listOf(binding.lookForTitle, binding.explanation.tipTitle).forEach { ViewCompat.setAccessibilityHeading(it, true) }
        binding.navigation.backButton.setOnClickListener { viewModel.onBack() }
        binding.navigation.nextButton.setOnClickListener { viewModel.onNext() }
        collectState(viewModel.state) { render(it) }
    }

    private fun render(state: StrategyState) {
        if (state.page != renderedPage) renderPage(state.page)
        binding.board.render = state.page.example.render(state.scene.stage)
        val text = getString(state.scene.text)
        // Setting the text makes TalkBack read it, the same text included.
        with(binding.explanation.sceneText) { if (this.text.toString() != text) this.text = text }
        with(binding.navigation) {
            progress.text = getString(R.string.lesson_progress, state.sceneNumber, state.sceneCount)
            backButton.isEnabled = state.sceneNumber > 1
            nextButton.isEnabled = state.sceneNumber < state.sceneCount
        }
    }

    private fun renderPage(page: StrategyPage) {
        renderedPage = page
        val title = getString(page.texts.title)
        binding.toolbarLayout.setTitle(title)
        binding.toolbarLayout.setSubtitle(page.englishTitle(this))
        ViewCompat.setAccessibilityPaneTitle(binding.content, title)
        binding.lookForText.setText(page.texts.lookFor)
        binding.explanation.tipText.setText(page.texts.tip)
        binding.pageScroll.scrollTo(0, 0)
        renderLink(page.next)
    }

    private fun renderLink(next: StrategyPage?) {
        binding.explanation.nextPageCard.isVisible = next != null
        if (next == null) return
        binding.explanation.nextPage.title = getString(next.texts.title)
        binding.explanation.nextPage.setOnClickListener { viewModel.onPageOpened(next) }
    }

    companion object {
        const val KEY_PAGE = "page"
    }
}
