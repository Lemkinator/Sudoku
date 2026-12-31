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

import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.ui.board.TouchSender
import de.lemke.sudoku.ui.game.Selection
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

internal val SudokuActivity.playing: SudokuGame.Playing get() = viewModel.game.value as SudokuGame.Playing

internal val SudokuActivity.sudoku: Sudoku get() = playing.sudoku

internal val SudokuActivity.selection: Selection? get() = viewModel.input.value.selection

internal fun SudokuActivity.tapCell(index: Int) = checkNotNull(binding.board.onCellClick)(index)

internal fun SudokuActivity.longPressCell(index: Int) = checkNotNull(binding.board.onCellLongClick)(index)

internal fun SudokuActivity.pinchBoardOpen() {
    TouchSender(binding.board).pinchOpen()
    binding.board.zoom.scale shouldBe (2f plusOrMinus 0.01f)
}

internal fun SudokuActivity.tapDigit(digit: Int) = sudokuButtons[digit - 1].performClick()

internal fun SudokuActivity.tapDelete() = binding.deleteButton.performClick()

internal fun SudokuActivity.tapHint() = binding.hintButton.performClick()

internal fun SudokuActivity.tapFillNotes() = binding.fillNotesButton.performClick()
