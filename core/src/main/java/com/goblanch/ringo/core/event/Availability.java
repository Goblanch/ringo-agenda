package com.goblanch.ringo.core.event;

import java.util.List;

public record Availability(
        boolean available,
        List<Event> conflicts,
        List<Event> allDayEvents
) {
}
