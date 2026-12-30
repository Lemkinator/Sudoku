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

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import android.text.format.DateUtils
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Share
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneOffset.UTC
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Formatter
import java.util.GregorianCalendar
import java.util.Locale

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val HOURS_PER_DAY = 24
private const val ANY_YEAR = 2000
private const val SECONDS_PER_HOUR = MINUTES_PER_HOUR * SECONDS_PER_MINUTE
private const val SECONDS_PER_DAY = HOURS_PER_DAY * SECONDS_PER_HOUR

internal fun formatCount(count: Int): String = NumberFormat.getIntegerInstance().format(count)

/** A count with one decimal. */
internal fun formatAverage(value: Double): String =
    NumberFormat
        .getNumberInstance()
        .apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }.format(value)

internal fun Resources.formatPercent(share: Share): String = getString(R.string.win_rate_value, share.percent)

/** The time of one game: `2:31`, from one hour on `1:52:08`. */
internal fun formatGameTime(seconds: Int): String {
    val minutes = seconds / SECONDS_PER_MINUTE
    val rest = seconds % SECONDS_PER_MINUTE
    return if (seconds < SECONDS_PER_HOUR) {
        String.format(Locale.getDefault(), "%d:%02d", minutes, rest)
    } else {
        String.format(Locale.getDefault(), "%d:%02d:%02d", minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR, rest)
    }
}

/** A total time in two units, cut down; a started minute counts as one. */
internal fun Resources.formatDuration(seconds: Long): String {
    val days = (seconds / SECONDS_PER_DAY).toInt()
    val hours = (seconds % SECONDS_PER_DAY / SECONDS_PER_HOUR).toInt()
    val minutes = (seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toInt()
    return when {
        days > 0 -> getString(R.string.duration_days, days, hours)
        hours > 0 -> getString(R.string.duration_hours, hours, minutes)
        seconds in 1 until SECONDS_PER_MINUTE -> getString(R.string.duration_minutes, 1)
        else -> getString(R.string.duration_minutes, minutes)
    }
}

/** The days from [start] to the day before [end], as the phone writes a range. */
internal fun Context.formatDays(
    start: LocalDate,
    end: LocalDate,
): String {
    // Android takes one day off an end at midnight; UTC keeps a clock change from moving a day.
    return DateUtils
        .formatDateRange(
            this,
            Formatter(Locale.getDefault()),
            start.atStartOfDay(UTC).toInstant().toEpochMilli(),
            end.atStartOfDay(UTC).toInstant().toEpochMilli(),
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
            UTC.id,
        ).toString()
}

/** A day with its weekday, without the year. */
internal fun formatWeekday(day: LocalDate): String {
    val locale = Locale.getDefault()
    return day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale))
}

internal fun formatDate(day: LocalDate): String = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

/** The full hours of a day up to the midnight that ends it. */
internal fun formatHours(is24Hour: Boolean): List<String> {
    val locale = Locale.getDefault()
    val format = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm"), locale)
    return (0..HOURS_PER_DAY).map { format.format(Date(GregorianCalendar(ANY_YEAR, 0, 1, it % HOURS_PER_DAY, 0).timeInMillis)) }
}
