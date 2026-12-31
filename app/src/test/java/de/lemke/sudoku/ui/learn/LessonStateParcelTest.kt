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

package de.lemke.sudoku.ui.learn

import android.app.Application
import android.os.Bundle
import android.os.Parcel
import de.lemke.sudoku.ui.game.InputTap
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class LessonStateParcelTest {
    private fun LessonState.throughParcel(): LessonState {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(Bundle().also { it.putSerializable("lesson", this) })
            parcel.setDataPosition(0)
            val bundle = checkNotNull(parcel.readBundle(javaClass.classLoader))
            return checkNotNull(bundle.getSerializable("lesson", LessonState::class.java))
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun `a lesson with a wrong number, a reply and a selection survives the saved state`() {
        val lesson = LessonState().tap(InputTap.Cell(2)).tap(InputTap.Digit(3)).toggleNotes()
        lesson.throughParcel() shouldBe lesson

        val replied = LessonState().tap(InputTap.Digit(3)).tap(InputTap.Cell(2))
        replied.reply shouldBe LessonReply.AlreadyIn(Region.ROW, 3)
        replied.throughParcel() shouldBe replied
    }

    @Test
    fun `a skipped lesson survives the saved state`() {
        val lesson = LessonState().skip()

        lesson.throughParcel() shouldBe lesson
    }
}
