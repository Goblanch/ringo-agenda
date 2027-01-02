package com.goblanch.ringo.core.event;

import jakarta.annotation.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class EventService {

    private static final Duration DEFAULT_EVENT_DURATION = Duration.ofHours(1);

    private final EventRepository repository;
    private final ApplicationEventPublisher publisher;

    public EventService(EventRepository repository, ApplicationEventPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }

    @Transactional
    public Event create(
            String title, LocalDate eventDate,
            @Nullable LocalTime startTime,
            @Nullable LocalTime endTime,
            @Nullable String location){
        validate(title, eventDate, startTime, endTime, location);

        Event newEvent = new Event(title, eventDate);
        newEvent.setStartTime(startTime);
        newEvent.setEndTime(endTime);
        newEvent.setLocation(location);

        Event saved = repository.save(newEvent);
        publisher.publishEvent(new EventCreated(saved));
        return saved;
    }

    public Event getById(Long id){
        return repository.findById(id)
                .orElseThrow(() -> new EventNotFoundException(id));
    }

    public List<Event> listBetween(LocalDate from, LocalDate to){

        if (from == null || to == null){
            throw new IllegalArgumentException("Start date and end date cannot be null.");
        }

        if (from.isAfter(to)){
            throw new IllegalArgumentException(
                    "Start date (%s) must not be after end date (%s).".formatted(from, to));
        }
        return repository.findByEventDateBetweenOrderByEventDateAscStartTimeAsc(from, to);
    }

    public List<Event> search(String text){
        if (text == null || text.isBlank()){
            throw new IllegalArgumentException("Search text cannot be null or empty.");
        }

        return repository.findByTitleContainingIgnoreCaseOrderByEventDateAsc(text.strip());
    }

    @Transactional
    public Event update(Long id, String title, LocalDate eventDate,
                       @Nullable LocalTime startTime, @Nullable LocalTime endTime, @Nullable String location){

        validate(title, eventDate, startTime, endTime, location);
        Event event = getById(id);
        event.setTitle(title);
        event.setEventDate(eventDate);
        event.setStartTime(startTime);
        event.setEndTime(endTime);
        event.setLocation(location);

        publisher.publishEvent(new EventUpdated(event));
        return event;
    }

    @Transactional
    public void delete(Long id){
        repository.delete(getById(id));
    }

    public Availability checkAvailability(LocalDate date, LocalTime start, LocalTime end){
        if (date == null || start == null || end == null){
            throw new IllegalArgumentException("Date, start time and end time cannot be null.");
        }

        if (!end.isAfter(start)){
            throw new IllegalArgumentException(
                    "End time (%s) must be later than start time (%s).".formatted(end, start));
        }

        List<Event> events = repository.findByEventDateBetweenOrderByEventDateAscStartTimeAsc(date, date);

        List<Event> allDayEvents = events.stream()
                .filter(Event::isAllDay)
                .toList();

        List<Event> conflicts = events.stream()
                .filter(e -> !e.isAllDay())
                .filter(e -> overlaps(start, end, e.getStartTime(), effectiveEnd(e)))
                .toList();

        return new Availability(conflicts.isEmpty(), conflicts, allDayEvents);
    }

    private void validate(String title, LocalDate eventDate,
                          @Nullable LocalTime startTime, @Nullable LocalTime endTime, @Nullable String location){
        if (title == null || title.isBlank()){
            throw new IllegalArgumentException("Title cannot be empty.");
        }

        if (title.length() > Event.MAX_TEXT_LENGTH){
            throw new IllegalArgumentException("Title must contain at most " + Event.MAX_TEXT_LENGTH + " characters.");
        }

        if (eventDate == null){
            throw new IllegalArgumentException("Event date cannot be null.");
        }

        if (startTime == null && endTime != null){
            throw new IllegalArgumentException("An event cannot have an endTime if startTime is not set.");
        }

        if (startTime != null && endTime != null && !endTime.isAfter(startTime)){
            throw new IllegalArgumentException("endTime must be later than startTime");
        }

        if (location != null && location.length() > Event.MAX_TEXT_LENGTH){
            throw new IllegalArgumentException("Location must contain at most " + Event.MAX_TEXT_LENGTH + " characters.");
        }
    }

    private LocalTime effectiveEnd(Event event){
        if (event.getEndTime() != null){
            return event.getEndTime();
        }

        LocalTime end = event.getStartTime().plus(DEFAULT_EVENT_DURATION);

        // Comprobamos si ha pasado media noche
        return end.isBefore(event.getStartTime()) ? LocalTime.MAX : end;
    }

    private boolean overlaps(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB){
        return startA.isBefore(endB) && startB.isBefore(endA);
    }
}
