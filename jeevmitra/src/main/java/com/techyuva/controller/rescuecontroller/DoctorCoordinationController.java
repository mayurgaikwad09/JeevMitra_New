package com.techyuva.controller.rescuecontroller;

import com.techyuva.Services.SessionManager;
import com.techyuva.dao.rescuedao.DoctorCoordinationDao;
import com.techyuva.model.UserProfile;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest.DoctorDirectoryEntry;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Controller for Rescue Team -> Veterinarian coordination requests backed by Firestore.
 */
public class DoctorCoordinationController {

    private final DoctorCoordinationDao dao;
    private final AtomicBoolean submitInFlight = new AtomicBoolean(false);

    public DoctorCoordinationController() {
        this(new DoctorCoordinationDao());
    }

    public DoctorCoordinationController(DoctorCoordinationDao dao) {
        this.dao = dao != null ? dao : new DoctorCoordinationDao();
    }

    public CompletableFuture<List<DoctorDirectoryEntry>> loadApprovedDoctors() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to load veterinarians."));
        }
        return dao.fetchApprovedDoctors(session.getIdToken());
    }

    public CompletableFuture<List<DoctorCoordinationRequest>> loadMyRequests() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to view coordination requests."));
        }
        return dao.fetchRequestsForRescue(session.getCurrentUser(), session.getIdToken());
    }

    public CompletableFuture<DoctorCoordinationRequest> submitRequest(
            String caseId,
            DoctorDirectoryEntry doctor,
            String priority,
            String symptoms
    ) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to request veterinary assistance."));
        }
        if (isBlank(caseId)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Please select or enter a valid rescue case ID."));
        }
        if (doctor == null || isBlank(doctor.uid())) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Please select an approved veterinarian."));
        }
        if (isBlank(symptoms)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Please describe the animal's condition or symptoms."));
        }
        if (!submitInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("A doctor request is already being sent."));
        }

        UserProfile profile = session.getCurrentProfile();
        String rescueName = profile != null && !isBlank(profile.getDisplayName())
                ? profile.getDisplayName()
                : (isBlank(session.getDisplayName()) ? "Rescue Team" : session.getDisplayName());

        DoctorCoordinationRequest req = DoctorCoordinationRequest.newPending(
                caseId,
                session.getCurrentUser(),
                rescueName,
                doctor.uid(),
                doctor.fullName(),
                doctor.mobileNumber(),
                doctor.specialization(),
                symptoms,
                priority
        );
        return dao.createRequest(req, session.getIdToken())
                .whenComplete((r, ex) -> submitInFlight.set(false));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
