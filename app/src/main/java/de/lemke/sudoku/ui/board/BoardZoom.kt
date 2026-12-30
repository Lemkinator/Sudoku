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

import de.lemke.sudoku.domain.model.SudokuSize

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 3f

val SudokuSize.isZoomable: Boolean get() = this == SudokuSize.SIXTEEN

/** Maps board coordinates to view coordinates: `view = board * scale + offset`. The board always covers its whole frame. */
data class BoardZoom(
    val scale: Float = MIN_SCALE,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
) {
    fun scaledBy(
        factor: Float,
        focusX: Float,
        focusY: Float,
        side: Float,
    ): BoardZoom {
        val scaled = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val applied = scaled / scale
        return BoardZoom(
            scale = scaled,
            offsetX = offsetInFrame(focusX - (focusX - offsetX) * applied, scaled, side),
            offsetY = offsetInFrame(focusY - (focusY - offsetY) * applied, scaled, side),
        )
    }

    fun pannedBy(
        dx: Float,
        dy: Float,
        side: Float,
    ): BoardZoom = copy(offsetX = offsetInFrame(offsetX + dx, scale, side), offsetY = offsetInFrame(offsetY + dy, scale, side))

    fun toView(box: Box): Box =
        Box(
            left = box.left * scale + offsetX,
            top = box.top * scale + offsetY,
            right = box.right * scale + offsetX,
            bottom = box.bottom * scale + offsetY,
        )

    fun toBoardX(x: Float): Float = (x - offsetX) / scale

    fun toBoardY(y: Float): Float = (y - offsetY) / scale

    private fun offsetInFrame(
        offset: Float,
        scale: Float,
        side: Float,
    ): Float = offset.coerceIn(side - side * scale, 0f)
}
