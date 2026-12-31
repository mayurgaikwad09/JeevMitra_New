package com.techyuva.dao.rescuedao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.rescuemodel.RescueReport;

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
 * Data Access Object for the shared Cloud Firestore collection: rescue_reports
 * and injured animal photos uploaded to Cloudinary (jeevmitra/rescue_reports/).
 *
 * Uses the authenticated user's Firebase ID token (Authorization: Bearer) on every request.
 * Uses explicit Protobuf "nullValue": "NULL_VALUE" so Gson never strips null fields into "{}".
 */
public class RescueReportDao {

    public static final String CLOUDINARY_RESCUE_FOLDER = "rescue_reports";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final CloudinaryService cloudinaryService;
    private final Gson gson = new Gson();

    public RescueReportDao() {
        this(SHARED_CLIENT, new CloudinaryService());
    }

    public RescueReportDao(HttpClient client, CloudinaryService cloudinaryService) {
        this.client = client != null ? client : SHARED_CLIENT;
        this.cloudinaryService = cloudinaryService != null ? cloudinaryService : new CloudinaryService();
    }

    /**
     * Uploads the injured animal photo to Cloudinary under jeevmitra/rescue_reports/.
     */
    public CompletableFuture<String> uploadRescuePhoto(File imageFile) {
        return cloudinaryService.uploadImage(imageFile, CLOUDINARY_RESCUE_FOLDER);
    }

