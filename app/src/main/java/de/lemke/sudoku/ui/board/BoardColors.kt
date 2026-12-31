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

import android.content.Context
import android.util.TypedValue
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.core.graphics.ColorUtils
import de.lemke.sudoku.R
import de.lemke.commonutils.R as commonutilsR
import dev.oneuiproject.oneui.design.R as designR

private const val HUE = 0
private const val CHROMA = 1
private const val TONE = 2
private const val HCT_SIZE = 3

private const val PALE_ALPHA = 115
private const val PALE_ACCENT_ALPHA = 191

class BoardColors(
    context: Context,
    @ColorInt accent: Int = context.getColor(R.color.primary_color_themed),
) {
    private val paletteAccent = accent.takeIf { it != context.getColor(R.color.primary_color_default) }

    @ColorInt val board = TypedValue().also { context.theme.resolveAttribute(android.R.attr.colorBackground, it, true) }.data

    @ColorInt val line = context.getColor(designR.color.oui_des_list_divider_color)

    @ColorInt val given = context.getAccentedColor(R.color.board_given)

    @ColorInt val player = context.getColor(commonutilsR.color.commonutils_primary_text_icon_color)

    @ColorInt val hint = context.getColor(R.color.board_hint)

    @ColorInt val errorDigit = context.getColor(R.color.board_error_digit)

    @ColorInt val ring = context.getAccentedColor(R.color.board_ring)

    @ColorInt val tint = context.getColor(R.color.board_tint)

    @ColorInt val peer = context.getAccentedColor(R.color.board_peer)

    @ColorInt val sameDigit = context.getAccentedColor(R.color.board_same_digit)

    @ColorInt val error = context.getColor(R.color.board_error)

    /** The text of a pale note, by the color it has otherwise. The two accents have less contrast to lose. */
    @ColorInt val palePlayer = ColorUtils.setAlphaComponent(player, PALE_ALPHA)

    @ColorInt val paleGiven = ColorUtils.setAlphaComponent(given, PALE_ACCENT_ALPHA)

    @ColorInt val paleOnSpot = ColorUtils.setAlphaComponent(board, PALE_ACCENT_ALPHA)

    @ColorInt
    private fun Context.getAccentedColor(
        @ColorRes res: Int,
    ): Int {
        val color = getColor(res)
        return if (paletteAccent == null) color else color.withHueOf(paletteAccent)
    }
}

/** The hue of [accent] at the tone of this color, so the contrast stays. A weaker chroma of either wins. */
@ColorInt
internal fun Int.withHueOf(
    @ColorInt accent: Int,
): Int {
    val own = FloatArray(HCT_SIZE).also { ColorUtils.colorToM3HCT(this, it) }
    val palette = FloatArray(HCT_SIZE).also { ColorUtils.colorToM3HCT(accent, it) }
    return ColorUtils.M3HCTToColor(palette[HUE], minOf(own[CHROMA], palette[CHROMA]), own[TONE])
}
