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
import android.os.SystemClock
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
import androidx.core.graphics.withTranslation
import androidx.core.view.ViewCompat
import kotlin.math.min

private const val HALF = 0.5f
private const val NO_CELL = -1

/** A slow breath needs no more pictures. Espresso waits for a task that is due sooner than 15 ms. */
private const val BREATH_PICTURE_MILLIS = 25L

class SudokuBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    /** The board without its marks: what lies below the halos and what lies above them. */
    private class RestingCells(
        val tones: Picture,
        val digits: Picture,
    )

    private class RunningAnimation(
        val style: CellAnimation,
        val stepOfCell: IntArray,
        val animator: ValueAnimator,
    )

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint().apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val boardPath = Path()
    private val innerBoardPath = Path()
    private var selectionRing = Path()
    private val borderRect = RectF()
    private val cellRect = RectF()
    private val animations = mutableListOf<RunningAnimation>()
    private val animationInterpolator = AccelerateDecelerateInterpolator()
    private var cellPeaks = FloatArray(0)
    private var placed: PlacedBoard? = null
    private var markPainter: MarkPainter? = null
    private var restingCells: RestingCells? = null
    private var markMotion: MarkMotion? = null
    private var isShowing = false
    private var pictureUptime = 0L
    private val nextPicture =
        Runnable {
            val now = SystemClock.uptimeMillis()
            markMotion?.advance(now - pictureUptime)
            moveMarks(now)
        }

    private val colors = BoardColors(context)
    private val digitPainter = DigitPainter()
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
                    toggleMarkMotion()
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

    private val touchExplorationListener =
        TouchExplorationStateChangeListener { enabled ->
            if (enabled) {
                resetZoom()
                moveMarks()
            }
        }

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
            if (previous?.marks != value?.marks) markMotion = value?.marks?.let(MarkMotion::standing)
            val digitsChanged = previous?.board != value?.board || previous?.highlightedDigit != value?.highlightedDigit
            if (digitsChanged || previous?.marks != value?.marks) placeCells()
            restingCells = null
            rebuildSelectionRing()
            moveMarks()
            accessibilityHelper.onRenderChanged(previous, value)
        }

    /** Whether marks can enter and breathe. They stand still anyway while system animations are off or touch exploration is on. */
    var marksMove: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            moveMarks()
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
        placeCells()
        restingCells = null
        rebuildSelectionRing()
        invalidateOutline()
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibilityHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        accessibilityManager.addTouchExplorationStateChangeListener(touchExplorationListener)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        isShowing = isVisible
        moveMarks()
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
                drawCells(this, geometry, render)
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

    /**
     * Lets the marks of the board enter one after the other, as far as the marks [before] did not show them, and then lets the newest ones
     * breathe. A tap on the board pauses them.
     */
    fun enterMarks(before: BoardMarks?) {
        val marks = render?.marks ?: return
        markMotion = MarkMotion.entering(marks, before)
        moveMarks()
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

    private fun marksCanMove(): Boolean =
        marksMove && ValueAnimator.areAnimatorsEnabled() && !accessibilityManager.isTouchExplorationEnabled

    private fun toggleMarkMotion() {
        if (!marksCanMove()) return
        markMotion?.togglePause()
        moveMarks()
    }

    private fun moveMarks(now: Long = SystemClock.uptimeMillis()) {
        removeCallbacks(nextPicture)
        invalidate()
        pictureUptime = now
        val motion = markMotion ?: return
        if (!marksCanMove()) motion.settle()
        if (!isShowing || motion.isPaused) return
        if (motion.isEntering) postOnAnimation(nextPicture) else postOnAnimationDelayed(nextPicture, BREATH_PICTURE_MILLIS)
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
    }

    private fun rebuildSelectionRing() {
        val selected = render?.takeIf { it.marks == null }?.selected
        selectionRing = geometry?.outlineOf(setOfNotNull(selected), innerBoardPath) ?: Path()
    }

    private fun placeCells() {
        val render = render
        val geometry = geometry
        if (render == null || geometry == null) {
            placed = null
            markPainter = null
            return
        }
        val placed = PlacedBoard(geometry, render, colors, glyphOutlines)
        this.placed = placed
        markPainter = render.marks?.let { MarkPainter(colors, digitPainter, geometry, render, it, placed, innerBoardPath) }
    }

    private fun recordCells(
        geometry: BoardGeometry,
        render: BoardRender,
    ): RestingCells {
        val side = geometry.metrics.side.toInt()
        return RestingCells(
            tones = Picture().apply { record(side, side) { drawTones(this, geometry, render) } },
            digits = Picture().apply { record(side, side) { drawDigits(this, geometry, render) } },
        ).also { restingCells = it }
    }

    private fun drawCells(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
    ) {
        val resting = if (isAnimating) null else restingCells ?: recordCells(geometry, render)
        if (resting == null) drawTones(canvas, geometry, render) else canvas.drawPicture(resting.tones)
        withMarks { painter, motion -> painter.drawBelowDigits(canvas, motion) }
        if (resting == null) drawDigits(canvas, geometry, render) else canvas.drawPicture(resting.digits)
        withMarks { painter, motion -> painter.drawAboveDigits(canvas, motion) }
    }

    private inline fun withMarks(draw: (MarkPainter, MarkMotion) -> Unit) {
        draw(markPainter ?: return, markMotion ?: return)
    }

    private fun drawTones(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
    ) {
        for (index in render.board.cells.indices) drawTone(canvas, geometry, render.toneOf(index), index)
    }

    /** The lines and digits, without those that a mark covers. */
    private fun drawDigits(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
    ) {
        val placed = placed ?: return
        drawLines(canvas, geometry)
        placed.values.forEachIndexed { index, digit ->
            if (digit != null && render.marks?.blockers?.contains(index) != true) drawValue(canvas, digit, index)
        }
        placed.notes.forEach { if (!it.isMarked) digitPainter.draw(canvas, it.plain) }
        if (render.marks == null) render.selected?.let { drawSelectionRing(canvas, geometry, render, it) }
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
        digit: PlacedDigit,
        index: Int,
    ) {
        val peak = cellPeaks[index]
        val style = animationStyleOf(index)
        if (style == null || peak <= 0f) {
            digitPainter.draw(canvas, digit)
            return
        }
        canvas.withSave {
            val scale = 1f + (style.scale - 1f) * peak
            rotate(style.rotationDegrees * peak, digit.box.centerX, digit.box.centerY)
            scale(scale, scale, digit.box.centerX, digit.box.centerY)
            digitPainter.draw(this, digit, alpha = 1f - (1f - style.alpha) * peak)
        }
    }

    private fun drawSelectionRing(
        canvas: Canvas,
        geometry: BoardGeometry,
        render: BoardRender,
        index: Int,
    ) {
        ringPaint.color = if (render.board[index].error) colors.player else colors.ring
        ringPaint.strokeWidth = 2 * geometry.ringWidth(index)
        canvas.withClip(selectionRing) { drawPath(selectionRing, ringPaint) }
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
