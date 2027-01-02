package com.goblanch.ringo.core.reminder;

import com.goblanch.ringo.core.event.Event;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;

@Entity
@Table(name = "reminders")
public class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id")
    private Event event;

    @Enumerated(EnumType.STRING)
    private ReminderKind kind;

    private Integer daysBefore;

    private LocalTime remindTime;

    private Integer minutesBefore;

    private Instant fireAt;

    @Enumerated(EnumType.STRING)
    private ReminderStatus status = ReminderStatus.PENDING;

    private Instant sentAt;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected Reminder() { }

    public Reminder(Event event, ReminderKind kind) {
        this.event = event;
        this.kind = kind;
    }

    public static Reminder daysBefore(Event event, int days, LocalTime time, ZoneId zone){
        if (days < 0){
            throw new IllegalArgumentException("Days before cannot be negative");
        }
        Reminder reminder = new Reminder(event, ReminderKind.DAYS_BEFORE);
        reminder.daysBefore = days;
        reminder.remindTime = time;
        reminder.recalculateFireAt(zone);
        return reminder;
    }

    public static Reminder minutesBefore(Event event, int minutes, ZoneId zone){
        if (minutes <= 0){
            throw new IllegalArgumentException("Minutes before must be positive");
        }
        if (event.isAllDay()){
            throw new IllegalArgumentException("An all-day event has no start time to count minutes from.");
        }
        Reminder reminder = new Reminder(event, ReminderKind.MINUTES_BEFORE);
        reminder.minutesBefore = minutes;
        reminder.recalculateFireAt(zone);
        return reminder;
    }

    public static Reminder absolute(Event event, Instant fireAt){
        Reminder reminder = new Reminder(event, ReminderKind.ABSOLUTE);
        reminder.fireAt = fireAt;
        return reminder;
    }

    public void recalculateFireAt(ZoneId zone){
        switch (kind){
            case DAYS_BEFORE -> fireAt = event.getEventDate()
                    .minusDays(daysBefore)
                    .atTime(remindTime)
                    .atZone(zone)
                    .toInstant();
            case MINUTES_BEFORE -> fireAt = event.getEventDate()
                    .atTime(event.getStartTime())
                    .minusMinutes(minutesBefore)
                    .atZone(zone)
                    .toInstant();
            case ABSOLUTE -> { }
        }
    }

    /**
     * Recalcula el fire time después de que cambie un evento (RF-28).
     * Un evento relativo ya enviado se dispara de nuevo si su nuevo tiempo
     * está por llegar.
     */
    public void reschedule(ZoneId zone, Instant now){
        if (kind == ReminderKind.ABSOLUTE){
            return;
        }
        recalculateFireAt(zone);
        if (status == ReminderStatus.SENT && fireAt.isAfter(now)){
            status = ReminderStatus.PENDING;
            sentAt = null;
        }
    }

    public Long getId() {
        return id;
    }

    public Event getEvent() {
        return event;
    }

    public ReminderKind getKind() {
        return kind;
    }

    public Integer getDaysBefore() {
        return daysBefore;
    }

    public LocalTime getRemindTime() {
        return remindTime;
    }

    public Integer getMinutesBefore() {
        return minutesBefore;
    }

    public Instant getFireAt() {
        return fireAt;
    }

    public ReminderStatus getStatus() {
        return status;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
