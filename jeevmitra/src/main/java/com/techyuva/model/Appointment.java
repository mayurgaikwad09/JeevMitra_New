package com.techyuva.model;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Shared model for Appointments and linked Video Consultation requests
 * stored in Cloud Firestore collection: appointments/{appointmentId}.
 */
public class Appointment {

    public static final String COLLECTION_APPOINTMENTS = "appointments";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_RESCHEDULE_REQUESTED = "RESCHEDULE_REQUESTED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    public static final String TYPE_IN_PERSON = "IN_PERSON";
    public static final String TYPE_VIDEO = "VIDEO";

    public static final String CONSULT_NONE = "NONE";
    public static final String CONSULT_UPCOMING = "UPCOMING";
    public static final String CONSULT_REQUESTED = "REQUESTED";
    public static final String CONSULT_ACCEPTED = "ACCEPTED";
    public static final String CONSULT_SCHEDULED = "SCHEDULED";
    public static final String CONSULT_ACTIVE = "ACTIVE";
    public static final String CONSULT_DECLINED = "DECLINED";
    public static final String CONSULT_ENDED = "ENDED";
    public static final String CONSULT_MISSED = "MISSED";
    public static final String CONSULT_CANCELLED = "CANCELLED";
    public static final String CONSULT_COMPLETED = "COMPLETED";
    public static final String CONSULT_REJECTED = "REJECTED";

    public static final String CALLER_USER = "USER";
    public static final String CALLER_DOCTOR = "DOCTOR";

    public static final String JITSI_BASE_URL = com.techyuva.Services.JitsiMeetService.DEFAULT_JITSI_BASE_URL;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a").withZone(ZoneId.systemDefault());

    private final String appointmentId;
    private final String userId;
    private final String userName;
    private final String contactNumber;
    private final String doctorId;
    private final String doctorName;
    private final String petName;
    private final String animalType;
    private final String breed;
    private final String age;
    private final String reason;
    private final String consultationType;
    private final String date;
    private final String time;
    private final String notes;
    private final String status;
    private final String createdAt;
    private final String updatedAt;

    // Extended workflow & Video Consultation fields (optional/nullable in older docs)
    private final String acceptedAt;
    private final String rejectedAt;
    private final String rejectionReason;
    private final String proposedDate;
    private final String proposedTime;
    private final String consultationStatus;
    private final String meetingRoomId;
    private final String meetingUrl;

    // Video Consultation documentation & actual call metrics (optional/backward compatible)
    private final String callStartedAt;
    private final String callEndedAt;
    private final int callDurationSeconds;
    private final String callNotes;
    private final String prescriptionSummary;
    private final String callInitiatedBy;

    /** Backward-compatible 18-arg constructor. */
    public Appointment(
            String appointmentId, String userId, String userName, String contactNumber,
            String doctorId, String doctorName, String petName, String animalType,
            String breed, String age, String reason, String consultationType,
            String date, String time, String notes, String status,
            String createdAt, String updatedAt
    ) {
        this(appointmentId, userId, userName, contactNumber, doctorId, doctorName,
                petName, animalType, breed, age, reason, consultationType,
                date, time, notes, status, createdAt, updatedAt,
                "", "", "", "", "", defaultConsultStatus(consultationType), "", "");
    }

    /** Full 26-arg constructor (backward compatible; defaults call metrics/notes empty). */
    public Appointment(
            String appointmentId, String userId, String userName, String contactNumber,
            String doctorId, String doctorName, String petName, String animalType,
            String breed, String age, String reason, String consultationType,
            String date, String time, String notes, String status,
            String createdAt, String updatedAt,
            String acceptedAt, String rejectedAt, String rejectionReason,
            String proposedDate, String proposedTime,
            String consultationStatus, String meetingRoomId, String meetingUrl
    ) {
        this(appointmentId, userId, userName, contactNumber, doctorId, doctorName,
                petName, animalType, breed, age, reason, consultationType,
                date, time, notes, status, createdAt, updatedAt,
                acceptedAt, rejectedAt, rejectionReason, proposedDate, proposedTime,
                consultationStatus, meetingRoomId, meetingUrl,
                "", "", 0, "", "");
    }

