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

import de.lemke.commonutils.di.DefaultDispatcher
import de.lemke.sudoku.data.database.SudokusRepository
import de.lemke.sudoku.domain.model.SudokuId
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class InitDailySudokusUseCase @Inject constructor(
    private val sudokusRepository: SudokusRepository,
    private val queueSudokuSave: QueueSudokuSaveUseCase,
    private val generateDailySudoku: GenerateDailySudokuUseCase,
    private val clock: Clock,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {
    /** The id of the daily sudoku of [date], which is generated and saved first if there is none. */
    suspend operator fun invoke(date: LocalDate = LocalDate.now(clock)): SudokuId =
        withContext(defaultDispatcher) {
            queueSudokuSave.exclusive {
                sudokusRepository.getDailyId(date)
                    ?: generateDailySudoku(date).also { sudokusRepository.saveSudoku(it) }.info.id
            }
        }
}
