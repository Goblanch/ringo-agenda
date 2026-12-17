package com.goblanch.ringo.core.event;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EventController.class)
class EventControllerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 18);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EventService service;

    // ---------- POST /events ----------

    @Test
    void create_withValidBody_returns201AndEvent() throws Exception {
        Event saved = eventWithId(1L, "Exam", LocalTime.of(10, 0), LocalTime.of(12, 0));
        when(service.create(any(), any(), any(), any(), any())).thenReturn(saved);

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Exam",
                                  "eventDate": "2026-12-18",
                                  "startTime": "10:00",
                                  "endTime": "12:00",
                                  "location": null
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.title").value("Exam"))
                .andExpect(jsonPath("$.eventDate").value("2026-12-18"))
                .andExpect(jsonPath("$.allDay").value(false));
    }

    @Test
    void create_withBlankTitle_returns400AndDoesNotCallService() throws Exception {
        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "", "eventDate": "2026-12-18" }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void create_withoutDate_returns400AndDoesNotCallService() throws Exception {
        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Exam" }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void create_whenServiceRejectsData_returns400WithDetail() throws Exception {
        when(service.create(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("endTime must be later than startTime"));

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Exam",
                                  "eventDate": "2026-12-18",
                                  "startTime": "12:00",
                                  "endTime": "10:00"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("endTime must be later than startTime"));
    }

    // ---------- GET /events/{id} ----------

    @Test
    void getById_whenExists_returns200AndEvent() throws Exception {
        when(service.getById(1L)).thenReturn(eventWithId(1L, "Exam", null, null));

        mockMvc.perform(get("/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.title").value("Exam"))
                .andExpect(jsonPath("$.allDay").value(true));
    }

    @Test
    void getById_whenNotFound_returns404ProblemDetail() throws Exception {
        when(service.getById(99L)).thenThrow(new EventNotFoundException(99L));

        mockMvc.perform(get("/events/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"));
    }

    // ---------- GET /events?from&to ----------

    @Test
    void listBetween_returns200AndList() throws Exception {
        when(service.listBetween(DATE, DATE.plusDays(6))).thenReturn(List.of(
                eventWithId(1L, "Exam", LocalTime.of(10, 0), null),
                eventWithId(2L, "Delivery", null, null)));

        mockMvc.perform(get("/events")
                        .param("from", "2026-12-18")
                        .param("to", "2026-12-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("Exam"))
                .andExpect(jsonPath("$[1].allDay").value(true));
    }

    @Test
    void listBetween_withWrongDateFormat_returns400() throws Exception {
        mockMvc.perform(get("/events")
                        .param("from", "18/12/2026")
                        .param("to", "2026-12-24"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void listBetween_withMissingParam_returns400() throws Exception {
        mockMvc.perform(get("/events").param("from", "2026-12-18"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    // ---------- GET /events/search ----------

    @Test
    void search_returns200AndMatches() throws Exception {
        when(service.search("exam")).thenReturn(List.of(eventWithId(1L, "Exam", null, null)));

        mockMvc.perform(get("/events/search").param("text", "exam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Exam"));
    }

    // ---------- PUT /events/{id} ----------

    @Test
    void update_withValidBody_returns200AndUpdatedEvent() throws Exception {
        when(service.update(any(), any(), any(), any(), any(), any()))
                .thenReturn(eventWithId(1L, "Final exam", null, null));

        mockMvc.perform(put("/events/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Final exam", "eventDate": "2026-12-19" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Final exam"));
    }

    @Test
    void update_whenNotFound_returns404() throws Exception {
        when(service.update(any(), any(), any(), any(), any(), any()))
                .thenThrow(new EventNotFoundException(99L));

        mockMvc.perform(put("/events/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Exam", "eventDate": "2026-12-19" }
                                """))
                .andExpect(status().isNotFound());
    }

    // ---------- DELETE /events/{id} ----------

    @Test
    void delete_whenExists_returns204() throws Exception {
        mockMvc.perform(delete("/events/1"))
                .andExpect(status().isNoContent());

        verify(service).delete(1L);
    }

    @Test
    void delete_whenNotFound_returns404() throws Exception {
        doThrow(new EventNotFoundException(99L)).when(service).delete(99L);

        mockMvc.perform(delete("/events/99"))
                .andExpect(status().isNotFound());
    }

    // ---------- GET /events/availability ----------

    @Test
    void availability_returns200WithConflictsAndAllDayEvents() throws Exception {
        Event tutoring = eventWithId(1L, "Tutoring", LocalTime.of(16, 30), LocalTime.of(17, 30));
        Event delivery = eventWithId(2L, "Delivery", null, null);
        when(service.checkAvailability(DATE, LocalTime.of(17, 0), LocalTime.of(18, 0)))
                .thenReturn(new Availability(false, List.of(tutoring), List.of(delivery)));

        mockMvc.perform(get("/events/availability")
                        .param("date", "2026-12-18")
                        .param("start", "17:00")
                        .param("end", "18:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].title").value("Tutoring"))
                .andExpect(jsonPath("$.allDayEvents[0].title").value("Delivery"));
    }

    @Test
    void availability_withWrongTimeFormat_returns400() throws Exception {
        mockMvc.perform(get("/events/availability")
                        .param("date", "2026-12-18")
                        .param("start", "5 PM")
                        .param("end", "18:00"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    // ---------- helpers ----------

    private Event eventWithId(Long id, String title, LocalTime start, LocalTime end) {
        Event event = new Event(title, DATE);
        event.setStartTime(start);
        event.setEndTime(end);
        // The entity has no setId (the database assigns it), so tests set it via reflection
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }
}