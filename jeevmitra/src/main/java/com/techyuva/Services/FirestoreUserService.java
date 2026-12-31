package com.techyuva.Services;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.UserProfile;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Reads and writes role-specific profile documents in Cloud Firestore:
 * - users/{uid}
 * - doctors/{uid}
 * - rescues/{uid}
 * - admins/{uid}
 * Authenticates requests with the user's Firebase ID token (Authorization: Bearer).
 */
public class FirestoreUserService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final Gson gson = new Gson();

    public FirestoreUserService() {
        this(SHARED_CLIENT);
    }

    public FirestoreUserService(HttpClient client) {
        this.client = client != null ? client : SHARED_CLIENT;
    }

    /**
     * Persists a newly registered profile in its role-specific collection
     * (users/{uid}, doctors/{uid}, or rescues/{uid}).
     * Public ADMIN creation is strictly rejected client-side and in Firestore rules.
     */
    public CompletableFuture<UserProfile> saveUserProfile(UserProfile profile, String idToken) {
        if (profile == null || isBlank(profile.getUid())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", "Missing or invalid Firebase user UID for profile creation."));
        }
        if (UserProfile.ROLE_ADMIN.equalsIgnoreCase(profile.getRole())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("ADMIN_FORBIDDEN", "Admin accounts cannot be created through public registration."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Missing authentication token for profile creation."));
        }

        String collection;
        try {
            collection = UserProfile.collectionForRole(profile.getRole());
        } catch (IllegalArgumentException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_ROLE", ex.getMessage(), ex));
        }

        HttpRequest request;
        try {
            String url = FirebaseConfig.getFirestoreDocumentUrl(collection, profile.getUid());
            JsonObject doc = toFirestoreDocument(profile);
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + idToken)
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(gson.toJson(doc)))
                    .build();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("REQUEST_ERROR", "Could not prepare profile save request.", ex));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    int status = response.statusCode();
                    if (status >= 200 && status < 300) {
                        JsonObject savedJson = FirebaseAuthService.parseJsonObjectSafely(response.body());
                        if (savedJson == null) {
                            throw new ProfileException(
                                    "INVALID_RESPONSE",
                                    "Profile write returned an empty or invalid response from Firestore.");
                        }
                        return fromFirestoreDocument(profile.getUid(), savedJson);
                    }
                    throw translateHttpError("saveUserProfile(" + collection + ")", status, response.body(),
                            "Could not save your profile to Firebase.");
                })
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof ProfileException pe) {
                        throw pe;
                    }
                    throw translateNetworkException(cause);
                });
    }

    /**
     * Updates ONLY safe, user-editable fields on users/{uid} using Firestore updateMask.
     * Protected fields (uid, email, role, status, accountStatus, approvalStatus,
     * approvedAt, approvedBy, createdAt) are never included or modified.
     */
    public CompletableFuture<UserProfile> updateUserProfile(
            String uid,
            String fullName,
            String mobileNumber,
            String address,
            String profileImageUrl,
            String idToken
    ) {
        if (isBlank(uid)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", "Missing authenticated user UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Your session has expired. Please log in again."));
        }
        if (isBlank(fullName)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("VALIDATION_ERROR", "Full name cannot be empty."));
        }

        StringBuilder mask = new StringBuilder();
        mask.append("?updateMask.fieldPaths=fullName")
                .append("&updateMask.fieldPaths=mobileNumber")
                .append("&updateMask.fieldPaths=address");

        JsonObject fields = new JsonObject();
        putStringField(fields, "fullName", fullName.trim());
        putStringField(fields, "mobileNumber", mobileNumber == null ? "" : mobileNumber.trim());
        putStringField(fields, "address", address == null ? "" : address.trim());

        if (profileImageUrl != null) {
            mask.append("&updateMask.fieldPaths=profileImageUrl");
            putStringField(fields, "profileImageUrl", profileImageUrl.trim());
        }

        JsonObject document = new JsonObject();
        document.add("fields", fields);

        HttpRequest request;
        try {
            String url = FirebaseConfig.getFirestoreDocumentUrl(UserProfile.COLLECTION_USERS, uid) + mask;
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + idToken)
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(gson.toJson(document)))
                    .build();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("REQUEST_ERROR", "Could not prepare profile update request.", ex));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    int status = response.statusCode();
                    if (status >= 200 && status < 300) {
                        JsonObject savedJson = FirebaseAuthService.parseJsonObjectSafely(response.body());
                        if (savedJson == null) {
                            throw new ProfileException(
                                    "INVALID_RESPONSE",
                                    "Profile update returned an empty or invalid response from Firestore.");
                        }
                        return fromFirestoreDocument(uid, savedJson);
                    }
                    throw translateHttpError("updateUserProfile(" + UserProfile.COLLECTION_USERS + ")",
                            status, response.body(), "Could not update your profile in Firebase.");
                })
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof ProfileException pe) {
                        throw pe;
                    }
                    throw translateNetworkException(cause);
                });
    }

    /**
     * Retrieves users/{uid} (kept for backwards compatibility).
     */
    public CompletableFuture<UserProfile> fetchUserProfile(String uid, String idToken) {
        return fetchProfile(UserProfile.COLLECTION_USERS, uid, idToken);
    }

    /**
     * Retrieves the profile document for the specified role from its dedicated
     * Firestore collection (users, doctors, rescues, or admins).
     */
    public CompletableFuture<UserProfile> fetchProfileForRole(String expectedRole, String uid, String idToken) {
        String collection;
        try {
            collection = UserProfile.collectionForRole(expectedRole);
        } catch (IllegalArgumentException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_ROLE", ex.getMessage(), ex));
        }
        return fetchProfile(collection, uid, idToken);
    }

    /**
     * Retrieves a profile document from the given Firestore collection keyed by Firebase UID.
     */
    public CompletableFuture<UserProfile> fetchProfile(String collection, String uid, String idToken) {
        if (isBlank(collection) || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Authentication details are missing."));
        }

        HttpRequest request;
        try {
            String url = FirebaseConfig.getFirestoreDocumentUrl(collection, uid);
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", "Bearer " + idToken)
                    .GET()
                    .build();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("REQUEST_ERROR", "Could not prepare profile lookup request.", ex));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    int status = response.statusCode();
                    if (status >= 200 && status < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(response.body());
                        if (json == null) {
                            throw new ProfileException(
                                    "INVALID_RESPONSE",
                                    "Received an invalid profile response from Firebase.");
                        }
                        return fromFirestoreDocument(uid, json);
                    }
                    throw translateHttpError("fetchProfile(" + collection + ")", status, response.body(),
                            "Could not retrieve your account profile.");
                })
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof ProfileException pe) {
                        throw pe;
                    }
                    throw translateNetworkException(cause);
                });
    }

    public static JsonObject toFirestoreDocument(UserProfile profile) {
        String normalizedEmail = profile.getEmail() == null
                ? ""
                : profile.getEmail().trim().toLowerCase(Locale.ROOT);
        String normalizedRole = profile.getRole() == null
                ? ""
                : profile.getRole().trim().toLowerCase(Locale.ROOT);
        String normalizedStatus = profile.getAccountStatus() == null
                ? ""
                : profile.getAccountStatus().trim().toLowerCase(Locale.ROOT);
        String approvalStatus = UserProfile.ROLE_USER.equalsIgnoreCase(normalizedRole)
                && "active".equals(normalizedStatus)
                ? "approved"
                : normalizedStatus;

        JsonObject fields = new JsonObject();
        putStringField(fields, "uid", profile.getUid());
        putStringField(fields, "fullName", profile.getFullName());
        putStringField(fields, "email", normalizedEmail);
        putStringField(fields, "mobileNumber", profile.getMobileNumber());
        putStringField(fields, "address", profile.getAddress() == null ? "" : profile.getAddress().trim());
        putStringField(fields, "profileImageUrl",
                profile.getProfileImageUrl() == null ? "" : profile.getProfileImageUrl().trim());
        putStringField(fields, "role", normalizedRole);
        putStringField(fields, "status", normalizedStatus);
        putStringField(fields, "accountStatus", normalizedStatus);
        putStringField(fields, "approvalStatus", approvalStatus);
        putStringField(fields, "createdAt", profile.getCreatedAt());

        // Optional role-specific details
        putStringFieldIfPresent(fields, "qualification", profile.getQualification());
        putStringFieldIfPresent(fields, "medicalRegistrationNumber", profile.getMedicalRegistrationNumber());
        putStringFieldIfPresent(fields, "clinicName", profile.getClinicName());
        putStringFieldIfPresent(fields, "organizationName", profile.getOrganizationName());
        putStringFieldIfPresent(fields, "contactPersonName", profile.getContactPersonName());
        putStringFieldIfPresent(fields, "organizationAddress", profile.getOrganizationAddress());
        putStringFieldIfPresent(fields, "verificationDetails", profile.getVerificationDetails());

        JsonObject document = new JsonObject();
        document.add("fields", fields);
        return document;
    }

    public static UserProfile fromFirestoreDocument(String fallbackUid, JsonObject document) {
        if (document == null || !document.has("fields") || !document.get("fields").isJsonObject()) {
            throw new ProfileException("INVALID_RESPONSE", "User profile document is missing fields.");
        }
        JsonObject fields = document.getAsJsonObject("fields");
        String uid = readStringField(fields, "uid");
        if (isBlank(uid)) {
            uid = fallbackUid;
        }
        String rawRole = readStringField(fields, "role");
        // Support "approvalStatus", "status", and "accountStatus"
        String status = readStringField(fields, "approvalStatus");
        if (isBlank(status)) {
            status = readStringField(fields, "status");
        }
        if (isBlank(status)) {
            status = readStringField(fields, "accountStatus");
        }
        if (isBlank(rawRole)) {
            throw new ProfileException(
                    "INVALID_PROFILE",
                    "Account profile is incomplete (missing role). Please contact support.");
        }
        // Admin profiles provisioned manually under users/{uid} may omit status/accountStatus.
        // Doctor and Rescue accounts MUST always carry an explicit status (fail-closed).
        if (isBlank(status)) {
            if ("admin".equals(rawRole)) {
                status = UserProfile.STATUS_ACTIVE;
            } else {
                throw new ProfileException(
                        "INVALID_PROFILE",
                        "Account profile is incomplete (missing status). Please contact support.");
            }
        }

        String fullName = readStringField(fields, "fullName");
        if (isBlank(fullName)) {
            fullName = readStringField(fields, "name");
        }

        return new UserProfile(
                uid,
                fullName,
                readStringField(fields, "email"),
                readStringField(fields, "mobileNumber"),
                readStringField(fields, "address"),
                readStringField(fields, "profileImageUrl"),
                rawRole,
                rawRole,
                readStringField(fields, "createdAt"),
                status,
                readStringField(fields, "accountType"),
                readStringField(fields, "qualification"),
                readStringField(fields, "medicalRegistrationNumber"),
                readStringField(fields, "clinicName"),
                readStringField(fields, "organizationName"),
                readStringField(fields, "contactPersonName"),
                readStringField(fields, "organizationAddress"),
                readStringField(fields, "verificationDetails")
        );
    }

    private static void putStringField(JsonObject fields, String key, String value) {
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("stringValue", value == null ? "" : value);
        fields.add(key, wrapper);
    }

    private static void putStringFieldIfPresent(JsonObject fields, String key, String value) {
        if (value != null && !value.isBlank()) {
            putStringField(fields, key, value.trim());
        }
    }

    private static String readStringField(JsonObject fields, String key) {
        if (!fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrapper = fields.getAsJsonObject(key);
        if (!wrapper.has("stringValue") || wrapper.get("stringValue").isJsonNull()) {
            return null;
        }
        JsonElement el = wrapper.get("stringValue");
        return el.isJsonPrimitive() ? el.getAsString() : null;
    }

    public static ProfileException translateHttpError(
            String operation, int status, String rawBody, String fallbackMsg) {
        JsonObject errJson = parseErrorJsonObject(rawBody);
        String firestoreStatus = extractFirestoreStatus(errJson);
        String firestoreMessage = extractFirestoreMessage(errJson);
        String safeMessage = sanitizeLogMessage(firestoreMessage);
        String collectionPath = extractCollectionFromOperation(operation);
        System.err.println("[FirestoreUserService] " + operation
                + " | path=" + collectionPath
                + " | HTTP " + status
                + " | status=" + firestoreStatus
                + (safeMessage.isEmpty() ? "" : " | message=" + safeMessage));

        if (status == 404) {
            if (isDatabaseMissingError(firestoreMessage)) {
                return new ProfileException(
                        "CONFIG_ERROR",
                        "Invalid Firestore database configuration: database "
                                + FirebaseConfig.FIRESTORE_DATABASE_ID
                                + " does not exist for project " + FirebaseConfig.getProjectId() + ".");
            }
            return new ProfileException(
                    "PROFILE_MISSING",
                    "Firebase Authentication succeeded, but no profile document was found in '"
                            + collectionPath
                            + "/{uid}'. Make sure you are using the login panel matching your registered role "
                            + "and that your profile exists in Cloud Firestore.");
        }
        if (status == 403 || "PERMISSION_DENIED".equalsIgnoreCase(firestoreStatus)) {
            return new ProfileException(
                    "PERMISSION_DENIED",
                    "Firestore permission denied (HTTP 403) on '" + collectionPath
                            + "'. Publish the updated firestore.rules in Firebase Console "
                            + "(project: " + FirebaseConfig.getProjectId()
                            + ", database: " + FirebaseConfig.FIRESTORE_DATABASE_ID + ").");
        }
        if (status == 401 || "UNAUTHENTICATED".equalsIgnoreCase(firestoreStatus)) {
            return new ProfileException(
                    "UNAUTHENTICATED",
                    "Your authentication token was rejected by Firebase. Please sign in again.");
        }
        if (status == 429 || "RESOURCE_EXHAUSTED".equalsIgnoreCase(firestoreStatus)) {
            return new ProfileException(
                    "QUOTA_EXCEEDED",
                    "Firebase Firestore daily quota exceeded (HTTP 429). "
                            + "Please wait for the free-tier quota to reset (or upgrade the plan in Firebase Console), "
                            + "and reduce 6–8s auto-refresh polling.");
        }
        if (status == 400 && "FAILED_PRECONDITION".equalsIgnoreCase(firestoreStatus)) {
            return new ProfileException(
                    "CONFIG_ERROR",
                    "Firestore database is not ready or misconfigured in Firebase Console.");
        }
        if (!safeMessage.isEmpty()) {
            return new ProfileException(
                    "HTTP_" + status,
                    fallbackMsg + " (HTTP " + status + " - " + firestoreStatus + ": " + safeMessage + ")");
        }
        return new ProfileException("HTTP_" + status, fallbackMsg + " (HTTP " + status + ").");
    }

    private static String sanitizeLogMessage(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        String singleLine = message.replace('\r', ' ').replace('\n', ' ').trim();
        return singleLine.length() > 160 ? singleLine.substring(0, 160) : singleLine;
    }

    /**
     * Distinguishes a genuinely missing Firestore database from a normal missing document
     * (whose 404 message contains "projects/.../databases/(default)/documents/... not found").
     */
    public static boolean isDatabaseMissingError(String errorMessage) {
        if (errorMessage == null || errorMessage.isBlank()) {
            return false;
        }
        String lower = errorMessage.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("document ") && lower.contains("/documents/")) {
            return false;
        }
        return (lower.contains("the database") && lower.contains("does not exist"))
                || lower.contains("database not found");
    }

    /**
     * Parses Firestore REST error bodies returned either as a JSON object ({ "error": ... })
     * OR as a single-element JSON array ([{ "error": ... }]) from :runQuery endpoints.
     */
    private static JsonObject parseErrorJsonObject(String rawBody) {
        JsonObject direct = FirebaseAuthService.parseJsonObjectSafely(rawBody);
        if (direct != null) return direct;
        if (rawBody == null || rawBody.isBlank()) return null;
        try {
            com.google.gson.JsonElement el = com.google.gson.JsonParser.parseString(rawBody.trim());
            if (el.isJsonArray()) {
                for (com.google.gson.JsonElement item : el.getAsJsonArray()) {
                    if (item.isJsonObject() && item.getAsJsonObject().has("error")) {
                        return item.getAsJsonObject();
                    }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    public static String extractFirestoreMessage(JsonObject errJson) {
        if (errJson == null || !errJson.has("error") || !errJson.get("error").isJsonObject()) {
            return null;
        }
        JsonObject errObj = errJson.getAsJsonObject("error");
        if (errObj.has("message") && errObj.get("message").isJsonPrimitive()) {
            return errObj.get("message").getAsString();
        }
        return null;
    }

    private static String extractCollectionFromOperation(String operation) {
        if (operation == null) {
            return "collection";
        }
        int start = operation.indexOf('(');
        int end = operation.indexOf(')');
        if (start >= 0 && end > start) {
            return operation.substring(start + 1, end);
        }
        return "collection";
    }

    public static String extractFirestoreStatus(JsonObject errJson) {
        if (errJson == null || !errJson.has("error") || !errJson.get("error").isJsonObject()) {
            return "UNKNOWN";
        }
        JsonObject errObj = errJson.getAsJsonObject("error");
        if (errObj.has("status") && errObj.get("status").isJsonPrimitive()) {
            return errObj.get("status").getAsString();
        }
        if (errObj.has("message") && errObj.get("message").isJsonPrimitive()) {
            String msg = errObj.get("message").getAsString();
            return msg.length() > 64 ? msg.substring(0, 64) : msg;
        }
        return "UNKNOWN";
    }

    private static ProfileException translateNetworkException(Throwable cause) {
        if (cause instanceof HttpTimeoutException) {
            return new ProfileException(
                    "TIMEOUT",
                    "The profile request timed out. Please check your internet connection and try again.",
                    cause);
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            return new ProfileException(
                    "NETWORK_ERROR",
                    "Unable to reach Firebase Database. Please check your internet connection and try again.",
                    cause);
        }
        return new ProfileException(
                "UNEXPECTED_ERROR",
                "An unexpected error occurred while accessing your profile.",
                cause);
    }

    private static Throwable unwrapCause(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static class ProfileException extends RuntimeException {
        private final String errorCode;

        public ProfileException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode != null ? errorCode : "PROFILE_ERROR";
        }

        public ProfileException(String errorCode, String message, Throwable cause) {
            super(message, cause);
            this.errorCode = errorCode != null ? errorCode : "PROFILE_ERROR";
        }

        public String getErrorCode() {
            return errorCode;
        }
    }
}
