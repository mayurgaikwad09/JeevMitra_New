package com.techyuva.model;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Model representing a Lost or Found pet report stored in the shared
 * Cloud Firestore collection: lost_found_reports/{reportId}.
 */
public class LostFoundReport {

    public static final String COLLECTION_LOST_FOUND = "lost_found_reports";

    public static final String TYPE_LOST = "LOST";
    public static final String TYPE_FOUND = "FOUND";

    public static final String STATUS_LOST = "LOST";
    public static final String STATUS_FOUND = "FOUND";
    public static final String STATUS_REUNITED = "REUNITED";
    public static final String STATUS_RETURNED_TO_OWNER = "RETURNED_TO_OWNER";
    public static final String STATUS_CLOSED = "CLOSED";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DISPLAY_DATE_TIME =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a").withZone(ZoneId.systemDefault());

    private final String reportId;
    private final String userId;
    private final String userName;
    private final String reportType;
    private final String petName;
    private final String animalType;
    private final String breed;
    private final String gender;
    private final String age;
    private final String color;
    private final String identificationMarks;
    private final String location;
    private final String lastSeenDate;
    private final String foundDate;
    private final String contactPhone;
    private final String description;
    private final String photoUrl;
    private final String status;
    private final boolean verified;
    private final String timestamp;
    private final String updatedAt;
    private final transient String updateTime;

    public LostFoundReport(
            String reportId,
            String userId,
            String userName,
            String reportType,
            String petName,
            String animalType,
            String breed,
            String gender,
            String age,
            String color,
            String identificationMarks,
            String location,
            String lastSeenDate,
            String foundDate,
            String contactPhone,
            String description,
            String photoUrl,
            String status,
            boolean verified,
            String timestamp,
            String updatedAt,
            String updateTime
    ) {
        this.reportId = reportId;
        this.userId = userId;
        this.userName = userName;
        this.reportType = normalizeType(reportType);
        this.petName = cleanNullable(petName);
        this.animalType = animalType != null ? animalType.trim() : "Other";
        this.breed = cleanNullable(breed);
        this.gender = cleanNullable(gender);
        this.age = cleanNullable(age);
        this.color = cleanNullable(color);
        this.identificationMarks = cleanNullable(identificationMarks);
        this.location = location != null ? location.trim() : "";
        this.lastSeenDate = cleanNullable(lastSeenDate);
        this.foundDate = cleanNullable(foundDate);
        this.contactPhone = contactPhone != null ? contactPhone.trim() : "";
        this.description = description != null ? description.trim() : "";
        this.photoUrl = photoUrl != null ? photoUrl.trim() : "";
        this.status = normalizeStatus(status, this.reportType);
        this.verified = verified;
        this.timestamp = timestamp;
        this.updatedAt = updatedAt;
        this.updateTime = updateTime;
    }

    public static LostFoundReport newLost(
            String userId,
            String userName,
            String petName,
            String animalType,
            String breed,
            String gender,
            String age,
            String color,
            String identificationMarks,
            String location,
            String lastSeenDate,
            String contactPhone,
            String description,
            String photoUrl
    ) {
        return new LostFoundReport(
                generateReportId(),
                userId,
                userName,
                TYPE_LOST,
                petName,
                animalType,
                breed,
                gender,
                age,
                color,
                identificationMarks,
                location,
                lastSeenDate,
                null,
                contactPhone,
                description,
                photoUrl,
                STATUS_LOST,
                false,
                null,
                null,
                null
        );
    }

    public static LostFoundReport newFound(
            String userId,
            String userName,
            String animalType,
            String breed,
            String gender,
            String age,
            String color,
            String identificationMarks,
            String location,
            String foundDate,
            String contactPhone,
            String description,
            String photoUrl
    ) {
        return new LostFoundReport(
                generateReportId(),
                userId,
                userName,
                TYPE_FOUND,
                null,
                animalType,
                breed,
                gender,
                age,
                color,
                identificationMarks,
                location,
                null,
                foundDate,
                contactPhone,
                description,
                photoUrl,
                STATUS_FOUND,
                false,
                null,
                null,
                null
        );
    }

    public static String generateReportId() {
        StringBuilder sb = new StringBuilder("JM-LF-");
        for (int i = 0; i < 6; i++) {
            sb.append(ID_ALPHABET.charAt(RANDOM.nextInt(ID_ALPHABET.length())));
        }
        return sb.toString();
    }

