package com.goblanch.ringo.core.event;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findByEventDateBetweenOrderByEventDateAscStartTimeAsc(LocalDate from, LocalDate to);

    List<Event> findByTitleContainingIgnoreCaseOrderByEventDateAsc(String text);
}
