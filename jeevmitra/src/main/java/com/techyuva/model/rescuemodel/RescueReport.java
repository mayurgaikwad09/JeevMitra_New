package com.techyuva.model.rescuemodel;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Represents an injured animal rescue report stored in Cloud Firestore collection:
 * rescue_reports/{reportId}
 *
 * Shared single source of truth read and updated by User Dashboard, Admin Dashboard,
 * and Rescue Team Dashboard. Stores only the Cloudinary HTTPS URL in photoPath —
 * never raw image bytes or Base64.
 */
public final class RescueReport {

    public static final String COLLECTION_RESCUE_REPORTS = "rescue_reports";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_DISPATCHED = "DISPATCHED";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_RESCUED = "RESCUED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_REJECTED = "REJECTED";

    private static final String ID_ALPHABET = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String reportId;
    private final String userId;
    private final String userName;
    private final String photoPath;
    private final String injuryType;
    private final String description;
    private final String location;
    private final Double latitude;
    private final Double longitude;
    private final String status;
    private final String assignedTo;
    private final String createdAt;
    private final String updatedAt;

    // Extended optional fields (backward compatible with existing documents)
    private final String animalType;
    private final String contactNumber;
    private final String additionalNotes;
    private final String rescueRemarks;

    // Firestore server metadata used solely for optimistic concurrency checks (never written as a document field)
    private final String updateTime;

    public RescueReport(
            String reportId,
            String userId,
            String photoPath,
            String injuryType,
            String description,
            String location,
            String status,
            String assignedTo,
            String createdAt
    ) {
        this(reportId, userId, null, photoPath, injuryType, description, location,
                null, null, status, assignedTo, createdAt, createdAt, null);
    }

    public RescueReport(
            String reportId,
            String userId,
            String photoPath,
            String injuryType,
            String description,
            String location,
            String status,
            String assignedTo,
            String createdAt,
            String updateTime
    ) {
        this(reportId, userId, null, photoPath, injuryType, description, location,
                null, null, status, assignedTo, createdAt, updateTime, updateTime);
    }

    public RescueReport(
            String reportId,
            String userId,
            String userName,
            String photoPath,
            String injuryType,
            String description,
            String location,
            Double latitude,
            Double longitude,
            String status,
            String assignedTo,
            String createdAt,
            String updatedAt,
            String updateTime
    ) {
        this(reportId, userId, userName, photoPath, injuryType, description, location,
                latitude, longitude, status, assignedTo, createdAt, updatedAt, updateTime,
                null, null, null, null);
    }

    public RescueReport(
            String reportId,
            String userId,
            String userName,
            String photoPath,
            String injuryType,
            String description,
            String location,
            Double latitude,
            Double longitude,
            String status,
            String assignedTo,
            String createdAt,
            String updatedAt,
            String updateTime,
            String animalType,
            String contactNumber,
            String additionalNotes,
            String rescueRemarks
    ) {
        this.reportId = reportId;
        this.userId = userId;
        this.userName = (userName == null || userName.isBlank()) ? null : userName.trim();
        this.photoPath = photoPath;
        this.injuryType = injuryType;
        this.description = description;
        this.location = location;
        this.latitude = latitude;
        this.longitude = longitude;
        this.status = normalizeStatus(status);
        this.assignedTo = (assignedTo == null || assignedTo.isBlank()) ? null : assignedTo.trim();
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.updateTime = updateTime;
        this.animalType = (animalType == null || animalType.isBlank()) ? null : animalType.trim();
        this.contactNumber = (contactNumber == null || contactNumber.isBlank()) ? null : contactNumber.trim();
        this.additionalNotes = (additionalNotes == null || additionalNotes.isBlank()) ? null : additionalNotes.trim();
        this.rescueRemarks = (rescueRemarks == null || rescueRemarks.isBlank()) ? null : rescueRemarks.trim();
    }

    public static RescueReport newPending(
            String userId,
            String photoPath,
            String injuryType,
            String description,
            String location
    ) {
        return newPending(userId, null, photoPath, injuryType, description, location, null, null);
    }

    public static RescueReport newPending(
            String userId,
            String userName,
            String photoPath,
            String injuryType,
            String description,
            String location,
            Double latitude,
            Double longitude
    ) {
        return newPending(userId, userName, photoPath, injuryType, description, location,
                latitude, longitude, null, null, null);
    }

    public static RescueReport newPending(
            String userId,
            String userName,
            String photoPath,
            String injuryType,
            String description,
            String location,
            Double latitude,
            Double longitude,
            String animalType,
            String contactNumber,
            String additionalNotes
    ) {
        return new RescueReport(
                generateReportId(),
                userId,
                userName,
                photoPath,
                injuryType,
                description,
                location,
                latitude,
                longitude,
                STATUS_PENDING,
                null,
                null,
                null,
                null,
                animalType,
                contactNumber,
                additionalNotes,
                null
        );
    }

    /**
     * Generates a unique human-readable rescue report ID in the format JM-RES-XXXXXX.
     */
    public static String generateReportId() {
        StringBuilder suffix = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            suffix.append(ID_ALPHABET.charAt(RANDOM.nextInt(ID_ALPHABET.length())));
        }
        return "JM-RES-" + suffix;
    }

    public static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return STATUS_PENDING;
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    public static String displayStatus(String status) {
        return switch (normalizeStatus(status)) {
            case STATUS_PENDING -> "Pending";
            case STATUS_APPROVED -> "Approved";
            case STATUS_DISPATCHED -> "Dispatched";
            case STATUS_RESCUED -> "Rescued";
            case STATUS_COMPLETED -> "Completed";
            case STATUS_ACCEPTED -> "Accepted";
            case STATUS_IN_PROGRESS -> "In Progress";
            case STATUS_REJECTED -> "Rejected";
            default -> status == null ? "Pending" : status;
        };
    }

    public boolean isPending() {
        return STATUS_PENDING.equals(status);
    }

    public boolean isUnassigned() {
        return assignedTo == null || assignedTo.isBlank();
    }

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    public String getReportId() { return reportId; }
    public String getUserId() { return userId; }
    public String getUserName() { return userName; }
    public String getPhotoPath() { return photoPath; }
    public String getInjuryType() { return injuryType; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public String getStatus() { return status; }
    public String getAssignedTo() { return assignedTo; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public String getUpdateTime() { return updateTime; }
    public String getAnimalType() { return animalType; }
    public String getContactNumber() { return contactNumber; }
    public String getAdditionalNotes() { return additionalNotes; }
    public String getRescueRemarks() { return rescueRemarks; }

    public RescueReport withStatusAndAssignee(String newStatus, String newAssignedTo, String newUpdateTime) {
        return new RescueReport(
                reportId, userId, userName, photoPath, injuryType, description, location,
                latitude, longitude, newStatus, newAssignedTo, createdAt, newUpdateTime, newUpdateTime,
                animalType, contactNumber, additionalNotes, rescueRemarks
        );
    }

    @Override
    public String toString() {
        return "RescueReport{reportId='" + reportId + "', injuryType='" + injuryType
                + "', location='" + location + "', status='" + status
                + "', assignedTo='" + assignedTo + "'}";
    }
}
