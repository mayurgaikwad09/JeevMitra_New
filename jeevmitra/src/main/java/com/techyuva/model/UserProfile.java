package com.techyuva.model;

import java.util.Locale;

/**
 * Represents a JeevMitra profile stored in Cloud Firestore under:
 * users/{uid}, doctors/{uid}, rescues/{uid}, or admins/{uid}.
 * Never contains passwords or authentication tokens.
 */
public final class UserProfile {

    public static final String ROLE_USER = "USER";
    public static final String ROLE_DOCTOR = "DOCTOR";
    public static final String ROLE_RESCUE = "RESCUE";
    public static final String ROLE_ADMIN = "ADMIN";

    public static final String COLLECTION_USERS = "users";
    public static final String COLLECTION_DOCTORS = "doctors";
    public static final String COLLECTION_RESCUES = "rescues";
    public static final String COLLECTION_ADMINS = "admins";
    public static final String COLLECTION_DOCTOR_REQUESTS = "doctor_requests";
    public static final String COLLECTION_RESCUE_REQUESTS = "rescue_requests";

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_DISABLED = "DISABLED";

    private final String uid;
    private final String fullName;
    private final String email;
    private final String mobileNumber;
    private final String address;
    private final String profileImageUrl;
    private final String role;
    private final String rawRole;
    private final String createdAt;
    private final String accountStatus;
    private final String accountType;

    // Doctor-specific details
    private final String qualification;
    private final String medicalRegistrationNumber;
    private final String clinicName;

    // Rescue-specific details
    private final String organizationName;
    private final String contactPersonName;
    private final String organizationAddress;
    private final String verificationDetails;

    public UserProfile(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String role,
            String createdAt,
            String accountStatus,
            String qualification,
            String medicalRegistrationNumber,
            String clinicName,
            String organizationName,
            String contactPersonName,
            String organizationAddress,
            String verificationDetails
    ) {
        this(uid, fullName, email, mobileNumber, role, role, createdAt, accountStatus, null,
                qualification, medicalRegistrationNumber, clinicName,
                organizationName, contactPersonName, organizationAddress, verificationDetails);
    }

    public UserProfile(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String role,
            String rawRole,
            String createdAt,
            String accountStatus,
            String accountType,
            String qualification,
            String medicalRegistrationNumber,
            String clinicName,
            String organizationName,
            String contactPersonName,
            String organizationAddress,
            String verificationDetails
    ) {
        this(uid, fullName, email, mobileNumber, null, null, role, rawRole, createdAt, accountStatus,
                accountType, qualification, medicalRegistrationNumber, clinicName,
                organizationName, contactPersonName, organizationAddress, verificationDetails);
    }

    public UserProfile(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String address,
            String profileImageUrl,
            String role,
            String rawRole,
            String createdAt,
            String accountStatus,
            String accountType,
            String qualification,
            String medicalRegistrationNumber,
            String clinicName,
            String organizationName,
            String contactPersonName,
            String organizationAddress,
            String verificationDetails
    ) {
        this.uid = uid;
        this.fullName = fullName;
        this.email = email;
        this.mobileNumber = mobileNumber;
        this.address = address;
        this.profileImageUrl = profileImageUrl;
        this.rawRole = rawRole;
        this.role = role != null ? role.trim().toUpperCase() : null;
        this.createdAt = createdAt;
        this.accountStatus = accountStatus != null ? accountStatus.trim().toUpperCase() : null;
        this.accountType = accountType;
        this.qualification = qualification;
        this.medicalRegistrationNumber = medicalRegistrationNumber;
        this.clinicName = clinicName;
        this.organizationName = organizationName;
        this.contactPersonName = contactPersonName;
        this.organizationAddress = organizationAddress;
        this.verificationDetails = verificationDetails;
    }

    public UserProfile withUpdatedProfile(
            String newFullName,
            String newMobileNumber,
            String newAddress,
            String newProfileImageUrl
    ) {
        return new UserProfile(
                this.uid,
                newFullName != null ? newFullName : this.fullName,
                this.email,
                newMobileNumber != null ? newMobileNumber : this.mobileNumber,
                newAddress != null ? newAddress : this.address,
                newProfileImageUrl != null ? newProfileImageUrl : this.profileImageUrl,
                this.role,
                this.rawRole,
                this.createdAt,
                this.accountStatus,
                this.accountType,
                this.qualification,
                this.medicalRegistrationNumber,
                this.clinicName,
                this.organizationName,
                this.contactPersonName,
                this.organizationAddress,
                this.verificationDetails
        );
    }

