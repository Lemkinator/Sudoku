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

import android.graphics.Color.TRANSPARENT
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.google.android.material.transition.platform.MaterialArcMotion
import com.google.android.material.transition.platform.MaterialContainerTransform
import com.google.android.material.transition.platform.MaterialContainerTransform.FADE_MODE_CROSS

private const val TRANSFORM_DURATION: Long = 400L

private fun View.getContainerTransform(endView: View) =
    MaterialContainerTransform().apply {
        this.startView = this@getContainerTransform
        this.endView = endView
        duration = TRANSFORM_DURATION
        fadeMode = FADE_MODE_CROSS
        scrimColor = TRANSPARENT
        pathMotion = MaterialArcMotion()
        addTarget(endView)
    }

fun View.transformTo(targetView: View) {
    (parent as ViewGroup).also { container ->
        container.post {
            TransitionManager.endTransitions(container)
            isVisible = false
            targetView.isVisible = true
            TransitionManager.beginDelayedTransition(container, getContainerTransform(targetView))
        }
    }
}
