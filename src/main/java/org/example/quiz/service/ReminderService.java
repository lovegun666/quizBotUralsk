package org.example.quiz.service;

import org.example.quiz.EventBot;
import org.example.quiz.model.Event;
import org.example.quiz.model.EventRegistration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class ReminderService {
    private final EventService eventService;
    private final EventBot eventBot;

    @Value("${event.reminder.minutes}")
    private int reminderMinutes;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    public ReminderService(EventService eventService, EventBot eventBot) {
        this.eventService = eventService;
        this.eventBot = eventBot;
    }

    @Scheduled(fixedRate = 5000) // Check every 5 minutes
    public void sendEventReminders() {
        List<Event> events = eventService.getEventsNeedingReminder(reminderMinutes);

        for (Event event : events) {
            sendRemindersForEvent(event);
            eventService.markReminderSent(event);
        }
    }

    private void sendRemindersForEvent(Event event) {
        List<EventRegistration> registrations = eventService.getEventParticipants(event);

        String message = String.format(
                "🔔 Reminder: Event starting soon!\n\n" +
                        "📌 %s\n" +
                        "📆 %s\n" +
                        "⏰ Starting in %d minutes!",
                event.getTitle(),
                event.getEventDate().format(DATE_FORMATTER),
                reminderMinutes
        );

        if (event.getDescription() != null && !event.getDescription().isEmpty()) {
            message += "\n\n📝 " + event.getDescription();
        }

        for (EventRegistration registration : registrations) {
            Long telegramUserId = registration.getUser().getTelegramUserId();
            sendReminderMessage(telegramUserId, message);
        }
    }

    private void sendReminderMessage(Long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(text);

        try {
            eventBot.execute(message);
        } catch (TelegramApiException e) {
            System.err.println("Failed to send reminder to user " + chatId + ": " + e.getMessage());
        }
    }
}