    public static UserProfile forUser(String uid, String fullName, String email, String mobile, String createdAt) {
        return new UserProfile(
                uid, fullName, email, mobile, ROLE_USER, createdAt, STATUS_ACTIVE,
                null, null, null, null, null, null, null
        );
    }

    public static UserProfile forDoctor(
            String uid, String fullName, String email, String mobile, String createdAt,
            String qualification, String registrationNumber, String clinicName
    ) {
        return new UserProfile(
                uid, fullName, email, mobile, ROLE_DOCTOR, createdAt, STATUS_PENDING_APPROVAL,
                qualification, registrationNumber, clinicName, null, null, null, null
        );
    }

    public static UserProfile forRescue(
            String uid, String organizationName, String contactPersonName, String email, String mobile,
            String createdAt, String organizationAddress, String verificationDetails
    ) {
        return new UserProfile(
                uid, contactPersonName, email, mobile, ROLE_RESCUE, createdAt, STATUS_PENDING_APPROVAL,
                null, null, null, organizationName, contactPersonName, organizationAddress, verificationDetails
        );
    }

    public boolean isApproved() {
        return STATUS_APPROVED.equals(accountStatus) || STATUS_ACTIVE.equals(accountStatus);
    }

    public boolean isPendingApproval() {
        return STATUS_PENDING_APPROVAL.equals(accountStatus) || STATUS_PENDING.equals(accountStatus);
    }

    public boolean isRejected() {
        return STATUS_REJECTED.equals(accountStatus);
    }

    /**
     * Maps a role code to its dedicated Firestore collection name:
     * users, doctors, rescues, or admins.
     */
    public static String collectionForRole(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            throw new IllegalArgumentException("Role must not be empty.");
        }
        return switch (roleCode.trim().toUpperCase(Locale.ROOT)) {
            case ROLE_USER -> COLLECTION_USERS;
            case ROLE_DOCTOR -> COLLECTION_DOCTORS;
            case ROLE_RESCUE -> COLLECTION_RESCUES;
            case ROLE_ADMIN -> COLLECTION_ADMINS;
            default -> throw new IllegalArgumentException("Unsupported role: " + roleCode);
        };
    }

    public String getDisplayName() {
        if (ROLE_RESCUE.equals(role) && isNotBlank(organizationName)) {
            return organizationName;
        }
        if (isNotBlank(fullName)) {
            return fullName;
        }
        if (isNotBlank(contactPersonName)) {
            return contactPersonName;
        }
        return email;
    }

    public static String friendlyRoleName(String roleCode) {
        if (roleCode == null) {
            return "Unknown";
        }
        return switch (roleCode.trim().toUpperCase()) {
            case ROLE_USER -> "User";
            case ROLE_DOCTOR -> "Doctor";
            case ROLE_RESCUE -> "Rescue";
            case ROLE_ADMIN -> "Admin";
            default -> roleCode;
        };
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    public String getUid() { return uid; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getMobileNumber() { return mobileNumber; }
    public String getAddress() { return address; }
    public String getProfileImageUrl() { return profileImageUrl; }
    public String getRole() { return role; }
    public String getRawRole() { return rawRole; }
    public String getCreatedAt() { return createdAt; }
    public String getAccountStatus() { return accountStatus; }
    public String getAccountType() { return accountType; }
    public String getQualification() { return qualification; }
    public String getMedicalRegistrationNumber() { return medicalRegistrationNumber; }
    public String getClinicName() { return clinicName; }
    public String getOrganizationName() { return organizationName; }
    public String getContactPersonName() { return contactPersonName; }
    public String getOrganizationAddress() { return organizationAddress; }
    public String getVerificationDetails() { return verificationDetails; }

    @Override
    public String toString() {
        return "UserProfile{uid='" + uid + "', role='" + role + "', accountStatus='" + accountStatus + "'}";
    }
}
