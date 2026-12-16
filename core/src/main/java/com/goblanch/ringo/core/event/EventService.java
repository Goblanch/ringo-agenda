package com.goblanch.ringo.core.event;

import jakarta.annotation.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class EventService {

    private static final int MAX_TEXT_LENGTH = 200;

    private final EventRepository repository;

    public EventService(EventRepository repository) {
        this.repository = repository;
    }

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

        return repository.save(newEvent);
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

        return event;
    }

    @Transactional
    public void delete(Long id){
        repository.delete(getById(id));
    }

    private void validate(String title, LocalDate eventDate,
                          @Nullable LocalTime startTime, @Nullable LocalTime endTime, @Nullable String location){
        if (title == null || title.isBlank()){
            throw new IllegalArgumentException("Title cannot be empty.");
        }

        if (title.length() > MAX_TEXT_LENGTH){
            throw new IllegalArgumentException("Title must contain at most " + MAX_TEXT_LENGTH + " characters.");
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

        if (location != null && location.length() > MAX_TEXT_LENGTH){
            throw new IllegalArgumentException("Location must contain at most " + MAX_TEXT_LENGTH + " characters.");
        }
    }
}