    /** Extended 31-arg constructor including call timestamps, duration, notes & prescription summary. */
    public Appointment(
            String appointmentId, String userId, String userName, String contactNumber,
            String doctorId, String doctorName, String petName, String animalType,
            String breed, String age, String reason, String consultationType,
            String date, String time, String notes, String status,
            String createdAt, String updatedAt,
            String acceptedAt, String rejectedAt, String rejectionReason,
            String proposedDate, String proposedTime,
            String consultationStatus, String meetingRoomId, String meetingUrl,
            String callStartedAt, String callEndedAt, int callDurationSeconds,
            String callNotes, String prescriptionSummary
    ) {
        this(appointmentId, userId, userName, contactNumber, doctorId, doctorName,
                petName, animalType, breed, age, reason, consultationType,
                date, time, notes, status, createdAt, updatedAt,
                acceptedAt, rejectedAt, rejectionReason, proposedDate, proposedTime,
                consultationStatus, meetingRoomId, meetingUrl,
                callStartedAt, callEndedAt, callDurationSeconds, callNotes, prescriptionSummary,
                "");
    }

    /** Full 32-arg constructor including callInitiatedBy ("USER", "DOCTOR", or ""). */
    public Appointment(
            String appointmentId, String userId, String userName, String contactNumber,
            String doctorId, String doctorName, String petName, String animalType,
            String breed, String age, String reason, String consultationType,
            String date, String time, String notes, String status,
            String createdAt, String updatedAt,
            String acceptedAt, String rejectedAt, String rejectionReason,
            String proposedDate, String proposedTime,
            String consultationStatus, String meetingRoomId, String meetingUrl,
            String callStartedAt, String callEndedAt, int callDurationSeconds,
            String callNotes, String prescriptionSummary,
            String callInitiatedBy
    ) {
        this.appointmentId = s(appointmentId);
        this.userId = s(userId);
        this.userName = s(userName);
        this.contactNumber = s(contactNumber);
        this.doctorId = s(doctorId);
        this.doctorName = s(doctorName);
        this.petName = s(petName);
        this.animalType = s(animalType);
        this.breed = s(breed);
        this.age = s(age);
        this.reason = s(reason);
        this.consultationType = normalizeConsultationType(consultationType);
        this.date = s(date);
        this.time = s(time);
        this.notes = s(notes);
        this.status = normalizeStatus(status);
        this.createdAt = s(createdAt);
        this.updatedAt = s(updatedAt);
        this.acceptedAt = s(acceptedAt);
        this.rejectedAt = s(rejectedAt);
        this.rejectionReason = s(rejectionReason);
        this.proposedDate = s(proposedDate);
        this.proposedTime = s(proposedTime);
        this.consultationStatus = consultationStatus != null && !consultationStatus.isBlank()
                ? consultationStatus.trim().toUpperCase(Locale.ROOT)
                : defaultConsultStatus(this.consultationType);
        this.meetingRoomId = s(meetingRoomId);
        this.meetingUrl = s(meetingUrl);
        this.callStartedAt = s(callStartedAt);
        this.callEndedAt = s(callEndedAt);
        this.callDurationSeconds = Math.max(0, callDurationSeconds);
        this.callNotes = s(callNotes);
        this.prescriptionSummary = s(prescriptionSummary);
        this.callInitiatedBy = callInitiatedBy == null ? "" : callInitiatedBy.trim().toUpperCase(Locale.ROOT);
    }



    

    public static Appointment newPending(
            String userId, String userName, String contactNumber,
            String doctorId, String doctorName, String petName, String animalType,
            String breed, String age, String reason, String consultationType,
            String date, String time, String notes
    ) {
        String normType = normalizeConsultationType(consultationType);
        return new Appointment(
                generateId(), userId, userName, contactNumber,
                doctorId, doctorName, petName, animalType, breed, age,
                reason, normType, date, time, notes,
                STATUS_PENDING, null, null,
                "", "", "", "", "",
                TYPE_VIDEO.equals(normType) ? CONSULT_REQUESTED : CONSULT_NONE, "", ""
        );
    }

