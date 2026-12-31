package com.techyuva.model;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Represents a pet adoption listing stored in the shared Firestore collection: adoption.
 */
public class AdoptionListing {

    public static final String COLLECTION_ADOPTION = "adoption";

    public static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_AVAILABLE = "AVAILABLE";
    public static final String STATUS_ADOPTION_PENDING = "ADOPTION_PENDING";
    public static final String STATUS_ADOPTED = "ADOPTED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CLOSED = "CLOSED";
    public static final String STATUS_INFO_REQUESTED = "INFO_REQUESTED";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private String petId;
    private String ownerId;
    private String ownerName;
    private String petName;
    private String petType;
    private String breed;
    private String age;
    private String ageGroup;
    private int ageMonths;
    private String gender;
    private String color;
    private String weight;
    private String vaccinationStatus;
    private String healthCondition;
    private String neuteredSpayed;
    private String personality;
    private String friendlyWithChildren;
    private String friendlyWithAnimals;
    private String specialCare;
    private List<String> images;
    private String primaryImageUrl;
    private String location;
    private String city;
    private String contactNumber;
    private String preferredContactMethod;
    private String adoptionReason;
    private String status;
    private String rejectionReason;
    private String adminNotes;
    private String createdAt;
    private String updatedAt;
    private String approvedAt;
    private String adoptedAt;

    public AdoptionListing() {
        this.images = new ArrayList<>();
        this.status = STATUS_PENDING_APPROVAL;
    }

    public AdoptionListing(
            String petId,
            String ownerId,
            String ownerName,
            String petName,
            String petType,
            String breed,
            String age,
            String ageGroup,
            int ageMonths,
            String gender,
            String color,
            String weight,
            String vaccinationStatus,
            String healthCondition,
            String neuteredSpayed,
            String personality,
            String friendlyWithChildren,
            String friendlyWithAnimals,
            String specialCare,
            List<String> images,
            String primaryImageUrl,
            String location,
            String city,
            String contactNumber,
            String preferredContactMethod,
            String adoptionReason,
            String status,
            String rejectionReason,
            String adminNotes,
            String createdAt,
            String updatedAt,
            String approvedAt,
            String adoptedAt
    ) {
        this.petId = safe(petId);
        this.ownerId = safe(ownerId);
        this.ownerName = safe(ownerName);
        this.petName = safe(petName);
        this.petType = safe(petType);
        this.breed = safe(breed);
        this.age = safe(age);
        this.ageMonths = ageMonths > 0 ? ageMonths : estimateAgeMonths(age);
        this.ageGroup = isBlank(ageGroup) ? deriveAgeGroup(this.ageMonths) : ageGroup.trim();
        this.gender = safe(gender);
        this.color = safe(color);
        this.weight = safe(weight);
        this.vaccinationStatus = safe(vaccinationStatus);
        this.healthCondition = safe(healthCondition);
        this.neuteredSpayed = safe(neuteredSpayed);
        this.personality = safe(personality);
        this.friendlyWithChildren = safe(friendlyWithChildren);
        this.friendlyWithAnimals = safe(friendlyWithAnimals);
        this.specialCare = safe(specialCare);
        this.images = images != null ? new ArrayList<>(images) : new ArrayList<>();
        this.primaryImageUrl = resolvePrimaryImage(primaryImageUrl, this.images);
        this.location = safe(location);
        this.city = safe(city);
        this.contactNumber = safe(contactNumber);
        this.preferredContactMethod = safe(preferredContactMethod);
        this.adoptionReason = safe(adoptionReason);
        this.status = normalizeStatus(status);
        this.rejectionReason = safe(rejectionReason);
        this.adminNotes = safe(adminNotes);
        this.createdAt = safe(createdAt);
        this.updatedAt = safe(updatedAt);
        this.approvedAt = safe(approvedAt);
        this.adoptedAt = safe(adoptedAt);
    }

