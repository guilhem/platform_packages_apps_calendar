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
        // As the top row moves off-screen, visit each of its days, including short months.
        fun scrollDay(firstDay: Int, top: Int, height: Int): Int {
            val fraction = -top.toLong() * 7 / Math.max(height, 1)
            val offset = Math.max(0L, Math.min(6L, fraction))
            return firstDay + offset.toInt()
        }
    }
}
