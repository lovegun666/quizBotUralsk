package org.example.quiz.service;

import jakarta.transaction.Transactional;
import org.example.quiz.model.Event;
import org.example.quiz.model.EventRegistration;
import org.example.quiz.model.User;
import org.example.quiz.repository.EventRegistrationRepository;
import org.example.quiz.repository.EventRepository;
import org.example.quiz.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final EventRegistrationRepository registrationRepository;

    public EventService(EventRepository eventRepository,
                        UserRepository userRepository,
                        EventRegistrationRepository registrationRepository) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.registrationRepository = registrationRepository;
    }

    public List<Event> getUpcomingEvents() {
        return eventRepository.findByEventDateAfterOrderByEventDateAsc(LocalDateTime.now());
    }

    public Optional<Event> getEventById(Long eventId) {
        return eventRepository.findById(eventId);
    }

    public Optional<Event> getEventWithRegistrations(Long eventId) {
        return eventRepository.findByIdWithRegistrations(eventId);
    }

    @Transactional
    public User getOrCreateUser(Long telegramUserId, String username, String firstName, String lastName) {
        return userRepository.findByTelegramUserId(telegramUserId)
                .orElseGet(() -> {
                    User newUser = new User();
                    newUser.setTelegramUserId(telegramUserId);
                    newUser.setUsername(username);
                    newUser.setFirstName(firstName);
                    newUser.setLastName(lastName);
                    return userRepository.save(newUser);
                });
    }

    @Transactional
    public String signUpForEvent(Long eventId, User user) {
        Optional<Event> eventOpt = eventRepository.findById(eventId);

        if (eventOpt.isEmpty()) {
            return "❌ Event not found.";
        }

        Event event = eventOpt.get();

        // Check if already registered
        if (registrationRepository.existsByUserAndEvent(user, event)) {
            return "⚠️ You are already registered for this event.";
        }

        // Check if event is full
        if (event.isFull()) {
            return "❌ Sorry, this event is full.";
        }

        // Create registration
        EventRegistration registration = new EventRegistration();
        registration.setUser(user);
        registration.setEvent(event);
        registrationRepository.save(registration);

        return "✅ Successfully registered for: " + event.getTitle();
    }

    @Transactional
    public String cancelRegistration(Long eventId, User user) {
        Optional<Event> eventOpt = eventRepository.findById(eventId);

        if (eventOpt.isEmpty()) {
            return "❌ Event not found.";
        }

        Event event = eventOpt.get();
        Optional<EventRegistration> registrationOpt =
                registrationRepository.findByUserAndEvent(user, event);

        if (registrationOpt.isEmpty()) {
            return "⚠️ You are not registered for this event.";
        }

        registrationRepository.delete(registrationOpt.get());
        return "✅ Registration cancelled for: " + event.getTitle();
    }

    public List<EventRegistration> getEventParticipants(Event event) {
        return registrationRepository.findByEventOrderByRegisteredAtAsc(event);
    }

    @Transactional
    public Event createEvent(String title, String description, LocalDateTime eventDate, Integer maxParticipants, String location) {
        Event event = new Event();
        event.setTitle(title);
        event.setDescription(description);
        event.setEventDate(eventDate);
        event.setMaxParticipants(maxParticipants);
        event.setLocation(location);
        return eventRepository.save(event);
    }

    @Transactional
    public boolean deleteEvent(Long eventId) {
        if (eventRepository.existsById(eventId)) {
            eventRepository.deleteById(eventId);
            return true;
        }
        return false;
    }

    public List<EventRegistration> getUserRegistrations(User user) {
        return registrationRepository.findByUserOrderByEventEventDateAsc(user);
    }

    public List<Event> getEventsNeedingReminder(int minutesBefore) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = now.plusMinutes(minutesBefore - 5);
        LocalDateTime end = now.plusMinutes(minutesBefore + 5);
        return eventRepository.findEventsForReminder(start, end);
    }

    @Transactional
    public void markReminderSent(Event event) {
        event.setReminderSent(true);
        eventRepository.save(event);
    }
}