    /**
     * Creates a new rescue_reports/{reportId} document atomically with:
     * - currentDocument.exists = false (prevents duplicate overwrites)
     * - Firestore server-generated timestamps on createdAt and updatedAt (REQUEST_TIME)
     */
    public CompletableFuture<RescueReport> createReport(RescueReport report, String idToken) {
        if (report == null || isBlank(report.getReportId()) || isBlank(report.getUserId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Missing report ID or authenticated user UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again before submitting a rescue report."));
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
        transforms.add(serverTimestampTransform("createdAt"));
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
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        String updateTime = null;
                        if (json != null && json.has("writeResults") && json.get("writeResults").isJsonArray()) {
                            JsonArray results = json.getAsJsonArray("writeResults");
                            if (!results.isEmpty() && results.get(0).isJsonObject()) {
                                updateTime = getJsonString(results.get(0).getAsJsonObject(), "updateTime");
                            }
                        }
                        String createdIso = updateTime != null ? updateTime : Instant.now().toString();
                        return new RescueReport(
                                report.getReportId(),
                                report.getUserId(),
                                report.getUserName(),
                                report.getPhotoPath(),
                                report.getInjuryType(),
                                report.getDescription(),
                                report.getLocation(),
                                report.getLatitude(),
                                report.getLongitude(),
                                RescueReport.STATUS_PENDING,
                                null,
                                createdIso,
                                createdIso,
                                updateTime,
                                report.getAnimalType(),
                                report.getContactNumber(),
                                report.getAdditionalNotes(),
                                null
                        );
                    }
                    if (resp.statusCode() == 400 || resp.statusCode() == 409) {
                        String msg = extractErrorMessage(resp.body());
                        if (msg != null && msg.toLowerCase().contains("already exists")) {
                            throw new ProfileException("DUPLICATE_REPORT",
                                    "A report with this ID already exists. Please try submitting again.");
                        }
                    }
                    logSanitizedError("createReport", resp.statusCode(), resp.body());
                    throw FirestoreUserService.translateHttpError(
                            "createReport(" + RescueReport.COLLECTION_RESCUE_REPORTS + ")",
                            resp.statusCode(), resp.body(), "Could not save rescue report to Firebase.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    /**
     * Fetches all rescue reports (authorized for Admin and approved Rescue Team members).
     */
    public CompletableFuture<List<RescueReport>> fetchAllReports(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to load rescue reports."));
        }

        String url;
        try {
            url = FirebaseConfig.getFirestoreCollectionUrl(RescueReport.COLLECTION_RESCUE_REPORTS)
                    + "?pageSize=200";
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
                        List<RescueReport> list = new ArrayList<>();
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
                    throw FirestoreUserService.translateHttpError(
                            "fetchAllReports(" + RescueReport.COLLECTION_RESCUE_REPORTS + ")",
                            resp.statusCode(), resp.body(), "Could not load rescue reports.");
                })
                .exceptionally(this::rethrowFriendlyList);
    }

    /**
     * Fetches only the rescue reports submitted by a specific user via Firestore structuredQuery.
     */
    public CompletableFuture<List<RescueReport>> fetchReportsForUser(String userId, String idToken) {
        if (isBlank(userId)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_UID", "Missing authenticated user UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to load your rescue reports."));
        }

        String runQueryUrl;
        try {
            runQueryUrl = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", RescueReport.COLLECTION_RESCUE_REPORTS);
        JsonArray fromArr = new JsonArray();
        fromArr.add(fromCol);

        JsonObject fieldRef = new JsonObject();
        fieldRef.addProperty("fieldPath", "userId");
        JsonObject valueWrap = new JsonObject();
        valueWrap.addProperty("stringValue", userId.trim());

        JsonObject fieldFilter = new JsonObject();
        fieldFilter.add("field", fieldRef);
        fieldFilter.addProperty("op", "EQUAL");
        fieldFilter.add("value", valueWrap);

        JsonObject where = new JsonObject();
        where.add("fieldFilter", fieldFilter);

        JsonObject structuredQuery = new JsonObject();
        structuredQuery.add("from", fromArr);
        structuredQuery.add("where", where);

        JsonObject body = new JsonObject();
        body.add("structuredQuery", structuredQuery);

        HttpRequest request = buildPostRequest(runQueryUrl, body, idToken);
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<RescueReport> list = parseRunQueryResponse(resp.body());
                        sortNewestFirst(list);
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchReportsForUser(" + RescueReport.COLLECTION_RESCUE_REPORTS + ")",
                            resp.statusCode(), resp.body(), "Could not load your rescue reports.");
                })
                .exceptionally(this::rethrowFriendlyList);
    }

    /**
     * Atomically accepts a PENDING unassigned rescue report with updateTime precondition.
     */
    public CompletableFuture<RescueReport> acceptReportAtomically(
            RescueReport report, String rescueUid, String idToken) {
        if (report == null || isBlank(report.getReportId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Please select a valid rescue report."));
        }
        if (isBlank(rescueUid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in again to accept a rescue report."));
        }
        return updateWithCommit(
                report,
                RescueReport.STATUS_ACCEPTED,
                rescueUid.trim(),
                true,
                report.getUpdateTime(),
                idToken,
                "acceptReport(" + RescueReport.COLLECTION_RESCUE_REPORTS + "/" + report.getReportId() + ")"
        );
    }

    /**
     * Updates the status field (and server updatedAt timestamp) of a rescue report.
     */
    public CompletableFuture<RescueReport> updateReportStatus(
            RescueReport report,
            String newStatus,
            String assignedTo,
            boolean includeAssignedTo,
            boolean usePrecondition,
            String idToken
    ) {
        return updateReportStatusAndRemarks(
                report, newStatus, assignedTo, includeAssignedTo, null, usePrecondition, idToken);
    }

    public CompletableFuture<RescueReport> updateReportStatusAndRemarks(
            RescueReport report,
            String newStatus,
            String assignedTo,
            boolean includeAssignedTo,
            String rescueRemarks,
            boolean usePrecondition,
            String idToken
    ) {
        if (report == null || isBlank(report.getReportId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REPORT", "Please select a valid rescue report."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in again to update rescue status."));
        }
        return updateWithCommit(
                report,
                RescueReport.normalizeStatus(newStatus),
                assignedTo,
                includeAssignedTo,
                rescueRemarks,
                usePrecondition ? report.getUpdateTime() : null,
                idToken,
                "updateReportStatus(" + RescueReport.COLLECTION_RESCUE_REPORTS + "/" + report.getReportId() + ")"
        );
    }

    /** Loads approved Rescue Team accounts from Firestore users collection (for Admin assignment). */
    public CompletableFuture<List<com.techyuva.model.UserProfile>> fetchApprovedRescueMembers(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in as Admin."));
        }
        String runQueryUrl;
        try {
            runQueryUrl = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", com.techyuva.model.UserProfile.COLLECTION_USERS);
        JsonArray fromArr = new JsonArray();
        fromArr.add(fromCol);

        JsonObject fieldRef = new JsonObject();
        fieldRef.addProperty("fieldPath", "role");
        JsonObject valueWrap = new JsonObject();
        valueWrap.addProperty("stringValue", "rescue");

        JsonObject fieldFilter = new JsonObject();
        fieldFilter.add("field", fieldRef);
        fieldFilter.addProperty("op", "EQUAL");
        fieldFilter.add("value", valueWrap);

        JsonObject where = new JsonObject();
        where.add("fieldFilter", fieldFilter);
        JsonObject sq = new JsonObject();
        sq.add("from", fromArr);
        sq.add("where", where);
        JsonObject body = new JsonObject();
        body.add("structuredQuery", sq);

        HttpRequest req = buildPostRequest(runQueryUrl, body, idToken);
        return client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<com.techyuva.model.UserProfile> list = new ArrayList<>();
                        JsonElement parsed = JsonParser.parseString(resp.body());
                        if (parsed.isJsonArray()) {
                            for (JsonElement el : parsed.getAsJsonArray()) {
                                if (el != null && el.isJsonObject() && el.getAsJsonObject().has("document")) {
                                    JsonObject doc = el.getAsJsonObject().getAsJsonObject("document");
                                    String docName = getJsonString(doc, "name");
                                    String uid = docName != null && docName.contains("/")
                                            ? docName.substring(docName.lastIndexOf('/') + 1) : "";
                                    com.techyuva.model.UserProfile u = FirestoreUserService.fromFirestoreDocument(uid, doc);
                                    String st = u.getAccountStatus();
                                    if (st == null || st.isBlank() || "ACTIVE".equalsIgnoreCase(st) || "APPROVED".equalsIgnoreCase(st)) {
                                        list.add(u);
                                    }
                                }
                            }
                        }
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchApprovedRescueMembers", resp.statusCode(), resp.body(),
                            "Could not load approved rescue team members.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private CompletableFuture<RescueReport> updateWithCommit(
            RescueReport report,
            String newStatus,
            String assignedTo,
            boolean includeAssignedTo,
            String expectedUpdateTime,
            String idToken,
            String operation
    ) {
        return updateWithCommit(report, newStatus, assignedTo, includeAssignedTo, null,
                expectedUpdateTime, idToken, operation);
    }

    private CompletableFuture<RescueReport> updateWithCommit(
            RescueReport report,
            String newStatus,
            String assignedTo,
            boolean includeAssignedTo,
            String rescueRemarks,
            String expectedUpdateTime,
            String idToken,
            String operation
    ) {
        String documentName;
        String commitUrl;
        try {
            documentName = buildDocumentResourceName(report.getReportId());
            commitUrl = buildCommitUrl();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        putStr(fields, "status", newStatus);

        JsonArray fieldPaths = new JsonArray();
        fieldPaths.add("status");

        if (includeAssignedTo) {
            putNullableStr(fields, "assignedTo", assignedTo);
            fieldPaths.add("assignedTo");
        }
        if (rescueRemarks != null) {
            putNullableStr(fields, "rescueRemarks", rescueRemarks);
            fieldPaths.add("rescueRemarks");
        }

        JsonObject updateDoc = new JsonObject();
        updateDoc.addProperty("name", documentName);
        updateDoc.add("fields", fields);

        JsonObject updateMask = new JsonObject();
        updateMask.add("fieldPaths", fieldPaths);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", updateDoc);
        write.add("updateMask", updateMask);
        write.add("updateTransforms", transforms);

        if (!isBlank(expectedUpdateTime)) {
            JsonObject precondition = new JsonObject();
            precondition.addProperty("updateTime", expectedUpdateTime.trim());
            write.add("currentDocument", precondition);
        }

        JsonArray writes = new JsonArray();
        writes.add(write);

        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest request = buildPostRequest(commitUrl, body, idToken);
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        String newUpdateTime = report.getUpdateTime();
                        if (json != null && json.has("writeResults") && json.get("writeResults").isJsonArray()) {
                            JsonArray results = json.getAsJsonArray("writeResults");
                            if (!results.isEmpty() && results.get(0).isJsonObject()) {
                                String returned = getJsonString(results.get(0).getAsJsonObject(), "updateTime");
                                if (returned != null) {
                                    newUpdateTime = returned;
                                }
                            }
                        }
                        String finalAssignee = includeAssignedTo ? assignedTo : report.getAssignedTo();
                        return report.withStatusAndAssignee(newStatus, finalAssignee, newUpdateTime);
                    }
                    if (resp.statusCode() == 400 || resp.statusCode() == 409 || resp.statusCode() == 412) {
                        String msg = extractErrorMessage(resp.body());
                        String lower = msg == null ? "" : msg.toLowerCase();
                        if (lower.contains("precondition") || lower.contains("updatetime")
                                || lower.contains("version") || resp.statusCode() == 412) {
                            throw new ProfileException("CONCURRENT_CONFLICT",
                                    "This rescue report was already accepted or updated by someone else. Refreshing list...");
                        }
                    }
                    logSanitizedError(operation, resp.statusCode(), resp.body());
                    throw FirestoreUserService.translateHttpError(
                            operation, resp.statusCode(), resp.body(), "Could not update rescue report.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    // -------------------------------------------------------------------------
    // SERIALIZATION HELPERS
    // -------------------------------------------------------------------------

    public static JsonObject toFirestoreFieldsForCreate(RescueReport report) {
        JsonObject f = new JsonObject();
        putStr(f, "reportId", report.getReportId());
        putStr(f, "userId", report.getUserId());
        putStr(f, "userName", report.getUserName() == null ? "" : report.getUserName());
        putStr(f, "photoPath", report.getPhotoPath());
        putStr(f, "injuryType", report.getInjuryType());
        putStr(f, "description", report.getDescription());
        putStr(f, "location", report.getLocation());
        putNullableDouble(f, "latitude", report.getLatitude());
        putNullableDouble(f, "longitude", report.getLongitude());
        putStr(f, "status", RescueReport.STATUS_PENDING);
        putNullableStr(f, "assignedTo", null);
        putNullableStr(f, "animalType", report.getAnimalType());
        putNullableStr(f, "contactNumber", report.getContactNumber());
        putNullableStr(f, "additionalNotes", report.getAdditionalNotes());
        putNullableStr(f, "rescueRemarks", null);
        return f;
    }

    public static RescueReport fromFirestoreDocument(JsonObject doc) {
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

        String createdAt = readTimestampOrString(f, "createdAt");
        String updatedAt = readTimestampOrString(f, "updatedAt");
        String updateTime = getJsonString(doc, "updateTime");
        if (isBlank(updatedAt)) {
            updatedAt = updateTime != null ? updateTime : createdAt;
        }

        return new RescueReport(
                reportId,
                readStr(f, "userId"),
                readStr(f, "userName"),
                readStr(f, "photoPath"),
                readStr(f, "injuryType"),
                readStr(f, "description"),
                readStr(f, "location"),
                readNullableDouble(f, "latitude"),
                readNullableDouble(f, "longitude"),
                readStr(f, "status"),
                readNullableStr(f, "assignedTo"),
                createdAt,
                updatedAt,
                updateTime,
                readNullableStr(f, "animalType"),
                readNullableStr(f, "contactNumber"),
                readNullableStr(f, "additionalNotes"),
                readNullableStr(f, "rescueRemarks")
        );
    }

    private List<RescueReport> parseRunQueryResponse(String body) {
        List<RescueReport> list = new ArrayList<>();
        if (body == null || body.isBlank()) {
            return list;
        }
        JsonElement parsed = JsonParser.parseString(body);
        if (!parsed.isJsonArray()) {
            return list;
        }
        for (JsonElement el : parsed.getAsJsonArray()) {
            if (el != null && el.isJsonObject()) {
                JsonObject item = el.getAsJsonObject();
                if (item.has("document") && item.get("document").isJsonObject()) {
                    list.add(fromFirestoreDocument(item.getAsJsonObject("document")));
                }
            }
        }
        return list;
    }

    private static void sortNewestFirst(List<RescueReport> list) {
        list.sort(Comparator.comparing(
                r -> r.getCreatedAt() == null ? "" : r.getCreatedAt(),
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
                + "/documents/" + RescueReport.COLLECTION_RESCUE_REPORTS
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

    private static void putNullableDouble(JsonObject fields, String key, Double value) {
        JsonObject wrap = new JsonObject();
        if (value == null || !Double.isFinite(value)) {
            wrap.addProperty("nullValue", "NULL_VALUE");
        } else {
            wrap.addProperty("doubleValue", value);
        }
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

    private static Double readNullableDouble(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (wrap.has("nullValue")) {
            return null;
        }
        if (wrap.has("doubleValue") && wrap.get("doubleValue").isJsonPrimitive()) {
            try {
                return wrap.get("doubleValue").getAsDouble();
            } catch (Exception ignored) {
                return null;
            }
        }
        if (wrap.has("integerValue") && wrap.get("integerValue").isJsonPrimitive()) {
            try {
                return Double.parseDouble(wrap.get("integerValue").getAsString());
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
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
        System.err.println("[RescueReportDao] " + operation
                + " | HTTP " + statusCode
                + " | status=" + errStatus
                + (singleLine.isEmpty() ? "" : " | message=" + singleLine));
    }

    private RescueReport rethrowFriendly(Throwable ex) {
        throw translateThrowable(ex);
    }

    private List<RescueReport> rethrowFriendlyList(Throwable ex) {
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
            return new ProfileException("TIMEOUT", "Request timed out. Please check your internet connection.", cause);
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            return new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Please check your internet connection.", cause);
        }
        return new ProfileException("UNEXPECTED_ERROR", "An unexpected Firebase error occurred.", cause);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
