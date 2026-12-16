package com.goblanch.ringo.core.event;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequestMapping("/events")
public class EventController {

    private final EventService service;

    public EventController(EventService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse create(@Valid @RequestBody EventRequest request){
        Event event = service.create(
                request.title(),
                request.eventDate(),
                request.startTime(),
                request.endTime(),
                request.location()
        );

        return EventResponse.from(event);
    }

    @GetMapping("/{id}")
    public EventResponse getById(@PathVariable Long id){
        return EventResponse.from(service.getById(id));
    }

    @GetMapping
    public List<EventResponse> listBetween(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)LocalDate to){
        return service.listBetween(from, to).stream()
                .map(EventResponse::from)
                .toList();
    }

    @GetMapping("/search")
    public List<EventResponse> search(@RequestParam String text){
        return service.search(text).stream()
                .map(EventResponse::from)
                .toList();
    }

    @GetMapping("/availability")
    public AvailabilityResponse checkAvailability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)LocalDate date,
            @RequestParam @DateTimeFormat(pattern = "HH:mm")LocalTime start,
            @RequestParam @DateTimeFormat(pattern = "HH:mm")LocalTime end){
        return AvailabilityResponse.from(service.checkAvailability(date, start, end));
    }

    @PutMapping("/{id}")
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request){
        Event updated = service.update(
                id,
                request.title(),
                request.eventDate(),
                request.startTime(),
                request.endTime(),
                request.location()
        );

        return EventResponse.from(updated);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id){
        service.delete(id);
    }
}
