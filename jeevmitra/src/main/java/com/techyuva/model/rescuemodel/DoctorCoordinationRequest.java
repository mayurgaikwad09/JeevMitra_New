package com.techyuva.model.rescuemodel;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Model for veterinary medical assistance requests created by approved Rescue Team members
 * in Cloud Firestore collection: doctor_coordination_requests/{requestId}.
 */
public class DoctorCoordinationRequest {

    public static final String COLLECTION_NAME = "doctor_coordination_requests";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_REJECTED = "REJECTED";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a").withZone(ZoneId.systemDefault());

    private final String requestId;
    private final String caseId;
    private final String rescueUid;
    private final String rescueName;
    private final String doctorId;
    private final String doctorName;
    private final String doctorPhone;
    private final String specialization;
    private final String symptoms;
    private final String priority;
    private final String status;
    private final String createdAt;
    private final String updatedAt;

    public DoctorCoordinationRequest(
            String requestId,
            String caseId,
            String rescueUid,
            String rescueName,
            String doctorId,
            String doctorName,
            String doctorPhone,
            String specialization,
            String symptoms,
            String priority,
            String status,
            String createdAt,
            String updatedAt
    ) {
        this.requestId = requestId;
        this.caseId = caseId;
        this.rescueUid = rescueUid;
        this.rescueName = rescueName;
        this.doctorId = doctorId;
        this.doctorName = doctorName;
        this.doctorPhone = doctorPhone;
        this.specialization = specialization;
        this.symptoms = symptoms;
        this.priority = priority != null && !priority.isBlank() ? priority.trim() : "High";
        this.status = status != null && !status.isBlank() ? status.trim().toUpperCase() : STATUS_PENDING;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static DoctorCoordinationRequest newPending(
            String caseId,
            String rescueUid,
            String rescueName,
            String doctorId,
            String doctorName,
            String doctorPhone,
            String specialization,
            String symptoms,
            String priority
    ) {
        return new DoctorCoordinationRequest(
                generateRequestId(),
                caseId.trim(),
                rescueUid.trim(),
                rescueName != null ? rescueName.trim() : "Rescue Team",
                doctorId.trim(),
                doctorName != null ? doctorName.trim() : "Veterinarian",
                doctorPhone != null ? doctorPhone.trim() : "",
                specialization != null ? specialization.trim() : "",
                symptoms.trim(),
                priority != null ? priority.trim() : "High",
                STATUS_PENDING,
                null,
                null
        );
    }

    public static String generateRequestId() {
        StringBuilder sb = new StringBuilder("JM-DC-");
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public String getRequestId() { return requestId; }
    public String getCaseId() { return caseId; }
    public String getRescueUid() { return rescueUid; }
    public String getRescueName() { return rescueName; }
    public String getDoctorId() { return doctorId; }
    public String getDoctorName() { return doctorName; }
    public String getDoctorPhone() { return doctorPhone; }
    public String getSpecialization() { return specialization; }
    public String getSymptoms() { return symptoms; }
    public String getPriority() { return priority; }
    public String getStatus() { return status; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }

    public String getDisplayCreatedAt() {
        if (createdAt == null || createdAt.isBlank()) return "Just now";
        try {
            return DISPLAY_FMT.format(Instant.parse(createdAt));
        } catch (Exception ignored) {
            return createdAt;
        }
    }

    /** Lightweight approved doctor directory entry loaded from Firestore users collection. */
    public record DoctorDirectoryEntry(
            String uid,
            String fullName,
            String specialization,
            String clinicName,
            String mobileNumber
    ) {
        @Override
        public String toString() {
            String spec = (specialization != null && !specialization.isBlank()) ? " — " + specialization : "";
            return (fullName != null && !fullName.isBlank() ? fullName : "Veterinarian") + spec;
        }
    }
}
