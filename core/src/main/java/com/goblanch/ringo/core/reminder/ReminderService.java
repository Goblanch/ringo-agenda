package com.goblanch.ringo.core.reminder;

import com.goblanch.ringo.core.event.Event;
import com.goblanch.ringo.core.event.EventService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReminderService {

    private final ReminderRepository repository;
    private final EventService eventService;
    private final Clock clock;

    public ReminderService(ReminderRepository repository, EventService eventService, Clock clock) {
        this.repository = repository;
        this.eventService = eventService;
        this.clock = clock;
    }

    // ---------- Crear reminders ----------

    @Transactional
    public Reminder addDaysBefore(Long eventId, int days, LocalTime time){
        Event event = eventService.getById(eventId);
        return saveIfInFuture(Reminder.daysBefore(event, days, time, clock.getZone()));
    }

    @Transactional
    public Reminder addMinutesBefore(Long eventId, int minutes){
        Event event = eventService.getById(eventId);
        return saveIfInFuture(Reminder.minutesBefore(event, minutes, clock.getZone()));
    }

    @Transactional
    public Reminder addAbsolute(Long eventId, Instant fireAt){
        Event event = eventService.getById(eventId);
        return saveIfInFuture(Reminder.absolute(event, fireAt));
    }

    // Evitar reminders en el pasado que se disparan al crearse
    private Reminder saveIfInFuture(Reminder reminder){
        if (!reminder.getFireAt().isAfter(clock.instant())){
            throw new IllegalArgumentException(
                    "The reminder would fire at %s, which is not in the future".formatted(reminder.getFireAt()));
        }
        return repository.save(reminder);
    }

    // ---------- Delivery -----------

    @Transactional
    public List<DueReminder> claimDue(){
        Instant now = clock.instant();
        List<DueReminder> claimed = new ArrayList<>();

        for (Reminder reminder : repository.findByStatusAndFireAtLessThanEqualOrderByFireAtAsc(ReminderStatus.PENDING, now)){
            // 0 significa que otro proceso lo pidió entre la query y esta actualización
            int changed = repository.changeStatus(
                    reminder.getId(), ReminderStatus.PENDING, ReminderStatus.SENDING, now);
            if (changed == 1){
                claimed.add(DueReminder.from(reminder));
            }
        }

        return claimed;
    }

    @Transactional
    public void markSent(Long reminderId){
        repository.markSent(reminderId, ReminderStatus.SENDING, ReminderStatus.SENT, clock.instant());
    }

    @Transactional
    public void release(Long reminderId){
        repository.changeStatus(reminderId, ReminderStatus.SENDING, ReminderStatus.PENDING, clock.instant());
    }

    @Transactional
    public int resetStuck(){
        return repository.resetStuck(ReminderStatus.SENDING, ReminderStatus.PENDING, clock.instant());
    }
}
