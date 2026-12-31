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

import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.sudoku.data.codec.SudokuFileCodec
import de.lemke.sudoku.data.database.AppDatabase
import de.lemke.sudoku.data.database.SudokusRepository
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.updatedAt
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.TimeZone
import javax.inject.Inject
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class StampClockTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    private val zoneBefore = TimeZone.getDefault()

    @Inject
    lateinit var repository: SudokusRepository

    @Inject
    lateinit var database: AppDatabase

    @Inject
    lateinit var shareSudoku: ShareSudokuUseCase

    @Inject
    lateinit var generateSudoku: GenerateSudokuUseCase

    @Inject
    lateinit var generateSudokuLevel: GenerateSudokuLevelUseCase

    @Before
    fun startInBerlin() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        hiltRule.inject()
    }

    @After
    fun restoreZone() = TimeZone.setDefault(zoneBefore)

    @Test
    fun `an open game keeps its moments when the time zone changes`() =
        runTest {
            val created = LocalDateTime.of(2026, 3, 1, 12, 0)
            val game = testSudoku(created = created).updatedAt(created.plusHours(1))
            repository.saveSudoku(game)
            val open = repository.getSudokuById(game.info.id).shouldNotBeNull()

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            repository.saveSudoku(open)
            val shared = SudokuFileCodec.decode(shareSudoku(open).readBytes(), ZoneOffset.UTC).shouldNotBeNull()

            val stored = database.gameDao().getHeaderById(game.info.id.value).shouldNotBeNull()
            Instant.ofEpochMilli(stored.createdAt) shouldBe Instant.parse("2026-03-01T11:00:00Z")
            Instant.ofEpochMilli(stored.updatedAt) shouldBe Instant.parse("2026-03-01T12:00:00Z")
            shared.info.created shouldBe LocalDateTime.of(2026, 3, 1, 11, 0)
            shared.info.updated shouldBe LocalDateTime.of(2026, 3, 1, 12, 0)
        }

    @Test
    fun `a game made after the time zone changed is dated with the present moment`() =
        runTest {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            val games = listOf(generateSudoku(SudokuSize.FOUR, Difficulty.VERY_EASY), generateSudokuLevel(SudokuSize.FOUR, level = 1))

            games.forEach { repository.saveSudoku(it) }

            games.forEach { game ->
                val stored = database.gameDao().getHeaderById(game.info.id.value).shouldNotBeNull()
                Duration.between(Instant.ofEpochMilli(stored.createdAt), Instant.now()).abs().toMinutes() shouldBeLessThan 1L
            }
        }
}
