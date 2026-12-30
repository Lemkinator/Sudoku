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

package de.lemke.sudoku.ui.statistics

import android.app.Application
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.domain.model.Share
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "en-rUS")
class StatisticsTextsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val resources: Resources = context.resources

    @Test
    fun `writes a game time without a leading zero`() {
        formatGameTime(0) shouldBe "0:00"
        formatGameTime(151) shouldBe "2:31"
        formatGameTime(3_599) shouldBe "59:59"
        formatGameTime(3_600) shouldBe "1:00:00"
        formatGameTime(6_728) shouldBe "1:52:08"
    }

    @Test
    fun `writes a total time in two units`() {
        resources.formatDuration(183_600) shouldBe "2 d 3 h"
        resources.formatDuration(11_100) shouldBe "3 h 5 min"
        resources.formatDuration(719) shouldBe "11 min"
        resources.formatDuration(30) shouldBe "1 min"
        resources.formatDuration(0) shouldBe "0 min"
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun `writes the units and the decimal comma of the language`() {
        resources.formatDuration(183_600) shouldBe "2 T 3 Std."
        formatAverage(0.6) shouldBe "0,6"
        formatCount(12_345) shouldBe "12.345"
    }

    @Test
    fun `writes counts, averages and percents`() {
        formatCount(12_345) shouldBe "12,345"
        formatAverage(2.0) shouldBe "2.0"
        resources.formatPercent(Share(269, 270)) shouldBe "99%"
    }

    @Test
    fun `writes a range of days up to the day before its end`() {
        context.formatDays(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 28)).replace('\u2009', ' ') shouldBe "Dec 21 – 27, 2026"
        context.formatDays(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 4)).replace('\u2009', ' ') shouldBe
            "Dec 28, 2026 – Jan 3, 2027"
    }

    @Test
    fun `writes days and hours`() {
        formatWeekday(LocalDate.of(2026, 12, 21)) shouldBe "Monday, December 21"
        formatDate(LocalDate.of(2026, 11, 14)) shouldBe "November 14, 2026"
        formatHours(is24Hour = false)[20].replace(' ', ' ') shouldBe "8:00 PM"
        formatHours(is24Hour = false)[24].replace(' ', ' ') shouldBe "12:00 AM"
        formatHours(is24Hour = true)[20] shouldBe "20:00"
        formatHours(is24Hour = true)[24] shouldBe "00:00"
    }
}
