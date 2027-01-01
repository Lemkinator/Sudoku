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

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.ancestors
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.sudoku.R
import de.lemke.sudoku.databinding.ActivityStrategyBinding
import de.lemke.sudoku.databinding.StrategySceneSpaceBinding
import de.lemke.sudoku.ui.board.BoardDescriber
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
        listOf(binding.lookForTitle, binding.oneSolution.oneSolutionTitle, binding.explanation.tipTitle)
            .forEach { ViewCompat.setAccessibilityHeading(it, true) }
        binding.navigation.backButton.setOnClickListener { viewModel.onBack() }
        binding.navigation.nextButton.setOnClickListener { viewModel.onNext() }
        collectState(viewModel.state) { render(it) }
    }

    private fun render(state: StrategyState) {
        val previousPage = renderedPage
        val isNewPage = state.page != previousPage
        if (isNewPage) renderPage(state.page)
        renderBoard(state.page.example, state.sceneIndex)
        val text = getString(state.scene.text)
        // Setting the text makes TalkBack read it, the same text included.
        val sceneText = binding.explanation.sceneText
        if (sceneText.text.toString() != text) {
            sceneText.text = text
            if (!isNewPage) binding.pageScroll.post { showScene() }
        }
        when {
            previousPage == null -> if (state.sceneIndex > 0) binding.pageScroll.doOnLayout { keepSceneShown() }
            isNewPage -> scrollToTop()
        }
        with(binding.navigation) {
            progress.text = getString(R.string.lesson_progress, state.sceneNumber, state.sceneCount)
            backButton.isEnabled = state.sceneNumber > 1
            nextButton.isEnabled = state.sceneNumber < state.sceneCount
        }
    }

    private fun renderBoard(
        example: Example,
        sceneIndex: Int,
    ) {
        val render = example.render(sceneIndex)
        binding.board.render = render
        binding.board.contentDescription = BoardDescriber(resources).describe(render, example.cellsOf(sceneIndex))
    }

    /** Scrolls to the text of the scene, together with the board where both fit. */
    private fun showScene() {
        val scroll = binding.pageScroll
        val text = scroll.boundsOf(binding.explanation.sceneText)
        val both = Rect(text).apply { if (scroll in binding.board.ancestors) union(scroll.boundsOf(binding.board)) }
        val shown = if (both.height() <= scroll.height) both else text
        scroll.smoothScrollTo(0, scrollToShow(shown.top..shown.bottom, scroll.scrollY, scroll.height))
    }

    /** The scroll view restores its position in pixels, which fits no other layout of the page. */
    private fun keepSceneShown() {
        val scroll = binding.pageScroll
        val text = scroll.boundsOf(binding.explanation.sceneText)
        scroll.scrollTo(0, scrollToShow(text.top..text.bottom, scroll.scrollY, scroll.height))
    }

    private fun scrollToTop() {
        binding.pageScroll.scrollTo(0, 0)
        // Ends a running scroll, which would go on from its old position. It has to start from the new one, so it comes second.
        binding.pageScroll.smoothScrollBy(0, 0)
    }

    private fun renderPage(page: StrategyPage) {
        renderedPage = page
        val title = getString(page.texts.title)
        binding.toolbarLayout.setTitle(title)
        binding.toolbarLayout.setSubtitle(page.englishTitle(this))
        ViewCompat.setAccessibilityPaneTitle(binding.content, title)
        binding.lookForText.setText(page.texts.lookFor)
        binding.oneSolution.root.isVisible = page.needsOneSolution
        binding.explanation.tipText.setText(page.texts.tip)
        reserveSpace(page.example.scenes)
        renderLink(page.next)
    }

    /** Gives the card the height of its longest scene, so that the cards below stay in place. */
    private fun reserveSpace(scenes: List<Scene>) {
        val space = binding.explanation.sceneSpace
        space.removeAllViews()
        scenes.forEach { StrategySceneSpaceBinding.inflate(layoutInflater, space, true).root.setText(it.text) }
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

private fun ViewGroup.boundsOf(descendant: View): Rect =
    Rect(0, 0, descendant.width, descendant.height).also { offsetDescendantRectToMyCoords(descendant, it) }

/** The nearest scroll position to [current] that shows [part] in a window of [height], its start first if it is taller. */
internal fun scrollToShow(
    part: IntRange,
    current: Int,
    height: Int,
): Int =
    when {
        part.first < current || part.last - part.first > height -> part.first
        part.last > current + height -> part.last - height
        else -> current
    }
