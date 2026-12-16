package com.goblanch.ringo.core.event;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record EventResponse(
        Long id,
        String title,
        LocalDate eventDate,
        LocalTime startTime,
        LocalTime endTime,
        String location,
        boolean allDay,
        Instant createdAt,
        Instant updatedAt
) {
    public static EventResponse from(Event event){
        return new EventResponse(
                event.getId(),
                event.getTitle(),
                event.getEventDate(),
                event.getStartTime(),
                event.getEndTime(),
                event.getLocation(),
                event.isAllDay(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }
}
