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
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import androidx.core.view.ViewCompat
import androidx.core.view.ancestors
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.SeslScrollable
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.sudoku.R
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.databinding.ActivityStrategyBinding
import de.lemke.sudoku.databinding.StrategyNavigationBinding
import de.lemke.sudoku.ui.board.BoardDescriber
import de.lemke.sudoku.ui.game.endAboveNavigationBar
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.layout.ToolbarLayout
import javax.inject.Inject
import dev.oneuiproject.oneui.design.R as designR

private const val STACKED_BUTTONS_FONT_SCALE = 1.5f
private const val NEIGHBOR_LABEL_SIZE = 0.75f

/** Explains one strategy on a board, step by step, and leads on to its neighbors. */
@AndroidEntryPoint
class StrategyActivity : AbsFloatingScrollActivity() {
    internal lateinit var binding: ActivityStrategyBinding
    private val viewModel: StrategyViewModel by viewModels()
    private var rendered: StrategyState? = null
    private var renderedBoard: StrategyBoard? = null
    private var distanceToText = 0
    private var keptScrollY = 0
    private var hasBoardJoinedPage = false
    private val placeKeeper = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> keepPlace() }

    @Inject
    lateinit var userSettings: UserSettings

    /** False where the board stands beside the page that scrolls. */
    private val isBoardInPage: Boolean get() = binding.pageScroll in binding.board.ancestors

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
        listOf(binding.step.oneSolution, binding.step.tip).forEach {
            ViewCompat.setAccessibilityHeading(it.findViewById(designR.id.tv_tip_title), true)
        }
        binding.board.marksMove = userSettings.animationsEnabled
        binding.navigation.backButton.setOnClickListener { viewModel.onBack() }
        binding.navigation.nextButton.setOnClickListener { if (!viewModel.onNext()) finishAfterTransition() }
        if (savedInstanceState != null) {
            distanceToText = savedInstanceState.getInt(KEY_DISTANCE_TO_TEXT)
            hasBoardJoinedPage = isBoardInPage && !savedInstanceState.getBoolean(KEY_BOARD_IN_PAGE)
            binding.pageScroll.addOnLayoutChangeListener(placeKeeper)
        }
        collectState(viewModel.state) { render(it) }
        collectState(viewModel.board) { board ->
            if (board != null) renderBoard(board, isRestored = renderedBoard == null && savedInstanceState != null)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_DISTANCE_TO_TEXT, binding.pageScroll.scrollY - binding.pageScroll.boundsOf(binding.step.text).top)
        outState.putBoolean(KEY_BOARD_IN_PAGE, isBoardInPage)
    }

    private fun render(state: StrategyState) {
        val previous = rendered
        rendered = state
        val isNewPage = state.page != previous?.page
        if (isNewPage) renderPage(state.page)
        val isNewText = renderStep(state)
        if (previous != null) {
            binding.pageScroll.removeOnLayoutChangeListener(placeKeeper)
            if (isNewPage) {
                scrollToTop()
            } else if (isNewText) {
                binding.pageScroll.post { showStep() }
            }
        }
        renderNavigation(state)
    }

    /** New marks enter. A step back and a recreated page stand still. */
    private fun renderBoard(
        board: StrategyBoard,
        isRestored: Boolean,
    ) {
        val previous = renderedBoard
        renderedBoard = board
        if (board.render == previous?.render) return
        binding.board.render = board.render
        binding.board.contentDescription = BoardDescriber(resources).describe(board.render, board.cells)
        when {
            isRestored -> Unit
            previous == null || previous.step.page != board.step.page -> binding.board.enterMarks(before = null)
            previous.step.stepIndex < board.step.stepIndex -> binding.board.enterMarks(before = previous.render.marks)
        }
    }

    /** Returns whether the text is new. Setting it makes TalkBack read it, the same text included. */
    private fun renderStep(state: StrategyState): Boolean =
        with(binding.step) {
            progress.max = state.stepCount
            progress.progress = state.stepNumber
            label.text =
                if (state.isFirst) {
                    getString(R.string.strategy_look_for)
                } else {
                    getString(R.string.strategy_step, state.stepNumber, state.stepCount)
                }
            oneSolution.isVisible = state.isFirst && state.page.needsOneSolution
            tip.isVisible = state.isLast
            val newText = getString(state.text)
            (newText != text.text.toString()).also { if (it) text.text = newText }
        }

    private fun renderNavigation(state: StrategyState) =
        with(binding.navigation) {
            val previousPage = state.page.previous
            backButton.isVisible = !state.isFirst || previousPage != null
            backButton.text =
                if (state.isFirst && previousPage != null) {
                    neighborText(R.string.strategy_previous_page, previousPage)
                } else {
                    getString(R.string.strategy_back)
                }
            val nextPage = state.page.next
            nextButton.text =
                when {
                    !state.isLast -> getString(R.string.strategy_next)
                    nextPage == null -> getString(R.string.strategy_done)
                    else -> neighborText(R.string.strategy_next_page, nextPage)
                }
            stackButtons(state.isFirst && resources.configuration.fontScale >= STACKED_BUTTONS_FONT_SCALE)
        }

    private fun neighborText(
        @StringRes label: Int,
        page: StrategyPage,
    ): CharSequence =
        buildSpannedString {
            inSpans(RelativeSizeSpan(NEIGHBOR_LABEL_SIZE)) { append(getString(label)) }
            append("\n")
            append(getString(page.texts.title))
        }

    /** With a large font the name of a strategy needs the whole width. The way on comes first then. */
    private fun StrategyNavigationBinding.stackButtons(stacked: Boolean) {
        val orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (root.orientation == orientation) return
        root.orientation = orientation
        root.removeView(backButton)
        root.addView(backButton, if (stacked) 1 else 0)
        listOf(backButton, nextButton).forEach { button ->
            button.updateLayoutParams<LinearLayout.LayoutParams> {
                width = if (stacked) MATCH_PARENT else 0
                height = if (stacked) WRAP_CONTENT else MATCH_PARENT
                weight = if (stacked) 0f else 1f
            }
        }
    }

    private fun showStep() = binding.pageScroll.smoothScrollTo(0, scrollToShow(boundsOfStep()))

    /** The text of the step, together with the board where both fit. */
    private fun boundsOfStep(): Rect {
        val scroll = binding.pageScroll
        val text = scroll.boundsOf(binding.step.text)
        val both = Rect(text).apply { if (isBoardInPage) union(scroll.boundsOf(binding.board)) }
        return if (both.height() <= scroll.height) both else text
    }

    private fun scrollToShow(part: Rect): Int = scrollToShow(part.top..part.bottom, binding.pageScroll.scrollY, binding.pageScroll.height)

    /**
     * Brings a recreated page back to its place: as far from the text as before, and with the text or a note below it in view. A board
     * that stood beside the page and now belongs to it comes into view too, where it fits with the text. The page gets its final height
     * only with the insets, after its first layout. So this runs at each layout until the reader scrolls or goes on.
     */
    private fun keepPlace() {
        val scroll = binding.pageScroll
        if (scroll.scrollY != keptScrollY) {
            scroll.removeOnLayoutChangeListener(placeKeeper)
            return
        }
        val text = scroll.boundsOf(binding.step.text)
        scroll.scrollTo(0, text.top + distanceToText)
        val step = boundsOfStep()
        val readable = with(binding.step) { listOf(this.text, oneSolution, tip) }
        when {
            hasBoardJoinedPage && step != text -> scroll.scrollTo(0, scrollToShow(step))
            readable.none { it.isVisible && scroll.shows(scroll.boundsOf(it)) } -> scroll.scrollTo(0, scrollToShow(text))
        }
        keptScrollY = scroll.scrollY
    }

    private fun View.shows(part: Rect): Boolean = part.top < scrollY + height && part.bottom > scrollY

    private fun scrollToTop() {
        binding.pageScroll.scrollTo(0, 0)
        // Ends a running scroll, which would go on from its old position. It has to start from the new one, so it comes second.
        binding.pageScroll.smoothScrollBy(0, 0)
    }

    private fun renderPage(page: StrategyPage) {
        val title = getString(page.texts.title)
        binding.toolbarLayout.setTitle(title)
        binding.toolbarLayout.setSubtitle(page.englishTitle(this))
        ViewCompat.setAccessibilityPaneTitle(binding.content, title)
        binding.step.tip.setSummary(page.texts.tip)
    }

    companion object {
        const val KEY_PAGE = "page"
        private const val KEY_DISTANCE_TO_TEXT = "distanceToText"
        private const val KEY_BOARD_IN_PAGE = "boardInPage"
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
