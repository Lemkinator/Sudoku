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

package de.lemke.sudoku.domain

import android.net.Uri
import android.util.Log
import de.lemke.commonutils.di.IoDispatcher
import de.lemke.sudoku.data.SudokuDocuments
import de.lemke.sudoku.data.codec.SudokuFileCodec
import de.lemke.sudoku.domain.model.GameSource
import de.lemke.sudoku.domain.model.StampClock
import de.lemke.sudoku.domain.model.Sudoku
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val TAG = "ImportSudokuUseCase"

/** What became of a `.sudoku` file. [Imported] holds the stored game if the app already has it. */
sealed interface SudokuImport {
    data class Imported(val sudoku: Sudoku) : SudokuImport

    /** The file was read and holds no sudoku of the current file format. */
    data object NotASudoku : SudokuImport

    /** The file could not be read or its sudoku could not be saved. */
    data object Failed : SudokuImport
}

class ImportSudokuUseCase @Inject constructor(
    private val sudokuDocuments: SudokuDocuments,
    private val getSudoku: GetSudokuUseCase,
    private val getSummary: GetSudokuSummaryUseCase,
    private val saveSudoku: SaveSudokuUseCase,
    @param:StampClock private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(uri: Uri): SudokuImport =
        withContext(ioDispatcher) {
            @Suppress("TooGenericExceptionCaught")
            try {
                val shared = SudokuFileCodec.decode(sudokuDocuments.readBytes(uri), clock.zone)
                if (shared == null) {
                    Log.e(TAG, "Invalid sudoku file")
                    SudokuImport.NotASudoku
                } else {
                    SudokuImport.Imported(getSudoku(shared.info.id) ?: shared.markedImported().also { saveSudoku(it) })
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                Log.e(TAG, "Error when importing the file:", e)
                SudokuImport.Failed
            }
        }

    /** A game that arrives solved is nobody's played win here, unless it replaces the player's own win whose board cannot be read. */
    private suspend fun Sudoku.markedImported(): Sudoku =
        if (!completed || getSummary(info.id)?.isOwnWin == true) this else copy(info = info.copy(source = GameSource.IMPORTED))
}
