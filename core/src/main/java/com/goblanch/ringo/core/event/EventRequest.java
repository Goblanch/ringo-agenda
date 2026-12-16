package com.goblanch.ringo.core.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record EventRequest(
        @NotBlank
        @Size(max = Event.MAX_TEXT_LENGTH)
        String title,

        @NotNull
        LocalDate eventDate,

        LocalTime startTime,

        LocalTime endTime,

        @Size(max = Event.MAX_TEXT_LENGTH)
        String location
) {
}
