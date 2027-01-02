package com.goblanch.ringo.core.reminder;

import java.time.Instant;
import java.time.LocalTime;

public record ReminderResponse(
        Long id,
        Long eventId,
        ReminderKind kind,
        Integer daysBefore,
        LocalTime remindTime,
        Integer minutesBefore,
        Instant fireAt,
        ReminderStatus status,
        Instant sentAt
) {
    public static ReminderResponse from(Reminder reminder){
        return new ReminderResponse(
                reminder.getId(),
                reminder.getEvent().getId(),
                reminder.getKind(),
                reminder.getDaysBefore(),
                reminder.getRemindTime(),
                reminder.getMinutesBefore(),
                reminder.getFireAt(),
                reminder.getStatus(),
                reminder.getSentAt()
        );
    }
}
