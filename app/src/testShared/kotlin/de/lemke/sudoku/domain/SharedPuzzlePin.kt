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

import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.toSudokuDigitChar
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher

private const val FNV_START = 0xcbf29ce484222325uL
private const val FNV_PRIME = 0x100000001b3uL
private const val DAYS = 365L
private val FIRST_DAY = LocalDate.parse("2027-01-01")

private class LevelRow(
    val size: SudokuSize,
    val first: Int,
    val last: Int,
    val digest: String,
)

private val LEVEL_ROWS =
    listOf(
        LevelRow(SudokuSize.FOUR, first = 1, last = 30, digest = "35db6e5db7eb181c"),
        LevelRow(SudokuSize.FOUR, first = 31, last = 100, digest = "70bd2bb6d36d2b94"),
        LevelRow(SudokuSize.FOUR, first = 101, last = 200, digest = "c839e97a77046ddb"),
        LevelRow(SudokuSize.FOUR, first = 201, last = 500, digest = "62745695ed9cd3d2"),
        LevelRow(SudokuSize.FOUR, first = 501, last = 600, digest = "57b517cbf05e3109"),
        LevelRow(SudokuSize.NINE, first = 1, last = 30, digest = "595867102cbbc2f9"),
        LevelRow(SudokuSize.NINE, first = 31, last = 100, digest = "6f424deb268edd14"),
        LevelRow(SudokuSize.NINE, first = 101, last = 200, digest = "19ef779852bc9612"),
        LevelRow(SudokuSize.NINE, first = 201, last = 500, digest = "69c5fe054861c5f"),
        LevelRow(SudokuSize.NINE, first = 501, last = 600, digest = "8e35f8b32db44d75"),
        LevelRow(SudokuSize.SIXTEEN, first = 1, last = 20, digest = "c99e966c0dbac4ab"),
        LevelRow(SudokuSize.SIXTEEN, first = 31, last = 50, digest = "26d3c5419837880c"),
        LevelRow(SudokuSize.SIXTEEN, first = 101, last = 120, digest = "dd623816ba6e5282"),
        LevelRow(SudokuSize.SIXTEEN, first = 201, last = 220, digest = "a773bbca09ab4035"),
        LevelRow(SudokuSize.SIXTEEN, first = 501, last = 520, digest = "74091c67699bb699"),
    )

/** What the use cases must make of a row of shared puzzles, as a digest or as readable text. */
class SharedPuzzlePin(
    val name: String,
    private val expected: String,
    private val generate: suspend () -> String,
) {
    suspend fun check() {
        val actual = generate()
        withClue(
            """
            $name changed. Everyone gets the same daily Sudokus and levels, on every device and platform.
            Now old and new versions show different puzzles for the same day and level.
            If you did not mean that, fix your change. Do not update this value.
            If you did, that is fine: run SharedPuzzlesLongRunTest, update these values and tell the owner.
            """.trimIndent(),
        ) { actual shouldBe expected }
    }
}

fun sharedPuzzlePins(dispatcher: CoroutineDispatcher): List<SharedPuzzlePin> {
    val generateFields = GenerateFieldsUseCase(dispatcher, EnginePuzzleGenerator())
    val generateLevel = GenerateSudokuLevelUseCase(generateFields, Clock.systemUTC(), dispatcher)
    val generateDaily = GenerateDailySudokuUseCase(generateFields, Clock.systemUTC(), dispatcher)
    val levels =
        LEVEL_ROWS.map { row ->
            SharedPuzzlePin("${row.size.value}x${row.size.value} levels ${row.first} to ${row.last}", row.digest) {
                (row.first..row.last).map { generateLevel(row.size, it).puzzleText() }.digest()
            }
        }
    return levels +
        SharedPuzzlePin("$DAYS dailies from $FIRST_DAY", "4300c0d2a2970035") {
            (0 until DAYS).map { generateDaily(FIRST_DAY.plusDays(it)).puzzleText() }.digest()
        } +
        SharedPuzzlePin(
            "The daily of $FIRST_DAY",
            "296000037050963124014008060047000050901004072500670080000001300105200008800047215" + "1",
        ) { generateDaily(FIRST_DAY).puzzleText() }
}

/** The digits of the puzzle, 0 for an empty cell, then the code of its difficulty. */
private fun Sudoku.puzzleText(): String =
    board.cells.joinToString("", postfix = "${info.difficulty.code}") { "${(it.value ?: 0).toSudokuDigitChar()}" }

/** FNV-1a over the characters. */
private fun List<String>.digest(): String =
    joinToString("").fold(FNV_START) { hash, char -> (hash xor char.code.toULong()) * FNV_PRIME }.toString(radix = 16)
