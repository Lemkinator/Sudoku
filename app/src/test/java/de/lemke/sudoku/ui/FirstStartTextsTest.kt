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

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import de.lemke.commonutils.R as commonutilsR

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class FirstStartTextsTest {
    private fun texts(): List<String> =
        listOf(
            commonutilsR.string.commonutils_oobe1_title,
            commonutilsR.string.commonutils_oobe1_summary,
            commonutilsR.string.commonutils_oobe2_title,
            commonutilsR.string.commonutils_oobe2_summary,
            commonutilsR.string.commonutils_oobe3_title,
            commonutilsR.string.commonutils_oobe3_summary,
        ).map(ApplicationProvider.getApplicationContext<Application>()::getString)

    @Test
    fun `the first page says in English what the app can do`() {
        texts() shouldBe
            listOf(
                "Beautiful design",
                "Clear, calm and easy to read.",
                "From 4×4 to 16×16",
                "Five levels of difficulty.",
                "Daily Sudoku and levels",
                "A new puzzle every day.",
            )
    }

    @Test
    @Config(qualifiers = "de")
    fun `the first page says in German what the app can do`() {
        texts() shouldBe
            listOf(
                "Schönes Design",
                "Klar, ruhig und gut lesbar.",
                "Von 4×4 bis 16×16",
                "Fünf Schwierigkeitsgrade.",
                "Tägliches Sudoku und Level",
                "Jeden Tag ein neues Rätsel.",
            )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the first page says in Spanish what the app can do`() {
        texts() shouldBe
            listOf(
                "Diseño hermoso",
                "Claro, sereno y fácil de leer.",
                "De 4×4 a 16×16",
                "Cinco niveles de dificultad.",
                "Sudoku diario y niveles",
                "Un sudoku nuevo cada día.",
            )
    }
}
