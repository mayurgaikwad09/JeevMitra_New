package com.techyuva.controller;

import com.techyuva.Services.FirestoreRequestGuard;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.AppointmentDao;
import com.techyuva.dao.rescuedao.DoctorCoordinationDao;
import com.techyuva.model.Appointment;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest.DoctorDirectoryEntry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shared controller for Appointment Booking, User Appointment Status,
 * Doctor Appointment Requests, Reschedule Workflow, and Video Consultation Sessions.
 */
public class AppointmentController {

    private static final Set<String> ADMIN_STATUSES = Set.of(
            Appointment.STATUS_PENDING,
            Appointment.STATUS_ACCEPTED,
            Appointment.STATUS_APPROVED,
            Appointment.STATUS_RESCHEDULE_REQUESTED,
            Appointment.STATUS_REJECTED,
            Appointment.STATUS_COMPLETED,
            Appointment.STATUS_CANCELLED
    );

    private final AppointmentDao dao;
    private final DoctorCoordinationDao doctorDao;
    private final AtomicBoolean submitInFlight = new AtomicBoolean(false);

    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollingTask;

    public AppointmentController() {
        this(new AppointmentDao(), new DoctorCoordinationDao());
    }

    public AppointmentController(AppointmentDao dao, DoctorCoordinationDao doctorDao) {
        this.dao = dao != null ? dao : new AppointmentDao();
        this.doctorDao = doctorDao != null ? doctorDao : new DoctorCoordinationDao();
    }

