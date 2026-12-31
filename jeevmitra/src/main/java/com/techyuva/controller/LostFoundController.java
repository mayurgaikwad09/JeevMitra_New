package com.techyuva.controller;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.LostFoundDao;
import com.techyuva.model.LostFoundReport;
import com.techyuva.model.UserProfile;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Controller for the User Lost & Found Pet Management System.
 * Handles validation, Cloudinary image upload (via LostFoundDao -> CloudinaryService),
 * Firestore CRUD, search/filtering, owner permissions, dialer handoff, and auto-sync polling.
 */
public class LostFoundController {

    public static final String[] ANIMAL_TYPES = {"Dog", "Cat", "Bird", "Other"};
    public static final String[] GENDER_OPTIONS = {"Unknown", "Male", "Female"};
    public static final String[] FILTER_ANIMAL_TYPES = {"All Animals", "Dogs", "Cats", "Birds", "Other"};
    public static final String[] FILTER_STATUS_OPTIONS = {"All Status", "Lost", "Found"};

    private static final Set<String> VALID_LOST_OWNER_STATUSES = Set.of(
            LostFoundReport.STATUS_LOST,
            LostFoundReport.STATUS_REUNITED,
            LostFoundReport.STATUS_CLOSED
    );

    private static final Set<String> VALID_FOUND_OWNER_STATUSES = Set.of(
            LostFoundReport.STATUS_FOUND,
            LostFoundReport.STATUS_RETURNED_TO_OWNER,
            LostFoundReport.STATUS_CLOSED
    );

    private final LostFoundDao dao;
    private final AtomicBoolean submitInFlight = new AtomicBoolean(false);

    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollingTask;

    public LostFoundController() {
        this(new LostFoundDao());
    }

    public LostFoundController(LostFoundDao dao) {
        this.dao = dao != null ? dao : new LostFoundDao();
    }

    public CompletableFuture<List<LostFoundReport>> fetchAllReports() {
        SessionManager session = SessionManager.getInstance();
        String idToken = session.getIdToken();
        if (!session.isAuthenticated() || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to view Lost & Found reports."));
        }
        return dao.fetchAllReports(idToken);
    }