    public static String generateId() {
        StringBuilder sb = new StringBuilder("JM-APT-");
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public static String normalizeConsultationType(String raw) {
        if (raw == null) return TYPE_IN_PERSON;
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        return lower.contains("video") ? TYPE_VIDEO : TYPE_IN_PERSON;
    }

    private static String defaultConsultStatus(String consultationType) {
        return TYPE_VIDEO.equals(normalizeConsultationType(consultationType))
                ? CONSULT_REQUESTED : CONSULT_NONE;
    }

    public static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) return STATUS_PENDING;
        return switch (raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_')) {
            case "ACCEPTED" -> STATUS_ACCEPTED;
            case "APPROVED" -> STATUS_APPROVED;
            case "CONFIRMED" -> STATUS_CONFIRMED;
            case "RESCHEDULE_REQUESTED", "RESCHEDULED" -> STATUS_RESCHEDULE_REQUESTED;
            case "REJECTED" -> STATUS_REJECTED;
            case "COMPLETED" -> STATUS_COMPLETED;
            case "CANCELLED", "CANCELED" -> STATUS_CANCELLED;
            default -> STATUS_PENDING;
        };
    }

    public String getAppointmentId() { return appointmentId; }
    public String getUserId() { return userId; }
    public String getUserName() { return userName; }
    public String getContactNumber() { return contactNumber; }
    public String getDoctorId() { return doctorId; }
    public String getDoctorName() { return doctorName; }
    public String getPetName() { return petName; }
    public String getAnimalType() { return animalType; }
    public String getBreed() { return breed; }
    public String getAge() { return age; }
    public String getReason() { return reason; }
    public String getConsultationType() { return consultationType; }
    public String getDate() { return date; }
    public String getTime() { return time; }
    public String getNotes() { return notes; }
    public String getStatus() { return status; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public String getAcceptedAt() { return acceptedAt; }
    public String getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public String getProposedDate() { return proposedDate; }
    public String getProposedTime() { return proposedTime; }
    public String getConsultationStatus() { return consultationStatus; }
    public String getMeetingRoomId() { return meetingRoomId; }
    public String getMeetingUrl() { return meetingUrl; }
    public String getCallStartedAt() { return callStartedAt; }
    public String getCallEndedAt() { return callEndedAt; }
    public int getCallDurationSeconds() { return callDurationSeconds; }
    public String getCallNotes() { return callNotes; }
    public String getPrescriptionSummary() { return prescriptionSummary; }
    public String getCallInitiatedBy() { return callInitiatedBy; }

    public String getFormattedCallDuration() {
        if (callDurationSeconds <= 0) return "—";
        int mins = callDurationSeconds / 60;
        int secs = callDurationSeconds % 60;
        return mins > 0 ? String.format("%dm %02ds", mins, secs) : secs + "s";
    }

    /** True for completed, missed, cancelled, declined, or ended video consultations (History table). */
    public boolean isCallHistoryEntry() {
        if (!isVideoConsultation()) return false;
        return STATUS_COMPLETED.equals(status)
                || STATUS_CANCELLED.equals(status)
                || STATUS_REJECTED.equals(status)
                || CONSULT_COMPLETED.equals(consultationStatus)
                || CONSULT_MISSED.equals(consultationStatus)
                || CONSULT_CANCELLED.equals(consultationStatus)
                || CONSULT_DECLINED.equals(consultationStatus)
                || CONSULT_ENDED.equals(consultationStatus);
    }

    /** True for upcoming, accepted, requested, scheduled, or active video calls. */
    public boolean isUpcomingOrActiveCall() {
        return isVideoConsultation() && !isCallHistoryEntry();
    }

    public String getEffectiveCallStatusLabel() {
        if (STATUS_COMPLETED.equals(status) || CONSULT_COMPLETED.equals(consultationStatus)) return "COMPLETED";
        if (STATUS_CANCELLED.equals(status) || STATUS_CANCELLED.equals(consultationStatus)) return "CANCELLED";
        if (STATUS_REJECTED.equals(status) || CONSULT_DECLINED.equals(consultationStatus)) return "CANCELLED";
        if (CONSULT_MISSED.equals(consultationStatus)) return "MISSED";
        if (CONSULT_ACTIVE.equals(consultationStatus)) return "ACTIVE";
        if (CONSULT_ENDED.equals(consultationStatus)) return "COMPLETED";
        if (isIncomingCallForUser()) return "RINGING USER";
        if (isIncomingCallForDoctor()) return "REQUESTED";
        return "UPCOMING";
    }

    public boolean isVideoConsultation() {
        return TYPE_VIDEO.equals(consultationType);
    }

    public boolean isAcceptedOrApproved() {
        return STATUS_ACCEPTED.equals(status)
                || STATUS_APPROVED.equals(status)
                || STATUS_CONFIRMED.equals(status);
    }

    /** User-friendly status label (displays CONFIRMED for accepted/approved/confirmed appointments). */
    public String getDisplayStatus() {
        if (isAcceptedOrApproved()) return STATUS_CONFIRMED;
        return status;
    }

    public boolean isActiveSlotBooking() {
        return !STATUS_REJECTED.equals(status) && !STATUS_CANCELLED.equals(status);
    }

    public boolean hasValidMeetingUrl() {
        return meetingUrl != null && meetingUrl.startsWith("https://") && meetingUrl.length() > 12;
    }

    /** Deterministic shared WebRTC room ID derived from the appointmentId (same for Doctor & Owner). */
    public String buildDefaultRoomId() {
        String cleanId = appointmentId == null ? "" : appointmentId.replaceAll("[^A-Za-z0-9_-]", "");
        return "JeevMitra-" + (cleanId.isEmpty() ? "Consult" : cleanId);
    }

    /** Deterministic Jitsi Meet HTTPS WebRTC room URL (real audio/video, no API key required). */
    public String buildDefaultMeetingUrl() {
        return com.techyuva.Services.JitsiMeetService.buildMeetingUrl(buildDefaultRoomId());
    }

    public String getEffectiveMeetingUrl() {
        return com.techyuva.Services.JitsiMeetService.resolveMeetingUrl(this);
    }

    public boolean isCallRequested() {
        return isVideoConsultation()
                && isAcceptedOrApproved()
                && CONSULT_REQUESTED.equals(consultationStatus);
    }

    /** True when the Pet Owner is calling the Doctor (includes legacy empty callInitiatedBy). */
    public boolean isIncomingCallForDoctor() {
        return isCallRequested() && !CALLER_DOCTOR.equalsIgnoreCase(callInitiatedBy);
    }

    /** True when the Doctor is calling the Pet Owner. */
    public boolean isIncomingCallForUser() {
        return isCallRequested() && CALLER_DOCTOR.equalsIgnoreCase(callInitiatedBy);
    }

    public boolean isOutgoingCallByDoctor() {
        return isIncomingCallForUser();
    }

    public boolean isOutgoingCallByUser() {
        return isIncomingCallForDoctor();
    }

    public boolean isCallActive() {
        return isVideoConsultation() && CONSULT_ACTIVE.equals(consultationStatus);
    }

    public boolean canJoinVideoCall() {
        return isVideoConsultation()
                && isAcceptedOrApproved()
                && (CONSULT_ACTIVE.equals(consultationStatus)
                    || CONSULT_SCHEDULED.equals(consultationStatus)
                    || hasValidMeetingUrl());
    }

    public String getConsultationTypeDisplay() {
        return isVideoConsultation() ? "Video Consultation" : "In-Person Consultation";
    }

    public String getAnimalSummary() {
        StringBuilder sb = new StringBuilder();
        if (!petName.isBlank()) sb.append(petName);
        if (!animalType.isBlank()) {
            if (!sb.isEmpty()) sb.append(" (");
            sb.append(animalType);
            if (!breed.isBlank()) sb.append(" • ").append(breed);
            if (!age.isBlank()) sb.append(" • ").append(age);
            if (!petName.isBlank()) sb.append(")");
        }
        return sb.toString();
    }

    public String getDisplayCreatedAt() {
        if (createdAt.isBlank()) return "-";
        try {
            return DISPLAY_FMT.format(Instant.parse(createdAt));
        } catch (Exception ignored) {
            return createdAt;
        }
    }

    private static String s(String v) { return v == null ? "" : v.trim(); }
}
