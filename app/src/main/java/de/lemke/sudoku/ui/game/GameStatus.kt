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

package de.lemke.sudoku.ui.game

import android.content.res.Resources
import android.widget.TextView
import androidx.core.view.descendants
import de.lemke.sudoku.R
import dev.oneuiproject.oneui.layout.ToolbarLayout

/** The line below the title of a game: [signs] fit on a small phone, a screen reader says [words]. */
internal class GameStatus(
    val signs: String,
    val words: String,
)

/** [errorLimit] is 0 without a limit, [hints] is null in a game without hints. */
internal fun Resources.gameStatusOf(
    time: String,
    progress: Int,
    errors: Int,
    errorLimit: Int,
    hints: Int?,
): GameStatus {
    val start = listOf(getString(R.string.current_time, time), getString(R.string.current_progress, progress))
    val errorSigns = if (errorLimit == 0) "✕ $errors" else "✕ $errors/$errorLimit"
    val errorWords =
        if (errorLimit == 0) {
            getString(R.string.current_errors, errors)
        } else {
            getString(R.string.current_errors_with_limit, errors, errorLimit)
        }
    return GameStatus(
        signs = (start + listOfNotNull(errorSigns, hints?.let { "? $it" })).joinToString(" · "),
        words = (start + listOfNotNull(errorWords, hints?.let { getString(R.string.current_hints, it) })).joinToString(", "),
    )
}

/** The text views belong to the library, which offers no description for them. */
internal fun ToolbarLayout.showStatus(status: GameStatus) {
    setSubtitle(status.signs)
    descendants
        .filterIsInstance<TextView>()
        .filter { it.text.toString() == status.signs }
        .forEach { it.contentDescription = status.words }
}
