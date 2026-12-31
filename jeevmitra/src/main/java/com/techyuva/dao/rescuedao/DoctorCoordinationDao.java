package com.techyuva.dao.rescuedao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.UserProfile;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest.DoctorDirectoryEntry;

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
 * DAO for Doctor Coordination requests (doctor_coordination_requests)
 * and approved veterinarian lookups (users where role == 'doctor').
 */
public class DoctorCoordinationDao {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final Gson gson = new Gson();

    public DoctorCoordinationDao() {
        this(SHARED_CLIENT);
    }

    public DoctorCoordinationDao(HttpClient client) {
        this.client = client != null ? client : SHARED_CLIENT;
    }

    /**
     * Fetches approved veterinarians from Firestore users collection via structuredQuery
     * filtered by role == 'doctor'.
     */
    public CompletableFuture<List<DoctorDirectoryEntry>> fetchApprovedDoctors(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to load veterinarians."));
        }

        String runQueryUrl;
        try {
            runQueryUrl = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", UserProfile.COLLECTION_USERS);
        JsonArray fromArr = new JsonArray();
        fromArr.add(fromCol);

        JsonObject fieldRef = new JsonObject();
        fieldRef.addProperty("fieldPath", "role");
        JsonObject valueWrap = new JsonObject();
        valueWrap.addProperty("stringValue", "doctor");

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

        HttpRequest req = buildPostRequest(runQueryUrl, body, idToken);
        return client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        return parseDoctorEntries(resp.body());
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchApprovedDoctors(users)",
                            resp.statusCode(), resp.body(),
                            "Could not load approved veterinarians. Ensure updated Firestore rules are published.");
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    /**
     * Atomically creates a doctor_coordination_requests/{requestId} document with
     * currentDocument.exists = false and server timestamps (REQUEST_TIME).
     */
    public CompletableFuture<DoctorCoordinationRequest> createRequest(
            DoctorCoordinationRequest reqModel, String idToken
    ) {
        if (reqModel == null || isBlank(reqModel.getRequestId()) || isBlank(reqModel.getRescueUid())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing coordination request details."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to send a doctor request."));
        }

        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(reqModel.getRequestId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        putStr(fields, "requestId", reqModel.getRequestId());
        putStr(fields, "caseId", reqModel.getCaseId());
        putStr(fields, "rescueUid", reqModel.getRescueUid());
        putStr(fields, "rescueName", reqModel.getRescueName());
        putStr(fields, "doctorId", reqModel.getDoctorId());
        putStr(fields, "doctorName", reqModel.getDoctorName());
        putStr(fields, "doctorPhone", reqModel.getDoctorPhone());
        putStr(fields, "specialization", reqModel.getSpecialization());
        putStr(fields, "symptoms", reqModel.getSymptoms());
        putStr(fields, "priority", reqModel.getPriority());
        putStr(fields, "status", DoctorCoordinationRequest.STATUS_PENDING);

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("createdAt"));
        transforms.add(serverTimestampTransform("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        String now = Instant.now().toString();
                        return new DoctorCoordinationRequest(
                                reqModel.getRequestId(),
                                reqModel.getCaseId(),
                                reqModel.getRescueUid(),
                                reqModel.getRescueName(),
                                reqModel.getDoctorId(),
                                reqModel.getDoctorName(),
                                reqModel.getDoctorPhone(),
                                reqModel.getSpecialization(),
                                reqModel.getSymptoms(),
                                reqModel.getPriority(),
                                DoctorCoordinationRequest.STATUS_PENDING,
                                now,
                                now
                        );
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createRequest(" + DoctorCoordinationRequest.COLLECTION_NAME + ")",
                            resp.statusCode(), resp.body(),
                            "Could not save doctor coordination request to Firebase.");
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    /**
     * Fetches doctor coordination requests sent by the specified rescue member UID.
     */
    public CompletableFuture<List<DoctorCoordinationRequest>> fetchRequestsForRescue(
            String rescueUid, String idToken
    ) {
        if (isBlank(rescueUid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to load coordination requests."));
        }

        String runQueryUrl;
        try {
            runQueryUrl = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", DoctorCoordinationRequest.COLLECTION_NAME);
        JsonArray fromArr = new JsonArray();
        fromArr.add(fromCol);

        JsonObject fieldRef = new JsonObject();
        fieldRef.addProperty("fieldPath", "rescueUid");
        JsonObject valueWrap = new JsonObject();
        valueWrap.addProperty("stringValue", rescueUid.trim());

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

        HttpRequest req = buildPostRequest(runQueryUrl, body, idToken);
        return client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<DoctorCoordinationRequest> list = parseRequests(resp.body());
                        list.sort(Comparator.comparing(
                                r -> r.getCreatedAt() == null ? "" : r.getCreatedAt(),
                                Comparator.reverseOrder()));
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchRequestsForRescue(" + DoctorCoordinationRequest.COLLECTION_NAME + ")",
                            resp.statusCode(), resp.body(),
                            "Could not load doctor coordination requests.");
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    private List<DoctorDirectoryEntry> parseDoctorEntries(String body) {
        List<DoctorDirectoryEntry> list = new ArrayList<>();
        if (body == null || body.isBlank()) return list;
        JsonElement parsed = JsonParser.parseString(body);
        if (!parsed.isJsonArray()) return list;
        for (JsonElement el : parsed.getAsJsonArray()) {
            if (el == null || !el.isJsonObject()) continue;
            JsonObject item = el.getAsJsonObject();
            if (!item.has("document") || !item.get("document").isJsonObject()) continue;
            JsonObject doc = item.getAsJsonObject("document");
            JsonObject f = doc.has("fields") && doc.get("fields").isJsonObject()
                    ? doc.getAsJsonObject("fields") : new JsonObject();
            String uid = readStr(f, "uid");
            if (isBlank(uid)) {
                String docName = getJsonString(doc, "name");
                if (docName != null && docName.contains("/")) {
                    uid = docName.substring(docName.lastIndexOf('/') + 1);
                }
            }
            String approval = readStr(f, "approvalStatus");
            String status = readStr(f, "status");
            boolean approved = "approved".equalsIgnoreCase(approval)
                    || "approved".equalsIgnoreCase(status)
                    || "active".equalsIgnoreCase(status);
            if (!approved) continue;
            list.add(new DoctorDirectoryEntry(
                    uid,
                    readStr(f, "fullName"),
                    readStr(f, "specialization"),
                    readStr(f, "clinicName"),
                    readStr(f, "mobileNumber")
            ));
        }
        return list;
    }

    private List<DoctorCoordinationRequest> parseRequests(String body) {
        List<DoctorCoordinationRequest> list = new ArrayList<>();
        if (body == null || body.isBlank()) return list;
        JsonElement parsed = JsonParser.parseString(body);
        if (!parsed.isJsonArray()) return list;
        for (JsonElement el : parsed.getAsJsonArray()) {
            if (el == null || !el.isJsonObject()) continue;
            JsonObject item = el.getAsJsonObject();
            if (!item.has("document") || !item.get("document").isJsonObject()) continue;
            JsonObject doc = item.getAsJsonObject("document");
            JsonObject f = doc.has("fields") && doc.get("fields").isJsonObject()
                    ? doc.getAsJsonObject("fields") : new JsonObject();
            list.add(new DoctorCoordinationRequest(
                    readStr(f, "requestId"),
                    readStr(f, "caseId"),
                    readStr(f, "rescueUid"),
                    readStr(f, "rescueName"),
                    readStr(f, "doctorId"),
                    readStr(f, "doctorName"),
                    readStr(f, "doctorPhone"),
                    readStr(f, "specialization"),
                    readStr(f, "symptoms"),
                    readStr(f, "priority"),
                    readStr(f, "status"),
                    readTimestampOrStr(f, "createdAt"),
                    readTimestampOrStr(f, "updatedAt")
            ));
        }
        return list;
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

    private static JsonObject serverTimestampTransform(String fieldPath) {
        JsonObject tr = new JsonObject();
        tr.addProperty("fieldPath", fieldPath);
        tr.addProperty("setToServerValue", "REQUEST_TIME");
        return tr;
    }

    private static String buildDocumentsBaseUrl() {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured.");
        }
        return FirebaseConfig.FIRESTORE_BASE_URL + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID + "/documents";
    }

    private static String buildDocumentResourceName(String requestId) {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured.");
        }
        return "projects/" + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + DoctorCoordinationRequest.COLLECTION_NAME
                + "/" + requestId.trim();
    }

    private static void putStr(JsonObject fields, String key, String value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("stringValue", value == null ? "" : value.trim());
        fields.add(key, wrap);
    }

    private static String readStr(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) return null;
        JsonObject w = fields.getAsJsonObject(key);
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : null;
    }

    private static String readTimestampOrStr(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) return null;
        JsonObject w = fields.getAsJsonObject(key);
        if (w.has("timestampValue") && w.get("timestampValue").isJsonPrimitive()) {
            return w.get("timestampValue").getAsString();
        }
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : null;
    }

    private static String getJsonString(JsonObject obj, String key) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive()
                ? obj.get(key).getAsString() : null;
    }

    private ProfileException translateThrowable(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) return pe;
        if (cause instanceof HttpTimeoutException) {
            return new ProfileException("TIMEOUT", "Request timed out. Check your internet connection.", cause);
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException || cause instanceof IOException) {
            return new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Check your internet connection.", cause);
        }
        return new ProfileException("UNEXPECTED_ERROR", "An unexpected Firebase error occurred.", cause);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
