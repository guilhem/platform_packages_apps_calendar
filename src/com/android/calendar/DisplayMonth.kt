/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.calendar

import android.icu.util.Calendar
import android.icu.util.GregorianCalendar
import android.icu.util.TimeZone
import android.text.format.Time
import java.util.Locale

/** Calendar fields for the local Julian days used by event queries and hit testing. */
internal class DisplayMonth(locale: Locale = Locale.getDefault()) {
    // A Julian day already identifies a local date. UTC avoids applying the event zone twice.
    private val utc = TimeZone.getTimeZone("UTC")
    private val civil = GregorianCalendar(utc, Locale.ROOT)
    private val selected = if (locale.getUnicodeLocaleType("ca") == "frrev") {
        Calendar.getInstance(utc, locale)
    } else civil
    private val minimum = selected.getMinimum(Calendar.JULIAN_DAY)
    private val maximum = selected.getMaximum(Calendar.JULIAN_DAY)

    val usesDecades = selected.type == "frrev"

    fun decadeRow(julianDay: Int): Int {
        val date = at(Math.max(minimum, Math.min(julianDay, maximum)))
        return (date.get(Calendar.YEAR) - 1) * ROWS_PER_YEAR +
                (date.get(Calendar.DAY_OF_YEAR) - 1) / DAYS_PER_DECADE
    }

    fun decadeStart(row: Int): Int {
        selected.clear()
        selected.set(row / ROWS_PER_YEAR + 1, 0, 1)
        return selected.get(Calendar.JULIAN_DAY) + row % ROWS_PER_YEAR * DAYS_PER_DECADE
    }

    fun decadeSize(firstJulianDay: Int): Int {
        val date = at(firstJulianDay)
        return if (date.get(Calendar.MONTH) == 12) date.getActualMaximum(Calendar.DAY_OF_MONTH)
                else DAYS_PER_DECADE
    }

    /** Keep the selected column when paging, clamping it on the shorter festival row. */
    fun adjacentDecadeDay(day: Int, forward: Boolean): Int {
        val row = decadeRow(day)
        val start = decadeStart(row)
        val size = decadeSize(start)
        val nextRow = row + if (forward) 1 else -1
        if (nextRow < 0) return minimum - 1
        if (nextRow >= decadeRowCount()) return maximum + 1
        val nextStart = if (forward) start + size else decadeStart(nextRow)
        return nextStart + Math.max(0, Math.min(day - start, decadeSize(nextStart) - 1))
    }

    fun containsDecade(julianDay: Int): Boolean = usesDecades && julianDay in minimum..maximum

    fun decadeRowCount(): Int = decadeRow(maximum) + 1

    fun decadeLabel(julianDay: Int): String? {
        if (!containsDecade(julianDay)) return null
        val dayOfYear = at(julianDay).get(Calendar.DAY_OF_YEAR) - 1
        return if (dayOfYear < 360) DECADE_NAMES[dayOfYear % DAYS_PER_DECADE]
                else FESTIVAL_NAMES[dayOfYear - 360]
    }

    fun shortDecadeLabel(julianDay: Int): String? {
        if (!containsDecade(julianDay)) return null
        val dayOfYear = at(julianDay).get(Calendar.DAY_OF_YEAR) - 1
        return if (dayOfYear < 360) SHORT_DECADE_NAMES[dayOfYear % DAYS_PER_DECADE]
                else SHORT_FESTIVAL_NAMES[dayOfYear - 360]
    }

    fun at(julianDay: Int): Calendar {
        val calendar = if (julianDay in minimum..maximum) selected else civil
        calendar.clear()
        calendar.set(Calendar.JULIAN_DAY, julianDay)
        return calendar
    }

    fun firstDay(date: Time): Int {
        val day = Time.getJulianDay(date.toMillis(false), date.gmtoff)
        return day - at(day).get(Calendar.DAY_OF_MONTH) + 1
    }

    companion object {
        const val DAYS_PER_DECADE = 10
        private const val ROWS_PER_YEAR = 37
        private val DECADE_NAMES = arrayOf("primidi", "duodi", "tridi", "quartidi", "quintidi",
                "sextidi", "septidi", "octidi", "nonidi", "décadi")
        private val FESTIVAL_NAMES = arrayOf("Vertu", "Génie", "Travail", "Opinion", "Récompenses",
                "Révolution")
        private val SHORT_FESTIVAL_NAMES = arrayOf("Ve", "Gé", "Tr", "Op", "Ré", "Rv")
        private val SHORT_DECADE_NAMES = arrayOf("Pr", "Du", "Tr", "Qa", "Qi", "Sx", "Sp", "Oc",
                "No", "Dé")

        fun decadeColumnName(column: Int): String = DECADE_NAMES[column]

        fun shortDecadeColumnName(column: Int): String = SHORT_DECADE_NAMES[column]

        // As the top row moves off-screen, visit each of its days, including short months.
        fun scrollDay(firstDay: Int, top: Int, height: Int): Int {
            val fraction = -top.toLong() * 7 / Math.max(height, 1)
            val offset = Math.max(0L, Math.min(6L, fraction))
            return firstDay + offset.toInt()
        }
    }
}