    public static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) {
            return TYPE_LOST;
        }
        return "FOUND".equalsIgnoreCase(raw.trim()) ? TYPE_FOUND : TYPE_LOST;
    }

    public static String normalizeStatus(String raw, String reportType) {
        if (raw == null || raw.isBlank()) {
            return TYPE_FOUND.equals(normalizeType(reportType)) ? STATUS_FOUND : STATUS_LOST;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_')) {
            case "LOST" -> STATUS_LOST;
            case "FOUND" -> STATUS_FOUND;
            case "REUNITED" -> STATUS_REUNITED;
            case "RETURNED", "RETURNED_TO_OWNER" -> STATUS_RETURNED_TO_OWNER;
            case "CLOSED" -> STATUS_CLOSED;
            default -> TYPE_FOUND.equals(normalizeType(reportType)) ? STATUS_FOUND : STATUS_LOST;
        };
    }

    public LostFoundReport withStatus(String newStatus, String newUpdateTime) {
        return new LostFoundReport(
                reportId, userId, userName, reportType, petName, animalType, breed,
                gender, age, color, identificationMarks, location, lastSeenDate, foundDate,
                contactPhone, description, photoUrl, newStatus, verified, timestamp,
                newUpdateTime != null ? newUpdateTime : updatedAt,
                newUpdateTime != null ? newUpdateTime : updateTime
        );
    }

    public LostFoundReport withVerified(boolean newVerified, String newUpdateTime) {
        return new LostFoundReport(
                reportId, userId, userName, reportType, petName, animalType, breed,
                gender, age, color, identificationMarks, location, lastSeenDate, foundDate,
                contactPhone, description, photoUrl, status, newVerified, timestamp,
                newUpdateTime != null ? newUpdateTime : updatedAt,
                newUpdateTime != null ? newUpdateTime : updateTime
        );
    }

    public LostFoundReport withUpdatedFields(
            String petName,
            String animalType,
            String breed,
            String gender,
            String age,
            String color,
            String identificationMarks,
            String location,
            String lastSeenDate,
            String foundDate,
            String contactPhone,
            String description,
            String photoUrl,
            String newUpdateTime
    ) {
        return new LostFoundReport(
                reportId, userId, userName, reportType, petName, animalType, breed,
                gender, age, color, identificationMarks, location, lastSeenDate, foundDate,
                contactPhone, description, photoUrl, status, verified, timestamp,
                newUpdateTime != null ? newUpdateTime : updatedAt,
                newUpdateTime != null ? newUpdateTime : updateTime
        );
    }

    public String getReportId() { return reportId; }
    public String getUserId() { return userId; }
    public String getUserName() { return userName; }
    public String getReportType() { return reportType; }
    public String getPetName() { return petName; }
    public String getAnimalType() { return animalType; }
    public String getBreed() { return breed; }
    public String getGender() { return gender; }
    public String getAge() { return age; }
    public String getColor() { return color; }
    public String getIdentificationMarks() { return identificationMarks; }
    public String getLocation() { return location; }
    public String getLastSeenDate() { return lastSeenDate; }
    public String getFoundDate() { return foundDate; }
    public String getContactPhone() { return contactPhone; }
    public String getDescription() { return description; }
    public String getPhotoUrl() { return photoUrl; }
    public String getStatus() { return status; }
    public boolean isVerified() { return verified; }
    public String getTimestamp() { return timestamp; }
    public String getUpdatedAt() { return updatedAt; }
    public String getUpdateTime() { return updateTime; }

    public boolean isLostType() {
        return TYPE_LOST.equals(reportType);
    }

    public boolean isFoundType() {
        return TYPE_FOUND.equals(reportType);
    }

    public boolean isActive() {
        return STATUS_LOST.equals(status) || STATUS_FOUND.equals(status);
    }

    public boolean isCompleted() {
        return !isActive();
    }

    public boolean isOwnedBy(String uid) {
        return uid != null && !uid.isBlank() && uid.equals(userId);
    }

    public String getDisplayTitle() {
        if (petName != null && !petName.isBlank()) {
            return petName;
        }
        if (breed != null && !breed.isBlank()) {
            return "Found " + breed;
        }
        return (isLostType() ? "Lost " : "Found ") + (animalType != null ? animalType : "Pet");
    }

    public String getEventDate() {
        if (isLostType()) {
            return lastSeenDate != null && !lastSeenDate.isBlank() ? lastSeenDate : "Unknown";
        }
        return foundDate != null && !foundDate.isBlank() ? foundDate : "Unknown";
    }

    public String getDisplayStatus() {
        return switch (status) {
            case STATUS_LOST -> "Lost";
            case STATUS_FOUND -> "Found";
            case STATUS_REUNITED -> "Reunited";
            case STATUS_RETURNED_TO_OWNER -> "Returned to Owner";
            case STATUS_CLOSED -> "Closed";
            default -> status;
        };
    }

    public String getDisplayTimestamp() {
        if (timestamp == null || timestamp.isBlank()) {
            return "Just now";
        }
        try {
            return DISPLAY_DATE_TIME.format(Instant.parse(timestamp));
        } catch (Exception ignored) {
            return timestamp;
        }
    }

    private static String cleanNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
