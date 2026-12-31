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

import de.lemke.commonutils.di.IoDispatcher
import de.lemke.sudoku.data.SudokuShareFiles
import de.lemke.sudoku.data.codec.SudokuFileCodec
import de.lemke.sudoku.domain.model.StampClock
import de.lemke.sudoku.domain.model.Sudoku
import java.io.File
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class ShareSudokuUseCase @Inject constructor(
    private val sudokuShareFiles: SudokuShareFiles,
    @param:StampClock private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(sudoku: Sudoku): File =
        withContext(ioDispatcher) {
            sudokuShareFiles.write(sudoku, SudokuFileCodec.encode(sudoku, clock.zone))
        }
}
