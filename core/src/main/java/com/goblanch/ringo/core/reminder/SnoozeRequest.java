package com.goblanch.ringo.core.reminder;

import java.time.LocalDateTime;

public record SnoozeRequest(Integer minutes, LocalDateTime until) {
}
