package org.example.quiz.repository;

import org.example.quiz.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface EventRepository extends JpaRepository<Event, Long> {
    @Query("SELECT DISTINCT e FROM Event e LEFT JOIN FETCH e.registrations WHERE e.eventDate > :date ORDER BY e.eventDate ASC")
    List<Event> findByEventDateAfterOrderByEventDateAsc(LocalDateTime date);
    
    @Query("SELECT e FROM Event e LEFT JOIN FETCH e.registrations WHERE e.id = :id")
    Optional<Event> findByIdWithRegistrations(Long id);

    @Query("SELECT e FROM Event e WHERE e.eventDate BETWEEN :start AND :end AND e.reminderSent = false")
    List<Event> findEventsForReminder(LocalDateTime start, LocalDateTime end);
}
