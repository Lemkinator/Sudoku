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
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val TAG = "IsBackupFileUseCase"

/** Whether a file is a backup and not a single game: a backup is a zip. A file that cannot be read counts as none. */
class IsBackupFileUseCase @Inject constructor(
    private val sudokuDocuments: SudokuDocuments,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(uri: Uri): Boolean =
        withContext(ioDispatcher) {
            @Suppress("TooGenericExceptionCaught")
            try {
                sudokuDocuments.isZip(uri)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                Log.e(TAG, "Error when reading the start of the file:", e)
                false
            }
        }
}
