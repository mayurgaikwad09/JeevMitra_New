package com.techyuva.model;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Model representing a veterinary medical record stored in Firestore:
 * medical_records/{recordId}.
 */
public class MedicalRecord {

    public static final String COLLECTION_MEDICAL_RECORDS = "medical_records";

    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
    public static final String STATUS_FOLLOW_UP = "FOLLOW_UP";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneId.systemDefault());

    private final String recordId;
    private final String patientId;
    private final String patientName;
    private final String animalType;
    private final String ownerId;
    private final String ownerName;
    private final String doctorId;
    private final String doctorName;
    private final String appointmentId;
    private final String recordType;
    private final String diagnosis;
    private final String symptoms;
    private final String treatment;
    private final String medicines;
    private final String vaccination;
    private final String followUpDate;
    private final String remarks;
    private final String status;
    private final String createdAt;
    private final String updatedAt;

    public MedicalRecord(
            String recordId,
            String patientId,
            String patientName,
            String animalType,
            String ownerId,
            String ownerName,
            String doctorId,
            String doctorName,
            String appointmentId,
            String recordType,
            String diagnosis,
            String symptoms,
            String treatment,
            String medicines,
            String vaccination,
            String followUpDate,
            String remarks,
            String status,
            String createdAt,
            String updatedAt
    ) {
        this.recordId = recordId;
        this.patientId = patientId;
        this.patientName = patientName;
        this.animalType = animalType;
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.doctorId = doctorId;
        this.doctorName = doctorName;
        this.appointmentId = appointmentId;
        this.recordType = recordType != null && !recordType.isBlank() ? recordType.trim() : "Consultation";
        this.diagnosis = diagnosis;
        this.symptoms = symptoms;
        this.treatment = treatment;
        this.medicines = medicines;
        this.vaccination = vaccination;
        this.followUpDate = followUpDate;
        this.remarks = remarks;
        this.status = normalizeStatus(status);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static MedicalRecord newRecord(
            String ownerId,
            String ownerName,
            String patientName,
            String animalType,
            String doctorId,
            String doctorName,
            String appointmentId,
            String recordType,
            String diagnosis,
            String symptoms,
            String treatment,
            String medicines,
            String vaccination,
            String followUpDate,
            String remarks,
            String status
    ) {
        String patientId = buildPatientKey(ownerId, patientName);
        return new MedicalRecord(
                generateId(), patientId, patientName, animalType, ownerId, ownerName,
                doctorId, doctorName, appointmentId, recordType, diagnosis, symptoms,
                treatment, medicines, vaccination, followUpDate, remarks, status, null, null
        );
    }

    public static String buildPatientKey(String ownerId, String petName) {
        String o = ownerId == null ? "unknown" : ownerId.trim().toLowerCase(Locale.ROOT);
        String p = petName == null ? "pet" : petName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        return o + "_" + p;
    }

    public static String generateId() {
        StringBuilder sb = new StringBuilder("JM-MR-");
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) return STATUS_COMPLETED;
        return switch (raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_')) {
            case "PENDING", "PENDING_REVIEW" -> STATUS_PENDING_REVIEW;
            case "FOLLOW_UP", "FOLLOWUP" -> STATUS_FOLLOW_UP;
            default -> STATUS_COMPLETED;
        };
    }

    public String getRecordId() { return recordId; }
    public String getPatientId() { return patientId; }
    public String getPatientName() { return patientName; }
    public String getAnimalType() { return animalType; }
    public String getOwnerId() { return ownerId; }
    public String getOwnerName() { return ownerName; }
    public String getDoctorId() { return doctorId; }
    public String getDoctorName() { return doctorName; }
    public String getAppointmentId() { return appointmentId; }
    public String getRecordType() { return recordType; }
    public String getDiagnosis() { return diagnosis; }
    public String getSymptoms() { return symptoms; }
    public String getTreatment() { return treatment; }
    public String getMedicines() { return medicines; }
    public String getVaccination() { return vaccination; }
    public String getFollowUpDate() { return followUpDate; }
    public String getRemarks() { return remarks; }
    public String getStatus() { return status; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }

    public String getDisplayDate() {
        if (createdAt == null || createdAt.isBlank()) return "Today";
        try {
            return DISPLAY_FMT.format(Instant.parse(createdAt));
        } catch (Exception ignored) {
            return createdAt.length() >= 10 ? createdAt.substring(0, 10) : createdAt;
        }
    }

    public boolean isPendingReview() {
        return STATUS_PENDING_REVIEW.equals(status);
    }

    /** Deduplicated patient summary derived from appointments & medical records. */
    public record PatientSummary(
            String patientKey,
            String patientName,
            String animalType,
            String ownerId,
            String ownerName,
            String contactNumber,
            int appointmentCount,
            int recordCount,
            String lastVisitDate
    ) {}
}
