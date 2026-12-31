package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.LostFoundReport;

import java.io.File;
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
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Data Access Object for the shared Cloud Firestore collection: lost_found_reports
 * and pet photos uploaded via the existing CloudinaryService (jeevmitra/lost_found/).
 *
 * Uses explicit Protobuf "nullValue": "NULL_VALUE" so Gson never drops null fields into "{}".
 */
public class LostFoundDao {

    public static final String CLOUDINARY_LOST_FOUND_FOLDER = "lost_found";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final CloudinaryService cloudinaryService;
    private final Gson gson = new Gson();

    public LostFoundDao() {
        this(SHARED_CLIENT, new CloudinaryService());
    }

    public LostFoundDao(HttpClient client, CloudinaryService cloudinaryService) {
        this.client = client != null ? client : SHARED_CLIENT;
        this.cloudinaryService = cloudinaryService != null ? cloudinaryService : new CloudinaryService();
    }

    public CompletableFuture<String> uploadPetPhoto(File imageFile) {
        return cloudinaryService.uploadImage(imageFile, CLOUDINARY_LOST_FOUND_FOLDER);
    }

    /**
     * Atomically creates lost_found_reports/{reportId} with currentDocument.exists=false
     * and Firestore server timestamps (REQUEST_TIME) on timestamp and updatedAt.
     */
    public CompletableFuture<LostFoundReport> createReport(LostFoundReport report, String idToken) {
        if (report == null || isBlank(report.getReportId()) || isBlank(report.getUserId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Missing report ID or authenticated user UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again before submitting a report."));
        }

        String documentName;
        String commitUrl;
        try {
            documentName = buildDocumentResourceName(report.getReportId());
            commitUrl = buildCommitUrl();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject doc = new JsonObject();
        doc.addProperty("name", documentName);
        doc.add("fields", toFirestoreFieldsForCreate(report));

        JsonObject precondition = new JsonObject();
        precondition.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("timestamp"));
        transforms.add(serverTimestampTransform("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", precondition);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);

        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest request = buildPostRequest(commitUrl, body, idToken);
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        String updateTime = extractWriteResultUpdateTime(resp.body());
                        String ts = updateTime != null ? updateTime : Instant.now().toString();
                        return new LostFoundReport(
                                report.getReportId(),
                                report.getUserId(),
                                report.getUserName(),
                                report.getReportType(),
                                report.getPetName(),
                                report.getAnimalType(),
                                report.getBreed(),
                                report.getGender(),
                                report.getAge(),
                                report.getColor(),
                                report.getIdentificationMarks(),
                                report.getLocation(),
                                report.getLastSeenDate(),
                                report.getFoundDate(),
                                report.getContactPhone(),
                                report.getDescription(),
                                report.getPhotoUrl(),
                                report.getStatus(),
                                false,
                                ts,
                                ts,
                                updateTime
                        );
                    }
                    if (resp.statusCode() == 400 || resp.statusCode() == 409) {
                        String msg = extractErrorMessage(resp.body());
                        if (msg != null && msg.toLowerCase().contains("already exists")) {
                            throw new ProfileException("DUPLICATE_REPORT",
                                    "A report with this ID already exists. Please try again.");
                        }
                    }
                    logSanitizedError("createReport", resp.statusCode(), resp.body());
                    throw FirestoreUserService.translateHttpError(
                            "createReport(" + LostFoundReport.COLLECTION_LOST_FOUND + ")",
                            resp.statusCode(), resp.body(), "Could not save Lost & Found report to Firebase.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    /**
     * Fetches all Lost & Found reports visible to authenticated users and Admins.
     */
    public CompletableFuture<List<LostFoundReport>> fetchAllReports(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to load Lost & Found reports."));
        }

        String url;
        try {
            url = FirebaseConfig.getFirestoreCollectionUrl(LostFoundReport.COLLECTION_LOST_FOUND)
                    + "?pageSize=300";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + idToken)
                .GET()
                .build();

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        List<LostFoundReport> list = new ArrayList<>();
                        if (json != null && json.has("documents") && json.get("documents").isJsonArray()) {
                            for (JsonElement el : json.getAsJsonArray("documents")) {
                                if (el != null && el.isJsonObject()) {
                                    list.add(fromFirestoreDocument(el.getAsJsonObject()));
                                }
                            }
                        }
                        sortNewestFirst(list);
                        return list;
                    }
                    logSanitizedError("fetchAllReports", resp.statusCode(), resp.body());
                    throw FirestoreUserService.translateHttpError(
                            "fetchAllReports(" + LostFoundReport.COLLECTION_LOST_FOUND + ")",
                            resp.statusCode(), resp.body(), "Could not load Lost & Found reports.");
                })
                .exceptionally(this::rethrowFriendlyList);
    }

    /**
     * Updates editable fields of a Lost & Found report (never mutates reportId, userId,
     * reportType, timestamp, or isVerified).
     */
    public CompletableFuture<LostFoundReport> updateReportFields(LostFoundReport updated, String idToken) {
        if (updated == null || isBlank(updated.getReportId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Missing report ID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to update this report."));
        }

        JsonObject fields = new JsonObject();
        putNullableStr(fields, "petName", updated.getPetName());
        putStr(fields, "animalType", updated.getAnimalType());
        putNullableStr(fields, "breed", updated.getBreed());
        putNullableStr(fields, "gender", updated.getGender());
        putNullableStr(fields, "age", updated.getAge());
        putNullableStr(fields, "color", updated.getColor());
        putNullableStr(fields, "identificationMarks", updated.getIdentificationMarks());
        putStr(fields, "location", updated.getLocation());
        putNullableStr(fields, "lastSeenDate", updated.getLastSeenDate());
        putNullableStr(fields, "foundDate", updated.getFoundDate());
        putStr(fields, "contactPhone", updated.getContactPhone());
        putStr(fields, "description", updated.getDescription());
        putStr(fields, "photoUrl", updated.getPhotoUrl());

        String[] paths = {
                "petName", "animalType", "breed", "gender", "age", "color",
                "identificationMarks", "location", "lastSeenDate", "foundDate",
                "contactPhone", "description", "photoUrl"
        };

        return commitPatch(
                updated.getReportId(),
                fields,
                paths,
                idToken,
                "updateReportFields(" + updated.getReportId() + ")",
                "Could not update Lost & Found report."
        ).thenApply(newUpdateTime -> updated.withStatus(updated.getStatus(), newUpdateTime));
    }

    /**
     * Updates only status (and server updatedAt timestamp) on lost_found_reports/{reportId}.
     */
    public CompletableFuture<LostFoundReport> updateReportStatus(
            LostFoundReport report, String newStatus, String idToken
    ) {
        if (report == null || isBlank(report.getReportId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Missing report ID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to update report status."));
        }

        String normalized = LostFoundReport.normalizeStatus(newStatus, report.getReportType());
        JsonObject fields = new JsonObject();
        putStr(fields, "status", normalized);

        return commitPatch(
                report.getReportId(),
                fields,
                new String[]{"status"},
                idToken,
                "updateReportStatus(" + report.getReportId() + ")",
                "Could not update report status."
        ).thenApply(newUpdateTime -> report.withStatus(normalized, newUpdateTime));
    }

    /**
     * Admin-only operation: updates isVerified (and server updatedAt timestamp).
     */
    public CompletableFuture<LostFoundReport> setVerificationStatus(
            LostFoundReport report, boolean verified, String idToken
    ) {
        if (report == null || isBlank(report.getReportId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Missing report ID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again as Admin to verify this report."));
        }

        JsonObject fields = new JsonObject();
        putBool(fields, "isVerified", verified);

        return commitPatch(
                report.getReportId(),
                fields,
                new String[]{"isVerified"},
                idToken,
                "setVerificationStatus(" + report.getReportId() + ")",
                "Could not update verification status."
        ).thenApply(newUpdateTime -> report.withVerified(verified, newUpdateTime));
    }

    /**
     * Deletes lost_found_reports/{reportId}. Permitted for report owner or Admin.
     */
    public CompletableFuture<Void> deleteReport(String reportId, String idToken) {
        if (isBlank(reportId)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Missing report ID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to delete this report."));
        }

        String url;
        try {
            url = buildDocumentsBaseUrl() + "/" + LostFoundReport.COLLECTION_LOST_FOUND
                    + "/" + reportId.trim();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + idToken)
                .DELETE()
                .build();

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        return (Void) null;
                    }
                    logSanitizedError("deleteReport", resp.statusCode(), resp.body());
                    throw FirestoreUserService.translateHttpError(
                            "deleteReport(" + reportId + ")",
                            resp.statusCode(), resp.body(), "Could not delete Lost & Found report.");
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    private CompletableFuture<String> commitPatch(
            String reportId,
            JsonObject fields,
            String[] maskPaths,
            String idToken,
            String operation,
            String fallbackError
    ) {
        String documentName;
        String commitUrl;
        try {
            documentName = buildDocumentResourceName(reportId);
            commitUrl = buildCommitUrl();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject updateDoc = new JsonObject();
        updateDoc.addProperty("name", documentName);
        updateDoc.add("fields", fields);

        JsonArray fieldPaths = new JsonArray();
        for (String path : maskPaths) {
            fieldPaths.add(path);
        }
        JsonObject updateMask = new JsonObject();
        updateMask.add("fieldPaths", fieldPaths);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", updateDoc);
        write.add("updateMask", updateMask);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);

        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest request = buildPostRequest(commitUrl, body, idToken);
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        return extractWriteResultUpdateTime(resp.body());
                    }
                    logSanitizedError(operation, resp.statusCode(), resp.body());
                    throw FirestoreUserService.translateHttpError(
                            operation, resp.statusCode(), resp.body(), fallbackError);
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    // -------------------------------------------------------------------------
    // SERIALIZATION HELPERS
    // -------------------------------------------------------------------------

    public static JsonObject toFirestoreFieldsForCreate(LostFoundReport report) {
        JsonObject f = new JsonObject();
        putStr(f, "reportId", report.getReportId());
        putStr(f, "userId", report.getUserId());
        putStr(f, "userName", report.getUserName() == null ? "User" : report.getUserName());
        putStr(f, "reportType", report.getReportType());
        putNullableStr(f, "petName", report.getPetName());
        putStr(f, "animalType", report.getAnimalType());
        putNullableStr(f, "breed", report.getBreed());
        putNullableStr(f, "gender", report.getGender());
        putNullableStr(f, "age", report.getAge());
        putNullableStr(f, "color", report.getColor());
        putNullableStr(f, "identificationMarks", report.getIdentificationMarks());
        putStr(f, "location", report.getLocation());
        putNullableStr(f, "lastSeenDate", report.getLastSeenDate());
        putNullableStr(f, "foundDate", report.getFoundDate());
        putStr(f, "contactPhone", report.getContactPhone());
        putStr(f, "description", report.getDescription());
        putStr(f, "photoUrl", report.getPhotoUrl());
        putStr(f, "status", report.getStatus());
        putBool(f, "isVerified", false);
        return f;
    }

    public static LostFoundReport fromFirestoreDocument(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();

        String docName = getJsonString(doc, "name");
        String fallbackId = null;
        if (docName != null) {
            int slash = docName.lastIndexOf('/');
            fallbackId = slash >= 0 ? docName.substring(slash + 1) : docName;
        }
        String reportId = readStr(f, "reportId");
        if (isBlank(reportId)) {
            reportId = fallbackId;
        }

        String reportType = readStr(f, "reportType");
        String timestamp = readTimestampOrString(f, "timestamp");
        String updatedAt = readTimestampOrString(f, "updatedAt");
        String updateTime = getJsonString(doc, "updateTime");
        if (isBlank(updatedAt)) {
            updatedAt = updateTime != null ? updateTime : timestamp;
        }

        return new LostFoundReport(
                reportId,
                readStr(f, "userId"),
                readStr(f, "userName"),
                reportType,
                readNullableStr(f, "petName"),
                readStr(f, "animalType"),
                readNullableStr(f, "breed"),
                readNullableStr(f, "gender"),
                readNullableStr(f, "age"),
                readNullableStr(f, "color"),
                readNullableStr(f, "identificationMarks"),
                readStr(f, "location"),
                readNullableStr(f, "lastSeenDate"),
                readNullableStr(f, "foundDate"),
                readStr(f, "contactPhone"),
                readStr(f, "description"),
                readStr(f, "photoUrl"),
                readStr(f, "status"),
                readBool(f, "isVerified", false),
                timestamp,
                updatedAt,
                updateTime
        );
    }

    private static void sortNewestFirst(List<LostFoundReport> list) {
        list.sort(Comparator.comparing(
                r -> r.getTimestamp() == null ? "" : r.getTimestamp(),
                Comparator.reverseOrder()));
    }

    private static JsonObject serverTimestampTransform(String fieldPath) {
        JsonObject tr = new JsonObject();
        tr.addProperty("fieldPath", fieldPath);
        tr.addProperty("setToServerValue", "REQUEST_TIME");
        return tr;
    }

    private HttpRequest buildPostRequest(String url, JsonObject body, String idToken) {
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();
    }

    private static String extractWriteResultUpdateTime(String body) {
        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(body);
        if (json != null && json.has("writeResults") && json.get("writeResults").isJsonArray()) {
            JsonArray results = json.getAsJsonArray("writeResults");
            if (!results.isEmpty() && results.get(0).isJsonObject()) {
                return getJsonString(results.get(0).getAsJsonObject(), "updateTime");
            }
        }
        return null;
    }

    private static String buildDocumentsBaseUrl() {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured in firebase.properties.");
        }
        return FirebaseConfig.FIRESTORE_BASE_URL + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID + "/documents";
    }

    private static String buildCommitUrl() {
        return buildDocumentsBaseUrl() + ":commit";
    }

    private static String buildDocumentResourceName(String reportId) {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured in firebase.properties.");
        }
        return "projects/" + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + LostFoundReport.COLLECTION_LOST_FOUND
                + "/" + reportId.trim();
    }

    private static void putStr(JsonObject fields, String key, String value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("stringValue", value == null ? "" : value.trim());
        fields.add(key, wrap);
    }

    private static void putNullableStr(JsonObject fields, String key, String value) {
        JsonObject wrap = new JsonObject();
        if (value == null || value.isBlank()) {
            // Explicit Protobuf NullValue enum string so Gson never drops it into "{}"
            wrap.addProperty("nullValue", "NULL_VALUE");
        } else {
            wrap.addProperty("stringValue", value.trim());
        }
        fields.add(key, wrap);
    }

    private static void putBool(JsonObject fields, String key, boolean value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("booleanValue", value);
        fields.add(key, wrap);
    }

    private static String readStr(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (wrap.has("stringValue") && wrap.get("stringValue").isJsonPrimitive()) {
            return wrap.get("stringValue").getAsString();
        }
        return null;
    }

    private static String readNullableStr(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (wrap.has("nullValue")) {
            return null;
        }
        if (wrap.has("stringValue") && wrap.get("stringValue").isJsonPrimitive()) {
            String val = wrap.get("stringValue").getAsString();
            return val.isBlank() ? null : val;
        }
        return null;
    }

    private static boolean readBool(JsonObject fields, String key, boolean defaultValue) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return defaultValue;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (wrap.has("booleanValue") && wrap.get("booleanValue").isJsonPrimitive()) {
            return wrap.get("booleanValue").getAsBoolean();
        }
        return defaultValue;
    }

    private static String readTimestampOrString(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (wrap.has("timestampValue") && wrap.get("timestampValue").isJsonPrimitive()) {
            return wrap.get("timestampValue").getAsString();
        }
        if (wrap.has("stringValue") && wrap.get("stringValue").isJsonPrimitive()) {
            return wrap.get("stringValue").getAsString();
        }
        return null;
    }

    private static String getJsonString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    private static String extractErrorMessage(String body) {
        JsonObject errJson = FirebaseAuthService.parseJsonObjectSafely(body);
        return FirestoreUserService.extractFirestoreMessage(errJson);
    }

    private static void logSanitizedError(String operation, int statusCode, String responseBody) {
        JsonObject errJson = FirebaseAuthService.parseJsonObjectSafely(responseBody);
        String errStatus = FirestoreUserService.extractFirestoreStatus(errJson);
        String errMessage = FirestoreUserService.extractFirestoreMessage(errJson);
        String singleLine = errMessage == null ? "" : errMessage.replace('\r', ' ').replace('\n', ' ').trim();
        if (singleLine.length() > 300) {
            singleLine = singleLine.substring(0, 300);
        }
        System.err.println("[LostFoundDao] " + operation
                + " | HTTP " + statusCode
                + " | status=" + errStatus
                + (singleLine.isEmpty() ? "" : " | message=" + singleLine));
    }

    private LostFoundReport rethrowFriendly(Throwable ex) {
        throw translateThrowable(ex);
    }

    private List<LostFoundReport> rethrowFriendlyList(Throwable ex) {
        throw translateThrowable(ex);
    }

    private ProfileException translateThrowable(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) {
            return pe;
        }
        if (cause instanceof HttpTimeoutException) {
            System.err.println("[LostFoundDao] Timeout: " + cause.getMessage());
            return new ProfileException("TIMEOUT", "Request timed out. Please check your internet connection.", cause);
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            System.err.println("[LostFoundDao] Network error (" + cause.getClass().getSimpleName() + "): "
                    + cause.getMessage());
            return new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Please check your internet connection.", cause);
        }
        System.err.println("[LostFoundDao] Unexpected error (" + cause.getClass().getSimpleName() + "): "
                + cause.getMessage());
        return new ProfileException("UNEXPECTED_ERROR", "An unexpected Firebase error occurred.", cause);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
