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

package de.lemke.sudoku.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.lemke.commonutils.backup.BackupResult
import de.lemke.commonutils.backup.BackupState
import de.lemke.commonutils.backup.BackupStateHolder
import de.lemke.commonutils.backup.DefaultBackupDocuments
import de.lemke.commonutils.backup.core.HmacSha256BackupSigner
import de.lemke.commonutils.backup.core.ImportMode
import de.lemke.commonutils.di.CommonUtilsBackupModule
import de.lemke.commonutils.ui.utils.DocumentPick
import de.lemke.sudoku.BuildConfig
import de.lemke.sudoku.data.codec.BoardCodec
import de.lemke.sudoku.data.database.AppDatabase
import de.lemke.sudoku.data.database.DefaultSudokusRepository
import de.lemke.sudoku.data.database.GameHeader
import de.lemke.sudoku.data.database.toEntity
import de.lemke.sudoku.di.BackupModule
import de.lemke.sudoku.domain.QueueSudokuSaveUseCase
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.GameSource
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.PreservedFields
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional
import java.util.TimeZone
import java.util.concurrent.Executor
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val GOLDEN_FILE = "backup/golden.sudokubackup"
private const val KEY_ID = "golden"
private const val SIGNING_KEY = "golden-file-test-key"
private const val NON_ASCII_ID = "rätsel-ü-€-漢字-🧩"
private const val ELEMENT_RADIX = 17

/** A field of a number no board format knows, which a save must keep. */
private val UNKNOWN_BOARD_FIELD = byteArrayOf(0x78, 0x2a)

private val createdAtValue = Regex("""(?<="createdAt":")[^"]*""")
private val appVersionCodeValue = Regex("""(?<="appVersionCode":)\d+""")
private val macValue = Regex("""(?<="mac":")[^"]*""")

private data class ZippedFile(
    val name: String,
    val method: Int,
    val text: String,
)

private val EXPECTED_ZIP_LAYOUT =
    listOf(
        "manifest.json" to ZipEntry.DEFLATED,
        "sections/sudokus.json" to ZipEntry.DEFLATED,
        "signature.json" to ZipEntry.DEFLATED,
    )

