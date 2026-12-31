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

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.color.MaterialColors
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.DestroyActivitiesRule
import de.lemke.sudoku.R
import de.lemke.sudoku.track
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.appcompat.R as appcompatR
import de.lemke.commonutils.R as commonutilsR

private const val MIN_TEXT_CONTRAST = 4.5

@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccentColorTest {
    @get:Rule
    val destroyActivities = DestroyActivitiesRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `the accent and the icon background are teal`() {
        context.getColor(R.color.primary_color_themed) shouldBe 0xFF2F7F7A.toInt()
        context.getColor(R.color.primary_color) shouldBe 0xFF2F7F7A.toInt()
    }

    @Test
    @Config(qualifiers = "+night")
    fun `dark mode lightens the accent and keeps the icon background`() {
        context.getColor(R.color.primary_color_themed) shouldBe 0xFF7CC4BC.toInt()
        context.getColor(R.color.primary_color) shouldBe 0xFF2F7F7A.toInt()
    }

    @Test
    fun `text on the accent is readable`() = assertReadableTextOnAccent()

    @Test
    @Config(qualifiers = "+night")
    fun `text on the accent is readable in dark mode`() = assertReadableTextOnAccent()

    @Test
    fun `the splash icon has the color of the launcher icon`() = assertSplashIconColor()

    @Test
    @Config(qualifiers = "+night")
    fun `the splash icon has the color of the launcher icon in dark mode`() = assertSplashIconColor()

    private fun activity(): Activity {
        context.startColorOnPrimaryCheck()
        return Robolectric
            .buildActivity(AppCompatActivity::class.java)
            .setup()
            .track(destroyActivities)
            .get()
    }

    private fun assertReadableTextOnAccent() {
        val activity = activity()
        val accent = MaterialColors.getColor(activity, appcompatR.attr.colorPrimary, "no accent")
        val text = MaterialColors.getColor(activity, commonutilsR.attr.commonutilsColorOnPrimary, "no text color")

        accent shouldBe context.getColor(R.color.primary_color_themed)
        ColorUtils.calculateContrast(text, accent) shouldBeGreaterThanOrEqual MIN_TEXT_CONTRAST
    }

    private fun assertSplashIconColor() {
        listOf(R.drawable.ic_splash, R.drawable.ic_splash_animated).forEach { id ->
            val splash = checkNotNull(ContextCompat.getDrawable(context, id)).toBitmap(width = 216, height = 216)

            splash.getPixel(SQUIRCLE_X, SPLASH_CENTER) shouldBe 0xFF2F7F7A.toInt()
        }
    }

    private companion object {
        /** The squircle starts 27 of 108 units from the edge, and the foreground does not reach this far. */
        const val SQUIRCLE_X = 60
        const val SPLASH_CENTER = 108
    }
}
