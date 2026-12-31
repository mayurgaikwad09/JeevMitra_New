package com.techyuva.controller.rescuecontroller;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.rescuedao.RescueReportDao;
import com.techyuva.model.UserProfile;
import com.techyuva.model.rescuemodel.RescueReport;
import com.techyuva.view.Login.LoginPage;
import com.techyuva.view.Login.NavigationManager;

import javafx.application.Platform;
import javafx.stage.Stage;

import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Controller for Animal Rescue Reports across User, Admin, and Rescue Team modules.
 * Uses the single shared Firestore collection (rescue_reports) and Cloudinary
 * unsigned uploads (jeevmitra/rescue_reports/).
 */
public class RescueReportController {

    public static final String[] INJURY_TYPES = {
            "Fracture / Bleeding",
            "Accident / Hit & Run",
            "Skin Infection / Mange",
            "Poisoning",
            "Trapped / Stuck",
            "Burns",
            "Severe Weakness / Malnutrition",
            "Other"
    };

    public static final String[] ANIMAL_TYPES = {
            "Dog", "Cat", "Cow", "Bird", "Other"
    };

    private static final Set<String> VALID_ADMIN_STATUSES = Set.of(
            RescueReport.STATUS_PENDING,
            RescueReport.STATUS_APPROVED,
            RescueReport.STATUS_DISPATCHED,
            RescueReport.STATUS_ACCEPTED,
            RescueReport.STATUS_IN_PROGRESS,
            RescueReport.STATUS_RESCUED,
            RescueReport.STATUS_COMPLETED,
            RescueReport.STATUS_REJECTED
    );

    private final RescueReportDao dao;
    private final AtomicBoolean submitInFlight = new AtomicBoolean(false);

    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollingTask;

    public RescueReportController() {
        this(new RescueReportDao());
    }

    public RescueReportController(RescueReportDao dao) {
        this.dao = dao != null ? dao : new RescueReportDao();
    }

    /**
     * Backwards-compatible overload without GPS coordinates.
     */
    public CompletableFuture<RescueReport> submitRescueReport(
            File photoFile,
            String injuryType,
            String description,
            String location
    ) {
        return submitRescueReport(photoFile, injuryType, description, location, null, null);
    }

    /**
     * Validates, uploads the injured animal photo to Cloudinary, and persists a new
     * rescue_reports document with userName, optional latitude/longitude, status = PENDING,
     * assignedTo = null, and server-generated createdAt / updatedAt timestamps.
     */
    public CompletableFuture<RescueReport> submitRescueReport(
            File photoFile,
            String injuryType,
            String description,
            String location,
            Double latitude,
            Double longitude
    ) {
        return submitRescueReport(photoFile, injuryType, description, location,
                latitude, longitude, null, null, null);
    }

