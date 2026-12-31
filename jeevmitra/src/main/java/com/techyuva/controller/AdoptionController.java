package com.techyuva.controller;

import com.techyuva.Services.FirestoreRequestGuard;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.AdoptionDao;
import com.techyuva.model.AdoptionListing;
import com.techyuva.model.AdoptionRequest;
import com.techyuva.model.UserProfile;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Controller for the two-way Pet Adoption Module:
 *   - User A submits/edits/closes/deletes pet listings (Give a Pet for Adoption)
 *   - Admin approves/rejects/requests info/closes listings and finalizes adoptions
 *   - User B browses approved listings and submits adoption requests (Adopt a Pet)
 *   - Owner reviews and accepts/rejects applicants for their own pets
 */
public class AdoptionController {

    private final AdoptionDao dao;
    private final AtomicBoolean submitListingInFlight = new AtomicBoolean(false);
    private final AtomicBoolean submitRequestInFlight = new AtomicBoolean(false);

    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollingTask;

    public AdoptionController() {
        this(new AdoptionDao());
    }

    public AdoptionController(AdoptionDao dao) {
        this.dao = dao != null ? dao : new AdoptionDao();
    }

    // ================= VALIDATION HELPERS (PURE / TESTABLE) =================

    public static String validateListingForm(
            String petName,
            String petType,
            String age,
            String gender,
            String color,
            String vaccinationStatus,
            String healthCondition,
            String adoptionReason,
            String location,
            String city,
            String contactNumber,
            boolean declarationAccepted,
            int imageCount
    ) {
        if (isBlank(petName)) return "Please enter the pet's name.";
        if (isBlank(petType)) return "Please select or enter the pet type.";
        if (isBlank(age)) return "Please enter the pet's age (e.g., 8 months, 2 years).";
        if (isBlank(gender)) return "Please select the pet's gender.";
        if (isBlank(color)) return "Please enter the pet's color.";
        if (isBlank(vaccinationStatus)) return "Please select vaccination status.";
        if (isBlank(healthCondition)) return "Please enter the pet's health condition.";
        if (imageCount <= 0) return "Please upload at least one clear photo of the pet.";
        if (isBlank(adoptionReason)) return "Please enter the reason for giving the pet for adoption.";
        if (isBlank(location)) return "Please enter the pet's current location.";
        if (isBlank(city)) return "Please enter the city.";
        if (!isValidPhone(contactNumber)) return "Please enter a valid contact phone number (10+ digits).";
        if (!declarationAccepted) {
            return "Please confirm the owner/caretaker declaration checkbox before submitting.";
        }
        return null;
    }

    public static String validateAdoptionRequestForm(
            String applicantName,
            String applicantContact,
            String applicantAddress,
            String city,
            String housingType,
            String adoptionReason,
            boolean guidelinesAccepted
    ) {
        if (isBlank(applicantName)) return "Please enter your full name.";
        if (!isValidPhone(applicantContact)) return "Please enter a valid contact number (10+ digits).";
        if (isBlank(applicantAddress)) return "Please enter your home address.";
        if (isBlank(city)) return "Please enter your city.";
        if (isBlank(housingType)) return "Please select your housing type.";
        if (isBlank(adoptionReason)) return "Please explain why you would like to adopt this pet.";
        if (!guidelinesAccepted) return "Please accept the adoption guidelines & responsibility checkbox.";
        return null;
    }

    public static boolean isValidPhone(String phone) {
        if (isBlank(phone)) return false;
        String digits = phone.replaceAll("[^0-9]", "");
        return digits.length() >= 10 && digits.length() <= 13;
    }

    /**
     * Prevents a user from requesting their own pet or submitting duplicate active requests
     * for the same pet listing.
     */
    public static String checkCanSubmitRequest(
            AdoptionListing listing, String currentUid, List<AdoptionRequest> myRequests
    ) {
        if (listing == null || isBlank(listing.getPetId())) {
            return "Invalid pet listing.";
        }
        if (isBlank(listing.getOwnerId())) {
            return "Missing owner information for this pet listing.";
        }
        if (isBlank(currentUid)) {
            return "Please sign in to apply for adoption.";
        }
        if (!listing.isPubliclyAvailable()) {
            return "This pet is no longer open for new adoption requests.";
        }
        if (myRequests != null) {
            for (AdoptionRequest r : myRequests) {
                if (listing.getPetId().equals(r.getPetId())
                        && currentUid.trim().equals(r.getApplicantId())
                        && r.isActive()) {
                    return "You have already submitted an adoption request for this pet.";
                }
            }
        }
        return null;
    }

