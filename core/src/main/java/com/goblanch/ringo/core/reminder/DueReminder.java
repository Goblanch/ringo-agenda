package com.goblanch.ringo.core.reminder;

import com.goblanch.ringo.core.event.Event;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record DueReminder(
        Long reminderId,
        Long eventId,
        Instant fireAt,
        String eventTitle,
        LocalDate eventDate,
        LocalTime startTime,
        LocalTime endTime,
        String location
) {
    static DueReminder from(Reminder reminder){
        Event event = reminder.getEvent();
        return new DueReminder(
                reminder.getId(),
                event.getId(),
                reminder.getFireAt(),
                event.getTitle(),
                event.getEventDate(),
                event.getStartTime(),
                event.getEndTime(),
                event.getLocation()
        );
    }
}
