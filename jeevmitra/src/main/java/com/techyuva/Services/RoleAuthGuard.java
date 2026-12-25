package com.techyuva.Services;

import com.techyuva.Services.FirebaseAuthService.AuthException;
import com.techyuva.Services.FirebaseAuthService.AuthResponse;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.model.DoctorRequest;
import com.techyuva.model.RescueRequest;
import com.techyuva.model.UserProfile;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Coordinates Firebase Authentication with authoritative Firestore role and
 * account-status verification so every login panel enforces strict role checks.
 */
public final class RoleAuthGuard {

    private RoleAuthGuard() {
        // Utility class
    }

    /**
     * Dedicated Admin login flow:
     * 1. Authenticates via Firebase Authentication (Email/Password).
     * 2. Retrieves the profile document directly from users/{uid}.
     * 3. Verifies role is EXACTLY "admin".
     * 4. Verifies profile email matches the authenticated email.
     * 5. Verifies account is not disabled/inactive (if status is present).
     */
    public static CompletableFuture<AuthorizedSession> authenticateAndAuthorizeAdmin(
            FirebaseAuthService authService,
            FirestoreUserService userService,
            String email,
            String password
    ) {
        return authService.login(email, password)
                .thenCompose(auth -> userService.fetchUserProfile(auth.getLocalId(), auth.getIdToken())
                        .thenApply(profile -> {
                            String denial = verifyAdminProfile(profile, auth.getEmail());
                            if (denial != null) {
                                System.err.println("[RoleAuthGuard] Admin access denied: role="
                                        + (profile != null ? profile.getRawRole() : "NONE")
                                        + " | status=" + (profile != null ? profile.getAccountStatus() : "NONE"));
                                throw new AuthException("ADMIN_DENIED", denial);
                            }
                            return new AuthorizedSession(auth, profile);
                        }));
    }

    /**
     * Verifies that the users/{uid} document satisfies all Admin login requirements:
     * - document exists
     * - role field is exactly "admin"
     * - document email matches authenticated Firebase email
     * - status (if present) is active
     */
    public static String verifyAdminProfile(UserProfile profile, String authenticatedEmail) {
        if (profile == null) {
            return "Admin profile document was not found at 'users/{uid}'.";
        }
        if (!"admin".equals(profile.getRawRole())) {
            return "Access denied. This account does not have admin role privileges.";
        }
        String authEmail = authenticatedEmail == null ? "" : authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        String docEmail = profile.getEmail() == null ? "" : profile.getEmail().trim().toLowerCase(Locale.ROOT);
        if (authEmail.isEmpty() || docEmail.isEmpty() || !authEmail.equals(docEmail)) {
            return "Access denied. Profile email does not match the authenticated account.";
        }
        String status = profile.getAccountStatus();
        if (status != null && !status.isBlank() && !UserProfile.STATUS_ACTIVE.equalsIgnoreCase(status)) {
            return "This Admin account is not active. Please contact support.";
        }
        return null;
    }

    /**
     * Authenticates via Firebase Auth, retrieves the profile from Firestore users/{uid},
     * and enforces role and approval status.
     * For Doctor and Rescue logins, if users/{uid} does not yet exist, checks
     * doctor_requests/{uid} or rescue_requests/{uid} to return accurate pending/rejected messages.
     */
    public static CompletableFuture<AuthorizedSession> authenticateAndAuthorize(
            FirebaseAuthService authService,
            FirestoreUserService userService,
            String email,
            String password,
            String expectedRole
    ) {
        return authenticateAndAuthorize(
                authService, userService, new ApprovalService(), email, password, expectedRole);
    }

