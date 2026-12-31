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
import android.view.ContextThemeWrapper
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.UNSPECIFIED
import android.view.View.MeasureSpec.makeMeasureSpec
import androidx.core.view.isVisible
import androidx.test.core.app.ApplicationProvider
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ControlGridTest {
    private val context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext<Application>(), androidx.appcompat.R.style.Theme_AppCompat_Light)

    private fun grid(orientation: String? = null): ControlGrid {
        val attributes = Robolectric.buildAttributeSet()
        orientation?.let { attributes.addAttribute(android.R.attr.orientation, it) }
        val grid = ControlGrid(context, attributes.build())
        listOf("Delete", "Hint", "Note", "Fill notes").forEach { label ->
            grid.addView(
                StackedIconButton(context).apply {
                    text = label
                    minWidth = 0
                    minimumWidth = 0
                },
            )
        }
        return grid
    }

    private fun ControlGrid.layOut(
        width: Int,
        height: Int,
    ) {
        val widthSpec = makeMeasureSpec(width, if (width == 0) UNSPECIFIED else EXACTLY)
        measure(widthSpec, makeMeasureSpec(height, if (height == 0) UNSPECIFIED else EXACTLY))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private val ControlGrid.buttons get() = List(childCount) { getChildAt(it) as StackedIconButton }

    private val ControlGrid.columnStarts get() = buttons.filter { it.isVisible }.map(View::getLeft)

    private val ControlGrid.rowStarts get() = buttons.filter { it.isVisible }.map(View::getTop)

    @Test
    fun `buttons whose labels fit share one row equally`() {
        val grid = grid()

        grid.layOut(width = 800, height = 0)

        grid.columnStarts shouldBe listOf(1, 201, 401, 601)
        grid.rowStarts shouldBe listOf(1, 1, 1, 1)
        grid.buttons.map(View::getWidth) shouldBe listOf(198, 198, 198, 198)
        grid.height shouldBe grid.buttons[0].height + 2
    }

    @Test
    fun `a label that does not fit its share moves the buttons into two rows`() {
        val grid = grid()
        val widest = grid.buttons.maxOf { it.minimumLabelWidth }

        grid.layOut(width = widest * 4, height = 0)

        val share = widest * 2
        val secondRow = maxOf(grid.buttons[0].height, grid.buttons[1].height) + 2
        grid.columnStarts shouldBe listOf(1, share + 1, 1, share + 1)
        grid.rowStarts shouldBe listOf(1, 1, secondRow + 1, secondRow + 1)
    }

    @Test
    fun `a hidden button leaves its share to the others and a lone button fills its row`() {
        val grid = grid()
        grid.buttons[1].isVisible = false

        grid.layOut(width = 600, height = 0)
        grid.columnStarts shouldBe listOf(1, 201, 401)

        val narrow = grid.buttons.maxOf { it.minimumLabelWidth } * 2 + 4
        grid.layOut(width = narrow, height = 0)
        grid.columnStarts shouldBe listOf(1, narrow / 2 + 1, 1)
        grid.buttons[3].width shouldBe narrow - 2
    }

    @Test
    fun `a right to left row starts at the right edge`() {
        val grid = grid()
        grid.layoutDirection = View.LAYOUT_DIRECTION_RTL

        grid.layOut(width = 800, height = 0)

        grid.columnStarts shouldBe listOf(601, 401, 201, 1)
    }

    @Test
    fun `a vertical grid shares its height equally in one column as wide as the widest label`() {
        val grid = grid("vertical")

        grid.layOut(width = 0, height = 800)

        grid.columnStarts shouldBe listOf(1, 1, 1, 1)
        grid.rowStarts shouldBe listOf(1, 201, 401, 601)
        grid.buttons.map(View::getHeight) shouldBe listOf(198, 198, 198, 198)
        grid.buttons.map { it.layout.lineCount } shouldBe listOf(1, 1, 1, 1)
        grid.width shouldBe grid.buttons[3].width + 2
    }

    @Test
    fun `a vertical grid too low for one column uses two`() {
        val grid = grid("vertical")
        val columnWidth = grid.buttons.maxOf { it.minimumLabelWidth } + 2

        grid.layOut(width = 0, height = 100)

        grid.columnStarts shouldBe listOf(1, 1, columnWidth + 1, columnWidth + 1)
        grid.rowStarts shouldBe listOf(1, 51, 1, 51)
        grid.width shouldBe 2 * columnWidth
    }
}
