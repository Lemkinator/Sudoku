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

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Candidate
import de.lemke.sudoku.engine.HintStep
import de.lemke.sudoku.engine.PlayedBoard
import de.lemke.sudoku.engine.SudokuEngine
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.ui.board.HIDDEN_SINGLE
import de.lemke.sudoku.ui.board.HintBoard
import de.lemke.sudoku.ui.board.HintStage
import de.lemke.sudoku.ui.board.POINTING
import de.lemke.sudoku.ui.board.marksOf
import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The 33 examples of the engine tests, one line each: `number|givens|position|step`. */
private fun examples(): Map<String, HintBoard> =
    checkNotNull(HintTextTest::class.java.getResourceAsStream("/strategy-examples.txt")).bufferedReader().use { reader ->
        reader.readLines().associate { line ->
            val (number, givens, position, step) = line.split('|')
            // Both singles in a unit share one example.
            val technique = (Technique.entries - Technique.LINE_SINGLE)[number.takeWhile(Char::isDigit).toInt() - 1]
            number to HintBoard(SudokuSize.NINE, technique, changes(step), givens, position)
        }
    }

/** `r4c3=7` places a digit, `r4c9:38` takes two away. */
private fun changes(step: String): Set<Candidate> =
    step
        .split(' ')
        .flatMap { part ->
            val cell = (part[1].digitToInt() - 1) * 9 + part[3].digitToInt() - 1
            part.drop(5).map { Candidate(cell, it.digitToInt()) }
        }.toSet()

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class HintTextTest {
    private val context: Context = ApplicationProvider.getApplicationContext<Application>()

    private fun contextIn(language: String): Context =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) },
        )

    private fun why(
        step: HintStep,
        board: Board,
    ): String = context.hintTextOf(HintPanel.Why(step), board, namesPlaces = false).text

    private fun Board.hint(): HintStep =
        SudokuEngine()
            .hint(
                size.rules,
                PlayedBoard(
                    givens = cells.map { if (it.origin == CellOrigin.GIVEN) it.solution else 0 },
                    digits = cells.map { it.value ?: 0 },
                    notes = cells.map { it.notes.bits },
                ),
                near = null,
            ).shouldNotBeNull()

    @Test
    fun `every example has marks and a text in each language that uses all of its digits`() {
        val examples = examples()
        examples.size shouldBe 33

        examples.forEach { (number, example) ->
            listOf("en", "de", "es").map(::contextIn).forEach { localized ->
                withClue("example $number in ${localized.resources.configuration.locales[0]}") {
                    val board = example.noted()
                    val reason = example.step.reasonOn(board)
                    val usedArguments =
                        Regex(
                            """%(\d)\${'$'}s""",
                        ).findAll(localized.getString(reason.text)).map { it.groupValues[1].toInt() }
                    usedArguments.toSet() shouldBe if (reason.otherDigits.isEmpty()) setOf(1) else setOf(1, 2)

                    val marks = marksOf(example.step, HintStage.WHY)
                    val text = localized.hintTextOf(HintPanel.Why(example.step), board, namesPlaces = false)
                    text.text shouldNotContain "%"
                    text.title.isBlank() shouldBe false
                    marks.area.isEmpty() shouldBe false
                }
            }
        }
    }

    @Test
    fun `every example names its strategy`() {
        examples().mapValues { (_, example) ->
            context.hintTextOf(HintPanel.Why(example.step), example.noted(), namesPlaces = false).title
        } shouldBe
            mapOf(
                "1" to "Full House",
                "2" to "Hidden Single",
                "3" to "Naked Single",
                "4" to "Pointing",
                "5" to "Claiming",
                "6" to "Naked Pair",
                "7" to "Hidden Pair",
                "8" to "Naked Triple",
                "9" to "Hidden Triple",
                "10" to "X-Wing",
                "11" to "Skyscraper",
                "12" to "2-String Kite",
                "13" to "XY-Wing",
                "14" to "W-Wing",
                "15" to "Swordfish",
                "16" to "Unique Rectangle",
                "17" to "Naked Quad",
                "18" to "Hidden Quad",
                "19" to "XYZ-Wing",
                "20a" to "Simple Coloring",
                "20b" to "Simple Coloring",
                "21" to "Remote Pairs",
                "22" to "Empty Rectangle",
                "23a" to "Unique Rectangle, Types 2–\u20606",
                "23b" to "Unique Rectangle, Types 2–\u20606",
                "23c" to "Unique Rectangle, Types 2–\u20606",
                "23d" to "Unique Rectangle, Types 2–\u20606",
                "24" to "Hidden Rectangle",
                "25" to "BUG+1",
                "26" to "Jellyfish",
                "27a" to "Finned Fish",
                "27b" to "Finned Fish",
                "28" to "XY-Chain",
            )
    }

    @Test
    fun `a text calls two groups filled and outlined, and only then`() {
        examples().forEach { (number, example) ->
            withClue("example $number") {
                val text = why(example.step, example.noted())
                val hasGroups = "filled" in text && "outlined" in text
                val marks = marksOf(example.step, HintStage.WHY)
                // Of the first rectangle nothing but the notes that go matters.
                if (number != "16") hasGroups shouldBe marks.hasTwoGroups
            }
        }
    }

    @Test
    fun `the first stage names each kind of unit and each kind of step`() {
        val texts = examples().values.map { context.hintTextOf(HintPanel.Look(it.step), it.board, namesPlaces = false).text }

        texts.map { it.substringBefore(". ") }.toSet() shouldBe
            setOf("Look at the marked row", "Look at the marked column", "Look at the marked block")
        texts.map { it.substringAfter(". ") }.toSet() shouldBe
            setOf(
                "One number has only one place left there.",
                "One cell there can take only one number.",
                "No number yet, but some notes can go.",
            )
    }

    @Test
    fun `the first stage names the unit for TalkBack`() {
        val places = examples().values.map { context.hintTextOf(HintPanel.Look(it.step), it.board, namesPlaces = true).text }

        places.count { Regex(" Row [1-9]\\.$").containsMatchIn(it) } shouldBe places.count { "marked row" in it }
        places.count { Regex(" Column [1-9]\\.$").containsMatchIn(it) } shouldBe places.count { "marked column" in it }
        places.count { Regex(" Block, rows [147] to [369], columns [147] to [369]\\.$").containsMatchIn(it) } shouldBe
            places.count { "marked block" in it }
    }

    @Test
    fun `the reason names the changed cells for TalkBack`() {
        val removal = context.hintTextOf(HintPanel.Why(POINTING.step), POINTING.noted(), namesPlaces = true).text
        val number = context.hintTextOf(HintPanel.Why(HIDDEN_SINGLE.step), HIDDEN_SINGLE.board, namesPlaces = true).text

        removal.endsWith("loses the 8. Row 4, column 9. Row 6, column 9.") shouldBe true
        number.endsWith("goes here. Row 2, column 3.") shouldBe true
    }

    @Test
    fun `the other panels name their cell for TalkBack`() {
        fun textOf(panel: HintPanel) = context.hintTextOf(panel, POINTING.board, namesPlaces = true).text

        textOf(HintPanel.WrongNumber(cell = 10)) shouldBe "One number is wrong. Delete it first. Row 2, column 2."
        textOf(HintPanel.NumberDone(cell = 33, digit = 8)) shouldBe "The 8 is in. Row 4, column 7."
        textOf(HintPanel.NotesDone(POINTING.step, searching = false)) shouldBe "These notes are gone. No number yet."
        textOf(HintPanel.Unexplained) shouldBe "I cannot explain this one. Shall I fill in a cell?"
    }

    @Test
    fun `a digit above nine is a letter`() {
        val board = Board.of(SudokuSize.SIXTEEN, List(256) { (4 * (it / 16 % 4) + it / 16 / 4 + it % 16) % 16 + 1 }, emptySet())

        context.hintTextOf(HintPanel.NumberDone(cell = 9, digit = 10), board, namesPlaces = false).text shouldBe "The A is in."
    }

    @Test
    fun `a single that filled cells alone do not prove points to what is already ruled out`() {
        val board = POINTING.board.withNotesRuledOut(POINTING.step)
        val hidden = board.hint()
        val coloring = examples().getValue("20a")
        val colored = coloring.board.withNotesRuledOut(coloring.step)
        val naked = colored.hint()

        hidden.places shouldBe Candidate(33, 8)
        why(hidden, board) shouldBe "In the other free cells, the 8 is blocked or already ruled out. So the 8 goes here."
        naked.places shouldBe Candidate(22, 6)
        why(naked, colored) shouldBe "This cell sees the other numbers, or they are already ruled out. Only the 6 is left."
    }

    @Test
    fun `a single that the filled cells prove says so`() {
        val naked = examples().getValue("3")

        why(HIDDEN_SINGLE.step, HIDDEN_SINGLE.board) shouldBe
            "Each marked 8 blocks other free cells. Only this one is left, so the 8 goes here."
        why(naked.step, naked.board) shouldBe "This cell sees every other number. Only the 4 is left."
    }

    @Test
    fun `the digits of a set and of a wing stand in the text`() {
        val examples = examples()
        val pair = examples.getValue("6")
        val wing = examples.getValue("14")

        why(pair.step, pair.noted()) shouldBe
            "Two cells hold only 3 and 5. They use up both numbers, so the other cells lose them."
        why(wing.step, wing.noted()).endsWith("What sees both filled cells loses the 8.") shouldBe true
    }

    @Test
    fun `a rectangle with helper cells does not say that an outlined note is right`() {
        val examples = examples()

        why(examples.getValue("23b").step, examples.getValue("23b").noted()) shouldBe
            "With only 4 and 6 in the four filled cells, this Sudoku has two solutions. " +
            "It has just one, so one of these cells takes an outlined number. " +
            "With the other outlined cells it uses up all outlined numbers, so the crossed-out ones go."
        listOf("23a", "23c", "23d", "24").forEach { number ->
            val example = examples.getValue(number)
            withClue(number) { ("so an outlined note is right" in why(example.step, example.noted())) shouldBe true }
        }
    }

    @Test
    fun `a color that meets itself is wrong as a whole`() {
        val examples = examples()

        why(examples.getValue("20a").step, examples.getValue("20a").noted()).endsWith("sees both groups, so it goes.") shouldBe true
        why(examples.getValue("20b").step, examples.getValue("20b").noted()).endsWith("so their whole group is wrong.") shouldBe true
    }

    @Test
    fun `notes that only earlier steps rule out get a sentence`() {
        val step = with(POINTING.step) { HintStep(technique, places, removes, pattern, candidates, usesEarlierNotes = true) }

        why(step, POINTING.noted()).endsWith("Earlier steps already ruled out some notes. They are missing here.") shouldBe true
    }

    @Test
    fun `missing notes get a sentence only where they show`() {
        why(POINTING.step, POINTING.board).endsWith("The pale notes are missing in your notes.") shouldBe true
        why(POINTING.step, POINTING.noted()).endsWith("loses the 8.") shouldBe true
    }

    @Test
    fun `the English name shows only where it differs`() {
        val german = contextIn("de")
        val xWing = examples().getValue("10")

        german.hintTextOf(HintPanel.Why(POINTING.step), POINTING.board, namesPlaces = false).englishTitle shouldBe "Pointing"
        german.hintTextOf(HintPanel.Why(xWing.step), xWing.board, namesPlaces = false).englishTitle.shouldBeNull()
        context.hintTextOf(HintPanel.Why(POINTING.step), POINTING.board, namesPlaces = false).englishTitle.shouldBeNull()
    }

    @Test
    fun `the board shows the marks of the stage`() {
        val board = POINTING.board

        HintPanel.Look(POINTING.step).renderOn(board)?.marks shouldBe marksOf(POINTING.step, HintStage.LOOK)
        (HintPanel.Why(POINTING.step) as HintPanel).renderOn(board)?.marks shouldBe marksOf(POINTING.step, HintStage.WHY)
        HintPanel.WrongNumber(cell = 5).renderOn(board)?.ringed shouldBe setOf(5)
        HintPanel.NumberDone(33, 8).renderOn(board)?.ringed shouldBe setOf(33)
        HintPanel.NotesDone(POINTING.step, searching = false).renderOn(board)?.ringed shouldBe setOf(35, 53)
        listOf(HintPanel.Unexplained, null).forEach { it.renderOn(board).shouldBeNull() }
    }

    @Test
    fun `a closed panel tells what it changed in the words of the cells`() {
        val board = POINTING.board
        val numberIn = board.with(33, Cell(8, value = 8, origin = CellOrigin.HINT))
        val notesGone = board.withNotesRuledOut(POINTING.step)
        val unchanged = listOf(HintPanel.Look(POINTING.step), HintPanel.Why(POINTING.step), HintPanel.Unexplained, null)

        context.hintResultOf(HintPanel.NumberDone(cell = 33, digit = 8), numberIn) shouldBe "Row 4, column 7, 8, hint"
        context.hintResultOf(HintPanel.NotesDone(POINTING.step, searching = false), notesGone) shouldBe
            "Row 4, column 9, empty, notes 3, 8 goes away. Row 6, column 9, empty, notes 2, 3, 6, 8 goes away"
        context.hintResultOf(HintPanel.WrongNumber(cell = 8), board) shouldBe "Row 1, column 9, empty"
        context.hintResultOf(HintPanel.WrongNumber(cell = 0), board).shouldBeNull()
        unchanged.forEach { context.hintResultOf(it, board).shouldBeNull() }
    }
}