    /** Prevents deleting a listing that currently has an active adoption request. */
    public static String checkCanDeleteListing(
            AdoptionListing listing, List<AdoptionRequest> petRequests
    ) {
        if (listing == null || isBlank(listing.getPetId())) {
            return "Invalid listing.";
        }
        if (AdoptionListing.STATUS_ADOPTED.equals(listing.getStatus())) {
            return "Completed adoption records cannot be deleted.";
        }
        if (petRequests != null) {
            for (AdoptionRequest r : petRequests) {
                if (listing.getPetId().equals(r.getPetId()) && r.isActive()) {
                    return "Cannot delete this listing because it has an active adoption request ("
                            + r.getRequestId() + "). Please reject or close requests first.";
                }
            }
        }
        return null;
    }

    /** Pure search + 7-filter + 4-sort pipeline over real Firestore listings. */
    public static List<AdoptionListing> filterAndSortListings(
            List<AdoptionListing> source,
            String query,
            String petType,
            String breedQuery,
            String ageGroup,
            String gender,
            String cityOrLocation,
            String vaccinationStatus,
            String healthCondition,
            String sortBy
    ) {
        if (source == null) return List.of();
        String q = norm(query);
        String bq = norm(breedQuery);
        String loc = norm(cityOrLocation);

        List<AdoptionListing> result = new ArrayList<>();
        for (AdoptionListing p : source) {
            if (p == null) continue;
            if (!q.isEmpty()) {
                boolean match = norm(p.getPetName()).contains(q)
                        || norm(p.getBreed()).contains(q)
                        || norm(p.getPetType()).contains(q)
                        || norm(p.getCity()).contains(q)
                        || norm(p.getLocation()).contains(q)
                        || norm(p.getPersonality()).contains(q)
                        || norm(p.getPetId()).contains(q);
                if (!match) continue;
            }
            if (!isAll(petType) && !p.getPetType().equalsIgnoreCase(petType.trim())) continue;
            if (!bq.isEmpty() && !isAll(breedQuery) && !norm(p.getBreed()).contains(bq)) continue;
            if (!isAll(ageGroup) && !p.getAgeGroup().equalsIgnoreCase(ageGroup.trim())) continue;
            if (!isAll(gender) && !p.getGender().equalsIgnoreCase(gender.trim())) continue;
            if (!loc.isEmpty() && !isAll(cityOrLocation)
                    && !(norm(p.getCity()).contains(loc) || norm(p.getLocation()).contains(loc))) continue;
            if (!isAll(vaccinationStatus)
                    && !p.getVaccinationStatus().equalsIgnoreCase(vaccinationStatus.trim())) continue;
            if (!isAll(healthCondition)
                    && !p.getHealthCondition().equalsIgnoreCase(healthCondition.trim())) continue;
            result.add(p);
        }

        String sort = sortBy == null ? "Newest" : sortBy.trim();
        switch (sort) {
            case "Oldest" -> result.sort(Comparator.comparing(AdoptionListing::getCreatedAt, Comparator.naturalOrder()));
            case "Youngest Pets" -> result.sort(Comparator.comparingInt(AdoptionListing::getAgeMonths));
            case "Oldest Pets" -> result.sort(Comparator.comparingInt(AdoptionListing::getAgeMonths).reversed());
            default -> result.sort(Comparator.comparing(AdoptionListing::getCreatedAt, Comparator.reverseOrder()));
        }
        return result;
    }

    // ================= USER LISTING ACTIONS =================

