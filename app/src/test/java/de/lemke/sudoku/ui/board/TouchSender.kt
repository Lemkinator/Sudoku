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

import android.os.SystemClock
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import android.view.ViewConfiguration
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual

private const val EVENT_INTERVAL_MILLIS = 10L
private const val SECOND_FINGER_DOWN = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
private const val SECOND_FINGER_UP = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

/** Sends touches of up to two fingers to a view, with event times that need no sleep and no looper. */
class TouchSender(private val view: View) {
    private var downTime = 0L
    private var eventTime = SystemClock.uptimeMillis()
    private val centerX get() = view.width / 2f
    private val centerY get() = view.height / 2f

    fun down(
        x: Float,
        y: Float,
    ) {
        downTime = eventTime + EVENT_INTERVAL_MILLIS
        send(MotionEvent.ACTION_DOWN, y, x)
    }

    fun move(
        x: Float,
        y: Float,
    ) = send(MotionEvent.ACTION_MOVE, y, x)

    fun up(
        x: Float,
        y: Float,
    ) = send(MotionEvent.ACTION_UP, y, x)

    fun tap(
        x: Float,
        y: Float,
    ) {
        down(x, y)
        up(x, y)
    }

    fun drag(
        x: Float,
        y: Float,
        dx: Float = 0f,
        dy: Float = 0f,
    ) {
        down(x, y)
        move(x + dx, y + dy)
        up(x + dx, y + dy)
    }

    fun pause(millis: Long) {
        eventTime += millis
    }

    /** Puts two fingers down around the center of the view, 400 px apart. */
    fun twoFingersDown() {
        down(centerX - 200f, centerY)
        send(SECOND_FINGER_DOWN, centerY, centerX - 200f, centerX + 200f)
    }

    /** Spreads two fingers around the center of the view, which doubles the scale, and leaves them down 1000 px apart. */
    fun spread() {
        val configuration = ViewConfiguration.get(view.context)
        500 shouldBeGreaterThanOrEqual configuration.scaledMinimumScalingSpan
        500 - 400 shouldBeGreaterThan 2 * configuration.scaledTouchSlop
        twoFingersDown()
        send(MotionEvent.ACTION_MOVE, centerY, centerX - 250f, centerX + 250f)
        send(MotionEvent.ACTION_MOVE, centerY, centerX - 500f, centerX + 500f)
    }

    fun moveTwoFingers(
        firstX: Float,
        secondX: Float,
        y: Float,
    ) = send(MotionEvent.ACTION_MOVE, y, firstX, secondX)

    fun liftSecondFinger(
        firstX: Float,
        secondX: Float,
    ) = send(SECOND_FINGER_UP, centerY, firstX, secondX)

    fun pinchOpen() {
        spread()
        liftSecondFinger(centerX - 500f, centerX + 500f)
        up(centerX - 500f, centerY)
    }

    private fun send(
        action: Int,
        y: Float,
        vararg fingers: Float,
    ) {
        eventTime += EVENT_INTERVAL_MILLIS
        val properties =
            Array(fingers.size) { finger ->
                PointerProperties().apply {
                    id = finger
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                }
            }
        val coords =
            Array(fingers.size) { finger ->
                PointerCoords().apply {
                    x = fingers[finger]
                    this.y = y
                    pressure = 1f
                    size = 1f
                }
            }
        val event = MotionEvent.obtain(downTime, eventTime, action, fingers.size, properties, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }
}
