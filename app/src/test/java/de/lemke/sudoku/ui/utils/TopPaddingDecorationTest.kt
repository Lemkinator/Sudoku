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

import android.app.Application
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.core.view.drawToBitmap
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.color.MaterialColors
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.appcompat.R as appcompatR

private const val WIDTH = 400
private const val HEIGHT = 600
private const val PADDING = 100

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopPaddingDecorationTest {
    private val context =
        ApplicationProvider.getApplicationContext<Application>().let { ContextThemeWrapper(it, it.applicationInfo.theme) }
    private val pageColor = MaterialColors.getColor(context, appcompatR.attr.roundedCornerColor, Color.TRANSPARENT)

    private class Rows(private val count: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = count

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ) = object : RecyclerView.ViewHolder(View(parent.context).apply { layoutParams = ViewGroup.LayoutParams(WIDTH, 100) }) {}

        override fun onBindViewHolder(
            holder: RecyclerView.ViewHolder,
            position: Int,
        ) = Unit
    }

    private fun list(rows: Int) =
        RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = Rows(rows)
            clipToPadding = false
            setPadding(0, PADDING, 0, 0)
            setBackgroundColor(Color.RED)
            addItemDecoration(TopPaddingDecoration(context))
            measure(
                MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(HEIGHT, MeasureSpec.EXACTLY),
            )
            layout(0, 0, WIDTH, HEIGHT)
        }

    @Test
    fun `the space above the first row has the page color and the card has round corners`() {
        val picture = list(rows = 20).drawToBitmap()

        picture.getPixel(WIDTH / 2, 0) shouldBe pageColor
        picture.getPixel(WIDTH / 2, PADDING - 1) shouldBe pageColor
        picture.getPixel(0, PADDING) shouldBe pageColor
        picture.getPixel(WIDTH - 1, PADDING) shouldBe pageColor
        picture.getPixel(WIDTH / 2, PADDING) shouldBe Color.RED
    }

    @Test
    fun `rows that scroll up fill the space`() {
        val list = list(rows = 20)

        list.scrollBy(0, 1000)

        list.drawToBitmap().getPixel(WIDTH / 2, 0) shouldBe Color.RED
    }
}
