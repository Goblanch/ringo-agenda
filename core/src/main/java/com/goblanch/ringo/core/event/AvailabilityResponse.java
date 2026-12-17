package com.goblanch.ringo.core.event;

import java.util.List;

public record AvailabilityResponse(
        boolean available,
        List<EventResponse> conflicts,
        List<EventResponse> allDayEvents
) {
    public static AvailabilityResponse from(Availability availability){
        return new AvailabilityResponse(
                availability.available(),
                availability.conflicts().stream()
                        .map(EventResponse::from)
                        .toList(),
                availability.allDayEvents().stream()
                        .map(EventResponse::from)
                        .toList()
        );
    }
}
