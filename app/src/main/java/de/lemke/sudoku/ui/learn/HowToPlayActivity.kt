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

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import dagger.hilt.android.AndroidEntryPoint
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.onSingleLaunchClick
import de.lemke.commonutils.ui.utils.popOverOrStartActivity
import de.lemke.sudoku.R
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.databinding.ActivityHowToPlayBinding
import de.lemke.sudoku.domain.model.CompletedRegions
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.DailyReminderQuestion
import de.lemke.sudoku.ui.DailyReminderViewModel
import de.lemke.sudoku.ui.board.BoardMarks
import de.lemke.sudoku.ui.board.CellAnimation
import de.lemke.sudoku.ui.board.animationSteps
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.Selection
import de.lemke.sudoku.ui.game.boardRenderOf
import de.lemke.sudoku.ui.game.endAboveNavigationBar
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.layout.ToolbarLayout
import javax.inject.Inject

/** Teaches the rules on a small puzzle the player solves, then shows what is good to know. */
@AndroidEntryPoint
class HowToPlayActivity : AbsFloatingScrollActivity() {
    internal lateinit var binding: ActivityHowToPlayBinding
    internal val viewModel: HowToPlayViewModel by viewModels()
    internal val reminderViewModel: DailyReminderViewModel by viewModels()
    private lateinit var dailyReminderQuestion: DailyReminderQuestion
    private var rendered: LessonState? = null

    @Inject
    lateinit var userSettings: UserSettings

    private val digitButtons: List<AppCompatButton>
        get() = with(binding.controls) { listOf(numberButton1, numberButton2, numberButton3, numberButton4) }

    override fun getLayout(): ToolbarLayout = binding.toolbarLayout

    /** Null, because the board keeps its pans to itself. */
    override fun getScrollingView(): SeslScrollable? = null

    override fun onBottomOcclusionChanged(
        bottomOcclusion: Int,
        navBarInset: Int,
        ablCurrentHeight: Int,
    ) = binding.content.endAboveNavigationBar(navBarInset, ablCurrentHeight)