    /** Loads real approved veterinarians from Firestore users collection. */
    public CompletableFuture<List<DoctorDirectoryEntry>> loadApprovedDoctors() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to view available veterinarians."));
        }
        return doctorDao.fetchApprovedDoctors(session.getIdToken());
    }

    /**
     * Validates, checks duplicate booking in the user's active slots, and saves
     * the appointment assigned to the selected veterinarian's real Firebase UID.
     */
    public CompletableFuture<Appointment> bookAppointment(
            String ownerName,
            String contactNumber,
            String doctorId,
            String doctorName,
            String petName,
            String animalType,
            String breed,
            String ageText,
            String reason,
            String consultationType,
            String date,
            String time,
            String notes
    ) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in before booking an appointment."));
        }
        if (isBlank(ownerName) || isBlank(contactNumber) || isBlank(doctorId) || isBlank(doctorName)
                || isBlank(petName) || isBlank(animalType) || isBlank(reason)
                || isBlank(consultationType) || isBlank(date) || isBlank(time)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Please select a real approved veterinarian and complete all required fields."));
        }
        if (!submitInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("An appointment submission is already in progress."));
        }

        String uid = session.getCurrentUser().trim();
        String token = session.getIdToken();

        return dao.hasDuplicateUserBooking(uid, doctorId.trim(), date.trim(), time.trim(), token)
                .thenCompose(exists -> {
                    if (exists) {
                        return CompletableFuture.failedFuture(new IllegalArgumentException(
                                "You already have an active appointment with " + doctorName.trim()
                                        + " on " + date.trim() + " at " + time.trim() + "."));
                    }
                    Appointment apt = Appointment.newPending(
                            uid, ownerName.trim(), contactNumber.trim(),
                            doctorId.trim(), doctorName.trim(),
                            petName.trim(), animalType.trim(),
                            breed == null ? "" : breed.trim(),
                            ageText == null ? "" : ageText.trim(),
                            reason.trim(), consultationType.trim(),
                            date.trim(), time.trim(),
                            notes == null ? "" : notes.trim()
                    );
                    return dao.createAppointment(apt, token);
                })
                .whenComplete((r, ex) -> submitInFlight.set(false));
    }

    public CompletableFuture<List<Appointment>> loadAllAppointments() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to load appointments."));
        }
        return dao.fetchAllAppointments(session.getIdToken());
    }

    public CompletableFuture<List<Appointment>> loadMyAppointments() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to view your appointments."));
        }
        return dao.fetchAppointmentsForUser(session.getCurrentUser(), session.getIdToken());
    }

    // ================= DOCTOR ACTIONS =================

    public CompletableFuture<Void> acceptAppointment(Appointment apt, String remarks) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this appointment."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_ACCEPTED);
        fields.put("consultationStatus", apt.isVideoConsultation()
                ? (apt.hasValidMeetingUrl() ? Appointment.CONSULT_SCHEDULED : Appointment.CONSULT_ACCEPTED)
                : Appointment.CONSULT_NONE);
        if (remarks != null) fields.put("notes", remarks);
        return dao.updateFields(apt.getAppointmentId(), fields, new String[]{"acceptedAt"}, s.getIdToken());
    }

    public CompletableFuture<Void> rejectAppointment(Appointment apt, String rejectionReason) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this appointment."));
        }
        if (isBlank(rejectionReason)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please provide a rejection reason."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_REJECTED);
        fields.put("rejectionReason", rejectionReason.trim());
        fields.put("consultationStatus", apt.isVideoConsultation()
                ? Appointment.CONSULT_REJECTED : Appointment.CONSULT_NONE);
        return dao.updateFields(apt.getAppointmentId(), fields, new String[]{"rejectedAt"}, s.getIdToken());
    }

    public CompletableFuture<Void> proposeReschedule(
            Appointment apt, String proposedDate, String proposedTime, String notes
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this appointment."));
        }
        if (isBlank(proposedDate) || isBlank(proposedTime)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select proposed date and time."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_RESCHEDULE_REQUESTED);
        fields.put("proposedDate", proposedDate.trim());
        fields.put("proposedTime", proposedTime.trim());
        if (notes != null && !notes.isBlank()) fields.put("notes", notes.trim());
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /**
     * Saves a REAL provider-issued meeting room ID and HTTPS meeting URL (never fake links).
     */
    public CompletableFuture<Void> scheduleVideoMeeting(
            Appointment apt, String meetingRoomId, String meetingUrl
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        if (!apt.isVideoConsultation()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("This is not a Video Consultation appointment."));
        }
        if (isBlank(meetingUrl) || !meetingUrl.trim().startsWith("https://")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "Please enter a valid HTTPS meeting URL from your configured video provider (e.g., https://meet.jit.si/... or Twilio/Agora room link)."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_ACCEPTED);
        fields.put("consultationStatus", Appointment.CONSULT_SCHEDULED);
        fields.put("meetingRoomId", meetingRoomId == null ? "" : meetingRoomId.trim());
        fields.put("meetingUrl", meetingUrl.trim());
        return dao.updateFields(apt.getAppointmentId(), fields, new String[]{"acceptedAt"}, s.getIdToken());
    }

    public CompletableFuture<Void> completeConsultation(Appointment apt, String remarks) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this appointment."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_COMPLETED);
        fields.put("consultationStatus", apt.isVideoConsultation()
                ? Appointment.CONSULT_COMPLETED : Appointment.CONSULT_NONE);
        if (remarks != null) fields.put("notes", remarks);
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    // ================= REAL-TIME VIDEO CALL LIFECYCLE =================

    /**
     * Doctor accepts an incoming REQUESTED call or starts a call directly.
     * Transitions consultationStatus -> ACTIVE and persists the deterministic shared
     * Jitsi Meet WebRTC room ID & HTTPS URL inside appointments/{appointmentId}.
     */
    public CompletableFuture<String> startOrAcceptVideoCall(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        if (!apt.isVideoConsultation()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("This appointment is not a Video Consultation."));
        }
        if (Appointment.STATUS_CANCELLED.equals(apt.getStatus())
                || Appointment.STATUS_REJECTED.equals(apt.getStatus())
                || Appointment.STATUS_COMPLETED.equals(apt.getStatus())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "Cannot start a video call on a " + apt.getStatus() + " appointment."));
        }
        String roomId = !isBlank(apt.getMeetingRoomId()) ? apt.getMeetingRoomId() : apt.buildDefaultRoomId();
        String roomUrl = apt.getEffectiveMeetingUrl();

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_ACCEPTED);
        fields.put("consultationStatus", Appointment.CONSULT_ACTIVE);
        fields.put("meetingRoomId", roomId);
        fields.put("meetingUrl", roomUrl);
        fields.put("callStartedAt", java.time.Instant.now().toString());
        System.out.println("[VideoCall] Doctor accepting/starting call | apt=" + apt.getAppointmentId()
                + " | userId=" + apt.getUserId());
        return dao.updateFields(apt.getAppointmentId(), fields, new String[]{"acceptedAt"}, s.getIdToken())
                .thenApply(ignored -> roomUrl);
    }

    /**
     * Scenario B: Doctor initiates a ringing video call to the Pet Owner on an accepted
     * video appointment. Saves consultationStatus=REQUESTED + callInitiatedBy=DOCTOR
     * plus deterministic shared room details so the User sees an incoming call alert.
     */
    public CompletableFuture<String> requestVideoCallByDoctor(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        if (!apt.isVideoConsultation() || !apt.isAcceptedOrApproved()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "Video calls can only be initiated for accepted Video Consultation appointments."));
        }
        String roomId = !isBlank(apt.getMeetingRoomId()) ? apt.getMeetingRoomId() : apt.buildDefaultRoomId();
        String roomUrl = apt.getEffectiveMeetingUrl();

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_REQUESTED);
        fields.put("callInitiatedBy", Appointment.CALLER_DOCTOR);
        fields.put("meetingRoomId", roomId);
        fields.put("meetingUrl", roomUrl);
        System.out.println("[VideoCall] Doctor calling user | apt=" + apt.getAppointmentId()
                + " | userId=" + apt.getUserId());
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken())
                .thenApply(ignored -> roomUrl);
    }

    /** Persists quick consultation notes & prescription summary on appointments/{appointmentId}. */
    public CompletableFuture<Void> saveCallNotesAndPrescription(
            Appointment apt, String callNotes, String prescriptionSummary
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("callNotes", callNotes == null ? "" : callNotes.trim());
        fields.put("prescriptionSummary", prescriptionSummary == null ? "" : prescriptionSummary.trim());
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Ends a live call, records end timestamp, calculates duration, saves docs, and moves to History. */
    public CompletableFuture<Void> endVideoCallWithSummary(
            Appointment apt, String callNotes, String prescriptionSummary, String startedAtIso, String finalCallStatus
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        java.time.Instant end = java.time.Instant.now();
        int durationSec = 0;
        String startRef = !isBlank(startedAtIso) ? startedAtIso : apt.getCallStartedAt();
        if (!isBlank(startRef)) {
            try {
                durationSec = (int) Math.max(0, java.time.Duration.between(
                        java.time.Instant.parse(startRef), end).getSeconds());
            } catch (Exception ignored) { }
        }
        String normFinal = isBlank(finalCallStatus) ? Appointment.CONSULT_COMPLETED : finalCallStatus.trim().toUpperCase();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", normFinal);
        if (Appointment.CONSULT_COMPLETED.equals(normFinal)) {
            fields.put("status", Appointment.STATUS_COMPLETED);
        }
        fields.put("callEndedAt", end.toString());
        fields.put("callNotes", callNotes == null ? "" : callNotes.trim());
        fields.put("prescriptionSummary", prescriptionSummary == null ? "" : prescriptionSummary.trim());
        // Store duration as numeric string parsed via updateFields / string fallback — safe for Firestore rules
        fields.put("callDurationSeconds", String.valueOf(durationSec));
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Cancels a video consultation and syncs CANCELLED to the pet owner. */
    public CompletableFuture<Void> cancelVideoConsultation(Appointment apt, String reason) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("status", Appointment.STATUS_CANCELLED);
        fields.put("consultationStatus", Appointment.CONSULT_CANCELLED);
        fields.put("rejectionReason", reason == null ? "Cancelled by veterinarian." : reason.trim());
        return dao.updateFields(apt.getAppointmentId(), fields, new String[]{"rejectedAt"}, s.getIdToken());
    }

    /** Schedules a follow-up video consultation using the existing appointments collection. */
    public CompletableFuture<Appointment> scheduleFollowUpConsultation(
            Appointment source, String date, String time, String reasonNotes
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, source)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        if (isBlank(date) || isBlank(time)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select date and time."));
        }
        Appointment followUp = new Appointment(
                Appointment.generateId(), source.getUserId(), source.getUserName(), source.getContactNumber(),
                source.getDoctorId(), source.getDoctorName(), source.getPetName(), source.getAnimalType(),
                source.getBreed(), source.getAge(),
                isBlank(reasonNotes) ? "Follow-up Video Consultation" : reasonNotes.trim(),
                Appointment.TYPE_VIDEO, date.trim(), time.trim(),
                "Follow-up for " + source.getAppointmentId(),
                Appointment.STATUS_PENDING, null, null,
                "", "", "", "", "", Appointment.CONSULT_UPCOMING, "", ""
        );
        return dao.createAppointment(followUp, s.getIdToken());
    }

    public record VideoStats(int total, int upcomingToday, int completed, int missedOrCancelled) {}

    public static VideoStats computeVideoStats(List<Appointment> allAppointments) {
        if (allAppointments == null) return new VideoStats(0, 0, 0, 0);
        String today = java.time.LocalDate.now().toString();
        int total = 0, upcomingToday = 0, completed = 0, missedCancel = 0;
        for (Appointment a : allAppointments) {
            if (!a.isVideoConsultation()) continue;
            total++;
            if (a.isUpcomingOrActiveCall() && today.equals(a.getDate())) {
                upcomingToday++;
            }
            String lbl = a.getEffectiveCallStatusLabel();
            if ("COMPLETED".equals(lbl)) completed++;
            else if ("MISSED".equals(lbl) || "CANCELLED".equals(lbl)) missedCancel++;
        }
        return new VideoStats(total, upcomingToday, completed, missedCancel);
    }

    public static List<Appointment> filterVideoHistory(
            List<Appointment> allAppointments, String query, String statusFilter,
            java.time.LocalDate fromDate, java.time.LocalDate toDate
    ) {
        if (allAppointments == null) return List.of();
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        String sf = statusFilter == null ? "All Status" : statusFilter.trim().toUpperCase(java.util.Locale.ROOT);
        return allAppointments.stream()
                .filter(Appointment::isCallHistoryEntry)
                .filter(a -> {
                    if (!q.isEmpty()) {
                        boolean match = a.getAppointmentId().toLowerCase(java.util.Locale.ROOT).contains(q)
                                || a.getPetName().toLowerCase(java.util.Locale.ROOT).contains(q)
                                || a.getUserName().toLowerCase(java.util.Locale.ROOT).contains(q)
                                || a.getBreed().toLowerCase(java.util.Locale.ROOT).contains(q);
                        if (!match) return false;
                    }
                    if (!"ALL STATUS".equals(sf) && !sf.equals(a.getEffectiveCallStatusLabel())) return false;
                    if (fromDate != null || toDate != null) {
                        try {
                            java.time.LocalDate d = java.time.LocalDate.parse(a.getDate());
                            if (fromDate != null && d.isBefore(fromDate)) return false;
                            if (toDate != null && d.isAfter(toDate)) return false;
                        } catch (Exception ignored) { return false; }
                    }
                    return true;
                })
                .toList();
    }

    /** Doctor declines an incoming video call request (syncs DECLINED to the pet owner). */
    public CompletableFuture<Void> declineVideoCall(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_DECLINED);
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Doctor ends an active video consultation call (syncs ENDED to the pet owner). */
    public CompletableFuture<Void> endVideoCall(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!requireDoctorOwner(s, apt)) {
            return CompletableFuture.failedFuture(new SecurityException("Not authorized for this consultation."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_ENDED);
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Pet owner rings/requests a live video call for an accepted video appointment. */
    public CompletableFuture<Void> requestVideoCallByUser(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || apt == null || !s.getCurrentUser().equals(apt.getUserId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only request calls for your own appointments."));
        }
        if (!apt.isVideoConsultation() || !apt.isAcceptedOrApproved()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "Video calls can only be requested for accepted Video Consultation appointments."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_REQUESTED);
        fields.put("callInitiatedBy", Appointment.CALLER_USER);
        System.out.println("[VideoCall] User calling doctor | apt=" + apt.getAppointmentId()
                + " | doctorId=" + apt.getDoctorId());
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Pet owner accepts an incoming Doctor-initiated video call and enters the shared room. */
    public CompletableFuture<String> acceptVideoCallByUser(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || apt == null || !s.getCurrentUser().equals(apt.getUserId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only accept calls for your own appointments."));
        }
        if (!apt.isIncomingCallForUser()) {
            return CompletableFuture.failedFuture(new IllegalStateException(
                    "This incoming call is no longer active or was already answered."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_ACTIVE);
        fields.put("callStartedAt", java.time.Instant.now().toString());
        System.out.println("[VideoCall] User accepted doctor call | apt=" + apt.getAppointmentId()
                + " | doctorId=" + apt.getDoctorId());
        String roomUrl = apt.getEffectiveMeetingUrl();
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken())
                .thenApply(ignored -> roomUrl);
    }

    /** Pet owner declines an incoming Doctor-initiated video call. */
    public CompletableFuture<Void> declineVideoCallByUser(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || apt == null || !s.getCurrentUser().equals(apt.getUserId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only decline calls for your own appointments."));
        }
        if (!apt.isIncomingCallForUser()) {
            return CompletableFuture.failedFuture(new IllegalStateException(
                    "No incoming call from the veterinarian is pending."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_DECLINED);
        System.out.println("[VideoCall] User declined doctor call | apt=" + apt.getAppointmentId()
                + " | doctorId=" + apt.getDoctorId());
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Pet owner marks an active video call as ENDED. */
    public CompletableFuture<Void> endVideoCallByUser(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || apt == null || !s.getCurrentUser().equals(apt.getUserId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only update your own appointments."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("consultationStatus", Appointment.CONSULT_ENDED);
        fields.put("callEndedAt", java.time.Instant.now().toString());
        return dao.updateFields(apt.getAppointmentId(), fields, null, s.getIdToken());
    }

    /** Incoming calls targeted at the logged-in Doctor (User -> Doctor). */
    public static List<Appointment> filterIncomingCallsForDoctor(List<Appointment> appointments) {
        if (appointments == null) return List.of();
        return appointments.stream().filter(Appointment::isIncomingCallForDoctor).toList();
    }

    /** Incoming calls targeted at the logged-in User (Doctor -> User). */
    public static List<Appointment> filterIncomingCallsForUser(List<Appointment> appointments) {
        if (appointments == null) return List.of();
        return appointments.stream().filter(Appointment::isIncomingCallForUser).toList();
    }

    // ================= USER ACTIONS =================

    public CompletableFuture<Void> cancelAppointmentByUser(Appointment apt) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || apt == null || !s.getCurrentUser().equals(apt.getUserId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only cancel your own appointments."));
        }
        if (Appointment.STATUS_COMPLETED.equals(apt.getStatus())
                || Appointment.STATUS_CANCELLED.equals(apt.getStatus())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("This appointment cannot be cancelled."));
        }
        return dao.updateAppointmentStatus(apt.getAppointmentId(), Appointment.STATUS_CANCELLED, s.getIdToken());
    }

    public CompletableFuture<Void> respondToReschedule(Appointment apt, boolean acceptProposed) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || apt == null || !s.getCurrentUser().equals(apt.getUserId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only respond to your own appointments."));
        }
        if (!Appointment.STATUS_RESCHEDULE_REQUESTED.equals(apt.getStatus())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("No reschedule proposal is pending."));
        }
        Map<String, String> fields = new LinkedHashMap<>();
        if (acceptProposed) {
            fields.put("status", Appointment.STATUS_ACCEPTED);
            fields.put("date", apt.getProposedDate());
            fields.put("time", apt.getProposedTime());
            fields.put("proposedDate", "");
            fields.put("proposedTime", "");
            if (apt.isVideoConsultation()) fields.put("consultationStatus", Appointment.CONSULT_ACCEPTED);
        } else {
            fields.put("status", Appointment.STATUS_CANCELLED);
        }
        return dao.updateFields(apt.getAppointmentId(), fields,
                acceptProposed ? new String[]{"acceptedAt"} : null, s.getIdToken());
    }

    // ================= ADMIN ACTION =================

    public CompletableFuture<Void> updateStatus(Appointment apt, String newStatus) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to update appointment status."));
        }
        if (apt == null || isBlank(apt.getAppointmentId())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select an appointment."));
        }
        String norm = Appointment.normalizeStatus(newStatus);
        if (!ADMIN_STATUSES.contains(norm)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid status: " + newStatus));
        }
        return dao.updateAppointmentStatus(apt.getAppointmentId(), norm, session.getIdToken());
    }

    // ================= POLLING =================

    public synchronized void startAutoRefresh(int intervalSeconds, Runnable refreshAction) {
        stopAutoRefresh();
        if (refreshAction == null) return;
        int safe = Math.max(5, intervalSeconds);
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jeevmitra-appointments-poller");
            t.setDaemon(true);
            return t;
        });
        pollingTask = poller.scheduleAtFixedRate(() -> {
            try {
                if (SessionManager.getInstance().isAuthenticated()) {
                    if (!FirestoreRequestGuard.getInstance().isInCooldown()) {
                        refreshAction.run();
                    }
                } else {
                    stopAutoRefresh();
                }
            } catch (Exception ex) {
                System.err.println("[AppointmentController] Auto-refresh error: " + ex.getMessage());
            }
        }, safe, safe, TimeUnit.SECONDS);
    }

    public synchronized void stopAutoRefresh() {
        if (pollingTask != null) {
            pollingTask.cancel(false);
            pollingTask = null;
        }
        if (poller != null) {
            poller.shutdownNow();
            poller = null;
        }
    }

    private static boolean requireDoctorOwner(SessionManager s, Appointment apt) {
        return s.isAuthenticated() && apt != null
                && !isBlank(s.getCurrentUser()) && s.getCurrentUser().equals(apt.getDoctorId());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
