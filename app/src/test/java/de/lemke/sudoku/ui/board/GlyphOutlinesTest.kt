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

package de.lemke.sudoku.ui.board

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TEXT_SIZE = 200f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlyphOutlinesTest {
    @Test
    fun `an outline fills the bounds of the drawn character around the middle of its box`() {
        val outlines = GlyphOutlines()

        for (typeface in listOf(Typeface.DEFAULT, Typeface.DEFAULT_BOLD)) {
            val paint = Paint().apply { textSize = TEXT_SIZE }
            paint.typeface = typeface
            val baseline = -(paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
            for (char in "123456789ABCDEFG") {
                val bounds = Rect().also { paint.getTextBounds(char.toString(), 0, 1, it) }
                val left = -paint.measureText(char.toString()) / 2
                val outline = outlines.of(char, typeface).map { it.scaledBy(TEXT_SIZE) }

                withClue("$char $typeface") {
                    outline.minOf { it.x } shouldBe (left + bounds.left plusOrMinus 2f)
                    outline.maxOf { it.x } shouldBe (left + bounds.right plusOrMinus 2f)
                    outline.minOf { it.y } shouldBe (baseline + bounds.top plusOrMinus 2f)
                    outline.maxOf { it.y } shouldBe (baseline + bounds.bottom plusOrMinus 2f)
                }
            }
        }
    }
}
