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
package com.android.calendar.month;

import android.test.AndroidTestCase;
import android.text.format.DateUtils;
import android.text.format.Time;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.android.calendar.DisplayMonth;
import com.android.calendar.Event;
import com.android.calendar.R;
import com.android.calendar.Utils;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

public class DisplayMonthTest extends AndroidTestCase {
    private static Time date(int year, int month, int day, String zone) {
        Time local = new Time(zone);
        local.set(day, month - 1, year);
        local.normalize(true);
        return local;
    }

    private static int julian(Time time) {
        return Time.getJulianDay(time.toMillis(false), time.gmtoff);
    }

    public void testScrollCanFocusEveryDayOfAShortMonth() {
        for (int day = 0; day < 7; day++) {
            assertEquals(2461300 + day, DisplayMonth.Companion.scrollDay(2461300, -day * 10, 70));
        }
    }

    public void testLabelsAndCivilHitTargetsAcrossRepublicanNewYear() {
        Locale saved = Locale.getDefault();
        try {
            for (String zone : new String[] {"Europe/Paris", "America/Los_Angeles"}) {
                Locale.setDefault(Locale.forLanguageTag("fr-u-ca-frrev"));
                assertWeek(2024, 9, 16, zone, new int[] {30, 1, 2, 3, 4, 5, 1}, 1, 8, 18);
                assertWeek(2026, 9, 21, zone, new int[] {5, 6, 1, 2, 3, 4, 5}, 2, 9, 17);
                assertWeek(2027, 9, 20, zone, new int[] {3, 4, 5, 1, 2, 3, 4}, 3, 9, 18);
                Locale.setDefault(Locale.FRANCE);
                assertWeek(2026, 9, 21, zone, new int[] {21, 22, 23, 24, 25, 26, 27}, 7, 9, 1);
            }
        } finally {
            Locale.setDefault(saved);
        }
    }

    public void testDecadeRowsAndPaging() {
        DisplayMonth display = new DisplayMonth(Locale.forLanguageTag("fr-u-ca-frrev"));
        assertTrue(display.getUsesDecades());
        assertFalse(new DisplayMonth(Locale.FRANCE).getUsesDecades());
        for (String zone : new String[] {"Europe/Paris", "America/Los_Angeles"}) {
            int fructidor = julian(date(2026, 8, 18, zone));
            int festivals = julian(date(2026, 9, 17, zone));
            int vendemiaire = julian(date(2026, 9, 23, zone));
            int row = display.decadeRow(fructidor);
            assertEquals(fructidor, display.decadeStart(row));
            assertEquals(fructidor + 10, display.decadeStart(row + 1));
            assertEquals(fructidor + 20, display.decadeStart(row + 2));
            assertEquals(festivals, display.decadeStart(row + 3));
            assertEquals(vendemiaire, display.decadeStart(row + 4));
            assertEquals(10, display.decadeSize(fructidor));
            assertEquals(6, display.decadeSize(festivals));
            assertEquals(5, display.decadeSize(julian(date(2027, 9, 18, zone))));
            assertEquals("primidi", display.decadeLabel(fructidor));
            assertEquals("décadi", display.decadeLabel(fructidor + 29));
            assertEquals("Révolution", display.decadeLabel(festivals + 5));
            assertEquals(festivals + 5, display.adjacentDecadeDay(fructidor + 29, true));
            assertEquals(vendemiaire + 5, display.adjacentDecadeDay(festivals + 5, true));
            assertEquals(festivals + 5, display.adjacentDecadeDay(vendemiaire + 9, false));
            assertEquals(fructidor + 20, display.adjacentDecadeDay(festivals, false));
        }
    }