    @SuppressLint("RestrictedApi")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHowToPlayBinding.inflate(layoutInflater)
        setContentView(binding.root)
        dailyReminderQuestion = DailyReminderQuestion(this, reminderViewModel)
        binding.toolbarLayout.showNavigationButtonAsBack = viewModel.openedFromSettings
        binding.board.marksMove = userSettings.animationsEnabled
        binding.board.onCellClick = { viewModel.onTap(InputTap.Cell(it)) }
        binding.board.onCellLongClick = viewModel::onErased
        digitButtons.forEachIndexed { index, button -> button.setOnClickListener { viewModel.onTap(InputTap.Digit(index + 1)) } }
        binding.controls.noteButton.setOnClickListener { viewModel.onNotesToggled() }
        with(binding.end) { listOf(errorsTitle, hintsTitle, shortcutsTitle, size16Title) }
            .forEach { ViewCompat.setAccessibilityHeading(it, true) }
        binding.end.strategiesButton.onSingleLaunchClick { popOverOrStartActivity<StrategiesActivity>() }
        binding.end.playButton.onSingleLaunchClick { finishOrAskForReminder() }
        collectState(viewModel.lesson) { render(it, isRestored = rendered == null && savedInstanceState != null) }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.how_to_play_menu, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.menu_skip).isVisible = viewModel.lesson.value.end == null
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.menu_skip -> true.also { viewModel.onSkipped() }
            else -> super.onOptionsItemSelected(item)
        }

    private fun render(
        lesson: LessonState,
        isRestored: Boolean,
    ) {
        val previous = rendered
        rendered = lesson
        val end = lesson.end
        binding.board.render =
            boardRenderOf(lesson.board, lesson.input, highlightRegional = false, highlightNumber = true).copy(marks = lesson.marks)
        val isReplied = previous?.replyCount != lesson.replyCount
        if (!isRestored) moveMarks(lesson.marks, previous?.marks, isReplied)
        when {
            end == null -> renderTask(lesson, isReplied)
            end == LessonEnd.SOLVED && isJustSolved(previous) && userSettings.animationsEnabled -> celebrate { showEnd(end) }
            else -> showEnd(end)
        }
        if (previous?.end != end) invalidateOptionsMenu()
    }

    /** The marks of a new task enter. An answer that leads back to its cell lets them breathe again. */
    private fun moveMarks(
        marks: BoardMarks?,
        before: BoardMarks?,
        isReplied: Boolean,
    ) {
        if (marks != before) {
            binding.board.enterMarks(before = null)
        } else if (isReplied) {
            binding.board.enterMarks(before = marks)
        }
    }

    /** False when a rotation or a return to the app shows the end again. */
    private fun isJustSolved(previous: LessonState?): Boolean = previous != null && previous.end == null

    private fun renderTask(
        lesson: LessonState,
        isReplied: Boolean,
    ) {
        binding.toolbarLayout.setSubtitle(getString(R.string.lesson_progress, lesson.task.ordinal + 1, LessonTask.entries.size))
        val completedDigits = lesson.board.completedDigits
        val reply = lesson.reply
        val newText = if (reply == null) getString(lesson.task.text) else reply.text(this)
        with(binding.controls) {
            // Setting the text makes TalkBack read it, the same text included.
            if (isReplied || newText != text.text.toString()) {
                text.text = newText
                textScroll.scrollTo(0, 0)
            }
            noteButton.isEnabled = lesson.task >= LessonTask.NOTES
            noteButton.isSelected = lesson.input.notesMode
        }
        digitButtons.forEachIndexed { index, button ->
            button.isSelected = lesson.input.selection == Selection.Digit(index + 1)
            button.isEnabled = index + 1 !in completedDigits
        }
    }

    private fun celebrate(onEnd: () -> Unit) {
        val steps = animationSteps(SudokuSize.FOUR, from = 0, CompletedRegions.NONE.copy(board = true))
        binding.board.animateCells(steps, CellAnimation.BOARD_WAVE, onEnd)
    }

    private fun showEnd(end: LessonEnd) {
        val title =
            getString(
                when (end) {
                    LessonEnd.SOLVED -> R.string.lesson_solved
                    LessonEnd.SKIPPED -> R.string.good_to_know
                },
            )
        binding.toolbarLayout.setTitle(title)
        binding.toolbarLayout.setSubtitle(null)
        ViewCompat.setAccessibilityPaneTitle(binding.end.root, title)
        binding.gameLayout.isVisible = false
        binding.end.solvedText.isVisible = end == LessonEnd.SOLVED
        binding.end.root.isVisible = true
    }

    private fun finishOrAskForReminder() {
        if (viewModel.openedFromSettings) finishAfterTransition() else dailyReminderQuestion.ask()
    }

    companion object {
        const val KEY_OPENED_FROM_SETTINGS = "openedFromSettings"
    }
}

private fun LessonReply.text(context: Context): String =
    when (this) {
        is LessonReply.Elsewhere -> {
            val position = lessonSudoku.board.position(index)
            context.getString(R.string.lesson_elsewhere, position.row + 1, position.column + 1)
        }

        is LessonReply.AlreadyIn -> {
            val text =
                when (region) {
                    Region.ROW -> R.string.lesson_already_in_row
                    Region.COLUMN -> R.string.lesson_already_in_column
                    Region.BLOCK -> R.string.lesson_already_in_block
                }
            context.getString(text, digit)
        }

        LessonReply.SecondNote -> {
            context.getString(R.string.lesson_second_note)
        }

        LessonReply.NotesOff -> {
            context.getString(R.string.lesson_notes_off)
        }

        LessonReply.NotesOn -> {
            context.getString(R.string.lesson_notes_on)
        }
    }
