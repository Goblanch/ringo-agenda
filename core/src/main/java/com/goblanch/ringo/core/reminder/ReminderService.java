package com.goblanch.ringo.core.reminder;

import com.goblanch.ringo.core.event.Event;
import com.goblanch.ringo.core.event.EventService;
import com.goblanch.ringo.core.event.EventCreated;
import com.goblanch.ringo.core.event.EventUpdated;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.event.EventListener;

import jakarta.annotation.Nullable;
import java.time.Duration;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    private static final int DEFAULT_DAYS_BEFORE = 1;
    private static final LocalTime DEFAULT_REMIND_TIME = LocalTime.of(9, 0);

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
    public Reminder addDaysBefore(Long eventId, int days, @Nullable LocalTime time){
        Event event = eventService.getById(eventId);
        LocalTime remindTime = time != null ? time : DEFAULT_REMIND_TIME;
        return saveIfInFuture(Reminder.daysBefore(event, days, remindTime, clock.getZone()));
    }

    @Transactional
    public Reminder addMinutesBefore(Long eventId, int minutes){
        Event event = eventService.getById(eventId);
        return saveIfInFuture(Reminder.minutesBefore(event, minutes, clock.getZone()));
    }

    @Transactional
    public Reminder addAbsolute(Long eventId, LocalDateTime remindAt){
        Event event = eventService.getById(eventId);
        return saveIfInFuture(Reminder.absolute(event, remindAt.atZone(clock.getZone()).toInstant()));
    }

    // Evitar reminders en el pasado que se disparan al crearse
    private Reminder saveIfInFuture(Reminder reminder){
        if (!reminder.getFireAt().isAfter(clock.instant())){
            throw new IllegalArgumentException(
                    "The reminder would fire at %s, which is not in the future".formatted(reminder.getFireAt()));
        }
        return repository.save(reminder);
    }

    // ---------- Querying, borrar y posponer ---------

    @Transactional(readOnly = true)
    public Reminder getById(Long id){
        return repository.findById(id)
                .orElseThrow(() -> new ReminderNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<Reminder> listForEvent(Long eventId){
        eventService.getById(eventId);
        return repository.findByEventIdOrderByFireAtAsc(eventId);
    }

    @Transactional
    public void delete(Long id){
        repository.delete(getById(id));
    }

    /**
     * RF-26: un nuevo recordatorio ABSOLUTE para el mismo evento, ya sea algunos
     * minutos desde ahora o un tiempo específico. El reminder original se queda
     * como está.
     * */
    @Transactional
    public Reminder snooze(Long id, @Nullable Integer minutes, @Nullable LocalDateTime until){
        if ((minutes == null) == (until == null)){
            throw new IllegalArgumentException("Give either minutes or until, not both.");
        }
        if (minutes != null && minutes <= 0){
            throw new IllegalArgumentException("Minutes must be positive.");
        }

        Reminder original = getById(id);
        Instant fireAt = minutes != null
                ? clock.instant().plus(Duration.ofMinutes(minutes))
                : until.atZone(clock.getZone()).toInstant();

        return saveIfInFuture(Reminder.absolute(original.getEvent(), fireAt));
    }

    // ---------- Reaccionar a cambios en eventos ----------

    @EventListener
    public void onEventCreated(EventCreated created){
        Reminder reminder = Reminder.daysBefore(
                created.event(), DEFAULT_DAYS_BEFORE, DEFAULT_REMIND_TIME, clock.getZone());

        if (reminder.getFireAt().isAfter(clock.instant())){
            repository.save(reminder);
        }else{
            log.info("Default reminder for event {} skipped: it would be in the past", created.event().getId());
        }
    }

    @EventListener
    public void onEventUpdated(EventUpdated updated){
        Instant now = clock.instant();

        for (Reminder reminder : repository.findByEventId(updated.event().getId())){
            if (reminder.getKind() == ReminderKind.MINUTES_BEFORE && updated.event().isAllDay()){
                repository.delete(reminder);
                log.info("Reminder {} deleted: event {} is now all-day", reminder.getId(), updated.event().getId());
            } else {
                reminder.reschedule(clock.getZone(), now);
            }
        }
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
