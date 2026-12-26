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

package de.lemke.sudoku.ui

import android.content.Context
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import dev.oneuiproject.oneui.design.R as designR

private const val MIN_TEXT_CONTRAST = 4.5

@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(sdk = [36])
class AccentColorTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `the accent and the icon background are terracotta`() {
        context.getColor(R.color.primary_color_themed) shouldBe 0xFFBF5B36.toInt()
        context.getColor(R.color.primary_color) shouldBe 0xFFBF5B36.toInt()
    }

    @Test
    @Config(qualifiers = "+night")
    fun `dark mode lightens the accent and keeps the icon background`() {
        context.getColor(R.color.primary_color_themed) shouldBe 0xFFE58A63.toInt()
        context.getColor(R.color.primary_color) shouldBe 0xFFBF5B36.toInt()
    }

    @Test
    fun `text on the accent is readable`() = assertReadableTextOnAccent()

    @Test
    @Config(qualifiers = "+night")
    fun `text on the accent is readable in dark mode`() = assertReadableTextOnAccent()

    @Test
    fun `the library's colored buttons take the text color of the accent`() {
        context.getColor(designR.color.oui_des_btn_contained_primary_text) shouldBe 0xFF010102.toInt()
    }

    private fun assertReadableTextOnAccent() {
        val contrast =
            ColorUtils.calculateContrast(context.getColor(R.color.on_primary_color), context.getColor(R.color.primary_color_themed))
        contrast shouldBeGreaterThanOrEqual MIN_TEXT_CONTRAST
    }
}
