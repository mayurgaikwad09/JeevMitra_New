package com.techyuva.model;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Represents a user-owned pet stored in Cloud Firestore collection:
 * pets/{petId}.
 * Backward compatible with older records that may not have a photoPath.
 */
public class PetRecord {

    public static final String COLLECTION_PETS = "pets";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter BADGE_FMT = DateTimeFormatter.ofPattern("d MMM");

    private final String petId;
    private final String userId;
    private final String petName;
    private final String breed;
    private final String age;
    private final String nextVaccinationDate;
    private final String photoPath;
    private final String createdAt;
    private final String updatedAt;

    public PetRecord(
            String petId,
            String userId,
            String petName,
            String breed,
            String age,
            String nextVaccinationDate,
            String photoPath,
            String createdAt,
            String updatedAt
    ) {
        this.petId = safe(petId);
        this.userId = safe(userId);
        this.petName = safe(petName);
        this.breed = safe(breed);
        this.age = safe(age);
        this.nextVaccinationDate = safe(nextVaccinationDate);
        this.photoPath = safe(photoPath);
        this.createdAt = safe(createdAt);
        this.updatedAt = safe(updatedAt);
    }

    public static String generatePetId() {
        StringBuilder sb = new StringBuilder("PET-");
        for (int i = 0; i < 6; i++) {
            sb.append(ID_CHARS.charAt(RANDOM.nextInt(ID_CHARS.length())));
        }
        return sb.toString();
    }

    public String getPetId() { return petId; }
    public String getUserId() { return userId; }
    public String getPetName() { return petName; }
    public String getBreed() { return breed; }
    public String getAge() { return age; }
    public String getNextVaccinationDate() { return nextVaccinationDate; }
    public String getPhotoPath() { return photoPath; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }

    public boolean hasPhoto() {
        return !photoPath.isBlank();
    }

    public String getSummaryLine() {
        if (breed.isBlank()) return age;
        if (age.isBlank()) return breed;
        return breed + "  •  " + age;
    }

    public boolean isVaccinationDueSoon() {
        if (nextVaccinationDate.isBlank()) return false;
        try {
            LocalDate due = LocalDate.parse(nextVaccinationDate.trim());
            long days = ChronoUnit.DAYS.between(LocalDate.now(), due);
            return days <= 30;
        } catch (Exception ignored) {
            return false;
        }
    }

    public String getVaccinationBadgeText() {
        if (nextVaccinationDate.isBlank()) return "Up to date";
        try {
            LocalDate due = LocalDate.parse(nextVaccinationDate.trim());
            long days = ChronoUnit.DAYS.between(LocalDate.now(), due);
            if (days < 0) {
                return "Overdue: " + BADGE_FMT.format(due);
            }
            if (days <= 30) {
                return "Vaccine due: " + BADGE_FMT.format(due);
            }
            return "Up to date";
        } catch (Exception ignored) {
            return "Next: " + nextVaccinationDate;
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
