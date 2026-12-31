package com.techyuva.model;

/**
 * Represents a Rescue registration request stored in Firestore at rescue_requests/{uid}.
 * Never stores passwords or authentication tokens.
 */
public final class RescueRequest {

    private final String uid;
    private final String fullName;
    private final String email;
    private final String mobileNumber;
    private final String organizationName;
    private final String organizationAddress;
    private final String rescueExperience;
    private final String role;
    private final String approvalStatus;
    private final String createdAt;
    private final String approvedAt;
    private final String approvedBy;
    private final String rejectedAt;
    private final String rejectionReason;

    public RescueRequest(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String organizationName,
            String organizationAddress,
            String rescueExperience,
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
        this.organizationName = organizationName;
        this.organizationAddress = organizationAddress;
        this.rescueExperience = rescueExperience;
        this.role = role != null ? role : "rescue";
        this.approvalStatus = approvalStatus != null ? approvalStatus : "pending";
        this.createdAt = createdAt;
        this.approvedAt = approvedAt;
        this.approvedBy = approvedBy;
        this.rejectedAt = rejectedAt;
        this.rejectionReason = rejectionReason;
    }

    public static RescueRequest newPending(
            String uid,
            String fullName,
            String email,
            String mobileNumber,
            String organizationName,
            String organizationAddress,
            String rescueExperience,
            String createdAt
    ) {
        return new RescueRequest(
                uid, fullName, email, mobileNumber,
                organizationName, organizationAddress, rescueExperience,
                "rescue", "pending", createdAt,
                null, null, null, null
        );
    }

    public String getUid() { return uid; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getMobileNumber() { return mobileNumber; }
    public String getOrganizationName() { return organizationName; }
    public String getOrganizationAddress() { return organizationAddress; }
    public String getRescueExperience() { return rescueExperience; }
    public String getRole() { return role; }
    public String getApprovalStatus() { return approvalStatus; }
    public String getCreatedAt() { return createdAt; }
    public String getApprovedAt() { return approvedAt; }
    public String getApprovedBy() { return approvedBy; }
    public String getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }

    @Override
    public String toString() {
        return "RescueRequest{uid='" + uid + "', approvalStatus='" + approvalStatus + "'}";
    }
}
