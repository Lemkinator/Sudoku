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

package de.lemke.sudoku.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.coroutines.runCatchingContained
import de.lemke.sudoku.data.DailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.FindHintUseCase
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.GetSudokuUseCase
import de.lemke.sudoku.domain.Hint
import de.lemke.sudoku.domain.InitDailySudokusUseCase
import de.lemke.sudoku.domain.QueueSudokuSaveUseCase
import de.lemke.sudoku.domain.ShareSudokuUseCase
import de.lemke.sudoku.domain.WinAftermath
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.FollowUp
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Highlighting
import de.lemke.sudoku.domain.model.MoveResult
import de.lemke.sudoku.domain.model.PlayGamesSync
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_OPENS_TODAYS_DAILY
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.game.BoardInput
import de.lemke.sudoku.ui.game.HintPanel
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.Selection
import de.lemke.sudoku.ui.game.boardRenderOf
import de.lemke.sudoku.ui.game.reduceInput
import java.io.Serializable
import java.time.LocalDate
import javax.inject.Inject
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The sudoku the activity plays. The activity starts a [Ready] sudoku and then reports it started. */
sealed interface SudokuGame {
    data object Loading : SudokuGame

    data object NotFound : SudokuGame

    data object Restarting : SudokuGame

    data object Generating : SudokuGame

    data class Ready(val sudoku: Sudoku) : SudokuGame

    data class Playing(
        val sudoku: Sudoku,
        val kind: SudokuKind,
        val errorLimit: Int,
        val phase: Phase,
        val running: Boolean,
        val lastMove: MoveResult?,
    ) : SudokuGame {
        val ended: Boolean get() = phase != Phase.Playing
        val canRestart: Boolean get() = restartPolicy(kind, phase)
    }
}

/** What a sudoku is played as. A [Daily] sudoku carries the day it was created for. */
sealed interface SudokuKind {
    data object Normal : SudokuKind

    data object Level : SudokuKind

    data class Daily(val date: LocalDate) : SudokuKind
}

/** How far the played sudoku is. [Expired] is a daily sudoku of an earlier day, which can no longer be played. */
enum class Phase {
    Playing,
    Won,
    Lost,
    Expired,
}

/** The export of a sudoku file to share. The activity shares a [Result] and then reports it handled. */
sealed interface SudokuShare {
    sealed interface Result : SudokuShare

    data object Idle : SudokuShare

    data object Running : SudokuShare

    data class File(val file: java.io.File) : Result
}

/**
 * The wrap-up of the completed sudoku. The winning move starts it and it is [Running] until the sudoku is saved and its follow-up
 * is known, and no restart can overwrite the sudoku before then. The winning move also queues the win durably for the Play Games
 * sync, which stays queued until an activity applied it. The activity shows a [Summary] until the player dismisses it, and reports
 * a [Failed] wrap-up handled once it showed it.
 */
sealed interface SudokuCompletion {
    sealed interface Result : SudokuCompletion

    data object Idle : SudokuCompletion

    data object Running : SudokuCompletion

    data class Summary(
        val sudoku: Sudoku,
        val followUp: FollowUp?,
    ) : Result

    data object Failed : Result
}

/** Whether a sudoku of [kind] in [phase] can be restarted, which erases its record. */
internal fun restartPolicy(
    kind: SudokuKind,
    phase: Phase,
): Boolean =
    when (kind) {
        SudokuKind.Normal -> {
            when (phase) {
                Phase.Won, Phase.Lost -> true
                Phase.Playing, Phase.Expired -> false
            }
        }

        SudokuKind.Level, is SudokuKind.Daily -> {
            when (phase) {
                Phase.Lost -> true
                Phase.Playing, Phase.Won, Phase.Expired -> false
            }
        }
    }

/** A shown completion summary the player has not dismissed yet, kept in the saved state. */
private data class PendingSummary(
    val followUp: FollowUp?,
) : Serializable {
    private companion object {
        private const val serialVersionUID: Long = 1
    }
}

private fun Sudoku.kind(): SudokuKind =
    when (val mode = info.mode) {
        is GameMode.Daily -> SudokuKind.Daily(mode.date)
        is GameMode.Level -> SudokuKind.Level
        GameMode.Normal -> SudokuKind.Normal
    }

