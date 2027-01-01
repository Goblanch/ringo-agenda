package com.goblanch.ringo.core.reminder;

public class ReminderNotFoundException extends RuntimeException {
    public ReminderNotFoundException(Long id) {
        super("Reminder with id " + id + " not found.");
    }
}