    /**
     * Overload accepting an ApprovalService instance (useful for testing and DI).
     */
    public static CompletableFuture<AuthorizedSession> authenticateAndAuthorize(
            FirebaseAuthService authService,
            FirestoreUserService userService,
            ApprovalService approvalService,
            String email,
            String password,
            String expectedRole
    ) {
        String normalizedExpected = expectedRole == null ? "" : expectedRole.trim().toUpperCase(Locale.ROOT);
        boolean isApprovalRole = UserProfile.ROLE_DOCTOR.equals(normalizedExpected)
                || UserProfile.ROLE_RESCUE.equals(normalizedExpected);

        if (isApprovalRole) {
            return authenticateApprovalRole(
                    authService, userService, approvalService, email, password, normalizedExpected);
        }

        return authService.login(email, password)
                .thenCompose(auth -> userService.fetchProfileForRole(
                                normalizedExpected, auth.getLocalId(), auth.getIdToken())
                        .thenApply(profile -> {
                            String denial = verifyRoleAndStatus(profile, normalizedExpected);
                            if (denial != null) {
                                String errorCode = determineErrorCode(profile, normalizedExpected);
                                SessionManager.getInstance().clearSession();
                                System.err.println("[RoleAuthGuard] Access denied: expectedRole="
                                        + normalizedExpected + " | actualRole="
                                        + (profile != null ? profile.getRole() : "NONE")
                                        + " | status=" + (profile != null ? profile.getAccountStatus() : "NONE")
                                        + " | code=" + errorCode);
                                throw new AuthException(errorCode, denial);
                            }
                            if (UserProfile.ROLE_ADMIN.equals(normalizedExpected) && !auth.hasAdminClaim()) {
                                System.out.println("[RoleAuthGuard] Admin verified via admins/{uid} "
                                        + "(role=admin, status=active). Consider adding custom claim admin:true "
                                        + "for defense-in-depth.");
                            }
                            return new AuthorizedSession(auth, profile);
                        }));
    }

    private static CompletableFuture<AuthorizedSession> authenticateApprovalRole(
            FirebaseAuthService authService,
            FirestoreUserService userService,
            ApprovalService approvalService,
            String email,
            String password,
            String expectedRole
    ) {
        return authService.login(email, password)
                .thenCompose(auth -> userService.fetchUserProfile(auth.getLocalId(), auth.getIdToken())
                        .thenApply(profile -> {
                            String denial = verifyApprovalRoleProfile(profile, expectedRole);
                            if (denial != null) {
                                String errorCode = determineErrorCode(profile, expectedRole);
                                SessionManager.getInstance().clearSession();
                                System.err.println("[RoleAuthGuard] Approval-role access denied: expectedRole="
                                        + expectedRole + " | actualRole="
                                        + (profile != null ? profile.getRole() : "NONE")
                                        + " | status=" + (profile != null ? profile.getAccountStatus() : "NONE")
                                        + " | code=" + errorCode);
                                throw new AuthException(errorCode, denial);
                            }
                            return new AuthorizedSession(auth, profile);
                        })
                        .exceptionallyCompose(ex -> {
                            Throwable cause = unwrapCause(ex);
                            if (cause instanceof ProfileException pe
                                    && "PROFILE_MISSING".equals(pe.getErrorCode())) {
                                return checkPendingRequestFallback(approvalService, auth, expectedRole);
                            }
                            return CompletableFuture.failedFuture(cause);
                        }));
    }

    private static CompletableFuture<AuthorizedSession> checkPendingRequestFallback(
            ApprovalService approvalService,
            AuthResponse auth,
            String expectedRole
    ) {
        CompletableFuture<String> statusFuture;
        if (UserProfile.ROLE_DOCTOR.equals(expectedRole)) {
            statusFuture = approvalService.fetchDoctorRequest(auth.getLocalId(), auth.getIdToken())
                    .thenApply(req -> req == null ? null : req.getApprovalStatus());
        } else {
            statusFuture = approvalService.fetchRescueRequest(auth.getLocalId(), auth.getIdToken())
                    .thenApply(req -> req == null ? null : req.getApprovalStatus());
        }

        return statusFuture
                .handle((reqStatus, err) -> {
                    SessionManager.getInstance().clearSession();
                    if (err != null) {
                        Throwable cause = unwrapCause(err);
                        if (cause instanceof ProfileException pe
                                && "PERMISSION_DENIED".equals(pe.getErrorCode())) {
                            throw pe;
                        }
                        throw new AuthException("PROFILE_MISSING", "Your user profile could not be found.");
                    }
                    String normalized = reqStatus == null ? "" : reqStatus.trim().toLowerCase(Locale.ROOT);
                    if ("pending".equals(normalized) || "pending_approval".equals(normalized)) {
                        throw new AuthException("PENDING_APPROVAL", "Your account is waiting for Admin approval.");
                    }
                    if ("rejected".equals(normalized)) {
                        throw new AuthException("ACCOUNT_REJECTED",
                                "Your registration request was rejected. Please contact Admin.");
                    }
                    throw new AuthException("PROFILE_MISSING", "Your user profile could not be found.");
                });
    }

