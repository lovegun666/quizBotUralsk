package org.example.quiz;

import org.example.quiz.model.Event;
import org.example.quiz.model.EventRegistration;
import org.example.quiz.model.User;
import org.example.quiz.service.EventService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

@Component
public class EventBot extends TelegramLongPollingBot {

    @Value("${telegram.bot.username}")
    private String botUsername;

    @Value("${telegram.bot.token}")
    private String botToken;

    @Value("${telegram.bot.admin.ids}")
    private String adminIdsString;

    private Set<Long> adminIds;

    private final EventService eventService;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    public EventBot(EventService eventService) {
        this.eventService = eventService;
    }

    private Set<Long> getAdminIds() {
        if (adminIds == null) {
            adminIds = new HashSet<>();
            if (adminIdsString != null && !adminIdsString.isEmpty()) {
                Arrays.stream(adminIdsString.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .forEach(id -> {
                            try {
                                adminIds.add(Long.parseLong(id));
                            } catch (NumberFormatException e) {
                                System.err.println("Invalid admin ID: " + id);
                            }
                        });
            }
        }
        return adminIds;
    }

    private boolean isAdmin(Long userId) {
        return getAdminIds().contains(userId);
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public String getBotToken() {
        return botToken;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasCallbackQuery()) {
            String data = update.getCallbackQuery().getData();
            Long chatId = update.getCallbackQuery().getMessage().getChatId();
            SendMessage response = new SendMessage();

            if(data.startsWith("/")) {
                response = handleCommand(data, update);
            }

            sendMessage(chatId, response);
        }
        if (update.hasMessage() && update.getMessage().hasText()) {
            String messageText = update.getMessage().getText();
            long chatId = update.getMessage().getChatId();

            SendMessage response = new SendMessage();

            if (messageText.startsWith("/")) {
                response = handleCommand(messageText, update);
            } else {
                response.setText("Use /help to see available commands.");
            }

            sendMessage(chatId, response);
        }
    }

    private SendMessage handleCommand(String command, Update update) {
        String[] parts = command.split(" ", 2);
        String cmd = parts[0].toLowerCase();

        org.telegram.telegrambots.meta.api.objects.User telegramUser;
        if(update.getMessage() != null) {
            telegramUser = update.getMessage().getFrom();
        }
        else {
            telegramUser = update.getCallbackQuery().getFrom();
        }
        User user = eventService.getOrCreateUser(
                telegramUser.getId(),
                telegramUser.getUserName(),
                telegramUser.getFirstName(),
                telegramUser.getLastName()
        );

        boolean isAdmin = isAdmin(telegramUser.getId());
        SendMessage message = new SendMessage();
        switch (cmd) {
            case "/start":
            case "/help":
                return getHelpMessage(isAdmin);

            case "/listevents":
                return listEvents();

            case "/event":
                if (parts.length < 2) {
                    message.setText("Usage: /event <event_id>");
                    return message;
                }
                return showEventDetails(parts[1]);

            case "/signup":
                if (parts.length < 2) {
                    message.setText("Usage: /signup <event_id>");
                    return message;
                }
                return signUpForEvent(parts[1], user);

            case "/cancel":
                if (parts.length < 2) {
                    message.setText("Usage: /cancel <event_id>");
                    return message;
                }
                return cancelRegistration(parts[1], user);

            case "/myevents":
                return showUserEvents(user);

            // Admin commands
            case "/createevent":
                if (!isAdmin) {
                    message.setText("❌ This command is only available to admins.");
                    return message;
                }
                if (parts.length < 2) {
                    message.setText("Usage: /createevent <title> | <description> | <date dd.MM.yyyy HH:mm> | <max_participants>");
                    return message;
                }
                return createEvent(parts[1]);

            case "/deleteevent":
                if (!isAdmin) {
                    message.setText("❌ This command is only available to admins.");
                    return message;
                }
                if (parts.length < 2) {
                    message.setText("Usage: /deleteevent <event_id>");
                    return message;
                }
                message.setText(deleteEvent(parts[1]));
                return message;

            default:
                message.setText("Unknown command. Use /help to see available commands.");
                return message;
        }
    }

    private SendMessage getHelpMessage(boolean isAdmin) {
        StringBuilder sb = new StringBuilder();
        sb.append("📋 Available Commands:\n\n");
        sb.append("/listevents - Show all upcoming events\n");
        sb.append("/event <id> - Show details and participants of an event\n");
        sb.append("/signup <id> - Sign up for an event\n");
        sb.append("/cancel <id> - Cancel your registration\n");
        sb.append("/myevents - Show your registered events\n");
        sb.append("/help - Show this help message\n");

        if (isAdmin) {
            sb.append("\n👑 Admin Commands:\n");
            sb.append("/createevent <title> | <desc> | <date> | <max>\n");
            sb.append("  Example: /createevent Meeting | Team sync | 25.12.2024 15:00 | 10\n");
            sb.append("/deleteevent <id> - Delete an event\n");
        }
        SendMessage message = new SendMessage();
        message.setText(sb.toString());
        return message;
    }

    private SendMessage listEvents() {
        List<Event> events = eventService.getUpcomingEvents();
        SendMessage message = new SendMessage();
        if (events.isEmpty()) {
            message.setText("📭 No upcoming events at the moment.");
            return message;
        }

        StringBuilder sb = new StringBuilder("📅 Upcoming Events:\n\n");
        List<List<InlineKeyboardButton>> keyboardRows = new ArrayList<>();

        for (Event event : events) {
            sb.append(String.format("🎯 Event ID: %d\n", event.getId()));
            sb.append(String.format("📌 %s\n", event.getTitle()));
            sb.append(String.format("📆 %s\n", event.getEventDate().format(DATE_FORMATTER)));
            sb.append(String.format("👥 Participants: %d", event.getParticipantCount()));

            if (event.getMaxParticipants() != null) {
                sb.append(String.format("/%d", event.getMaxParticipants()));
            }

            sb.append("\n");

            if (event.isFull()) {
                sb.append("❌ FULL\n");
            }

            sb.append("\n");

            InlineKeyboardButton registerButton = new InlineKeyboardButton();
            registerButton.setText("✅ Register");
            registerButton.setCallbackData("/signup " + event.getId()); // Will be handled in callback

            List<InlineKeyboardButton> row = new ArrayList<>();
            row.add(registerButton);
            keyboardRows.add(row);
        }

        sb.append("Use /event <id> to see details");

        message.setText(sb.toString());
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(keyboardRows);
        message.setReplyMarkup(markup);
        return message;
    }

    private SendMessage showEventDetails(String eventIdStr) {
        SendMessage message = new SendMessage();
        try {
            Long eventId = Long.parseLong(eventIdStr);
            Event event = eventService.getEventWithRegistrations(eventId).orElse(null);
            if (event == null) {
                message.setText("❌ Event not found.");
                return message;
            }

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("🎯 %s\n\n", event.getTitle()));
            sb.append(String.format("📆 Date: %s\n", event.getEventDate().format(DATE_FORMATTER)));

            if (event.getDescription() != null && !event.getDescription().isEmpty()) {
                sb.append(String.format("📝 %s\n\n", event.getDescription()));
            }

            List<EventRegistration> participants = eventService.getEventParticipants(event);
            sb.append(String.format("👥 Participants: %d", participants.size()));

            if (event.getMaxParticipants() != null) {
                sb.append(String.format("/%d", event.getMaxParticipants()));
            }
            sb.append("\n\n");

            if (!participants.isEmpty()) {
                sb.append("Registered users:\n");
                int count = 1;
                for (EventRegistration reg : participants) {
                    sb.append(String.format("%d. %s\n", count++, reg.getUser().getDisplayName()));
                }
            } else {
                sb.append("No participants yet. Be the first to sign up!\n");
            }

            sb.append(String.format("\nTo sign up: /signup %d", eventId));
            message.setText(sb.toString());
            return message;

        } catch (NumberFormatException e) {
            message.setText("❌ Invalid event ID. Please provide a number.");
            return message;
        }
    }

