package com.techyuva.Services;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.DoctorRequest;
import com.techyuva.model.RescueRequest;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Manages Doctor and Rescue registration requests in Firestore collections:
 * - doctor_requests/{uid}
 * - rescue_requests/{uid}
 * and Admin approval/rejection actions syncing approved accounts into users/{uid}.
 *
 * Uses the authenticated Firebase ID token (Authorization: Bearer); never embeds
 * service-account credentials or logs tokens/passwords.
 */
public class ApprovalService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final Gson gson = new Gson();

    public ApprovalService() {
        this(SHARED_CLIENT);
    }

    public ApprovalService(HttpClient client) {
        this.client = client != null ? client : SHARED_CLIENT;
    }

    // -------------------------------------------------------------------------
    // SUBMISSION (DOCTOR / RESCUE SIGNUP)
    // -------------------------------------------------------------------------

    public CompletableFuture<DoctorRequest> submitDoctorRequest(DoctorRequest req, String idToken) {
        if (req == null || isBlank(req.getUid())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", "Missing or invalid Firebase UID for doctor registration."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Missing authentication token for doctor registration."));
        }
        if (!"doctor".equals(req.getRole()) || !"pending".equals(req.getApprovalStatus())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST",
                            "Doctor registration requests must have role='doctor' and approvalStatus='pending'."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(
                    UserProfile.COLLECTION_DOCTOR_REQUESTS, req.getUid());
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        } catch (IllegalArgumentException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", ex.getMessage(), ex));
        }
        JsonObject doc = toDoctorRequestDocument(req);

        return sendPatch(url, doc, idToken,
                "submitDoctorRequest(" + UserProfile.COLLECTION_DOCTOR_REQUESTS + "/" + req.getUid() + ")")
                .thenApply(json -> fromDoctorRequestDocument(req.getUid(), json));
    }

    public CompletableFuture<RescueRequest> submitRescueRequest(RescueRequest req, String idToken) {
        if (req == null || isBlank(req.getUid())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", "Missing or invalid Firebase UID for rescue registration."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Missing authentication token for rescue registration."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(
                    UserProfile.COLLECTION_RESCUE_REQUESTS, req.getUid());
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        } catch (IllegalArgumentException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", ex.getMessage(), ex));
        }
        JsonObject doc = toRescueRequestDocument(req);

        return sendPatch(url, doc, idToken,
                "submitRescueRequest(" + UserProfile.COLLECTION_RESCUE_REQUESTS + "/" + req.getUid() + ")")
                .thenApply(json -> fromRescueRequestDocument(req.getUid(), json));
    }

    // -------------------------------------------------------------------------
    // FETCH SINGLE REQUEST (FOR LOGIN STATUS CHECK)
    // -------------------------------------------------------------------------

    public CompletableFuture<DoctorRequest> fetchDoctorRequest(String uid, String idToken) {
        String url = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_DOCTOR_REQUESTS, uid);
        return sendGet(url, idToken,
                "fetchDoctorRequest(" + UserProfile.COLLECTION_DOCTOR_REQUESTS + "/" + uid + ")")
                .thenApply(json -> json == null ? null : fromDoctorRequestDocument(uid, json));
    }

    public CompletableFuture<RescueRequest> fetchRescueRequest(String uid, String idToken) {
        String url = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_RESCUE_REQUESTS, uid);
        return sendGet(url, idToken,
                "fetchRescueRequest(" + UserProfile.COLLECTION_RESCUE_REQUESTS + "/" + uid + ")")
                .thenApply(json -> json == null ? null : fromRescueRequestDocument(uid, json));
    }

    // -------------------------------------------------------------------------
    // LIST PENDING REQUESTS (ADMIN DASHBOARD)
    // -------------------------------------------------------------------------

    public CompletableFuture<List<DoctorRequest>> fetchPendingDoctorRequests(String adminIdToken) {
        String url = FirebaseConfig.getFirestoreCollectionUrl(UserProfile.COLLECTION_DOCTOR_REQUESTS);
        return sendGet(url, adminIdToken,
                "fetchPendingDoctorRequests(" + UserProfile.COLLECTION_DOCTOR_REQUESTS + ")")
                .thenApply(json -> {
                    List<DoctorRequest> pending = new ArrayList<>();
                    for (JsonObject doc : extractDocumentArray(json)) {
                        DoctorRequest req = fromDoctorRequestDocument(extractDocId(doc), doc);
                        if ("pending".equalsIgnoreCase(req.getApprovalStatus())) {
                            pending.add(req);
                        }
                    }
                    return pending;
                });
    }

    public CompletableFuture<List<RescueRequest>> fetchPendingRescueRequests(String adminIdToken) {
        String url = FirebaseConfig.getFirestoreCollectionUrl(UserProfile.COLLECTION_RESCUE_REQUESTS);
        return sendGet(url, adminIdToken,
                "fetchPendingRescueRequests(" + UserProfile.COLLECTION_RESCUE_REQUESTS + ")")
                .thenApply(json -> {
                    List<RescueRequest> pending = new ArrayList<>();
                    for (JsonObject doc : extractDocumentArray(json)) {
                        RescueRequest req = fromRescueRequestDocument(extractDocId(doc), doc);
                        if ("pending".equalsIgnoreCase(req.getApprovalStatus())) {
                            pending.add(req);
                        }
                    }
                    return pending;
                });
    }

    // -------------------------------------------------------------------------
    // ADMIN APPROVE / REJECT ACTIONS
    // -------------------------------------------------------------------------

    public CompletableFuture<Void> approveDoctorRequest(
            DoctorRequest req, String adminEmail, String adminIdToken) {

        String now = Instant.now().toString();
        String reqUrl = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_DOCTOR_REQUESTS, req.getUid())
                + "?updateMask.fieldPaths=approvalStatus"
                + "&updateMask.fieldPaths=approvedAt"
                + "&updateMask.fieldPaths=approvedBy";

        JsonObject reqPatchFields = new JsonObject();
        putStr(reqPatchFields, "approvalStatus", "approved");
        putStr(reqPatchFields, "approvedAt", now);
        putStr(reqPatchFields, "approvedBy", safe(adminEmail));
        JsonObject reqPatch = wrapFields(reqPatchFields);

        String userUrl = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_USERS, req.getUid());
        JsonObject userFields = new JsonObject();
        putStr(userFields, "uid", req.getUid());
        putStr(userFields, "fullName", req.getFullName());
        putStr(userFields, "email", lower(req.getEmail()));
        putStr(userFields, "mobileNumber", req.getMobileNumber());
        putStr(userFields, "specialization", req.getSpecialization());
        putStr(userFields, "qualification", req.getQualification());
        putStr(userFields, "clinicName", req.getClinicName());
        putStr(userFields, "experience", req.getExperience());
        putStr(userFields, "registrationNumber", req.getRegistrationNumber());
        putStr(userFields, "medicalRegistrationNumber", req.getRegistrationNumber());
        putStr(userFields, "role", "doctor");
        putStr(userFields, "approvalStatus", "approved");
        putStr(userFields, "status", "approved");
        putStr(userFields, "createdAt", req.getCreatedAt());
        putStr(userFields, "approvedAt", now);
        putStr(userFields, "approvedBy", safe(adminEmail));

        return sendPatch(reqUrl, reqPatch, adminIdToken,
                "approveDoctorRequest(" + UserProfile.COLLECTION_DOCTOR_REQUESTS + "/" + req.getUid() + ")")
                .thenCompose(ignored -> sendPatch(userUrl, wrapFields(userFields), adminIdToken,
                        "createApprovedDoctorUser(" + UserProfile.COLLECTION_USERS + "/" + req.getUid() + ")"))
                .thenApply(ignored -> null);
    }

    public CompletableFuture<Void> rejectDoctorRequest(
            DoctorRequest req, String rejectionReason, String adminIdToken) {

        String now = Instant.now().toString();
        String reqUrl = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_DOCTOR_REQUESTS, req.getUid())
                + "?updateMask.fieldPaths=approvalStatus"
                + "&updateMask.fieldPaths=rejectionReason"
                + "&updateMask.fieldPaths=rejectedAt";

        JsonObject fields = new JsonObject();
        putStr(fields, "approvalStatus", "rejected");
        putStr(fields, "rejectionReason", safe(rejectionReason));
        putStr(fields, "rejectedAt", now);

        return sendPatch(reqUrl, wrapFields(fields), adminIdToken,
                "rejectDoctorRequest(" + UserProfile.COLLECTION_DOCTOR_REQUESTS + "/" + req.getUid() + ")")
                .thenApply(ignored -> null);
    }

    public CompletableFuture<Void> approveRescueRequest(
            RescueRequest req, String adminEmail, String adminIdToken) {

        String now = Instant.now().toString();
        String reqUrl = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_RESCUE_REQUESTS, req.getUid())
                + "?updateMask.fieldPaths=approvalStatus"
                + "&updateMask.fieldPaths=approvedAt"
                + "&updateMask.fieldPaths=approvedBy";

        JsonObject reqPatchFields = new JsonObject();
        putStr(reqPatchFields, "approvalStatus", "approved");
        putStr(reqPatchFields, "approvedAt", now);
        putStr(reqPatchFields, "approvedBy", safe(adminEmail));
        JsonObject reqPatch = wrapFields(reqPatchFields);

        String userUrl = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_USERS, req.getUid());
        JsonObject userFields = new JsonObject();
        putStr(userFields, "uid", req.getUid());
        putStr(userFields, "fullName", req.getFullName());
        putStr(userFields, "email", lower(req.getEmail()));
        putStr(userFields, "mobileNumber", req.getMobileNumber());
        putStr(userFields, "organizationName", req.getOrganizationName());
        putStr(userFields, "organizationAddress", req.getOrganizationAddress());
        putStr(userFields, "rescueExperience", req.getRescueExperience());
        putStr(userFields, "role", "rescue");
        putStr(userFields, "approvalStatus", "approved");
        putStr(userFields, "status", "approved");
        putStr(userFields, "createdAt", req.getCreatedAt());
        putStr(userFields, "approvedAt", now);
        putStr(userFields, "approvedBy", safe(adminEmail));

        return sendPatch(reqUrl, reqPatch, adminIdToken,
                "approveRescueRequest(" + UserProfile.COLLECTION_RESCUE_REQUESTS + "/" + req.getUid() + ")")
                .thenCompose(ignored -> sendPatch(userUrl, wrapFields(userFields), adminIdToken,
                        "createApprovedRescueUser(" + UserProfile.COLLECTION_USERS + "/" + req.getUid() + ")"))
                .thenApply(ignored -> null);
    }

    public CompletableFuture<Void> rejectRescueRequest(
            RescueRequest req, String rejectionReason, String adminIdToken) {

        String now = Instant.now().toString();
        String reqUrl = FirebaseConfig.getFirestoreDocumentUrl(
                UserProfile.COLLECTION_RESCUE_REQUESTS, req.getUid())
                + "?updateMask.fieldPaths=approvalStatus"
                + "&updateMask.fieldPaths=rejectionReason"
                + "&updateMask.fieldPaths=rejectedAt";

        JsonObject fields = new JsonObject();
        putStr(fields, "approvalStatus", "rejected");
        putStr(fields, "rejectionReason", safe(rejectionReason));
        putStr(fields, "rejectedAt", now);

        return sendPatch(reqUrl, wrapFields(fields), adminIdToken,
                "rejectRescueRequest(" + UserProfile.COLLECTION_RESCUE_REQUESTS + "/" + req.getUid() + ")")
                .thenApply(ignored -> null);
    }

    // -------------------------------------------------------------------------
    // SERIALIZATION HELPERS
    // -------------------------------------------------------------------------

    public static JsonObject toDoctorRequestDocument(DoctorRequest req) {
        JsonObject f = new JsonObject();
        putStr(f, "uid", req.getUid());
        putStr(f, "fullName", req.getFullName());
        putStr(f, "email", lower(req.getEmail()));
        putStr(f, "mobileNumber", req.getMobileNumber());
        putStr(f, "specialization", req.getSpecialization());
        putStr(f, "qualification", req.getQualification());
        putStr(f, "clinicName", req.getClinicName());
        putStr(f, "experience", req.getExperience());
        putStr(f, "registrationNumber", req.getRegistrationNumber());
        putStr(f, "role", "doctor");
        putStr(f, "approvalStatus", safeOr(req.getApprovalStatus(), "pending"));
        putStr(f, "createdAt", req.getCreatedAt());
        return wrapFields(f);
    }

    public static DoctorRequest fromDoctorRequestDocument(String fallbackUid, JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String uid = readStr(f, "uid");
        if (isBlank(uid)) {
            uid = fallbackUid;
        }
        return new DoctorRequest(
                uid,
                readStr(f, "fullName"),
                readStr(f, "email"),
                readStr(f, "mobileNumber"),
                readStr(f, "specialization"),
                readStr(f, "qualification"),
                readStr(f, "clinicName"),
                readStr(f, "experience"),
                firstNonBlank(readStr(f, "registrationNumber"), readStr(f, "medicalRegistrationNumber")),
                firstNonBlank(readStr(f, "role"), "doctor"),
                firstNonBlank(readStr(f, "approvalStatus"), "pending"),
                readStr(f, "createdAt"),
                readStr(f, "approvedAt"),
                readStr(f, "approvedBy"),
                readStr(f, "rejectedAt"),
                readStr(f, "rejectionReason")
        );
    }

    public static JsonObject toRescueRequestDocument(RescueRequest req) {
        JsonObject f = new JsonObject();
        putStr(f, "uid", req.getUid());
        putStr(f, "fullName", req.getFullName());
        putStr(f, "email", lower(req.getEmail()));
        putStr(f, "mobileNumber", req.getMobileNumber());
        putStr(f, "organizationName", req.getOrganizationName());
        putStr(f, "organizationAddress", req.getOrganizationAddress());
        putStr(f, "rescueExperience", req.getRescueExperience());
        putStr(f, "role", "rescue");
        putStr(f, "approvalStatus", safeOr(req.getApprovalStatus(), "pending"));
        putStr(f, "createdAt", req.getCreatedAt());
        return wrapFields(f);
    }

    public static RescueRequest fromRescueRequestDocument(String fallbackUid, JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String uid = readStr(f, "uid");
        if (isBlank(uid)) {
            uid = fallbackUid;
        }
        return new RescueRequest(
                uid,
                firstNonBlank(readStr(f, "fullName"), readStr(f, "contactPersonName")),
                readStr(f, "email"),
                readStr(f, "mobileNumber"),
                readStr(f, "organizationName"),
                readStr(f, "organizationAddress"),
                readStr(f, "rescueExperience"),
                firstNonBlank(readStr(f, "role"), "rescue"),
                firstNonBlank(readStr(f, "approvalStatus"), "pending"),
                readStr(f, "createdAt"),
                readStr(f, "approvedAt"),
                readStr(f, "approvedBy"),
                readStr(f, "rejectedAt"),
                readStr(f, "rejectionReason")
        );
    }

    // -------------------------------------------------------------------------
    // HTTP TRANSPORT HELPERS
    // -------------------------------------------------------------------------

    private CompletableFuture<JsonObject> sendPatch(
            String url, JsonObject body, String idToken, String operation) {

        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Missing authentication token."));
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + idToken)
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                    .build();
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("REQUEST_ERROR", "Could not prepare request.", ex));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        if (json == null) {
                            throw new ProfileException("INVALID_RESPONSE", "Empty response from Firestore.");
                        }
                        return json;
                    }
                    throw FirestoreUserService.translateHttpError(
                            operation, resp.statusCode(), resp.body(), "Firestore write failed.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    private CompletableFuture<JsonObject> sendGet(String url, String idToken, String operation) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Missing authentication token."));
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", "Bearer " + idToken)
                    .GET()
                    .build();
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("REQUEST_ERROR", "Could not prepare request.", ex));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        return FirebaseAuthService.parseJsonObjectSafely(resp.body());
                    }
                    if (resp.statusCode() == 404) {
                        return null;
                    }
                    throw FirestoreUserService.translateHttpError(
                            operation, resp.statusCode(), resp.body(), "Firestore read failed.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    private JsonObject rethrowFriendly(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) {
            throw pe;
        }
        if (cause instanceof HttpTimeoutException) {
            throw new ProfileException("TIMEOUT", "Request timed out. Please check your internet connection.", cause);
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            throw new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Please check your internet connection.", cause);
        }
        throw new ProfileException("UNEXPECTED_ERROR", "An unexpected Firebase error occurred.", cause);
    }

    private static List<JsonObject> extractDocumentArray(JsonObject listResponse) {
        List<JsonObject> docs = new ArrayList<>();
        if (listResponse == null || !listResponse.has("documents") || !listResponse.get("documents").isJsonArray()) {
            return docs;
        }
        JsonArray arr = listResponse.getAsJsonArray("documents");
        for (JsonElement el : arr) {
            if (el != null && el.isJsonObject()) {
                docs.add(el.getAsJsonObject());
            }
        }
        return docs;
    }

    private static String extractDocId(JsonObject doc) {
        if (doc == null || !doc.has("name") || !doc.get("name").isJsonPrimitive()) {
            return null;
        }
        String name = doc.get("name").getAsString();
        int slash = name.lastIndexOf('/');
        return slash >= 0 ? name.substring(slash + 1) : name;
    }

    private static JsonObject wrapFields(JsonObject fields) {
        JsonObject doc = new JsonObject();
        doc.add("fields", fields);
        return doc;
    }

    private static void putStr(JsonObject fields, String key, String value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("stringValue", value == null ? "" : value);
        fields.add(key, wrap);
    }

    private static String readStr(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (!wrap.has("stringValue") || wrap.get("stringValue").isJsonNull()) {
            return null;
        }
        JsonElement el = wrap.get("stringValue");
        return el.isJsonPrimitive() ? el.getAsString() : null;
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String safeOr(String s, String fallback) {
        return isBlank(s) ? fallback : s.trim();
    }

    private static String firstNonBlank(String a, String b) {
        return !isBlank(a) ? a : b;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
