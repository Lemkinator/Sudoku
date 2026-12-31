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

package de.lemke.sudoku.ui.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import de.lemke.commonutils.awaitMainLooperUntil
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem
import de.lemke.sudoku.domain.model.SudokuListItem.SeparatorItem
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.utils.SudokuListAdapter.Mode
import dev.oneuiproject.oneui.widget.Separator
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.LocalDateTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val SIZE = SudokuSize.FOUR

private fun solutionFor(index: Int): Int {
    val row = index / SIZE.value
    val col = index % SIZE.value
    return (SIZE.boxColumns * (row % SIZE.boxRows) + row / SIZE.boxRows + col) % SIZE.value + 1
}

private fun sudokuFixture(
    mode: GameMode = GameMode.Normal,
    errorsMade: Int = 0,
    hintsUsed: Int = 0,
    completed: Boolean = false,
    created: LocalDateTime = LocalDateTime.of(2024, 3, 15, 10, 30),
): Sudoku =
    Sudoku(
        info =
            GameInfo(
                id = SudokuId.generate(),
                size = SIZE,
                difficulty = Difficulty.EASY,
                mode = mode,
                created = created,
                updated = created,
                errorsMade = errorsMade,
                hintsUsed = hintsUsed,
            ),
        board =
            Board(
                SIZE,
                List(SIZE.cellCount) { index ->
                    val solution = solutionFor(index)
                    if (completed) Cell(solution, solution, CellOrigin.GIVEN) else Cell(solution)
                },
            ),
    )

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SudokuListAdapterTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var context: AppCompatActivity

    @Before
    fun setUp() {
        context = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
    }

    private fun buildAdapter(
        mode: Mode = Mode.NORMAL,
        normalErrorLimit: Int = 0,
    ) = SudokuListAdapter(context, normalErrorLimit = normalErrorLimit, mode = mode)

    private fun expectedSmallText(
        sudoku: Sudoku,
        errorLimit: Int,
        mode: Mode,
    ): String =
        buildString {
            append(context.getString(R.string.current_time, sudoku.info.timeString))
            if (!sudoku.completed) {
                append(" | ").append(context.getString(R.string.current_progress, sudoku.progress))
            }
            append(" | ").append(
                if (errorLimit == 0) {
                    context.getString(R.string.current_errors, sudoku.info.errorsMade)
                } else {
                    context.getString(R.string.current_errors_with_limit, sudoku.info.errorsMade, errorLimit)
                },
            )
            if (mode == Mode.NORMAL) {
                append(" | ").append(context.getString(R.string.current_hints, sudoku.info.hintsUsed))
            }
        }

    // Under Robolectric, separately inflated VectorDrawables never compare equal, so compare rendered pixels.
    private fun Drawable.toComparableBitmap(): Bitmap {
        val width = intrinsicWidth.coerceAtLeast(1)
        val height = intrinsicHeight.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        setBounds(0, 0, width, height)
        draw(Canvas(bitmap))
        return bitmap
    }

    private fun referenceIconBitmap(resId: Int): Bitmap {
        val referenceHolder =
            LayoutInflater
                .from(context)
                .inflate(R.layout.sudoku_list_item, FrameLayout(context), false)
        val referenceImageView = referenceHolder.findViewById<ImageView>(R.id.item_icon)
        referenceImageView.setImageDrawable(ContextCompat.getDrawable(context, resId))
        return referenceImageView.drawable.shouldNotBeNull().toComparableBitmap()
    }

    private fun assertIcon(
        holder: SudokuListAdapter.ViewHolder,
        expectedResId: Int,
        expectedDescription: String,
    ) {
        val imageView = holder.itemView.findViewById<ImageView>(R.id.item_icon)
        val actual = imageView.drawable.shouldNotBeNull().toComparableBitmap()
        actual.sameAs(referenceIconBitmap(expectedResId)).shouldBeTrue()
        imageView.contentDescription shouldBe expectedDescription
    }

    private fun smallText(holder: SudokuListAdapter.ViewHolder): String =
        holder.itemView
            .findViewById<TextView>(R.id.item_text_small)
            .text
            .toString()

    @Test
    fun `getItemViewType distinguishes sudoku items from separators`() {
        val sudokuItem = SudokuItem(sudokuFixture().summary(), "A")
        val separatorItem = SeparatorItem("Sep")
        val adapter = buildAdapter()
        adapter.submitList(listOf(sudokuItem, separatorItem))

        adapter.getItemViewType(0) shouldBe SudokuItem.VIEW_TYPE
        adapter.getItemViewType(1) shouldBe SeparatorItem.VIEW_TYPE
    }

    @Test
    fun `getItemId and getItemCount reflect the submitted list`() {
        val sudokuItem = SudokuItem(sudokuFixture().summary(), "A")
        val separatorItem = SeparatorItem("Sep")
        val adapter = buildAdapter()
        adapter.submitList(listOf(sudokuItem, separatorItem))

        adapter.getItemId(0) shouldBe sudokuItem.stableId
        adapter.getItemId(1) shouldBe separatorItem.stableId
        adapter.itemCount shouldBe 2
    }

    @Test
    fun `revealPositionOf returns the separator heading a sudoku, else the sudoku row, and NO_POSITION when absent`() {
        val headingSudoku = sudokuFixture()
        val secondSudoku = sudokuFixture()
        val olderSudoku = sudokuFixture()
        val adapter = buildAdapter()
        adapter.submitList(
            listOf(
                SeparatorItem("16.01.26"),
                SudokuItem(headingSudoku.summary(), "16.01.26"),
                SudokuItem(secondSudoku.summary(), "16.01.26"),
                SeparatorItem("15.01.26"),
                SudokuItem(olderSudoku.summary(), "15.01.26"),
            ),
        )

        adapter.revealPositionOf(headingSudoku.info.id) shouldBe 0
        adapter.revealPositionOf(secondSudoku.info.id) shouldBe 2
        adapter.revealPositionOf(olderSudoku.info.id) shouldBe 3
        adapter.revealPositionOf(SudokuId("absent")) shouldBe RecyclerView.NO_POSITION
    }

    @Test
    fun `revealPositionOf returns row 0 for a sudoku in the first row`() {
        val sudoku = sudokuFixture()
        val adapter = buildAdapter()
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "16.01.26"), SeparatorItem("15.01.26")))

        adapter.revealPositionOf(sudoku.info.id) shouldBe 0
    }

    @Test
    fun `onCreateViewHolder for a sudoku item view type builds a non-separator holder`() {
        val holder = buildAdapter().onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        holder.shouldBeInstanceOf<SudokuListAdapter.SudokuViewHolder>().selectableLayout.id shouldBe R.id.item_selectable_layout
    }

    @Test
    fun `onCreateViewHolder for a separator view type builds a separator holder`() {
        val holder = buildAdapter().onCreateViewHolder(FrameLayout(context), SeparatorItem.VIEW_TYPE)

        holder.shouldBeInstanceOf<SudokuListAdapter.SeparatorViewHolder>()
        (holder.itemView is Separator) shouldBe true
        val layoutParams = holder.itemView.layoutParams as ViewGroup.MarginLayoutParams
        layoutParams.width shouldBe ViewGroup.LayoutParams.MATCH_PARENT
        layoutParams.height shouldBe ViewGroup.LayoutParams.WRAP_CONTENT
    }

    @Test
    fun `onCreateViewHolder throws for an unknown view type`() {
        shouldThrow<IllegalArgumentException> {
            buildAdapter().onCreateViewHolder(FrameLayout(context), 999)
        }
    }

    @Test
    fun `onBindViewHolder shows the separator's index text`() {
        val separatorItem = SeparatorItem("Sep")
        val adapter = buildAdapter()
        adapter.submitList(listOf(separatorItem))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SeparatorItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)

        holder.textView.text shouldBe "Sep"
    }

    @Test
    fun `onBindViewHolder in NORMAL mode with no error limit shows size, difficulty and hints`() {
        val sudoku = sudokuFixture(hintsUsed = 2)
        val adapter = buildAdapter(mode = Mode.NORMAL, normalErrorLimit = 0)
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)

        holder.textView.text shouldBe "4×4 | Easy"
        smallText(holder) shouldBe expectedSmallText(sudoku, errorLimit = 0, mode = Mode.NORMAL)
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_time_outline, "In progress")
    }

    @Test
    fun `onBindViewHolder with an error limit not yet reached keeps the time icon`() {
        val sudoku = sudokuFixture(errorsMade = 1)
        val adapter = buildAdapter(mode = Mode.NORMAL, normalErrorLimit = 3)
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)

        smallText(holder) shouldBe expectedSmallText(sudoku, errorLimit = 3, mode = Mode.NORMAL)
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_time_outline, "In progress")
    }

    @Test
    fun `onBindViewHolder in LEVEL mode with the error limit reached shows the level and error icon`() {
        val sudoku = sudokuFixture(mode = GameMode.Level(5), errorsMade = 3)
        val adapter = buildAdapter(mode = Mode.LEVEL)
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)

        holder.textView.text shouldBe "Level 5"
        smallText(holder) shouldBe expectedSmallText(sudoku, errorLimit = 3, mode = Mode.LEVEL)
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_error, "Error limit reached")
    }

    @Test
    fun `onBindViewHolder allows five errors in a 16x16 level`() {
        val level = testSudoku(size = SudokuSize.SIXTEEN, mode = GameMode.Level(5))
        val adapter = buildAdapter(mode = Mode.LEVEL)
        adapter.submitList(listOf(4, 5).map { SudokuItem(level.copy(info = level.info.copy(errorsMade = it)).summary(), "A") })
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)
        smallText(holder) shouldBe "00:00 | 0% | Errors: 4/5"
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_time_outline, "In progress")

        adapter.onBindViewHolder(holder, 1)
        smallText(holder) shouldBe "00:00 | 0% | Errors: 5/5"
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_error, "Error limit reached")
    }

    @Test
    fun `onBindViewHolder shows a sudoku won with more errors than the limit as completed`() {
        val sudoku = sudokuFixture(errorsMade = 4, completed = true)
        val adapter = buildAdapter(mode = Mode.NORMAL, normalErrorLimit = 3)
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)

        smallText(holder) shouldBe "00:00 | Errors: 4/3 | Hints: 0"
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_crown_outline, "Completed")
    }

    @Test
    fun `onBindViewHolder in DAILY mode for a completed sudoku shows the date and crown icon`() {
        val created = LocalDateTime.of(2024, 3, 15, 10, 30)
        val sudoku = sudokuFixture(mode = GameMode.Daily(created.toLocalDate()), completed = true, created = created)
        val adapter = buildAdapter(mode = Mode.DAILY)
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0)

        holder.textView.text shouldBe "Friday, March 15, 2024"
        smallText(holder) shouldBe expectedSmallText(sudoku, errorLimit = 3, mode = Mode.DAILY)
        assertIcon(holder, dev.oneuiproject.oneui.R.drawable.ic_oui_crown_outline, "Completed")
    }

    @Test
    fun `onBindViewHolder with empty payloads delegates to the plain bind`() {
        val sudoku = sudokuFixture()
        val adapter = buildAdapter()
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE)

        adapter.onBindViewHolder(holder, 0, mutableListOf())

        holder.textView.text shouldBe "4×4 | Easy"
    }

    @Test
    fun `onBindViewHolder with a selection mode payload updates action mode without rebinding content`() {
        val sudoku = sudokuFixture()
        val adapter = buildAdapter()
        adapter.submitList(listOf(SudokuItem(sudoku.summary(), "A")))
        // MultiSelectorDelegate's lateinit `adapter` is set only by configureWith().
        adapter.configureWith(layoutRecyclerViewWith(adapter))
        val holder =
            adapter.onCreateViewHolder(FrameLayout(context), SudokuItem.VIEW_TYPE).shouldBeInstanceOf<SudokuListAdapter.SudokuViewHolder>()
        holder.textView.text = "sentinel"
        adapter.toggleActionMode(true)

        adapter.onBindViewHolder(holder, 0, mutableListOf(SudokuListAdapter.SelectionModePayload))

        holder.textView.text shouldBe "sentinel"
        holder.selectableLayout.isSelectionMode shouldBe true
    }

    @Test
    fun `submitList rebinds a row whose sudoku keeps its id but changes stats`() {
        val idA = SudokuId.generate()
        val created = LocalDateTime.of(2024, 3, 15, 10, 30)
        val separator = SeparatorItem("Sep")
        val adapter = buildAdapter()
        val recyclerView = layoutRecyclerViewWith(adapter)

        adapter.submitList(listOf(SudokuItem(listSudoku(idA, GameMode.Normal, 0, 0, 0, created).summary(), "A"), separator))
        recyclerView.awaitSmallText(0, "00:00 | 0% | Errors: 0 | Hints: 0") shouldBe "00:00 | 0% | Errors: 0 | Hints: 0"

        adapter.submitList(listOf(SudokuItem(listSudoku(idA, GameMode.Normal, 16, 2, 75, created).summary(), "A"), separator))
        recyclerView.awaitSmallText(0, "01:15 | Errors: 2 | Hints: 0") shouldBe "01:15 | Errors: 2 | Hints: 0"

        adapter.submitList(listOf(SudokuItem(listSudoku(SudokuId.generate(), GameMode.Normal, 4, 1, 30, created).summary(), "B")))
        recyclerView.awaitSmallText(0, "00:30 | 25% | Errors: 1 | Hints: 0") shouldBe "00:30 | 25% | Errors: 1 | Hints: 0"
        adapter.itemCount shouldBe 1
    }

    private fun diffEvents(
        old: List<SudokuListItem>,
        new: List<SudokuListItem>,
    ): List<String> {
        val adapter = buildAdapter()
        var committed = false
        adapter.submitList(old) { committed = true }
        awaitMainLooperUntil { committed }
        val events = mutableListOf<String>()
        adapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {
                override fun onItemRangeChanged(
                    positionStart: Int,
                    itemCount: Int,
                ) {
                    events += "changed $positionStart $itemCount"
                }

                override fun onItemRangeChanged(
                    positionStart: Int,
                    itemCount: Int,
                    payload: Any?,
                ) {
                    events += "changed $positionStart $itemCount"
                }

                override fun onItemRangeInserted(
                    positionStart: Int,
                    itemCount: Int,
                ) {
                    events += "inserted $positionStart $itemCount"
                }

                override fun onItemRangeRemoved(
                    positionStart: Int,
                    itemCount: Int,
                ) {
                    events += "removed $positionStart $itemCount"
                }

                override fun onItemRangeMoved(
                    fromPosition: Int,
                    toPosition: Int,
                    itemCount: Int,
                ) {
                    events += "moved $fromPosition $toPosition"
                }
            },
        )
        committed = false
        adapter.submitList(new) { committed = true }
        awaitMainLooperUntil { committed }
        return events
    }

    @Test
    fun `submitList reports nothing for an equal separator`() {
        diffEvents(listOf(SeparatorItem("A")), listOf(SeparatorItem("A"))) shouldBe emptyList()
    }

    @Test
    fun `submitList changes a separator whose stable id is kept but whose text differs`() {
        "Aa".hashCode() shouldBe "BB".hashCode()

        diffEvents(listOf(SeparatorItem("Aa")), listOf(SeparatorItem("BB"))) shouldBe listOf("changed 0 1")
    }

    @Test
    fun `submitList replaces a separator with another stable id`() {
        diffEvents(listOf(SeparatorItem("A")), listOf(SeparatorItem("B"))) shouldContainExactlyInAnyOrder
            listOf("removed 0 1", "inserted 0 1")
    }

    @Test
    fun `submitList replaces a sudoku item with a separator and back`() {
        val sudokuItem = SudokuItem(sudokuFixture().summary(), "A")
        val separator = SeparatorItem("A")

        diffEvents(listOf(sudokuItem), listOf(separator)) shouldContainExactlyInAnyOrder listOf("removed 0 1", "inserted 0 1")
        diffEvents(listOf(separator), listOf(sudokuItem)) shouldContainExactlyInAnyOrder listOf("removed 0 1", "inserted 0 1")
    }

    private fun layoutRecyclerViewWith(adapter: SudokuListAdapter): RecyclerView {
        val recyclerView =
            RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                this.adapter = adapter
            }
        context.setContentView(recyclerView)
        idleMainLooper()
        recyclerView.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
        )
        recyclerView.layout(0, 0, 1080, 1920)
        idleMainLooper()
        return recyclerView
    }

    @Test
    fun `the click listener wired in onCreateViewHolder reports the bound position`() {
        val sudoku = sudokuFixture()
        val item = SudokuItem(sudoku.summary(), "A")
        val adapter = buildAdapter()
        adapter.submitList(listOf(item))
        var clicked: Pair<Int, SudokuListItem>? = null
        adapter.onClickItem = { position, listItem, _ -> clicked = position to listItem }

        val recyclerView = layoutRecyclerViewWith(adapter)
        val holder = recyclerView.findViewHolderForAdapterPosition(0).shouldNotBeNull()
        holder.itemView.performClick()

        clicked shouldBe (0 to item)
    }

    @Test
    fun `a click without an onClickItem callback does not throw`() {
        val adapter = buildAdapter()
        adapter.submitList(listOf(SudokuItem(sudokuFixture().summary(), "A")))

        val recyclerView = layoutRecyclerViewWith(adapter)
        val holder = recyclerView.findViewHolderForAdapterPosition(0).shouldNotBeNull()

        shouldNotThrowAny { holder.itemView.performClick() }
    }

    @Test
    fun `the long-click listener wired in onCreateViewHolder hands the row to onLongClickItem and consumes the event`() {
        val sudoku = sudokuFixture()
        val item = SudokuItem(sudoku.summary(), "A")
        val adapter = buildAdapter()
        adapter.submitList(listOf(item))
        var longClicked: View? = null
        adapter.onLongClickItem = { longClicked = it }

        val recyclerView = layoutRecyclerViewWith(adapter)
        val holder = recyclerView.findViewHolderForAdapterPosition(0).shouldNotBeNull()
        holder.itemView.performLongClick().shouldBeTrue()

        longClicked shouldBe holder.itemView
    }

    @Test
    fun `a long click on a row without a long-click listener is consumed`() {
        val adapter = buildAdapter()
        adapter.submitList(listOf(SudokuItem(sudokuFixture().summary(), "A")))

        val recyclerView = layoutRecyclerViewWith(adapter)
        val holder = recyclerView.findViewHolderForAdapterPosition(0).shouldNotBeNull()

        holder.itemView.performLongClick().shouldBeTrue()
    }

    @Test
    fun `a selection mode payload on a separator holder is a no-op instead of crashing`() {
        val separatorItem = SeparatorItem("Sep")
        val adapter = buildAdapter()
        adapter.submitList(listOf(separatorItem))
        // MultiSelectorDelegate's lateinit `adapter` is set only by configureWith().
        adapter.configureWith(layoutRecyclerViewWith(adapter))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), SeparatorItem.VIEW_TYPE)
        holder.textView.text = "sentinel"
        adapter.toggleActionMode(true)

        adapter.onBindViewHolder(holder, 0, mutableListOf(SudokuListAdapter.SelectionModePayload))

        holder.textView.text shouldBe "sentinel"
    }
}
