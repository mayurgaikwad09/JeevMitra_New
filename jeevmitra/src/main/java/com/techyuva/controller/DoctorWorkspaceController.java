package com.techyuva.controller;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.DoctorWorkspaceDao;
import com.techyuva.model.Appointment;
import com.techyuva.model.MedicalRecord;
import com.techyuva.model.MedicalRecord.PatientSummary;
import com.techyuva.model.UserProfile;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Central controller for the Veterinarian Dashboard.
 * Handles doctor-scoped Firestore queries, unique patient aggregation, medical record CRUD,
 * appointment status updates, profile updates (with Cloudinary avatar), password reset email,
 * and lifecycle-safe background polling.
 */
public class DoctorWorkspaceController {

    private final DoctorWorkspaceDao dao;
    private final FirebaseAuthService authService;

    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollingTask;

    public DoctorWorkspaceController() {
        this(new DoctorWorkspaceDao(), new FirebaseAuthService());
    }

    public DoctorWorkspaceController(DoctorWorkspaceDao dao, FirebaseAuthService authService) {
        this.dao = dao != null ? dao : new DoctorWorkspaceDao();
        this.authService = authService != null ? authService : new FirebaseAuthService();
    }

    public CompletableFuture<List<Appointment>> loadMyAppointments() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as a veterinarian."));
        }
        return dao.fetchAppointmentsForDoctor(s.getCurrentUser(), s.getIdToken());
    }

    public CompletableFuture<Void> updateAppointmentStatus(Appointment apt, String newStatus, String notes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in again."));
        }
        if (apt == null || !s.getCurrentUser().equals(apt.getDoctorId())) {
            return CompletableFuture.failedFuture(
                    new SecurityException("You can only update appointments assigned to you."));
        }
        return dao.updateAppointmentStatusAndNotes(apt.getAppointmentId(), newStatus, notes, s.getIdToken());
    }

    public CompletableFuture<List<MedicalRecord>> loadMyMedicalRecords() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as a veterinarian."));
        }
        return dao.fetchMedicalRecordsForDoctor(s.getCurrentUser(), s.getIdToken());
    }

    public CompletableFuture<MedicalRecord> createMedicalRecord(
            String ownerId, String ownerName, String patientName, String animalType,
            String appointmentId, String recordType, String diagnosis, String symptoms,
            String treatment, String medicines, String vaccination, String followUpDate,
            String remarks, String status
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in again."));
        }
        if (isBlank(patientName) || isBlank(animalType) || isBlank(diagnosis)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Patient Name, Animal Type, and Diagnosis are required."));
        }
        String doctorName = !isBlank(s.getDisplayName()) ? s.getDisplayName() : "Veterinarian";
        MedicalRecord rec = MedicalRecord.newRecord(
                ownerId, ownerName, patientName, animalType,
                s.getCurrentUser(), doctorName,
                appointmentId, recordType, diagnosis, symptoms,
                treatment, medicines, vaccination, followUpDate, remarks, status);
        return dao.createMedicalRecord(rec, s.getIdToken());
    }

    public CompletableFuture<Void> updateMedicalRecord(MedicalRecord updated) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in again."));
        }
        if (updated == null || !s.getCurrentUser().equals(updated.getDoctorId())) {
            return CompletableFuture.failedFuture(
                    new SecurityException("You can only edit medical records created by you."));
        }
        if (isBlank(updated.getPatientName()) || isBlank(updated.getDiagnosis())) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Patient Name and Diagnosis cannot be empty."));
        }
        return dao.updateMedicalRecord(updated, s.getIdToken());
    }

    public CompletableFuture<UserProfile> updateProfile(
            String fullName, String mobile, String address, String qualification,
            String specialization, String experience, String clinicName, File newPhoto
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in again."));
        }
        if (isBlank(fullName)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Doctor name cannot be empty."));
        }
        CompletableFuture<String> photoFuture = newPhoto != null
                ? dao.uploadDoctorPhoto(newPhoto)
                : CompletableFuture.completedFuture(null);
        return photoFuture.thenCompose(photoUrl -> dao.updateDoctorProfile(
                s.getCurrentUser(), fullName, mobile, address, qualification,
                specialization, experience, clinicName, photoUrl, s.getIdToken()))
                .thenApply(profile -> {
                    s.updateCurrentProfile(profile);
                    return profile;
                });
    }

    public CompletableFuture<Void> sendPasswordResetEmail() {
        SessionManager s = SessionManager.getInstance();
        String email = s.getEmail();
        if (isBlank(email)) {
            return CompletableFuture.failedFuture(new IllegalStateException("No email address found in session."));
        }
        return authService.sendPasswordResetEmail(email.trim());
    }

    // ================= AGGREGATION & STATS =================

    public static long countTodaysAppointments(List<Appointment> apts) {
        String today = LocalDate.now().toString();
        return apts == null ? 0 : apts.stream().filter(a -> today.equals(a.getDate())).count();
    }

    public static long countPendingReports(List<MedicalRecord> recs) {
        return recs == null ? 0 : recs.stream().filter(MedicalRecord::isPendingReview).count();
    }

    /** Deduplicates unique patients across the veterinarian's appointments and medical records. */
    public static List<PatientSummary> buildUniquePatients(
            List<Appointment> apts, List<MedicalRecord> recs
    ) {
        Map<String, MutablePatient> map = new LinkedHashMap<>();
        if (apts != null) {
            for (Appointment a : apts) {
                String key = MedicalRecord.buildPatientKey(a.getUserId(), a.getPetName());
                MutablePatient mp = map.computeIfAbsent(key, k -> new MutablePatient(
                        k, a.getPetName(), a.getAnimalType(), a.getUserId(), a.getUserName(), a.getContactNumber()));
                mp.aptCount++;
                mp.updateLastDate(a.getDate());
                if (isBlank(mp.contact) && !isBlank(a.getContactNumber())) mp.contact = a.getContactNumber();
            }
        }
        if (recs != null) {
            for (MedicalRecord r : recs) {
                String key = !isBlank(r.getPatientId())
                        ? r.getPatientId()
                        : MedicalRecord.buildPatientKey(r.getOwnerId(), r.getPatientName());
                MutablePatient mp = map.computeIfAbsent(key, k -> new MutablePatient(
                        k, r.getPatientName(), r.getAnimalType(), r.getOwnerId(), r.getOwnerName(), ""));
                mp.recCount++;
                mp.updateLastDate(r.getDisplayDate());
            }
        }
        List<PatientSummary> result = new ArrayList<>();
        for (MutablePatient mp : map.values()) {
            result.add(new PatientSummary(
                    mp.key, mp.name, mp.animalType, mp.ownerId, mp.ownerName,
                    mp.contact, mp.aptCount, mp.recCount, mp.lastDate));
        }
        return result;
    }

    // ================= POLLING =================

    public synchronized void startAutoRefresh(int intervalSeconds, Runnable refreshAction) {
        stopAutoRefresh();
        if (refreshAction == null) return;
        int safeInterval = Math.max(5, intervalSeconds);
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jeevmitra-doctor-poller");
            t.setDaemon(true);
            return t;
        });
        pollingTask = poller.scheduleAtFixedRate(() -> {
            try {
                if (SessionManager.getInstance().isAuthenticated()) {
                    refreshAction.run();
                } else {
                    stopAutoRefresh();
                }
            } catch (Exception ex) {
                System.err.println("[DoctorWorkspaceController] Auto-refresh error: " + ex.getMessage());
            }
        }, safeInterval, safeInterval, TimeUnit.SECONDS);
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

    private static class MutablePatient {
        final String key, name, animalType, ownerId, ownerName;
        String contact;
        int aptCount, recCount;
        String lastDate = "—";
        MutablePatient(String key, String name, String animalType, String ownerId, String ownerName, String contact) {
            this.key = key; this.name = name; this.animalType = animalType;
            this.ownerId = ownerId; this.ownerName = ownerName; this.contact = contact;
        }
        void updateLastDate(String d) {
            if (d != null && !d.isBlank() && ("—".equals(lastDate) || d.compareTo(lastDate) > 0)) {
                lastDate = d;
            }
        }
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
