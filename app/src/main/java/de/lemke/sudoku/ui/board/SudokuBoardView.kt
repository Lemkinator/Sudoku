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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.graphics.record
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import androidx.core.view.ViewCompat
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.toSudokuDigitChar
import kotlin.math.min

private const val HALF = 0.5f
private const val NO_CELL = -1
private const val MAX_ALPHA = 255

private val CellOrigin.typeface: Typeface get() = if (this == CellOrigin.HINT) Typeface.DEFAULT else Typeface.DEFAULT_BOLD

class SudokuBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private class RunningAnimation(
        val style: CellAnimation,
        val stepOfCell: IntArray,
        val animator: ValueAnimator,
    )

    private class NoteLayout(
        val chars: CharArray,
        val digits: IntArray,
        val marks: List<NoteMark>,
        val grid: NoteGrid,
    )

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint().apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fontMetrics = Paint.FontMetrics()
    private val boardPath = Path()
    private val innerBoardPath = Path()
    private val ringPath = Path()
    private val borderRect = RectF()
    private val cellRect = RectF()
    private val valueChar = CharArray(1)
    private val animations = mutableListOf<RunningAnimation>()
    private val animationInterpolator = AccelerateDecelerateInterpolator()
    private var cellPeaks = FloatArray(0)
    private var valueSizes = FloatArray(0)
    private var valueBoxes: List<Box> = emptyList()
    private var noteLayouts: Array<NoteLayout?> = emptyArray()
    private var restingCells: Picture? = null

    private val colors = BoardColors(context)
    private val markPainter = MarkPainter(colors)
    private val glyphOutlines = GlyphOutlines()

    private val toneColors: Map<CellTone, Int> =
        mapOf(
            CellTone.BOX_TINT to colors.tint,
            CellTone.PEER to colors.peer,
            CellTone.SAME_DIGIT to colors.sameDigit,
            CellTone.SELECTED to colors.board,
            CellTone.ERROR to colors.error,
        )

    private val gestureDetector =
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    val onClick = onCellClick ?: return true
                    cellAt(e.x, e.y)?.let { index ->
                        performClick()
                        onClick(index)
                    }
                    return true
                }

                override fun onLongPress(e: MotionEvent) {
                    val onLongClick = onCellLongClick ?: return
                    cellAt(e.x, e.y)?.let { index ->
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onLongClick(index)
                    }
                }

                override fun onScroll(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    distanceX: Float,
                    distanceY: Float,
                ): Boolean {
                    if (!scaleGestureDetector.isInProgress) changeZoom { side -> pannedBy(-distanceX, -distanceY, side) }
                    return true
                }
            },
        ).apply {
            // The simple listener is a double tap listener too, and a detected double tap swallows the second tap.
            setOnDoubleTapListener(null)
        }

    private val scaleGestureDetector: ScaleGestureDetector =
        ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                private var focusX = 0f
                private var focusY = 0f

                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    focusX = detector.focusX
                    focusY = detector.focusY
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    changeZoom { side ->
                        copy(offsetX = offsetX + detector.focusX - focusX, offsetY = offsetY + detector.focusY - focusY)
                            .scaledBy(detector.scaleFactor, detector.focusX, detector.focusY, side)
                    }
                    focusX = detector.focusX
                    focusY = detector.focusY
                    return true
                }
            },
        ).apply {
            isQuickScaleEnabled = false
            isStylusScaleEnabled = false
        }

    private val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)

    private val touchExplorationListener = TouchExplorationStateChangeListener { enabled -> if (enabled) resetZoom() }

    var onCellClick: ((Int) -> Unit)? = null
        set(value) {
            field = value
            isFocusable = !isPassive
            accessibilityHelper.invalidateRoot()
        }

    var onCellLongClick: ((Int) -> Unit)? = null
        set(value) {
            field = value
            isFocusable = !isPassive
            accessibilityHelper.invalidateRoot()
        }

    /** Whether the board only shows a position: nobody listens to its cells. */
    internal val isPassive: Boolean get() = onCellClick == null && onCellLongClick == null

    var render: BoardRender? = null
        set(value) {
            val previous = field
            if (value == previous) return
            field = value
            if (previous == null || value == null || previous.board.size != value.board.size) rebuildGeometry()
            val marksChanged = previous?.marks != value?.marks
            if (marksChanged || previous?.board != value?.board) rebuildCellLayouts()
            if (previous?.ringed != value?.ringed) rebuildRing()
            restingCells = null
            invalidate()
            accessibilityHelper.onRenderChanged(previous, value)
        }

    internal var zoom = BoardZoom()
        private set(value) {
            if (value == field) return
            field = value
            invalidate()
            accessibilityHelper.invalidateRoot()
        }

    val isAnimating: Boolean get() = animations.isNotEmpty()

    internal var geometry: BoardGeometry? = null
        private set

    private val accessibilityHelper = BoardAccessibilityHelper(this)

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibilityHelper)
        isFocusable = !isPassive
        clipToOutline = true
        outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(
                    view: View,
                    outline: Outline,
                ) {
                    outline.setRoundRect(0, 0, view.width, view.height, geometry?.cornerRadius ?: 0f)
                }
            }
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val limits =
            listOf(widthMeasureSpec, heightMeasureSpec)
                .filter { MeasureSpec.getMode(it) != MeasureSpec.UNSPECIFIED }
                .map(MeasureSpec::getSize)
        val side = limits.minOrNull() ?: 0
        setMeasuredDimension(side, side)
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildGeometry()
        rebuildCellLayouts()
        restingCells = null
        invalidateOutline()
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibilityHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        accessibilityManager.addTouchExplorationStateChangeListener(touchExplorationListener)
    }

    override fun onDetachedFromWindow() {
        accessibilityManager.removeTouchExplorationStateChangeListener(touchExplorationListener)
        animations.toList().forEach { it.animator.cancel() }
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val size = geometry?.size
        // The scale detector comes second, so the movement that starts a pinch still pans.
        val handled = gestureDetector.onTouchEvent(event)
        if (size != null && size.isZoomable && !accessibilityManager.isTouchExplorationEnabled) scaleGestureDetector.onTouchEvent(event)
        return handled || super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val render = render ?: return
        val geometry = geometry ?: return
        val metrics = geometry.metrics
        canvas.withClip(boardPath) {
            fillPaint.color = colors.board
            drawPath(boardPath, fillPaint)
            withTranslation(zoom.offsetX, zoom.offsetY) {
                scale(zoom.scale, zoom.scale)
                if (isAnimating) drawCells(this, geometry, render) else drawPicture(restingCells ?: recordCells(geometry, render))
            }
        }
        borderPaint.color = colors.line
        borderPaint.strokeWidth = metrics.border
        val borderRadius = geometry.cornerRadius - metrics.border * HALF
        canvas.drawRoundRect(borderRect, borderRadius, borderRadius, borderPaint)
    }

    fun resetZoom() {
        zoom = BoardZoom()
    }

    fun animateCells(
        steps: List<List<Int>>,
        style: CellAnimation,
        onEnd: () -> Unit = {},
    ) {
        val board = (render ?: return).board
        if (steps.isEmpty()) {
            onEnd()
            return
        }
        val stepOfCell = IntArray(board.size.cellCount) { NO_CELL }
        steps.forEachIndexed { step, cells -> cells.forEach { stepOfCell[it] = step } }
        val animator = ValueAnimator.ofFloat(0f, style.totalMillis(steps.size, board.size).toFloat())
        animator.duration = style.totalMillis(steps.size, board.size)
        val running = RunningAnimation(style, stepOfCell, animator)
        animations += running
        animator.addUpdateListener { updatePeaks() }
        animator.addListener(
            object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    animations -= running
                    updatePeaks()
                    if (!cancelled) onEnd()
                }
            },
        )
        animator.start()
    }

    private fun changeZoom(change: BoardZoom.(side: Float) -> BoardZoom) {
        val geometry = geometry ?: return
        zoom = zoom.change(geometry.metrics.side)
    }

    private fun updatePeaks() {
        val size = (geometry ?: return).size
        cellPeaks.fill(0f)
        for (running in animations) {
            val elapsed = running.animator.animatedValue as Float
            val stepMillis = running.style.stepMillis(size)
            for (index in cellPeaks.indices) {
                val step = running.stepOfCell[index]
                if (step == NO_CELL) continue
                val leg = running.style.peakAt(elapsed - step * stepMillis)
                cellPeaks[index] = maxOf(cellPeaks[index], animationInterpolator.getInterpolation(leg))
            }
        }
        invalidate()
    }

    private fun rebuildGeometry() {
        resetZoom()
        val board = render?.board
        val side = min(width, height).toFloat()
        if (board == null || side <= 0f) {
            geometry = null
            return
        }
        val metrics = BoardMetrics.of(side, cornerRadiusPx(), resources.displayMetrics.density)
        val rebuilt = BoardGeometry(board.size, metrics)
        geometry = rebuilt
        boardPath.rewind()
        boardPath.addRoundRect(0f, 0f, side, side, rebuilt.cornerRadius, rebuilt.cornerRadius, Path.Direction.CW)
        innerBoardPath.rewind()
        val innerRadius = rebuilt.cornerRadius - metrics.border
        val innerEnd = side - metrics.border
        innerBoardPath.addRoundRect(metrics.border, metrics.border, innerEnd, innerEnd, innerRadius, innerRadius, Path.Direction.CW)
        val half = metrics.border * HALF
        borderRect.set(half, half, side - half, side - half)
        if (cellPeaks.size != board.size.cellCount) cellPeaks = FloatArray(board.size.cellCount)
        rebuildRing()
    }

    private fun rebuildRing() {
        ringPath.rewind()
        val ringed = render?.ringed ?: return
        val box = (geometry ?: return).cellBox(ringed)
        ringPath.addRect(box.left, box.top, box.right, box.bottom, Path.Direction.CW)
        ringPath.op(innerBoardPath, Path.Op.INTERSECT)
    }

    private fun rebuildCellLayouts() {
        val render = render
        val geometry = geometry
        if (render == null || geometry == null) {
            noteLayouts = emptyArray()
            valueSizes = FloatArray(0)
            valueBoxes = emptyList()
            return
        }
        val board = render.board
        valueSizes = FloatArray(board.size.cellCount) { valueTextSize(geometry.cellBox(it).width) }
        valueBoxes =
            board.cells.mapIndexed { index, cell ->
                val value = cell.value
                if (value == null) {
                    geometry.cellBox(index)
                } else {
                    val outline = glyphOutlines.of(value.toSudokuDigitChar(), cell.origin.typeface)
                    geometry.valueBox(index, outline.map { it.scaledBy(valueSizes[index]) })
                }
            }
        noteLayouts =
            Array(board.size.cellCount) { index ->
                if (render.notesOf(index).digits.isEmpty() || board[index].value != null) {
                    null
                } else {
                    noteLayoutOf(geometry, render, index)
                }
            }
    }

    private fun noteLayoutOf(
        geometry: BoardGeometry,
        render: BoardRender,
        index: Int,
    ): NoteLayout {
        val digits = render.notesOf(index).digits
        val chars = CharArray(digits.size) { digits[it].toSudokuDigitChar() }
        val marks = digits.map { render.markOf(index, it) }
        val content = geometry.contentBox(index)
        val isBig = render.hasBigNotes(index)
        return NoteLayout(
            chars = chars,
            digits = digits.toIntArray(),
            marks = marks,
            grid =
                geometry.noteGrid(
                    index = index,
                    // Any note turns bold while its digit is selected.
                    notes = marks.mapIndexed { at, mark -> NoteInk(glyphOutlines.of(chars[at], Typeface.DEFAULT_BOLD), mark.ink()) },
                    side = if (isBig) bigNoteGridSide(digits.size) else noteGridSide(digits.size),
                    textSize = if (isBig) bigNoteTextSize(content, digits.size) else noteTextSize(content, digits.size, valueSizes[index]),
                ),
        )
    }

    private fun recordCells(
        geometry: BoardGeometry,
        render: BoardRender,
    ): Picture =
        Picture().also { picture ->
            val side = geometry.metrics.side.toInt()
            picture.record(side, side) { drawCells(this, geometry, render) }
            restingCells = picture
        }

    private fun drawCells(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
    ) {
        val cellCount = render.board.size.cellCount
        for (index in 0 until cellCount) drawTone(canvas, geometry, render.toneOf(index), index)
        drawLines(canvas, geometry)
        for (index in 0 until cellCount) {
            drawValue(canvas, render, index)
            drawNotes(canvas, render, index)
        }
        render.ringed?.let { drawRing(canvas, geometry, render, it) }
        for (index in 0 until cellCount) drawPulsedCell(canvas, geometry, render, index)
    }

    private fun drawTone(
        canvas: Canvas,
        geometry: BoardGeometry,
        tone: CellTone,
        index: Int,
    ) {
        val color = toneColors[tone] ?: return
        val box = geometry.cellBox(index)
        cellRect.set(box.left, box.top, box.right, box.bottom)
        fillPaint.color = color
        canvas.drawRect(cellRect, fillPaint)
    }

    private fun drawLines(
        canvas: Canvas,
        geometry: BoardGeometry,
    ) {
        val size = geometry.size
        val metrics = geometry.metrics
        linePaint.color = colors.line
        for (i in 1 until size.value) {
            linePaint.strokeWidth = metrics.lineWidth(isBoxLine = i % size.boxColumns == 0)
            val x = geometry.edge(i) + linePaint.pixelOffset()
            canvas.drawLine(x, 0f, x, metrics.side, linePaint)
            linePaint.strokeWidth = metrics.lineWidth(isBoxLine = i % size.boxRows == 0)
            val y = geometry.edge(i) + linePaint.pixelOffset()
            canvas.drawLine(0f, y, metrics.side, y, linePaint)
        }
    }

    private fun Paint.pixelOffset(): Float = if (strokeWidth.toInt() % 2 == 1) HALF else 0f

    private fun drawValue(
        canvas: Canvas,
        render: BoardRender,
        index: Int,
    ) {
        val cell = render.board[index]
        val value = cell.value ?: return
        val box = valueBoxes[index]
        val peak = cellPeaks[index]
        val style = animationStyleOf(index)?.takeUnless { it.scalesCell }
        valuePaint.textSize = valueSizes[index]
        valuePaint.typeface = cell.origin.typeface
        valuePaint.color =
            if (cell.error) {
                colors.errorDigit
            } else {
                when (cell.origin) {
                    CellOrigin.GIVEN -> colors.given
                    CellOrigin.HINT -> colors.hint
                    CellOrigin.PLAYER -> colors.player
                }
            }
        canvas.withSave {
            if (style != null && peak > 0f) {
                val scale = 1f + (style.scale - 1f) * peak
                rotate(style.rotationDegrees * peak, box.centerX, box.centerY)
                scale(scale, scale, box.centerX, box.centerY)
                valuePaint.alpha = (MAX_ALPHA * (1f - (1f - style.alpha) * peak)).toInt()
            }
            valueChar[0] = value.toSudokuDigitChar()
            drawCentered(this, valueChar, 0, valuePaint, box)
        }
    }

    private fun drawRing(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
        index: Int,
    ) {
        ringPaint.color = if (render.board[index].error) colors.player else colors.ring
        ringPaint.strokeWidth = 2 * geometry.ringWidth(index)
        canvas.withClip(ringPath) { drawPath(ringPath, ringPaint) }
    }

    private fun drawPulsedCell(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
        index: Int,
    ) {
        val style = animationStyleOf(index)?.takeIf { it.scalesCell } ?: return
        val peak = cellPeaks[index]
        if (peak <= 0f) return
        val box = geometry.cellBox(index)
        val scale = 1f + (style.scale - 1f) * peak
        canvas.withScale(scale, scale, box.centerX, box.centerY) {
            cellRect.set(box.left, box.top, box.right, box.bottom)
            fillPaint.color = colors.board
            drawRect(cellRect, fillPaint)
            drawTone(this, geometry, render.toneOf(index), index)
            drawValue(this, render, index)
            drawNotes(this, render, index)
            if (index == render.ringed) drawRing(this, geometry, render, index)
        }
    }

    private fun drawNotes(
        canvas: Canvas,
        render: BoardRender,
        index: Int,
    ) {
        val layout = noteLayouts[index] ?: return
        notePaint.textSize = layout.grid.textSize
        layout.grid.slots.forEachIndexed { slot, box ->
            val mark = layout.marks[slot]
            val emphasized = render.isEmphasizedNote(layout.digits[slot])
            val bold = emphasized || mark.ruledOut || mark.spot != NoteSpot.NONE
            notePaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            notePaint.color = noteColor(mark, emphasized)
            markPainter.drawSpot(canvas, mark.spot, box)
            drawCentered(canvas, layout.chars, slot, notePaint, box)
            if (mark.ruledOut) markPainter.drawStrike(canvas, mark.spot, box)
        }
    }

    private fun noteColor(
        mark: NoteMark,
        emphasized: Boolean,
    ): Int =
        when {
            mark.spot == NoteSpot.FILLED -> if (mark.pale) colors.paleOnSpot else colors.board
            mark.spot == NoteSpot.OUTLINED || emphasized -> if (mark.pale) colors.paleGiven else colors.given
            else -> if (mark.pale) colors.palePlayer else colors.player
        }

    private fun drawCentered(
        canvas: Canvas,
        chars: CharArray,
        at: Int,
        paint: Paint,
        box: Box,
    ) {
        paint.getFontMetrics(fontMetrics)
        canvas.drawText(chars, at, 1, box.centerX, box.centerY + fontMetrics.centeredBaseline, paint)
    }

    private fun animationStyleOf(index: Int): CellAnimation? {
        for (running in animations) if (running.stepOfCell[index] != NO_CELL) return running.style
        return null
    }

    internal fun cellAt(
        x: Float,
        y: Float,
    ): Int? {
        val geometry = geometry ?: return null
        return if (geometry.contains(x, y)) geometry.indexAt(zoom.toBoardX(x), zoom.toBoardY(y)) else null
    }

    @SuppressLint("PrivateResource")
    private fun cornerRadiusPx(): Float = resources.getDimension(androidx.appcompat.R.dimen.sesl_rounded_corner_radius)
}
