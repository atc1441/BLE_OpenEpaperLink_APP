package de.atc1441.oepllink.core;

import androidx.annotation.Nullable;

/**
 * One appointment, as much of it as a panel can show.
 * <p>
 * An all-day entry is the awkward one: the calendar stores it as midnight to midnight in UTC
 * rather than in the local zone, so its timestamps are an hour or two off the day it is written
 * on. Nothing here corrects that - {@code OeplDays} does, because only the code that draws a day
 * knows which day it means - but {@link #isAllDay()} is what tells the two apart.
 */
public class CalendarEvent implements Comparable<CalendarEvent> {
    private final long begin;
    private final long end;
    private final long eventId;
    private final String title;
    @Nullable
    private final String description;
    @Nullable
    private final String location;
    private final String calendarName;
    private final int color;
    private final boolean allDay;

    public CalendarEvent(final long begin, final long end, final long eventId,
                         final String title, @Nullable final String description,
                         @Nullable final String location, final String calendarName,
                         final int color, final boolean allDay) {
        this.begin = begin;
        this.end = end;
        this.eventId = eventId;
        this.title = title == null ? "" : title;
        this.description = description;
        this.location = location;
        this.calendarName = calendarName == null ? "" : calendarName;
        this.color = color;
        this.allDay = allDay;
    }

    public long getBegin() {
        return begin;
    }

    public long getEnd() {
        return end;
    }

    public long getEventId() {
        return eventId;
    }

    public String getTitle() {
        return title;
    }

    @Nullable
    public String getDescription() {
        return description;
    }

    @Nullable
    public String getLocation() {
        return location;
    }

    public String getCalName() {
        return calendarName;
    }

    public String getUniqueCalName() {
        return calendarName;
    }

    public int getColor() {
        return color;
    }

    public int getCalendarColor() {
        return color;
    }

    public boolean isAllDay() {
        return allDay;
    }

    public long getDuration() {
        return end - begin;
    }

    public short getDurationMinutes() {
        return (short) ((end - begin) / 60000L);
    }

    @Override
    public int compareTo(final CalendarEvent other) {
        return Long.compare(begin, other.begin);
    }

    @Override
    public boolean equals(final Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CalendarEvent)) {
            return false;
        }
        final CalendarEvent o = (CalendarEvent) other;
        return begin == o.begin && end == o.end && eventId == o.eventId && title.equals(o.title);
    }

    @Override
    public int hashCode() {
        return (int) (begin ^ (begin >>> 32) ^ eventId) * 31 + title.hashCode();
    }
}
