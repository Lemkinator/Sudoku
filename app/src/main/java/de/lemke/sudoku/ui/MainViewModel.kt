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

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.sudoku.domain.CalculatePlayGamesSyncUseCase
import de.lemke.sudoku.domain.ImportSudokuUseCase
import de.lemke.sudoku.domain.IsBackupFileUseCase
import de.lemke.sudoku.domain.ReminderEvent
import de.lemke.sudoku.domain.SudokuImport
import de.lemke.sudoku.domain.UpdateDailyReminderUseCase
import de.lemke.sudoku.domain.model.PlayGamesSync
import de.lemke.sudoku.domain.model.SudokuId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * What became of a file opened with the app: a single game is imported, a backup is left to the settings.
 * The activity opens or reports a [Result] and then reports it handled.
 */
sealed interface ImportedSudoku {
    sealed interface Result : ImportedSudoku

    data object Idle : ImportedSudoku

    data object Importing : ImportedSudoku

    data class Imported(val sudokuId: SudokuId) : Result

    data class Backup(val file: Uri) : Result

    data object NotASudoku : Result

    data object Failed : Result
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val isBackupFile: IsBackupFileUseCase,
    private val importSudoku: ImportSudokuUseCase,
    private val updateDailyReminder: UpdateDailyReminderUseCase,
    private val calculatePlayGamesSync: CalculatePlayGamesSyncUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val importedSudoku: StateFlow<ImportedSudoku>
        field = MutableStateFlow<ImportedSudoku>(ImportedSudoku.Idle)

    /** The opened file until its result is handled. */
    private var openedFile: String? = null

    private var playGamesSyncOffered = false

    /**
     * Imports the file at [uri] once, also when a recreated or restored activity hands the same [uri] again.
     * A process death before the result is handled imports the file again, which opens the sudoku already stored under the file's id.
     */
    fun onFileOpened(uri: Uri) {
        val uriString = uri.toString()
        if (uriString == openedFile || savedStateHandle.get<String>(KEY_OPENED_FILE) == uriString) return
        openedFile = uriString
        importedSudoku.value = ImportedSudoku.Importing
        viewModelScope.launch {
            val result =
                if (isBackupFile(uri)) {
                    ImportedSudoku.Backup(uri)
                } else {
                    when (val import = importSudoku(uri)) {
                        is SudokuImport.Imported -> ImportedSudoku.Imported(import.sudoku.info.id)
                        SudokuImport.NotASudoku -> ImportedSudoku.NotASudoku
                        SudokuImport.Failed -> ImportedSudoku.Failed
                    }
                }
            importedSudoku.value = result
        }
    }

    fun onImportedSudokuHandled(result: ImportedSudoku.Result) {
        if (!importedSudoku.compareAndSet(result, ImportedSudoku.Idle)) return
        savedStateHandle[KEY_OPENED_FILE] = openedFile
        openedFile = null
    }

    /** The Play Games sync of all completed sudokus, offered once per ViewModel; later calls return null. */
    suspend fun onScreenReady(): PlayGamesSync? {
        updateDailyReminder(ReminderEvent.APP_START)
        if (playGamesSyncOffered) return null
        return calculatePlayGamesSync().also { playGamesSyncOffered = true }
    }

    private companion object {
        const val KEY_OPENED_FILE = "openedFile"
    }
}
