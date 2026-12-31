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

package de.lemke.sudoku.data.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DefaultSudokusRepositoryContractTest : SudokusRepositoryContract() {
    private lateinit var database: AppDatabase
    override lateinit var repository: SudokusRepository

    @Before
    fun setUp() {
        // A same-thread executor keeps Room's invalidation re-query synchronous with the triggering write.
        val directExecutor = Executor { it.run() }
        database =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor(directExecutor)
                .setTransactionExecutor(directExecutor)
                .build()
        repository = DefaultSudokusRepository(database.gameDao(), Clock.systemDefaultZone())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a game open during a time zone change keeps its creation time`() =
        runTest {
            val clock = TravelClock(ZoneId.of("Europe/Berlin"))
            val travelling = DefaultSudokusRepository(database.gameDao(), clock)
            val game = testSudoku(created = LocalDateTime.of(2026, 3, 1, 12, 0))
            travelling.saveSudoku(game)
            val open = travelling.getSudokuById(game.info.id).shouldNotBeNull()

            clock.current = ZoneId.of("Asia/Tokyo")
            travelling.saveSudoku(open)

            database.gameDao().getCreatedAt(game.info.id.value) shouldBe Instant.parse("2026-03-01T11:00:00Z").toEpochMilli()
        }

    override suspend fun storeUnreadable(sudoku: Sudoku) {
        val game = sudoku.toEntity(Clock.systemDefaultZone().zone)
        database.gameDao().save(GameEntity(game.header, byteArrayOf(1)))
    }

    override suspend fun storedIds(): Set<String> =
        database
            .gameDao()
            .getAll()
            .map { it.header.id }
            .toSet()

    private class TravelClock(
        var current: ZoneId,
    ) : Clock() {
        override fun getZone(): ZoneId = current

        override fun withZone(zone: ZoneId): Clock = TravelClock(zone)

        override fun instant(): Instant = Instant.EPOCH
    }
}