    public void testComplementaryDaysLeaveInactiveCells() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-u-ca-frrev"));
            assertDecadeRow(2026, 9, 7, 10, 21);
            assertDecadeRow(2026, 9, 17, 6, 1);
            assertDecadeRow(2027, 9, 18, 5, 1);
            assertDecadeRow(2027, 9, 23, 10, 1);
        } finally {
            Locale.setDefault(saved);
        }
    }

    public void testFestivalRowKeepsAllTenSharedHeaders() throws ReflectiveOperationException {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-u-ca-frrev"));
            Time festivals = date(2026, 9, 17, "Europe/Paris");
            SimpleDayPickerFragment fragment = new SimpleDayPickerFragment(festivals.toMillis(true));
            fragment.mDayNamesHeader = (ViewGroup) LayoutInflater.from(getContext()).inflate(
                    R.layout.full_month_header, null);
            Field selectedMonth = SimpleDayPickerFragment.class
                    .getDeclaredField("mCurrentMonthDisplayed");
            selectedMonth.setAccessible(true);
            selectedMonth.setInt(fragment, julian(festivals));
            fragment.updateHeader();
            for (int column = 0; column < 10; column++) {
                TextView header = (TextView) fragment.mDayNamesHeader.getChildAt(column + 1);
                assertEquals(View.VISIBLE, header.getVisibility());
                assertEquals(DisplayMonth.Companion.decadeColumnName(column),
                        header.getContentDescription());
            }
        } finally {
            Locale.setDefault(saved);
        }
    }

    public void testTimedDnaUsesAllVisibleDays() {
        int first = Time.EPOCH_JULIAN_DAY;
        int morning = 0xff123456;
        int evening = 0xff654321;
        int outside = 0xff147258;
        for (int count : new int[] {5, 6, 7, 10}) {
            int[] dayXs = new int[count];
            ArrayList<Event> events = new ArrayList<>();
            for (int column = 0; column < count; column++) {
                int day = first + column;
                dayXs[column] = (column + 1) * 20;
                events.add(timedEvent(morning, day, 540, day, 600));
                // Clip a timed event crossing midnight after the last visible day.
                events.add(column == count - 1
                        ? timedEvent(evening, day, 1380, day + 1, 30)
                        : timedEvent(evening, day, 900, day, 960));
            }
            events.add(timedEvent(outside, first + count, 540, first + count, 600));

            HashMap<Integer, Utils.DNAStrand> strands = Utils.createDNAStrands(
                    first, events, 0, 144, 2, dayXs, getContext());
            for (int color : new int[] {morning, evening}) {
                float[] points = strands.get(color).points;
                assertEquals("strand length for " + count + " days", count * 4, points.length);
                for (int column = 0; column < count; column++) {
                    int segment = column * 4;
                    assertEquals((float) dayXs[column], points[segment], 0f);
                    assertEquals((float) dayXs[column], points[segment + 2], 0f);
                    assertTrue(points[segment + 1] < points[segment + 3]);
                }
            }
            assertFalse(strands.containsKey(outside));
        }
    }

    private static Event timedEvent(int color, int startDay, int startTime,
            int endDay, int endTime) {
        Event event = new Event();
        event.color = color;
        event.startDay = startDay;
        event.startTime = startTime;
        event.startMillis = (startDay - Time.EPOCH_JULIAN_DAY) * DateUtils.DAY_IN_MILLIS
                + startTime * DateUtils.MINUTE_IN_MILLIS;
        event.endDay = endDay;
        event.endTime = endTime;
        event.endMillis = (endDay - Time.EPOCH_JULIAN_DAY) * DateUtils.DAY_IN_MILLIS
                + endTime * DateUtils.MINUTE_IN_MILLIS;
        return event;
    }

    private void assertDecadeRow(int year, int month, int day, int count, int firstLabel) {
        String zone = "America/Los_Angeles";
        DisplayMonth display = new DisplayMonth();
        int julianDay = julian(date(year, month, day, zone));
        SimpleWeeksAdapter adapter = new SimpleWeeksAdapter(getContext(), new HashMap<>());
        int rowIndex = display.decadeRow(julianDay);
        HashMap<String, Integer> params = new HashMap<>();
        adapter.setDayParams(params, rowIndex);
        MonthWeekEventsView row = new MonthWeekEventsView(getContext());
        row.setWeekParams(params, zone);
        row.layout(0, 0, 1000, 100);
        assertEquals(julianDay, row.getFirstJulianDay());
        assertEquals(10, row.mDayNumbers.length);
        for (int i = 0; i < 10; i++) {
            Time hit = row.getDayFromLocation((i + 0.5f) * 100);
            if (i < count) {
                assertEquals(Integer.toString(firstLabel + i), row.mDayNumbers[i]);
                assertEquals(date(year, month, day + i, zone).toMillis(false), hit.toMillis(false));
            } else {
                assertNull(row.mDayNumbers[i]);
                assertNull(hit);
            }
        }
        assertNull(row.getDayFromLocation(1000));
    }

    private void assertWeek(int year, int month, int day, String zone, int[] labels,
            int focusDays, int firstMonth, int firstOfMonth) {
        Time monday = date(year, month, day, zone);
        int start = julian(monday);
        int focus = new DisplayMonth().firstDay(monday);
        assertEquals(julian(date(year, firstMonth, firstOfMonth, zone)), focus);
        MonthWeekEventsView row = new MonthWeekEventsView(getContext());
        HashMap<String, Integer> params = new HashMap<>();
        params.put(SimpleWeekView.VIEW_PARAMS_WEEK,
                Utils.getWeeksSinceEpochFromJulianDay(start, Time.MONDAY));
        params.put(SimpleWeekView.VIEW_PARAMS_WEEK_START, Time.MONDAY);
        params.put(SimpleWeekView.VIEW_PARAMS_FOCUS_MONTH, focus);
        row.setWeekParams(params, zone);
        row.layout(0, 0, 700, 100);
        assertEquals(start, row.getFirstJulianDay());
        for (int i = 0; i < labels.length; i++) {
            assertEquals(Integer.toString(labels[i]), row.mDayNumbers[i]);
            assertEquals(i < focusDays, row.mFocusDay[i]);
            if (i > 0) {
                assertEquals(labels[i] == 1, row.mOddMonth[i] != row.mOddMonth[i - 1]);
            }
            Time hit = row.getDayFromLocation((i + 0.5f) * 100);
            Time expected = date(year, month, day + i, zone);
            assertEquals(expected.toMillis(false), hit.toMillis(false));
        }
    }
}