    /**
     * Verifies a users/{uid} profile specifically for Doctor and Rescue portals
     * using the exact approval-system error messages.
     */
    public static String verifyApprovalRoleProfile(UserProfile profile, String expectedRole) {
        if (profile == null) {
            return "Your user profile could not be found.";
        }
        String actualRole = profile.getRole() == null ? "" : profile.getRole().trim().toUpperCase(Locale.ROOT);
        String expected = expectedRole == null ? "" : expectedRole.trim().toUpperCase(Locale.ROOT);
        if (!actualRole.equals(expected)) {
            return "You are not authorized to access this portal.";
        }
        String status = profile.getAccountStatus() == null ? "" : profile.getAccountStatus().trim().toUpperCase(Locale.ROOT);
        if (UserProfile.STATUS_PENDING_APPROVAL.equals(status) || UserProfile.STATUS_PENDING.equals(status)) {
            return "Your account is waiting for Admin approval.";
        }
        if (UserProfile.STATUS_REJECTED.equals(status)) {
            return "Your registration request was rejected. Please contact Admin.";
        }
        if (!profile.isApproved()) {
            return "Your account is currently disabled. Please contact Admin.";
        }
        return null;
    }

    /**
     * Returns null when the profile is authorized for expectedRole, or a clear
     * user-facing message explaining why login was denied.
     */
    public static String verifyRoleAndStatus(UserProfile profile, String expectedRole) {
        if (profile == null) {
            return "Your user profile could not be found.";
        }

        String actualRole = profile.getRole() == null ? "" : profile.getRole().trim().toUpperCase(Locale.ROOT);
        String expected = expectedRole == null ? "" : expectedRole.trim().toUpperCase(Locale.ROOT);

        if (!actualRole.equals(expected)) {
            if (UserProfile.ROLE_DOCTOR.equals(expected) || UserProfile.ROLE_RESCUE.equals(expected)) {
                return "You are not authorized to access this portal.";
            }
            String friendlyActual = UserProfile.friendlyRoleName(actualRole);
            return "This account is registered as a " + friendlyActual
                    + ". Please use " + friendlyActual + " Login.";
        }

        String status = profile.getAccountStatus() == null ? "" : profile.getAccountStatus().trim().toUpperCase(Locale.ROOT);
        if (UserProfile.STATUS_PENDING_APPROVAL.equals(status)
                || UserProfile.STATUS_PENDING.equals(status)) {
            return "Your account is waiting for Admin approval.";
        }
        if (UserProfile.STATUS_REJECTED.equals(status)) {
            return "Your registration request was rejected. Please contact Admin.";
        }
        if (!profile.isApproved()) {
            return "Your account is currently disabled. Please contact support.";
        }

        return null;
    }

    private static Throwable unwrapCause(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String determineErrorCode(UserProfile profile, String expectedRole) {
        if (profile == null) {
            return "PROFILE_MISSING";
        }
        String actualRole = profile.getRole() == null ? "" : profile.getRole().trim().toUpperCase();
        if (!actualRole.equals(expectedRole)) {
            return "ROLE_MISMATCH";
        }
        if (profile.isPendingApproval()) {
            return "PENDING_APPROVAL";
        }
        if (UserProfile.STATUS_REJECTED.equals(profile.getAccountStatus())) {
            return "ACCOUNT_REJECTED";
        }
        return "ACCOUNT_DISABLED";
    }

    /**
     * Pairs a verified Firebase Auth response with its authoritative Firestore profile.
     */
    public record AuthorizedSession(AuthResponse authResponse, UserProfile userProfile) {
    }
}
