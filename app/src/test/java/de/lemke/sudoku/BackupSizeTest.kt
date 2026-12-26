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

package de.lemke.sudoku

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.data.database.toEntity
import de.lemke.sudoku.di.PersistenceModule
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.longs.shouldBeInRange
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val neverBackedUp = setOf("cache", "code_cache", "no_backup")

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class BackupSizeTest {
    @Test
    fun `twenty years of games stay below 10 MB`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val database = PersistenceModule.provideAppDatabase(context)
            val zone = ZoneId.of("Europe/Berlin")

            database.withTransaction {
                twentyYearsOfGames().forEach { database.gameDao().save(it.toEntity(zone)) }
            }
            database.gameDao().getAll() shouldHaveSize 18_200
            database.close()

            context.backedUpBytes() shouldBeInRange 5_000_000L..10_000_000L
        }

    private fun twentyYearsOfGames(): Sequence<Sudoku> {
        val firstDay = LocalDateTime.of(2012, 1, 1, 8, 15, 30, 123_000_000)

        fun games(
            count: Int,
            size: SudokuSize,
            completed: Boolean,
            mode: (LocalDateTime, Int) -> GameMode = { _, _ -> GameMode.Normal },
        ) = (0 until count).asSequence().map { index ->
            val created = firstDay.plusDays(index.toLong())
            testSudoku(size = size, mode = mode(created, index), created = created, completed = completed)
        }

        return games(7_300, SudokuSize.NINE, completed = true) { created, _ -> GameMode.Daily(created.toLocalDate()) } +
            games(7_300, SudokuSize.NINE, completed = true) +
            games(1_000, SudokuSize.SIXTEEN, completed = true) +
            SudokuSize.entries.asSequence().flatMap { size ->
                games(500, size, completed = true) { _, index -> GameMode.Level(index + 1) }
            } +
            games(1_000, SudokuSize.NINE, completed = false).map { it.withNotes() } +
            games(100, SudokuSize.SIXTEEN, completed = false).map { it.withNotes() }
    }

    private fun Sudoku.withNotes(): Sudoku {
        val cells = board.cells.map { if (it.value == null) it.copy(notes = NoteMask.of(1, 2, 3)) else it }
        return copy(board = Board(board.size, cells))
    }

    private fun Context.backedUpBytes(): Long =
        dataDir
            .walkTopDown()
            .onEnter { it.name !in neverBackedUp }
            .filter { it.isFile }
            .sumOf { it.length() }
}