private const val KEY_PENDING_SUMMARY = "pending_summary"
private const val KEY_INPUT = "board_input"
private val HINT_SEARCH_SHOWN_AFTER = 300.milliseconds

@HiltViewModel
class SudokuViewModel @Suppress("LongParameterList") @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val getSudoku: GetSudokuUseCase,
    private val initDailySudokus: InitDailySudokusUseCase,
    private val queueSudokuSave: QueueSudokuSaveUseCase,
    private val shareSudoku: ShareSudokuUseCase,
    private val winAftermath: WinAftermath,
    private val userSettings: UserSettings,
    private val gameTime: GameTime,
    private val dailyNotifications: DailyNotifications,
    private val findHint: FindHintUseCase,
) : ViewModel() {
    val game: StateFlow<SudokuGame>
        field = MutableStateFlow<SudokuGame>(SudokuGame.Loading)

    val share: StateFlow<SudokuShare>
        field = MutableStateFlow<SudokuShare>(SudokuShare.Idle)

    val completion: StateFlow<SudokuCompletion>
        field = MutableStateFlow<SudokuCompletion>(SudokuCompletion.Idle)

    /** Play Games sync of all completed sudokus, set once this win is saved. The activity applies it, then reports it handled. */
    val playGamesSync: StateFlow<PlayGamesSync?>
        field = MutableStateFlow<PlayGamesSync?>(null)

    val input: StateFlow<BoardInput>
        field = savedStateHandle.getMutableStateFlow(KEY_INPUT, BoardInput())

    /** The open hint. While it is open, the board and the controls take no input. */
    val hint: StateFlow<HintPanel?>
        field = MutableStateFlow<HintPanel?>(null)

    /** Whether a search takes long enough to show it. A tap on the hint button ends it then. */
    val hintSearching: StateFlow<Boolean>
        field = MutableStateFlow(false)

    private val runningGame: SudokuGame.Playing?
        get() = (game.value as? SudokuGame.Playing)?.takeIf { it.running && it.phase == Phase.Playing }

    private val playableGame: SudokuGame.Playing? get() = runningGame?.takeIf { hint.value == null }

    private val selectedCell: Int? get() = (input.value.selection as? Selection.Cell)?.index

    private var hintSearch: Job? = null

    private var isStrategyOpen = false

    /** The board that the last counted hint left. A hint on the same board is the same one and costs nothing. */
    private var paidBoard: Board? = null

    private var wrapUp: Job? = null
    private var ticker: Job? = null
    private lateinit var nextTick: ComparableTimeMark
    private var untilNextTick: Duration = 1.seconds

    init {
        viewModelScope.launch {
            val sudoku = sudokuToOpen()?.let { getSudoku(it) }
            game.value = sudoku?.let(SudokuGame::Ready) ?: SudokuGame.NotFound
            restorePendingSummary(sudoku)
        }
    }

    fun onGameStarted(ready: SudokuGame.Ready) {
        val kind = ready.sudoku.kind()
        val expired = kind is SudokuKind.Daily && kind.date != gameTime.today()
        if (game.compareAndSet(ready, playingOf(ready.sudoku, kind, expired))) untilNextTick = 1.seconds
    }

    fun onRestart() {
        val playing = game.value as? SudokuGame.Playing
        if (playing == null || !playing.canRestart || completion.value != SudokuCompletion.Idle) return
        val sudoku = playing.sudoku
        forgetHint()
        game.value = SudokuGame.Restarting
        updateTicker()
        viewModelScope.launch {
            wrapUp?.join()
            val restarted = sudoku.restarted()
            queueSudokuSave(restarted).await()
            input.update { it.copy(selection = null) }
            game.value = SudokuGame.Ready(restarted)
        }
    }

    fun onFollowUp(followUp: FollowUp) {
        val completed = (game.value as? SudokuGame.Playing ?: return).sudoku.takeIf { it.completed } ?: return
        forgetHint()
        game.value = SudokuGame.Generating
        updateTicker()
        viewModelScope.launch {
            val next = winAftermath.start(completed, followUp)
            queueSudokuSave(next).await()
            savedStateHandle[KEY_SUDOKU_ID] = next.info.id.value
            input.update { it.copy(selection = null) }
            game.value = SudokuGame.Ready(next)
        }
    }

    fun onShare(sudoku: Sudoku) {
        if (share.value != SudokuShare.Idle) return
        share.value = SudokuShare.Running
        viewModelScope.launch { share.value = SudokuShare.File(shareSudoku(sudoku)) }
    }

    fun onShareHandled(result: SudokuShare.Result) {
        share.compareAndSet(result, SudokuShare.Idle)
    }

    fun onCompletionDismissed(summary: SudokuCompletion.Summary) {
        if (completion.compareAndSet(summary, SudokuCompletion.Idle)) savedStateHandle.remove<PendingSummary>(KEY_PENDING_SUMMARY)
    }

    fun onCompletionHandled(failure: SudokuCompletion.Failed) {
        completion.compareAndSet(failure, SudokuCompletion.Idle)
    }

    fun onPlayGamesSyncHandled(sync: PlayGamesSync) {
        playGamesSync.compareAndSet(sync, null)
    }

    /** Moves a playing sudoku to won or lost, and starts the timer of one that is still playable. */
    fun onResumed() {
        updatePlaying { it.refreshed().copy(running = true) }
        (game.value as? SudokuGame.Playing)?.let { dismissReminderOfTodaysDaily(it.kind) }
        updateTicker()
    }

    /** Leaving for the page of a strategy pauses the game. A dropped start is no way back to a hint. */
    fun onStrategyOpened(started: Boolean) {
        isStrategyOpen = started
    }

    /** Goes on with the game and its open hint after the page of a strategy; returns false if none was open. */
    fun onStrategyClosed(): Boolean {
        if (!isStrategyOpen) return false
        isStrategyOpen = false
        onResumed()
        return true
    }

    fun onPaused() {
        updatePlaying { it.copy(running = false) }
        updateTicker()
        saveUnfinished()
    }

    /** Applies [move] to a running sudoku and queues one save; returns the sudoku after the move, or null when it was refused. */
    fun onMove(move: BoardMove): Sudoku? {
        val playing = playableGame ?: return null
        return play(playing, move)
    }

    private fun play(
        playing: SudokuGame.Playing,
        move: BoardMove,
    ): Sudoku? {
        val played = playing.sudoku.play(move)
        if (played != null) {
            game.value = playingOf(played.sudoku, playing.kind, expired = false).copy(running = true, lastMove = played.result)
            stopHintSearch()
            updateTicker()
            if (played.sudoku.completed) {
                hint.value = null
                dismissReminderOfTodaysDaily(playing.kind)
                wrapUp(played.sudoku)
            } else {
                queueSudokuSave.launch(played.sudoku)
            }
        }
        return played?.sudoku
    }

    /** Fills the notes of a running sudoku and queues one save; returns the number of cells that got notes. */
    fun onFillNotes(): Int {
        val sudoku = playableGame?.sudoku
        val filled = sudoku?.withNotesFilled() ?: return 0
        stopHintSearch()
        updatePlaying { it.copy(sudoku = filled) }
        queueSudokuSave.launch(filled)
        return sudoku.board.cellsWithoutNotes.size
    }

    fun onMoveShown(result: MoveResult) {
        updatePlaying { if (it.lastMove == result) it.copy(lastMove = null) else it }
    }

    fun onTap(tap: InputTap) {
        val playing = playableGame ?: return
        val step = reduceInput(input.value, tap, playing.sudoku)
        input.value = step.input
        markHighlightingUsed(playing.sudoku, step.input)
        step.move?.let(::onMove)
    }

    fun onNotesToggled() {
        if (hint.value == null) input.update { it.copy(notesMode = !it.notesMode) }
    }

    /** Looks for the easiest next step, near the selected cell, or ends a search that shows. A change of the board drops the search. */
    fun onHint() {
        val playing = playableGame ?: return
        when {
            hintSearching.value -> stopHintSearch()
            hintSearch?.isActive != true -> searchHint(playing.sudoku)
        }
    }

    fun onHintExplained(look: HintPanel.Look) = goOn(look, HintPanel.Why(look.step))

    fun onHintBack(why: HintPanel.Why) = goOn(why, HintPanel.Look(why.step))

    /** Fills in the number of the step, or takes its notes away. */
    fun onHintCarriedOut(why: HintPanel.Why) {
        val place = why.step.places
        if (place == null) ruleOut(why) else fillIn(why) { place.cell }
    }

    /** Fills in a cell without a reason: the selected one, or the one with the fewest possible digits. */
    fun onHintFilledIn() = fillIn(HintPanel.Unexplained) { it.board.cellToFillIn(selectedCell) }

    fun onNextHint(done: HintPanel.NotesDone) {
        val playing = runningGame ?: return
        if (hint.compareAndSet(done, done.copy(searching = true))) searchHint(playing.sudoku)
    }

    fun onWrongNumberDeleted(wrong: HintPanel.WrongNumber) {
        val playing = runningGame ?: return
        if (hint.value != wrong) return
        play(playing, BoardMove.Erase(wrong.cell))
        hint.value = null
    }

    fun onHintClosed() {
        if (runningGame == null) return
        stopHintSearch()
        hint.value = null
    }

    private fun goOn(
        from: HintPanel,
        to: HintPanel,
    ) {
        if (runningGame != null) hint.compareAndSet(from, to)
    }

    private fun searchHint(sudoku: Sudoku) {
        hintSearch =
            viewModelScope.launch {
                val sign =
                    launch {
                        delay(HINT_SEARCH_SHOWN_AFTER)
                        hintSearching.value = true
                    }
                val found = findHint(sudoku, selectedCell)
                sign.cancel()
                hintSearching.value = false
                when (found) {
                    is Hint.WrongNumber -> hint.value = HintPanel.WrongNumber(found.cell)
                    is Hint.Explained -> openPaid(HintPanel.Look(found.step), sudoku.board)
                    Hint.Unexplained -> openPaid(HintPanel.Unexplained, sudoku.board)
                    null -> Unit
                }
            }
    }

    /** The sign ends at once, while the search itself ends at its next check. */
    private fun stopHintSearch() {
        hintSearch?.cancel()
        hintSearching.value = false
    }

    private fun openPaid(
        panel: HintPanel,
        board: Board,
    ) {
        hint.value = panel
        if (board == paidBoard) return
        paidBoard = board
        updatePlaying { it.copy(sudoku = it.sudoku.withHintOpened()) }
        saveUnfinished()
    }

    private fun ruleOut(why: HintPanel.Why) {
        val playing = runningGame ?: return
        if (!hint.compareAndSet(why, HintPanel.NotesDone(why.step, searching = false))) return
        val changed = playing.sudoku.withNotesRuledOut(why.step)
        paidBoard = changed.board
        updatePlaying { it.copy(sudoku = changed) }
        queueSudokuSave.launch(changed)
    }

    private fun fillIn(
        panel: HintPanel,
        cellOf: (Sudoku) -> Int,
    ) {
        val playing = runningGame ?: return
        if (hint.value != panel) return
        val board = playing.sudoku.board
        val cell = cellOf(playing.sudoku)
        val digit = board[cell].solution
        hint.value = HintPanel.NumberDone(cell, digit)
        play(playing, BoardMove.RevealHint(cell))
        val completedDigits = board.with(cell, Cell(digit, value = digit)).completedDigits
        input.update { if (it.selection.isSettled(cell, completedDigits)) it.copy(selection = null) else it }
    }

    /** Whether nothing more can be entered, because the [filled] cell or a complete digit is selected. */
    private fun Selection?.isSettled(
        filled: Int,
        completedDigits: Set<Int>,
    ): Boolean = this == Selection.Cell(filled) || completedDigits.any { this == Selection.Digit(it) }

    private fun forgetHint() {
        stopHintSearch()
        hint.value = null
        paidBoard = null
    }

    private fun saveUnfinished() {
        (game.value as? SudokuGame.Playing)?.takeIf { it.phase == Phase.Playing }?.let { queueSudokuSave.launch(it.sudoku) }
    }

    /** The saved id, or today's daily sudoku for a start that asks for it, whose id is saved from then on. */
    private suspend fun sudokuToOpen(): SudokuId? {
        val savedId = savedStateHandle.get<String>(KEY_SUDOKU_ID)
        return when {
            savedId != null -> SudokuId(savedId)
            savedStateHandle.get<Boolean>(KEY_OPENS_TODAYS_DAILY) == true -> todaysDailyId()
            else -> null
        }
    }

    private suspend fun todaysDailyId(): SudokuId? =
        runCatchingContained { initDailySudokus() }
            .onSuccess { savedStateHandle[KEY_SUDOKU_ID] = it.value }
            .getOrNull()

    private fun dismissReminderOfTodaysDaily(kind: SudokuKind) {
        if (kind is SudokuKind.Daily && kind.date == gameTime.today()) dailyNotifications.dismiss()
    }

    private fun markHighlightingUsed(
        sudoku: Sudoku,
        input: BoardInput,
    ) {
        val render = boardRenderOf(sudoku.board, input, userSettings.highlightRegional, userSettings.highlightNumber)
        if (render.showPeers && input.selection is Selection.Cell) markUsed(Highlighting.REGIONAL)
        if (render.highlightedDigit != null) markUsed(Highlighting.NUMBER)
    }

    private fun markUsed(highlighting: Highlighting) {
        updatePlaying { it.copy(sudoku = it.sudoku.withHighlightingUsed(highlighting)) }
    }

    private fun updatePlaying(transform: (SudokuGame.Playing) -> SudokuGame.Playing) {
        game.update { if (it is SudokuGame.Playing) transform(it) else it }
    }

    private fun SudokuGame.Playing.refreshed(): SudokuGame.Playing =
        playingOf(sudoku, kind, expired = phase == Phase.Expired).copy(running = running, lastMove = lastMove)

    private fun updateTicker() {
        val playing = game.value as? SudokuGame.Playing
        if (playing?.running == true && playing.phase == Phase.Playing) {
            if (ticker == null) {
                nextTick = gameTime.markNow() + untilNextTick
                ticker = viewModelScope.launch { tickEverySecond() }
            }
        } else {
            ticker?.let {
                it.cancel()
                untilNextTick = -nextTick.elapsedNow()
            }
            ticker = null
        }
    }

    private suspend fun tickEverySecond() {
        while (true) {
            delay(-nextTick.elapsedNow())
            nextTick += 1.seconds
            updatePlaying { it.copy(sudoku = it.sudoku.tick(gameTime.now())) }
        }
    }

    private fun playingOf(
        sudoku: Sudoku,
        kind: SudokuKind,
        expired: Boolean,
    ): SudokuGame.Playing {
        val errorLimit = sudoku.info.errorLimit(userSettings.errorLimit)
        return SudokuGame.Playing(sudoku, kind, errorLimit, phaseOf(sudoku, errorLimit, expired), running = false, lastMove = null)
    }

    private fun phaseOf(
        sudoku: Sudoku,
        errorLimit: Int,
        expired: Boolean,
    ): Phase =
        when {
            sudoku.completed -> Phase.Won
            expired -> Phase.Expired
            sudoku.info.errorLimitReached(errorLimit) -> Phase.Lost
            else -> Phase.Playing
        }

    private fun wrapUp(completed: Sudoku) {
        completion.value = SudokuCompletion.Running
        wrapUp =
            viewModelScope.launch {
                when (val result = summaryOf(completed)) {
                    is SudokuCompletion.Summary -> {
                        savedStateHandle[KEY_PENDING_SUMMARY] = PendingSummary(result.followUp)
                        completion.value = result
                        playGamesSync.value = runCatchingContained { winAftermath.playGamesSync() }.getOrDefault(PlayGamesSync())
                    }

                    SudokuCompletion.Failed -> {
                        completion.value = result
                    }
                }
            }
    }

    private suspend fun summaryOf(completed: Sudoku): SudokuCompletion.Result {
        val saved =
            runCatchingContained {
                queueSudokuSave(completed).await()
                true
            }.getOrDefault(false)
        return if (saved) {
            SudokuCompletion.Summary(completed, runCatchingContained { winAftermath.followUpOf(completed) }.getOrNull())
        } else {
            SudokuCompletion.Failed
        }
    }

    private fun restorePendingSummary(sudoku: Sudoku?) {
        val pending = savedStateHandle.get<PendingSummary>(KEY_PENDING_SUMMARY) ?: return
        if (sudoku?.completed == true) {
            completion.value = SudokuCompletion.Summary(sudoku, pending.followUp)
        } else {
            savedStateHandle.remove<PendingSummary>(KEY_PENDING_SUMMARY)
        }
    }
}
