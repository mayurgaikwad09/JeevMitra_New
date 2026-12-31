package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreRequestGuard;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.Appointment;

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
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Shared Data Access Object for Firestore collection: appointments.
 * Handles booking, slot availability check, user/doctor/admin queries,
 * accept/reject/reschedule/cancel transitions, and video consultation meeting details.
 */
public class AppointmentDao {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();

    public CompletableFuture<Appointment> createAppointment(Appointment apt, String idToken) {
        if (apt == null || isBlank(apt.getAppointmentId()) || isBlank(apt.getUserId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_APPOINTMENT", "Missing appointment ID or user UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to book an appointment."));
        }

        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(apt.getAppointmentId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        putStr(fields, "appointmentId", apt.getAppointmentId());
        putStr(fields, "userId", apt.getUserId());
        putStr(fields, "userName", apt.getUserName());
        putStr(fields, "contactNumber", apt.getContactNumber());
        putStr(fields, "doctorId", apt.getDoctorId());
        putStr(fields, "doctorName", apt.getDoctorName());
        putStr(fields, "petName", apt.getPetName());
        putStr(fields, "animalType", apt.getAnimalType());
        putStr(fields, "breed", apt.getBreed());
        putStr(fields, "age", apt.getAge());
        putStr(fields, "reason", apt.getReason());
        putStr(fields, "consultationType", apt.getConsultationType());
        putStr(fields, "date", apt.getDate());
        putStr(fields, "time", apt.getTime());
        putStr(fields, "notes", apt.getNotes());
        putStr(fields, "status", Appointment.STATUS_PENDING);
        putStr(fields, "rejectionReason", "");
        putStr(fields, "proposedDate", "");
        putStr(fields, "proposedTime", "");
        putStr(fields, "consultationStatus", apt.getConsultationStatus());
        putStr(fields, "meetingRoomId", "");
        putStr(fields, "meetingUrl", "");
        putStr(fields, "callStartedAt", "");
        putStr(fields, "callEndedAt", "");
        putInt(fields, "callDurationSeconds", 0);
        putStr(fields, "callNotes", "");
        putStr(fields, "prescriptionSummary", "");
        putStr(fields, "callInitiatedBy", "");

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
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        FirestoreRequestGuard.getInstance().invalidateScope(Appointment.COLLECTION_APPOINTMENTS);
                        String now = Instant.now().toString();
                        return new Appointment(
                                apt.getAppointmentId(), apt.getUserId(), apt.getUserName(),
                                apt.getContactNumber(), apt.getDoctorId(), apt.getDoctorName(),
                                apt.getPetName(), apt.getAnimalType(), apt.getBreed(), apt.getAge(),
                                apt.getReason(), apt.getConsultationType(), apt.getDate(), apt.getTime(),
                                apt.getNotes(), Appointment.STATUS_PENDING, now, now,
                                "", "", "", "", "", apt.getConsultationStatus(), "", ""
                        );
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createAppointment(appointments)",
                            resp.statusCode(), resp.body(), "Could not save appointment to Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public CompletableFuture<List<Appointment>> fetchAllAppointments(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in as Admin to load appointments."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreCollectionUrl(Appointment.COLLECTION_APPOINTMENTS) + "?pageSize=300";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + idToken)
                .GET()
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        List<Appointment> list = new ArrayList<>();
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
                            "fetchAllAppointments(appointments)",
                            resp.statusCode(), resp.body(), "Could not load appointments from Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public CompletableFuture<List<Appointment>> fetchAppointmentsForUser(String userId, String idToken) {
        return fetchByField("userId", userId, idToken, "Could not load your appointments.");
    }

    public CompletableFuture<List<Appointment>> fetchAppointmentsForDoctor(String doctorId, String idToken) {
        return fetchByField("doctorId", doctorId, idToken, "Could not load doctor appointments.");
    }

    private CompletableFuture<List<Appointment>> fetchByField(
            String fieldPath, String value, String idToken, String errMsg
    ) {
        if (isBlank(value) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to load appointments."));
        }
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", Appointment.COLLECTION_APPOINTMENTS);
        JsonArray from = new JsonArray();
        from.add(fromCol);

        JsonObject field = new JsonObject();
        field.addProperty("fieldPath", fieldPath);
        JsonObject val = new JsonObject();
        val.addProperty("stringValue", value.trim());

        JsonObject ff = new JsonObject();
        ff.add("field", field);
        ff.addProperty("op", "EQUAL");
        ff.add("value", val);

        JsonObject where = new JsonObject();
        where.add("fieldFilter", ff);

        JsonObject sq = new JsonObject();
        sq.add("from", from);
        sq.add("where", where);

        JsonObject body = new JsonObject();
        body.add("structuredQuery", sq);

        HttpRequest req = buildPostRequest(url, body, idToken);
        return FirestoreRequestGuard.getInstance()
                .executeQuery(CLIENT, req, Appointment.COLLECTION_APPOINTMENTS, fieldPath + "=" + value.trim())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<Appointment> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromFirestoreDocument(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        sortNewestFirst(list);
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchAppointments(" + fieldPath + ")", resp.statusCode(), resp.body(), errMsg);
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    /**
     * Checks whether the current user already has an active appointment in the same
     * doctor/date/time slot (client-side check against user-readable appointments so
     * regular users never query another user's private appointments).
     */
    public CompletableFuture<Boolean> hasDuplicateUserBooking(
            String userId, String doctorId, String date, String time, String idToken
    ) {
        return fetchAppointmentsForUser(userId, idToken).thenApply(list ->
                list.stream().anyMatch(a ->
                        a.isActiveSlotBooking()
                                && doctorId.equals(a.getDoctorId())
                                && date.equals(a.getDate())
                                && time.equalsIgnoreCase(a.getTime())));
    }

    public CompletableFuture<Void> updateAppointmentStatus(
            String appointmentId, String newStatus, String idToken
    ) {
        return updateFields(appointmentId, Map.of("status", Appointment.normalizeStatus(newStatus)),
                new String[0], idToken);
    }

    public CompletableFuture<Void> updateFields(
            String appointmentId,
            Map<String, String> stringFields,
            String[] serverTimestampFields,
            String idToken
    ) {
        if (isBlank(appointmentId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing appointment ID or token."));
        }

        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(appointmentId);
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        JsonArray maskPaths = new JsonArray();
        for (Map.Entry<String, String> e : stringFields.entrySet()) {
            putStr(fields, e.getKey(), e.getValue());
            maskPaths.add(e.getKey());
        }

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject updateMask = new JsonObject();
        updateMask.add("fieldPaths", maskPaths);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("updatedAt"));
        if (serverTimestampFields != null) {
            for (String f : serverTimestampFields) {
                if (!isBlank(f) && !"updatedAt".equals(f)) {
                    transforms.add(serverTimestampTransform(f));
                }
            }
        }

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("updateMask", updateMask);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        FirestoreRequestGuard.getInstance().invalidateScope(Appointment.COLLECTION_APPOINTMENTS);
                        return (Void) null;
                    }
                    System.err.println("[AppointmentDao] Update failed | apt=" + appointmentId
                            + " | fields=" + stringFields.keySet()
                            + " | HTTP " + resp.statusCode());
                    throw FirestoreUserService.translateHttpError(
                            "updateAppointment(" + appointmentId + ")",
                            resp.statusCode(), resp.body(), "Could not update appointment.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public static Appointment fromFirestoreDocument(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String id = readStr(f, "appointmentId");
        if (isBlank(id)) {
            String name = doc != null && doc.has("name") && doc.get("name").isJsonPrimitive()
                    ? doc.get("name").getAsString() : null;
            if (name != null && name.contains("/")) {
                id = name.substring(name.lastIndexOf('/') + 1);
            }
        }
        return new Appointment(
                id,
                readStr(f, "userId"),
                readStr(f, "userName"),
                readStr(f, "contactNumber"),
                readStr(f, "doctorId"),
                readStr(f, "doctorName"),
                readStr(f, "petName"),
                readStr(f, "animalType"),
                readStr(f, "breed"),
                readStr(f, "age"),
                readStr(f, "reason"),
                readStr(f, "consultationType"),
                readStr(f, "date"),
                readStr(f, "time"),
                readStr(f, "notes"),
                readStr(f, "status"),
                readTs(f, "createdAt"),
                readTs(f, "updatedAt"),
                readTs(f, "acceptedAt"),
                readTs(f, "rejectedAt"),
                readStr(f, "rejectionReason"),
                readStr(f, "proposedDate"),
                readStr(f, "proposedTime"),
                readStr(f, "consultationStatus"),
                readStr(f, "meetingRoomId"),
                readStr(f, "meetingUrl"),
                readTs(f, "callStartedAt"),
                readTs(f, "callEndedAt"),
                readInt(f, "callDurationSeconds"),
                readStr(f, "callNotes"),
                readStr(f, "prescriptionSummary"),
                readStr(f, "callInitiatedBy")
        );
    }

    private static void sortNewestFirst(List<Appointment> list) {
        list.sort(Comparator.comparing(
                a -> a.getCreatedAt() == null ? "" : a.getCreatedAt(),
                Comparator.reverseOrder()));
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

    private static String buildDocumentResourceName(String id) {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured.");
        }
        return "projects/" + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + Appointment.COLLECTION_APPOINTMENTS
                + "/" + id.trim();
    }

    private static void putStr(JsonObject fields, String key, String value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("stringValue", value == null ? "" : value.trim());
        fields.add(key, wrap);
    }

    private static void putInt(JsonObject fields, String key, int value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("integerValue", String.valueOf(value));
        fields.add(key, wrap);
    }

    private static int readInt(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return 0;
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("integerValue") && w.get("integerValue").isJsonPrimitive()) {
            try { return Integer.parseInt(w.get("integerValue").getAsString()); }
            catch (NumberFormatException ignored) { return 0; }
        }
        if (w.has("stringValue") && w.get("stringValue").isJsonPrimitive()) {
            try { return Integer.parseInt(w.get("stringValue").getAsString().trim()); }
            catch (NumberFormatException ignored) { return 0; }
        }
        return 0;
    }

    private static String readStr(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
    }

    private static String readTs(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("timestampValue") && w.get("timestampValue").isJsonPrimitive()) {
            return w.get("timestampValue").getAsString();
        }
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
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
