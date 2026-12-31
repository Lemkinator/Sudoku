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
import android.content.Context
import android.util.TypedValue
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Statistics
import java.time.LocalDate
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w412dp-h4000dp-xhdpi"
private const val TABLET = "w960dp-h2400dp-xhdpi"
private const val NARROW_PAGE_DP = 600f
private const val SNUG_PAGE_DP = 772f

@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(application = Application::class, sdk = [36], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StatisticsPageScreenshotTest {
    @Before
    fun setup() = ApplicationProvider.getApplicationContext<Context>().startColorOnPrimaryCheck()

    private fun capture(
        fileName: String,
        statistics: Statistics = mockupStatistics,
        host: StatisticsPageHost = StatisticsPageHost(),
    ) {
        host.show(statistics)
        host.root.captureRoboImage("src/test/screenshots/$fileName")
    }

    @Test
    fun page() = capture("statistics_page.png")

    @Test
    @Config(qualifiers = "+night")
    fun pageDark() = capture("statistics_page_dark.png")

    @Test
    @Config(qualifiers = "+de-h8000dp")
    fun pageLargeFont() {
        RuntimeEnvironment.setFontScale(2f)
        capture("statistics_page_large_font.png")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun pageTablet() = capture("statistics_page_tablet.png")

    @Test
    @Config(qualifiers = "w960dp-h2400dp-night-xhdpi")
    fun pageTabletDark() = capture("statistics_page_tablet_dark.png")

    private fun hostOfWidth(dp: Float): StatisticsPageHost {
        val metrics = RuntimeEnvironment.getApplication().resources.displayMetrics
        return StatisticsPageHost(pageWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, metrics).toInt())
    }

    @Test
    @Config(qualifiers = TABLET)
    fun pageNarrowColumns() = capture("statistics_page_narrow.png", host = hostOfWidth(NARROW_PAGE_DP))

    @Test
    @Config(qualifiers = "w960dp-h2400dp-night-xhdpi")
    fun pageSnugColumns() {
        RuntimeEnvironment.setFontScale(1.1f)
        capture("statistics_page_snug.png", host = hostOfWidth(SNUG_PAGE_DP))
    }

    @Test
    @Config(qualifiers = "w360dp-h4500dp-xhdpi")
    fun pagePhoneOverNewYear() =
        capture(
            "statistics_page_phone.png",
            mockupStatistics.copy(
                today = LocalDate.of(2027, 1, 1),
                activity = mockupStatistics.activity + (LocalDate.of(2026, 12, 31) to mapOf(Difficulty.EASY to 2)),
            ),
        )

    @Test
    fun pageWithLittleData() = capture("statistics_page_little_data.png", littleStatistics)
}
