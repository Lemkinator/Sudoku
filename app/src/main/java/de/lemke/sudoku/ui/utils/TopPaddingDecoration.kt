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

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.appcompat.util.SeslRoundedCorner
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import androidx.appcompat.R as appcompatR

/** Paints the space above the first row in the color of the page, so that the list looks like a card that starts at its first row. */
class TopPaddingDecoration(context: Context) : RecyclerView.ItemDecoration() {
    private val pageColor = MaterialColors.getColor(context, appcompatR.attr.roundedCornerColor, Color.TRANSPARENT)
    private val paint = Paint().apply { color = pageColor }
    private val corners =
        SeslRoundedCorner(context).apply {
            roundedCorners = TOP_CORNERS
            setRoundedCornerColor(TOP_CORNERS, pageColor)
        }
    private val card = Rect()

    override fun onDrawOver(
        canvas: Canvas,
        parent: RecyclerView,
        state: RecyclerView.State,
    ) {
        val firstRow = (parent.findViewHolderForAdapterPosition(0) ?: return).itemView
        canvas.drawRect(0f, 0f, parent.width.toFloat(), firstRow.top.toFloat(), paint)
        card.set(firstRow.left, firstRow.top, firstRow.right, parent.height)
        corners.drawRoundedCorner(card, canvas)
    }

    private companion object {
        const val TOP_CORNERS = SeslRoundedCorner.ROUNDED_CORNER_TOP_LEFT or SeslRoundedCorner.ROUNDED_CORNER_TOP_RIGHT
    }
}