    public CompletableFuture<LostFoundReport> submitLostReport(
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
            File photoFile
    ) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to report a lost pet."));
        }

        String validationError = validateLostInput(
                petName, animalType, location, lastSeenDate, contactPhone, description, photoFile, true);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(validationError));
        }

        if (!submitInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("A report submission is already in progress."));
        }

        String uid = session.getCurrentUser().trim();
        String idToken = session.getIdToken();
        String userName = resolveCurrentUserName(session);

        return dao.uploadPetPhoto(photoFile)
                .thenCompose(secureUrl -> {
                    LostFoundReport report = LostFoundReport.newLost(
                            uid,
                            userName,
                            petName,
                            animalType,
                            breed,
                            normalizeGender(gender),
                            age,
                            color,
                            identificationMarks,
                            location,
                            lastSeenDate,
                            EmergencyContactController.formatIndianPhoneNumber(contactPhone),
                            description,
                            secureUrl
                    );
                    return dao.createReport(report, idToken);
                })
                .whenComplete((r, ex) -> submitInFlight.set(false));
    }

    public CompletableFuture<LostFoundReport> submitFoundReport(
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
            File photoFile
    ) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to report a found pet."));
        }

        String validationError = validateFoundInput(
                animalType, location, foundDate, contactPhone, description, photoFile, true);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(validationError));
        }

        if (!submitInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("A report submission is already in progress."));
        }

        String uid = session.getCurrentUser().trim();
        String idToken = session.getIdToken();
        String userName = resolveCurrentUserName(session);

        return dao.uploadPetPhoto(photoFile)
                .thenCompose(secureUrl -> {
                    LostFoundReport report = LostFoundReport.newFound(
                            uid,
                            userName,
                            animalType,
                            breed,
                            normalizeGender(gender),
                            age,
                            color,
                            identificationMarks,
                            location,
                            foundDate,
                            EmergencyContactController.formatIndianPhoneNumber(contactPhone),
                            description,
                            secureUrl
                    );
                    return dao.createReport(report, idToken);
                })
                .whenComplete((r, ex) -> submitInFlight.set(false));
    }

    public CompletableFuture<LostFoundReport> updateOwnReport(
            LostFoundReport existing,
            String petName,
            String animalType,
            String breed,
            String gender,
            String age,
            String color,
            String identificationMarks,
            String location,
            String eventDate,
            String contactPhone,
            String description,
            File replacementPhoto
    ) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to update your report."));
        }
        if (existing == null || !existing.isOwnedBy(session.getCurrentUser())) {
            return CompletableFuture.failedFuture(
                    new SecurityException("You can only edit reports that you submitted."));
        }

        String validationError = existing.isLostType()
                ? validateLostInput(petName, animalType, location, eventDate, contactPhone, description, replacementPhoto, false)
                : validateFoundInput(animalType, location, eventDate, contactPhone, description, replacementPhoto, false);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(validationError));
        }

        String idToken = session.getIdToken();
        CompletableFuture<String> photoFuture = replacementPhoto != null
                ? dao.uploadPetPhoto(replacementPhoto)
                : CompletableFuture.completedFuture(existing.getPhotoUrl());

        return photoFuture.thenCompose(photoUrl -> {
            LostFoundReport updated = existing.withUpdatedFields(
                    existing.isLostType() ? petName : existing.getPetName(),
                    animalType,
                    breed,
                    normalizeGender(gender),
                    age,
                    color,
                    identificationMarks,
                    location,
                    existing.isLostType() ? eventDate : existing.getLastSeenDate(),
                    existing.isFoundType() ? eventDate : existing.getFoundDate(),
                    EmergencyContactController.formatIndianPhoneNumber(contactPhone),
                    description,
                    photoUrl,
                    existing.getUpdateTime()
            );
            return dao.updateReportFields(updated, idToken);
        });
    }

    public CompletableFuture<LostFoundReport> updateOwnReportStatus(LostFoundReport existing, String targetStatus) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to update your report status."));
        }
        if (existing == null || !existing.isOwnedBy(session.getCurrentUser())) {
            return CompletableFuture.failedFuture(
                    new SecurityException("You can only update the status of your own reports."));
        }

        String normalized = LostFoundReport.normalizeStatus(targetStatus, existing.getReportType());
        if (!isValidOwnerStatus(existing, normalized)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Invalid status transition for this report type."));
        }

        return dao.updateReportStatus(existing, normalized, session.getIdToken());
    }

    public CompletableFuture<Void> deleteOwnReport(LostFoundReport existing) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser()) || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to delete your report."));
        }
        if (existing == null || !existing.isOwnedBy(session.getCurrentUser())) {
            return CompletableFuture.failedFuture(
                    new SecurityException("You can only remove reports that you submitted."));
        }
        return dao.deleteReport(existing.getReportId(), session.getIdToken());
    }

    /**
     * Honest system dialer handoff using the existing EmergencyContactController handler check.
     */
    public EmergencyContactController.CallResult contactByPhone(String phoneNumber) {
        String phoneErr = EmergencyContactController.validatePhoneNumber(phoneNumber);
        if (phoneErr != null) {
            return EmergencyContactController.CallResult.invalid(phoneErr);
        }
        String display = phoneNumber.trim();
        String telDigits = EmergencyContactController.sanitizePhoneNumber(display);
        if (EmergencyContactController.hasRegisteredWindowsTelHandler()) {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI.create("tel:" + telDigits));
                    return EmergencyContactController.CallResult.handedOffToDialer(
                            display,
                            "Opened your system calling application for " + display
                                    + ".\nPlease confirm and place the call there.");
                }
            } catch (Exception ex) {
                System.err.println("[LostFoundController] Dialer launch failed: " + ex.getMessage());
            }
        }
        return EmergencyContactController.CallResult.unsupported(
                display,
                "No calling application is configured on this Windows device.\n\n"
                        + "Please copy " + display + " and call from your mobile phone.");
    }

    // -------------------------------------------------------------------------
    // AUTO-SYNC POLLING
    // -------------------------------------------------------------------------

    public synchronized void startAutoRefresh(
            int intervalSeconds,
            Consumer<List<LostFoundReport>> onData,
            Consumer<String> onError
    ) {
        stopAutoRefresh();
        int safeInterval = Math.max(5, Math.min(intervalSeconds, 30));
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jeevmitra-lostfound-poller");
            t.setDaemon(true);
            return t;
        });
        pollingTask = poller.scheduleAtFixedRate(() -> {
            if (!SessionManager.getInstance().isAuthenticated()) {
                return;
            }
            fetchAllReports().whenComplete((list, ex) -> {
                if (ex != null) {
                    if (onError != null) {
                        onError.accept(FirebaseAuthService.extractUserMessage(ex));
                    }
                } else if (onData != null) {
                    onData.accept(list);
                }
            });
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

    // -------------------------------------------------------------------------
    // VALIDATION, FILTERING & DYNAMIC COUNTS (PURE HELPERS)
    // -------------------------------------------------------------------------

    public static String validateLostInput(
            String petName,
            String animalType,
            String location,
            String lastSeenDate,
            String contactPhone,
            String description,
            File photoFile,
            boolean photoRequired
    ) {
        if (isBlank(petName)) {
            return "Please enter the pet's name.";
        }
        if (isBlank(animalType)) {
            return "Please select the animal type.";
        }
        if (isBlank(location)) {
            return "Please enter the last seen location.";
        }
        if (isBlank(lastSeenDate)) {
            return "Please select the last seen date.";
        }
        String phoneError = EmergencyContactController.validatePhoneNumber(contactPhone);
        if (phoneError != null) {
            return phoneError;
        }
        if (isBlank(description)) {
            return "Please enter an additional description.";
        }
        if (photoRequired || photoFile != null) {
            return CloudinaryService.validateImageFile(photoFile);
        }
        return null;
    }

    public static String validateFoundInput(
            String animalType,
            String location,
            String foundDate,
            String contactPhone,
            String description,
            File photoFile,
            boolean photoRequired
    ) {
        if (isBlank(animalType)) {
            return "Please select the animal type.";
        }
        if (isBlank(location)) {
            return "Please enter the found location.";
        }
        if (isBlank(foundDate)) {
            return "Please select the found date.";
        }
        String phoneError = EmergencyContactController.validatePhoneNumber(contactPhone);
        if (phoneError != null) {
            return phoneError;
        }
        if (isBlank(description)) {
            return "Please enter an additional description.";
        }
        if (photoRequired || photoFile != null) {
            return CloudinaryService.validateImageFile(photoFile);
        }
        return null;
    }

    public static boolean isValidOwnerStatus(LostFoundReport report, String status) {
        if (report == null || status == null) {
            return false;
        }
        return report.isLostType()
                ? VALID_LOST_OWNER_STATUSES.contains(status)
                : VALID_FOUND_OWNER_STATUSES.contains(status);
    }

    public static List<LostFoundReport> filterReports(
            List<LostFoundReport> all,
            String rawQuery,
            String animalFilter,
            String statusFilter,
            String locationFilter,
            boolean activeOnly
    ) {
        List<LostFoundReport> result = new ArrayList<>();
        if (all == null) {
            return result;
        }
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        String animalTarget = normalizeAnimalFilter(animalFilter);
        String statusTarget = statusFilter == null ? "All Status" : statusFilter.trim();
        String locationTarget = locationFilter == null ? "All Locations" : locationFilter.trim();

        for (LostFoundReport r : all) {
            if (activeOnly && !r.isActive()) {
                continue;
            }
            if (!query.isEmpty() && !matchesQuery(r, query)) {
                continue;
            }
            if (!animalTarget.isEmpty() && !matchesAnimal(r, animalTarget)) {
                continue;
            }
            if (!matchesStatusFilter(r, statusTarget)) {
                continue;
            }
            if (!"All Locations".equalsIgnoreCase(locationTarget)
                    && !locationTarget.isEmpty()
                    && (r.getLocation() == null || !r.getLocation().toLowerCase(Locale.ROOT)
                    .contains(locationTarget.toLowerCase(Locale.ROOT)))) {
                continue;
            }
            result.add(r);
        }
        return result;
    }

    public static List<String> extractUniqueLocations(List<LostFoundReport> reports) {
        Set<String> sorted = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (reports != null) {
            for (LostFoundReport r : reports) {
                if (!isBlank(r.getLocation())) {
                    sorted.add(r.getLocation().trim());
                }
            }
        }
        List<String> list = new ArrayList<>();
        list.add("All Locations");
        list.addAll(sorted);
        return list;
    }

    public static long countActive(List<LostFoundReport> reports) {
        return reports == null ? 0 : reports.stream().filter(LostFoundReport::isActive).count();
    }

    public static long countActiveLost(List<LostFoundReport> reports) {
        return reports == null ? 0 : reports.stream()
                .filter(r -> r.isActive() && LostFoundReport.STATUS_LOST.equals(r.getStatus()))
                .count();
    }

    public static long countActiveFound(List<LostFoundReport> reports) {
        return reports == null ? 0 : reports.stream()
                .filter(r -> r.isActive() && LostFoundReport.STATUS_FOUND.equals(r.getStatus()))
                .count();
    }

    public static long countCompleted(List<LostFoundReport> reports) {
        return reports == null ? 0 : reports.stream().filter(LostFoundReport::isCompleted).count();
    }

    private static boolean matchesQuery(LostFoundReport r, String q) {
        return contains(r.getPetName(), q)
                || contains(r.getAnimalType(), q)
                || contains(r.getBreed(), q)
                || contains(r.getLocation(), q)
                || contains(r.getColor(), q)
                || contains(r.getIdentificationMarks(), q)
                || contains(r.getDescription(), q)
                || contains(r.getReportId(), q);
    }

    private static boolean matchesAnimal(LostFoundReport r, String targetSingular) {
        String actual = r.getAnimalType() == null ? "" : r.getAnimalType().trim().toLowerCase(Locale.ROOT);
        if ("other".equals(targetSingular)) {
            return "other".equals(actual)
                    || (!actual.equals("dog") && !actual.equals("cat") && !actual.equals("bird"));
        }
        return actual.equals(targetSingular);
    }

    private static String normalizeAnimalFilter(String filter) {
        if (filter == null || filter.isBlank() || "All Animals".equalsIgnoreCase(filter.trim())) {
            return "";
        }
        String lower = filter.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "dogs", "dog" -> "dog";
            case "cats", "cat" -> "cat";
            case "birds", "bird" -> "bird";
            case "other" -> "other";
            default -> lower.endsWith("s") ? lower.substring(0, lower.length() - 1) : lower;
        };
    }

    private static boolean matchesStatusFilter(LostFoundReport r, String statusFilter) {
        if (isBlank(statusFilter) || "All Status".equalsIgnoreCase(statusFilter)) {
            return true;
        }
        String s = statusFilter.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("lost")) {
            return LostFoundReport.STATUS_LOST.equals(r.getStatus()) || r.isLostType() && r.isActive();
        }
        if (s.startsWith("found")) {
            return LostFoundReport.STATUS_FOUND.equals(r.getStatus()) || r.isFoundType() && r.isActive();
        }
        if (s.startsWith("reunited")) {
            return LostFoundReport.STATUS_REUNITED.equals(r.getStatus());
        }
        if (s.startsWith("returned")) {
            return LostFoundReport.STATUS_RETURNED_TO_OWNER.equals(r.getStatus());
        }
        if (s.startsWith("closed")) {
            return LostFoundReport.STATUS_CLOSED.equals(r.getStatus());
        }
        return true;
    }

    private static String normalizeGender(String raw) {
        if (isBlank(raw) || "Unknown".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return raw.trim();
    }

    private static String resolveCurrentUserName(SessionManager session) {
        UserProfile profile = session.getCurrentProfile();
        if (profile != null && !isBlank(profile.getDisplayName())) {
            return profile.getDisplayName().trim();
        }
        return !isBlank(session.getDisplayName()) ? session.getDisplayName().trim() : "User";
    }

    private static boolean contains(String haystack, String needleLower) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