    public CompletableFuture<AdoptionListing> submitNewListing(
            AdoptionListing draft,
            List<File> imageFiles,
            int primaryImageIndex,
            Consumer<String> progressCallback
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to submit a pet for adoption."));
        }
        if (!submitListingInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("A listing submission is already in progress."));
        }

        String uid = s.getCurrentUser().trim();
        String token = s.getIdToken();
        UserProfile profile = s.getCurrentProfile();
        String ownerName = profile != null && !isBlank(profile.getDisplayName())
                ? profile.getDisplayName() : draft.getOwnerName();

        return dao.uploadPetImages(imageFiles, progressCallback)
                .thenCompose(urls -> {
                    if (urls.isEmpty()) {
                        return CompletableFuture.failedFuture(
                                new IllegalStateException("No valid image URLs were returned from Cloudinary."));
                    }
                    if (progressCallback != null) progressCallback.accept("Saving adoption listing to Firebase...");
                    int pIdx = (primaryImageIndex >= 0 && primaryImageIndex < urls.size()) ? primaryImageIndex : 0;
                    String primaryUrl = urls.get(pIdx);

                    draft.setPetId(AdoptionListing.generateListingId());
                    draft.setOwnerId(uid);
                    draft.setOwnerName(ownerName);
                    draft.setImages(urls);
                    draft.setPrimaryImageUrl(primaryUrl);
                    draft.setStatus(AdoptionListing.STATUS_PENDING_APPROVAL);
                    draft.setRejectionReason("");
                    draft.setAdminNotes("");
                    return dao.createListing(draft, token);
                })
                .whenComplete((r, ex) -> submitListingInFlight.set(false));
    }

    public CompletableFuture<Void> updateOwnerListing(
            AdoptionListing existing,
            List<String> keptExistingUrls,
            List<File> newImageFiles,
            int primaryIndexInCombined,
            Consumer<String> progressCallback
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in first."));
        }
        if (existing == null || !s.getCurrentUser().trim().equals(existing.getOwnerId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only edit your own listings."));
        }
        String token = s.getIdToken();

        return dao.uploadPetImages(newImageFiles, progressCallback)
                .thenCompose(uploadedUrls -> {
                    List<String> combined = new ArrayList<>();
                    if (keptExistingUrls != null) combined.addAll(keptExistingUrls);
                    combined.addAll(uploadedUrls);
                    if (combined.isEmpty()) {
                        return CompletableFuture.failedFuture(
                                new IllegalArgumentException("A listing must keep at least one photo."));
                    }
                    int pIdx = (primaryIndexInCombined >= 0 && primaryIndexInCombined < combined.size())
                            ? primaryIndexInCombined : 0;
                    String primaryUrl = combined.get(pIdx);

                    Map<String, Object> fields = new LinkedHashMap<>();
                    fields.put("petName", existing.getPetName());
                    fields.put("petType", existing.getPetType());
                    fields.put("breed", existing.getBreed());
                    fields.put("age", existing.getAge());
                    fields.put("ageGroup", existing.getAgeGroup());
                    fields.put("ageMonths", existing.getAgeMonths());
                    fields.put("gender", existing.getGender());
                    fields.put("color", existing.getColor());
                    fields.put("weight", existing.getWeight());
                    fields.put("vaccinationStatus", existing.getVaccinationStatus());
                    fields.put("healthCondition", existing.getHealthCondition());
                    fields.put("neuteredSpayed", existing.getNeuteredSpayed());
                    fields.put("personality", existing.getPersonality());
                    fields.put("friendlyWithChildren", existing.getFriendlyWithChildren());
                    fields.put("friendlyWithAnimals", existing.getFriendlyWithAnimals());
                    fields.put("specialCare", existing.getSpecialCare());
                    fields.put("images", combined);
                    fields.put("primaryImageUrl", primaryUrl);
                    fields.put("location", existing.getLocation());
                    fields.put("city", existing.getCity());
                    fields.put("contactNumber", existing.getContactNumber());
                    fields.put("preferredContactMethod", existing.getPreferredContactMethod());
                    fields.put("adoptionReason", existing.getAdoptionReason());
                    if (progressCallback != null) progressCallback.accept("Updating listing...");
                    return dao.updateListingFields(existing.getPetId(), fields, new String[0], token);
                });
    }

    public CompletableFuture<Void> closeOwnerListing(AdoptionListing listing) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || !s.getCurrentUser().trim().equals(listing.getOwnerId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only close your own listings."));
        }
        return dao.updateListingFields(listing.getPetId(),
                Map.of("status", AdoptionListing.STATUS_CLOSED), new String[0], s.getIdToken());
    }

    public CompletableFuture<Void> deleteOwnerListing(AdoptionListing listing) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || !s.getCurrentUser().trim().equals(listing.getOwnerId())) {
            return CompletableFuture.failedFuture(new SecurityException("You can only delete your own listings."));
        }
        String token = s.getIdToken();
        return dao.fetchRequestsForOwner(s.getCurrentUser(), token)
                .thenCompose(reqs -> {
                    String err = checkCanDeleteListing(listing, reqs);
                    if (err != null) {
                        return CompletableFuture.failedFuture(new IllegalStateException(err));
                    }
                    return dao.deleteListing(listing.getPetId(), token);
                });
    }

    // ================= DATA LOADING =================

    public CompletableFuture<List<AdoptionListing>> loadAvailableListings() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in to browse adoptable pets."));
        }
        return dao.fetchAvailableListings(s.getIdToken());
    }

    public CompletableFuture<List<AdoptionListing>> loadMyListings() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in to view your listings."));
        }
        return dao.fetchListingsForOwner(s.getCurrentUser(), s.getIdToken());
    }

    public CompletableFuture<List<AdoptionRequest>> loadMySubmittedRequests() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in to view your requests."));
        }
        return dao.fetchRequestsForApplicant(s.getCurrentUser(), s.getIdToken());
    }

    public CompletableFuture<List<AdoptionRequest>> loadRequestsForMyPets() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in to view incoming requests."));
        }
        return dao.fetchRequestsForOwner(s.getCurrentUser(), s.getIdToken());
    }

    public CompletableFuture<List<AdoptionListing>> loadAllListingsAdmin() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        return dao.fetchAllListings(s.getIdToken());
    }

    public CompletableFuture<List<AdoptionRequest>> loadAllRequestsAdmin() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        return dao.fetchAllRequests(s.getIdToken());
    }

    // ================= ADOPTION REQUEST ACTIONS (USER B & OWNER) =================

    public CompletableFuture<AdoptionRequest> submitAdoptionRequest(
            AdoptionListing listing, AdoptionRequest request
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in to adopt a pet."));
        }
        String uid = s.getCurrentUser().trim();
        String token = s.getIdToken();

        if (!submitRequestInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("An adoption request is already being submitted."));
        }

        return dao.fetchRequestsForApplicant(uid, token)
                .thenCompose(myReqs -> {
                    String guardErr = checkCanSubmitRequest(listing, uid, myReqs);
                    if (guardErr != null) {
                        return CompletableFuture.failedFuture(new IllegalStateException(guardErr));
                    }
                    request.setRequestId(AdoptionRequest.generateRequestId());
                    request.setPetId(listing.getPetId());
                    request.setPetName(listing.getPetName());
                    request.setOwnerId(listing.getOwnerId());
                    request.setApplicantId(uid);
                    request.setStatus(AdoptionRequest.STATUS_PENDING);
                    return dao.createAdoptionRequest(request, token);
                })
                .whenComplete((r, ex) -> submitRequestInFlight.set(false));
    }

    public CompletableFuture<Void> ownerAcceptRequest(AdoptionRequest req, String remarks) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || req == null || !s.getCurrentUser().trim().equals(req.getOwnerId())) {
            return CompletableFuture.failedFuture(new SecurityException("Only the pet owner can accept this request."));
        }
        return dao.acceptRequestByOwnerAtomic(req.getRequestId(), req.getPetId(), remarks, s.getIdToken());
    }

    public CompletableFuture<Void> ownerRejectRequest(AdoptionRequest req, String remarks) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || req == null || !s.getCurrentUser().trim().equals(req.getOwnerId())) {
            return CompletableFuture.failedFuture(new SecurityException("Only the pet owner can reject this request."));
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("status", AdoptionRequest.STATUS_OWNER_REJECTED);
        fields.put("ownerRemarks", remarks == null ? "" : remarks.trim());
        return dao.updateRequestFields(req.getRequestId(), fields, new String[]{"reviewedAt"}, s.getIdToken());
    }

    // ================= ADMIN ACTIONS =================

    public CompletableFuture<Void> adminApproveListing(AdoptionListing listing, String adminNotes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        return dao.updateListingStatus(
                listing.getPetId(), AdoptionListing.STATUS_AVAILABLE, "",
                adminNotes == null ? "" : adminNotes.trim(),
                new String[]{"approvedAt"}, s.getIdToken());
    }

    public CompletableFuture<Void> adminRejectListing(AdoptionListing listing, String reason) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        if (isBlank(reason)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please provide a rejection reason."));
        }
        return dao.updateListingStatus(
                listing.getPetId(), AdoptionListing.STATUS_REJECTED, reason.trim(),
                "", new String[0], s.getIdToken());
    }

    public CompletableFuture<Void> adminRequestMoreInfo(AdoptionListing listing, String notes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        if (isBlank(notes)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please specify what information is needed."));
        }
        return dao.updateListingStatus(
                listing.getPetId(), AdoptionListing.STATUS_INFO_REQUESTED, "",
                notes.trim(), new String[0], s.getIdToken());
    }

    public CompletableFuture<Void> adminCloseListing(AdoptionListing listing, String notes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        return dao.updateListingStatus(
                listing.getPetId(), AdoptionListing.STATUS_CLOSED, "",
                notes == null ? "" : notes.trim(), new String[0], s.getIdToken());
    }

    public CompletableFuture<Void> adminDeleteListing(AdoptionListing listing) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        return dao.deleteListing(listing.getPetId(), s.getIdToken());
    }

    public CompletableFuture<Void> adminApproveRequest(AdoptionRequest req, String adminNotes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("status", AdoptionRequest.STATUS_APPROVED);
        fields.put("adminNotes", adminNotes == null ? "" : adminNotes.trim());
        return dao.updateRequestFields(req.getRequestId(), fields, new String[]{"reviewedAt"}, s.getIdToken());
    }

    public CompletableFuture<Void> adminRejectRequest(AdoptionRequest req, String adminNotes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("status", AdoptionRequest.STATUS_REJECTED);
        fields.put("adminNotes", adminNotes == null ? "" : adminNotes.trim());
        return dao.updateRequestFields(req.getRequestId(), fields, new String[]{"reviewedAt"}, s.getIdToken());
    }

    public CompletableFuture<Void> adminCompleteAdoption(AdoptionRequest req, String adminNotes) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(new IllegalStateException("Please sign in as Admin."));
        }
        return dao.completeAdoptionAtomic(req.getRequestId(), req.getPetId(), adminNotes, s.getIdToken());
    }

    // ================= AUTO-SYNC POLLING =================

    public synchronized void startAutoRefresh(int intervalSeconds, Runnable onTick) {
        stopAutoRefresh();
        int safeInterval = Math.max(5, intervalSeconds);
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "adoption-auto-sync");
            t.setDaemon(true);
            return t;
        });
        pollingTask = poller.scheduleWithFixedDelay(() -> {
            if (!SessionManager.getInstance().isAuthenticated()) {
                stopAutoRefresh();
                return;
            }
            if (FirestoreRequestGuard.getInstance().isInCooldown()) {
                return;
            }
            if (onTick != null) {
                try { onTick.run(); } catch (Exception ignored) { }
            }
        }, safeInterval, safeInterval, TimeUnit.SECONDS);
    }

    public synchronized void stopAutoRefresh() {
        if (pollingTask != null) {
            pollingTask.cancel(true);
            pollingTask = null;
        }
        if (poller != null) {
            poller.shutdownNow();
            poller = null;
        }
    }

    private static boolean isAll(String value) {
        if (isBlank(value)) return true;
        String low = value.trim().toLowerCase(Locale.ROOT);
        return low.startsWith("all ") || low.startsWith("any ");
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
