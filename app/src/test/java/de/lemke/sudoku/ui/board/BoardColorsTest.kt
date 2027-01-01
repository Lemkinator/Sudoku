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

import android.app.Application
import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.math.abs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val BLUE = 0xFF0381FE.toInt()
private const val PALE_BLUE = 0xFF94AAE4.toInt()
private const val GREEN = 0xFF2E7D32.toInt()
private const val GRAY = 0xFF808080.toInt()
private const val GRAY_SPREAD = 8

@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(sdk = [36])
class BoardColorsTest {
    // The application context does not carry the manifest theme that gives the board its background.
    private val context: Context =
        ApplicationProvider.getApplicationContext<Application>().let { ContextThemeWrapper(it, it.applicationInfo.theme) }

    private val lightTable =
        mapOf(
            "board" to 0xFFFCFCFF.toInt(),
            "line" to 0xFFE4E4E7.toInt(),
            "given" to 0xFF276864.toInt(),
            "player" to 0xFF010102.toInt(),
            "hint" to 0xFF55565E.toInt(),
            "errorDigit" to 0xFFFFFFFF.toInt(),
            "ring" to 0xFF2F7F7A.toInt(),
            "tint" to 0xFFEFEFF4.toInt(),
            "peer" to 0xFFE1ECEE.toInt(),
            "sameDigit" to 0xFFB8D4D4.toInt(),
            "error" to 0xFFC4281F.toInt(),
        )

    private val darkTable =
        mapOf(
            "board" to 0xFF17171A.toInt(),
            "line" to 0xFF3A3A3D.toInt(),
            "given" to 0xFF90CDC6.toInt(),
            "player" to 0xFFFCFCFF.toInt(),
            "hint" to 0xFFB1B2BA.toInt(),
            "errorDigit" to 0xFF010102.toInt(),
            "ring" to 0xFF7CC4BC.toInt(),
            "tint" to 0xFF242429.toInt(),
            "peer" to 0xFF242D2F.toInt(),
            "sameDigit" to 0xFF2C4745.toInt(),
            "error" to 0xFFFF6B61.toInt(),
        )

    private fun BoardColors.byName() =
        mapOf(
            "board" to board,
            "line" to line,
            "given" to given,
            "player" to player,
            "hint" to hint,
            "errorDigit" to errorDigit,
            "ring" to ring,
            "tint" to tint,
            "peer" to peer,
            "sameDigit" to sameDigit,
            "error" to error,
        )

    @Test
    fun `light mode uses the designed colors`() {
        val colors = BoardColors(context)

        colors.byName() shouldBe lightTable
        colors.shouldBeReadable()
    }

    @Test
    @Config(qualifiers = "+night")
    fun `dark mode uses the designed colors`() {
        val colors = BoardColors(context)

        colors.byName() shouldBe darkTable
        colors.shouldBeReadable()
    }

    @Test
    fun `a palette keeps the contrast and the colors that are not the accent`() = assertPalettes(lightTable)

    @Test
    @Config(qualifiers = "+night")
    fun `a palette keeps the contrast and the colors that are not the accent in dark mode`() = assertPalettes(darkTable)

    @Test
    fun `a palette accent gives its hue to the accented colors`() = assertAccentHue()

    @Test
    @Config(qualifiers = "+night")
    fun `a palette accent gives its hue to the accented colors in dark mode`() = assertAccentHue()

    @Test
    fun `a gray palette gives a gray board`() = assertGrayBoard()

    @Test
    @Config(qualifiers = "+night")
    fun `a gray palette gives a gray board in dark mode`() = assertGrayBoard()

    private fun assertAccentHue() {
        val colors = BoardColors(context, BLUE)
        val accentHue = hueOf(BLUE)

        listOf(colors.given, colors.sameDigit, colors.ring).forEach {
            abs(hueOf(it) - accentHue) shouldBeLessThanOrEqual 3f
        }
        abs(hueOf(colors.peer) - accentHue) shouldBeLessThanOrEqual 6f
    }

    private fun assertGrayBoard() {
        val colors = BoardColors(context, GRAY)

        listOf(colors.given, colors.peer, colors.sameDigit, colors.ring).forEach {
            val channels = listOf(Color.red(it), Color.green(it), Color.blue(it))
            channels.max() - channels.min() shouldBeLessThanOrEqual GRAY_SPREAD
        }
    }

    private fun hueOf(color: Int): Float = FloatArray(3).also { ColorUtils.colorToM3HCT(color, it) }[0]

    private fun assertPalettes(table: Map<String, Int>) {
        for (accent in listOf(BLUE, PALE_BLUE, GREEN, GRAY)) {
            withClue("accent #${Integer.toHexString(accent)}") {
                val colors = BoardColors(context, accent)
                colors.shouldBeReadable()
                colors.byName().filterKeys { it in listOf("error", "hint", "tint", "player") } shouldBe
                    table.filterKeys { it in listOf("error", "hint", "tint", "player") }
                colors.given shouldNotBe table.getValue("given")
            }
        }
    }

    private fun BoardColors.shouldBeReadable() {
        contrast(given, board) shouldBeGreaterThanOrEqual 4.5
        contrast(given, tint) shouldBeGreaterThanOrEqual 4.5
        contrast(given, peer) shouldBeGreaterThanOrEqual 4.5
        contrast(given, sameDigit) shouldBeGreaterThanOrEqual 4.1
        listOf(board, tint, peer, sameDigit).forEach { contrast(hint, it) shouldBeGreaterThanOrEqual 4.5 }
        contrast(errorDigit, error) shouldBeGreaterThanOrEqual 4.5
        listOf(board, tint, peer).forEach { ground ->
            listOf(ring, player, palePlayer, paleGiven).forEach { contrast(it, ground) shouldBeGreaterThanOrEqual 3.0 }
        }
        // Dark, no color has 3.0 on both the red cell and the black board.
        contrast(player, error) shouldBeGreaterThanOrEqual 2.6
        contrast(board, ring) shouldBeGreaterThanOrEqual 4.5
        contrast(paleOnSpot, ring) shouldBeGreaterThanOrEqual 3.0
    }

    private fun contrast(
        foreground: Int,
        background: Int,
    ): Double = ColorUtils.calculateContrast(foreground, background)
}
