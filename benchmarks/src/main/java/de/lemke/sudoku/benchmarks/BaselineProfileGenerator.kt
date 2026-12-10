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

package de.lemke.sudoku.benchmarks

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    // Startup profile drives dex layout optimization, so it must stay limited to the actual
    // cold-start path — a secondary screen here would bloat startup-prof.txt with non-startup code.
    @Test
    fun startup() =
        rule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndSkipOnboarding()
        }

    // Split from levelsJourney so a flaky game-generation wait doesn't risk losing the other
    // journey's contribution, and each gets its own stableIterations/maxIterations budget.
    @Test
    fun newGameJourney() =
        rule.collect(
            packageName = PACKAGE_NAME,
            stableIterations = 3,
            maxIterations = 10,
        ) {
            pressHome()
            startActivityAndSkipOnboarding()
            device.selectBoardSize(SizeSliderStop.DEFAULT)
            openNewGame()
            device.awaitDefaultBoardSize()
            playBoard()
            playBoardInLandscape()
            device.pressBack()
            device.waitForIdle()
        }

    @Test
    fun largeBoardJourney() =
        rule.collect(
            packageName = PACKAGE_NAME,
            stableIterations = 3,
            maxIterations = 10,
        ) {
            pressHome()
            startActivityAndSkipOnboarding()
            device.selectBoardSize(SizeSliderStop.LARGEST)
            openNewGame(LARGE_GENERATION_TIMEOUT_MS)
            device.waitAndFindObject(By.res(PACKAGE_NAME, LARGEST_DIGIT_BUTTON), TIMEOUT_MS)
            playBoard()
            device.pressBack()
            device.waitForIdle()
        }

    @Test
    fun levelsJourney() =
        rule.collect(
            packageName = PACKAGE_NAME,
            stableIterations = 3,
            maxIterations = 10,
        ) {
            pressHome()
            startActivityAndSkipOnboarding()
            navigateToLevelsAndBack()
        }
}

private fun MacrobenchmarkScope.navigateToLevelsAndBack() {
    device.clickAndWaitForNewWindow(By.res(PACKAGE_NAME, "levelsButton"), TIMEOUT_MS)
    device.waitAndFindObject(By.res(PACKAGE_NAME, "viewPagerLevel"), TIMEOUT_MS)
    device.pressBack()
    device.waitForIdle()
}

private const val LARGEST_DIGIT_BUTTON = "number_button_g"
private const val DEFAULT_LARGEST_DIGIT_BUTTON = "number_button_9"

// Upper bound of a conditional wait: a 16x16 generation can take 30 to 60 s on a device.
private const val LARGE_GENERATION_TIMEOUT_MS = 120_000L

// The cell texts come from the app's own string resources, so the matching follows the device language.
private class CellTexts(
    private val description: String,
    private val empty: String,
    private val given: String,
    private val hint: String,
    private val wrong: String,
    private val notes: String,
) {
    fun empty(): String = Pattern.quote(empty)

    fun placed(value: String) =
        "(?:${Pattern.quote(
            value,
        )}|${format(given, Pattern.quote(value))}|${format(hint, Pattern.quote(value))})"

    fun value(value: String) = "(?:${Pattern.quote(value)}|${format(wrong, Pattern.quote(value))})"

    fun notes(
        content: String,
        notes: String,
    ) = format(this.notes, content, Pattern.quote(notes))

    fun description(
        row: String,
        column: String,
        content: String,
    ) = format(description, row, column, content)

    companion object {
        fun load(): CellTexts {
            val resources =
                InstrumentationRegistry
                    .getInstrumentation()
                    .context
                    .createPackageContext(PACKAGE_NAME, 0)
                    .resources

            fun string(name: String) = resources.getString(resources.getIdentifier(name, "string", PACKAGE_NAME))
            return CellTexts(
                string("cell_description"),
                string("cell_empty"),
                string("cell_given"),
                string("cell_hint"),
                string("cell_wrong"),
                string("cell_notes"),
            )
        }
    }
}

private val FORMAT_ARGUMENT = Regex("""%(\d+)\$[ds]""")

// Builds a regex from a string resource: the literal parts are quoted, each argument is already a regex.
private fun format(
    template: String,
    vararg arguments: String,
): String {
    var end = 0
    return buildString {
        FORMAT_ARGUMENT.findAll(template).forEach { match ->
            append(Pattern.quote(template.substring(end, match.range.first)))
            append(arguments[match.groupValues[1].toInt() - 1])
            end = match.range.last + 1
        }
        append(Pattern.quote(template.substring(end)))
    }
}

private val cellTexts by lazy { CellTexts.load() }

private data class Cell(
    val row: String,
    val column: String,
)

private enum class SizeSliderStop(val index: Int) {
    SMALLEST(0),
    DEFAULT(1),
    LARGEST(2),
}

private fun UiDevice.selectBoardSize(stop: SizeSliderStop) {
    val bounds = waitAndFindObject(By.res(PACKAGE_NAME, "size_seekbar"), TIMEOUT_MS).visibleBounds
    click(bounds.left + (bounds.width() - 1) * stop.index / SizeSliderStop.LARGEST.index, bounds.centerY())
    waitForIdle()
}

private fun UiDevice.awaitDefaultBoardSize() {
    waitAndFindObject(By.res(PACKAGE_NAME, DEFAULT_LARGEST_DIGIT_BUTTON), TIMEOUT_MS)
    check(wait(Until.gone(By.res(PACKAGE_NAME, LARGEST_DIGIT_BUTTON)), TIMEOUT_MS)) { "Board is larger than the default size" }
}

