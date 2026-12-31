package com.techyuva.model;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Model representing a pet feeding reminder stored in Cloud Firestore:
 * feeding_reminders/{reminderId}.
 */
public class FeedingReminder {

    public static final String COLLECTION_FEEDING_REMINDERS = "feeding_reminders";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US);
    private static final DateTimeFormatter STORAGE_TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final String reminderId;
    private final String userId;
    private final String petName;
    private final String animalType;
    private final String feedingDate;         // yyyy-MM-dd
    private final String feedingTime;         // HH:mm (24-hour canonical for exact scheduling)
    private final String foodType;
    private final String foodQuantity;
    private final String specialInstructions;
    private final String status;              // PENDING | COMPLETED | CANCELLED
    private final String photoPath;
    private final String createdAt;
    private final String updatedAt;
    private final String completedAt;

    public FeedingReminder(
            String reminderId, String userId, String petName, String animalType,
            String feedingDate, String feedingTime, String foodType, String foodQuantity,
            String specialInstructions, String status, String photoPath,
            String createdAt, String updatedAt, String completedAt
    ) {
        this.reminderId = s(reminderId);
        this.userId = s(userId);
        this.petName = s(petName);
        this.animalType = s(animalType);
        this.feedingDate = s(feedingDate);
        this.feedingTime = normalizeTime24(feedingTime);
        this.foodType = s(foodType);
        this.foodQuantity = s(foodQuantity);
        this.specialInstructions = s(specialInstructions);
        this.status = normalizeStatus(status);
        this.photoPath = !s(photoPath).isBlank() ? s(photoPath)
                : ("Cat".equalsIgnoreCase(this.animalType)
                ? "/assets/img/adoption/misty.jpg" : "/assets/img/adoption/charlie.jpg");
        this.createdAt = s(createdAt);
        this.updatedAt = s(updatedAt);
        this.completedAt = s(completedAt);
    }

    public static FeedingReminder newPending(
            String userId, String petName, String animalType,
            LocalDate date, LocalTime time, String foodType,
            String foodQuantity, String specialInstructions
    ) {
        return new FeedingReminder(
                generateId(), userId, petName, animalType,
                date.toString(), time.format(STORAGE_TIME),
                foodType, foodQuantity, specialInstructions,
                STATUS_PENDING, null, null, null, null);
    }

    public static String generateId() {
        StringBuilder sb = new StringBuilder("JM-FR-");
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) return STATUS_PENDING;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "COMPLETED", "FED", "DONE" -> STATUS_COMPLETED;
            case "CANCELLED", "CANCELED" -> STATUS_CANCELLED;
            default -> STATUS_PENDING;
        };
    }

    public static String normalizeTime24(String raw) {
        if (raw == null || raw.isBlank()) return "08:00";
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        try {
            if (trimmed.endsWith("AM") || trimmed.endsWith("PM")) {
                return LocalTime.parse(trimmed, DISPLAY_TIME).format(STORAGE_TIME);
            }
            return LocalTime.parse(trimmed, STORAGE_TIME).format(STORAGE_TIME);
        } catch (Exception ignored) {
            return trimmed;
        }
    }

    public static LocalTime toLocalTime(int hour12, int minute, String amPm) {
        if (hour12 < 1 || hour12 > 12 || minute < 0 || minute > 59) {
            throw new IllegalArgumentException("Invalid time selected.");
        }
        int hour24 = hour12 % 12;
        if ("PM".equalsIgnoreCase(amPm)) {
            hour24 += 12;
        }
        return LocalTime.of(hour24, minute);
    }

    public LocalDateTime getScheduledDateTime() {
        try {
            return LocalDateTime.of(LocalDate.parse(feedingDate), LocalTime.parse(feedingTime, STORAGE_TIME));
        } catch (Exception ignored) {
            return null;
        }
    }

    public String getDisplayTime() {
        try {
            return LocalTime.parse(feedingTime, STORAGE_TIME).format(DISPLAY_TIME);
        } catch (Exception ignored) {
            return feedingTime;
        }
    }

    public String getDisplayDate() {
        try {
            return LocalDate.parse(feedingDate).format(DISPLAY_DATE);
        } catch (Exception ignored) {
            return feedingDate;
        }
    }

    public boolean isPending() { return STATUS_PENDING.equals(status); }
    public boolean isCompleted() { return STATUS_COMPLETED.equals(status); }
    public boolean isDueToday() { return LocalDate.now().toString().equals(feedingDate); }

    public FeedingReminder withCompleted(String completedIso) {
        return new FeedingReminder(reminderId, userId, petName, animalType, feedingDate, feedingTime,
                foodType, foodQuantity, specialInstructions, STATUS_COMPLETED, photoPath,
                createdAt, completedIso, completedIso);
    }

    public String getReminderId() { return reminderId; }
    public String getUserId() { return userId; }
    public String getPetName() { return petName; }
    public String getAnimalType() { return animalType; }
    public String getFeedingDate() { return feedingDate; }
    public String getFeedingTime() { return feedingTime; }
    public String getFoodType() { return foodType; }
    public String getFoodQuantity() { return foodQuantity; }
    public String getSpecialInstructions() { return specialInstructions; }
    public String getStatus() { return status; }
    public String getPhotoPath() { return photoPath; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public String getCompletedAt() { return completedAt; }

    private static String s(String v) { return v == null ? "" : v.trim(); }
}
