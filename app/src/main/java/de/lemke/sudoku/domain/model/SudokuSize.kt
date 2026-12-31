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

package de.lemke.sudoku.domain.model

import android.content.res.Resources
import androidx.annotation.StringRes
import de.lemke.sudoku.R
import de.lemke.sudoku.engine.Rules

enum class SudokuSize(
    val value: Int,
    val boxRows: Int,
    val boxColumns: Int,
    val hintLimit: Int,
    val levelErrorLimit: Int,
    @param:StringRes private val labelRes: Int,
) {
    FOUR(value = 4, boxRows = 2, boxColumns = 2, hintLimit = 1, levelErrorLimit = 3, labelRes = R.string.size4),
    NINE(value = 9, boxRows = 3, boxColumns = 3, hintLimit = 3, levelErrorLimit = 3, labelRes = R.string.size9),
    SIXTEEN(value = 16, boxRows = 4, boxColumns = 4, hintLimit = 8, levelErrorLimit = 5, labelRes = R.string.size16),
    ;

    val cellCount: Int get() = value * value

    /** The board shape for the engine. */
    val rules: Rules by lazy { Rules.boxes(boxRows, boxColumns) }

    fun getLocalString(resources: Resources): String = resources.getString(labelRes)

    companion object {
        fun fromValueOrNull(value: Int): SudokuSize? = entries.firstOrNull { it.value == value }

        fun fromValue(value: Int): SudokuSize = requireNotNull(fromValueOrNull(value)) { "Unsupported sudoku size: $value" }
    }
}