/** `golden.sudokubackup` holds an export of [fixedGames]. A format change must still import it, so no test rewrites it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SudokuBackupGoldenFileTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val target = File.createTempFile("golden-export", ".sudokubackup")
    private lateinit var database: AppDatabase
    private lateinit var holder: BackupStateHolder
    private lateinit var defaultZone: TimeZone

    @Before
    fun setUp() {
        defaultZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        val directExecutor = Executor { it.run() }
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor(directExecutor)
                .setTransactionExecutor(directExecutor)
                .build()
        val queue = QueueSudokuSaveUseCase(DefaultSudokusRepository(database.gameDao(), Clock.systemDefaultZone()), scope, dispatcher)
        val engine =
            CommonUtilsBackupModule.engine(
                setOf(SudokuBackupSection(database.gameDao(), Clock.systemDefaultZone())),
                BackupModule.provideBackupTransaction(database, queue),
                BackupModule.provideBackupApp(),
                Optional.of(HmacSha256BackupSigner(KEY_ID, SIGNING_KEY.encodeToByteArray())),
            )
        holder = BackupStateHolder(scope, engine, DefaultBackupDocuments(context, dispatcher), dispatcher)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultZone)
        scope.cancel()
        database.close()
        target.delete()
    }

    private fun goldenFile(): File = File(checkNotNull(javaClass.classLoader?.getResource(GOLDEN_FILE)).toURI())

    private suspend fun settled(): BackupState = holder.state.first { it != BackupState.Working }

    private suspend fun read(file: File): BackupState.Preview {
        holder.import()
        holder.onImportFilePicked(Uri.fromFile(file))
        return settled().shouldBeInstanceOf<BackupState.Preview>()
    }

    private fun zipContent(file: File): List<ZippedFile> =
        ZipFile(file).use { zip ->
            zip.entries().toList().map { ZippedFile(it.name, it.method, zip.getInputStream(it).readBytes().decodeToString()) }
        }

    @Test
    fun `the golden file imports as the games it was written from`(): Unit =
        runBlocking {
            val preview = read(goldenFile())
            preview.preview.sections.map { Triple(it.id, it.entries, it.skipped) } shouldBe listOf(Triple("sudokus", 5, 0))
            preview.preview.skippedSections shouldBe emptyList()

            holder.restore(ImportMode.MERGE)
            settled().shouldBeInstanceOf<BackupState.Result>().result.shouldBeInstanceOf<BackupResult.Restored>()

            val rows = database.gameDao().getAll().associateBy { it.header.id }
            rows.mapValues { it.value.header } shouldBe EXPECTED_HEADERS.associateBy { it.id }
            rows.mapValues { render(checkNotNull(BoardCodec.decode(it.value.board))) } shouldBe EXPECTED_BOARDS
        }

    @Test
    fun `an export of the same games writes the content of the golden file`(): Unit =
        runBlocking {
            fixedGames().forEach { database.gameDao().save(it.toEntity(ZoneId.systemDefault())) }

            holder.export("Sudoku")
            holder.onExportTargetPicked(DocumentPick.Created(Uri.fromFile(target)))
            settled() shouldBe BackupState.Result(BackupResult.Exported)

            val writtenFiles = zipContent(target)
            val goldenFiles = zipContent(goldenFile())
            writtenFiles.map { it.name to it.method } shouldBe EXPECTED_ZIP_LAYOUT
            goldenFiles.map { it.name to it.method } shouldBe EXPECTED_ZIP_LAYOUT
            val written = writtenFiles.associate { it.name to it.text }
            val golden = goldenFiles.associate { it.name to it.text }
            written.getValue("sections/sudokus.json") shouldBe golden.getValue("sections/sudokus.json")

            val manifest = written.getValue("manifest.json")
            createdAt(manifest) shouldMatch Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\+0[12]:00""")
            appVersionCode(manifest) shouldBe BuildConfig.VERSION_CODE.toString()
            stableManifest(manifest) shouldBe stableManifest(golden.getValue("manifest.json"))

            val signature = written.getValue("signature.json")
            mac(signature) shouldMatch Regex("[0-9a-f]{64}")
            stableSignature(signature) shouldBe stableSignature(golden.getValue("signature.json"))
            read(target)
        }

    private fun createdAt(manifest: String): String = checkNotNull(createdAtValue.find(manifest)).value

    private fun appVersionCode(manifest: String): String = checkNotNull(appVersionCodeValue.find(manifest)).value

    private fun mac(signature: String): String = checkNotNull(macValue.find(signature)).value

    private fun stableManifest(manifest: String): String = manifest.replace(createdAtValue, "*").replace(appVersionCodeValue, "*")

    private fun stableSignature(signature: String): String = signature.replace(macValue, "*")
}

private fun solutionOf(size: SudokuSize): List<Int> =
    List(size.cellCount) { index ->
        val row = index / size.value
        val column = index % size.value
        (size.boxColumns * (row % size.boxRows) + row / size.boxRows + column) % size.value + 1
    }

private fun board(
    size: SudokuSize,
    givens: (Int) -> Boolean,
    player: Board.(Int, Cell) -> Cell,
): Board {
    val fresh = Board.of(size, solutionOf(size), (0 until size.cellCount).filter(givens).toSet())
    val cells = fresh.cells.mapIndexed { index, cell -> if (cell.origin == CellOrigin.GIVEN) cell else fresh.player(index, cell) }
    return Board(size, cells)
}

private fun Cell.solved(): Cell = copy(value = solution)

private fun Cell.wrong(size: SudokuSize): Cell = copy(value = solution % size.value + 1)

private fun Cell.noted(vararg digits: Int): Cell = copy(notes = NoteMask.of(*digits))

private fun fixedGames(): List<Sudoku> = listOf(completedFourGame(), dailyGame(), levelSixteenGame(), importedNineGame(), levelFourGame())

private fun completedFourGame(): Sudoku =
    Sudoku(
        GameInfo(
            id = SudokuId("11111111-1111-4111-8111-111111111111"),
            size = SudokuSize.FOUR,
            difficulty = Difficulty.VERY_EASY,
            mode = GameMode.Normal,
            created = LocalDateTime.parse("2026-01-10T19:00:00"),
            updated = LocalDateTime.parse("2026-01-10T19:03:20"),
            seconds = 200,
            isChecklist = true,
            checklistNumber = 4,
        ),
        board(SudokuSize.FOUR, givens = { it % 3 == 0 }) { _, cell -> cell.solved() },
    )

private fun dailyGame(): Sudoku =
    Sudoku(
        GameInfo(
            id = SudokuId(NON_ASCII_ID),
            size = SudokuSize.NINE,
            difficulty = Difficulty.EASY,
            mode = GameMode.Daily(LocalDate.parse("2026-05-03")),
            created = LocalDateTime.parse("2026-05-02T21:30:00"),
            updated = LocalDateTime.parse("2026-05-03T07:45:10"),
            seconds = 910,
            notesMade = 5,
            errorsMade = 2,
            regionalHighlightingUsed = true,
            numberHighlightingUsed = true,
        ),
        board(SudokuSize.NINE, givens = { it % 2 == 0 }) { index, cell ->
            when (index) {
                1, 3 -> cell.solved()
                5 -> cell.wrong(SudokuSize.NINE)
                7 -> cell.noted(1, 2, 9)
                79 -> cell.noted(5)
                else -> cell
            }
        },
    )

private fun levelSixteenGame(): Sudoku {
    val board =
        board(SudokuSize.SIXTEEN, givens = { it % 2 == 0 }) { index, cell ->
            when {
                index < 64 -> cell.solved()
                index == 251 -> cell.wrong(SudokuSize.SIXTEEN)
                index == 253 -> cell.noted(10)
                index == 255 -> cell.noted(1, 16)
                else -> cell
            }
        }
    return Sudoku(
        GameInfo(
            id = SudokuId("33333333-3333-4333-8333-333333333333"),
            size = SudokuSize.SIXTEEN,
            difficulty = Difficulty.MEDIUM,
            mode = GameMode.Level(3),
            created = LocalDateTime.parse("2026-06-15T12:00:00"),
            updated = LocalDateTime.parse("2026-06-15T13:02:03"),
            seconds = 3723,
            notesMade = 3,
            errorsMade = 1,
            regionalHighlightingUsed = true,
            eraserUsed = true,
        ),
        Board(board.size, board.cells, PreservedFields(UNKNOWN_BOARD_FIELD)),
    )
}

private fun importedNineGame(): Sudoku =
    Sudoku(
        GameInfo(
            id = SudokuId("44444444-4444-4444-8444-444444444444"),
            size = SudokuSize.NINE,
            difficulty = Difficulty.HARD,
            mode = GameMode.Normal,
            created = LocalDateTime.parse("2026-03-01T08:15:00"),
            updated = LocalDateTime.parse("2026-03-02T21:40:30"),
            seconds = 1500,
            hintsUsed = 2,
            numberHighlightingUsed = true,
            eraserUsed = true,
            isReverseChecklist = true,
            checklistNumber = 1,
            source = GameSource.IMPORTED,
        ),
        board(SudokuSize.NINE, givens = { it % 3 == 0 }) { index, cell ->
            if (index == 1 || index == 2) cell.solved().copy(origin = CellOrigin.HINT) else cell.solved()
        },
    )

private fun levelFourGame(): Sudoku =
    Sudoku(
        GameInfo(
            id = SudokuId("55555555-5555-4555-8555-555555555555"),
            size = SudokuSize.FOUR,
            difficulty = Difficulty.EXPERT,
            mode = GameMode.Level(1),
            created = LocalDateTime.parse("2026-11-20T06:00:00"),
            updated = LocalDateTime.parse("2026-11-20T06:00:00"),
            isReverseChecklist = true,
        ),
        board(SudokuSize.FOUR, givens = { it % 5 == 0 }) { index, cell -> if (index == 1) cell.noted(2, 4) else cell },
    )

private fun millis(instant: String): Long = Instant.parse(instant).toEpochMilli()

private val EXPECTED_HEADERS =
    listOf(
        GameHeader(
            id = "11111111-1111-4111-8111-111111111111",
            mode = 0,
            level = null,
            dailyDate = null,
            size = 4,
            difficulty = 0,
            createdAt = millis("2026-01-10T18:00:00Z"),
            updatedAt = millis("2026-01-10T18:03:20Z"),
            seconds = 200,
            hintsUsed = 0,
            notesMade = 0,
            errorsMade = 0,
            regionalHighlightingUsed = false,
            numberHighlightingUsed = false,
            eraserUsed = false,
            isChecklist = true,
            isReverseChecklist = false,
            checklistNumber = 4,
            completed = true,
            progress = 100,
            imported = false,
        ),
        GameHeader(
            id = NON_ASCII_ID,
            mode = 1,
            level = null,
            dailyDate = LocalDate.parse("2026-05-03").toEpochDay(),
            size = 9,
            difficulty = 1,
            createdAt = millis("2026-05-02T19:30:00Z"),
            updatedAt = millis("2026-05-03T05:45:10Z"),
            seconds = 910,
            hintsUsed = 0,
            notesMade = 5,
            errorsMade = 2,
            regionalHighlightingUsed = true,
            numberHighlightingUsed = true,
            eraserUsed = false,
            isChecklist = false,
            isReverseChecklist = false,
            checklistNumber = 0,
            completed = false,
            progress = 5,
            imported = false,
        ),
        GameHeader(
            id = "33333333-3333-4333-8333-333333333333",
            mode = 2,
            level = 3,
            dailyDate = null,
            size = 16,
            difficulty = 2,
            createdAt = millis("2026-06-15T10:00:00Z"),
            updatedAt = millis("2026-06-15T11:02:03Z"),
            seconds = 3723,
            hintsUsed = 0,
            notesMade = 3,
            errorsMade = 1,
            regionalHighlightingUsed = true,
            numberHighlightingUsed = false,
            eraserUsed = true,
            isChecklist = false,
            isReverseChecklist = false,
            checklistNumber = 0,
            completed = false,
            progress = 25,
            imported = false,
        ),
        GameHeader(
            id = "44444444-4444-4444-8444-444444444444",
            mode = 0,
            level = null,
            dailyDate = null,
            size = 9,
            difficulty = 3,
            createdAt = millis("2026-03-01T07:15:00Z"),
            updatedAt = millis("2026-03-02T20:40:30Z"),
            seconds = 1500,
            hintsUsed = 2,
            notesMade = 0,
            errorsMade = 0,
            regionalHighlightingUsed = false,
            numberHighlightingUsed = true,
            eraserUsed = true,
            isChecklist = false,
            isReverseChecklist = true,
            checklistNumber = 1,
            completed = true,
            progress = 100,
            imported = true,
        ),
        GameHeader(
            id = "55555555-5555-4555-8555-555555555555",
            mode = 2,
            level = 1,
            dailyDate = null,
            size = 4,
            difficulty = 4,
            createdAt = millis("2026-11-20T05:00:00Z"),
            updatedAt = millis("2026-11-20T05:00:00Z"),
            seconds = 0,
            hintsUsed = 0,
            notesMade = 0,
            errorsMade = 0,
            regionalHighlightingUsed = false,
            numberHighlightingUsed = false,
            eraserUsed = false,
            isChecklist = false,
            isReverseChecklist = true,
            checklistNumber = 0,
            completed = false,
            progress = 0,
            imported = false,
        ),
    )

/** A board as rows of digits (`a` is 10): `#` is a given, `!` a hint, `.` an empty cell and a digit a value of the player. */
private data class RenderedBoard(
    val solution: List<String>,
    val cells: List<String>,
    val notes: Map<Int, List<Int>> = emptyMap(),
    val preserved: List<Byte> = emptyList(),
)

