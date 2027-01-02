package com.goblanch.ringo.core.reminder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {

    List<Reminder> findByStatusAndFireAtLessThanEqualOrderByFireAtAsc(ReminderStatus status, Instant now);

    List<Reminder> findByEventId(Long eventId);

    List<Reminder> findByEventIdOrderByFireAtAsc(Long eventId);

    // devuelve 1 si la llamada hizo el cambio y 0 si el reminder no estaba con status from
    @Modifying
    @Query("""
            UPDATE Reminder r
            SET r.status = :to, r.updatedAt = :now
            WHERE r.id = :id AND r.status = :from
            """)
    int changeStatus(@Param("id") Long id,
                     @Param("from") ReminderStatus from,
                     @Param("to") ReminderStatus to,
                     @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Reminder r
            SET r.status = :sent, r.sentAt = :now, r.updatedAt = :now
            WHERE r.id = :id AND r.status = :sending
            """)
    int markSent(@Param("id") Long id,
                 @Param("sending") ReminderStatus sending,
                 @Param("sent") ReminderStatus sent,
                 @Param("now") Instant now);

    // En arranque: los reminders que se han quedado en SENDING por crash, vuelven a PENDING
    @Modifying
    @Query("""
            UPDATE Reminder r
            SET r.status = :pending, r.updatedAt = :now
            WHERE r.status = :sending
            """)
    int resetStuck(@Param("sending") ReminderStatus sending,
                   @Param("pending") ReminderStatus pending,
                   @Param("now") Instant now);
}
