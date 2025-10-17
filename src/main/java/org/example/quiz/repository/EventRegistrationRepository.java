package org.example.quiz.repository;

import org.example.quiz.model.Event;
import org.example.quiz.model.EventRegistration;
import org.example.quiz.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EventRegistrationRepository extends JpaRepository<EventRegistration, Long> {
    boolean existsByUserAndEvent(User user, Event event);

    Optional<EventRegistration> findByUserAndEvent(User user, Event event);

    List<EventRegistration> findByEventOrderByRegisteredAtAsc(Event event);

    @Query("SELECT er FROM EventRegistration er JOIN FETCH er.event e WHERE er.user = :user ORDER BY e.eventDate ASC")
    List<EventRegistration> findByUserOrderByEventEventDateAsc(User user);
}