private fun render(board: Board): RenderedBoard {
    fun rows(symbol: (Cell) -> String) = board.cells.chunked(board.size.value) { row -> row.joinToString("", transform = symbol) }
    return RenderedBoard(
        solution = rows { it.solution.toString(ELEMENT_RADIX) },
        cells =
            rows {
                when (it.origin) {
                    CellOrigin.GIVEN -> "#"
                    CellOrigin.HINT -> "!"
                    CellOrigin.PLAYER -> it.value?.toString(ELEMENT_RADIX) ?: "."
                }
            },
        notes =
            board.cells
                .withIndex()
                .filterNot { it.value.notes.isEmpty() }
                .associate { it.index to it.value.notes.digits },
        preserved = board.preserved.bytes.toList(),
    )
}

private val FOUR_ROWS = listOf("1234", "3412", "2341", "4123")

private val NINE_ROWS =
    listOf("123456789", "456789123", "789123456", "234567891", "567891234", "891234567", "345678912", "678912345", "912345678")

private val SIXTEEN_ROWS =
    listOf(
        "123456789abcdefg",
        "56789abcdefg1234",
        "9abcdefg12345678",
        "defg123456789abc",
        "23456789abcdefg1",
        "6789abcdefg12345",
        "abcdefg123456789",
        "efg123456789abcd",
        "3456789abcdefg12",
        "789abcdefg123456",
        "bcdefg123456789a",
        "fg123456789abcde",
        "456789abcdefg123",
        "89abcdefg1234567",
        "cdefg123456789ab",
        "g123456789abcdef",
    )

