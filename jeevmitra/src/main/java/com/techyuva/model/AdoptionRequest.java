package com.techyuva.model;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Represents an adoption application stored in the shared Firestore collection: adoption_requests.
 */
public class AdoptionRequest {

    public static final String COLLECTION_ADOPTION_REQUESTS = "adoption_requests";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_OWNER_ACCEPTED = "OWNER_ACCEPTED";
    public static final String STATUS_OWNER_REJECTED = "OWNER_REJECTED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private String requestId;
    private String petId;
    private String petName;
    private String ownerId;
    private String applicantId;
    private String applicantName;
    private String applicantContact;
    private String applicantEmail;
    private String applicantAddress;
    private String city;
    private String housingType;
    private String previousPetExperience;
    private String adoptionReason;
    private boolean longTermCare;
    private boolean homeVerificationReady;
    private String status;
    private String ownerRemarks;
    private String adminNotes;
    private String createdAt;
    private String updatedAt;
    private String reviewedAt;

    public AdoptionRequest() {
        this.status = STATUS_PENDING;
    }

    public AdoptionRequest(
            String requestId,
            String petId,
            String petName,
            String ownerId,
            String applicantId,
            String applicantName,
            String applicantContact,
            String applicantEmail,
            String applicantAddress,
            String city,
            String housingType,
            String previousPetExperience,
            String adoptionReason,
            boolean longTermCare,
            boolean homeVerificationReady,
            String status,
            String ownerRemarks,
            String adminNotes,
            String createdAt,
            String updatedAt,
            String reviewedAt
    ) {
        this.requestId = safe(requestId);
        this.petId = safe(petId);
        this.petName = safe(petName);
        this.ownerId = safe(ownerId);
        this.applicantId = safe(applicantId);
        this.applicantName = safe(applicantName);
        this.applicantContact = safe(applicantContact);
        this.applicantEmail = safe(applicantEmail);
        this.applicantAddress = safe(applicantAddress);
        this.city = safe(city);
        this.housingType = safe(housingType);
        this.previousPetExperience = safe(previousPetExperience);
        this.adoptionReason = safe(adoptionReason);
        this.longTermCare = longTermCare;
        this.homeVerificationReady = homeVerificationReady;
        this.status = normalizeStatus(status);
        this.ownerRemarks = safe(ownerRemarks);
        this.adminNotes = safe(adminNotes);
        this.createdAt = safe(createdAt);
        this.updatedAt = safe(updatedAt);
        this.reviewedAt = safe(reviewedAt);
    }

    public static String generateRequestId() {
        StringBuilder sb = new StringBuilder("JM-ARQ-");
        for (int i = 0; i < 6; i++) {
            sb.append(ID_CHARS.charAt(RANDOM.nextInt(ID_CHARS.length())));
        }
        return sb.toString();
    }

    public static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) return STATUS_PENDING;
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return switch (up) {
            case STATUS_PENDING,
                    STATUS_OWNER_ACCEPTED,
                    STATUS_OWNER_REJECTED,
                    STATUS_APPROVED,
                    STATUS_COMPLETED,
                    STATUS_REJECTED,
                    STATUS_CANCELLED -> up;
            default -> STATUS_PENDING;
        };
    }

    /** True while the request is actively blocking duplicate requests or listing deletion. */
    public boolean isActive() {
        return STATUS_PENDING.equals(status)
                || STATUS_OWNER_ACCEPTED.equals(status)
                || STATUS_APPROVED.equals(status);
    }

    public String getStatusDisplayLabel() {
        return switch (status) {
            case STATUS_PENDING -> "Pending";
            case STATUS_OWNER_ACCEPTED -> "Owner Accepted";
            case STATUS_OWNER_REJECTED -> "Owner Rejected";
            case STATUS_APPROVED -> "Admin Approved";
            case STATUS_COMPLETED -> "Completed";
            case STATUS_REJECTED -> "Rejected";
            case STATUS_CANCELLED -> "Cancelled";
            default -> status;
        };
    }

    // --- Getters & Setters ---

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = safe(requestId); }

    public String getPetId() { return petId; }
    public void setPetId(String petId) { this.petId = safe(petId); }

    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = safe(petName); }

    public String getOwnerId() { return ownerId; }
    public void setOwnerId(String ownerId) { this.ownerId = safe(ownerId); }

    public String getApplicantId() { return applicantId; }
    public void setApplicantId(String applicantId) { this.applicantId = safe(applicantId); }

    public String getApplicantName() { return applicantName; }
    public void setApplicantName(String applicantName) { this.applicantName = safe(applicantName); }

    public String getApplicantContact() { return applicantContact; }
    public void setApplicantContact(String applicantContact) { this.applicantContact = safe(applicantContact); }

    public String getApplicantEmail() { return applicantEmail; }
    public void setApplicantEmail(String applicantEmail) { this.applicantEmail = safe(applicantEmail); }

    public String getApplicantAddress() { return applicantAddress; }
    public void setApplicantAddress(String applicantAddress) { this.applicantAddress = safe(applicantAddress); }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = safe(city); }

    public String getHousingType() { return housingType; }
    public void setHousingType(String housingType) { this.housingType = safe(housingType); }

    public String getPreviousPetExperience() { return previousPetExperience; }
    public void setPreviousPetExperience(String previousPetExperience) { this.previousPetExperience = safe(previousPetExperience); }

    public String getAdoptionReason() { return adoptionReason; }
    public void setAdoptionReason(String adoptionReason) { this.adoptionReason = safe(adoptionReason); }

    public boolean isLongTermCare() { return longTermCare; }
    public void setLongTermCare(boolean longTermCare) { this.longTermCare = longTermCare; }

    public boolean isHomeVerificationReady() { return homeVerificationReady; }
    public void setHomeVerificationReady(boolean homeVerificationReady) { this.homeVerificationReady = homeVerificationReady; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = normalizeStatus(status); }

    public String getOwnerRemarks() { return ownerRemarks; }
    public void setOwnerRemarks(String ownerRemarks) { this.ownerRemarks = safe(ownerRemarks); }

    public String getAdminNotes() { return adminNotes; }
    public void setAdminNotes(String adminNotes) { this.adminNotes = safe(adminNotes); }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = safe(createdAt); }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = safe(updatedAt); }

    public String getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(String reviewedAt) { this.reviewedAt = safe(reviewedAt); }

    private static String safe(String s) { return s == null ? "" : s.trim(); }
}
