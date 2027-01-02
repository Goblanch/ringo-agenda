package com.goblanch.ringo.core.reminder;

import jakarta.annotation.Nullable;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ReminderController {

    private final ReminderService service;

    public ReminderController(ReminderService service){
        this.service = service;
    }

    @PostMapping("/events/{eventId}/reminders")
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse create(@PathVariable Long eventId, @Valid @RequestBody ReminderRequest request){
        Reminder reminder = switch (request.kind()){
            case DAYS_BEFORE -> service.addDaysBefore(
                    eventId, required(request.daysBefore(), "daysBefore"), request.remindTime());
            case MINUTES_BEFORE -> service.addMinutesBefore(
                    eventId, required(request.minutesBefore(), "minutesBefore"));
            case ABSOLUTE -> service.addAbsolute(
                    eventId, required(request.remindAt(), "remindAt"));
        };
        return ReminderResponse.from(reminder);
    }

    @GetMapping("/events/{eventId}/reminders")
    public List<ReminderResponse> listForEvent(@PathVariable Long eventId){
        return service.listForEvent(eventId).stream()
                .map(ReminderResponse::from)
                .toList();
    }

    @GetMapping("/reminders/{id}")
    public ReminderResponse getById(@PathVariable Long id){
        return ReminderResponse.from(service.getById(id));
    }

    @DeleteMapping("/reminders/{id}")
    public void delete(@PathVariable Long id){
        service.delete(id);
    }

    @PostMapping("/reminders/{id}/snooze")
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse snooze(@PathVariable Long id, @RequestBody SnoozeRequest request){
        return ReminderResponse.from(service.snooze(id, request.minutes(), request.until()));
    }

    private static <T> T required(@Nullable T value, String field){
        if (value == null){
            throw new IllegalArgumentException(field + " is required for this kind of reminder.");
        }
        return value;
    }
}