    public CompletableFuture<RescueReport> submitRescueReport(
            File photoFile,
            String injuryType,
            String description,
            String location,
            Double latitude,
            Double longitude,
            String animalType,
            String contactNumber,
            String additionalNotes
    ) {
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();

        if (!session.isAuthenticated() || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please log in to submit an animal rescue report."));
        }

        String validationError = validateSubmission(photoFile, injuryType, description, location);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(validationError));
        }

        if (!submitInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("A rescue report submission is already in progress."));
        }

        UserProfile profile = session.getCurrentProfile();
        String resolvedUserName = (profile != null && !isBlank(profile.getDisplayName()))
                ? profile.getDisplayName()
                : (!isBlank(session.getDisplayName()) ? session.getDisplayName() : "User");

        String cleanInjury = injuryType.trim();
        String cleanDesc = description.trim();
        String cleanLocation = location.trim();

        return dao.uploadRescuePhoto(photoFile)
                .thenCompose(secureUrl -> {
                    RescueReport newReport = RescueReport.newPending(
                            uid.trim(),
                            resolvedUserName,
                            secureUrl,
                            cleanInjury,
                            cleanDesc,
                            cleanLocation,
                            latitude,
                            longitude,
                            animalType,
                            contactNumber,
                            additionalNotes
                    );
                    return dao.createReport(newReport, idToken);
                })
                .whenComplete((res, err) -> submitInFlight.set(false));
    }

    public CompletableFuture<List<RescueReport>> loadMyReports() {
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();
        if (!session.isAuthenticated() || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in again to view your rescue reports."));
        }
        return dao.fetchReportsForUser(uid, idToken);
    }

    public CompletableFuture<List<RescueReport>> loadAllReports() {
        SessionManager session = SessionManager.getInstance();
        String idToken = session.getIdToken();
        if (!session.isAuthenticated() || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in again to load rescue reports."));
        }
        return dao.fetchAllReports(idToken);
    }

    public CompletableFuture<RescueReport> acceptReport(RescueReport report) {
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();
        if (!session.isAuthenticated() || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in again to accept rescue requests."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select a rescue report."));
        }
        if (!report.isPending() || !report.isUnassigned()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Only PENDING, unassigned rescue reports can be accepted."));
        }
        return dao.acceptReportAtomically(report, uid, idToken);
    }

    public CompletableFuture<RescueReport> updateStatusByRescue(RescueReport report, String targetStatus) {
        return updateStatusWithRemarksByRescue(report, targetStatus, null);
    }

    public CompletableFuture<RescueReport> updateStatusWithRemarksByRescue(
            RescueReport report, String targetStatus, String rescueRemarks
    ) {
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();
        if (!session.isAuthenticated() || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in again to update rescue status."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select a rescue report."));
        }

        String normalizedTarget = RescueReport.normalizeStatus(targetStatus);
        if (RescueReport.STATUS_ACCEPTED.equals(normalizedTarget)) {
            return acceptReport(report);
        }

        String transitionError = validateRescueTransition(report, normalizedTarget, uid);
        if (transitionError != null) {
            return CompletableFuture.failedFuture(new IllegalStateException(transitionError));
        }

        return dao.updateReportStatusAndRemarks(
                report, normalizedTarget, null, false, rescueRemarks, true, idToken);
    }

    public CompletableFuture<List<UserProfile>> loadApprovedRescueMembers() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to load rescue team members."));
        }
        return dao.fetchApprovedRescueMembers(session.getIdToken());
    }

    public CompletableFuture<RescueReport> assignByAdmin(
            RescueReport report, String rescueUid, String targetStatus
    ) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Admin session expired. Please sign in again."));
        }
        if (report == null || isBlank(rescueUid)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Please select a rescue report and an approved team member."));
        }
        String norm = RescueReport.normalizeStatus(
                targetStatus == null || targetStatus.isBlank() ? RescueReport.STATUS_DISPATCHED : targetStatus);
        return dao.updateReportStatusAndRemarks(
                report, norm, rescueUid.trim(), true, null, false, session.getIdToken());
    }

    public CompletableFuture<RescueReport> updateStatusByAdmin(RescueReport report, String targetStatus) {
        SessionManager session = SessionManager.getInstance();
        String idToken = session.getIdToken();
        if (!session.isAuthenticated() || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Admin authentication token is missing. Please sign in again."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select a rescue report."));
        }
        String normalized = RescueReport.normalizeStatus(targetStatus);
        if (!VALID_ADMIN_STATUSES.contains(normalized)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Unsupported status: " + targetStatus));
        }
        return dao.updateReportStatus(report, normalized, null, false, false, idToken);
    }

    public synchronized void startAutoRefresh(int intervalSeconds, Runnable refreshAction) {
        stopAutoRefresh();
        if (refreshAction == null) {
            return;
        }
        int safeInterval = Math.max(5, intervalSeconds);
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jeevmitra-rescue-poller");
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
                System.err.println("[RescueReportController] Auto-refresh error: " + ex.getMessage());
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

    public synchronized boolean isPollingActive() {
        return pollingTask != null && !pollingTask.isCancelled()
                && poller != null && !poller.isShutdown();
    }

    /**
     * Stops Rescue Team background polling, clears SessionManager, and returns to the
     * existing Choose Login screen on the JavaFX Application Thread.
     */
    public void logoutToLogin(Stage currentStage) {
        logoutToLogin(currentStage, this::stopAutoRefresh);
    }

    /**
     * Reusable MVC logout helper shared across Rescue Team and Admin dashboards:
     * runs any active background-task/poller cleanup, clears Firebase auth/session state
     * in SessionManager, closes the current Stage only if separate from the main Login Stage,
     * and navigates back to the existing Choose Login screen on the FX thread.
     * Never calls System.exit().
     */
    public static void logoutToLogin(Stage currentStage, Runnable stopBackgroundTasks) {
        if (stopBackgroundTasks != null) {
            stopBackgroundTasks.run();
        }
        SessionManager.getInstance().clearSession();

        Runnable navigate = () -> {
            Stage mainStage = NavigationManager.getStage();
            LoginPage loginPage = new LoginPage();

            if (mainStage != null && NavigationManager.getScene() != null) {
                if (currentStage != null && currentStage != mainStage && currentStage.isShowing()) {
                    currentStage.close();
                }
                mainStage.setScene(NavigationManager.getScene());
                NavigationManager.resetTo(loginPage.createHomeRoot());
                mainStage.setTitle("JeevMitra - Choose Login");
                if (!mainStage.isShowing()) {
                    mainStage.show();
                }
            } else if (currentStage != null) {
                NavigationManager.initialize(
                        currentStage, loginPage.createHomeRoot(), "JeevMitra - Choose Login");
            }
        };

        if (Platform.isFxApplicationThread()) {
            navigate.run();
        } else {
            Platform.runLater(navigate);
        }
    }

    public static String validateSubmission(
            File photoFile,
            String injuryType,
            String description,
            String location
    ) {
        String photoError = CloudinaryService.validateImageFile(photoFile);
        if (photoError != null) {
            return photoError;
        }
        if (isBlank(injuryType)) {
            return "Please select an injury type.";
        }
        if (isBlank(location)) {
            return "Please enter the animal's location.";
        }
        if (isBlank(description)) {
            return "Please enter a detailed description of the injury.";
        }
        return null;
    }

    public static String validateRescueTransition(RescueReport report, String targetStatus, String rescueUid) {
        String current = report.getStatus();
        if (RescueReport.STATUS_REJECTED.equals(targetStatus)) {
            if (report.isPending() && report.isUnassigned()) {
                return null;
            }
            if (rescueUid != null && rescueUid.equals(report.getAssignedTo())
                    && (RescueReport.STATUS_ACCEPTED.equals(current) || RescueReport.STATUS_IN_PROGRESS.equals(current))) {
                return null;
            }
            return "Only unassigned PENDING reports or your own active cases can be rejected.";
        }

        if (rescueUid == null || !rescueUid.equals(report.getAssignedTo())) {
            return "Only the assigned rescue team member can update this case status.";
        }

        if (RescueReport.STATUS_IN_PROGRESS.equals(targetStatus)) {
            if (!RescueReport.STATUS_ACCEPTED.equals(current)) {
                return "Only ACCEPTED cases can be moved to IN_PROGRESS.";
            }
            return null;
        }

        if (RescueReport.STATUS_RESCUED.equals(targetStatus) || RescueReport.STATUS_COMPLETED.equals(targetStatus)) {
            if (!RescueReport.STATUS_ACCEPTED.equals(current)
                    && !RescueReport.STATUS_DISPATCHED.equals(current)
                    && !RescueReport.STATUS_IN_PROGRESS.equals(current)
                    && !RescueReport.STATUS_RESCUED.equals(current)) {
                return "Only ACCEPTED, DISPATCHED, IN_PROGRESS, or RESCUED cases can be updated to " + targetStatus + ".";
            }
            return null;
        }

        return "Invalid status transition from " + current + " to " + targetStatus + ".";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
