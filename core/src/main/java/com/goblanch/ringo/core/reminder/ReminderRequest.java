package com.goblanch.ringo.core.reminder;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.time.LocalTime;

public record ReminderRequest(
        @NotNull
        ReminderKind kind,

        Integer daysBefore,
        LocalTime remindTime,
        Integer minutesBefore,
        LocalDateTime remindAt
) {
}
