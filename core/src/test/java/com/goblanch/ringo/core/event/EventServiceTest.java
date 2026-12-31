package com.goblanch.ringo.core.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 18);

    @Mock
    private EventRepository repository;

    @Mock
    private ApplicationEventPublisher publisher;

    @InjectMocks
    private EventService service;

    // ---------- create ----------

    @Test
    void create_withValidData_savesAndReturnsEvent() {
        when(repository.save(any(Event.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Event result = service.create("Exam", DATE, LocalTime.of(10, 0), LocalTime.of(12, 0), "Room 3.2");

        assertThat(result.getTitle()).isEqualTo("Exam");
        assertThat(result.getEventDate()).isEqualTo(DATE);
        assertThat(result.getStartTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(result.getEndTime()).isEqualTo(LocalTime.of(12, 0));
        assertThat(result.getLocation()).isEqualTo("Room 3.2");
        assertThat(result.isAllDay()).isFalse();
        verify(repository).save(any(Event.class));
    }

    @Test
    void create_withoutTimes_createsAllDayEvent() {
        when(repository.save(any(Event.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Event result = service.create("Delivery", DATE, null, null, null);

        assertThat(result.isAllDay()).isTrue();
    }

    @Test
    void create_withBlankTitle_throwsAndDoesNotSave() {
        assertThatThrownBy(() -> service.create("   ", DATE, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_withTitleTooLong_throwsAndDoesNotSave() {
        String longTitle = "a".repeat(Event.MAX_TEXT_LENGTH + 1);

        assertThatThrownBy(() -> service.create(longTitle, DATE, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_withoutDate_throwsAndDoesNotSave() {
        assertThatThrownBy(() -> service.create("Exam", null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_withEndTimeButNoStartTime_throwsAndDoesNotSave() {
        assertThatThrownBy(() -> service.create("Exam", DATE, null, LocalTime.of(12, 0), null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_withEndTimeBeforeStartTime_throwsAndDoesNotSave() {
        assertThatThrownBy(() ->
                service.create("Exam", DATE, LocalTime.of(12, 0), LocalTime.of(10, 0), null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_withEndTimeEqualToStartTime_throwsAndDoesNotSave() {
        assertThatThrownBy(() ->
                service.create("Exam", DATE, LocalTime.of(10, 0), LocalTime.of(10, 0), null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    // ---------- getById ----------

    @Test
    void getById_whenEventExists_returnsIt() {
        Event event = new Event("Exam", DATE);
        when(repository.findById(1L)).thenReturn(Optional.of(event));

        Event result = service.getById(1L);

        assertThat(result).isSameAs(event);
    }

    @Test
    void getById_whenEventDoesNotExist_throwsEventNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(EventNotFoundException.class);
    }

    // ---------- listBetween ----------

    @Test
    void listBetween_withValidRange_returnsRepositoryResult() {
        Event event = new Event("Exam", DATE);
        LocalDate from = DATE.minusDays(3);
        LocalDate to = DATE.plusDays(3);
        when(repository.findByEventDateBetweenOrderByEventDateAscStartTimeAsc(from, to))
                .thenReturn(List.of(event));

        List<Event> result = service.listBetween(from, to);

        assertThat(result).containsExactly(event);
    }

    @Test
    void listBetween_withSameDate_isAllowed() {
        when(repository.findByEventDateBetweenOrderByEventDateAscStartTimeAsc(DATE, DATE))
                .thenReturn(List.of());

        List<Event> result = service.listBetween(DATE, DATE);

        assertThat(result).isEmpty();
    }

    @Test
    void listBetween_withFromAfterTo_throws() {
        assertThatThrownBy(() -> service.listBetween(DATE.plusDays(1), DATE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listBetween_withNullDate_throws() {
        assertThatThrownBy(() -> service.listBetween(null, DATE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------- search ----------

    @Test
    void search_withBlankText_throws() {
        assertThatThrownBy(() -> service.search("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void search_withNullText_throws() {
        assertThatThrownBy(() -> service.search(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------- update ----------

    @Test
    void update_withValidData_changesFields() {
        Event event = new Event("Exam", DATE);
        when(repository.findById(1L)).thenReturn(Optional.of(event));

        Event result = service.update(1L, "Final exam", DATE.plusDays(1),
                LocalTime.of(9, 0), LocalTime.of(11, 0), "Room 1.1");

        assertThat(result.getTitle()).isEqualTo("Final exam");
        assertThat(result.getEventDate()).isEqualTo(DATE.plusDays(1));
        assertThat(result.getStartTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(result.getEndTime()).isEqualTo(LocalTime.of(11, 0));
        assertThat(result.getLocation()).isEqualTo("Room 1.1");
    }

    @Test
    void update_whenEventDoesNotExist_throwsEventNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, "Exam", DATE, null, null, null))
                .isInstanceOf(EventNotFoundException.class);
    }

    @Test
    void update_withInvalidData_throwsAndDoesNotTouchEvent() {
        assertThatThrownBy(() -> service.update(1L, "", DATE, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).findById(any());
    }

    // ---------- delete ----------

    @Test
    void delete_whenEventExists_deletesIt() {
        Event event = new Event("Exam", DATE);
        when(repository.findById(1L)).thenReturn(Optional.of(event));

        service.delete(1L);

        verify(repository).delete(event);
    }

    @Test
    void delete_whenEventDoesNotExist_throwsAndDeletesNothing() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(EventNotFoundException.class);

        verify(repository, never()).delete(any());
    }

    // ---------- checkAvailability ----------

    @Test
    void checkAvailability_whenNoEvents_isAvailable() {
        givenEventsOnDate();

        Availability result = service.checkAvailability(DATE, LocalTime.of(17, 0), LocalTime.of(18, 0));

        assertThat(result.available()).isTrue();
        assertThat(result.conflicts()).isEmpty();
        assertThat(result.allDayEvents()).isEmpty();
    }

    @Test
    void checkAvailability_whenSlotOverlapsEvent_isNotAvailable() {
        Event tutoring = timedEvent("Tutoring", LocalTime.of(16, 30), LocalTime.of(17, 30));
        givenEventsOnDate(tutoring);

        Availability result = service.checkAvailability(DATE, LocalTime.of(17, 0), LocalTime.of(18, 0));

        assertThat(result.available()).isFalse();
        assertThat(result.conflicts()).containsExactly(tutoring);
    }

    @Test
    void checkAvailability_whenSlotStartsExactlyWhenEventEnds_isAvailable() {
        givenEventsOnDate(timedEvent("Tutoring", LocalTime.of(16, 30), LocalTime.of(17, 30)));

        Availability result = service.checkAvailability(DATE, LocalTime.of(17, 30), LocalTime.of(18, 30));

        assertThat(result.available()).isTrue();
    }

    @Test
    void checkAvailability_whenSlotEndsExactlyWhenEventStarts_isAvailable() {
        givenEventsOnDate(timedEvent("Tutoring", LocalTime.of(16, 30), LocalTime.of(17, 30)));

        Availability result = service.checkAvailability(DATE, LocalTime.of(15, 30), LocalTime.of(16, 30));

        assertThat(result.available()).isTrue();
    }

    @Test
    void checkAvailability_whenSlotIsInsideEvent_isNotAvailable() {
        Event exam = timedEvent("Exam", LocalTime.of(9, 0), LocalTime.of(13, 0));
        givenEventsOnDate(exam);

        Availability result = service.checkAvailability(DATE, LocalTime.of(10, 0), LocalTime.of(11, 0));

        assertThat(result.available()).isFalse();
        assertThat(result.conflicts()).containsExactly(exam);
    }

    @Test
    void checkAvailability_whenEventHasNoEndTime_assumesDefaultDuration() {
        Event dentist = timedEvent("Dentist", LocalTime.of(19, 0), null);
        givenEventsOnDate(dentist);

        Availability result = service.checkAvailability(DATE, LocalTime.of(19, 30), LocalTime.of(20, 0));

        assertThat(result.available()).isFalse();
        assertThat(result.conflicts()).containsExactly(dentist);
    }

    @Test
    void checkAvailability_whenSlotStartsAfterDefaultDuration_isAvailable() {
        givenEventsOnDate(timedEvent("Dentist", LocalTime.of(19, 0), null));

        Availability result = service.checkAvailability(DATE, LocalTime.of(20, 0), LocalTime.of(21, 0));

        assertThat(result.available()).isTrue();
    }

    @Test
    void checkAvailability_whenEventWithoutEndIsNearMidnight_doesNotWrapAround() {
        Event lateEvent = timedEvent("Late call", LocalTime.of(23, 30), null);
        givenEventsOnDate(lateEvent);

        Availability result = service.checkAvailability(DATE, LocalTime.of(23, 45), LocalTime.of(23, 59));

        assertThat(result.available()).isFalse();
        assertThat(result.conflicts()).containsExactly(lateEvent);
    }

    @Test
    void checkAvailability_allDayEventsDoNotBlockButAreReported() {
        Event delivery = new Event("Delivery", DATE);
        givenEventsOnDate(delivery);

        Availability result = service.checkAvailability(DATE, LocalTime.of(17, 0), LocalTime.of(18, 0));

        assertThat(result.available()).isTrue();
        assertThat(result.conflicts()).isEmpty();
        assertThat(result.allDayEvents()).containsExactly(delivery);
    }

    @Test
    void checkAvailability_withEndBeforeStart_throws() {
        assertThatThrownBy(() ->
                service.checkAvailability(DATE, LocalTime.of(18, 0), LocalTime.of(17, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void checkAvailability_withNullArgument_throws() {
        assertThatThrownBy(() -> service.checkAvailability(DATE, null, LocalTime.of(17, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------- helpers ----------

    private Event timedEvent(String title, LocalTime start, LocalTime end) {
        Event event = new Event(title, DATE);
        event.setStartTime(start);
        event.setEndTime(end);
        return event;
    }

    private void givenEventsOnDate(Event... events) {
        when(repository.findByEventDateBetweenOrderByEventDateAscStartTimeAsc(DATE, DATE))
                .thenReturn(List.of(events));
    }
}