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

import androidx.lifecycle.SavedStateHandle
import de.lemke.sudoku.ui.game.InputTap
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

class HowToPlayViewModelTest : ShouldSpec(
    {
        should("openedFromSettings is true when the intent says so") {
            HowToPlayViewModel(SavedStateHandle(mapOf("openedFromSettings" to true))).openedFromSettings.shouldBeTrue()
        }

        should("openedFromSettings is false without the extra") {
            HowToPlayViewModel(SavedStateHandle()).openedFromSettings.shouldBeFalse()
        }

        should("the lesson continues from the saved state") {
            val handle = SavedStateHandle()
            HowToPlayViewModel(handle).run {
                onTap(InputTap.Cell(2))
                onTap(InputTap.Digit(1))
            }

            HowToPlayViewModel(handle).lesson.value.task shouldBe LessonTask.COLUMN
        }

        should("the saved state of the old tutorial starts the lesson at its first task") {
            HowToPlayViewModel(SavedStateHandle(mapOf("intro_state" to "old"))).lesson.value shouldBe LessonState()
        }

        should("a long press erases, Note toggles and Skip ends") {
            val viewModel = HowToPlayViewModel(SavedStateHandle())
            viewModel.onTap(InputTap.Cell(2))
            viewModel.onTap(InputTap.Digit(3))

            viewModel.onErased(2)
            viewModel.lesson.value.board shouldBe LessonState().board
            viewModel.onNotesToggled()
            viewModel.lesson.value.input.notesMode
                .shouldBeTrue()
            viewModel.onSkipped()
            viewModel.lesson.value.end shouldBe LessonEnd.SKIPPED
        }
    },
)