// Covers game generation and board rendering, which levelsButton alone never touches.
private fun MacrobenchmarkScope.openNewGame(timeout: Long = GENERATION_TIMEOUT_MS) {
    device.clickAndWaitForNewWindow(By.res(PACKAGE_NAME, "newGameButton"), timeout)
    device.waitAndFindObject(By.res(PACKAGE_NAME, "board"), timeout)
}

private fun MacrobenchmarkScope.playBoardInLandscape() {
    try {
        device.setOrientationLeft()
        device.waitAndFindObject(By.res(PACKAGE_NAME, "board"), TIMEOUT_MS)
        playBoard()
    } finally {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }
    device.waitAndFindObject(By.res(PACKAGE_NAME, "board"), TIMEOUT_MS)
}

// Enters the one digit the board allows, erases it, then enters it as a note and clears it, so no entry counts as a mistake.
private fun MacrobenchmarkScope.playBoard() {
    val (cell, digit) = device.findForcedCell()
    val button = "number_button_${digit.lowercaseChar()}"
    val content = digit.toString()
    device.tapCell(cell)
    device.tapButton(button)
    device.awaitCell(cell, cellTexts.value(content))
    device.tapCell(cell)
    device.tapButton("delete_button")
    device.awaitCell(cell, cellTexts.empty())
    device.tapButton("note_button")
    device.tapCell(cell)
    device.tapButton(button)
    device.awaitCell(cell, cellTexts.notes(cellTexts.empty(), content))
    device.tapCell(cell)
    device.tapButton("delete_button")
    device.awaitCell(cell, cellTexts.empty())
    device.tapButton("note_button")
}

private const val DIGIT_SYMBOLS = "123456789ABCDEFG"

private data class Position(
    val row: Int,
    val column: Int,
)

private data class Deduction(
    val position: Position,
    val digit: Char,
)

// Cells with notes or a wrong digit stay possible homes of a digit, so the deduction is sound; only an empty cell is filled.
private class ReadBoard(
    private val symbols: String,
    private val blockSize: Int,
    values: Map<Position, Char?>,
    private val empty: Set<Position>,
) {
    private fun Position.block() = Position(row / blockSize, column / blockSize)

    private val candidates: Map<Position, String> =
        values.filterValues { it == null }.keys.associateWith { position ->
            val seen =
                values
                    .filterKeys { it.row == position.row || it.column == position.column || it.block() == position.block() }
                    .values
                    .toSet()
            symbols.filter { it !in seen }
        }

    private fun nakedSingle() =
        candidates.firstNotNullOfOrNull { (position, digits) ->
            digits.singleOrNull()?.takeIf { position in empty }?.let { Deduction(position, it) }
        }

    private fun hiddenSingle(): Deduction? {
        val positions = candidates.keys
        val units = positions.groupBy { it.row }.values + positions.groupBy { it.column }.values + positions.groupBy { it.block() }.values
        return units.firstNotNullOfOrNull { unit ->
            symbols.firstNotNullOfOrNull { digit ->
                unit.singleOrNull { digit in candidates.getValue(it) }?.takeIf { it in empty }?.let { Deduction(it, digit) }
            }
        }
    }

    fun forcedDeduction(): Deduction? = nakedSingle() ?: hiddenSingle()
}

private fun UiDevice.readBoard(): ReadBoard {
    val anyCell = Pattern.compile(cellTexts.description("([0-9]+)", "([0-9]+)", ".*"))
    check(wait(Until.hasObject(By.desc(anyCell)), TIMEOUT_MS)) { "No cell described in ${TIMEOUT_MS}ms" }
    val descriptions =
        findObjects(By.desc(anyCell)).associate { node ->
            val description = checkNotNull(node.contentDescription) { "Cell without description" }
            val match = anyCell.matcher(description)
            check(match.matches()) { "Unexpected cell description '$description'" }
            Position(match.group(1).toInt() - 1, match.group(2).toInt() - 1) to description
        }
    val size = descriptions.keys.maxOf { it.row } + 1
    val blockSize = sqrt(size.toDouble()).roundToInt()
    check(size <= DIGIT_SYMBOLS.length && blockSize * blockSize == size && descriptions.size == size * size) {
        "Incomplete board: ${descriptions.size} cells, highest row $size"
    }
    val symbols = DIGIT_SYMBOLS.take(size)
    val placed = symbols.associateWith { Pattern.compile(cellTexts.description("[0-9]+", "[0-9]+", cellTexts.placed(it.toString()))) }
    val emptyCell = Pattern.compile(cellTexts.description("[0-9]+", "[0-9]+", cellTexts.empty()))
    return ReadBoard(
        symbols,
        blockSize,
        descriptions.mapValues { (_, description) -> symbols.firstOrNull { placed.getValue(it).matcher(description).matches() } },
        descriptions.filterValues { emptyCell.matcher(it).matches() }.keys,
    )
}

private fun UiDevice.findForcedCell(): Pair<Cell, Char> {
    val (position, digit) = checkNotNull(readBoard().forcedDeduction()) { "No empty cell with a deducible digit" }
    return Cell((position.row + 1).toString(), (position.column + 1).toString()) to digit
}

private fun cellSelector(
    cell: Cell,
    content: String,
) = By.desc(Pattern.compile(cellTexts.description(Pattern.quote(cell.row), Pattern.quote(cell.column), content)))

private fun UiDevice.tapCell(cell: Cell) {
    waitAndFindObject(cellSelector(cell, ".*"), TIMEOUT_MS).click()
}

private fun UiDevice.tapButton(id: String) {
    waitAndFindObject(By.res(PACKAGE_NAME, id), TIMEOUT_MS).click()
}

private fun UiDevice.awaitCell(
    cell: Cell,
    content: String,
) {
    check(wait(Until.hasObject(cellSelector(cell, content)), TIMEOUT_MS)) { "Cell did not match '$content' (cell=$cell)" }
}