    public static String generateListingId() {
        StringBuilder sb = new StringBuilder("JM-ADP-");
        for (int i = 0; i < 6; i++) {
            sb.append(ID_CHARS.charAt(RANDOM.nextInt(ID_CHARS.length())));
        }
        return sb.toString();
    }

    public static String normalizeStatus(String raw) {
        if (isBlank(raw)) return STATUS_PENDING_APPROVAL;
        String up = raw.trim().toUpperCase(Locale.ROOT);
        return switch (up) {
            case STATUS_PENDING_APPROVAL,
                    STATUS_APPROVED,
                    STATUS_AVAILABLE,
                    STATUS_ADOPTION_PENDING,
                    STATUS_ADOPTED,
                    STATUS_REJECTED,
                    STATUS_CLOSED,
                    STATUS_INFO_REQUESTED -> up;
            default -> STATUS_PENDING_APPROVAL;
        };
    }

    public static boolean isValidHttpsUrl(String url) {
        if (isBlank(url)) return false;
        String trimmed = url.trim().toLowerCase(Locale.ROOT);
        return trimmed.startsWith("https://");
    }

    public static int estimateAgeMonths(String ageText) {
        if (isBlank(ageText)) return 0;
        String s = ageText.trim().toLowerCase(Locale.ROOT);
        StringBuilder numBuf = new StringBuilder();
        boolean seenDigit = false;
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c) || (c == '.' && seenDigit)) {
                numBuf.append(c);
                seenDigit = true;
            } else if (seenDigit) {
                break;
            }
        }
        if (numBuf.isEmpty()) return 0;
        double val;
        try {
            val = Double.parseDouble(numBuf.toString());
        } catch (NumberFormatException ex) {
            return 0;
        }
        if (s.contains("week")) return Math.max(1, (int) Math.round(val / 4.3));
        if (s.contains("day")) return 1;
        if (s.contains("month") || s.contains("mo")) return Math.max(1, (int) Math.round(val));
        if (s.contains("year") || s.contains("yr")) return Math.max(1, (int) Math.round(val * 12));
        return Math.max(1, (int) Math.round(val * 12));
    }

    public static String deriveAgeGroup(int months) {
        if (months <= 0) return "Young";
        if (months <= 10) return "Puppy/Kitten";
        if (months <= 24) return "Young";
        if (months <= 84) return "Adult";
        return "Senior";
    }

    public static String resolvePrimaryImage(String primary, List<String> allImages) {
        if (isValidHttpsUrl(primary)) return primary.trim();
        if (allImages != null) {
            for (String url : allImages) {
                if (isValidHttpsUrl(url)) return url.trim();
            }
        }
        return "";
    }

    public boolean isPubliclyAvailable() {
        return STATUS_APPROVED.equals(status) || STATUS_AVAILABLE.equals(status);
    }

    public boolean isPendingReview() {
        return STATUS_PENDING_APPROVAL.equals(status) || STATUS_INFO_REQUESTED.equals(status);
    }

    public String getStatusDisplayLabel() {
        return switch (status) {
            case STATUS_PENDING_APPROVAL -> "Pending Approval";
            case STATUS_INFO_REQUESTED -> "Info Requested";
            case STATUS_APPROVED -> "Approved";
            case STATUS_AVAILABLE -> "Available";
            case STATUS_ADOPTION_PENDING -> "Adoption Pending";
            case STATUS_ADOPTED -> "Adopted";
            case STATUS_REJECTED -> "Rejected";
            case STATUS_CLOSED -> "Closed";
            default -> status;
        };
    }

    public String getDisplayLocation() {
        if (!isBlank(city) && !isBlank(location) && !location.toLowerCase(Locale.ROOT).contains(city.toLowerCase(Locale.ROOT))) {
            return location + ", " + city;
        }
        return !isBlank(location) ? location : (!isBlank(city) ? city : "Unknown");
    }

    // --- Getters & Setters ---

    public String getPetId() { return petId; }
    public void setPetId(String petId) { this.petId = safe(petId); }

    public String getOwnerId() { return ownerId; }
    public void setOwnerId(String ownerId) { this.ownerId = safe(ownerId); }

    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = safe(ownerName); }

    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = safe(petName); }

    public String getPetType() { return petType; }
    public void setPetType(String petType) { this.petType = safe(petType); }

    public String getBreed() { return breed; }
    public void setBreed(String breed) { this.breed = safe(breed); }

    public String getAge() { return age; }
    public void setAge(String age) {
        this.age = safe(age);
        this.ageMonths = estimateAgeMonths(this.age);
        this.ageGroup = deriveAgeGroup(this.ageMonths);
    }

    public String getAgeGroup() { return ageGroup; }
    public void setAgeGroup(String ageGroup) { this.ageGroup = safe(ageGroup); }

    public int getAgeMonths() { return ageMonths; }
    public void setAgeMonths(int ageMonths) { this.ageMonths = Math.max(0, ageMonths); }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = safe(gender); }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = safe(color); }

    public String getWeight() { return weight; }
    public void setWeight(String weight) { this.weight = safe(weight); }

    public String getVaccinationStatus() { return vaccinationStatus; }
    public void setVaccinationStatus(String vaccinationStatus) { this.vaccinationStatus = safe(vaccinationStatus); }

    public String getHealthCondition() { return healthCondition; }
    public void setHealthCondition(String healthCondition) { this.healthCondition = safe(healthCondition); }

    public String getNeuteredSpayed() { return neuteredSpayed; }
    public void setNeuteredSpayed(String neuteredSpayed) { this.neuteredSpayed = safe(neuteredSpayed); }

    public String getPersonality() { return personality; }
    public void setPersonality(String personality) { this.personality = safe(personality); }

    public String getFriendlyWithChildren() { return friendlyWithChildren; }
    public void setFriendlyWithChildren(String friendlyWithChildren) { this.friendlyWithChildren = safe(friendlyWithChildren); }

    public String getFriendlyWithAnimals() { return friendlyWithAnimals; }
    public void setFriendlyWithAnimals(String friendlyWithAnimals) { this.friendlyWithAnimals = safe(friendlyWithAnimals); }

    public String getSpecialCare() { return specialCare; }
    public void setSpecialCare(String specialCare) { this.specialCare = safe(specialCare); }

    public List<String> getImages() { return Collections.unmodifiableList(images); }
    public void setImages(List<String> images) {
        this.images = images != null ? new ArrayList<>(images) : new ArrayList<>();
        this.primaryImageUrl = resolvePrimaryImage(this.primaryImageUrl, this.images);
    }

    public String getPrimaryImageUrl() { return resolvePrimaryImage(primaryImageUrl, images); }
    public void setPrimaryImageUrl(String primaryImageUrl) { this.primaryImageUrl = resolvePrimaryImage(primaryImageUrl, images); }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = safe(location); }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = safe(city); }

    public String getContactNumber() { return contactNumber; }
    public void setContactNumber(String contactNumber) { this.contactNumber = safe(contactNumber); }

    public String getPreferredContactMethod() { return preferredContactMethod; }
    public void setPreferredContactMethod(String preferredContactMethod) { this.preferredContactMethod = safe(preferredContactMethod); }

    public String getAdoptionReason() { return adoptionReason; }
    public void setAdoptionReason(String adoptionReason) { this.adoptionReason = safe(adoptionReason); }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = normalizeStatus(status); }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = safe(rejectionReason); }

    public String getAdminNotes() { return adminNotes; }
    public void setAdminNotes(String adminNotes) { this.adminNotes = safe(adminNotes); }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = safe(createdAt); }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = safe(updatedAt); }

    public String getApprovedAt() { return approvedAt; }
    public void setApprovedAt(String approvedAt) { this.approvedAt = safe(approvedAt); }

    public String getAdoptedAt() { return adoptedAt; }
    public void setAdoptedAt(String adoptedAt) { this.adoptedAt = safe(adoptedAt); }

    private static String safe(String s) { return s == null ? "" : s.trim(); }
    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
