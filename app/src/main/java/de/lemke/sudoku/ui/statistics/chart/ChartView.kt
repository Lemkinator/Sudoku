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

package de.lemke.sudoku.ui.statistics.chart

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator

internal const val GROW_MILLIS = 600L
private const val SHOWN_PARTS_TO_GROW = 3

/** A chart that can grow into its values. */
sealed class ChartView(
    context: Context,
    attrs: AttributeSet?,
) : View(context, attrs) {
    /** How much of the values is drawn, 0 to 1. */
    protected var progress = 1f
        private set

    private val animator =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = GROW_MILLIS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
        }

    private val visible = Rect()

    /** Set while the chart waits to show. */
    private var growthCheck: ViewTreeObserver.OnPreDrawListener? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        growthCheck?.let(viewTreeObserver::addOnPreDrawListener)
    }

    override fun onDetachedFromWindow() {
        growthCheck?.let(viewTreeObserver::removeOnPreDrawListener)
        animator.cancel()
        progress = if (growthCheck == null) 1f else 0f
        super.onDetachedFromWindow()
    }

    fun grow() {
        animator.start()
    }

    /**
     * Keeps the chart empty until a third of it shows or it fills the visible area, then calls [onShown] and grows it, or shows its values
     * at once if [animates] says no by then. With system animations off it shows its values.
     */
    fun growWhenShown(
        animates: () -> Boolean,
        onShown: () -> Unit,
    ) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        stopWaiting()
        val check =
            ViewTreeObserver.OnPreDrawListener {
                if (isShownEnough()) {
                    stopWaiting()
                    onShown()
                    if (animates()) grow() else showValues()
                }
                true
            }
        growthCheck = check
        if (isAttachedToWindow) viewTreeObserver.addOnPreDrawListener(check)
        progress = 0f
        invalidate()
    }

    private fun showValues() {
        progress = 1f
        invalidate()
    }

    private fun isShownEnough(): Boolean {
        if (!isShown || !getLocalVisibleRect(visible)) return false
        val fillsVisibleArea = visible.top > 0 && visible.bottom < height
        return fillsVisibleArea || visible.height() * SHOWN_PARTS_TO_GROW >= height
    }

    private fun stopWaiting() {
        growthCheck?.let(viewTreeObserver::removeOnPreDrawListener)
        growthCheck = null
    }
}