private val EXPECTED_BOARDS =
    mapOf(
        "11111111-1111-4111-8111-111111111111" to RenderedBoard(FOUR_ROWS, listOf("#23#", "34#2", "2#41", "#12#")),
        NON_ASCII_ID to
            RenderedBoard(
                solution = NINE_ROWS,
                cells =
                    listOf(
                        "#2#4#7#.#",
                        ".#.#.#.#.",
                        "#.#.#.#.#",
                        ".#.#.#.#.",
                        "#.#.#.#.#",
                        ".#.#.#.#.",
                        "#.#.#.#.#",
                        ".#.#.#.#.",
                        "#.#.#.#.#",
                    ),
                notes = mapOf(7 to listOf(1, 2, 9), 79 to listOf(5)),
            ),
        "33333333-3333-4333-8333-333333333333" to
            RenderedBoard(
                solution = SIXTEEN_ROWS,
                cells =
                    listOf("#2#4#6#8#a#c#e#g", "#6#8#a#c#e#g#2#4", "#a#c#e#g#2#4#6#8", "#e#g#2#4#6#8#a#c") +
                        List(11) { "#.#.#.#.#.#.#.#." } +
                        "#.#.#.#.#.#c#.#.",
                notes = mapOf(253 to listOf(10), 255 to listOf(1, 16)),
                preserved = listOf(0x78, 0x2a),
            ),
        "44444444-4444-4444-8444-444444444444" to
            RenderedBoard(
                solution = NINE_ROWS,
                cells =
                    listOf(
                        "#!!#56#89",
                        "#56#89#23",
                        "#89#23#56",
                        "#34#67#91",
                        "#67#91#34",
                        "#91#34#67",
                        "#45#78#12",
                        "#78#12#45",
                        "#12#45#78",
                    ),
            ),
        "55555555-5555-4555-8555-555555555555" to
            RenderedBoard(FOUR_ROWS, listOf("#...", ".#..", "..#.", "...#"), notes = mapOf(1 to listOf(2, 4))),
    )
