package com.techyuva.model;

/**
 * Represents a Doctor registration request stored in Firestore at doctor_requests/{uid}.
 * Never stores passwords or authentication tokens.
 */
public final class DoctorRequest {

    private final String uid;
    private final String fullName;
    private final String email;
    private final String mobileNumber;
    private final String specialization;
    private final String qualification;
    private final String clinicName;
    private final String experience;
    private final String registrationNumber;
    private final String role;
    private final String approvalStatus;
    private final String createdAt;
    private final String approvedAt;
    private final String approvedBy;
    private final String rejectedAt;
    private final String rejectionReason;

    public DoctorRequest(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String specialization,
            String qualification,
            String clinicName,
            String experience,
            String registrationNumber,
            String role,
            String approvalStatus,
            String createdAt,
            String approvedAt,
            String approvedBy,
            String rejectedAt,
            String rejectionReason
    ) {
        this.uid = uid;
        this.fullName = fullName;
        this.email = email;
        this.mobileNumber = mobileNumber;
        this.specialization = specialization;
        this.qualification = qualification;
        this.clinicName = clinicName;
        this.experience = experience;
        this.registrationNumber = registrationNumber;
        this.role = role != null ? role : "doctor";
        this.approvalStatus = approvalStatus != null ? approvalStatus : "pending";
        this.createdAt = createdAt;
        this.approvedAt = approvedAt;
        this.approvedBy = approvedBy;
        this.rejectedAt = rejectedAt;
        this.rejectionReason = rejectionReason;
    }

    public static DoctorRequest newPending(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String specialization,
            String qualification,
            String clinicName,
            String experience,
            String registrationNumber,
            String createdAt
    ) {
        return new DoctorRequest(
                uid, fullName, email, mobileNumber,
                specialization, qualification, clinicName, experience, registrationNumber,
                "doctor", "pending", createdAt,
                null, null, null, null
        );
    }

    public String getUid() { return uid; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getMobileNumber() { return mobileNumber; }
    public String getSpecialization() { return specialization; }
    public String getQualification() { return qualification; }
    public String getClinicName() { return clinicName; }
    public String getExperience() { return experience; }
    public String getRegistrationNumber() { return registrationNumber; }
    public String getRole() { return role; }
    public String getApprovalStatus() { return approvalStatus; }
    public String getCreatedAt() { return createdAt; }
    public String getApprovedAt() { return approvedAt; }
    public String getApprovedBy() { return approvedBy; }
    public String getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }

    @Override
    public String toString() {
        return "DoctorRequest{uid='" + uid + "', approvalStatus='" + approvalStatus + "'}";
    }
}