    private SendMessage signUpForEvent(String eventIdStr, User user) {
        SendMessage message = new SendMessage();
        try {
            Long eventId = Long.parseLong(eventIdStr);
            message.setText(eventService.signUpForEvent(eventId, user));
        } catch (NumberFormatException e) {
            message.setText("❌ Invalid event ID. Please provide a number.");
        }
        return message;
    }

    private SendMessage cancelRegistration(String eventIdStr, User user) {
        SendMessage message = new SendMessage();
        try {
            Long eventId = Long.parseLong(eventIdStr);
            message.setText(eventService.cancelRegistration(eventId, user));
        } catch (NumberFormatException e) {
            message.setText("❌ Invalid event ID. Please provide a number.");
        }
        return message;
    }

    private SendMessage showUserEvents(User user) {
        List<EventRegistration> registrations = eventService.getUserRegistrations(user);
        SendMessage message = new SendMessage();
        if (registrations.isEmpty()) {
            message.setText("📭 You haven't registered for any events yet.\n\nUse /listevents to see available events.");
            return message;
        }

        StringBuilder sb = new StringBuilder("📅 Your Registered Events:\n\n");

        LocalDateTime now = LocalDateTime.now();
        for (EventRegistration reg : registrations) {
            Event event = reg.getEvent();

            // Skip past events
            if (event.getEventDate().isBefore(now)) {
                continue;
            }

            sb.append(String.format("🎯 Event ID: %d\n", event.getId()));
            sb.append(String.format("📌 %s\n", event.getTitle()));
            sb.append(String.format("📆 %s\n", event.getEventDate().format(DATE_FORMATTER)));
            sb.append(String.format("✅ Registered on: %s\n",
                    reg.getRegisteredAt().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))));
            sb.append("\n");
        }

        if (sb.toString().equals("📅 Your Registered Events:\n\n")) {
            message.setText(sb.toString());
            return message;
        }

        sb.append("Use /cancel <id> to unregister from an event");
        message.setText(sb.toString());
        return message;
    }

    private SendMessage createEvent(String input) {
        SendMessage message = new SendMessage();
        try {
            String[] parts = input.split("\\|");
            if (parts.length < 4) {
                message.setText("❌ Invalid format. Use:\n/createevent <title> | <description> | <date dd.MM.yyyy HH:mm> | <max_participants>");
                return message;
            }

            String title = parts[0].trim();
            String description = parts.length > 1 ? parts[1].trim() : "";
            String dateStr = parts.length > 2 ? parts[2].trim() : "";
            Integer maxParticipants = null;
            String location = null;

            if (parts.length > 3 && !parts[3].trim().isEmpty()) {
                try {
                    maxParticipants = Integer.parseInt(parts[3].trim());
                } catch (NumberFormatException e) {
                    message.setText("❌ Invalid max participants number.");
                    return message;
                }
            }

            if (parts.length > 4 && !parts[4].trim().isEmpty()) {
                location = parts[4].trim();
            }

            LocalDateTime eventDate;
            try {
                eventDate = LocalDateTime.parse(dateStr, DATE_FORMATTER);
            } catch (DateTimeParseException e) {
                message.setText("❌ Invalid date format. Use: dd.MM.yyyy HH:mm (e.g., 25.12.2024 15:00)");
                return message;
            }

            if (eventDate.isBefore(LocalDateTime.now())) {
                message.setText("❌ Invalid date format. Use: dd.MM.yyyy HH:mm (e.g., 25.12.2024 15:00)");
                return message;
            }

            Event event = eventService.createEvent(title, description, eventDate, maxParticipants, location);

            message.setText(String.format(
                    "✅ Event created successfully!\n\n" +
                            "🎯 Event ID: %d\n" +
                            "📌 %s\n" +
                            "📆 %s\n" +
                            "👥 Max participants: %s",
                    event.getId(),
                    event.getTitle(),
                    event.getEventDate().format(DATE_FORMATTER),
                    maxParticipants != null ? maxParticipants : "Unlimited"
            ));
            return message;

        } catch (Exception e) {
            message.setText("❌ Error creating event: " + e.getMessage());
            return message;
        }
    }

    private String deleteEvent(String eventIdStr) {
        try {
            Long eventId = Long.parseLong(eventIdStr);

            if (eventService.deleteEvent(eventId)) {
                return "✅ Event deleted successfully.";
            } else {
                return "❌ Event not found.";
            }

        } catch (NumberFormatException e) {
            return "❌ Invalid event ID. Please provide a number.";
        }
    }

    private void sendMessage(long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(text);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private void sendMessage(long chatId, SendMessage message) {
        message.setChatId(chatId);
        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }
}
